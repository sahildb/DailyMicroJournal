package com.alphaved.dailymicrojournal.data

import android.content.Context
import android.util.Base64
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** The colours of the app. Light and dark is a separate choice. */
enum class ColorTheme(val label: String) {
    WARM_CREAM("Warm Cream"),
    SOFT_SAGE("Soft Sage"),
    BLUSH_PINK("Blush Pink"),
    LAVENDER("Lavender"),
}

data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val color: ColorTheme = ColorTheme.WARM_CREAM,
    val reminderOn: Boolean = false,
    /** Minutes after midnight. */
    val reminderMinutes: Int = 21 * 60,
    val pinHash: String? = null,
    /** How many digits the PIN has. Null if it was set before this was stored. */
    val pinLength: Int? = null,
    val biometric: Boolean = false,
    /** The Daily Question and Gratitude shortcuts on Home. */
    val prompts: Boolean = true,
)

private val Context.dataStore by preferencesDataStore("settings")

class SettingsStore(private val context: Context) {
    private object Keys {
        val theme = stringPreferencesKey("theme")
        val color = stringPreferencesKey("color")
        val reminderOn = booleanPreferencesKey("reminder_on")
        val reminderMinutes = intPreferencesKey("reminder_minutes")
        val pinHash = stringPreferencesKey("pin_hash")
        val pinLength = intPreferencesKey("pin_length")
        val biometric = booleanPreferencesKey("biometric")
        val prompts = booleanPreferencesKey("prompts")
    }

    val settings = context.dataStore.data.map { p ->
        Settings(
            theme = ThemeMode.entries.firstOrNull { it.name == p[Keys.theme] } ?: ThemeMode.SYSTEM,
            color = ColorTheme.entries.firstOrNull { it.name == p[Keys.color] } ?: ColorTheme.WARM_CREAM,
            reminderOn = p[Keys.reminderOn] ?: false,
            reminderMinutes = p[Keys.reminderMinutes] ?: (21 * 60),
            pinHash = p[Keys.pinHash],
            pinLength = p[Keys.pinLength],
            biometric = p[Keys.biometric] ?: false,
            prompts = p[Keys.prompts] ?: true,
        )
    }

    suspend fun setTheme(mode: ThemeMode) = put(Keys.theme, mode.name)
    suspend fun setColor(color: ColorTheme) = put(Keys.color, color.name)
    suspend fun setBiometric(on: Boolean) = put(Keys.biometric, on)
    suspend fun setPrompts(on: Boolean) = put(Keys.prompts, on)
    suspend fun setPinLength(length: Int) = put(Keys.pinLength, length)

    suspend fun setReminder(on: Boolean, minutes: Int) {
        context.dataStore.edit {
            it[Keys.reminderOn] = on
            it[Keys.reminderMinutes] = minutes
        }
    }

    suspend fun setPin(pin: String?) {
        val hash = pin?.let { withContext(Dispatchers.Default) { Pin.hash(it) } }
        context.dataStore.edit {
            if (hash == null) {
                it.remove(Keys.pinHash)
                it.remove(Keys.pinLength)
                it.remove(Keys.biometric)
            } else {
                it[Keys.pinHash] = hash
                it[Keys.pinLength] = pin.length
            }
        }
    }

    private suspend fun <T> put(key: Preferences.Key<T>, value: T) {
        context.dataStore.edit { it[key] = value }
    }
}

/** Salted PBKDF2, stored as "salt:hash". The PIN itself is never written to disk. */
object Pin {
    fun hash(pin: String): String {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        return "${encode(salt)}:${encode(derive(pin, salt))}"
    }

    fun matches(pin: String, stored: String): Boolean {
        val (salt, hash) = stored.split(":").map { Base64.decode(it, Base64.NO_WRAP) }
        return MessageDigest.isEqual(derive(pin, salt), hash)
    }

    private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)

    private fun derive(pin: String, salt: ByteArray) =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1")
            .generateSecret(PBEKeySpec(pin.toCharArray(), salt, 60_000, 160))
            .encoded
}
