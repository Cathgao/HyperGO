package com.eggfine.hypergo.ui

import java.time.LocalDateTime
import java.time.MonthDay
import java.io.ByteArrayOutputStream
import java.io.File
import android.graphics.ImageDecoder
import android.graphics.Bitmap
import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eggfine.hypergo.FrameworkStatus
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.ModuleScopes
import com.eggfine.hypergo.data.AppTheme
import com.eggfine.hypergo.data.AppVersion
import com.eggfine.hypergo.data.CustomLight
import com.eggfine.hypergo.data.Festival
import com.eggfine.hypergo.data.Appearance
import com.eggfine.hypergo.data.BackupAndRestoreHelper
import com.eggfine.hypergo.data.BackupContent
import com.eggfine.hypergo.data.DiagnosticTools
import com.eggfine.hypergo.data.HookReports
import com.eggfine.hypergo.data.LogEntry
import com.eggfine.hypergo.data.ModuleLog
import com.eggfine.hypergo.data.Project
import com.eggfine.hypergo.data.ReportExporter
import com.eggfine.hypergo.data.HyperGoPreferences
import com.eggfine.hypergo.data.InstalledRootManager
import com.eggfine.hypergo.data.LauncherIconHelper
import com.eggfine.hypergo.data.RestartResult
import com.eggfine.hypergo.data.RestartScope
import com.eggfine.hypergo.data.RestartTarget
import com.eggfine.hypergo.data.RootRestartHelper
import com.eggfine.hypergo.data.RunningConfig
import com.eggfine.hypergo.data.RunningConfigStore
import com.eggfine.hypergo.data.ThemeMode
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.data.UpdateChecker
import com.eggfine.hypergo.data.UpdateDownload
import com.eggfine.hypergo.data.UpdateDownloader
import com.eggfine.hypergo.data.UpdateException
import com.eggfine.hypergo.hook.core.FrameworkCoreConfig
import com.eggfine.hypergo.hook.core.NetworkSpeedStyle
import com.eggfine.hypergo.hook.core.PrefKeys
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.SafeModeFuse
import com.eggfine.hypergo.hook.core.SignalIconStyle
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemBridge
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.hook.core.WifiIconStyle
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.PendingChanges
import com.eggfine.hypergo.ui.catalog.RiskySetting
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import com.eggfine.hypergo.ui.catalog.SettingEntry
import com.eggfine.hypergo.ui.designsystem.HighlightedRow
import com.eggfine.hypergo.ui.share.ImportDraft
import com.eggfine.hypergo.ui.share.QrCode
import com.eggfine.hypergo.ui.share.ShareDraft
import com.eggfine.hypergo.ui.share.SharePicture
import com.eggfine.hypergo.ui.share.SharedConfigCodec
import com.eggfine.hypergo.ui.share.SharedFiles
import com.eggfine.hypergo.ui.share.Sharing
import com.eggfine.hypergo.ui.share.undoLights
import com.eggfine.hypergo.utils.WifiStaticIpState
import com.eggfine.hypergo.utils.WirelessAdbManager
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class HyperGoTab(@StringRes val labelRes: Int) {
    HOME(R.string.tab_home),
    FEATURES(R.string.tab_features),
    SETTINGS(R.string.tab_settings),
    ABOUT(R.string.tab_about)
}

enum class HyperGoPreset(@StringRes val titleRes: Int, @StringRes val subtitleRes: Int) {
    IPHONE_ISLAND(
        titleRes = R.string.dynamic_island_preset,
        subtitleRes = R.string.dynamic_island_preset_summary
    ),
    HYPEROS4_CONNECT(
        titleRes = R.string.hyperos_4_flagship_connectivity_preset,
        subtitleRes = R.string.hyperos_4_flagship_connectivity_preset_summary
    ),
    HYPER_PURE(
        titleRes = R.string.clean_and_quiet_preset,
        subtitleRes = R.string.clean_and_quiet_preset_summary
    ),
    GEEK_STATUSBAR(
        titleRes = R.string.power_user_status_bar_preset,
        subtitleRes = R.string.power_user_status_bar_preset_summary
    )
}

enum class HyperGoSubPage(@StringRes val titleRes: Int, val flymeDetail: Boolean = false) {
    // Lists of pages, see HomeCategory
    STATUS_BAR(R.string.page_status_bar),
    HOME_GESTURES(R.string.page_home_gestures),
    AI_DEVICES(R.string.page_ai_devices),
    APPS(R.string.page_apps),
    PRIVACY(R.string.page_privacy),
    SYSTEM(R.string.page_system),

    // Status bar
    LAYOUT(R.string.page_layout),
    DUAL_ROW(R.string.page_dual_row),
    FUSED_ICON(R.string.fused_icon),
    ICON_VISIBILITY(R.string.show_icons),
    ICON_ARRANGEMENT(R.string.page_icon_arrangement),
    TAP_GESTURES(R.string.page_tap_gestures),
    CLOCK(R.string.clock),
    FONT(R.string.section_variable_font),
    MOBILE(R.string.page_mobile_signal),
    STACKED_SIGNAL(R.string.two_row_stacked_signal),
    NETWORK_TYPE(R.string.page_network_type),
    WIFI(R.string.page_wifi),
    NET_SPEED(R.string.network_speed),
    BATTERY(R.string.battery),
    BATTERY_INFO(R.string.live_battery_info_temperature_current_power),

    HYPERISLAND(R.string.page_hyperisland),
    NOTIF_CONTROL_CENTER(R.string.notifications_and_control_center),

    // Home screen and gestures
    GESTURE_BAR(R.string.gesture_bar_full_screen_and_floating),
    FLYME(R.string.fly_title),
    BACK_GESTURE(R.string.back_gesture_area_and_haptics),
    AI_KEY(R.string.ai_key),
    SMALL_SCREEN(R.string.small_screen),
    RECENTS(R.string.page_recents),
    FLOATING_WINDOWS(R.string.page_floating_windows),

    // AI and connected devices
    HYPER_AI(R.string.page_hyperai_taplus),
    BLUETOOTH_AUDIO(R.string.page_bluetooth_headsets),
    HYPER_CONNECT(R.string.hyperconnect),
    CARWITH(R.string.carwith),
    REAR_DISPLAY(R.string.page_rear_display),

    // Apps and installation
    INSTALL(R.string.page_install_restrictions),
    PACKAGE_INSTALLER(R.string.package_installer),
    ADS(R.string.page_ads),
    APP_STORE(R.string.page_app_store),
    UPDATER(R.string.app_system_updates),
    BROWSER(R.string.page_browser_downloads),
    THEMES(R.string.themes),
    FONT_WORKSHOP(R.string.page_font_workshop),

    // Privacy and security
    ANTI_FRAUD(R.string.page_anti_fraud),
    PERMISSIONS(R.string.page_permissions),
    LOCK_PRIVACY(R.string.page_lock_privacy),

    // System
    DISPLAY_SOUND(R.string.page_display_sound),
    BACKGROUND(R.string.page_background),
    WIRELESS_DEBUGGING(R.string.page_wireless_debugging),
    CALLS_MESSAGES(R.string.page_calls_messages),
    SIM_NFC(R.string.page_sim_nfc),
    KEYBOARD(R.string.page_keyboards),
    FILES_BACKUP(R.string.page_files_backup),
    SHARE_SEARCH(R.string.page_share_search),
    SYSTEM_SETTINGS(R.string.page_settings_app),
    MY_DEVICE(R.string.page_my_device),

    // Opened from the settings tab
    APPEARANCE(R.string.appearance),
    LIGHT_WORKSHOP(R.string.page_light_workshop),
    SCOPE_HOT_RELOAD(R.string.scopes_and_hot_reload),
    DIAGNOSTICS_LOGS(R.string.page_run_record),
    FULL_LOG(R.string.run_export_log),
    ADVANCED_TOOLS(R.string.page_advanced_tools),
    SHARE_SETTINGS(R.string.page_share_settings),
    IMPORT_SETTINGS(R.string.page_import_settings),

    /** Everything that differs from the defaults, across all pages. */
    MODIFIED(R.string.page_modified_settings),

