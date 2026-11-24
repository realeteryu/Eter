package com.eter.dns

/**
 * Wspólny interfejs obsługi zapytań DNS.
 *
 * Przyjmuje zapytanie DNS w formacie wire-format
 * i zwraca odpowiedź w tym samym formacie.
 */
interface DnsResolver {

    suspend fun resolve(query: ByteArray): ByteArray

    fun close() = Unit
}
