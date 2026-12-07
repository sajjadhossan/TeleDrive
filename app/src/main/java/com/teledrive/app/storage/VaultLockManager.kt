package com.teledrive.app.storage

import android.content.Context
import android.content.SharedPreferences
import java.io.File
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * VaultLockManager — CamScanner Pro PIN & Client-Side AES-256 Vault Encryption
 */
object VaultLockManager {
    private const val PREFS_NAME = "scanner_vault_security"
    private const val KEY_PIN_HASH = "vault_pin_hash"
    private const val KEY_IS_LOCK_ENABLED = "vault_is_locked"
    private const val KEY_SESSION_UNLOCKED = "vault_session_unlocked"

    private fun getPrefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isVaultLockEnabled(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_IS_LOCK_ENABLED, false)

    fun setVaultPin(context: Context, pin: String) {
        val hash = hashPin(pin)
        getPrefs(context).edit()
            .putString(KEY_PIN_HASH, hash)
            .putBoolean(KEY_IS_LOCK_ENABLED, true)
            .apply()
    }

    fun disableVaultPin(context: Context) {
        getPrefs(context).edit()
            .remove(KEY_PIN_HASH)
            .putBoolean(KEY_IS_LOCK_ENABLED, false)
            .apply()
    }

    fun verifyPin(context: Context, enteredPin: String): Boolean {
        val savedHash = getPrefs(context).getString(KEY_PIN_HASH, "") ?: ""
        if (savedHash.isEmpty()) return true
        return hashPin(enteredPin) == savedHash
    }

    fun setDecoyPin(context: Context, pin: String) {
        if (pin.isBlank()) {
            getPrefs(context).edit().remove("vault_decoy_pin_hash").apply()
        } else {
            getPrefs(context).edit().putString("vault_decoy_pin_hash", hashPin(pin)).apply()
        }
    }

    fun isDecoyPin(context: Context, enteredPin: String): Boolean {
        val decoyHash = getPrefs(context).getString("vault_decoy_pin_hash", "") ?: ""
        return decoyHash.isNotEmpty() && hashPin(enteredPin) == decoyHash
    }

    private fun hashPin(pin: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val bytes = md.digest("SALT_VAULT_${pin}".toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    /**
     * Client-Side AES-256 Vault Encryption
     */
    fun encryptFile(inputFile: File, outputFile: File, secretKey: String): Boolean {
        return try {
            val keyBytes = MessageDigest.getInstance("SHA-256").digest(secretKey.toByteArray())
            val secretKeySpec = SecretKeySpec(keyBytes, "AES")
            val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKeySpec)

            val inputBytes = inputFile.readBytes()
            val outputBytes = cipher.doFinal(inputBytes)
            outputFile.writeBytes(outputBytes)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun decryptFile(inputFile: File, outputFile: File, secretKey: String): Boolean {
        return try {
            val keyBytes = MessageDigest.getInstance("SHA-256").digest(secretKey.toByteArray())
            val secretKeySpec = SecretKeySpec(keyBytes, "AES")
            val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, secretKeySpec)

            val inputBytes = inputFile.readBytes()
            val outputBytes = cipher.doFinal(inputBytes)
            outputFile.writeBytes(outputBytes)
            true
        } catch (_: Exception) {
            false
        }
    }
}
