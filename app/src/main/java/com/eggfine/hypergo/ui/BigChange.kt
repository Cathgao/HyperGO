package com.eggfine.hypergo.ui

import android.content.Context
import android.text.format.DateUtils
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.BackupAndRestoreHelper
import com.eggfine.hypergo.data.BackupContent
import org.json.JSONException
import org.json.JSONObject

/**
 * The last time that many settings changed at once, with the settings from before it. Whether that was a good idea often shows
 * only after the offer to undo is gone.
 */
class BigChange(
    val kind: Kind,
    val preset: HyperGoPreset?,
    /** In milliseconds. */
    val time: Long,
    /** See [read]. Only needed once the user wants to go back. */
    internal val data: String
) {
    enum class Kind { PRESET, IMPORT, RESET_STATUS_BAR, RESET_ALL }

    /** When it was and what it was, like "1 Jan 17:58, before an import". */
    fun describe(context: Context): String {
        val at = DateUtils.formatDateTime(context, time, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME)
        return when (kind) {
            Kind.PRESET -> context.getString(R.string.before_preset, at, preset?.let { context.getString(it.titleRes) } ?: context.getString(R.string.recommended_presets))
            Kind.IMPORT -> context.getString(R.string.before_import, at)
            Kind.RESET_STATUS_BAR -> context.getString(R.string.before_reset_status_bar, at)
            Kind.RESET_ALL -> context.getString(R.string.before_reset_all, at)
        }
    }

    /** All settings from before the change, and then only what it changed. */
    fun read(): Pair<BackupContent, BackupContent>? = try {
        val json = JSONObject(data)
        fun part(name: String) = BackupAndRestoreHelper.parse(json.getJSONObject(name).toString()) ?: BackupContent(emptyMap(), 0L)
        part(BEFORE) to part(AFTER)
    } catch (_: JSONException) {
        null
    }

    companion object {
        private const val BEFORE = "before"
        private const val AFTER = "after"

        /** [settings] are the keys of the settings on the pages. What else is stored is only kept if it changed. */
        fun of(kind: Kind, preset: HyperGoPreset?, time: Long, before: BackupContent, after: BackupContent, settings: Set<String>): BigChange {
            val changed = (before.values.keys + after.values.keys).filterTo(HashSet()) { before.values[it] != after.values[it] }
            val hasOtherWallpapers = before.alive != after.alive
            val data = JSONObject()
                .put(BEFORE, BackupAndRestoreHelper.toJson(before.values.filterKeys { it in settings || it in changed }, if (hasOtherWallpapers) before.alive else emptyMap()))
                .put(AFTER, BackupAndRestoreHelper.toJson(after.values.filterKeys { it in changed }, if (hasOtherWallpapers) after.alive else emptyMap()))
            return BigChange(kind, preset, time, data.toString())
        }
    }
}

/**
 * Keeps the last [BigChange], also while HyperGO is closed. It has a file of its own, as it is not a setting. That one is
 * left out of the backups of the system: it holds what the user typed in, and is of no use on another phone.
 */
internal class BigChangeStore(context: Context) {
    private val store = context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    var last: BigChange?
        get() {
            val kind = BigChange.Kind.entries.firstOrNull { it.name == store.getString(KIND, null) } ?: return null
            val preset = HyperGoPreset.entries.firstOrNull { it.name == store.getString(PRESET, null) }
            return BigChange(kind, preset, store.getLong(TIME, 0L), store.getString(DATA, null) ?: return null)
        }
        set(value) {
            val editor = store.edit()
            if (value == null) {
                editor.clear()
            } else {
                editor.putString(KIND, value.kind.name).putString(PRESET, value.preset?.name).putLong(TIME, value.time).putString(DATA, value.data)
            }
            editor.apply()
        }

    private companion object {
        const val FILE_NAME = "last_big_change"
        const val KIND = "kind"
        const val PRESET = "preset"
        const val TIME = "time"
        const val DATA = "data"
    }
}
