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
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.concurrent.Semaphore
import kotlin.coroutines.coroutineContext

class DnsVpnService : VpnService() {

    @Volatile
    private var running = false

    private val lifecycleLock = Any()
    private val writeLock = Any()

    private var generation = 0L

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

            ACTION_START, VpnService.SERVICE_INTERFACE, null -> {
                startVpnService(startId)
            }

            else -> {
                Log.w(TAG, "Unknown service action: ${intent.action}")
            }
        }

        return START_NOT_STICKY
    }

    private fun startVpnService(startId: Int) {
        try {
            startForegroundCompat()

            synchronized(lifecycleLock) {
                if (vpnJob?.isActive == true) {
                    return
                }

                generation += 1
                val sessionId = generation

                DnsVpnState.setStatus("Starting...")

                val scope = CoroutineScope(
                    SupervisorJob() + Dispatchers.IO
                )

                serviceScope = scope

                vpnJob = scope.launch {
                    startVpn(
                        scope = scope,
                        sessionId = sessionId,
                        startId = startId
                    )
                }
            }
        } catch (exception: Exception) {
            Log.e(TAG, "Unable to start VPN service", exception)
            DnsVpnState.setStatus("Error")
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelfResult(startId)
        }
    }

    private suspend fun startVpn(
        scope: CoroutineScope,
        sessionId: Long,
        startId: Int
    ) {
        var createdResolver: DohResolver? = null
        var createdInterface: ParcelFileDescriptor? = null

        try {
            createdResolver = DohResolverFactory.create(this)

            coroutineContext.ensureActive()

            synchronized(lifecycleLock) {
                if (generation != sessionId) {
                    throw CancellationException(
                        "VPN session is no longer active"
                    )
                }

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
            }

            processPackets(
                descriptor = createdInterface
                    ?: throw IOException("VPN interface unavailable"),
                dohResolver = createdResolver,
                scope = scope
            )
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            if (isCurrentSession(sessionId)) {
                Log.e(TAG, "VPN operation failed", exception)
                DnsVpnState.setStatus("Error")
            } else {
                Log.d(TAG, "VPN stopped during packet processing")
            }
        } finally {
            createdResolver?.close()

            try {
                createdInterface?.close()
            } catch (exception: IOException) {
                Log.w(TAG, "Unable to close VPN interface", exception)
            }

            synchronized(lifecycleLock) {
                if (
                    generation == sessionId &&
                    serviceScope === scope
                ) {
                    running = false

                    if (resolver === createdResolver) {
                        resolver = null
                    }

                    if (vpnInterface === createdInterface) {
                        vpnInterface = null
                    }

                    if (
                        DnsVpnState.status.value == "Connected" ||
                        DnsVpnState.status.value == "Starting..."
                    ) {
                        DnsVpnState.setStatus("Disconnected")
                    }

                    serviceScope = null
                    vpnJob = null

                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelfResult(startId)
                }
            }
        }
    }

    private fun isCurrentSession(sessionId: Long): Boolean {
        return synchronized(lifecycleLock) {
            generation == sessionId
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

        val activeRequests = Semaphore(
            MAX_CONCURRENT_DNS_REQUESTS
        )

        while (running) {
            try {
                pollDescriptor.revents = 0

                val ready = Os.poll(pollDescriptors, 1000)

                if (!running) {
                    break
                }

                if (ready <= 0) {
                    continue
                }

                val events = pollDescriptor.revents.toInt()

                if (
                    events and (
                        OsConstants.POLLERR or
                            OsConstants.POLLHUP or
                            OsConstants.POLLNVAL
                        ) != 0
                ) {
                    throw IOException(
                        "VPN interface is no longer available"
                    )
                }

                if (events and OsConstants.POLLIN == 0) {
                    continue
                }

                val packetLength = Os.read(
                    fileDescriptor,
                    packetBuffer,
                    0,
                    packetBuffer.size
                )

                if (!running) {
                    break
                }

                if (packetLength <= 0) {
                    continue
                }

                val packet = packetBuffer.copyOf(packetLength)

                val query = DnsPacket.parseUdpDns(packet)
                    ?: continue

                if (!activeRequests.tryAcquire()) {
                    Log.w(TAG, "DNS request limit reached")
                    continue
                }

                val requestJob = scope.launch {
                    processDnsQuery(
                        query = query,
                        dohResolver = dohResolver,
                        descriptor = descriptor
                    )
                }

                requestJob.invokeOnCompletion {
                    activeRequests.release()
                }
            } catch (exception: ErrnoException) {
                if (!running) {
                    break
                }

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

            val responsePacket = DnsPacket.buildUdpDnsResponse(
                query = query,
                dnsResponse = dnsResponse
            )

            synchronized(writeLock) {
                if (
                    running &&
                    descriptor.fileDescriptor.valid()
                ) {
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
        } catch (exception: Exception) {
            Log.w(TAG, "DNS request failed", exception)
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

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(
                this,
                NOTIFICATION_CHANNEL_ID
            )
        } else {
            Notification.Builder(this)
        }

        val notification = builder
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
        val scopeToCancel: CoroutineScope?
        val interfaceToClose: ParcelFileDescriptor?

        synchronized(lifecycleLock) {
            generation += 1
            running = false

            DnsVpnState.setStatus("Disconnected")

            scopeToCancel = serviceScope
            serviceScope = null

            vpnJob = null

            interfaceToClose = vpnInterface
            vpnInterface = null

            resolver = null
        }

        scopeToCancel?.cancel()

        try {
            interfaceToClose?.close()
        } catch (exception: IOException) {
            Log.w(TAG, "Unable to close VPN interface", exception)
        }

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onRevoke() {
        stopVpn()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopVpn()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START =
            "com.eter.dns.action.START"

        const val ACTION_STOP =
            "com.eter.dns.action.STOP"

        private const val TAG = "EterDnsVpn"

        private const val NOTIFICATION_ID = 1001

        private const val NOTIFICATION_CHANNEL_ID =
            "eter_vpn_channel"

        private const val MAX_CONCURRENT_DNS_REQUESTS = 32
    }
}
