package com.teledrive.app.security

import android.content.Context
import com.teledrive.app.model.FileItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * CloudCryptoManager (v12.4 Privacy & Security)
 *
 * Manages:
 *  #15 Per-File End-to-End AES-256-GCM Encryption (PBKDF2WithHmacSHA256 + random 16B salt + 12B IV)
 *  #16 Secret Cloud Vault registry & session unlock state
 *  #17 App-Switch Privacy Blur (FLAG_SECURE + Recents overlay) preference
 */
object CloudCryptoManager {
    private const val PREFS_NAME = "teledrive_privacy_security_v12_4"
    private const val KEY_E2E_ENABLED = "e2e_encryption_enabled"
    private const val KEY_E2E_PASSPHRASE = "e2e_default_passphrase"
    private const val KEY_APP_SWITCH_PRIVACY = "app_switch_privacy_enabled"
    private const val KEY_HIDDEN_FOLDERS = "secret_vault_folder_ids"
    private const val KEY_HIDDEN_FILES = "secret_vault_file_keys"

    private val MAGIC_HEADER = "TDE2E1".toByteArray(Charsets.US_ASCII) // 6 bytes
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val GCM_TAG_BITS = 128
    private const val PBKDF2_ITERATIONS = 65536
    const val E2E_EXTENSION = ".tde2e"

    private val _isSecretVaultUnlocked = MutableStateFlow(false)
    val isSecretVaultUnlocked: StateFlow<Boolean> = _isSecretVaultUnlocked.asStateFlow()

    private val _hiddenFolderIds = MutableStateFlow<Set<String>>(emptySet())
    val hiddenFolderIds: StateFlow<Set<String>> = _hiddenFolderIds.asStateFlow()

    private val _hiddenFileKeys = MutableStateFlow<Set<String>>(emptySet())
    val hiddenFileKeys: StateFlow<Set<String>> = _hiddenFileKeys.asStateFlow()

    private val _isAppSwitchPrivacyEnabled = MutableStateFlow(true)
    val isAppSwitchPrivacyEnabled: StateFlow<Boolean> = _isAppSwitchPrivacyEnabled.asStateFlow()

