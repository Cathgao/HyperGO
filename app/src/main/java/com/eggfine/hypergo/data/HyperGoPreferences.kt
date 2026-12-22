package com.eggfine.hypergo.data

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.StringRes
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.PrefKeys
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig

enum class UiStyle(@StringRes val labelRes: Int, @StringRes val descriptionRes: Int) {
    MIUIX(R.string.miuix_hyperos_style, R.string.hyperos_visual_language_and_interactions),
    NATIVE(R.string.native_material_3, R.string.androids_material_you_dynamic_colors)
}

enum class ThemeMode(@StringRes val labelRes: Int) {
    SYSTEM(R.string.follow_system),
    LIGHT(R.string.light),
    DARK(R.string.dark)
}

class HyperGoPreferences(context: Context) {
    private val localPrefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(LOCAL_PREFS_NAME, Context.MODE_PRIVATE)

    var uiStyle: UiStyle
        get() {
            val name = localPrefs.getString(KEY_UI_STYLE, UiStyle.MIUIX.name)
            return UiStyle.entries.firstOrNull { it.name == name } ?: UiStyle.MIUIX
        }
        set(value) {
            localPrefs.edit().putString(KEY_UI_STYLE, value.name).apply()
        }

    var themeMode: ThemeMode
        get() {
            val name = localPrefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
            return ThemeMode.entries.firstOrNull { it.name == name } ?: ThemeMode.SYSTEM
        }
        set(value) {
            localPrefs.edit().putString(KEY_THEME_MODE, value.name).apply()
        }

    var predictiveBackEnabled: Boolean
        get() = localPrefs.getBoolean(KEY_PREDICTIVE_BACK_ENABLED, false)
        set(value) {
            localPrefs.edit().putBoolean(KEY_PREDICTIVE_BACK_ENABLED, value).apply()
        }

    var moduleEnabled: Boolean
        get() = HyperGoApp.readRemoteBoolean(PrefKeys.MODULE_ENABLED, true)
            ?: localPrefs.getBoolean(PrefKeys.MODULE_ENABLED, true)
        set(value) {
            localPrefs.edit().putBoolean(PrefKeys.MODULE_ENABLED, value).apply()
            if (!HyperGoApp.writeRemoteBoolean(PrefKeys.MODULE_ENABLED, value)) {
                markNeedsRemoteSync()
            }
        }

    var debugLogEnabled: Boolean
        get() = HyperGoApp.readRemoteBoolean(PrefKeys.DEBUG_LOG_ENABLED, false)
            ?: localPrefs.getBoolean(PrefKeys.DEBUG_LOG_ENABLED, false)
        set(value) {
            localPrefs.edit().putBoolean(PrefKeys.DEBUG_LOG_ENABLED, value).apply()
            if (!HyperGoApp.writeRemoteBoolean(PrefKeys.DEBUG_LOG_ENABLED, value)) {
                markNeedsRemoteSync()
            }
        }

    fun readStatusBarConfig(): StatusBarConfig {
        val remote = HyperGoApp.readRemoteStatusBarConfig()
        if (remote != null && !needsRemoteSync()) {
            val editor = localPrefs.edit()
            remote.writeTo(editor)
            editor.apply()
            return remote
        }
        return StatusBarConfig.fromPreferences(localPrefs)
    }

    fun saveStatusBarConfig(config: StatusBarConfig) {
        val editor = localPrefs.edit()
        config.writeTo(editor)
        editor.apply()
        if (!HyperGoApp.writeRemoteStatusBarConfig(config)) {
            markNeedsRemoteSync()
        }
    }

    fun readSystemConfig(): SystemModulesConfig {
        val remote = HyperGoApp.readRemoteSystemConfig()
        if (remote != null && !needsRemoteSync()) {
            val editor = localPrefs.edit()
            remote.writeTo(editor)
            editor.apply()
            return remote
        }
        return SystemModulesConfig.fromPreferences(localPrefs)
    }

    fun saveSystemConfig(config: SystemModulesConfig) {
        val editor = localPrefs.edit()
        config.writeTo(editor)
        editor.apply()
        if (!HyperGoApp.writeRemoteSystemConfig(config)) {
            markNeedsRemoteSync()
        }
    }

    /** Whether the user already agreed to the risk called [key]; every risk is explained once. */
    fun isRiskAccepted(key: String): Boolean = localPrefs.getBoolean(KEY_RISK_ACCEPTED_PREFIX + key, false)

