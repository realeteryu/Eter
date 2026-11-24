package com.eter.dns

import android.net.VpnService

/**
 * Konfiguracja adresów wirtualnego interfejsu DNS-only VPN.
 *
 * Przechwytujemy wyłącznie ruch kierowany do wirtualnych
 * adresów DNS IPv4 i IPv6.
 *
 * Nie ustawiamy domyślnej trasy dla całego Internetu.
 */
object DnsVpnConfig {

    /**
     * Lokalny adres interfejsu TUN IPv4.
     */
    const val VPN_INTERFACE_ADDRESS = "10.111.222.1"

    /**
     * Wirtualny serwer DNS IPv4.
     */
    const val VIRTUAL_DNS_ADDRESS = "10.111.222.2"

    /**
     * Lokalny adres interfejsu TUN IPv6.
     */
    const val VPN_INTERFACE_IPV6_ADDRESS =
        "fd00:1111:2222::1"

    /**
     * Wirtualny serwer DNS IPv6.
     */
    const val VIRTUAL_DNS_IPV6_ADDRESS =
        "fd00:1111:2222::2"

    const val VPN_INTERFACE_PREFIX = 32
    const val DNS_ROUTE_PREFIX = 32

    const val VPN_INTERFACE_IPV6_PREFIX = 128
    const val DNS_IPV6_ROUTE_PREFIX = 128

    /**
     * Przygotowuje konfigurację interfejsu VPN.
     *
     * Ruch kierowany jest wyłącznie do wirtualnych
     * adresów serwerów DNS IPv4 i IPv6.
     */
    fun createBuilder(
        service: VpnService
    ): VpnService.Builder {

        return service.Builder()
            .setSession("Eter")

            // IPv4.
            .addAddress(
                VPN_INTERFACE_ADDRESS,
                VPN_INTERFACE_PREFIX
            )
            .addDnsServer(VIRTUAL_DNS_ADDRESS)
            .addRoute(
                VIRTUAL_DNS_ADDRESS,
                DNS_ROUTE_PREFIX
            )

            // IPv6.
            .addAddress(
                VPN_INTERFACE_IPV6_ADDRESS,
                VPN_INTERFACE_IPV6_PREFIX
            )
            .addDnsServer(VIRTUAL_DNS_IPV6_ADDRESS)
            .addRoute(
                VIRTUAL_DNS_IPV6_ADDRESS,
                DNS_IPV6_ROUTE_PREFIX
            )
    }
}
