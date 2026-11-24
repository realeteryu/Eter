package com.eter.dns

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.InetAddress
import java.net.UnknownHostException

/**
 * Przygotowuje adresy IP serwera DoH przed uruchomieniem VPN.
 *
 * Dzięki temu DohResolver może łączyć się bezpośrednio
 * z adresem IP, zachowując oryginalny hostname w URL
 * dla poprawnej weryfikacji TLS.
 */
object DohBootstrap {

    /**
     * Rozwiązuje nazwę hosta z pełnego adresu DoH.
     *
     * Tę funkcję należy wywołać przed ustanowieniem
     * interfejsu VPN.
     */
    suspend fun resolveAddresses(
        dohUrl: String
    ): List<InetAddress> = withContext(Dispatchers.IO) {

        val parsedUrl = dohUrl.toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Invalid DoH URL")

        if (parsedUrl.scheme != "https") {
            throw IllegalArgumentException(
                "DoH endpoint must use HTTPS"
            )
        }

        val addresses = try {
            InetAddress.getAllByName(parsedUrl.host)
                .distinct()
                .toList()
        } catch (exception: UnknownHostException) {
            throw UnknownHostException(
                "Unable to resolve DoH server hostname: ${parsedUrl.host}"
            )
        }

        if (addresses.isEmpty()) {
            throw UnknownHostException(
                "No IP addresses found for DoH server"
            )
        }

        addresses
    }
}
