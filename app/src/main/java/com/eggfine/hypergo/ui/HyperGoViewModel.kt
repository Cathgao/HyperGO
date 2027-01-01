package com.eggfine.hypergo.ui

import com.eggfine.hypergo.data.Framework
import com.eggfine.hypergo.data.RemoteFiles
import java.time.LocalDateTime
import java.time.MonthDay
import java.io.ByteArrayOutputStream
import java.io.File
import android.graphics.ImageDecoder
import android.graphics.Bitmap
import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.ModuleScopes
import com.eggfine.hypergo.data.Announcement
import com.eggfine.hypergo.data.AppTheme
import com.eggfine.hypergo.data.CustomLight
import com.eggfine.hypergo.data.Festival
import com.eggfine.hypergo.data.Appearance
import com.eggfine.hypergo.alive.AliveDesign
import com.eggfine.hypergo.alive.AliveSettings
import com.eggfine.hypergo.data.BackupAndRestoreHelper
import com.eggfine.hypergo.data.BackupContent
import com.eggfine.hypergo.data.DiagnosticTools
import com.eggfine.hypergo.data.HookReports
import com.eggfine.hypergo.data.LogEntry
import com.eggfine.hypergo.data.ModuleLog
import com.eggfine.hypergo.data.ReportExporter
import com.eggfine.hypergo.data.HyperGoPreferences
import com.eggfine.hypergo.data.LauncherIconHelper
import com.eggfine.hypergo.data.RestartResult
import com.eggfine.hypergo.data.RestartScope
import com.eggfine.hypergo.data.RestartTarget
import com.eggfine.hypergo.data.RootRestartHelper
import com.eggfine.hypergo.data.RunningConfig
import com.eggfine.hypergo.data.RunningConfigStore
import com.eggfine.hypergo.data.ThemeMode
import com.eggfine.hypergo.hook.core.PrefKeys
import com.eggfine.hypergo.hook.core.SafeModeFuse
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemBridge
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.hook.rules.home.HomeNativeConfigBridgeStrategy
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.RiskySetting
import com.eggfine.hypergo.ui.catalog.SettingApps
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import com.eggfine.hypergo.ui.catalog.SettingEntry
import com.eggfine.hypergo.ui.designsystem.HighlightedRow
import com.eggfine.hypergo.ui.screens.modules.hasAiKey
import com.eggfine.hypergo.ui.search.SearchableFeature
import com.eggfine.hypergo.ui.share.ImportDraft
import com.eggfine.hypergo.ui.share.ShareActions
import com.eggfine.hypergo.ui.share.ShareDraft
import com.eggfine.hypergo.ui.share.SharePicture
import com.eggfine.hypergo.ui.share.SharedFiles
import com.eggfine.hypergo.ui.share.Sharing
import com.eggfine.hypergo.ui.share.reportSettings
import com.eggfine.hypergo.ui.share.toValues
import com.eggfine.hypergo.ui.share.undoLights
import com.eggfine.hypergo.utils.WifiStaticIpState
import com.eggfine.hypergo.utils.WirelessAdbActionResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield

/** How long a page needs to cover the one it was opened from. */
internal const val PAGE_TRANSITION_MS = 500L

/** What ends sooner than this shows no progress, which would only flicker. */
private const val PROGRESS_AFTER_MS = 300L

/** True once something has been going on for a moment, and false as soon as it ends. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun Flow<Boolean>.afterAMoment(): Flow<Boolean> = transformLatest { isGoingOn ->
    if (isGoingOn) delay(PROGRESS_AFTER_MS)
    emit(isGoingOn)
}.distinctUntilChanged()

/** The name the phone shows for an app. */
internal fun Context.nameOf(packageName: String): String = runCatching {
    packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
}.getOrDefault(packageName)

class HyperGoViewModel(application: Application, savedState: SavedStateHandle) : AndroidViewModel(application) {
    private val prefs = HyperGoPreferences(application)
    private val runningStore = RunningConfigStore(application)
    private val bigChanges = BigChangeStore(application)

