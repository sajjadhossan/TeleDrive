package com.teledrive.app.storage

import android.content.Context
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Per-profile security (Option C): PIN lock, hidden profiles and a decoy
 * profile that opens when the decoy PIN is entered.
 *
 * PINs are never stored; only a salted SHA-256 hash is kept.
 */
object ProfileSecurityManager {
    private const val PREFS_NAME = "teledrive_profile_security_v1"
    private const val KEY_PIN_HASH = "pin_hash"
    private const val KEY_PIN_SALT = "pin_salt"
    private const val KEY_HIDDEN = "hidden"
    private const val KEY_DECOY = "decoy_profile"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun key(profile: String, name: String) =
        "${ProfileSettingsStore.sanitize(profile)}::$name"

    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    private fun hash(pin: String, salt: String): String =
        hex(MessageDigest.getInstance("SHA-256").digest("$salt:$pin".toByteArray()))

    fun isLocked(context: Context, profile: String): Boolean =
        prefs(context).getString(key(profile, KEY_PIN_HASH), null) != null

    /** Sets a new PIN, or removes the lock when [pin] is null/blank. */
    fun setPin(context: Context, profile: String, pin: String?) {
        val p = prefs(context)
        if (pin.isNullOrBlank()) {
            p.edit().remove(key(profile, KEY_PIN_HASH)).remove(key(profile, KEY_PIN_SALT)).apply()
            return
        }
        val salt = hex(ByteArray(16).also { SecureRandom().nextBytes(it) })
        p.edit()
            .putString(key(profile, KEY_PIN_SALT), salt)
            .putString(key(profile, KEY_PIN_HASH), hash(pin, salt))
            .apply()
    }

    fun verifyPin(context: Context, profile: String, pin: String): Boolean {
        val p = prefs(context)
        val salt = p.getString(key(profile, KEY_PIN_SALT), null) ?: return false
        val stored = p.getString(key(profile, KEY_PIN_HASH), null) ?: return false
        return stored == hash(pin, salt)
    }

    /**
     * Returns the profile that should open for [pin]:
     * the decoy profile when its PIN matches, otherwise [profile] when its
     * own PIN matches, otherwise null.
     */
    fun resolveUnlockTarget(context: Context, profile: String, pin: String): String? {
        val decoy = getDecoyProfile(context, profile)
        if (decoy.isNotBlank() && verifyPin(context, decoy, pin)) return decoy
        if (verifyPin(context, profile, pin)) return profile
        return null
    }

    fun isHidden(context: Context, profile: String): Boolean =
        prefs(context).getBoolean(key(profile, KEY_HIDDEN), false)

    fun setHidden(context: Context, profile: String, hidden: Boolean) {
        prefs(context).edit().putBoolean(key(profile, KEY_HIDDEN), hidden).apply()
    }

    fun getDecoyProfile(context: Context, profile: String): String =
        prefs(context).getString(key(profile, KEY_DECOY), "").orEmpty()

    fun setDecoyProfile(context: Context, profile: String, decoy: String) {
        prefs(context).edit().putString(key(profile, KEY_DECOY), decoy).apply()
    }

    fun renameProfile(context: Context, oldProfile: String, newProfile: String) {
        val oldPrefix = "${ProfileSettingsStore.sanitize(oldProfile)}::"
        val newPrefix = "${ProfileSettingsStore.sanitize(newProfile)}::"
        if (oldPrefix == newPrefix) return
        val p = prefs(context)
        val editor = p.edit()
        p.all.forEach { (k, v) ->
            if (!k.startsWith(oldPrefix)) return@forEach
            val target = newPrefix + k.removePrefix(oldPrefix)
            editor.remove(k)
            when (v) {
                is String -> editor.putString(target, v)
                is Boolean -> editor.putBoolean(target, v)
                is Int -> editor.putInt(target, v)
                is Long -> editor.putLong(target, v)
            }
        }
        editor.apply()
    }

    fun clearProfile(context: Context, profile: String) {
        val prefix = "${ProfileSettingsStore.sanitize(profile)}::"
        val p = prefs(context)
        val editor = p.edit()
        p.all.keys.filter { it.startsWith(prefix) }.forEach { editor.remove(it) }
        editor.apply()
    }
}