    private val _isE2EEnabled = MutableStateFlow(false)
    val isE2EEnabled: StateFlow<Boolean> = _isE2EEnabled.asStateFlow()

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _hiddenFolderIds.value = prefs.getStringSet(KEY_HIDDEN_FOLDERS, emptySet())?.toSet() ?: emptySet()
        _hiddenFileKeys.value = prefs.getStringSet(KEY_HIDDEN_FILES, emptySet())?.toSet() ?: emptySet()
        _isAppSwitchPrivacyEnabled.value = prefs.getBoolean(KEY_APP_SWITCH_PRIVACY, true)
        _isE2EEnabled.value = prefs.getBoolean(KEY_E2E_ENABLED, false)
        initialized = true
    }

    // -------------------------------------------------------------------------
    // #15 Per-File End-to-End AES-256-GCM Encryption
    // -------------------------------------------------------------------------

    fun isE2EEncryptionEnabled(context: Context): Boolean {
        init(context)
        return _isE2EEnabled.value
    }

    fun setE2EEncryptionEnabled(context: Context, enabled: Boolean) {
        init(context)
        _isE2EEnabled.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_E2E_ENABLED, enabled).apply()
    }

    fun getDefaultE2EPassphrase(context: Context): String {
        return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_E2E_PASSPHRASE, "") ?: ""
    }

    fun setDefaultE2EPassphrase(context: Context, passphrase: String) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_E2E_PASSPHRASE, passphrase).apply()
    }

    fun hasE2EPassphrase(context: Context): Boolean = getDefaultE2EPassphrase(context).isNotBlank()

    fun isEncryptedE2EFile(fileName: String): Boolean =
        fileName.endsWith(E2E_EXTENSION, ignoreCase = true)

    fun originalNameFromE2E(fileName: String): String =
        if (isEncryptedE2EFile(fileName)) fileName.dropLast(E2E_EXTENSION.length) else fileName

    private fun deriveAes256Key(passphrase: String, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        val keyBytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(keyBytes, "AES")
    }

    fun encryptFileE2E(sourceFile: File, destFile: File, passphrase: String): Boolean {
        if (!sourceFile.exists() || passphrase.isBlank()) return false
        return try {
            val rng = SecureRandom()
            val salt = ByteArray(SALT_LEN).also { rng.nextBytes(it) }
            val iv = ByteArray(IV_LEN).also { rng.nextBytes(it) }
            val key = deriveAes256Key(passphrase, salt)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))

            destFile.parentFile?.mkdirs()
            FileOutputStream(destFile).use { fos ->
                fos.write(MAGIC_HEADER)
                fos.write(salt)
                fos.write(iv)
                FileInputStream(sourceFile).use { fis ->
                    val buf = ByteArray(64 * 1024)
                    var read: Int
                    while (fis.read(buf).also { read = it } != -1) {
                        val enc = cipher.update(buf, 0, read)
                        if (enc != null && enc.isNotEmpty()) fos.write(enc)
                    }
                    val finalBytes = cipher.doFinal()
                    if (finalBytes != null && finalBytes.isNotEmpty()) fos.write(finalBytes)
                }
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            destFile.delete()
            false
        }
    }

    fun decryptFileE2E(encryptedFile: File, destFile: File, passphrase: String): Boolean {
        if (!encryptedFile.exists() || passphrase.isBlank()) return false
        return try {
            FileInputStream(encryptedFile).use { fis ->
                val header = ByteArray(MAGIC_HEADER.size)
                if (fis.read(header) != MAGIC_HEADER.size || !header.contentEquals(MAGIC_HEADER)) {
                    return false
                }
                val salt = ByteArray(SALT_LEN)
                val iv = ByteArray(IV_LEN)
                if (fis.read(salt) != SALT_LEN || fis.read(iv) != IV_LEN) return false

                val key = deriveAes256Key(passphrase, salt)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))

                destFile.parentFile?.mkdirs()
                FileOutputStream(destFile).use { fos ->
                    val buf = ByteArray(64 * 1024)
                    var read: Int
                    while (fis.read(buf).also { read = it } != -1) {
                        val dec = cipher.update(buf, 0, read)
                        if (dec != null && dec.isNotEmpty()) fos.write(dec)
                    }
                    val finalBytes = cipher.doFinal()
                    if (finalBytes != null && finalBytes.isNotEmpty()) fos.write(finalBytes)
                }
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            destFile.delete()
            false
        }
    }

    // -------------------------------------------------------------------------
    // #16 Biometric / PIN Locked "Secret Cloud Vault"
    // -------------------------------------------------------------------------

    fun unlockSecretVault() {
        _isSecretVaultUnlocked.value = true
    }

    fun lockSecretVault() {
        _isSecretVaultUnlocked.value = false
    }

    fun hideFolderInVault(context: Context, folderId: String) {
        init(context)
        val updated = _hiddenFolderIds.value + folderId
        _hiddenFolderIds.value = updated
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putStringSet(KEY_HIDDEN_FOLDERS, updated).apply()
    }

    fun unhideFolderFromVault(context: Context, folderId: String) {
        init(context)
        val updated = _hiddenFolderIds.value - folderId
        _hiddenFolderIds.value = updated
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putStringSet(KEY_HIDDEN_FOLDERS, updated).apply()
    }

    fun hideFileInVault(context: Context, key: String) {
        init(context)
        val updated = _hiddenFileKeys.value + key
        _hiddenFileKeys.value = updated
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putStringSet(KEY_HIDDEN_FILES, updated).apply()
    }

    fun unhideFileFromVault(context: Context, key: String) {
        init(context)
        val updated = _hiddenFileKeys.value - key
        _hiddenFileKeys.value = updated
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putStringSet(KEY_HIDDEN_FILES, updated).apply()
    }

    fun isFolderHidden(folderId: String, folderName: String = ""): Boolean {
        if (_isSecretVaultUnlocked.value) return false
        return folderId in _hiddenFolderIds.value || folderName.startsWith(".vault_", ignoreCase = true)
    }

    fun isFileHidden(fileItem: FileItem): Boolean {
        if (_isSecretVaultUnlocked.value) return false
        val keys = _hiddenFileKeys.value
        return fileItem.id in keys ||
            fileItem.name in keys ||
            fileItem.path in keys ||
            fileItem.name.startsWith(".vault_", ignoreCase = true)
    }

    fun isMediaHidden(path: String, name: String): Boolean {
        if (_isSecretVaultUnlocked.value) return false
        val keys = _hiddenFileKeys.value
        return path in keys || name in keys || name.startsWith(".vault_", ignoreCase = true)
    }

    // -------------------------------------------------------------------------
    // #17 App-Switch Privacy Blur (FLAG_SECURE + Recents Shield)
    // -------------------------------------------------------------------------

    fun isAppSwitchPrivacyEnabled(context: Context): Boolean {
        init(context)
        return _isAppSwitchPrivacyEnabled.value
    }

    fun setAppSwitchPrivacyEnabled(context: Context, enabled: Boolean) {
        init(context)
        _isAppSwitchPrivacyEnabled.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_APP_SWITCH_PRIVACY, enabled).apply()
    }
}
