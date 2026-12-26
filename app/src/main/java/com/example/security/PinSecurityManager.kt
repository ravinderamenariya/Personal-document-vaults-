package com.example.security

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

class PinSecurityManager(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isPinEnabled(): Boolean = prefs.contains(KEY_PIN_HASH) && prefs.contains(KEY_PIN_SALT)

    fun setPin(pin: String) {
        require(pin.length in 4..6 && pin.all { it.isDigit() }) { "PIN must be 4–6 digits." }
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        val hash = hashPin(pin, salt)
        prefs.edit()
            .putString(KEY_PIN_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(KEY_PIN_HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
            .putBoolean(KEY_LOCK_ON_RESUME, true)
            .apply()
    }

    fun verifyPin(pin: String): Boolean {
        val saltB64 = prefs.getString(KEY_PIN_SALT, null) ?: return false
        val hashB64 = prefs.getString(KEY_PIN_HASH, null) ?: return false
        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        val expected = Base64.decode(hashB64, Base64.NO_WRAP)
        val actual = hashPin(pin, salt)
        return MessageDigest.isEqual(expected, actual)
    }

    fun clearPin() {
        prefs.edit()
            .remove(KEY_PIN_SALT)
            .remove(KEY_PIN_HASH)
            .apply()
    }

    fun getWatchFolderUri(): String? = prefs.getString(KEY_WATCH_FOLDER_URI, null)

    fun setWatchFolderUri(uriString: String?) {
        prefs.edit().apply {
            if (uriString.isNullOrBlank()) remove(KEY_WATCH_FOLDER_URI)
            else putString(KEY_WATCH_FOLDER_URI, uriString)
        }.apply()
    }

    fun isAutoScanEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_SCAN_ENABLED, false)

    fun setAutoScanEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SCAN_ENABLED, enabled).apply()
    }

    fun getLastFolderScanMillis(): Long = prefs.getLong(KEY_LAST_SCAN_MS, 0L)

    fun setLastFolderScanMillis(millis: Long) {
        prefs.edit().putLong(KEY_LAST_SCAN_MS, millis).apply()
    }

    private fun hashPin(pin: String, salt: ByteArray): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        // Simple iterative stretching
        var bytes = digest.digest(pin.toByteArray(Charsets.UTF_8))
        repeat(1000) {
            digest.reset()
            digest.update(salt)
            bytes = digest.digest(bytes)
        }
        return bytes
    }

    private companion object {
        const val PREFS_NAME = "career_vault_security"
        const val KEY_PIN_SALT = "pin_salt"
        const val KEY_PIN_HASH = "pin_hash"
        const val KEY_LOCK_ON_RESUME = "lock_on_resume"
        const val KEY_WATCH_FOLDER_URI = "watch_folder_uri"
        const val KEY_AUTO_SCAN_ENABLED = "auto_scan_enabled"
        const val KEY_LAST_SCAN_MS = "last_scan_ms"
    }
}
