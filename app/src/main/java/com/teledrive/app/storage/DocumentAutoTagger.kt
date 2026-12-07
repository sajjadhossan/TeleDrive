package com.teledrive.app.storage

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject
import java.io.File

/**
 * DocumentAutoTagger — AI-style keyword-based automatic document categorization
 * Maps file names and content keywords to smart categories with colored badges
 */
object DocumentAutoTagger {

    enum class DocCategory(
        val label: String,
        val emoji: String,
        val colorHex: Long,
        val keywords: List<String>
    ) {
        NID("জাতীয় পরিচয়পত্র", "🪪", 0xFF3B82F6, listOf(
            "nid", "national", "identity", "voter", "jatiya", "parichay", "জাতীয়", "পরিচয়"
        )),
        PASSPORT("পাসপোর্ট", "🛂", 0xFF8B5CF6, listOf(
            "passport", "visa", "travel", "mrz", "পাসপোর্ট", "ভিসা"
        )),
        MEDICAL("মেডিকেল", "🏥", 0xFFEF4444, listOf(
            "medical", "prescription", "doctor", "hospital", "medicine", "report", "blood",
            "test", "lab", "health", "patient", "ডাক্তার", "হাসপাতাল", "প্রেসক্রিপশন", "রিপোর্ট"
        )),
        EDUCATION("শিক্ষা সনদ", "🎓", 0xFF10B981, listOf(
            "certificate", "degree", "transcript", "result", "mark", "school", "college",
            "university", "ssc", "hsc", "bsc", "msc", "admit", "roll", "সনদ", "শিক্ষা",
            "পরীক্ষা", "ফলাফল", "মার্কশিট"
        )),
        BILL("বিল / চালান", "🧾", 0xFFF59E0B, listOf(
            "bill", "invoice", "receipt", "payment", "electricity", "gas", "water", "phone",
            "internet", "utility", "বিল", "চালান", "পরিশোধ", "বিদ্যুৎ", "পানি", "গ্যাস"
        )),
        CONTRACT("চুক্তিপত্র", "📋", 0xFF6366F1, listOf(
            "contract", "agreement", "deed", "legal", "sign", "lease", "rent", "property",
            "চুক্তি", "দলিল", "আইন", "ইজারা", "ভাড়া", "জমি"
        )),
        RECEIPT("রসিদ", "🧾", 0xFFEC4899, listOf(
            "receipt", "voucher", "ticket", "purchase", "buy", "shop", "store", "রসিদ",
            "ভাউচার", "টিকেট", "কেনাকাটা"
        )),
        BIRTH_CERT("জন্ম নিবন্ধন", "👶", 0xFF06B6D4, listOf(
            "birth", "certificate", "জন্ম", "নিবন্ধন", "জন্মনিবন্ধন"
        )),
        BANK("ব্যাংক দলিল", "🏦", 0xFF0EA5E9, listOf(
            "bank", "account", "statement", "cheque", "check", "transfer", "loan",
            "ব্যাংক", "একাউন্ট", "স্টেটমেন্ট", "চেক", "লোন", "ঋণ"
        )),
        OTHER("সাধারণ", "📄", 0xFF6B7280, listOf())
    }

    private const val PREF_NAME = "doc_auto_tags"
    private const val KEY_TAGS = "file_tags_map"

    private fun getPrefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    /**
     * Auto-detect category from file name and return DocCategory
     */
    fun detectCategory(file: File): DocCategory {
        val nameLower = file.nameWithoutExtension.lowercase()
        val parentLower = file.parentFile?.name?.lowercase() ?: ""
        val combined = "$nameLower $parentLower"

        for (cat in DocCategory.values()) {
            if (cat == DocCategory.OTHER) continue
            if (cat.keywords.any { kw -> combined.contains(kw) }) {
                return cat
            }
        }
        return DocCategory.OTHER
    }

    /**
     * Save a manual or auto-detected tag for a file path
     */
    fun saveTag(context: Context, filePath: String, category: DocCategory) {
        val prefs = getPrefs(context)
        val jsonStr = prefs.getString(KEY_TAGS, "{}") ?: "{}"
        val json = try { JSONObject(jsonStr) } catch (e: Exception) { JSONObject() }
        json.put(filePath, category.name)
        prefs.edit().putString(KEY_TAGS, json.toString()).apply()
    }

    /**
     * Get saved/auto tag for a file. Auto-detect if not saved.
     */
    fun getTag(context: Context, file: File): DocCategory {
        val prefs = getPrefs(context)
        val jsonStr = prefs.getString(KEY_TAGS, "{}") ?: "{}"
        val json = try { JSONObject(jsonStr) } catch (e: Exception) { JSONObject() }

        if (json.has(file.absolutePath)) {
            val saved = json.optString(file.absolutePath)
            return try { DocCategory.valueOf(saved) } catch (e: Exception) { detectCategory(file) }
        }

        // Auto-detect and cache
        val detected = detectCategory(file)
        json.put(file.absolutePath, detected.name)
        prefs.edit().putString(KEY_TAGS, json.toString()).apply()
        return detected
    }

    /**
     * Re-tag all files in a directory
     */
    fun autoTagDirectory(context: Context, dir: File): Map<String, DocCategory> {
        val result = mutableMapOf<String, DocCategory>()
        dir.walkTopDown().filter { it.isFile }.forEach { file ->
            val cat = getTag(context, file)
            result[file.absolutePath] = cat
        }
        return result
    }

    /**
     * Get all files in a vault grouped by category
     */
    fun getFilesByCategory(context: Context, dir: File): Map<DocCategory, List<File>> {
        val groups = mutableMapOf<DocCategory, MutableList<File>>()
        for (cat in DocCategory.values()) groups[cat] = mutableListOf()

        dir.walkTopDown().filter { it.isFile }.forEach { file ->
            val cat = getTag(context, file)
            groups[cat]?.add(file)
        }
        return groups.filterValues { it.isNotEmpty() }
    }
}
