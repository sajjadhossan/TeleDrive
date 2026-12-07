package com.teledrive.app.security

import android.content.Context
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

object PrivateVaultManager {
    private const val VAULT_FOLDER = ".teledrive_secret_vault"
    // 256-bit AES master key derivation
    private val AES_KEY_BYTES = byteArrayOf(
        0x54, 0x65, 0x6c, 0x65, 0x44, 0x72, 0x69, 0x76,
        0x65, 0x53, 0x65, 0x63, 0x72, 0x65, 0x74, 0x56,
        0x61, 0x75, 0x6c, 0x74, 0x32, 0x30, 0x32, 0x36,
        0x41, 0x45, 0x53, 0x32, 0x35, 0x36, 0x21, 0x23
    )
    private val IV_BYTES = byteArrayOf(
        0x10, 0x11, 0x12, 0x13, 0x14, 0x15, 0x16, 0x17,
        0x18, 0x19, 0x1a, 0x1b, 0x1c, 0x1d, 0x1e, 0x1f
    )

    fun getVaultDir(context: Context): File {
        val dir = File(context.filesDir, VAULT_FOLDER)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun encryptFileToVault(context: Context, sourceFile: File): File? {
        return try {
            val vaultDir = getVaultDir(context)
            val encryptedFile = File(vaultDir, "${sourceFile.name}.tdenc")

            val key = SecretKeySpec(AES_KEY_BYTES, "AES")
            val iv = IvParameterSpec(IV_BYTES)
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.ENCRYPT_MODE, key, iv)

            FileInputStream(sourceFile).use { input ->
                CipherOutputStream(FileOutputStream(encryptedFile), cipher).use { output ->
                    input.copyTo(output)
                }
            }
            encryptedFile
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun decryptFileFromVault(context: Context, encryptedFile: File, outputFile: File): Boolean {
        return try {
            val key = SecretKeySpec(AES_KEY_BYTES, "AES")
            val iv = IvParameterSpec(IV_BYTES)
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, key, iv)

            CipherInputStream(FileInputStream(encryptedFile), cipher).use { input ->
                FileOutputStream(outputFile).use { output ->
                    input.copyTo(output)
                }
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun listLockedFiles(context: Context): List<File> {
        val dir = getVaultDir(context)
        return dir.listFiles()?.filter { it.extension == "tdenc" } ?: emptyList()
    }
}