    fun acceptRisk(key: String) {
        localPrefs.edit().putBoolean(KEY_RISK_ACCEPTED_PREFIX + key, true).apply()
    }

    /** Keys of what is pinned to the home page, in order. Like the recent pages, not part of a backup. */
    var pinnedKeys: List<String>
        get() = readList(KEY_PINNED)
        set(value) = writeList(KEY_PINNED, value)

    /** Names of the pages opened last, newest first. */
    var recentPageNames: List<String>
        get() = readList(KEY_RECENT_PAGES)
        set(value) = writeList(KEY_RECENT_PAGES, value)

    private fun readList(key: String): List<String> =
        localPrefs.getString(key, null).orEmpty().split('\n').filter { it.isNotEmpty() }

    private fun writeList(key: String, value: List<String>) {
        localPrefs.edit().putString(key, value.joinToString("\n")).apply()
    }

    fun readAllLocalPrefsSnapshot(): Map<String, Any?> {
        return localPrefs.all.toSortedMap()
    }

    fun getLocalPreferences(): SharedPreferences = localPrefs

    internal fun markNeedsRemoteSync() {
        localPrefs.edit().putBoolean(KEY_NEEDS_REMOTE_SYNC, true).apply()
    }

    internal fun clearNeedsRemoteSync() {
        localPrefs.edit().putBoolean(KEY_NEEDS_REMOTE_SYNC, false).apply()
    }

    private fun needsRemoteSync(): Boolean {
        return localPrefs.getBoolean(KEY_NEEDS_REMOTE_SYNC, false)
    }

    /** Returns true when the framework's settings replaced the local ones. */
    fun syncOnServiceBind(): Boolean {
        val remote = HyperGoApp.getRemotePrefsOrNull() ?: return false
        val hasLocalData = localPrefs.contains("sb_island_always_on") ||
            localPrefs.contains("sb_stacked_enabled") ||
            localPrefs.contains(PrefKeys.MODULE_ENABLED)
        val shouldPushLocal = needsRemoteSync() ||
            (hasLocalData && !remote.getBoolean(KEY_REMOTE_SYNC_MARKER, false))

        if (shouldPushLocal) {
            syncLocalToRemoteIfBound()
            runCatching {
                remote.edit().putBoolean(KEY_REMOTE_SYNC_MARKER, true).apply()
            }
            localPrefs.edit().putBoolean(KEY_NEEDS_REMOTE_SYNC, false).apply()
        } else {
            // Pull authoritative remote values into local mirror
            val editor = localPrefs.edit()
            editor.putBoolean(PrefKeys.MODULE_ENABLED, remote.getBoolean(PrefKeys.MODULE_ENABLED, true))
            editor.putBoolean(PrefKeys.DEBUG_LOG_ENABLED, remote.getBoolean(PrefKeys.DEBUG_LOG_ENABLED, false))
            StatusBarConfig.fromPreferences(remote).writeTo(editor)
            SystemModulesConfig.fromPreferences(remote).writeTo(editor)
            editor.apply()
        }
        return !shouldPushLocal
    }

    fun syncLocalToRemoteIfBound() {
        if (HyperGoApp.xposedService == null) return
        HyperGoApp.writeRemoteBoolean(PrefKeys.MODULE_ENABLED, localPrefs.getBoolean(PrefKeys.MODULE_ENABLED, true))
        HyperGoApp.writeRemoteBoolean(PrefKeys.DEBUG_LOG_ENABLED, localPrefs.getBoolean(PrefKeys.DEBUG_LOG_ENABLED, false))
        HyperGoApp.writeRemoteStatusBarConfig(StatusBarConfig.fromPreferences(localPrefs))
        HyperGoApp.writeRemoteSystemConfig(SystemModulesConfig.fromPreferences(localPrefs))
    }

    companion object {
        private const val LOCAL_PREFS_NAME = "hypergo_ui_prefs"
        private const val KEY_UI_STYLE = "ui_style"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_PREDICTIVE_BACK_ENABLED = "predictive_back_enabled"
        private const val KEY_NEEDS_REMOTE_SYNC = "_hypergo_needs_remote_sync"
        private const val KEY_RISK_ACCEPTED_PREFIX = "_hypergo_risk_accepted_"
        private const val KEY_PINNED = "_hypergo_pinned"
        private const val KEY_RECENT_PAGES = "_hypergo_recent_pages"
        private const val KEY_REMOTE_SYNC_MARKER = "_hypergo_remote_synced_v1"
    }
}
