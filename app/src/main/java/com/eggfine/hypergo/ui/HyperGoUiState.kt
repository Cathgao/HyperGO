package com.eggfine.hypergo.ui

import androidx.annotation.StringRes
import com.eggfine.hypergo.R
import java.time.LocalDate
import java.time.MonthDay
import com.eggfine.hypergo.data.FrameworkStatus
import com.eggfine.hypergo.data.Announcement
import com.eggfine.hypergo.data.Announcements
import com.eggfine.hypergo.data.AppTheme
import com.eggfine.hypergo.data.AppVersion
import com.eggfine.hypergo.data.CustomLight
import com.eggfine.hypergo.data.Festival
import com.eggfine.hypergo.data.Appearance
import com.eggfine.hypergo.data.HookReports
import com.eggfine.hypergo.data.LogEntry
import com.eggfine.hypergo.data.InstalledRootManager
import com.eggfine.hypergo.data.RunningConfig
import com.eggfine.hypergo.data.ThemeMode
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.data.UpdateDownload
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.PendingChanges
import com.eggfine.hypergo.ui.catalog.RiskySetting
import com.eggfine.hypergo.ui.catalog.SettingApps
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import com.eggfine.hypergo.ui.catalog.SettingEntry
import com.eggfine.hypergo.ui.designsystem.HighlightedRow
import com.eggfine.hypergo.ui.search.SearchableFeature
import com.eggfine.hypergo.ui.share.ImportDraft
import com.eggfine.hypergo.ui.share.ShareDraft
import kotlinx.coroutines.launch

/** The module log as far as it can be read. */
sealed interface FullLog {
    data object Loading : FullLog
    data object NeedsRoot : FullLog
    data class Entries(val list: List<LogEntry>) : FullLog
}

/** A short message at the bottom of the screen, optionally with an undo button. */
data class HyperGoMessage(
    val text: String,
    val canUndo: Boolean = false,
    /** The step of the [UndoHistory] that the button takes back. */
    val undoId: Int = 0
)

/** How something ended that the user waits for in a sheet. */
data class ActionResult(val text: String, val isSuccess: Boolean)

/** What became of the last look for a newer version since the app was started. A failure counts only if the user asked. */
enum class UpdateSearch { NONE, RUNNING, DONE, FAILED }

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

private const val MAX_RECENT_PAGES = 10

