package com.eter.dns

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Wspólny stan połączenia VPN.
 *
 * Usługa aktualizuje stan, a ekran aplikacji go obserwuje.
 */
object DnsVpnState {

    private val _status = MutableStateFlow("Disconnected")

    val status: StateFlow<String> = _status.asStateFlow()

    fun setStatus(value: String) {
        _status.value = value
    }
}