    // Separate back-stack destinations. The existing FLYME entry still owns sharing and reset.
    FLYME_MBACK(R.string.mback_title, true),
    FLYME_INDEX(R.string.fly_index, true),
    FLYME_HOVER(R.string.fly_hover, true),
    FLYME_CORNER(R.string.fly_corner, true),
    FLYME_LIGHT(R.string.fly_light, true),
    FLYME_WINDOWS(R.string.fly_window, true),
    FLYME_STYLE(R.string.fly_style, true),
    FLYME_ALIVE(R.string.alive_title, true),
    FLYME_ALIVE_ALL(R.string.alive_title, true),
    FLYME_ICONS(R.string.fly_icons, true)
}

/** The module log as far as it can be read. */
sealed interface FullLog {
    data object Loading : FullLog
    data object NeedsRoot : FullLog
    data class Entries(val list: List<LogEntry>) : FullLog
}

/** The name the phone shows for an app. */
internal fun Context.nameOf(packageName: String): String = runCatching {
    packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
}.getOrDefault(packageName)

/** A short message at the bottom of the screen, optionally with an undo button. */
data class HyperGoMessage(val text: String, val canUndo: Boolean = false)

/** A switch that was turned on for the first time and waits for the user to accept its risk. */
data class RiskPrompt(val setting: RiskySetting)

/** A light while it is in the light workshop. Nothing is stored before the user saves it. */
data class LightDraft(
    val light: CustomLight,
    /** How it was when the workshop was opened. */
    val start: CustomLight,
    val isNew: Boolean,
    val prompt: Prompt? = null
) {
    enum class Prompt { NAME, DISCARD }

    val isChanged: Boolean get() = light != start
}

/** The home page has room for this many recent pages. */
internal const val RECENT_PAGES_ON_HOME = 4

/** Pages that most people come for, the most popular first. More than fit, as opened ones are left out. */
private val SUGGESTED_PAGES = listOf(
    HyperGoSubPage.CLOCK,
    HyperGoSubPage.GESTURE_BAR,
    HyperGoSubPage.BATTERY,
    HyperGoSubPage.ADS,
    HyperGoSubPage.DUAL_ROW,
    HyperGoSubPage.FUSED_ICON,
    HyperGoSubPage.INSTALL,
    HyperGoSubPage.FLOATING_WINDOWS,
    HyperGoSubPage.NET_SPEED
)

data class HyperGoUiState(
    val appearance: Appearance = Appearance(),
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** What today is, whether or not the app shows it. */
    val today: Festival? = null,
    val birthday: MonthDay? = null,
    val holidayNumber: Int = 0,
    val yearEnd: Boolean = false,
    val festiveEnabled: Boolean = true,
    val predictiveBackEnabled: Boolean = false,
    val selectedTab: HyperGoTab = HyperGoTab.HOME,
    /** Opened pages, the visible one last. */
    val pageStack: List<HyperGoSubPage> = emptyList(),
    val isSearching: Boolean = false,
    val searchQuery: String = "",
    val moduleEnabled: Boolean = true,
    val debugLogEnabled: Boolean = false,
    val statusBar: StatusBarConfig = StatusBarConfig(),
    val system: SystemModulesConfig = SystemModulesConfig(),
    val framework: FrameworkStatus = FrameworkStatus(),
    /** False for a moment after launch, while LSPosed may still be connecting. */
    val frameworkChecked: Boolean = false,
    /** What the hooked apps were started with; the difference to [system] waits for a restart. */
    val running: RunningConfig = RunningConfig(),
    val feedback: HyperGoMessage? = null,
    val fullLog: FullLog = FullLog.Loading,
    val isExporting: Boolean = false,
    /** `null` until GitHub has answered once. */
    val stars: Int? = null,
    /** What the hooked apps report; `null` while the system does not answer. */
    val hookReports: HookReports? = null,
    val nativeHomeFuseTripped: Boolean = false,
    val terminalOutput: String = "",
    val prefsSnapshot: Map<String, Any?> = emptyMap(),
    val restartInProgress: Boolean = false,
    val riskPrompt: RiskPrompt? = null,
    /** Settings on their way out, and in. */
    val shareDraft: ShareDraft? = null,
    val importDraft: ImportDraft? = null,
    val needsRootAuthPrompt: Boolean = false,
    val installedRootManager: InstalledRootManager? = null,
    val highlightedRow: HighlightedRow? = null,
    /** Pages for hardware this phone does not have. They say so, and are not suggested anywhere. */
    val unsupportedPages: Set<HyperGoSubPage> = emptySet(),
    val pinned: List<PinnedItem> = emptyList(),
    /** Pages opened last, newest first. */
    val recentPages: List<HyperGoSubPage> = emptyList(),
    val updateCheckEnabled: Boolean = true,
    /** A newer version, unless the user ignores it. */
    val update: AppVersion? = null,
    val lights: List<CustomLight> = emptyList(),
    val lightDraft: LightDraft? = null,
    val updateDownload: UpdateDownload = UpdateDownload.None
) {
    val uiStyle: UiStyle get() = appearance.theme.uiStyle

    val festival: Festival? get() = today.takeIf { festiveEnabled }

    /** Features that kept failing, and apps that kept crashing, until HyperGO turned itself off there. */
    val trippedCount: Int
        get() = (hookReports?.let { it.stopped.size + it.paused.size } ?: 0) + if (nativeHomeFuseTripped) 1 else 0

    val activeSubPage: HyperGoSubPage? get() = pageStack.lastOrNull()

    val config: ConfigSnapshot get() = ConfigSnapshot(statusBar, system)

    /** Changes that wait for a restart; empty while nothing is hooked or HyperGO is paused. */
    val pendingChanges: List<PendingChanges> by lazy(LazyThreadSafetyMode.NONE) {
        if (framework.isBound && moduleEnabled) {
            SettingCatalog.pending(running.system, running.systemUiHooked, config)
        } else {
            emptyList()
        }
    }

    val modifiedSettings: List<SettingEntry> by lazy(LazyThreadSafetyMode.NONE) {
        SettingCatalog.modified(config)
    }

    /** Number of settings in use per page, as shown on the home page. */
    val activeCounts: Map<HyperGoSubPage, Int> by lazy(LazyThreadSafetyMode.NONE) {
        SettingCatalog.activeCounts(config)
    }

    /** What the home page shows of [pinned] and [recentPages]. */
    val pinnedOnHome: List<PinnedItem> get() = pinned.filter { it.page !in unsupportedPages }

    val recentOnHome: List<HyperGoSubPage>
        get() = (recentPages - unsupportedPages - pinned.filterIsInstance<PinnedItem.Page>().map { it.page }.toSet())
            .take(RECENT_PAGES_ON_HOME)

    /** What to look at first, until the user has pages of their own to come back to. */
    val suggestedOnHome: List<HyperGoSubPage>
        get() = if (recentPages.size >= RECENT_PAGES_ON_HOME) {
            emptyList()
        } else {
            (SUGGESTED_PAGES - unsupportedPages - recentPages.toSet() - pinned.map { it.page }.toSet()).take(RECENT_PAGES_ON_HOME)
        }

    /** A shared control (e.g. mBack) appears on both pages, but belongs to one category. */
    fun activeCount(category: HomeCategory): Int {
        val pages = category.subPages.ifEmpty { listOf(category.page) }
        val snapshot = config
        return modifiedSettings.count {
            it.page in pages && it.page !in unsupportedPages && it.isActiveOn(it.page, snapshot)
        }
    }
}

class HyperGoViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = HyperGoPreferences(application)
    private val runningStore = RunningConfigStore(application)

    private val localState = MutableStateFlow(
        HyperGoUiState(
            appearance = prefs.readAppearance(),
            lights = prefs.lights,
            themeMode = prefs.themeMode,
            today = Festival.on(LocalDateTime.now(), prefs.birthday),
            birthday = prefs.birthday,
            festiveEnabled = prefs.festiveEnabled,
            predictiveBackEnabled = prefs.predictiveBackEnabled,
            updateCheckEnabled = prefs.updateCheckEnabled,
            update = knownUpdate(),
            moduleEnabled = prefs.moduleEnabled,
            debugLogEnabled = prefs.debugLogEnabled,
            statusBar = prefs.readStatusBarConfig(),
            system = prefs.readSystemConfig().let { loaded ->
                loaded.copy(
                    engineering = loaded.engineering.copy(
                        hideLauncherIcon = LauncherIconHelper.isHidden(application)
                    )
                )
            },
            installedRootManager = RootRestartHelper.detectInstalledRootManager(application),
            unsupportedPages = if (ModuleScopes.hasRearDisplay) emptySet() else setOf(HyperGoSubPage.REAR_DISPLAY),
            pinned = prefs.pinnedKeys.mapNotNull(PinnedItem::fromKey),
            recentPages = prefs.recentPageNames.mapNotNull { name -> HomeCategory.shortcutPages.firstOrNull { it.name == name } }
        ).let { it.copy(running = runningStore.load(it.system, it.moduleEnabled)) }
    )

    private var undoPoint: UndoPoint? = null
    private var riskyAction: (() -> Unit)? = null
    private var fusesRead = false

    init {
        findDownloadedUpdate()
        checkForUpdate()
        viewModelScope.launch {
            delay(FRAMEWORK_CONNECT_GRACE_MS)
            localState.value = localState.value.copy(frameworkChecked = true)
        }
        viewModelScope.launch {
            HyperGoApp.frameworkStatus.collect { fw ->
                if (fw.isBound) {
                    finishSaving()
                    val syncedStatusBar = prefs.readStatusBarConfig()
                    val syncedSystem = prefs.readSystemConfig().let { loaded ->
                        loaded.copy(
                            engineering = loaded.engineering.copy(
                                hideLauncherIcon = LauncherIconHelper.isHidden(application)
                            )
                        )
                    }
                    localState.value = localState.value.copy(
                        moduleEnabled = prefs.moduleEnabled,
                        debugLogEnabled = prefs.debugLogEnabled,
                        statusBar = syncedStatusBar,
                        system = syncedSystem,
                        // Connecting can replace the state of a fresh install with the stored one.
                        running = runningStore.load(syncedSystem, prefs.moduleEnabled)
                    )
                    refreshHookReports()
                    if (!fusesRead) {
                        fusesRead = true
                        refreshLauncherFuse()
                    }
                }
            }
        }
    }

    val uiState: StateFlow<HyperGoUiState> = combine(
        localState,
        HyperGoApp.frameworkStatus
    ) { local, fw ->
        local.copy(framework = fw)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = localState.value
    )

    private val _wifiStaticIpState = MutableStateFlow(WifiStaticIpState())
    val wifiStaticIpState: StateFlow<WifiStaticIpState> = _wifiStaticIpState.asStateFlow()

    private val _wirelessAdbBusy = MutableStateFlow(false)
    val wirelessAdbBusy: StateFlow<Boolean> = _wirelessAdbBusy.asStateFlow()

    fun selectTab(tab: HyperGoTab) {
        localState.value = localState.value.copy(
            selectedTab = tab,
            pageStack = emptyList(),
            highlightedRow = null,
            isSearching = false,
            searchQuery = ""
        )
    }

    /** The glass theme searches on top of any tab, the others have a search bar on the features tab. */
    fun openSearch() {
        if (localState.value.appearance.theme != AppTheme.GLASS) selectTab(HyperGoTab.FEATURES)
        localState.value = localState.value.copy(isSearching = true)
    }

    fun closeSearch() {
        localState.value = localState.value.copy(isSearching = false, searchQuery = "")
    }

    fun setSearchQuery(query: String) {
        localState.value = localState.value.copy(searchQuery = query)
    }

    fun openSubPage(page: HyperGoSubPage) = showPage(page, highlight = null)

    /**
     * Opens [page] at [row]. When that row is hidden behind another setting, the page opens at that
     * one instead, with a hint.
     */
    fun openSubPageAt(page: HyperGoSubPage, row: HighlightedRow) =
        openAt(page, row, SettingCatalog.find(page, row.title, row.group, getApplication<Application>().resources))

    fun openSetting(entry: SettingEntry) =
        openAt(entry.page, HighlightedRow(entry.title(getApplication<Application>().resources), entry.groupRes), entry)

    private fun openAt(page: HyperGoSubPage, row: HighlightedRow, entry: SettingEntry?) {
        val resources = getApplication<Application>().resources
        val gate = entry?.closedGate(localState.value.config)
        val target = if (page == HyperGoSubPage.FLYME && entry != null) flymeDestination(entry) else page
        if (gate == null) {
            showPage(target, highlight = row)
        } else {
            val gateTitle = resources.getString(gate.titleRes)
            showPage(target, highlight = HighlightedRow(gateTitle))
            showMessage(HyperGoApp.str(R.string.change_other_setting_first, row.title, gateTitle))
        }
    }

    private fun showPage(page: HyperGoSubPage, highlight: HighlightedRow?) {
        val stack = localState.value.pageStack
        // A page that is already open further down is returned to, so pages never pile up in circles.
        val existing = stack.indexOf(page)
        localState.value = localState.value.copy(
            pageStack = if (existing >= 0) stack.take(existing + 1) else stack + page,
            highlightedRow = highlight
        )
        if (page in HomeCategory.shortcutPages) rememberRecentPage(page)
        when (page) {
            HyperGoSubPage.DIAGNOSTICS_LOGS -> {
                refreshFramework()
                refreshHookReports()
            }
            HyperGoSubPage.FULL_LOG -> loadFullLog()
            HyperGoSubPage.ADVANCED_TOOLS -> {
                localState.value = localState.value.copy(prefsSnapshot = prefs.readAllLocalPrefsSnapshot())
                refreshLauncherFuse()
            }
            HyperGoSubPage.SCOPE_HOT_RELOAD -> refreshFramework()
            else -> Unit
        }
    }

    private fun rememberRecentPage(page: HyperGoSubPage) {
        viewModelScope.launch {
            // Wait until the page covers the home screen, so that nothing moves under the finger.
            delay(PAGE_TRANSITION_MS)
            val recent = (listOf(page) + (localState.value.recentPages - page)).take(MAX_RECENT_PAGES)
            prefs.recentPageNames = recent.map { it.name }
            localState.value = localState.value.copy(recentPages = recent)
        }
    }

    fun setPinned(item: PinnedItem, isPinned: Boolean) {
        val others = localState.value.pinned.filter { it.key != item.key }
        val pinned = if (isPinned) others + item else others
        prefs.pinnedKeys = pinned.map { it.key }
        localState.value = localState.value.copy(pinned = pinned)
    }

    fun consumeHighlightedItem() {
        if (localState.value.highlightedRow != null) {
            localState.value = localState.value.copy(highlightedRow = null)
        }
    }

    /** Goes back one page, or to the tab the first page was opened from. */
    fun navigateBack() {
        val draft = localState.value.lightDraft
        if (localState.value.activeSubPage == HyperGoSubPage.LIGHT_WORKSHOP && draft?.isChanged == true) {
            localState.value = localState.value.copy(lightDraft = draft.copy(prompt = LightDraft.Prompt.DISCARD))
            return
        }
        closeSubPage()
    }

    private fun closeSubPage() {
        if (localState.value.pageStack.isNotEmpty()) {
            localState.value = localState.value.copy(
                pageStack = localState.value.pageStack.dropLast(1),
                highlightedRow = null
            )
        }
    }

    fun consumeFeedback() {
        if (localState.value.feedback != null) {
            localState.value = localState.value.copy(feedback = null)
        }
    }

    fun showMessage(text: String, canUndo: Boolean = false) {
        localState.value = localState.value.copy(feedback = HyperGoMessage(text, canUndo))
    }

    fun setAppearance(appearance: Appearance) {
        prefs.saveAppearance(appearance)
        localState.value = localState.value.copy(appearance = appearance)
    }

    // region Light workshop

    /** Opens the workshop with a new light like [template], or with [template] itself. */
    fun openLightWorkshop(template: CustomLight, isNew: Boolean) {
        if (isNew && !hasRoomForLight()) return
        localState.value = localState.value.copy(lightDraft = LightDraft(template, template, isNew))
        openSubPage(HyperGoSubPage.LIGHT_WORKSHOP)
    }

    fun changeLightDraft(light: CustomLight) {
        val draft = localState.value.lightDraft ?: return
        localState.value = localState.value.copy(lightDraft = draft.copy(light = light))
    }

    fun dismissLightPrompt() {
        val draft = localState.value.lightDraft ?: return
        localState.value = localState.value.copy(lightDraft = draft.copy(prompt = null))
    }

    fun discardLightDraft() {
        dismissLightPrompt()
        closeSubPage()
    }

    /** Stores the light and uses it. A new one is asked for a [name] first. */
    fun saveLightDraft(name: String? = null) {
        val draft = localState.value.lightDraft ?: return
        if (draft.isNew && name == null) {
            localState.value = localState.value.copy(lightDraft = draft.copy(prompt = LightDraft.Prompt.NAME))
            return
        }
        val light = if (name == null) draft.light else draft.light.copy(name = name)
        storeLight(light)
        setAppearance(localState.value.appearance.with(light))
        localState.value = localState.value.copy(lightDraft = draft.copy(light = light, start = light, prompt = null))
        closeSubPage()
    }

    private fun hasRoomForLight(): Boolean {
        if (localState.value.lights.size < CustomLight.MAX_COUNT) return true
        showMessage(HyperGoApp.str(R.string.light_limit, CustomLight.MAX_COUNT))
        return false
    }

    /** Adds [light], or replaces the one with its id. */
    fun storeLight(light: CustomLight) {
        val lights = localState.value.lights
        val isKnown = lights.any { it.id == light.id }
        if (!isKnown && !hasRoomForLight()) return
        storeLights(if (isKnown) lights.map { if (it.id == light.id) light else it } else lights + light)
    }

    fun deleteLight(light: CustomLight) = storeLights(localState.value.lights.filter { it.id != light.id })

    private fun storeLights(lights: List<CustomLight>) {
        prefs.lights = lights
        // The theme in use may show one that was changed or is gone.
        localState.value = localState.value.copy(lights = lights, appearance = prefs.readAppearance())
    }

    // endregion

    /** Changes to [theme] with the light the user last chose for it. */
    fun setTheme(theme: AppTheme) = setAppearance(prefs.readAppearance(theme))

    fun refreshToday(): Long {
        val now = LocalDateTime.now()
        val birthday = prefs.birthday
        val day = Festival.on(now, birthday)
        val yearEnd = day == Festival.NEW_YEAR && now.monthValue == 12
        localState.value = localState.value.copy(
            today = day, birthday = birthday, holidayNumber = day?.numberAt(now) ?: 0, yearEnd = yearEnd
        )
        return Festival.nextRefreshMillis(now)
    }

    fun setBirthday(value: MonthDay?) {
        prefs.birthday = value
        refreshToday()
    }

    fun setFestiveEnabled(enabled: Boolean) {
        prefs.festiveEnabled = enabled
        localState.value = localState.value.copy(festiveEnabled = enabled)
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.themeMode = mode
        localState.value = localState.value.copy(themeMode = mode)
    }

    fun setPredictiveBackEnabled(enabled: Boolean) {
        prefs.predictiveBackEnabled = enabled
        localState.value = localState.value.copy(predictiveBackEnabled = enabled)
    }

    fun setUpdateCheckEnabled(enabled: Boolean) {
        prefs.updateCheckEnabled = enabled
        localState.value = localState.value.copy(updateCheckEnabled = enabled, update = knownUpdate())
        if (enabled) checkForUpdate()
    }

    fun ignoreUpdate() {
        cancelUpdateDownload()
        prefs.ignoredUpdate = localState.value.update?.tag
        localState.value = localState.value.copy(update = null)
        UpdateDownloader.clean(getApplication(), null)
    }

    private var downloadJob: Job? = null

    /** Downloads the newer version and opens the installer with it. */
    fun downloadUpdate() {
        val update = localState.value.update ?: return
        if (localState.value.updateDownload is UpdateDownload.Running) return
        val previous = downloadJob
        showDownload(UpdateDownload.Running(0, 0))
        downloadJob = viewModelScope.launch {
            // Two of them would write into the same file.
            previous?.cancelAndJoin()
            try {
                UpdateDownloader.download(getApplication(), update) { done, total ->
                    showDownload(UpdateDownload.Running(done, total))
                }
                showDownload(UpdateDownload.Ready)
                installUpdate()
            } catch (e: UpdateException) {
                showDownload(UpdateDownload.Failed(e.reasonRes))
            }
        }
    }

    /** What is there already stays for the next attempt. */
    fun cancelUpdateDownload() {
        downloadJob?.cancel()
        showDownload(UpdateDownload.None)
    }

    fun installUpdate() {
        val update = localState.value.update ?: return
        if (!UpdateDownloader.install(getApplication(), update)) {
            showDownload(UpdateDownload.Failed(R.string.update_failed_installer))
        }
    }

    private fun showDownload(download: UpdateDownload) {
        localState.value = localState.value.copy(updateDownload = download)
    }

    /** Offers what was downloaded before the app was closed, and removes files of other versions. */
    private fun findDownloadedUpdate() {
        val update = localState.value.update
        viewModelScope.launch(Dispatchers.IO) {
            UpdateDownloader.clean(getApplication(), update)
            if (update == null || !UpdateDownloader.isReady(getApplication(), update)) return@launch
            withContext(Dispatchers.Main) {
                if (localState.value.updateDownload == UpdateDownload.None) showDownload(UpdateDownload.Ready)
            }
        }
    }

    /** What the last check found, if it is newer than this version and not ignored. */
    private fun knownUpdate(): AppVersion? = prefs.knownUpdate
        ?.takeIf { prefs.updateCheckEnabled && it != prefs.ignoredUpdate }
        ?.let(AppVersion::parse)
        ?.takeIf { it.isUpdateFor(AppVersion.current) }

    /** Asks GitHub at most once a day. Without an answer everything stays as it is. */
    private fun checkForUpdate() {
        val sinceLastCheck = System.currentTimeMillis() - prefs.lastUpdateCheck
        if (!prefs.updateCheckEnabled || sinceLastCheck in 0 until UPDATE_CHECK_INTERVAL_MS) return
        viewModelScope.launch {
            val newest = UpdateChecker.newestVersion(
                onReached = { prefs.lastUpdateCheck = System.currentTimeMillis() }
            ) ?: return@launch
            prefs.knownUpdate = newest.tag
            val before = localState.value.update
            localState.value = localState.value.copy(update = knownUpdate())
            if (localState.value.update != before) {
                cancelUpdateDownload()
                findDownloadedUpdate()
            }
        }
    }

    fun setModuleEnabled(enabled: Boolean) {
        prefs.moduleEnabled = enabled
        runningStore.noteChange(RestartScope.entries)
        localState.value = localState.value.copy(moduleEnabled = enabled)
    }

    fun setDebugLogEnabled(enabled: Boolean) {
        prefs.debugLogEnabled = enabled
        localState.value = localState.value.copy(debugLogEnabled = enabled)
    }

    fun updateStatusBar(transform: (StatusBarConfig) -> StatusBarConfig) {
        store(statusBar = transform(localState.value.statusBar))
    }

    fun updateSystem(transform: (SystemModulesConfig) -> SystemModulesConfig) {
        val previous = localState.value.system
        val updated = transform(previous)
        val risk = RiskySetting.entries.firstOrNull {
            it.isOn(updated) && !it.isOn(previous) && !prefs.isRiskAccepted(it.name)
        }
        if (risk != null) {
            askAboutRisk(risk) { updateSystem(transform) }
        } else {
            store(system = updated)
        }
    }

    private fun askAboutRisk(risk: RiskySetting, action: () -> Unit) {
        riskyAction = action
        localState.value = localState.value.copy(riskPrompt = RiskPrompt(risk))
    }

    fun acceptRisk() {
        val prompt = localState.value.riskPrompt ?: return
        val action = riskyAction
        prefs.acceptRisk(prompt.setting.name)
        dismissRisk()
        action?.invoke()
    }

    fun dismissRisk() {
        riskyAction = null
        localState.value = localState.value.copy(riskPrompt = null)
    }

    private fun store(
        statusBar: StatusBarConfig = localState.value.statusBar,
        system: SystemModulesConfig = localState.value.system
    ) {
        val current = localState.value
        val isChanged = statusBar != current.statusBar || system != current.system
        noteChanges(current.system, system)
        if (system != current.system) {
            SafeModeFuse.updatePolicy(
                isEnabled = system.engineering.safeModeFuseEnabled,
                maxFailures = system.engineering.safeModeFuseThreshold
            )
        }
        localState.value = current.copy(statusBar = statusBar, system = system)
        if (isChanged) save()
    }

    /** Remembers when settings that need a restart changed, see [noticeRestarts]. */
    private fun noteChanges(before: SystemModulesConfig, after: SystemModulesConfig) {
        if (before != after) runningStore.noteChange(SettingCatalog.changedScopes(before, after))
    }

    private var saveJob: Job? = null
    private var savedAt = 0L

    /**
     * Stores the settings at once, or a moment later while a slider is dragged: every hooked app reads
     * them again each time. Nothing is lost in between, as the last state is what gets stored.
     */
    private fun save() {
        if (saveJob?.isActive == true) return
        val wait = savedAt + SAVE_INTERVAL_MS - SystemClock.uptimeMillis()
        if (wait <= 0) {
            saveNow()
        } else {
            saveJob = viewModelScope.launch {
                delay(wait)
                saveNow()
            }
        }
    }

    private fun saveNow() {
        savedAt = SystemClock.uptimeMillis()
        val state = localState.value
        prefs.saveStatusBarConfig(state.statusBar)
        prefs.saveSystemConfig(state.system)
    }

    /** Before anything that reads the stored settings, or needs the hooked apps to have them. */
    private fun finishSaving() {
        if (saveJob?.isActive != true) return
        saveJob?.cancel()
        saveNow()
    }

    override fun onCleared() {
        finishSaving()
    }

    /** The state around the last reset, preset or import. */
    private class UndoPoint(val before: HyperGoUiState, val after: HyperGoUiState)

    /** Runs [change] and offers to undo it. */
    private fun undoable(message: String, change: () -> Unit) {
        val before = localState.value
        change()
        undoPoint = UndoPoint(before, localState.value)
        showMessage(message, canUndo = true)
    }

    /** Takes back the last reset, preset or import, but keeps what the user changed since. */
    fun undoLastChange() {
        val point = undoPoint ?: return
        val before = point.before
        val after = point.after
        val current = localState.value
        val lights = undoLights(before.lights, after.lights, current.lights)
        if (lights == null) {
            showMessage(HyperGoApp.str(R.string.light_limit, CustomLight.MAX_COUNT))
            return
        }
        undoPoint = null
        if (lights != current.lights) storeLights(lights)

        // Restore a field only if the operation changed it and nobody changed it again.
        fun <T> revert(get: HyperGoUiState.() -> T, set: (T) -> Unit) {
            val was = before.get()
            val applied = after.get()
            if (was != applied && current.get() == applied) set(was)
        }
        revert({ appearance }, ::setAppearance)
        revert({ themeMode }, ::setThemeMode)
        revert({ predictiveBackEnabled }, ::setPredictiveBackEnabled)
        revert({ updateCheckEnabled }, ::setUpdateCheckEnabled)
        revert({ moduleEnabled }, ::setModuleEnabled)
        revert({ debugLogEnabled }, ::setDebugLogEnabled)
        revert({ festiveEnabled }, ::setFestiveEnabled)
        val oldConfig = before.config
        val appliedConfig = after.config
        val currentConfig = current.config
        restore(
            if (currentConfig == appliedConfig) oldConfig
            else SettingCatalog.backupEntries
                .filter { it.differs(oldConfig, appliedConfig) && !it.differs(currentConfig, appliedConfig) }
                .fold(currentConfig) { config, entry -> entry.copyInto(config, oldConfig) }
        )
        syncLauncherIcon()
        showMessage(HyperGoApp.str(R.string.change_undone))
    }

    /** Applies the stored launcher icon choice after the whole configuration was replaced. */
    private fun syncLauncherIcon() {
        val ctx = getApplication<Application>()
        val hidden = localState.value.system.engineering.hideLauncherIcon
        if (LauncherIconHelper.isHidden(ctx) != hidden) LauncherIconHelper.setHidden(ctx, hidden)
    }

    /** Opens or closes the fixed debugging port after a reset, or an undo of one, changed its switch. */
    private fun syncFixedPort(before: FrameworkCoreConfig) {
        val after = localState.value.system.framework
        if (before.adbFixedTcpPortEnabled == after.adbFixedTcpPortEnabled) return
        val appContext = getApplication<Application>()
        viewModelScope.launch {
            _wifiStaticIpState.value = withContext(Dispatchers.IO) {
                if (after.adbFixedTcpPortEnabled) {
                    WirelessAdbManager.enableFixedTcpPort(after.adbFixedTcpPort)
                } else {
                    WirelessAdbManager.disableFixedTcpPort()
                }
                WirelessAdbManager.queryState(appContext)
            }
        }
    }

    fun applyPreset(preset: HyperGoPreset) {
        val current = localState.value
        undoable(HyperGoApp.str(R.string.preset_applied, HyperGoApp.str(preset.titleRes))) {
            when (preset) {
                HyperGoPreset.IPHONE_ISLAND -> store(
                    statusBar = current.statusBar.copy(
                        islandAlwaysOn = true,
                        islandUnlockWhitelist = true,
                        islandUnlockMediaMiniWindow = true,
                        stackedSignalEnabled = true,
                        stackedSignalStyle = SignalIconStyle.IOS26.code,
                        wifiCustomIconStyle = WifiIconStyle.IOS26.code,
                        wifiHideActivity = true,
                        mobileHideActivity = true
                    )
                )

                HyperGoPreset.HYPEROS4_CONNECT -> store(
                    system = current.system.copy(
                        subScreen = current.system.subScreen.copy(
                            unlockAllAppsAndPin = true,
                            enableLiveBoardAndLyric = true,
                            paUnlockUnlimitedWidgets = true
                        ),
                        island4 = current.system.island4.copy(
                            bridgeProgressToIsland = true,
                            unlockAiNotifSummaryAndFocus = true,
                            enhanceIslandGestures = true,
                            lockscreenFlashlightAutoOn = true
                        ),
                        hyperAi = current.system.hyperAi.copy(
                            unlockRecognizeBlacklist = true,
                            unlockGlobalAiWritingAndMemory = true,
                            removeAllAiWatermarks = true,
                            openAiLinksInAnyBrowser = true,
                            portalOpenInAnyBrowser = true
                        ),
                        connectAudio = current.system.connectAudio.copy(
                            btUnlockIslandPopupWhitelist = true,
                            btEnhanceAirPodsAndHeadset = true,
                            voipUnlockAllAppsRecording = true,
                            carWithUnlockAllApps = true,
                            hcUnlockAppleWatchNotifFilter = true,
                            hcUnlockMirrorCastAndClipboard = true
                        )
                    )
                )

                HyperGoPreset.HYPER_PURE -> store(
                    system = current.system.copy(
                        market = current.system.market.copy(
                            skipSplashAd = true,
                            blockPageAndSearchAds = true,
                            blockUpdateDialog = true,
                            hideAppSecurityCheck = true,
                            disableCustomizeIcon = true,
                            blockBgAppMonitor = true
                        ),
                        packageInstaller = current.system.packageInstaller.copy(
                            disableAdsAndRecommend = true,
                            disableRiskAndSafeMode = true,
                            disableInstallCountLimit = true,
                            disableCloudVirusScan = true,
                            showExtendedApkInfo = true
                        ),
                        security = current.system.security.copy(
                            skipHighRiskCountdown = true,
                            bypassUsbInstallAndA11yGuard = true,
                            removeChainLaunchDialog = true,
                            blockMalwareAppNotification = true,
                            removeAppInfoReportButton = true,
                            cleanSecurityHomeCards = true,
                            skipSecuritySplash = true,
                            cleanSidebarGameVideoToolbox = true,
                            networkAssistantBlockAds = true,
                            blockMiuiAnalytics = true
                        ),
                        updater = current.system.updater.copy(
                            blockAutoUpdateDialog = true,
                            blockSotaUpdates = true
                        ),
                        downloads = current.system.downloads.copy(
                            blockXlDownloadDir = true,
                            hideXunleiBrand = true,
                            showFullDownloadUrl = true
                        ),
                        browser = current.system.browser.copy(
                            skipSplashAndAds = true,
                            blockUpdateCheck = true
                        ),
                        themeManager = current.system.themeManager.copy(
                            skipSplashAndAds = true
                        ),
                        commModem = current.system.commModem.copy(
                            mmsBlockAdsAndButtons = true,
                            contactsBlockAds = true
                        ),
                        utilitiesIme = current.system.utilitiesIme.copy(
                            remoteControllerBlockAds = true
                        ),
                        shareSearchNfc = current.system.shareSearchNfc.copy(
                            shareBlockPinnedXiaoaiAndPin = true
                        )
                    )
                )

                HyperGoPreset.GEEK_STATUSBAR -> store(
                    statusBar = current.statusBar.copy(
                        clockEnabled = true,
                        clockGeekMode = false,
                        clockShowSeconds = true,
                        clockFixedWidth = true,
                        netSpeedEnabled = true,
                        netSpeedStyle = NetworkSpeedStyle.SINGLE_LINE.code,
                        netSpeedUnitStyle = 1,
                        netSpeedRefreshSec = 1,
                        batteryDetailEnabled = true,
                        batteryDetailShowTemp = true,
                        batteryDetailShowCurrent = true,
                        batteryDetailShowPower = true,
                        batteryDetailDualRow = true
                    )
                )
            }
        }
    }

    fun resetSubPage(subPage: HyperGoSubPage) =
        undoable(HyperGoApp.str(R.string.page_restored_to_defaults, HyperGoApp.str(subPage.titleRes))) {
            restore(SettingCatalog.resetPage(subPage, localState.value.config))
        }

    fun restoreSetting(entry: SettingEntry) {
        val title = entry.title(getApplication<Application>().resources)
        undoable(HyperGoApp.str(R.string.setting_restored_to_default, title)) {
            restore(entry.restoredToDefault(localState.value.config))
        }
    }

    private fun restore(config: ConfigSnapshot) {
        val before = localState.value.system.framework
        store(config.statusBar, config.system)
        syncFixedPort(before)
    }

    fun setHideLauncherIcon(hidden: Boolean) {
        val ctx = getApplication<Application>()
        val ok = LauncherIconHelper.setHidden(ctx, hidden)
        val msg = if (ok) {
            updateSystem { it.copy(engineering = it.engineering.copy(hideLauncherIcon = hidden)) }
            if (hidden) HyperGoApp.str(R.string.launcher_icon_hidden_open_hypergo) else HyperGoApp.str(R.string.launcher_icon_restored)
        } else {
            HyperGoApp.str(R.string.couldnt_change_launcher_icon)
        }
        showMessage(msg)
    }

    fun resetStatusBarConfig() = undoable(HyperGoApp.str(R.string.status_bar_settings_reset)) {
        store(statusBar = StatusBarConfig())
    }

    fun resetAllConfig() = undoable(HyperGoApp.str(R.string.all_module_settings_restored_defaults)) {
        setModuleEnabled(true)
        setDebugLogEnabled(false)
        restore(ConfigSnapshot())
        syncLauncherIcon()
    }

    fun exportBackupToUri(uri: Uri) {
        val ctx = getApplication<Application>()
        val res = BackupAndRestoreHelper.exportToUri(ctx, prefs, uri)
        val msg = res.fold(
            onSuccess = { count -> HyperGoApp.str(R.string.settings_exported_items, count) },
            onFailure = { e -> HyperGoApp.str(R.string.export_failed, e.message ?: e.javaClass.simpleName) }
        )
        showMessage(msg)
    }

    /** Opens the page to share settings from; [page] is where they belong, `null` offers all of them. */
    fun openShare(page: HyperGoSubPage?) {
        val state = localState.value
        localState.value = state.copy(shareDraft = Sharing.draft(state.config, page, state.lights))
        openSubPage(HyperGoSubPage.SHARE_SETTINGS)
    }

    fun updateShare(draft: ShareDraft) {
        localState.value = localState.value.copy(shareDraft = draft)
    }

    /** The code of what is chosen, for the clipboard. */
    fun shareCode(): String? = localState.value.shareDraft?.let { SharedConfigCodec.encode(Sharing.create(it)) }

    fun shareAsFile() {
        val draft = localState.value.shareDraft ?: return
        val code = shareCode() ?: return
        shareFile("text/plain") { app -> SharedFiles.write(app, draft.name, "txt") { it.writeText(code) } }
    }

    fun shareAsPicture(picture: SharePicture) {
        viewModelScope.launch {
            val bitmap = runCatching { picture.toBitmap() }.getOrNull()
                ?: return@launch showMessage(HyperGoApp.str(R.string.share_failed))
            shareFile("image/png") { app ->
                SharedFiles.write(app, picture.name, "png") { file ->
                    file.outputStream().use { bitmap.copy(Bitmap.Config.ARGB_8888, false).compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
            }
        }
    }

    private fun shareFile(type: String, write: (Application) -> File) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val file = withContext(Dispatchers.IO) { runCatching { write(app) }.getOrNull() }
            if (file == null || !SharedFiles.share(app, file, type)) showMessage(HyperGoApp.str(R.string.share_failed))
        }
    }

    /** Shows what the settings in [text] would change; nothing is taken over before the user has seen it. */
    fun readShared(text: String?) {
        viewModelScope.launch {
            val shared = withContext(Dispatchers.Default) { text?.let(SharedConfigCodec::parse) }
            if (shared == null) return@launch showMessage(HyperGoApp.str(R.string.import_no_code))
            openImport(Sharing.preview(shared, localState.value.config))
        }
    }

    /** The same for a picture with a code, a file with one, or a full backup. */
    fun readSharedFrom(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val isPicture = app.contentResolver.getType(uri)?.startsWith("image/") == true
            val text = withContext(Dispatchers.IO) {
                runCatching { if (isPicture) QrCode.read(app, uri) else BackupAndRestoreHelper.readText(app, uri) }.getOrNull()
            }
            val backup = text?.takeIf { it.trimStart().startsWith("{") }?.let(BackupAndRestoreHelper::parse)
            if (backup != null) {
                openImport(Sharing.preview(backup, localState.value.config, prefs.readAllLocalPrefsSnapshot()))
            } else {
                readShared(text)
            }
        }
    }

    private fun openImport(draft: ImportDraft) {
        localState.value = localState.value.copy(importDraft = draft)
        openSubPage(HyperGoSubPage.IMPORT_SETTINGS)
    }

    fun updateImport(draft: ImportDraft) {
        localState.value = localState.value.copy(importDraft = draft)
    }

    /** Takes over what is selected. The risks in it were confirmed on the page. */
    fun applyImport() {
        val draft = localState.value.importDraft ?: return
        val current = localState.value
        val room = draft.lightRoom(current.lights.size)
        val lights = draft.lights.filter { it.id in draft.selectedLights }
        if (lights.size > room) {
            showMessage(HyperGoApp.str(R.string.import_light_room, room, lights.size))
            return
        }
        val base = current.config
        val result = draft.applyTo(base)
        val others = draft.selectedOthers
        val count = draft.selected.count { it.differs(base, result) } +
            lights.size + if (others != null) 1 else 0
        if (count == 0) {
            showMessage(HyperGoApp.str(R.string.import_same))
            return
        }
        for (risk in draft.risks) prefs.acceptRisk(risk.name)
        finishSaving()
        undoable(HyperGoApp.str(R.string.import_done, count)) {
            val before = current.system.framework
            if (others != null) restoreOthers(others)
            store(result.statusBar, result.system)
            if (lights.isNotEmpty()) storeLights(current.lights + lights)
            syncLauncherIcon()
            syncFixedPort(before)
        }
        navigateBack()
    }

    /** The part of a backup that is no setting of a page. */
    private fun restoreOthers(backup: BackupContent) {
        BackupAndRestoreHelper.apply(prefs, backup)
        localState.value = localState.value.copy(
            appearance = prefs.readAppearance(),
            lights = prefs.lights,
            themeMode = prefs.themeMode,
            festiveEnabled = prefs.festiveEnabled,
            predictiveBackEnabled = prefs.predictiveBackEnabled,
            updateCheckEnabled = prefs.updateCheckEnabled,
            update = knownUpdate(),
            moduleEnabled = prefs.moduleEnabled,
            debugLogEnabled = prefs.debugLogEnabled
        )
    }

    fun importRemoteFileFromUri(targetFileName: String, uri: Uri) {
        // Chinese fonts are often around 20 MB
        val maxBytes = (if (targetFileName.endsWith(".ttf")) 48 else 8) * 1024 * 1024
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            var isImported = false
            val resultMsg = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: return@runCatching HyperGoApp.str(R.string.couldnt_read_file)
                    if (bytes.isEmpty()) return@runCatching HyperGoApp.str(R.string.file_is_empty)
                    if (bytes.size > maxBytes) return@runCatching HyperGoApp.str(R.string.file_is_too_large)
                    isImported = HyperGoApp.writeRemoteFile(targetFileName, bytes)
                    if (isImported) HyperGoApp.str(R.string.imported_kb, bytes.size / 1024) else HyperGoApp.str(R.string.framework_not_connected_nothing_was_written)
                }.getOrElse { HyperGoApp.str(R.string.import_failed) }
            }
            if (isImported) updateStatusBar { it.copy(fileRevision = it.fileRevision + 1) }
            showMessage(resultMsg)
        }
    }

    /** Takes over a picture for the "My device" page, no larger than a screen can show. */
    fun importMyDeviceImage(file: String, uri: Uri) {
        viewModelScope.launch {
            val stored = withContext(Dispatchers.IO) {
                runCatching {
                    val source = ImageDecoder.createSource(getApplication<Application>().contentResolver, uri)
                    val picture = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                        val largest = maxOf(info.size.width, info.size.height)
                        val scale = (MAX_IMAGE_SIDE / largest).coerceAtMost(1f)
                        decoder.setTargetSize(
                            (info.size.width * scale).toInt().coerceAtLeast(1),
                            (info.size.height * scale).toInt().coerceAtLeast(1)
                        )
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    }
                    val bytes = ByteArrayOutputStream().also {
                        picture.compress(Bitmap.CompressFormat.WEBP_LOSSY, 92, it)
                    }.toByteArray()
                    HyperGoApp.writeRemoteFile(file, bytes)
                }.getOrNull()
            }
            when (stored) {
                null -> showMessage(HyperGoApp.str(R.string.my_device_picture_unusable))
                false -> showMessage(HyperGoApp.str(R.string.framework_not_connected_nothing_was_written))
                true -> updateSystem { it.copy(myDevice = it.myDevice.copy(imageRevision = it.myDevice.imageRevision + 1)) }
            }
        }
    }

    /** Makes a font from the workshop the status bar font. */
    fun useStatusBarFont(bytes: ByteArray) {
        if (HyperGoApp.writeRemoteFile(PrefKeys.REMOTE_FILE_CUSTOM_FONT, bytes)) {
            updateStatusBar { it.copy(fontEnabled = true, fontMode = 2, fileRevision = it.fileRevision + 1) }
            showMessage(HyperGoApp.str(R.string.workshop_status_bar_font_set))
        } else {
            showMessage(HyperGoApp.str(R.string.framework_not_connected_nothing_was_written))
        }
    }

    fun refreshFramework() {
        HyperGoApp.refreshFrameworkStatus()
    }

    fun refreshRootManagerStatus() {
        val ctx = getApplication<Application>()
        localState.value = localState.value.copy(
            installedRootManager = RootRestartHelper.detectInstalledRootManager(ctx)
        )
    }

    fun dismissRootAuthPrompt() {
        if (localState.value.needsRootAuthPrompt) {
            localState.value = localState.value.copy(needsRootAuthPrompt = false)
        }
    }

    fun openInstalledRootManager() {
        val ctx = getApplication<Application>()
        val launched = RootRestartHelper.openRootManager(ctx)
        localState.value = localState.value.copy(needsRootAuthPrompt = false)
        if (!launched) {
            showMessage(HyperGoApp.str(R.string.root_manager_open_failed))
        }
    }

    /** Forgets the pending restarts; the changes themselves stay stored. */
    fun clearPendingChanges() {
        markRestarted(RestartScope.entries.toSet(), localState.value)
    }

    /** Records that the hosts of [scopes] now run with the settings of [then]. */
    private fun markRestarted(scopes: Set<RestartScope>, then: HyperGoUiState) {
        if (scopes.isEmpty()) return
        val current = localState.value
        val started = RunningConfigStore.startedWith(then.system, then.moduleEnabled)
        val running = RunningConfig(
            system = SettingCatalog.afterRestart(current.running.system, started.system, scopes),
            systemUiHooked = if (RestartScope.SYSTEM_UI in scopes || RestartScope.LAUNCHER in scopes) {
                started.systemUiHooked
            } else {
                current.running.systemUiHooked
            }
        )
        runningStore.save(running)
        localState.value = current.copy(running = running)
    }

    fun restartScopes(scopes: List<RestartScope>) {
        val targets = scopes.filterNot { it.needsReboot }
        if (targets.isEmpty()) return
        runRestart(
            restartedScopes = targets.toSet(),
            successMessage = {
                val names = targets.joinToString(HyperGoApp.str(R.string.list_separator)) { HyperGoApp.str(it.labelRes) }
                val text = if (RestartScope.LAUNCHER in targets) R.string.restarted_launcher else R.string.restarted_scope
                HyperGoApp.str(text, names)
            }
        ) { RootRestartHelper.restartScopes(targets) }
    }

    /** Runs a restart command and reports how it ended, including missing root access. */
    private fun runRestart(
        restartedScopes: Set<RestartScope>,
        successMessage: (RestartResult) -> String = { it.message },
        command: suspend () -> RestartResult
    ) {
        if (localState.value.restartInProgress) return
        finishSaving()
        // Changes made while the command runs may miss the restart, so they stay pending.
        val before = localState.value
        localState.value = before.copy(restartInProgress = true)
        viewModelScope.launch {
            try {
                val result = command()
                if (result.success) {
                    prefs.hasUsedRoot = true
                    markRestarted(restartedScopes, before)
                    showMessage(successMessage(result))
                    // A hook that was turned off gets another chance in the new process.
                    if (before.nativeHomeFuseTripped) refreshLauncherFuse()
                    refreshReportsSoon()
                } else {
                    if (result.isRootDenied) {
                        localState.value = localState.value.copy(
                            installedRootManager = RootRestartHelper.detectInstalledRootManager(getApplication()),
                            needsRootAuthPrompt = true
                        )
                    }
                    showMessage(result.message)
                }
            } finally {
                localState.value = localState.value.copy(restartInProgress = false)
            }
        }
    }

    fun requestMissingScopes(missing: List<String>) {
        HyperGoApp.requestMissingScopes(missing) { _, msg ->
            showMessage(msg)
        }
    }

    fun triggerHotReload() {
        HyperGoApp.triggerHotReloadTargets { msg ->
            showMessage(msg)
            refreshReportsSoon()
        }
    }

    fun restartTarget(target: RestartTarget) {
        val scopes = uiState.value.framework.scopes
        runRestart(restartedScopes = target.scopes) { RootRestartHelper.restart(target, scopes) }
    }

    fun restartSingleScope(packageName: String) {
        val pkg = packageName.trim()
        runRestart(
            restartedScopes = RestartScope.coveredBy(listOf(pkg)),
            successMessage = { result ->
                if (pkg == "com.miui.home") {
                    HyperGoApp.str(R.string.restarted_launcher_detail, result.message)
                } else {
                    result.message
                }
            }
        ) { RootRestartHelper.restartSinglePackage(pkg) }
    }

    fun refreshWirelessAdbState() {
        val appContext = getApplication<Application>()
        viewModelScope.launch {
            val snapshot = withContext(Dispatchers.IO) {
                WirelessAdbManager.queryState(appContext)
            }
            _wifiStaticIpState.value = snapshot
            val liveFixedPort = snapshot.persistTcpPort.takeIf { it in 1024..65535 }
                ?: snapshot.serviceTcpPort.takeIf { it in 1024..65535 }
            if (liveFixedPort != null) {
                val curFw = localState.value.system.framework
                if (!curFw.adbFixedTcpPortEnabled || curFw.adbFixedTcpPort != liveFixedPort) {
                    val updated = localState.value.system.copy(
                        framework = curFw.copy(
                            adbFixedTcpPortEnabled = true,
                            adbFixedTcpPort = liveFixedPort
                        )
                    )
                    prefs.saveSystemConfig(updated)
                    localState.value = localState.value.copy(system = updated)
                }
            }
        }
    }

    fun setFixedTcpPortEnabled(
        enabled: Boolean,
        port: Int = localState.value.system.framework.adbFixedTcpPort
    ) {
        if (_wirelessAdbBusy.value) return
        if (enabled && !prefs.isRiskAccepted(RiskySetting.FIXED_DEBUG_PORT.name)) {
            askAboutRisk(RiskySetting.FIXED_DEBUG_PORT) { setFixedTcpPortEnabled(enabled = true, port = port) }
            return
        }
        val appContext = getApplication<Application>()
        val clampedPort = port.coerceIn(1024, 65535)
        _wirelessAdbBusy.value = true
        viewModelScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    if (enabled) {
                        WirelessAdbManager.enableFixedTcpPort(clampedPort)
                    } else {
                        WirelessAdbManager.disableFixedTcpPort()
                    }
                }
                if (res.success) {
                    val updated = localState.value.system.let { cur ->
                        cur.copy(
                            framework = cur.framework.copy(
                                adbFixedTcpPortEnabled = enabled,
                                adbFixedTcpPort = clampedPort
                            )
                        )
                    }
                    prefs.saveSystemConfig(updated)
                    localState.value = localState.value.copy(system = updated)
                    val latest = withContext(Dispatchers.IO) {
                        WirelessAdbManager.queryState(appContext)
                    }
                    _wifiStaticIpState.value = latest
                } else if (res.message.contains("Root")) {
                    localState.value = localState.value.copy(
                        installedRootManager = RootRestartHelper.detectInstalledRootManager(appContext),
                        needsRootAuthPrompt = true
                    )
                }
                showMessage(res.message)
            } finally {
                _wirelessAdbBusy.value = false
            }
        }
    }

    fun updateFixedTcpPortNumber(port: Int) {
        if (port !in 1024..65535) {
            showMessage(HyperGoApp.str(R.string.port_range_error))
            return
        }
        val curFw = localState.value.system.framework
        val updated = localState.value.system.copy(
            framework = curFw.copy(adbFixedTcpPort = port)
        )
        prefs.saveSystemConfig(updated)
        localState.value = localState.value.copy(system = updated)
        if (curFw.adbFixedTcpPortEnabled) {
            setFixedTcpPortEnabled(enabled = true, port = port)
        } else {
            showMessage(HyperGoApp.str(R.string.fixed_port_set_it_takes_effect, port))
        }
    }

    fun applyCurrentWifiStaticIp(targetIp: String, disableRandomMac: Boolean = true) {
        if (_wirelessAdbBusy.value) return
        val appContext = getApplication<Application>()
        _wirelessAdbBusy.value = true
        viewModelScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    WirelessAdbManager.applyStaticIp(appContext, targetIp, disableRandomMac)
                }
                val latest = withContext(Dispatchers.IO) {
                    WirelessAdbManager.queryState(appContext)
                }
                _wifiStaticIpState.value = latest
                showMessage(res.message)
            } finally {
                _wirelessAdbBusy.value = false
            }
        }
    }

    fun restoreCurrentWifiDhcp() {
        if (_wirelessAdbBusy.value) return
        val appContext = getApplication<Application>()
        _wirelessAdbBusy.value = true
        viewModelScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    WirelessAdbManager.restoreDhcp(appContext)
                }
                val latest = withContext(Dispatchers.IO) {
                    WirelessAdbManager.queryState(appContext)
                }
                _wifiStaticIpState.value = latest
                showMessage(res.message)
            } finally {
                _wirelessAdbBusy.value = false
            }
        }
    }

    /** After a restart, once the apps had time to start and report. */
    private fun refreshReportsSoon() {
        viewModelScope.launch {
            delay(REPORT_DELAY_MS)
            refreshHookReports()
        }
    }

    fun refreshHookReports() {
        if (!HyperGoApp.frameworkStatus.value.isBound) return
        viewModelScope.launch {
            val reports = HookReports.read()
            localState.value = localState.value.copy(hookReports = reports)
            if (reports != null) noticeRestarts(reports)
        }
    }

    /** Apps also restart without HyperGO, which leaves nothing to do for the changes that waited for it. */
    private fun noticeRestarts(reports: HookReports) {
        val state = localState.value
        if (!state.moduleEnabled) return
        val scopes = SettingCatalog.pending(state.running.system, state.running.systemUiHooked, state.config).map { it.scope }
        val restarted = scopes.filter { scope ->
            val changedAt = runningStore.changedAt(scope)
            changedAt != null && scope.reportedBy.isNotEmpty() && reports.startedAfter(scope.reportedBy, changedAt)
        }
        markRestarted(restarted.toSet(), state)
    }

    /** Lets HyperGO back into an app that kept crashing, from its next start on. */
    fun resumeTarget(name: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { SystemBridge.resume(name) }
            refreshHookReports()
            showMessage(
                if (name == "system") {
                    HyperGoApp.str(R.string.run_resumed_system)
                } else {
                    HyperGoApp.str(R.string.run_resumed, HyperGoApp.instance.nameOf(name))
                }
            )
        }
    }

    /** The launcher runs no Java code, so its state is in a file. Never makes a root prompt appear by itself. */
    private fun refreshLauncherFuse() {
        if (!prefs.hasUsedRoot) return
        viewModelScope.launch {
            val launcherTripped = DiagnosticTools.isLauncherFuseTripped()
            if (launcherTripped == null) {
                prefs.hasUsedRoot = false
                return@launch
            }
            localState.value = localState.value.copy(nativeHomeFuseTripped = launcherTripped)
        }
    }

    private fun loadFullLog() {
        localState.value = localState.value.copy(fullLog = FullLog.Loading)
        viewModelScope.launch {
            val text = ModuleLog.read()
            if (text != null) prefs.hasUsedRoot = true
            val log = if (text == null) FullLog.NeedsRoot else withContext(Dispatchers.Default) { FullLog.Entries(LogEntry.parse(text)) }
            localState.value = localState.value.copy(fullLog = log)
        }
    }

    /** Collects a report file and offers it to other apps. */
    fun exportReport() {
        if (localState.value.isExporting) return
        finishSaving()
        localState.value = localState.value.copy(isExporting = true)
        viewModelScope.launch {
            val app = getApplication<Application>()
            val framework = HyperGoApp.frameworkStatus.value
            val reports = HookReports.read()
            val problems = reports?.let { RunRecord.of(it, localState.value.config).problems }.orEmpty().map {
                "${it.packageName}：${app.getString(it.page.titleRes)}，${it.details.replace("\n", " | ")}"
            }
            val file = ReportExporter.create(app, prefs, framework, reports, problems)
            localState.value = localState.value.copy(isExporting = false, hookReports = reports)
            if (file == null || !SharedFiles.share(app, file, "application/zip")) showMessage(HyperGoApp.str(R.string.run_export_failed))
        }
    }

    /** For the about page; asks at most every few hours, and never when HyperGO may not look for updates. */
    fun refreshStars() {
        val known = prefs.stars
        localState.value = localState.value.copy(stars = known)
        val age = System.currentTimeMillis() - prefs.starsReadAt
        if (!prefs.updateCheckEnabled || known != null && age in 0..STARS_AGE_MS) return
        viewModelScope.launch {
            val stars = Project.stars() ?: return@launch
            prefs.stars = stars
            localState.value = localState.value.copy(stars = stars)
        }
    }

    fun clearNativeHomeFuse() {
        viewModelScope.launch {
            val res = DiagnosticTools.runRootCommand(
                "rm -f ${DiagnosticTools.LAUNCHER_FUSE_FILE}"
            )
            val msg = if (res.exitCode == 0) {
                HyperGoApp.str(R.string.launcher_native_fuse_file_cleared)
            } else {
                HyperGoApp.str(R.string.launcher_fuse_clear_failed)
            }
            showMessage(msg)
            refreshLauncherFuse()
        }
    }

    fun rebuildDexKitCache() {
        val nextEpoch = localState.value.system.engineering.dexKitCacheEpoch + 1
        updateSystem {
            it.copy(
                engineering = it.engineering.copy(
                    dexKitCacheEnabled = true,
                    dexKitCacheEpoch = nextEpoch
                )
            )
        }
        showMessage(HyperGoApp.str(R.string.cache_generation_raised_epoch_obfuscated_host, nextEpoch))
    }

    fun runDiagnosticTerminalCommand(command: String) {
        viewModelScope.launch {
            localState.value = localState.value.copy(terminalOutput = HyperGoApp.str(R.string.running))
            val res = DiagnosticTools.runRootCommand(command)
            val formatted = buildString {
                appendLine("$ $command")
                appendLine("[exit=${res.exitCode}]")
                append(res.output.ifBlank { HyperGoApp.str(R.string.no_output) })
            }
            localState.value = localState.value.copy(terminalOutput = formatted)
        }
    }

    private companion object {
        const val FRAMEWORK_CONNECT_GRACE_MS = 1_500L
        private const val SAVE_INTERVAL_MS = 120L
        private const val STARS_AGE_MS = 6 * 60 * 60_000L

        /** An app that was restarted needs a moment until it has reported. */
        private const val REPORT_DELAY_MS = 4_000L
        const val PAGE_TRANSITION_MS = 500L
        const val MAX_RECENT_PAGES = 10
        const val MAX_IMAGE_SIDE = 2800f
        const val UPDATE_CHECK_INTERVAL_MS = 24 * 60 * 60 * 1000L
    }
}
