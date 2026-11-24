package com.eter.dns

/**
 * Konfiguracja adresów wirtualnego interfejsu DNS-only VPN.
 *
 * Ruch kierowany jest wyłącznie do wirtualnego serwera DNS.
 * Nie ustawiamy domyślnej trasy dla całego Internetu.
 */
object DnsVpnConfig {

    /**
     * Lokalny adres interfejsu TUN.
     */
    const val VPN_INTERFACE_ADDRESS = "10.111.222.1"

    /**
     * Wirtualny adres serwera DNS widoczny dla Androida.
     *
     * Pakiety DNS kierowane na ten adres będą odbierane
     * przez usługę VPN.
     */
    const val VIRTUAL_DNS_ADDRESS = "10.111.222.2"

    /**
     * Długość prefiksu adresu interfejsu.
     */
    const val VPN_INTERFACE_PREFIX = 32

    /**
     * Długość prefiksu trasy do wirtualnego DNS.
     */
    const val DNS_ROUTE_PREFIX = 32
}