/** [recent] once [page] was opened, newest first. The list of the Flyme features is only the way to one of them. */
internal fun recentAfter(page: HyperGoSubPage, recent: List<HyperGoSubPage>): List<HyperGoSubPage> {
    val others = if (page.flymeDetail) recent - HyperGoSubPage.FLYME else recent
    return (listOf(page) + (others - page)).take(MAX_RECENT_PAGES)
}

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
    /** The tab to return to when the search is closed, if it had to leave one. */
    val searchedFrom: HyperGoTab? = null,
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
    /** The name of the last report file on the phone, as the user looks for it when they upload it. */
    val savedReport: String? = null,
    /** Shared or only offered to other apps, which does not put it on the phone. */
    val isReportShared: Boolean = false,
    /** `null` until GitHub has answered once. */
    val stars: Int? = null,
    /** What the hooked apps report; `null` while the system does not answer. */
    val hookReports: HookReports? = null,
    /** False until the system had its chance to answer. */
    val hookReportsRead: Boolean = false,
    val nativeHomeFuseTripped: Boolean = false,
    val terminalOutput: String = "",
    val prefsSnapshot: Map<String, Any?> = emptyMap(),
    val restartInProgress: Boolean = false,
    /** How the last restart ended, for the sheet it was started from: that one covers the messages. */
    val restartResult: ActionResult? = null,
    val riskPrompt: RiskPrompt? = null,
    /** Settings on their way out, and in. */
    val shareDraft: ShareDraft? = null,
    val importDraft: ImportDraft? = null,
    val needsRootAuthPrompt: Boolean = false,
    /** Whether that is about a restart, which the user can also do by hand. */
    val canRebootInstead: Boolean = false,
    val installedRootManager: InstalledRootManager? = null,
    val highlightedRow: HighlightedRow? = null,
    /** Pages for hardware this phone does not have. They say so, and are not suggested anywhere. */
    val unsupportedPages: Set<HyperGoSubPage> = emptySet(),
    /** The apps HyperGO works in, as far as this phone has them; `null` until that is known. */
    val installedApps: Set<String>? = null,
    val pinned: List<PinnedItem> = emptyList(),
    /** What can still be taken back after the offer to undo it is gone. */
    val bigChange: BigChange? = null,
    /** Pages opened last, newest first. */
    val recentPages: List<HyperGoSubPage> = emptyList(),
    /** Whether the user ever changed a setting, also one that is back at its default. */
    val hasChangedSettings: Boolean = false,
    val updateCheckEnabled: Boolean = true,
    /** `null` until the user decides, see [announcementsEnabled]. */
    val announcementsChoice: Boolean? = null,
    /** The newest first. */
    val announcements: List<Announcement> = emptyList(),
    val seenAnnouncements: Set<String> = emptySet(),
    /** Whether the home page may ask for a star or a donation today. */
    val asksForSupport: Boolean = false,
    /** The newest version that was found, while this one is older. The about page offers it in any case. */
    val newestVersion: AppVersion? = null,
    /** The tag of the version that the home page does not offer. */
    val ignoredUpdate: String? = null,
    val updateSearch: UpdateSearch = UpdateSearch.NONE,
    val lights: List<CustomLight> = emptyList(),
    val lightDraft: LightDraft? = null,
    val updateDownload: UpdateDownload = UpdateDownload.None
) {
    val uiStyle: UiStyle get() = appearance.theme.uiStyle

    /** A newer version, unless the user ignores it. One that they started to download is shown in any case. */
    val update: AppVersion?
        get() = newestVersion?.takeIf { updateDownload != UpdateDownload.None || updateCheckEnabled && it.tag != ignoredUpdate }

    val festival: Festival? get() = today.takeIf { festiveEnabled }

    /** Everything the app says about what works comes from here, so that no two places disagree. */
    val runRecord: RunRecord? by lazy(LazyThreadSafetyMode.NONE) {
        hookReports?.let { RunRecord.of(it, config, activeCounts) }
    }

    /** The launcher ignores the note about its crashes while the protection is off. */
    val isLauncherStopped: Boolean get() = nativeHomeFuseTripped && system.engineering.safeModeFuseEnabled

    /** Features that kept failing, and apps that kept crashing, until HyperGO turned itself off there. */
    val trippedCount: Int
        get() = (runRecord?.let { it.stopped.size + it.paused.size } ?: 0) + if (isLauncherStopped) 1 else 0

    /** [trippedCount] and the features that did not find their place or failed to start. */
    val notWorkingCount: Int
        get() = trippedCount + (runRecord?.let { it.notWorking.size - it.stopped.size } ?: 0)

    /** Whether a setting in use on [page] may have no effect. The run record says why. */
    fun mayNotWork(page: HyperGoSubPage): Boolean {
        if (!framework.isBound || !moduleEnabled) return false
        // All that HyperGO changes in the launcher itself.
        val usesLauncher = page == HyperGoSubPage.RECENTS && system.gestureNav.run { hideRecentsClearButton && enableZeroDexNativeHomePatch }
        val record = runRecord
        return isLauncherStopped && usesLauncher || record != null && (record.problemOn(page) != null || record.isPausedOn(page))
    }

    private val notInstalledPages: Set<HyperGoSubPage> by lazy(LazyThreadSafetyMode.NONE) {
        installedApps?.let(SettingApps::pagesNotInstalled).orEmpty()
    }

    /** Pages that can do nothing on this phone. */
    private val uselessPages: Set<HyperGoSubPage> get() = unsupportedPages + notInstalledPages

    /** Why [page] can do nothing on this phone, which its entry says instead of a count; `null` when it can. */
    @StringRes
    fun unavailable(page: HyperGoSubPage): Int? = when (page) {
        in unsupportedPages -> R.string.unsupported_device
        in notInstalledPages -> R.string.not_installed
        else -> null
    }

    /** The same for a row that leads to [feature]. What is on a tab only has its icon from a page. */
    @StringRes
    fun unavailable(feature: SearchableFeature): Int? = if (feature.tab != null) null else unavailable(feature.targetPage)

    /** Whether the phone has the app that [entry] works in. */
    fun isInstalled(entry: SettingEntry): Boolean = installedApps?.let { SettingApps.isInstalled(entry, it) } ?: true

    /** The apps that have to be selected in LSPosed before [page] works; see [SettingApps.notSelected]. */
    fun appsToSelect(page: HyperGoSubPage): List<String> {
        val installed = installedApps?.takeIf { framework.isBound && moduleEnabled && page !in unsupportedPages } ?: return emptyList()
        return SettingApps.notSelected(page, config, installed, framework.scopes)
    }

    val activeSubPage: HyperGoSubPage? get() = pageStack.lastOrNull()

    val config: ConfigSnapshot get() = ConfigSnapshot(statusBar, system)

    /** Changes that wait for a restart; empty while nothing is hooked or HyperGO is paused. */
    val pendingChanges: List<PendingChanges> by lazy(LazyThreadSafetyMode.NONE) {
        if (framework.isBound && moduleEnabled) {
            SettingCatalog.pending(running.system, running.systemUiHooked, config, running.addedApps)
                .map { change -> change.copy(entries = change.entries.filter(::isInstalled)) }
                .filter { it.entries.isNotEmpty() }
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

    val announcementsEnabled: Boolean get() = announcementsChoice ?: updateCheckEnabled

    /** A module that does not run yet needs its setup first, so only what is important gets in between. */
    val announcementOnHome: Announcement?
        get() = Announcements.forHome(announcements, seenAnnouncements, LocalDate.now())
            ?.takeIf { it.isImportant || status != ModuleStatus.INACTIVE }

    val unseenAnnouncements: Int get() = announcements.count { it.id !in seenAnnouncements }

    /** Nobody is asked for something while HyperGO has news or a problem, or may still find one. */
    val supportRequestOnHome: Boolean
        get() = asksForSupport && status == ModuleStatus.ACTIVE && hookReports != null && update == null && announcementOnHome == null

    /** What the home page shows of [pinned] and [recentPages]. */
    val pinnedOnHome: List<PinnedItem> get() = pinned.filter { it.page !in unsupportedPages }

    val recentOnHome: List<HyperGoSubPage>
        get() = (recentPages - uselessPages - pinned.filterIsInstance<PinnedItem.Page>().map { it.page }.toSet())
            .take(RECENT_PAGES_ON_HOME)

    /** What to look at first, until the user has pages of their own to come back to. */
    val suggestedOnHome: List<HyperGoSubPage>
        get() = if (recentPages.size >= RECENT_PAGES_ON_HOME) {
            emptyList()
        } else {
            (SUGGESTED_PAGES - uselessPages - recentPages.toSet() - pinned.map { it.page }.toSet()).take(RECENT_PAGES_ON_HOME)
        }

    /** Who has changed something already knows their way. Settings from before this was noted count as well. */
    val offersPresets: Boolean get() = !hasChangedSettings && modifiedSettings.isEmpty()

    /** What the search offers before anything is typed: the pages opened last, or those most people come for. */
    val recentInSearch: List<HyperGoSubPage> get() = (recentPages - uselessPages).take(RECENT_PAGES_ON_HOME)

    val suggestedInSearch: List<HyperGoSubPage>
        get() = if (recentInSearch.isEmpty()) (SUGGESTED_PAGES - uselessPages).take(RECENT_PAGES_ON_HOME) else emptyList()

    fun onTab(tab: HyperGoTab): HyperGoUiState = copy(
        selectedTab = tab,
        pageStack = emptyList(),
        highlightedRow = null,
        isSearching = false,
        searchQuery = "",
        searchedFrom = null
    )

    /** The glass theme searches on top of any tab, the others have a search bar on the features tab. */
    fun withSearch(): HyperGoUiState =
        if (appearance.theme == AppTheme.GLASS || selectedTab == HyperGoTab.FEATURES) copy(isSearching = true)
        else onTab(HyperGoTab.FEATURES).copy(isSearching = true, searchedFrom = selectedTab)

    fun withoutSearch(): HyperGoUiState =
        copy(selectedTab = searchedFrom ?: selectedTab, isSearching = false, searchQuery = "", searchedFrom = null)

    /** A shared control (e.g. mBack) appears on both pages, but belongs to one category. */
    fun activeCount(category: HomeCategory): Int {
        val pages = category.subPages.ifEmpty { listOf(category.page) }
        val snapshot = config
        val useless = uselessPages
        return modifiedSettings.count {
            it.page in pages && it.page !in useless && it.isActiveOn(it.page, snapshot)
        }
    }
}
