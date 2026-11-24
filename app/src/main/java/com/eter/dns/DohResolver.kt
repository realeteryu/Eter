package com.eter.dns

import android.net.VpnService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionSpec
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory

class DohResolver(
    private val vpnService: VpnService,
    private val dohUrl: String,
    private val bootstrapAddresses: List<InetAddress>
) : DnsResolver {

    private val client: OkHttpClient

    init {
        require(dohUrl.startsWith("https://", ignoreCase = true)) {
            "DoH endpoint must use HTTPS"
        }

        require(bootstrapAddresses.isNotEmpty()) {
            "At least one bootstrap address is required"
        }

        val endpointHost = java.net.URI(dohUrl).host
            ?: throw IllegalArgumentException("Invalid DoH endpoint")

        val protectedSocketFactory = object : SocketFactory() {

            private val delegate = SocketFactory.getDefault()

            private fun createProtectedSocket(): Socket {
                val socket = delegate.createSocket()

                if (!vpnService.protect(socket)) {
                    socket.close()
                    throw IOException(
                        "Unable to protect DoH socket from VPN routing"
                    )
                }

                return socket
            }

            private fun connectSocket(
                address: InetSocketAddress,
                localAddress: InetSocketAddress? = null
            ): Socket {
                val socket = createProtectedSocket()

                try {
                    if (localAddress != null) {
                        socket.bind(localAddress)
                    }

                    socket.connect(address, 10_000)
                    return socket
                } catch (exception: Exception) {
                    socket.close()
                    throw exception
                }
            }

            override fun createSocket(): Socket {
                return createProtectedSocket()
            }

            override fun createSocket(
                host: String,
                port: Int
            ): Socket {
                return connectSocket(InetSocketAddress(host, port))
            }

            override fun createSocket(
                host: String,
                port: Int,
                localHost: InetAddress,
                localPort: Int
            ): Socket {
                return connectSocket(
                    InetSocketAddress(host, port),
                    InetSocketAddress(localHost, localPort)
                )
            }

            override fun createSocket(
                host: InetAddress,
                port: Int
            ): Socket {
                return connectSocket(InetSocketAddress(host, port))
            }

            override fun createSocket(
                address: InetAddress,
                port: Int,
                localAddress: InetAddress,
                localPort: Int
            ): Socket {
                return connectSocket(
                    InetSocketAddress(address, port),
                    InetSocketAddress(localAddress, localPort)
                )
            }
        }

        client = OkHttpClient.Builder()
            .socketFactory(protectedSocketFactory)
            .dns(object : Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    return if (hostname.equals(endpointHost, ignoreCase = true)) {
                        bootstrapAddresses
                    } else {
                        Dns.SYSTEM.lookup(hostname)
                    }
                }
            })
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))
            .build()
    }

    override suspend fun resolve(query: ByteArray): ByteArray =
        withContext(Dispatchers.IO) {
            require(query.size >= DNS_HEADER_SIZE) {
                "Invalid DNS query"
            }

            val request = Request.Builder()
                .url(dohUrl)
                .header("Accept", DNS_MEDIA_TYPE.toString())
                .post(query.toRequestBody(DNS_MEDIA_TYPE))
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException(
                        "DoH server returned HTTP ${response.code}"
                    )
                }

                val body = response.body
                    ?: throw IOException(
                        "DoH server returned an empty response"
                    )

                val responseBytes = body.bytes()

                if (responseBytes.size < DNS_HEADER_SIZE) {
                    throw IOException("Invalid DNS response")
                }

                val responseId =
                    ((responseBytes[0].toInt() and 0xFF) shl 8) or
                    (responseBytes[1].toInt() and 0xFF)

                val queryId =
                    ((query[0].toInt() and 0xFF) shl 8) or
                    (query[1].toInt() and 0xFF)

                if (responseId != queryId) {
                    throw IOException("DNS transaction ID mismatch")
                }

                if ((responseBytes[2].toInt() and 0x80) == 0) {
                    throw IOException(
                        "Upstream returned a DNS query instead of a response"
                    )
                }

                responseBytes
            }
        }

    override fun close() {
        client.dispatcher.cancelAll()
        client.connectionPool.evictAll()
    }

    companion object {
        private const val DNS_HEADER_SIZE = 12
        private val DNS_MEDIA_TYPE =
            "application/dns-message".toMediaType()
    }
}
