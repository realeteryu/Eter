package com.eter.dns

import android.net.VpnService

/**
 * Tworzy resolver DoH na podstawie ustawień użytkownika.
 *
 * Odczytuje zapisany URL, przygotowuje adresy IP
 * serwera i przekazuje wszystko do DohResolver.
 */
object DohResolverFactory {

    /**
     * Tworzy resolver przed ustanowieniem interfejsu VPN.
     *
     * Funkcję należy wywołać przed Builder.establish().
     */
    suspend fun create(
        vpnService: VpnService
    ): DohResolver {

        val dohUrl = DohSettings.getUrl(vpnService)
            ?: throw IllegalStateException(
                "DoH address has not been configured"
            )

        val bootstrapAddresses =
            DohBootstrap.resolveAddresses(dohUrl)

        return DohResolver(
            vpnService = vpnService,
            dohUrl = dohUrl,
            bootstrapAddresses = bootstrapAddresses
        )
    }
}
