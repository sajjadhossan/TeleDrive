package com.teledrive.app.storage

import android.content.Context

/**
 * Per-profile settings isolation (Option B).
 *
 * Every value is stored under "<profile>::<key>" in one SharedPreferences
 * file, so folder policies, offload behaviour, appearance and other
 * preferences follow the profile they belong to instead of being global.
 */
object ProfileSettingsStore {
    private const val PREFS_NAME = "teledrive_profile_settings_v1"

    fun sanitize(profile: String): String =
        profile.trim().ifBlank { "default" }.replace(Regex("[^a-zA-Z0-9_.-]"), "_")

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun key(profile: String, name: String) = "${sanitize(profile)}::$name"

    fun contains(context: Context, profile: String, name: String): Boolean =
        prefs(context).contains(key(profile, name))

    fun getString(context: Context, profile: String, name: String, default: String? = null): String? =
        prefs(context).getString(key(profile, name), default)

    fun putString(context: Context, profile: String, name: String, value: String?) {
        val editor = prefs(context).edit()
        if (value == null) editor.remove(key(profile, name)) else editor.putString(key(profile, name), value)
        editor.apply()
    }

    fun getBoolean(context: Context, profile: String, name: String, default: Boolean = false): Boolean =
        prefs(context).getBoolean(key(profile, name), default)

    fun putBoolean(context: Context, profile: String, name: String, value: Boolean) {
        prefs(context).edit().putBoolean(key(profile, name), value).apply()
    }

    fun getInt(context: Context, profile: String, name: String, default: Int = 0): Int =
        prefs(context).getInt(key(profile, name), default)

    fun putInt(context: Context, profile: String, name: String, value: Int) {
        prefs(context).edit().putInt(key(profile, name), value).apply()
    }

    fun getLong(context: Context, profile: String, name: String, default: Long = 0L): Long =
        prefs(context).getLong(key(profile, name), default)

    fun putLong(context: Context, profile: String, name: String, value: Long) {
        prefs(context).edit().putLong(key(profile, name), value).apply()
    }

    fun remove(context: Context, profile: String, name: String) {
        prefs(context).edit().remove(key(profile, name)).apply()
    }

    /** Moves every value of [oldProfile] to [newProfile] (used when a profile is renamed). */
    fun renameProfile(context: Context, oldProfile: String, newProfile: String) {
        val oldPrefix = "${sanitize(oldProfile)}::"
        val newPrefix = "${sanitize(newProfile)}::"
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
                is Float -> editor.putFloat(target, v)
                is Set<*> -> {
                    @Suppress("UNCHECKED_CAST")
                    editor.putStringSet(target, v as Set<String>)
                }
            }
        }
        editor.apply()
    }

    fun clearProfile(context: Context, profile: String) {
        val prefix = "${sanitize(profile)}::"
        val p = prefs(context)
        val editor = p.edit()
        p.all.keys.filter { it.startsWith(prefix) }.forEach { editor.remove(it) }
        editor.apply()
    }

    fun exportProfile(context: Context, profile: String): String {
        val prefix = "${sanitize(profile)}::"
        val root = org.json.JSONObject()
        prefs(context).all.forEach { (key, value) ->
            if (!key.startsWith(prefix)) return@forEach
            val name = key.removePrefix(prefix)
            val entry = org.json.JSONObject()
            when (value) {
                is String -> entry.put("type", "string").put("value", value)
                is Boolean -> entry.put("type", "boolean").put("value", value)
                is Int -> entry.put("type", "int").put("value", value)
                is Long -> entry.put("type", "long").put("value", value)
                is Float -> entry.put("type", "float").put("value", value)
                is Set<*> -> {
                    val arr = org.json.JSONArray()
                    value.filterIsInstance<String>().forEach { arr.put(it) }
                    entry.put("type", "stringset").put("value", arr)
                }
                else -> return@forEach
            }
            root.put(name, entry)
        }
        return root.toString()
    }

    fun importProfile(context: Context, profile: String, json: String): Int {
        val prefix = "${sanitize(profile)}::"
        val root = try {
            org.json.JSONObject(json)
        } catch (_: Exception) {
            return 0
        }
        val p = prefs(context)
        val editor = p.edit()
        p.all.keys.filter { it.startsWith(prefix) }.forEach { editor.remove(it) }
        var imported = 0
        root.keys().forEach { name ->
            val entry = root.optJSONObject(name) ?: return@forEach
            val key = prefix + name
            when (entry.optString("type")) {
                "string" -> editor.putString(key, entry.optString("value"))
                "boolean" -> editor.putBoolean(key, entry.optBoolean("value"))
                "int" -> editor.putInt(key, entry.optInt("value"))
                "long" -> editor.putLong(key, entry.optLong("value"))
                "float" -> editor.putFloat(key, entry.optDouble("value").toFloat())
                "stringset" -> {
                    val arr = entry.optJSONArray("value") ?: org.json.JSONArray()
                    val set = mutableSetOf<String>()
                    for (i in 0 until arr.length()) set.add(arr.optString(i))
                    editor.putStringSet(key, set)
                }
                else -> return@forEach
            }
            imported++
        }
        editor.apply()
        return imported
    }
}
