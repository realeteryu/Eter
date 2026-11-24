package com.eter.dns

import android.net.VpnService

/**
 * Konfiguracja adresów wirtualnego interfejsu DNS-only VPN.
 *
 * Nie ustawiamy domyślnej trasy dla całego Internetu.
 */
object DnsVpnConfig {

    /**
     * Lokalny adres interfejsu TUN.
     */
    const val VPN_INTERFACE_ADDRESS = "10.111.222.1"

    /**
     * Wirtualny adres serwera DNS widoczny dla Androida.
     */
    const val VIRTUAL_DNS_ADDRESS = "10.111.222.2"

    const val VPN_INTERFACE_PREFIX = 32
    const val DNS_ROUTE_PREFIX = 32

    /**
     * Przygotowuje konfigurację interfejsu VPN.
     *
     * Ruch kierowany jest wyłącznie do wirtualnego
     * adresu DNS.
     */
    fun createBuilder(
        service: VpnService
    ): VpnService.Builder {

        return service.Builder()
            .setSession("Eter")
            .addAddress(
                VPN_INTERFACE_ADDRESS,
                VPN_INTERFACE_PREFIX
            )
            .addDnsServer(VIRTUAL_DNS_ADDRESS)
            .addRoute(
                VIRTUAL_DNS_ADDRESS,
                DNS_ROUTE_PREFIX
            )
    }
}
