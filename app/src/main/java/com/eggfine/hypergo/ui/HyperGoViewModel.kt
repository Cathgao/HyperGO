package com.eggfine.hypergo.ui

import com.eggfine.hypergo.data.Framework
import com.eggfine.hypergo.data.RemoteFiles
import java.time.LocalDate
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
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eggfine.hypergo.BuildConfig
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.ModuleScopes
import com.eggfine.hypergo.data.Announcement
import com.eggfine.hypergo.data.Announcements
import com.eggfine.hypergo.data.AppTheme
import com.eggfine.hypergo.data.AppVersion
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
import com.eggfine.hypergo.data.Project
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
import com.eggfine.hypergo.data.UpdateChecker
import com.eggfine.hypergo.data.UpdateDownload
import com.eggfine.hypergo.data.UpdateDownloader
import com.eggfine.hypergo.data.UpdateException
import com.eggfine.hypergo.hook.core.FrameworkCoreConfig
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
import com.eggfine.hypergo.ui.share.QrCode
import com.eggfine.hypergo.ui.share.ShareDraft
import com.eggfine.hypergo.ui.share.SharePicture
import com.eggfine.hypergo.ui.share.SharedConfigCodec
import com.eggfine.hypergo.ui.share.SharedFiles
import com.eggfine.hypergo.ui.share.Sharing
import com.eggfine.hypergo.ui.share.reportSettings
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

