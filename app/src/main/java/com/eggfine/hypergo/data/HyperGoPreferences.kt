package com.eggfine.hypergo.data

import android.content.Context
import java.time.MonthDay
import android.content.SharedPreferences
import com.eggfine.hypergo.hook.core.PrefKeys
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig

class HyperGoPreferences private constructor(private val localPrefs: SharedPreferences, birthdays: () -> SharedPreferences) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(LOCAL_PREFS_NAME, Context.MODE_PRIVATE),
        { context.applicationContext.getSharedPreferences(BIRTHDAY_PREFS_NAME, Context.MODE_PRIVATE) }
    )

    var theme: AppTheme
        get() = readEnum(KEY_APP_THEME)
            // Older versions stored only the component family.
            ?: if (readEnum<UiStyle>(KEY_UI_STYLE) == UiStyle.NATIVE) AppTheme.MATERIAL else AppTheme.GLASS
        set(value) {
            localPrefs.edit().putString(KEY_APP_THEME, value.name).remove(KEY_UI_STYLE).apply()
        }

    /** The light the user chose for [theme]; each theme keeps its own. */
    fun readAppearance(theme: AppTheme = this.theme): Appearance {
        val default = Appearance.defaultFor(theme)
        return when (theme) {
            AppTheme.GLASS -> default.copy(effect = readEnum(KEY_GLASS_EFFECT) ?: default.effect).withLight(KEY_GLASS_LIGHT)
            AppTheme.CLASSIC -> default.copy(
                effect = readEnum(KEY_CLASSIC_EFFECT) ?: default.effect,
                area = readEnum(KEY_CLASSIC_AREA) ?: default.area
            ).withLight(KEY_CLASSIC_LIGHT)
            AppTheme.MATERIAL -> default
        }
    }

    private fun Appearance.withLight(key: String): Appearance {
        val id = localPrefs.getString(key, null) ?: return this
        return lights.firstOrNull { it.id == id }?.let { with(it) } ?: this
    }

    /** What the user made in the light workshop, the oldest first. Both themes choose from them. */
    var lights: List<CustomLight>
        get() = localPrefs.getString(KEY_LIGHTS, null)?.let(CustomLightCodec::decodeAll).orEmpty()
        set(value) {
            localPrefs.edit().putString(KEY_LIGHTS, CustomLightCodec.encodeAll(value)).apply()
        }

    fun saveAppearance(appearance: Appearance) {
        theme = appearance.theme
        saveLook(appearance)
    }

    /** Stores the look for its theme, which need not be the one in use. */
    fun saveLook(appearance: Appearance) {
        val editor = localPrefs.edit()
        when (appearance.theme) {
            AppTheme.GLASS -> editor
                .putString(KEY_GLASS_EFFECT, appearance.effect.name)
                .putString(KEY_GLASS_LIGHT, appearance.custom?.id.orEmpty())
            AppTheme.CLASSIC -> editor
                .putString(KEY_CLASSIC_EFFECT, appearance.effect.name)
                .putString(KEY_CLASSIC_AREA, appearance.area.name)
                .putString(KEY_CLASSIC_LIGHT, appearance.custom?.id.orEmpty())
            AppTheme.MATERIAL -> Unit
        }
        editor.apply()
    }

    var themeMode: ThemeMode
        get() = readEnum(KEY_THEME_MODE) ?: ThemeMode.SYSTEM
        set(value) {
            localPrefs.edit().putString(KEY_THEME_MODE, value.name).apply()
        }

    var predictiveBackEnabled: Boolean
        get() = localPrefs.getBoolean(KEY_PREDICTIVE_BACK_ENABLED, false)
        set(value) {
            localPrefs.edit().putBoolean(KEY_PREDICTIVE_BACK_ENABLED, value).apply()
        }

    /** The stars of the project on GitHub when they were last asked for. */
    var stars: Int?
        get() = localPrefs.getInt(KEY_STARS, -1).takeIf { it >= 0 }
        set(value) {
            localPrefs.edit().putInt(KEY_STARS, value ?: -1).putLong(KEY_STARS_READ, System.currentTimeMillis()).apply()
        }

    val starsReadAt: Long get() = localPrefs.getLong(KEY_STARS_READ, 0L)

    // Separate from both shared configurations and Android cloud / device transfer backups.
    private val birthdayPrefs by lazy(birthdays)
    var birthday: MonthDay?
        get() = birthdayPrefs.getString("month_day", null)?.let { runCatching { MonthDay.parse(it) }.getOrNull() }
        set(value) {
            birthdayPrefs.edit().putString("month_day", value?.toString()).apply()
        }

    /** Whether the app dresses up on a [Festival]. */
    var festiveEnabled: Boolean
        get() = localPrefs.getBoolean(KEY_FESTIVE, true)
        set(value) {
            localPrefs.edit().putBoolean(KEY_FESTIVE, value).apply()
        }

    var moduleEnabled: Boolean
        get() = Framework.readBoolean(PrefKeys.MODULE_ENABLED, true)
            ?: localPrefs.getBoolean(PrefKeys.MODULE_ENABLED, true)
        set(value) {
            localPrefs.edit().putBoolean(PrefKeys.MODULE_ENABLED, value).apply()
            if (!Framework.writeBoolean(PrefKeys.MODULE_ENABLED, value)) {
                markNeedsRemoteSync()
            }
        }

    var debugLogEnabled: Boolean
        get() = Framework.readBoolean(PrefKeys.DEBUG_LOG_ENABLED, false)
            ?: localPrefs.getBoolean(PrefKeys.DEBUG_LOG_ENABLED, false)
        set(value) {
            localPrefs.edit().putBoolean(PrefKeys.DEBUG_LOG_ENABLED, value).apply()
            if (!Framework.writeBoolean(PrefKeys.DEBUG_LOG_ENABLED, value)) {
                markNeedsRemoteSync()
            }
        }

    fun readStatusBarConfig(): StatusBarConfig {
        val remote = Framework.readStatusBarConfig()
        if (remote != null && !needsRemoteSync()) {
            localPrefs.editChanged(remote::writeTo)
            return remote
        }
        return StatusBarConfig.fromPreferences(localPrefs)
    }

    fun saveStatusBarConfig(config: StatusBarConfig) {
        localPrefs.editChanged(config::writeTo)
        if (!Framework.writeStatusBarConfig(config)) {
            markNeedsRemoteSync()
        }
    }

    fun readSystemConfig(): SystemModulesConfig {
        val remote = Framework.readSystemConfig()
        if (remote != null && !needsRemoteSync()) {
            localPrefs.editChanged(remote::writeTo)
            return remote
        }
        return SystemModulesConfig.fromPreferences(localPrefs)
    }

    fun saveSystemConfig(config: SystemModulesConfig) {
        localPrefs.editChanged(config::writeTo)
        if (!Framework.writeSystemConfig(config)) {
            markNeedsRemoteSync()
        }
    }

    /** Whether HyperGO asks GitHub for a newer version, at most once a day. */
    var updateCheckEnabled: Boolean
        get() = localPrefs.getBoolean(KEY_UPDATE_CHECK, true)
        set(value) {
            localPrefs.edit().putBoolean(KEY_UPDATE_CHECK, value).apply()
        }

    /**
     * Whether HyperGO may ask GitHub for announcements, or `null` until the user decides. It then goes with
     * [updateCheckEnabled]: who does not want one request does not want the other either.
     */
    var announcementsChoice: Boolean?
        get() = if (localPrefs.contains(KEY_ANNOUNCEMENTS)) localPrefs.getBoolean(KEY_ANNOUNCEMENTS, true) else null
        set(value) {
            localPrefs.edit().apply { if (value == null) remove(KEY_ANNOUNCEMENTS) else putBoolean(KEY_ANNOUNCEMENTS, value) }.apply()
        }

    val announcementsEnabled: Boolean get() = announcementsChoice ?: updateCheckEnabled

    /** The file with the announcements as GitHub last sent it. */
    var announcements: String?
        get() = localPrefs.getString(KEY_KNOWN_ANNOUNCEMENTS, null)
        set(value) {
            localPrefs.edit().putString(KEY_KNOWN_ANNOUNCEMENTS, value).apply()
        }

    /** When GitHub was last asked for them, in milliseconds. */
    var lastAnnouncementCheck: Long
        get() = localPrefs.getLong(KEY_LAST_ANNOUNCEMENT_CHECK, 0L)
        set(value) {
            localPrefs.edit().putLong(KEY_LAST_ANNOUNCEMENT_CHECK, value).apply()
        }

    /** The IDs of the announcements that the user has seen. */
    var seenAnnouncements: Set<String>
        get() = readList(KEY_SEEN_ANNOUNCEMENTS).toSet()
        set(value) = writeList(KEY_SEEN_ANNOUNCEMENTS, value.toList())

    var supportRequest: SupportRequest
        get() = SupportRequest.decode(localPrefs.getString(KEY_SUPPORT_REQUEST, null))
        set(value) {
            localPrefs.edit().putString(KEY_SUPPORT_REQUEST, value.encode()).apply()
        }

    /** When GitHub was last asked, in milliseconds. */
    var lastUpdateCheck: Long
        get() = localPrefs.getLong(KEY_LAST_UPDATE_CHECK, 0L)
        set(value) {
            localPrefs.edit().putLong(KEY_LAST_UPDATE_CHECK, value).apply()
        }

    /** The tag of the newest version on GitHub, so that the hint stays between checks. */
    var knownUpdate: String?
        get() = localPrefs.getString(KEY_KNOWN_UPDATE, null)
        set(value) {
            localPrefs.edit().putString(KEY_KNOWN_UPDATE, value).apply()
        }

    var ignoredUpdate: String?
        get() = localPrefs.getString(KEY_IGNORED_UPDATE, null)
        set(value) {
            localPrefs.edit().putString(KEY_IGNORED_UPDATE, value).apply()
        }

    /** Whether the user ever changed a setting of the module. */
    var hasChangedSettings: Boolean
        get() = localPrefs.getBoolean(KEY_HAS_CHANGED_SETTINGS, false)
        set(value) {
            if (value != hasChangedSettings) localPrefs.edit().putBoolean(KEY_HAS_CHANGED_SETTINGS, value).apply()
        }

    /** Whether a root command has worked before, so that another one does not make a prompt appear. */
    var hasUsedRoot: Boolean
        get() = localPrefs.getBoolean(KEY_HAS_USED_ROOT, false)
        set(value) {
            localPrefs.edit().putBoolean(KEY_HAS_USED_ROOT, value).apply()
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

    private inline fun <reified T : Enum<T>> readEnum(key: String): T? =
        localPrefs.getString(key, null)?.let { name -> enumValues<T>().firstOrNull { it.name == name } }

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
        val remote = Framework.remotePrefs ?: return false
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
        if (Framework.service == null) return
        Framework.writeBoolean(PrefKeys.MODULE_ENABLED, localPrefs.getBoolean(PrefKeys.MODULE_ENABLED, true))
        Framework.writeBoolean(PrefKeys.DEBUG_LOG_ENABLED, localPrefs.getBoolean(PrefKeys.DEBUG_LOG_ENABLED, false))
        Framework.writeStatusBarConfig(StatusBarConfig.fromPreferences(localPrefs))
        Framework.writeSystemConfig(SystemModulesConfig.fromPreferences(localPrefs))
    }

    companion object {
        private const val LOCAL_PREFS_NAME = "hypergo_ui_prefs"
        private const val BIRTHDAY_PREFS_NAME = "birthday"

        /** Reads from [prefs] all that a backup has besides the settings of the pages, see [SettingTypes]. */
        internal fun readOwn(prefs: SharedPreferences) {
            val own = HyperGoPreferences(prefs) { prefs }
            own.theme
            AppTheme.entries.forEach(own::readAppearance)
            own.lights
            own.themeMode
            own.predictiveBackEnabled
            own.festiveEnabled
            own.updateCheckEnabled
            own.announcementsChoice
            prefs.getBoolean(PrefKeys.MODULE_ENABLED, true)
            prefs.getBoolean(PrefKeys.DEBUG_LOG_ENABLED, false)
        }

        /** Starts to read the files that the first page needs. */
        fun preload(context: Context) {
            for (name in listOf(LOCAL_PREFS_NAME, BIRTHDAY_PREFS_NAME, RunningConfigStore.FILE_NAME)) context.getSharedPreferences(name, Context.MODE_PRIVATE)
        }

        internal const val KEY_UI_STYLE = "ui_style"
        internal const val KEY_APP_THEME = "app_theme"
        private const val KEY_GLASS_EFFECT = "glass_light_effect"
        private const val KEY_GLASS_LIGHT = "glass_custom_light"
        private const val KEY_CLASSIC_LIGHT = "classic_custom_light"
        internal const val KEY_LIGHTS = "custom_lights"
        private const val KEY_CLASSIC_EFFECT = "classic_light_effect"
        private const val KEY_CLASSIC_AREA = "classic_light_area"
        private const val KEY_UPDATE_CHECK = "update_check_enabled"
        private const val KEY_LAST_UPDATE_CHECK = "_hypergo_last_update_check"
        private const val KEY_KNOWN_UPDATE = "_hypergo_known_update"
        private const val KEY_IGNORED_UPDATE = "_hypergo_ignored_update"
        private const val KEY_ANNOUNCEMENTS = "announcements_enabled"
        private const val KEY_KNOWN_ANNOUNCEMENTS = "_hypergo_known_announcements"
        private const val KEY_LAST_ANNOUNCEMENT_CHECK = "_hypergo_last_announcement_check"
        private const val KEY_SEEN_ANNOUNCEMENTS = "_hypergo_seen_announcements"
        private const val KEY_SUPPORT_REQUEST = "_hypergo_support_request"
        private const val KEY_HAS_USED_ROOT = "_hypergo_has_used_root"
        private const val KEY_HAS_CHANGED_SETTINGS = "_hypergo_has_changed_settings"
        private const val KEY_STARS = "_hypergo_stars"
        private const val KEY_STARS_READ = "_hypergo_stars_read"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_FESTIVE = "festive_enabled"
        private const val KEY_PREDICTIVE_BACK_ENABLED = "predictive_back_enabled"
        private const val KEY_NEEDS_REMOTE_SYNC = "_hypergo_needs_remote_sync"
        private const val KEY_RISK_ACCEPTED_PREFIX = "_hypergo_risk_accepted_"
        private const val KEY_PINNED = "_hypergo_pinned"
        private const val KEY_RECENT_PAGES = "_hypergo_recent_pages"
        private const val KEY_REMOTE_SYNC_MARKER = "_hypergo_remote_synced_v1"
    }
}
