package com.eggfine.hypergo.data

import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings
import com.eggfine.hypergo.hook.core.SystemModulesConfig

/** The settings the hooked apps were started with, as opposed to the ones stored now. */
data class RunningConfig(
    val system: SystemModulesConfig = SystemModulesConfig(),
    /** Whether System UI was started while HyperGO was switched on. */
    val systemUiHooked: Boolean = true
)

/**
 * Remembers which settings the hooked apps have already picked up, so that the list of pending
 * restarts survives leaving a page and closing HyperGO.
 *
 * It lives in its own file: it describes this phone's current state and must not end up in backups.
 */
class RunningConfigStore(private val context: Context) {
    private val store: SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    /**
     * Returns the stored state, or adopts [current] when the phone was restarted since the last
     * launch: every host process then started with the settings as they are now.
     */
    fun load(current: SystemModulesConfig, moduleEnabled: Boolean): RunningConfig {
        val boot = bootCount()
        if (store.contains(KEY_BOOT_COUNT) && store.getInt(KEY_BOOT_COUNT, -1) == boot) {
            return RunningConfig(
                system = SystemModulesConfig.fromPreferences(store),
                systemUiHooked = store.getBoolean(KEY_SYSTEM_UI_HOOKED, true)
            )
        }
        val firstLaunch = !store.contains(KEY_BOOT_COUNT)
        return startedWith(current, moduleEnabled).also {
            save(it)
            store.edit().putBoolean(KEY_UNCONFIRMED, firstLaunch).apply()
        }
    }

    fun save(running: RunningConfig) {
        val editor = store.edit()
        running.system.writeTo(editor)
        editor.putBoolean(KEY_SYSTEM_UI_HOOKED, running.systemUiHooked)
        editor.putInt(KEY_BOOT_COUNT, bootCount())
        editor.apply()
    }

    /**
     * Called once the framework is connected. After a reinstall the first launch only sees default
     * values; the framework still holds the settings the hosts really run with, so take those over.
     */
    fun confirmWithFramework(system: SystemModulesConfig, moduleEnabled: Boolean, pulledFromFramework: Boolean) {
        if (!store.getBoolean(KEY_UNCONFIRMED, true)) return
        if (pulledFromFramework) save(startedWith(system, moduleEnabled))
        store.edit().putBoolean(KEY_UNCONFIRMED, false).apply()
    }

    private fun bootCount(): Int =
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)

    companion object {
        private const val FILE_NAME = "hypergo_running_state"
        private const val KEY_BOOT_COUNT = "running_boot_count"
        private const val KEY_SYSTEM_UI_HOOKED = "running_system_ui_hooked"
        private const val KEY_UNCONFIRMED = "running_unconfirmed"

        /** Nothing is hooked in processes that start while HyperGO is switched off. */
        fun startedWith(system: SystemModulesConfig, moduleEnabled: Boolean): RunningConfig =
            RunningConfig(
                system = if (moduleEnabled) system else SystemModulesConfig(),
                systemUiHooked = moduleEnabled
            )
    }
}
