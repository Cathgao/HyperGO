package com.eggfine.hypergo.ui.catalog

import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.FrameworkStatus
import com.eggfine.hypergo.data.HookReports
import com.eggfine.hypergo.data.ProcessReport
import com.eggfine.hypergo.data.RestartScope
import com.eggfine.hypergo.data.RunningConfig
import com.eggfine.hypergo.hook.HookRegistry
import com.eggfine.hypergo.hook.core.GestureNavConfig
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.KeyAction
import com.eggfine.hypergo.hook.core.KeyShortcut
import com.eggfine.hypergo.hook.core.KeyTrigger
import com.eggfine.hypergo.hook.core.SystemModuleCatalog
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.pagesOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** A wrong app here tells the user to install or select something that has nothing to do with the setting. */
class SettingAppsTest {
    private val names = R.string::class.java.fields.associate { it.getInt(null) to it.name }
    private val all = SystemModuleCatalog.declaredScopes.mapTo(HashSet()) { it.first }

    /** The plugin is loaded by System UI, and Telecom by the system. */
    private fun hostOf(packageName: String) = when (packageName) {
        "miui.systemui.plugin" -> "com.android.systemui"
        "com.android.server.telecom" -> "system"
        else -> packageName
    }

    private val strategies: List<Pair<String, HookStrategy>> =
        HookRegistry.system().map { "system" to it } + all.flatMap { name -> HookRegistry.of(name).map { hostOf(name) to it } }

    private fun find(page: HyperGoSubPage, title: Int) = SettingCatalog.entries.single { it.page == page && it.titleRes == title }

    private fun with(change: ConfigSnapshot.() -> ConfigSnapshot) = ConfigSnapshot().change()

    private val browserInUse = with { copy(system = system.copy(browser = system.browser.copy(blockUpdateCheck = true, skipSplashAndAds = true))) }

    @Test
    fun `every setting is in an app with a feature of its page`() {
        val own = setOf(HyperGoSubPage.SCOPE_HOT_RELOAD, HyperGoSubPage.ADVANCED_TOOLS)
        for (entry in SettingCatalog.entries.filter { it.page !in own }) {
            val apps = strategies.filter { (_, strategy) -> entry.page in pagesOf(strategy.id) }.mapTo(HashSet()) { it.first }
            val name = "${entry.page} ${names[entry.titleRes]} ${entry.apps}: say in ui/catalog/SettingApps.kt where it works, out of $apps"
            assertTrue(name, entry.apps.isNotEmpty() && apps.containsAll(entry.apps))
        }
    }

    @Test
    fun `a restart of several apps says which of them the setting is for`() {
        val wide = SettingCatalog.entries.filter { (it.scope?.allPackages?.size ?: 0) > 1 }
            .filter { it.scope != RestartScope.SYSTEM_UI && it.scope != RestartScope.LAUNCHER }
        assertTrue(wide.size > 50)
        assertEquals(emptyList<String?>(), wide.filter { it.titleRes !in APPS_OF_SETTING }.map { names[it.titleRes] })
    }

    @Test
    fun `the apps are those whose hooks read the setting`() {
        val catalog = File("src/main/java/com/eggfine/hypergo/ui/catalog/SettingCatalog.kt").readText()
        val hooks = File("src/main/java/com/eggfine/hypergo/hook/rules").walk().filter { it.extension == "kt" }
            .associate { it.nameWithoutExtension to it.readText() }
        var checked = 0
        for ((title, apps) in APPS_OF_SETTING) {
            val name = names.getValue(title)
            val field = Regex("""R\.string\.$name,[^{]*\{ (\w+) \}""").find(catalog)!!.groupValues[1]
            val reads = Regex("""\b$field\b""")
            val readers = strategies.filter { (_, it) -> !it.isInternal && hooks[it.javaClass.simpleName]?.contains(reads) == true }
            if (readers.isEmpty()) continue
            checked++
            assertEquals("$name ($field)", readers.map { it.first }.toSortedSet(), apps.toSortedSet())
        }
        assertTrue("$checked", checked > 70)
    }

    @Test
    fun `a page is not installed when none of its settings has an app`() {
        assertEquals(emptySet<HyperGoSubPage>(), SettingApps.pagesNotInstalled(all))
        assertEquals(setOf(HyperGoSubPage.CARWITH), SettingApps.pagesNotInstalled(all - "com.miui.carlink"))
        // Both have settings in other apps.
        assertEquals(emptySet<HyperGoSubPage>(), SettingApps.pagesNotInstalled(all - "com.android.browser" - "com.xiaomi.market"))
        val downloads = setOf("com.android.providers.downloads", "com.android.providers.downloads.ui")
        assertEquals(setOf(HyperGoSubPage.BROWSER), SettingApps.pagesNotInstalled(all - "com.android.browser" - downloads))
    }