    private val localState = MutableStateFlow(
        HyperGoUiState(
            appearance = prefs.readAppearance(),
            lights = prefs.lights,
            themeMode = prefs.themeMode,
            today = Festival.on(LocalDateTime.now(), prefs.birthday),
            birthday = prefs.birthday,
            festiveEnabled = prefs.festiveEnabled,
            predictiveBackEnabled = prefs.predictiveBackEnabled,
            hasChangedSettings = prefs.hasChangedSettings,
            updateCheckEnabled = prefs.updateCheckEnabled,
            newestVersion = ProjectNews.knownUpdate(prefs),
            ignoredUpdate = prefs.ignoredUpdate,
            announcementsChoice = prefs.announcementsChoice,
            announcements = ProjectNews.knownAnnouncements(prefs),
            seenAnnouncements = prefs.seenAnnouncements,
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
            unsupportedPages = if (ModuleScopes.hasRearDisplay) emptySet() else setOf(HyperGoSubPage.REAR_DISPLAY),
            pinned = prefs.pinnedKeys.mapNotNull(PinnedItem::fromKey).distinct(),
            bigChange = bigChanges.last,
            recentPages = prefs.recentPageNames.mapNotNull { name -> HomeCategory.settingPages.firstOrNull { it.name == name } },
            selectedTab = savedState.place.tab,
            pageStack = savedState.place.pages
        ).let { it.copy(running = runningStore.load(it.system, it.moduleEnabled)) }
    )

    private val undoHistory = UndoHistory<UndoPoint>()
    private var riskyAction: (() -> Unit)? = null
    private var fusesRead = false

    // Above init, which already needs some of this.
    private val wireless =
        WirelessDebugging(application, viewModelScope, localState, prefs, ::askAboutRisk, ::showMessage, ::showPortFailure)
    private val news = ProjectNews(application, viewModelScope, localState, prefs)
    private val sharing = ShareActions(application, viewModelScope, localState, prefs, ::openSubPage, ::showMessage)

