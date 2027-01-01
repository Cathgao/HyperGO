package com.eggfine.hypergo.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.eggfine.hypergo.BuildConfig
import com.eggfine.hypergo.R
import com.eggfine.hypergo.alive.AliveSettings
import org.json.JSONException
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
    private const val MAX_FILE_BYTES = 4 * 1024 * 1024

    fun defaultBackupFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "HyperGO_backup_$stamp.json"
    }

    fun exportToUri(context: Context, prefs: HyperGoPreferences, uri: Uri): Result<Int> = runCatching {
        val alive = AliveSettings.of(context).saved()
        val root = toJson(prefs.readAllLocalPrefsSnapshot(), alive)
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(root.toString(2).toByteArray(Charsets.UTF_8))
            out.flush()
        } ?: error(context.getString(R.string.backup_open_output_failed))
        root.getJSONObject("entries").length() + alive.size
    }

    /** The stored [values] in the form of a backup. */
    fun toJson(values: Map<String, Any?>, alive: Map<String, Any> = emptyMap()): JSONObject = JSONObject().apply {
        put("schema", 1)
        put("app", "HyperGO")
        put("versionName", BuildConfig.VERSION_NAME)
        put("versionCode", BuildConfig.VERSION_CODE)
        put("exportedAt", System.currentTimeMillis())
        put("entries", typed(values))
        // The wallpaper keeps its choices to itself. Older versions pass over them.
        if (alive.isNotEmpty()) put("alive", typed(alive))
    }

    /** What HyperGO only remembers for itself. */
    internal fun isInternal(key: String): Boolean = key.startsWith("_hypergo_")

    /** Each value with its type, as JSON does not tell all of them apart. */
    private fun typed(values: Map<String, Any?>): JSONObject {
        val entriesObj = JSONObject()
        for ((key, value) in values) {
            if (isInternal(key)) continue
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
        }
        return entriesObj
    }

    /** Passes on to [skip] what is not of the type it says. */
    private fun untyped(entries: JSONObject, skip: () -> Unit): Map<String, Any> {
        val values = LinkedHashMap<String, Any>()
        for (key in entries.keys()) {
            if (isInternal(key)) continue
            val entry = entries.optJSONObject(key)
            val value = entry?.opt("v")
            val typed: Any? = when (entry?.optString("t")) {
                "b" -> value as? Boolean
                "i" -> (value as? Number)?.toInt()
                "f" -> (value as? Number)?.toFloat()
                "l" -> (value as? Number)?.toLong()
                "s" -> value as? String
                else -> null
            }
            if (typed != null) values[key] = typed else skip()
        }
        return values
    }

    /** A file that may hold settings; larger ones do not. */
    fun readText(context: Context, uri: Uri): String? = context.contentResolver.openInputStream(uri)?.use { input ->
        val bytes = input.readNBytes(MAX_FILE_BYTES + 1)
        if (bytes.size > MAX_FILE_BYTES) null else String(bytes, Charsets.UTF_8)
    }

    /** The backup in [text], without changing anything; `null` when it is something else. */
    fun parse(text: String): BackupContent? = try {
        val root = JSONObject(text)
        var skipped = 0
        val read = untyped(root.getJSONObject("entries")) { skipped++ }
        val values = SettingTypes.fitting(read)
        val readAlive = root.optJSONObject("alive")?.let { untyped(it) { skipped++ } }.orEmpty()
        val alive = AliveSettings.fitting(readAlive)
        skipped += read.size - values.size + readAlive.size - alive.size
        BackupContent(values, root.optLong("exportedAt"), alive, skipped).takeIf { values.isNotEmpty() || alive.isNotEmpty() }
    } catch (_: JSONException) {
        null
    }

    /** Overwrites the stored settings with [backup]; settings it does not contain stay as they are. */
    fun apply(prefs: HyperGoPreferences, backup: BackupContent) {
        val local = prefs.getLocalPreferences().edit().putAll(backup.values)
        backup.removed.forEach(local::remove)
        // An older backup names only the component family, see HyperGoPreferences.theme.
        if (HyperGoPreferences.KEY_UI_STYLE in backup.values && HyperGoPreferences.KEY_APP_THEME !in backup.values) {
            local.remove(HyperGoPreferences.KEY_APP_THEME)
        }
        local.apply()
        val remote = Framework.remotePrefs
        if (remote != null) {
            remote.editChanged {
                it.putAll(backup.values)
                backup.removed.forEach(it::remove)
            }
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
    val exportedAt: Long,
    /** The choices for the Alive wallpapers. A backup from before does not have them. */
    val alive: Map<String, Any> = emptyMap(),
    /** How many values were left out, as they are not of the type that the setting has. */
    val skipped: Int = 0,
    /** Keys that had no value. Only known for what was kept before a big change; an exported backup does not say. */
    val removed: Set<String> = emptySet()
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