    @Test
    fun `one of several apps is enough for a setting`() {
        val backup = find(HyperGoSubPage.FILES_BACKUP, R.string.remove_app_limits_in_backup)
        assertTrue(SettingApps.isInstalled(backup, all - "com.miui.huanji"))
        assertFalse(SettingApps.isInstalled(backup, all - "com.miui.huanji" - "com.miui.backup"))
        val ofHyperGo = find(HyperGoSubPage.ADVANCED_TOOLS, R.string.fuse_threshold)
        assertTrue(SettingApps.isInstalled(ofHyperGo, emptySet()))
    }

    @Test
    fun `a page asks for the apps of the settings in use`() {
        fun on(page: HyperGoSubPage, config: ConfigSnapshot, installed: Set<String> = all, selected: Set<String>) =
            SettingApps.notSelected(page, config, installed, selected)
        val withoutBrowser = all - "com.android.browser"
        assertEquals(listOf("com.android.browser"), on(HyperGoSubPage.ADS, browserInUse, selected = withoutBrowser))
        assertEquals(emptyList<String>(), on(HyperGoSubPage.ADS, browserInUse, selected = all))
        assertEquals("nothing of it in use", emptyList<String>(), on(HyperGoSubPage.ADS, ConfigSnapshot(), selected = withoutBrowser))
        assertEquals("not on the phone", emptyList<String>(), on(HyperGoSubPage.ADS, browserInUse, withoutBrowser, withoutBrowser))
        val backup = with { copy(system = system.copy(utilitiesIme = system.utilitiesIme.copy(backupAndHuanjiUnlockAll = true))) }
        val withoutMover = all - "com.miui.huanji"
        assertEquals(listOf("com.miui.huanji"), on(HyperGoSubPage.FILES_BACKUP, backup, selected = withoutMover))
        assertEquals("the other one is enough", emptyList<String>(), on(HyperGoSubPage.FILES_BACKUP, backup, withoutMover, withoutMover))
        assertEquals("nothing there can work", listOf("com.miui.carlink"),
            on(HyperGoSubPage.CARWITH, ConfigSnapshot(), selected = all - "com.miui.carlink"))
        assertEquals("LSPosed may call the system by another name", emptyList<String>(),
            on(HyperGoSubPage.INSTALL, ConfigSnapshot(), selected = all - "system" + "android"))
    }

    @Test
    fun `only the actions that are left to the system ask for it`() {
        fun asks(page: HyperGoSubPage, selected: Set<String> = all - "system", change: ConfigSnapshot.() -> ConfigSnapshot) =
            SettingApps.notSelected(page, with(change), all, selected)
        fun tap(action: KeyAction): ConfigSnapshot.() -> ConfigSnapshot =
            { copy(statusBar = statusBar.copy(gestureSingleTap = KeyShortcut(action))) }
        fun nav(change: GestureNavConfig.() -> GestureNavConfig): ConfigSnapshot.() -> ConfigSnapshot =
            { copy(system = system.copy(gestureNav = system.gestureNav.change())) }
        assertEquals(listOf("system"), asks(HyperGoSubPage.TAP_GESTURES, change = tap(KeyAction.FLASHLIGHT)))
        for (action in listOf(KeyAction.LOCK, KeyAction.XIAOAI, KeyAction.NONE, KeyAction.SCROLL_TO_TOP, KeyAction.DEFAULT, KeyAction.APP)) {
            assertEquals("$action", emptyList<String>(), asks(HyperGoSubPage.TAP_GESTURES, change = tap(action)))
        }
        assertEquals(emptyList<String>(), asks(HyperGoSubPage.TAP_GESTURES, all, tap(KeyAction.FLASHLIGHT)))
        assertEquals("the page needs System UI first", listOf("com.android.systemui"),
            asks(HyperGoSubPage.TAP_GESTURES, all - "com.android.systemui", tap(KeyAction.DEFAULT)))

        val camera = KeyShortcut(KeyAction.CAMERA)
        for (page in listOf(HyperGoSubPage.FLYME, HyperGoSubPage.GESTURE_BAR)) {
            assertEquals("$page", listOf("system"), asks(page, change = nav { copy(mBackEnabled = true, mBackHold = camera) }))
            assertEquals("$page", emptyList<String>(), asks(page, change = nav { copy(mBackEnabled = true) }))
            assertEquals("$page while mBack is off", emptyList<String>(), asks(page, change = nav { copy(mBackHold = camera) }))
        }
        assertEquals(listOf("system"), asks(HyperGoSubPage.GESTURE_BAR, change = nav { with(KeyTrigger.BAR_TAP, camera) }))
        assertEquals("mBack has the bar", emptyList<String>(),
            asks(HyperGoSubPage.GESTURE_BAR, change = nav { with(KeyTrigger.BAR_TAP, camera).copy(mBackEnabled = true) }))
    }