/** The name the phone shows for an app. */
internal fun Context.nameOf(packageName: String): String = runCatching {
    packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
}.getOrDefault(packageName)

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
            announcementsChoice = prefs.announcementsChoice,
            announcements = knownAnnouncements(),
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
            pinned = prefs.pinnedKeys.mapNotNull(PinnedItem::fromKey),
            recentPages = prefs.recentPageNames.mapNotNull { name -> HomeCategory.shortcutPages.firstOrNull { it.name == name } }
        ).let { it.copy(running = runningStore.load(it.system, it.moduleEnabled)) }
    )

    private val undoHistory = UndoHistory<UndoPoint>()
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
        if (page in HomeCategory.shortcutPages) rememberRecentPage(page)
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
            HyperGoSubPage.ANNOUNCEMENTS -> checkForAnnouncements()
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

    fun setUpdateCheckEnabled(enabled: Boolean) {
        prefs.updateCheckEnabled = enabled
        localState.value = localState.value.copy(updateCheckEnabled = enabled, update = knownUpdate())
        if (enabled) checkForUpdate()
        showAnnouncements()
        checkForAnnouncements()
    }

    /** With `null` they go with the update check again. */
    fun setAnnouncementsEnabled(enabled: Boolean?) {
        prefs.announcementsChoice = enabled
        showAnnouncements()
        checkForAnnouncements()
    }

    /** Whenever the app comes to the front: it may have been in the background for days. */
    fun refreshNews() {
        showAnnouncements()
        checkForAnnouncements()
        countDayOfUse()
    }

    private fun knownAnnouncements(): List<Announcement> = prefs.announcements?.takeIf { prefs.announcementsEnabled }
        ?.let { Announcements.parse(it, BuildConfig.VERSION_CODE, LocalDate.now()) }.orEmpty()

    private fun showAnnouncements() {
        localState.value = localState.value.copy(
            announcementsChoice = prefs.announcementsChoice,
            announcements = knownAnnouncements(),
            seenAnnouncements = prefs.seenAnnouncements
        )
    }

    private var announcementsJob: Job? = null

    /** Asks GitHub every few hours at most. Without an answer everything stays as it is. */
    private fun checkForAnnouncements() {
        val sinceLastCheck = System.currentTimeMillis() - prefs.lastAnnouncementCheck
        if (!prefs.announcementsEnabled || sinceLastCheck in 0..PROJECT_AGE_MS || announcementsJob?.isActive == true) return
        announcementsJob = viewModelScope.launch {
            prefs.announcements = Project.announcements(
                onReached = { prefs.lastAnnouncementCheck = System.currentTimeMillis() }
            ) ?: return@launch
            showAnnouncements()
        }
    }

    /** For the page with all of them. */
    fun markAnnouncementsSeen() {
        viewModelScope.launch {
            // Wait until the page covers the home screen, so that its card does not vanish in view.
            delay(PAGE_TRANSITION_MS)
            markSeen { true }
        }
    }

    /** Closes the card on the home page. What is older and was not shown is no news any more either. */
    fun dismissAnnouncement(shown: Announcement) = markSeen { it.id == shown.id || it.date < shown.date }

    private fun markSeen(isSeen: (Announcement) -> Boolean) {
        // Turned off there are none to see, which says nothing about those seen before.
        if (!localState.value.announcementsEnabled) return
        val before = localState.value.seenAnnouncements
        // Those that are gone from the file need no memory.
        val seen = localState.value.announcements.filter { it.id in before || isSeen(it) }.map { it.id }.toSet()
        if (seen == before) return
        prefs.seenAnnouncements = seen
        localState.value = localState.value.copy(seenAnnouncements = seen)
    }

    private fun countDayOfUse() {
        val today = LocalDate.now().toEpochDay()
        val request = prefs.supportRequest.usedOn(today)
        if (request != prefs.supportRequest) prefs.supportRequest = request
        localState.value = localState.value.copy(asksForSupport = request.isDue(today))
    }

    /** [again] asks once more after a while; who has helped, or was asked twice, is left in peace. */
    fun answerSupportRequest(again: Boolean) {
        val request = prefs.supportRequest
        prefs.supportRequest = if (again) request.later(LocalDate.now().toEpochDay()) else request.never()
        localState.value = localState.value.copy(asksForSupport = false)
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

    /** Runs [change] and offers to undo it. */
    private fun undoable(message: String, keepsEdits: Boolean = true, change: () -> Unit) {
        val before = localState.value
        val aliveBefore = alive.saved()
        change()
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
    fun replace(message: String, change: () -> Unit) = undoable(message, keepsEdits = false, change)

    /** The message that offered to undo step [id] is gone. */
    fun endUndoOffer(id: Int) = undoHistory.offerEnded(id)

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
        revert({ announcementsChoice }, ::setAnnouncementsEnabled)
        revert({ moduleEnabled }, ::setModuleEnabled)
        revert({ debugLogEnabled }, ::setDebugLogEnabled)
        revert({ festiveEnabled }, ::setFestiveEnabled)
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
        undoable(HyperGoApp.str(R.string.preset_applied, HyperGoApp.str(preset.titleRes))) {
            val changed = preset.applyTo(localState.value.config)
            store(changed.statusBar, changed.system)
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
        store(statusBar = SettingCatalog.resetAll(localState.value.config).statusBar)
    }

    fun resetAllConfig() = undoable(HyperGoApp.str(R.string.all_module_settings_restored_defaults)) {
        setModuleEnabled(true)
        setDebugLogEnabled(false)
        restore(SettingCatalog.resetAll(localState.value.config))
        syncLauncherIcon()
    }

    fun exportBackupToUri(uri: Uri) {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            // A provider may well be a cloud.
            val res = withContext(Dispatchers.IO) { BackupAndRestoreHelper.exportToUri(ctx, prefs, uri) }
            val msg = res.fold(
                onSuccess = { count -> HyperGoApp.str(R.string.settings_exported_items, count) },
                onFailure = { e -> HyperGoApp.str(R.string.export_failed, e.message ?: e.javaClass.simpleName) }
            )
            showMessage(msg)
        }
    }

    /** Opens the page to share settings from; [page] is where they belong, `null` offers all of them. */
    fun openShare(page: HyperGoSubPage?) {
        val state = localState.value
        localState.value = state.copy(shareDraft = Sharing.draft(state.config, page, state.lights, alive.designs))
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
                openImport(Sharing.preview(backup, localState.value.config, prefs.readAllLocalPrefsSnapshot(), alive.differs(backup.alive)))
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
            lights.size + wallpapers.size + (if (others != null) 1 else 0) + if (draft.selectedAlive.isNotEmpty()) 1 else 0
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
            if (draft.selectedAlive.isNotEmpty()) alive.restore(draft.selectedAlive)
            alive.add(wallpapers)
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
            announcementsChoice = prefs.announcementsChoice,
            announcements = knownAnnouncements(),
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

    /** Runs a restart command and reports how it ended, including missing root access. */
    private fun runRestart(
        restartedScopes: Set<RestartScope>,
        restartedPackages: Set<String> = restartedScopes.flatMapTo(HashSet()) { it.allPackages },
        successMessage: (RestartResult) -> String = { it.message },
        command: suspend () -> RestartResult
    ) {
        if (localState.value.restartInProgress) return
        finishSaving()
        // Changes made while the command runs may miss the restart, so they stay pending.
        val before = localState.value
        localState.value = before.copy(restartInProgress = true)
        val startedAt = System.currentTimeMillis()
        viewModelScope.launch {
            try {
                val result = command()
                if (result.success) {
                    prefs.hasUsedRoot = true
                    markRestarted(restartedScopes, before, restartedPackages)
                    showMessage(successMessage(result))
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
                    showMessage(result.message)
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
                        needsRootAuthPrompt = true,
                        canRebootInstead = false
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

    /** For the about page; asks at most every few hours, and never when HyperGO may not look for updates. */
    fun refreshStars() {
        val known = prefs.stars
        localState.value = localState.value.copy(stars = known)
        val age = System.currentTimeMillis() - prefs.starsReadAt
        if (!prefs.updateCheckEnabled || known != null && age in 0..PROJECT_AGE_MS) return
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

        /** What GitHub says about the project, its stars and announcements, is good for this long. */
        private const val PROJECT_AGE_MS = 6 * 60 * 60_000L

        /** An app that was restarted needs a moment until it has reported. */
        private const val REPORT_DELAY_MS = 4_000L
        private const val REPORT_TRIES = 3
        const val PAGE_TRANSITION_MS = 500L
        const val MAX_RECENT_PAGES = 10
        const val MAX_IMAGE_SIDE = 2800f
        const val UPDATE_CHECK_INTERVAL_MS = 24 * 60 * 60 * 1000L
    }
}
