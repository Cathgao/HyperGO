package com.eggfine.hypergo.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.eggfine.hypergo.BuildConfig
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Lossless JSON configuration backup & restore via Storage Access Framework (SAF).
 * Preserves exact preference primitive types (`b`, `i`, `f`, `l`, `s`) and syncs straight to
 * both local SharedPreferences and LSPosed Remote Preferences.
 */
object BackupAndRestoreHelper {

    fun defaultBackupFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "HyperGO_backup_$stamp.json"
    }

    fun exportToUri(context: Context, prefs: HyperGoPreferences, uri: Uri): Result<Int> {
        return runCatching {
            val allMap = prefs.readAllLocalPrefsSnapshot()
            val entriesObj = JSONObject()
            var count = 0
            for ((key, value) in allMap) {
                if (key.startsWith("_hypergo_")) continue
                val entry = JSONObject()
                when (value) {
                    is Boolean -> {
                        entry.put("t", "b")
                        entry.put("v", value)
                    }
                    is Int -> {
                        entry.put("t", "i")
                        entry.put("v", value)
                    }
                    is Float -> {
                        entry.put("t", "f")
                        entry.put("v", value.toDouble())
                    }
                    is Long -> {
                        entry.put("t", "l")
                        entry.put("v", value)
                    }
                    is String -> {
                        entry.put("t", "s")
                        entry.put("v", value)
                    }
                    else -> continue
                }
                entriesObj.put(key, entry)
                count++
            }

            val root = JSONObject().apply {
                put("schema", 1)
                put("app", "HyperGO")
                put("versionName", BuildConfig.VERSION_NAME)
                put("versionCode", BuildConfig.VERSION_CODE)
                put("exportedAt", System.currentTimeMillis())
                put("entries", entriesObj)
            }

            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(root.toString(2).toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: error(context.getString(R.string.backup_open_output_failed))
            count
        }
    }

    /** Reads and checks a backup without changing anything. */
    fun readFromUri(context: Context, uri: Uri): Result<BackupContent> = runCatching {
        val raw = context.contentResolver.openInputStream(uri)?.use {
            it.bufferedReader(Charsets.UTF_8).readText()
        } ?: error(context.getString(R.string.backup_read_failed))

        val root = JSONObject(raw)
        val entries = root.optJSONObject("entries") ?: error(context.getString(R.string.backup_missing_entries))
        val values = LinkedHashMap<String, Any>()
        for (key in entries.keys()) {
            if (key.startsWith("_hypergo_")) continue
            val entry = entries.optJSONObject(key) ?: continue
            values[key] = when (entry.optString("t")) {
                "b" -> entry.optBoolean("v")
                "i" -> entry.optInt("v")
                "f" -> entry.optDouble("v").toFloat()
                "l" -> entry.optLong("v")
                "s" -> entry.optString("v")
                else -> continue
            }
        }
        if (values.isEmpty()) error(context.getString(R.string.backup_missing_entries))
        BackupContent(values = values, exportedAt = root.optLong("exportedAt"))
    }

    /** Overwrites the stored settings with [backup]; settings it does not contain stay as they are. */
    fun apply(prefs: HyperGoPreferences, backup: BackupContent) {
        val local = prefs.getLocalPreferences().edit().putAll(backup.values)
        // An older backup names only the component family, see HyperGoPreferences.theme.
        if (HyperGoPreferences.KEY_UI_STYLE in backup.values && HyperGoPreferences.KEY_APP_THEME !in backup.values) {
            local.remove(HyperGoPreferences.KEY_APP_THEME)
        }
        local.apply()
        val remoteEditor = HyperGoApp.getRemotePrefsOrNull()?.edit()
        if (remoteEditor != null) {
            remoteEditor.putAll(backup.values).apply()
            prefs.clearNeedsRemoteSync()
        } else {
            prefs.markNeedsRemoteSync()
        }
    }

    private fun SharedPreferences.Editor.putAll(values: Map<String, Any>): SharedPreferences.Editor {
        for ((key, value) in values) {
            when (value) {
                is Boolean -> putBoolean(key, value)
                is Int -> putInt(key, value)
                is Float -> putFloat(key, value)
                is Long -> putLong(key, value)
                is String -> putString(key, value)
            }
        }
        return this
    }
}

/** The settings in a backup file, by preference key. */
class BackupContent(
    val values: Map<String, Any>,
    /** When it was exported, or 0 when the file does not say. */
    val exportedAt: Long
)

/** Read-only preferences over a map, so a backup can be compared before it is applied. */
internal class MapPreferences(private val values: Map<String, Any?>) : SharedPreferences {
    override fun getAll(): Map<String, *> = values
    override fun contains(key: String): Boolean = key in values
    override fun getString(key: String, defValue: String?): String? = values[key] as? String ?: defValue
    override fun getInt(key: String, defValue: Int): Int = values[key] as? Int ?: defValue
    override fun getLong(key: String, defValue: Long): Long = values[key] as? Long ?: defValue
    override fun getFloat(key: String, defValue: Float): Float = values[key] as? Float ?: defValue
    override fun getBoolean(key: String, defValue: Boolean): Boolean = values[key] as? Boolean ?: defValue

    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String, defValues: Set<String>?): Set<String>? =
        values[key] as? Set<String> ?: defValues

    override fun edit(): SharedPreferences.Editor = throw UnsupportedOperationException()
    override fun registerOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?
    ) = Unit

    override fun unregisterOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?
    ) = Unit
}
