package com.eter.dns

import android.content.Context
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Odczyt i zapis ustawień serwera DoH.
 *
 * Adres jest przechowywany lokalnie w pamięci aplikacji.
 * Nie narzucamy konkretnej ścieżki, np. /dns-query.
 */
object DohSettings {

    private const val PREFS_NAME = "eter_settings"
    private const val PREF_DOH_URL = "doh_url"

    /**
     * Zwraca zapisany adres DoH albo null,
     * jeśli użytkownik jeszcze go nie ustawił.
     */
    fun getUrl(context: Context): String? {
        return context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(PREF_DOH_URL, null)
            ?.takeIf { it.isNotBlank() }
    }

    /**
     * Sprawdza adres i zapisuje go lokalnie.
     *
     * Akceptuje różne ścieżki i parametry URL.
     * Wymaga HTTPS oraz poprawnej nazwy hosta.
     */
    fun saveUrl(
        context: Context,
        address: String
    ): Boolean {
        val normalizedAddress = address.trim()
        val parsedUrl = normalizedAddress.toHttpUrlOrNull()

        if (
            parsedUrl == null ||
            parsedUrl.scheme != "https" ||
            parsedUrl.host.isBlank()
        ) {
            return false
        }

        context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(PREF_DOH_URL, normalizedAddress)
            .apply()

        return true
    }
}
