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

    private val serviceScope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val writeLock = Any()

    @Volatile
    private var running = false

    private var vpnInterface: ParcelFileDescriptor? = null
    private var resolver: DohResolver? = null
    private var vpnJob: Job? = null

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
                if (!running && vpnJob == null) {
                    startForegroundCompat()
                    vpnJob = serviceScope.launch {
                        startVpn()
                    }
                }
            }
        }

        return START_NOT_STICKY
    }

    private suspend fun startVpn() {
        var createdResolver: DohResolver? = null
        var createdInterface: ParcelFileDescriptor? = null

        try {
            // Resolver i bootstrap powstają przed uruchomieniem VPN.
            createdResolver = DohResolverFactory.create(this)

            // Konfigurujemy i ustanawiamy interfejs VPN.
            createdInterface = DnsVpnConfig
                .createBuilder(this)
                .establish()
                ?: throw IOException(
                    "Unable to establish VPN interface"
                )

            resolver = createdResolver
            vpnInterface = createdInterface
            running = true

            // Rozpoczynamy obsługę pakietów.
            processPackets(
                descriptor = createdInterface,
                dohResolver = createdResolver
            )

        } catch (exception: CancellationException) {
            throw exception

        } catch (exception: Exception) {
            // Nie zapisujemy adresu DoH ani zapytań DNS w logach.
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

            vpnJob = null

            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private suspend fun processPackets(
        descriptor: ParcelFileDescriptor,
        dohResolver: DohResolver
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

                serviceScope.launch {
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

        } catch (_: CancellationException) {
            throw CancellationException()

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

        serviceScope.cancel()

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
        serviceScope.cancel()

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