    /** The wallpaper keeps its own settings. This needs a place here, as they do not hold on to who listens. */
    private val aliveListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> noteAliveSettings() }

    init {
        noteAliveSettings()
        alive.listen(aliveListener)
        news.findDownloadedUpdate()
        news.checkForUpdate()
        viewModelScope.launch {
            // Not before everything below is there as well.
            yield()
            localState.value.pageStack.forEach(::loadFor)
            localState.map { Place(it.selectedTab, it.pageStack) }.distinctUntilChanged().collect { savedState.place = it }
        }
        viewModelScope.launch {
            delay(FRAMEWORK_CONNECT_GRACE_MS)
            localState.value = localState.value.copy(frameworkChecked = true)
        }
        viewModelScope.launch {
            var isKnown = false
            Framework.status.collect { fw ->
                if (fw.isBound && isKnown) {
                    refreshHookReports()
                } else if (fw.isBound) {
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
                isKnown = fw.isBound
            }
        }
    }

    val uiState: StateFlow<HyperGoUiState> = combine(
        localState,
        Framework.status
    ) { local, fw ->
        local.copy(framework = fw)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = localState.value
    )

    /** Whether a restart takes so long that the app has to show it. */
    val showsRestart: StateFlow<Boolean> = localState.map { it.restartInProgress }.distinctUntilChanged().afterAMoment()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val wifiStaticIpState: StateFlow<WifiStaticIpState> = wireless.wifiStaticIpState
    val wirelessAdbBusy: StateFlow<Boolean> = wireless.wirelessAdbBusy
    val staticIpResult: StateFlow<ActionResult?> = wireless.staticIpResult

    fun selectTab(tab: HyperGoTab) {
        localState.value = localState.value.onTab(tab)
    }

    fun openSearch() {
        localState.value = localState.value.withSearch()
    }

    fun closeSearch() {
        localState.value = localState.value.withoutSearch()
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

    /** Opens what was found by the search, on a page or on a tab. */
    fun openFeature(feature: SearchableFeature) {
        val row = HighlightedRow(feature.title(getApplication<Application>().resources), feature.sectionRes)
        when {
            feature.themes?.contains(localState.value.appearance.theme) == false -> {
                val theme = HyperGoApp.str(R.string.interface_style)
                showPage(feature.targetPage, highlight = HighlightedRow(theme))
                showMessage(HyperGoApp.str(R.string.change_other_setting_first, row.title, theme))
            }
            feature.opensPage -> openSubPage(feature.targetPage)
            feature.tab == null -> openSubPageAt(feature.targetPage, row)
            else -> {
                selectTab(feature.tab)
                localState.value = localState.value.copy(highlightedRow = row)
            }
        }
    }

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
            showPage(target, highlight = HighlightedRow(gateTitle, gate.groupRes))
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
        if (page in HomeCategory.settingPages) rememberRecentPage(page)
        loadFor(page)
    }

    /** Reads what [page] shows and nobody else needs. */
    private fun loadFor(page: HyperGoSubPage) {
        when (page) {
            HyperGoSubPage.DIAGNOSTICS_LOGS -> {
                refreshFramework()
                refreshHookReports()
                refreshLauncherFuse()
            }
            HyperGoSubPage.FULL_LOG -> loadFullLog()
            HyperGoSubPage.ADVANCED_TOOLS -> {
                localState.value = localState.value.copy(prefsSnapshot = prefs.readAllLocalPrefsSnapshot())
                refreshLauncherFuse()
            }
            HyperGoSubPage.SCOPE_HOT_RELOAD -> refreshFramework()
            HyperGoSubPage.ANNOUNCEMENTS -> news.checkForAnnouncements()
            else -> Unit
        }
    }

    private fun rememberRecentPage(page: HyperGoSubPage) {
        viewModelScope.launch {
            // Wait until the page covers the home screen, so that nothing moves under the finger.
            delay(PAGE_TRANSITION_MS)
            val recent = recentAfter(page, localState.value.recentPages)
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

    /** Goes back one page, or to the tab the first page was opened from. False when the page has something to ask first. */
    fun navigateBack(): Boolean {
        val draft = localState.value.lightDraft
        if (localState.value.activeSubPage == HyperGoSubPage.LIGHT_WORKSHOP && draft?.isChanged == true) {
            localState.value = localState.value.copy(lightDraft = draft.copy(prompt = LightDraft.Prompt.DISCARD))
            return false
        }
        closeSubPage()
        return true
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
        localState.value = localState.value.copy(feedback = HyperGoMessage(text, canUndo, undoHistory.newestId ?: 0))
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

    // region News about HyperGO itself, see ProjectNews

    fun setUpdateCheckEnabled(enabled: Boolean) = news.setUpdateCheckEnabled(enabled)

    fun setAnnouncementsEnabled(enabled: Boolean?) = news.setAnnouncementsEnabled(enabled)

    fun refreshNews() = news.refreshNews()

    fun markAnnouncementsSeen() = news.markAnnouncementsSeen()

    fun dismissAnnouncement(shown: Announcement) = news.dismissAnnouncement(shown)

    fun answerSupportRequest(again: Boolean) = news.answerSupportRequest(again)

    fun ignoreUpdate() {
        val update = localState.value.update ?: return
        undoable(HyperGoApp.str(R.string.update_ignored, update.name)) { news.ignore(update.tag) }
    }

    fun searchForUpdate() = news.searchForUpdate()

    fun downloadUpdate() = news.downloadUpdate()

    fun cancelUpdateDownload() = news.cancelUpdateDownload()

    fun installUpdate() = news.installUpdate()

    fun refreshStars() = news.refreshStars()

    // endregion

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
        localState.value = current.copy(statusBar = statusBar, system = system, hasChangedSettings = current.hasChangedSettings || isChanged)
        if (isChanged) {
            prefs.hasChangedSettings = true
            save()
        }
    }

    private fun noteAliveSettings() {
        if (localState.value.hasChangedSettings || !alive.isUsed) return
        prefs.hasChangedSettings = true
        localState.value = localState.value.copy(hasChangedSettings = true)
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
        alive.ignore(aliveListener)
        finishSaving()
    }

    /** The state around a reset, preset, import or [replace]. */
    private class UndoPoint(
        val before: HyperGoUiState,
        val after: HyperGoUiState,
        val aliveBefore: Map<String, Any>,
        val aliveAfter: Map<String, Any>,
        /** Whether a setting that the user changed again since stays like that. */
        val keepsEdits: Boolean
    )

    private val alive get() = AliveSettings.of(getApplication())

    /** All that is stored, by key, and what is only about to be, see [save]. */
    private fun storedNow(): BackupContent {
        val state = localState.value
        val values = prefs.readAllLocalPrefsSnapshot().filterKeys { !BackupAndRestoreHelper.isInternal(it) }.mapNotNull { (key, value) -> value?.let { key to it } }
        val switches = mapOf(PrefKeys.MODULE_ENABLED to state.moduleEnabled, PrefKeys.DEBUG_LOG_ENABLED to state.debugLogEnabled)
        return BackupContent(values.toMap() + state.config.toValues() + switches, 0L, alive.saved())
    }

    private fun keepBigChange(change: BigChange?) {
        bigChanges.last = change
        localState.value = localState.value.copy(bigChange = change)
    }

    /** Runs [change] and offers to undo it. One of a [kind] can also be taken back later, until the next one. */
    private fun undoable(
        message: String, keepsEdits: Boolean = true, kind: BigChange.Kind? = null, preset: HyperGoPreset? = null, change: () -> Unit
    ) {
        val before = localState.value
        val aliveBefore = alive.saved()
        val storedBefore = if (kind != null) storedNow() else null
        change()
        if (kind != null && storedBefore != null && (localState.value != before || alive.saved() != aliveBefore)) {
            keepBigChange(BigChange.of(kind, preset, System.currentTimeMillis(), storedBefore, storedNow(), before.config.toValues().keys))
        }
        val after = localState.value
        val aliveAfter = alive.saved()
        if (after == before && aliveAfter == aliveBefore) {
            // A second tap on a preset must not end the offer to undo the first one.
            if (undoHistory.newestId == null) showMessage(message)
            return
        }
        undoHistory.add(UndoPoint(before, after, aliveBefore, aliveAfter, keepsEdits))
        showMessage(message, canUndo = true)
    }

    /**
     * For a [change] on a page that overwrites a whole block the user may have arranged, like a preset or what was copied.
     * Undo brings that block back as it was, even if it was edited since, and leaves all other settings alone.
     */
    fun replace(message: String, change: () -> Unit) = undoable(message, keepsEdits = false, change = change)

    /** Takes the place of the message about the import, reset or undo that changed the port, so it offers the same undo. */
    private fun showPortFailure(result: WirelessAdbActionResult) {
        undoHistory.offerAgain()
        val text = if (result.isRootDenied) HyperGoApp.str(R.string.fixed_port_kept_without_root) else result.message
        showMessage(text, canUndo = undoHistory.newestId != null)
    }

    /** The message that offered to undo step [id] is gone. */
    fun endUndoOffer(id: Int) {
        undoHistory.offerEnded(id)
        news.removeIgnoredDownload()
    }

    /** Takes back the change that the message with [id] was about. */
    fun undoLastChange(id: Int) {
        val point = undoHistory.take(id) ?: return
        val before = point.before
        val after = point.after
        val current = localState.value
        val lights = undoLights(before.lights, after.lights, current.lights)
        if (lights == null) {
            undoHistory.newestId?.let(undoHistory::offerEnded)
            showMessage(HyperGoApp.str(R.string.light_limit, CustomLight.MAX_COUNT))
            return
        }
        if (lights != current.lights) storeLights(lights)
        alive.undo(point.aliveBefore, point.aliveAfter)

        // Restore a field only if the operation changed it.
        fun <T> revert(get: HyperGoUiState.() -> T, set: (T) -> Unit) {
            val was = before.get()
            val applied = after.get()
            if (was != applied && (!point.keepsEdits || current.get() == applied)) set(was)
        }
        revert({ appearance }) { was ->
            prefs.saveLook(was)
            setAppearance(undoAppearance(was, after.appearance, current.appearance))
        }
        revert({ themeMode }, ::setThemeMode)
        revert({ predictiveBackEnabled }, ::setPredictiveBackEnabled)
        revert({ updateCheckEnabled }, ::setUpdateCheckEnabled)
        revert({ ignoredUpdate }, news::ignore)
        revert({ announcementsChoice }, ::setAnnouncementsEnabled)
        revert({ moduleEnabled }, ::setModuleEnabled)
        revert({ debugLogEnabled }, ::setDebugLogEnabled)
        revert({ festiveEnabled }, ::setFestiveEnabled)
        revert({ bigChange }, ::keepBigChange)
        restore(undoConfig(before.config, after.config, current.config, point.keepsEdits))
        syncLauncherIcon()
        val hasMore = undoHistory.newestId != null
        showMessage(HyperGoApp.str(if (hasMore) R.string.change_undone_more else R.string.change_undone), canUndo = hasMore)
    }

    /** Applies the stored launcher icon choice after the whole configuration was replaced. */
    private fun syncLauncherIcon() {
        val ctx = getApplication<Application>()
        val hidden = localState.value.system.engineering.hideLauncherIcon
        if (LauncherIconHelper.isHidden(ctx) != hidden) LauncherIconHelper.setHidden(ctx, hidden)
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
        wireless.syncFixedPort(before)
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

    fun resetStatusBarConfig() = undoable(HyperGoApp.str(R.string.status_bar_settings_reset), kind = BigChange.Kind.RESET_STATUS_BAR) {
        store(statusBar = SettingCatalog.resetAll(localState.value.config).statusBar)
    }

    fun resetAllConfig() = undoable(HyperGoApp.str(R.string.all_module_settings_restored_defaults), kind = BigChange.Kind.RESET_ALL) {
        setModuleEnabled(true)
        setDebugLogEnabled(false)
        restore(SettingCatalog.resetAll(localState.value.config))
        syncLauncherIcon()
    }

    // region Sharing, see ShareActions; an import or a preset is taken over in applyImport

    fun openPreset(preset: HyperGoPreset) = sharing.openPreset(preset)

    fun exportBackupToUri(uri: Uri) = sharing.exportBackupToUri(uri)

    fun openShare(page: HyperGoSubPage?) = sharing.openShare(page)

    fun updateShare(draft: ShareDraft) = sharing.updateShare(draft)

    fun shareCode(): String? = sharing.shareCode()

    fun shareAsFile() = sharing.shareAsFile()

    fun shareAsPicture(picture: SharePicture) = sharing.shareAsPicture(picture)

    fun readShared(text: String?) = sharing.readShared(text)

    fun readSharedFrom(uri: Uri) = sharing.readSharedFrom(uri)

    fun updateImport(draft: ImportDraft) = sharing.updateImport(draft)

    // endregion

    /** Shows what would go back to how it was before the last big change. */
    fun openBigChange() {
        val draft = localState.value.bigChange?.let(::previewOf)
        if (draft != null && draft.availableCount > 0) return sharing.openImport(draft)
        keepBigChange(null)
        showMessage(HyperGoApp.str(R.string.import_same))
    }

    private fun previewOf(change: BigChange): ImportDraft? = change.read()?.let { (before, after) ->
        Sharing.preview(change, before, after, localState.value.config, storedNow().values, alive.undone(before.alive, after.alive).keys)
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
        val wallpapers = draft.wallpapers.filter { it.id in draft.selectedWallpapers }
        val space = (AliveDesign.MAX_COUNT - alive.designs.size).coerceAtLeast(0)
        if (wallpapers.size > space) {
            showMessage(HyperGoApp.str(R.string.import_wallpaper_room, space, wallpapers.size))
            return
        }
        val base = current.config
        val result = draft.applyTo(base)
        val others = draft.selectedOthers
        val count = draft.selected.count { it.differs(base, result) } +
            lights.size + wallpapers.size + listOfNotNull(others, draft.selectedModuleEnabled, draft.selectedAlive.ifEmpty { null }).size
        if (count == 0) {
            showMessage(HyperGoApp.str(R.string.import_same))
            return
        }
        for (risk in draft.risks) prefs.acceptRisk(risk.name)
        finishSaving()
        val earlier = draft.bigChange
        val message = when {
            earlier != null -> HyperGoApp.str(R.string.big_change_restored, count)
            draft.preset != null -> HyperGoApp.str(R.string.preset_applied, HyperGoApp.str(draft.preset.titleRes))
            else -> HyperGoApp.str(R.string.import_done, count)
        }
        undoable(message, kind = draft.keptAs(current.bigChange), preset = draft.preset) {
            val before = current.system.framework
            if (others != null) restoreOthers(others)
            draft.selectedModuleEnabled?.let(::setModuleEnabled)
            store(result.statusBar, result.system)
            if (lights.isNotEmpty()) storeLights(current.lights + lights)
            if (draft.selectedAlive.isNotEmpty()) {
                if (earlier == null) alive.restore(draft.selectedAlive) else earlier.read()?.let { (before, after) -> alive.undo(before.alive, after.alive) }
            }
            alive.add(wallpapers)
            syncLauncherIcon()
            wireless.syncFixedPort(before)
            // Something may have been left out, to go back to later.
            if (earlier != null && previewOf(earlier)?.availableCount == 0) keepBigChange(null)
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
            announcementsChoice = prefs.announcementsChoice,
            announcements = ProjectNews.knownAnnouncements(prefs),
            debugLogEnabled = prefs.debugLogEnabled
        )
    }

    /** Stores the file as [targetFileName]; `null` when nobody knows any more what it was chosen for. */
    fun importRemoteFileFromUri(targetFileName: String?, uri: Uri) {
        if (targetFileName.isNullOrBlank()) return showMessage(HyperGoApp.str(R.string.import_failed_retry))
        // Chinese fonts are often around 20 MB
        val maxBytes = (if (targetFileName.endsWith(".ttf")) 48 else 8) * 1024 * 1024
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            // If the system closed HyperGO in the meantime, LSPosed is only just connecting again.
            if (!localState.value.frameworkChecked) withTimeoutOrNull(FRAMEWORK_CONNECT_GRACE_MS) { Framework.status.first { it.isBound } }
            var isImported = false
            val resultMsg = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: return@runCatching HyperGoApp.str(R.string.couldnt_read_file)
                    if (bytes.isEmpty()) return@runCatching HyperGoApp.str(R.string.file_is_empty)
                    if (bytes.size > maxBytes) return@runCatching HyperGoApp.str(R.string.file_is_too_large)
                    isImported = RemoteFiles.write(targetFileName, bytes)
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
                    RemoteFiles.write(file, bytes)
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
        viewModelScope.launch {
            if (withContext(Dispatchers.IO) { RemoteFiles.write(PrefKeys.REMOTE_FILE_CUSTOM_FONT, bytes) }) {
                updateStatusBar { it.copy(fontEnabled = true, fontMode = 2, fileRevision = it.fileRevision + 1) }
                showMessage(HyperGoApp.str(R.string.workshop_status_bar_font_set))
            } else {
                showMessage(HyperGoApp.str(R.string.framework_not_connected_nothing_was_written))
            }
        }
    }

    /** The pages say what is not on this phone once that is known. */
    fun refreshInstalledApps() {
        viewModelScope.launch {
            val (installed, hasKey) = withContext(Dispatchers.IO) { ModuleScopes.readInstalled() to hasAiKey() }
            val state = localState.value
            localState.value = state.copy(
                // Every phone has System UI, so an answer without it says nothing about the others.
                installedApps = installed.takeIf { "com.android.systemui" in it },
                unsupportedPages = if (hasKey) state.unsupportedPages - HyperGoSubPage.AI_KEY else state.unsupportedPages + HyperGoSubPage.AI_KEY
            )
        }
    }

    fun refreshFramework() {
        viewModelScope.launch(Dispatchers.IO) { Framework.refresh() }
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

    /** Records that the hosts of [scopes] now run with the settings of [then], and that HyperGO is in the [started] apps. */
    private fun markRestarted(
        scopes: Set<RestartScope>,
        then: HyperGoUiState,
        started: Set<String> = scopes.flatMapTo(HashSet()) { it.allPackages + it.reportedBy }
    ) {
        if (scopes.isEmpty() && started.isEmpty()) return
        val current = localState.value
        val loaded = RunningConfigStore.startedWith(then.system, then.moduleEnabled)
        val running = current.running.copy(
            system = SettingCatalog.afterRestart(current.running.system, loaded.system, scopes),
            systemUiHooked = if (RestartScope.SYSTEM_UI in scopes || RestartScope.LAUNCHER in scopes) {
                loaded.systemUiHooked
            } else {
                current.running.systemUiHooked
            },
            addedApps = current.running.addedApps - started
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

    /** For a sheet that opens: how an earlier restart ended says nothing about what waits now. */
    fun forgetRestartResult() {
        localState.value = localState.value.copy(restartResult = null)
    }

    /** Runs a restart command and reports how it ended, including missing root access. */
    private fun runRestart(
        restartedScopes: Set<RestartScope>,
        restartedPackages: Set<String> = restartedScopes.flatMapTo(HashSet()) { it.allPackages },
        successMessage: (RestartResult) -> String = { it.message },
        command: suspend () -> RestartResult
    ) {
        if (localState.value.restartInProgress) {
            showMessage(HyperGoApp.str(R.string.restart_in_progress))
            return
        }
        finishSaving()
        // Changes made while the command runs may miss the restart, so they stay pending.
        val before = localState.value
        localState.value = before.copy(restartInProgress = true, restartResult = null)
        val startedAt = System.currentTimeMillis()
        viewModelScope.launch {
            try {
                val result = command()
                val text = if (result.success) successMessage(result) else result.message
                localState.value = localState.value.copy(restartResult = ActionResult(text, result.success))
                showMessage(text)
                if (result.success) {
                    prefs.hasUsedRoot = true
                    markRestarted(restartedScopes, before, restartedPackages)
                    // A hook that was turned off gets another chance in the new process.
                    if (before.nativeHomeFuseTripped) refreshLauncherFuse()
                    reportRestartSoon(restartedPackages, startedAt)
                } else {
                    if (result.isRootDenied) {
                        localState.value = localState.value.copy(
                            installedRootManager = RootRestartHelper.detectInstalledRootManager(getApplication()),
                            needsRootAuthPrompt = true,
                            canRebootInstead = true
                        )
                    }
                }
            } finally {
                localState.value = localState.value.copy(restartInProgress = false)
            }
        }
    }

    fun requestMissingScopes(missing: List<String>) {
        Framework.requestMissingScopes(missing, onApproved = ::noteAddedScopes, onMessage = ::showMessage)
    }

    /** Apps that are running only let HyperGO in when they start the next time. */
    private fun noteAddedScopes(approved: List<String>) {
        val state = localState.value
        val added = SettingApps.hostsOf(approved)
        val running = state.running.copy(addedApps = state.running.addedApps + added)
        runningStore.save(running)
        localState.value = state.copy(running = running)
        val waiting = SettingCatalog.pending(state.system, systemUiHooked = true, state.config, added).map { it.scope }
        showMessage(
            when {
                waiting.isEmpty() -> HyperGoApp.str(R.string.scopes_added, approved.size)
                waiting.any { it.needsReboot } -> HyperGoApp.str(R.string.scopes_added_reboot)
                else -> HyperGoApp.str(
                    R.string.scopes_added_restart,
                    waiting.joinToString(HyperGoApp.str(R.string.list_separator)) { HyperGoApp.str(it.labelRes) }
                )
            }
        )
    }

    fun triggerHotReload() {
        Framework.triggerHotReloadTargets { msg ->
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
            restartedPackages = setOf(pkg),
            successMessage = { result ->
                if (pkg == "com.miui.home") {
                    HyperGoApp.str(R.string.restarted_launcher_detail, result.message)
                } else {
                    result.message
                }
            }
        ) { RootRestartHelper.restartSinglePackage(pkg) }
    }

    // region Wireless debugging, see WirelessDebugging

    fun refreshWirelessAdbState() = wireless.refreshWirelessAdbState()

    fun setFixedTcpPortEnabled(
        enabled: Boolean,
        port: Int = localState.value.system.framework.adbFixedTcpPort
    ) = wireless.setFixedTcpPortEnabled(enabled, port)

    fun updateFixedTcpPortNumber(port: Int) = wireless.updateFixedTcpPortNumber(port)

    fun applyCurrentWifiStaticIp(targetIp: String, disableRandomMac: Boolean = true) =
        wireless.applyCurrentWifiStaticIp(targetIp, disableRandomMac)

    fun restoreCurrentWifiDhcp() = wireless.restoreCurrentWifiDhcp()

    fun forgetStaticIpResult() = wireless.forgetStaticIpResult()

    // endregion

    /** After a restart, once the apps had time to start and report. */
    private fun refreshReportsSoon() {
        viewModelScope.launch {
            delay(REPORT_DELAY_MS)
            refreshHookReports()
        }
    }

    /** The same, and then says whether everything in [restarted] works, once all of it has reported. */
    private fun reportRestartSoon(restarted: Set<String>, startedAt: Long) {
        viewModelScope.launch {
            repeat(REPORT_TRIES) { attempt ->
                delay(REPORT_DELAY_MS)
                if (attempt == 0 && RunRecord.LAUNCHER in restarted) readLauncherFuse()
                val reports = readHookReports() ?: return@launch
                val state = localState.value
                if (!state.moduleEnabled) return@launch
                // The others have nothing to report.
                val packages = restarted.filterTo(HashSet()) { ModuleScopes.isSelected(it, Framework.status.value.scopes) }
                val count = RunRecord.notWorkingAfterRestart(reports, state.config, packages, startedAt, state.isLauncherStopped)
                    ?: return@repeat
                showMessage(
                    if (count == 0) HyperGoApp.str(R.string.restarted_works) else HyperGoApp.str(R.string.restarted_not_working, count)
                )
                return@launch
            }
        }
    }

    fun refreshHookReports() {
        viewModelScope.launch { readHookReports() }
    }

    private suspend fun readHookReports(): HookReports? {
        if (!Framework.status.value.isBound) return null
        val reports = HookReports.read()
        localState.value = localState.value.copy(hookReports = reports, hookReportsRead = true)
        if (reports != null) noticeRestarts(reports)
        return reports
    }

    /** Apps also restart without HyperGO, which leaves nothing to do for the changes that waited for it. */
    private fun noticeRestarts(reports: HookReports) {
        val state = localState.value
        if (!state.moduleEnabled) return
        val started = state.running.startedApps(reports)
        markRestarted(SettingCatalog.restartedSince(state.running, state.config, reports, runningStore::changedAt), state, started)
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
        viewModelScope.launch { readLauncherFuse() }
    }

    private suspend fun readLauncherFuse() {
        val launcherTripped = DiagnosticTools.isLauncherFuseTripped()
        if (launcherTripped == null) {
            prefs.hasUsedRoot = false
            return
        }
        localState.value = localState.value.copy(nativeHomeFuseTripped = launcherTripped)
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

    fun shareReport(withModules: Boolean) = exportReport(withModules) { app, file ->
        val isShared = file != null && SharedFiles.share(app, file, "application/zip")
        if (isShared) localState.value = localState.value.copy(isReportShared = true)
        isShared
    }

    /** Needs no other app, as some cannot open what is shared with them. */
    fun saveReport(target: Uri, withModules: Boolean) = exportReport(withModules) { app, file ->
        val name = withContext(Dispatchers.IO) { SharedFiles.save(app, file, target) }
        if (name != null) localState.value = localState.value.copy(savedReport = name)
        name != null
    }

    /** Collects a report file and hands it to [deliver], without one when that failed. It tells whether the file got there. */
    private fun exportReport(withModules: Boolean, deliver: suspend (Application, File?) -> Boolean) {
        if (localState.value.isExporting) return
        finishSaving()
        localState.value = localState.value.copy(isExporting = true)
        viewModelScope.launch {
            val app = getApplication<Application>()
            val framework = Framework.status.value
            val reports = HookReports.read()
            val problems = reports?.let { RunRecord.of(it, localState.value.config).problems }.orEmpty().map {
                "${it.packageName}：${app.getString(it.page.titleRes)}，${it.details.replace("\n", " | ")}"
            }
            val settings = withContext(Dispatchers.Default) { reportSettings(prefs.readAllLocalPrefsSnapshot()) }
            val file = ReportExporter.create(app, settings, framework, reports, problems, withModules)
            val isDelivered = deliver(app, file)
            localState.value = localState.value.copy(isExporting = false, hookReports = reports)
            if (!isDelivered) showMessage(HyperGoApp.str(R.string.run_export_failed))
        }
    }

    fun clearNativeHomeFuse() {
        viewModelScope.launch {
            val res = DiagnosticTools.runRootCommand(
                "rm -f ${DiagnosticTools.LAUNCHER_FUSE_FILE}"
            )
            if (res.exitCode == 0) withContext(Dispatchers.IO) { HomeNativeConfigBridgeStrategy.resetFuse() }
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

        /** An app that was restarted needs a moment until it has reported. */
        private const val REPORT_DELAY_MS = 4_000L
        private const val REPORT_TRIES = 3
        const val MAX_IMAGE_SIDE = 2800f
    }
}
