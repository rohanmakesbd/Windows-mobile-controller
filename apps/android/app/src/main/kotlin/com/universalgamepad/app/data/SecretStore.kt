package com.universalgamepad.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Stores the long-lived per-device secret the agent hands back after a
 * successful pairing (see `HelloAck.device_secret` in net/Protocol.kt). This
 * secret is used instead of the one-time QR token on every reconnect, so it
 * must never leave the device and must survive app restarts — hence
 * Android Keystore-backed encryption rather than plain SharedPreferences.
 */
class SecretStore(context: Context) {

    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "ug_device_secrets",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    /** One PC can be paired at a time per fingerprint; keyed so re-pairing a PC overwrites cleanly. */
    private fun keyFor(fingerprint: String) = "secret:${fingerprint.lowercase()}"
    private fun nameKeyFor(fingerprint: String) = "name:${fingerprint.lowercase()}"
    private fun hostKeyFor(fingerprint: String) = "host:${fingerprint.lowercase()}"
    private fun portKeyFor(fingerprint: String) = "port:${fingerprint.lowercase()}"

    fun saveDeviceSecret(fingerprint: String, secret: String) {
        prefs.edit().putString(keyFor(fingerprint), secret).apply()
    }

    fun deviceSecret(fingerprint: String): String? = prefs.getString(keyFor(fingerprint), null)

    /** Remembers the last-known host/port/name for a paired PC so the app can offer "reconnect". */
    fun saveKnownPc(fingerprint: String, host: String, port: Int, name: String) {
        prefs.edit()
            .putString(hostKeyFor(fingerprint), host)
            .putInt(portKeyFor(fingerprint), port)
            .putString(nameKeyFor(fingerprint), name)
            .apply()
    }

    data class KnownPc(val fingerprint: String, val host: String, val port: Int, val name: String)

    fun knownPc(fingerprint: String): KnownPc? {
        val host = prefs.getString(hostKeyFor(fingerprint), null) ?: return null
        val port = prefs.getInt(portKeyFor(fingerprint), -1)
        if (port <= 0) return null
        val name = prefs.getString(nameKeyFor(fingerprint), "") ?: ""
        return KnownPc(fingerprint, host, port, name)
    }

    /** All fingerprints we have ever paired with and still hold a secret for. */
    fun pairedFingerprints(): List<String> =
        prefs.all.keys.filter { it.startsWith("secret:") }.map { it.removePrefix("secret:") }

    fun forget(fingerprint: String) {
        prefs.edit()
            .remove(keyFor(fingerprint))
            .remove(nameKeyFor(fingerprint))
            .remove(hostKeyFor(fingerprint))
            .remove(portKeyFor(fingerprint))
            .apply()
    }
}
