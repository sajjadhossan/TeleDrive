package com.teledrive.app.storage

import android.content.Context
import android.os.Environment
import org.json.JSONObject
import java.io.File

/**
 * Exports / imports a device profile (metadata + per-profile settings + privacy flags)
 * as portable JSON. Security PINs are intentionally never exported.
 */
object ProfileConfigManager {
    private const val VERSION = 1

    fun exportProfile(context: Context, name: String): String {
        DeviceProfileManager.init(context)
        val meta = DeviceProfileManager.getProfiles(context).firstOrNull { it.name == name }
        val root = JSONObject()
        root.put("version", VERSION)
        root.put("name", name)
        root.put("emoji", meta?.emoji ?: "📱")
        root.put("accentColor", meta?.accentColor ?: 0L)
        root.put("themePreset", meta?.themePreset ?: "")
        root.put("hidden", ProfileSecurityManager.isHidden(context, name))
        root.put("decoy", ProfileSecurityManager.getDecoyProfile(context, name))
        root.put("settings", JSONObject(ProfileSettingsStore.exportProfile(context, name)))
        return root.toString(2)
    }

    fun exportToDownloads(context: Context, name: String): File? {
        return try {
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "TeleDrive_Profile_Exports"
            ).apply { mkdirs() }
            val safe = name.replace(Regex("[^a-zA-Z0-9_.-]"), "_").ifBlank { "profile" }
            val file = File(dir, "${safe}_profile.json")
            file.writeText(exportProfile(context, name))
            file
        } catch (_: Exception) {
            null
        }
    }

    fun importProfile(context: Context, json: String): String? {
        return try {
            val root = JSONObject(json)
            val name = root.optString("name").trim().take(32)
            if (name.isBlank()) return null
            DeviceProfileManager.registerKnownProfile(context, name)
            DeviceProfileManager.setProfileEmoji(context, name, root.optString("emoji", "📱"))
            val accent = root.optLong("accentColor", 0L)
            if (accent != 0L) DeviceProfileManager.setProfileAccent(context, name, accent)
            val preset = root.optString("themePreset", "")
            if (preset.isNotBlank()) DeviceProfileManager.setProfileTheme(context, name, preset)
            ProfileSecurityManager.setHidden(context, name, root.optBoolean("hidden", false))
            ProfileSecurityManager.setDecoyProfile(context, name, root.optString("decoy", ""))
            root.optJSONObject("settings")?.let {
                ProfileSettingsStore.importProfile(context, name, it.toString())
            }
            name
        } catch (_: Exception) {
            null
        }
    }
}
