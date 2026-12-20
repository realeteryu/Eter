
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
import java.net.URI
import java.util.concurrent.TimeUnit

class DohResolver(
    @Suppress("UNUSED_PARAMETER") vpnService: VpnService,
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

        val endpointHost = URI(dohUrl).host
            ?: throw IllegalArgumentException("Invalid DoH endpoint")

        client = OkHttpClient.Builder()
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
            .followRedirects(false)
            .followSslRedirects(false)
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