    @Test
    fun `settings in use wait for the restart of an app that was added`() {
        fun waiting(config: ConfigSnapshot, vararg added: String) =
            SettingCatalog.pending(config.system, systemUiHooked = true, config, added.toSet()).map { it.scope }
        assertEquals(listOf(RestartScope.BROWSER), waiting(browserInUse, "com.android.browser", "com.miui.carlink"))
        assertEquals(emptyList<RestartScope>(), waiting(browserInUse, "com.miui.carlink"))
        assertEquals(emptyList<RestartScope>(), waiting(browserInUse))
        val clock = with { copy(statusBar = statusBar.copy(clockEnabled = true, rowScale = 0.9f)) }
        assertEquals(listOf(RestartScope.SYSTEM_UI), waiting(clock, "com.android.systemui"))
        val install = with { copy(system = system.copy(framework = system.framework.copy(corePatchAllowDowngrade = true))) }
        assertEquals(listOf(RestartScope.PHONE), waiting(install, "system"))
        val flashlight = with { copy(statusBar = statusBar.copy(gestureSingleTap = KeyShortcut(KeyAction.FLASHLIGHT))) }
        assertEquals(listOf(RestartScope.PHONE), waiting(flashlight, "system"))
        assertEquals(emptyList<RestartScope>(), waiting(with { copy(statusBar = statusBar.copy(gestureSingleTap = KeyShortcut(KeyAction.LOCK))) }, "system"))
        // Settings that apply right away still need their app to start with HyperGO once.
        val channels = with { copy(system = system.copy(settingsStorage = system.settingsStorage.copy(moreChannelOptions = true))) }
        assertEquals(listOf(RestartScope.SETTINGS), waiting(channels, "com.android.settings"))
    }

    @Test
    fun `an app that was added has started once it reports`() {
        fun report(name: String, isAlive: Boolean) = ProcessReport(name, name, 1, 1, 0, 0, false, emptyList(), emptyList(), isAlive)
        val running = RunningConfig(addedApps = setOf("com.android.browser", "com.miui.carlink"))
        assertEquals(emptySet<String>(), running.startedApps(HookReports()))
        assertEquals(setOf("com.miui.carlink"), running.startedApps(
            HookReports(listOf(report("com.miui.carlink", true), report("com.android.browser", false), report("com.android.systemui", true)))
        ))
    }

    private val state = HyperGoUiState(
        framework = FrameworkStatus(isBound = true, scopes = (all - "com.android.browser" - "com.miui.carlink").toList()),
        statusBar = browserInUse.statusBar, system = browserInUse.system, installedApps = all
    )

    @Test
    fun `nothing is said before the apps are known, or while HyperGO does not run`() {
        assertEquals(listOf("com.android.browser"), state.appsToSelect(HyperGoSubPage.BROWSER))
        assertEquals(emptyList<String>(), state.copy(installedApps = null).appsToSelect(HyperGoSubPage.BROWSER))
        assertEquals(emptyList<String>(), state.copy(moduleEnabled = false).appsToSelect(HyperGoSubPage.BROWSER))
        assertEquals(emptyList<String>(), state.copy(framework = FrameworkStatus()).appsToSelect(HyperGoSubPage.BROWSER))
        assertNull(state.copy(installedApps = null).unavailable(HyperGoSubPage.CARWITH))
    }

    @Test
    fun `what is not installed says so and waits for nothing`() {
        val without = state.copy(installedApps = all - "com.android.browser" - "com.miui.carlink", running = RunningConfig())
        assertEquals(R.string.not_installed, without.unavailable(HyperGoSubPage.CARWITH))
        assertNull(without.unavailable(HyperGoSubPage.BROWSER))
        assertEquals(emptyList<String>(), without.appsToSelect(HyperGoSubPage.BROWSER) + without.appsToSelect(HyperGoSubPage.CARWITH))
        assertFalse(without.isInstalled(find(HyperGoSubPage.BROWSER, R.string.disable_in_app_update_checks)))
        assertEquals(listOf(RestartScope.BROWSER), state.pendingChanges.map { it.scope })
        assertEquals(emptyList<PendingChanges>(), without.pendingChanges)
        // Hardware comes first, and has its own words.
        assertEquals(R.string.unsupported_device, without.copy(unsupportedPages = setOf(HyperGoSubPage.CARWITH)).unavailable(HyperGoSubPage.CARWITH))
    }
}
