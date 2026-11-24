package com.eter.dns

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.IOException

class DnsVpnService : VpnService() {

    private val writeLock = Any()

    @Volatile
    private var running = false

    private var serviceScope: CoroutineScope? = null
    private var vpnJob: Job? = null

    private var vpnInterface: ParcelFileDescriptor? = null
    private var resolver: DohResolver? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        when (intent?.action) {
            ACTION_STOP -> {
                stopVpn()
                return START_NOT_STICKY
            }

            ACTION_START, null -> {
                if (vpnJob?.isActive != true) {
                    startVpnService()
                }
            }
        }

        return START_NOT_STICKY
    }

    private fun startVpnService() {
        try {
            startForegroundCompat()

            DnsVpnState.setStatus("Starting...")

            val scope = CoroutineScope(
                SupervisorJob() + Dispatchers.IO
            )

            serviceScope = scope

            vpnJob = scope.launch {
                startVpn(scope)
            }

        } catch (_: Exception) {
            DnsVpnState.setStatus("Error")
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private suspend fun startVpn(scope: CoroutineScope) {
        var createdResolver: DohResolver? = null
        var createdInterface: ParcelFileDescriptor? = null

        try {
            // Przygotowanie DoH przed ustanowieniem tunelu.
            createdResolver = DohResolverFactory.create(this)

            // Utworzenie interfejsu VPN.
            createdInterface = DnsVpnConfig
                .createBuilder(this)
                .establish()
                ?: throw IOException(
                    "Unable to establish VPN interface"
                )

            resolver = createdResolver
            vpnInterface = createdInterface

            running = true
            DnsVpnState.setStatus("Connected")

            processPackets(
                descriptor = createdInterface,
                dohResolver = createdResolver,
                scope = scope
            )

        } catch (exception: CancellationException) {
            throw exception

        } catch (_: Exception) {
            DnsVpnState.setStatus("Error")

        } finally {
            running = false

            createdResolver?.close()

            try {
                createdInterface?.close()
            } catch (_: IOException) {
            }

            if (resolver === createdResolver) {
                resolver = null
            }

            if (vpnInterface === createdInterface) {
                vpnInterface = null
            }

            // Nie nadpisujemy stanu, jeśli usługa została
            // zatrzymana ręcznie albo przez system.
            if (serviceScope === scope) {
                if (DnsVpnState.status.value == "Connected" ||
                    DnsVpnState.status.value == "Starting..."
                ) {
                    DnsVpnState.setStatus("Disconnected")
                }

                serviceScope = null
                vpnJob = null

                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private suspend fun processPackets(
        descriptor: ParcelFileDescriptor,
        dohResolver: DohResolver,
        scope: CoroutineScope
    ) {
        val fileDescriptor = descriptor.fileDescriptor

        val pollDescriptor = StructPollfd().apply {
            fd = fileDescriptor
            events = OsConstants.POLLIN.toShort()
        }

        val pollDescriptors = arrayOf(pollDescriptor)
        val packetBuffer = ByteArray(32767)

        while (running) {
            try {
                pollDescriptor.revents = 0

                val ready = Os.poll(
                    pollDescriptors,
                    1000
                )

                if (ready <= 0) {
                    continue
                }

                if (
                    pollDescriptor.revents.toInt() and
                    OsConstants.POLLIN == 0
                ) {
                    continue
                }

                val packetLength = Os.read(
                    fileDescriptor,
                    packetBuffer,
                    0,
                    packetBuffer.size
                )

                if (packetLength <= 0) {
                    continue
                }

                val packet = packetBuffer.copyOf(packetLength)

                val query = DnsPacket.parseIpv4UdpDns(packet)
                    ?: continue

                scope.launch {
                    processDnsQuery(
                        query = query,
                        dohResolver = dohResolver,
                        descriptor = descriptor
                    )
                }

            } catch (exception: ErrnoException) {
                if (
                    exception.errno == OsConstants.EINTR ||
                    exception.errno == OsConstants.EAGAIN
                ) {
                    continue
                }

                throw IOException(
                    "VPN packet processing failed",
                    exception
                )
            }
        }
    }

    private suspend fun processDnsQuery(
        query: DnsUdpQuery,
        dohResolver: DohResolver,
        descriptor: ParcelFileDescriptor
    ) {
        try {
            val dnsResponse = dohResolver.resolve(
                query.dnsMessage
            )

            val responsePacket =
                DnsPacket.buildIpv4UdpDnsResponse(
                    query = query,
                    dnsResponse = dnsResponse
                )

            synchronized(writeLock) {
                if (running && descriptor.fileDescriptor.valid()) {
                    Os.write(
                        descriptor.fileDescriptor,
                        responsePacket,
                        0,
                        responsePacket.size
                    )
                }
            }

        } catch (exception: CancellationException) {
            throw exception

        } catch (_: Exception) {
            // Nie wysyłamy nieprawidłowej odpowiedzi DNS.
        }
    }

    private fun startForegroundCompat() {
        createNotificationChannel()

        val notificationIntent = Intent(
            this,
            MainActivity::class.java
        )

        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            notificationIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE
        )

        val notification = Notification.Builder(
            this,
            NOTIFICATION_CHANNEL_ID
        )
            .setContentTitle("Eter")
            .setContentText("DNS protection is active")
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED
            )
        } else {
            startForeground(
                NOTIFICATION_ID,
                notification
            )
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "Eter VPN",
                NotificationManager.IMPORTANCE_LOW
            )

            val manager = getSystemService(
                NotificationManager::class.java
            )

            manager.createNotificationChannel(channel)
        }
    }

    private fun stopVpn() {
        running = false

        DnsVpnState.setStatus("Disconnected")

        serviceScope?.cancel()
        serviceScope = null

        vpnJob?.cancel()
        vpnJob = null

        resolver?.close()
        resolver = null

        try {
            vpnInterface?.close()
        } catch (_: IOException) {
        }

        vpnInterface = null

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onRevoke() {
        stopVpn()
        super.onRevoke()
    }

    override fun onDestroy() {
        running = false

        serviceScope?.cancel()
        serviceScope = null

        vpnJob?.cancel()
        vpnJob = null

        resolver?.close()
        resolver = null

        try {
            vpnInterface?.close()
        } catch (_: IOException) {
        }

        vpnInterface = null

        super.onDestroy()
    }

    companion object {
        const val ACTION_START =
            "com.eter.dns.action.START"

        const val ACTION_STOP =
            "com.eter.dns.action.STOP"

        private const val NOTIFICATION_ID = 1001

        private const val NOTIFICATION_CHANNEL_ID =
            "eter_vpn_channel"
    }
}
