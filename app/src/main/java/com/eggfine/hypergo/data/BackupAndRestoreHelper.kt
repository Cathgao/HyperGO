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

    fun importFromUri(context: Context, prefs: HyperGoPreferences, uri: Uri): Result<Int> {
        return runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.use {
                it.bufferedReader(Charsets.UTF_8).readText()
            } ?: error(context.getString(R.string.backup_read_failed))

            val root = JSONObject(raw)
            val entries = root.optJSONObject("entries") ?: error(context.getString(R.string.backup_missing_entries))
            val localEditor = prefs.getLocalPreferences().edit()
            val remoteEditor: SharedPreferences.Editor? = HyperGoApp.getRemotePrefsOrNull()?.edit()

            var restored = 0
            val keys = entries.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                if (key.startsWith("_hypergo_")) continue
                val obj = entries.optJSONObject(key) ?: continue
                when (obj.optString("t")) {
                    "b" -> {
                        val v = obj.optBoolean("v")
                        localEditor.putBoolean(key, v)
                        remoteEditor?.putBoolean(key, v)
                        restored++
                    }
                    "i" -> {
                        val v = obj.optInt("v")
                        localEditor.putInt(key, v)
                        remoteEditor?.putInt(key, v)
                        restored++
                    }
                    "f" -> {
                        val v = obj.optDouble("v").toFloat()
                        localEditor.putFloat(key, v)
                        remoteEditor?.putFloat(key, v)
                        restored++
                    }
                    "l" -> {
                        val v = obj.optLong("v")
                        localEditor.putLong(key, v)
                        remoteEditor?.putLong(key, v)
                        restored++
                    }
                    "s" -> {
                        val v = obj.optString("v")
                        localEditor.putString(key, v)
                        remoteEditor?.putString(key, v)
                        restored++
                    }
                }
            }
            localEditor.apply()
            if (remoteEditor != null) {
                remoteEditor.apply()
                prefs.clearNeedsRemoteSync()
            } else {
                prefs.markNeedsRemoteSync()
            }
            restored
        }
    }
}
