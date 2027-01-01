package com.eggfine.hypergo.ui.catalog

import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.FrameworkStatus
import com.eggfine.hypergo.data.HookReports
import com.eggfine.hypergo.data.ProcessReport
import com.eggfine.hypergo.data.RestartScope
import com.eggfine.hypergo.data.RunningConfig
import com.eggfine.hypergo.data.RunningTargetInfo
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
        val withRoot = setOf(R.string.fixed_wireless_debugging_port_root, R.string.custom_fixed_port)
        assertTrue(SettingCatalog.entries.filter { it.titleRes in withRoot }.all { it.apps.isEmpty() })
        for (entry in SettingCatalog.entries.filter { it.page !in own && it.titleRes !in withRoot }) {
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
        val listed = SettingCatalog.entries.filter { it.titleRes in APPS_OF_SETTING || it.scope == RestartScope.PHONE }
        for (entry in listed) {
            val name = names.getValue(entry.titleRes)
            val field = Regex("""R\.string\.$name,[^{]*\{ (\w+) \}""").find(catalog)!!.groupValues[1]
            val reads = Regex("""\b$field\b""")
            val readers = strategies.filter { (_, it) -> !it.isInternal && hooks[it.javaClass.simpleName]?.let { code -> code.contains(reads) && code.startsFor(field) } == true }
            if (readers.isEmpty()) continue
            checked++
            assertEquals("$name ($field)", readers.map { it.first }.toSortedSet(), entry.apps.toSortedSet())
        }
        assertTrue("$checked", checked > 90)
    }

    /** Whether the hooks are installed when nothing but [field] is set. */
    private fun String.startsFor(field: String): Boolean {
        val condition = Regex("""fun isEnabled\(.*?(?=\n    (?:override|private|/\*\*|@|fun))""", RegexOption.DOT_MATCHES_ALL).find(this)?.value ?: return true
        return "config.system" !in condition || "Active()" in condition || Regex("""\b$field\b""").containsMatchIn(condition)
    }

    @Test
    fun `a page is not installed when none of its settings has an app`() {
        assertEquals(emptySet<HyperGoSubPage>(), SettingApps.pagesNotInstalled(all))
        assertEquals(setOf(HyperGoSubPage.CARWITH), SettingApps.pagesNotInstalled(all - "com.miui.carlink"))
        // Both have settings in other apps.
        assertEquals(emptySet<HyperGoSubPage>(), SettingApps.pagesNotInstalled(all - "com.android.browser" - "com.xiaomi.market"))
        val downloads = setOf("com.android.providers.downloads", "com.android.providers.downloads.ui")
        // Opening links with any app is left to the system.
        assertEquals(emptySet<HyperGoSubPage>(), SettingApps.pagesNotInstalled(all - "com.android.browser" - downloads))
        val rear = setOf("com.miui.personalassistant", "com.xiaomi.subscreencenter")
        assertEquals(setOf(HyperGoSubPage.REAR_DISPLAY), SettingApps.pagesNotInstalled(all - rear))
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
        assertEquals(listOf("system"), asks(HyperGoSubPage.FLYME, change = nav { copy(mBackEnabled = true, mBackHold = camera) }))
        assertEquals(emptyList<String>(), asks(HyperGoSubPage.FLYME, change = nav { copy(mBackEnabled = true) }))
        assertEquals("while mBack is off", emptyList<String>(), asks(HyperGoSubPage.FLYME, change = nav { copy(mBackHold = camera) }))
        assertEquals("what mBack does is on its own page", emptyList<String>(),
            asks(HyperGoSubPage.GESTURE_BAR, change = nav { copy(mBackEnabled = true, mBackHold = camera) }))
        assertEquals(listOf("system"), asks(HyperGoSubPage.GESTURE_BAR, change = nav { with(KeyTrigger.BAR_TAP, camera) }))
        assertEquals("mBack has the bar", emptyList<String>(),
            asks(HyperGoSubPage.GESTURE_BAR, change = nav { with(KeyTrigger.BAR_TAP, camera).copy(mBackEnabled = true) }))
    }

    @Test
    fun `a page of Flyme asks for the apps of its own settings`() {
        fun asks(page: HyperGoSubPage, selected: Set<String>, change: ConfigSnapshot.() -> ConfigSnapshot = { this }) =
            SettingApps.notSelected(page, with(change), all, selected)
        val withoutSystemUi = all - "com.android.systemui"
        for (page in listOf(HyperGoSubPage.FLYME_MBACK, HyperGoSubPage.FLYME_INDEX, HyperGoSubPage.FLYME_SHADE, HyperGoSubPage.FLYME_CC)) {
            assertTrue("$page", "com.android.systemui" in asks(page, withoutSystemUi))
            assertEquals("$page", emptyList<String>(), asks(page, all))
        }
        val camera: ConfigSnapshot.() -> ConfigSnapshot =
            { copy(system = system.copy(gestureNav = system.gestureNav.copy(mBackEnabled = true, mBackHold = KeyShortcut(KeyAction.CAMERA)))) }
        assertEquals(listOf("system"), asks(HyperGoSubPage.FLYME_MBACK, all - "system", camera))
        assertEquals("that is on another page", emptyList<String>(), asks(HyperGoSubPage.FLYME_CC, all - "system", camera))
        assertEquals("no setting of the catalog is there", emptyList<String>(), asks(HyperGoSubPage.FLYME_ICONS, emptySet()))
        assertEquals(emptyList<String>(), asks(HyperGoSubPage.MODIFIED, emptySet()))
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

    private fun report(name: String, isAlive: Boolean = true, started: Long = 0) =
        ProcessReport(name, name, 1, 1, 0, started, false, emptyList(), emptyList(), isAlive)

    @Test
    fun `an added app waits for a restart that reaches it`() {
        for (entry in SettingCatalog.entries) for (app in entry.apps) {
            val scope = RestartScope.of(app)
            assertTrue("$app", scope != null && app in scope.allPackages + scope.reportedBy)
        }
        fun waiting(config: ConfigSnapshot, vararg added: String) =
            SettingCatalog.pending(config.system, systemUiHooked = true, config, added.toSet()).map { it.scope }
        // A change of this one restarts the launcher, but it works in the system.
        val share = with { copy(system = system.copy(shareSearchNfc = system.shareSearchNfc.copy(shareAppFromLauncher = true))) }
        assertEquals(listOf(RestartScope.PHONE), waiting(share, "system"))
        assertEquals(listOf(RestartScope.LAUNCHER, RestartScope.PHONE),
            SettingCatalog.pending(ConfigSnapshot().system, true, share, setOf("system")).map { it.scope })
        // One setting in two apps, of which only the first needs the phone to restart.
        val kills = with { copy(system = system.copy(framework = system.framework.copy(disableBackgroundAutoKill = true))) }
        assertEquals(listOf(RestartScope.BATTERY), waiting(kills, "com.miui.powerkeeper"))
        assertEquals(listOf(RestartScope.BATTERY, RestartScope.PHONE), waiting(kills, "system", "com.miui.powerkeeper"))
    }

    @Test
    fun `an added app does not hold back the changes of others`() {
        val guard = with { copy(system = system.copy(security = system.security.copy(blockGuardApkUpload = true, blockJoyoseCloudControl = true))) }
        val before = ConfigSnapshot().system
        // Joyose was added and has not started; Guard Provider has started since the change.
        val running = RunningConfig(system = before, addedApps = setOf("com.xiaomi.joyose"))
        fun reports(started: Long) = HookReports(
            listOf(report("com.miui.guardprovider", started = started)),
            targets = listOf(RunningTargetInfo(1, 1, "com.miui.guardprovider", "RUNNING"))
        )
        fun restarted(started: Long) = SettingCatalog.restartedSince(running, guard, reports(started)) { 100L }
        assertEquals(emptySet<RestartScope>(), restarted(started = 50))
        assertEquals(setOf(RestartScope.SECURITY_SERVICES), restarted(started = 200))
        // What is set for Joyose still waits for it.
        val left = SettingCatalog.pending(guard.system, true, guard, running.addedApps - running.startedApps(reports(200)))
        assertEquals(listOf(R.string.disable_joyose_cloud_control_and_scheduled), left.single().entries.map { it.titleRes })
    }

    @Test
    fun `what runs within another app is not waited for`() {
        assertEquals(setOf("system", "com.android.browser"),
            SettingApps.hostsOf(listOf("android", "com.android.browser", "miui.systemui.plugin", "com.android.server.telecom")))
        assertEquals(setOf("com.android.systemui"), SettingApps.hostsOf(listOf("miui.systemui.plugin", "com.android.systemui")))
    }

    @Test
    fun `an address for searches does not ask for Taplus`() {
        val xiaoai = with { copy(system = system.copy(hyperAi = system.hyperAi.copy(xiaoaiCustomSearchEngineUrl = "https://example.org/%s"))) }
        val search = with { copy(system = system.copy(shareSearchNfc = system.shareSearchNfc.copy(searchCustomEngineUrl = "https://example.org/%s"))) }
        val selected = all - "com.miui.contentextension"
        assertEquals(emptyList<String>(), SettingApps.notSelected(HyperGoSubPage.HYPER_AI, xiaoai, all, selected))
        assertEquals(emptyList<String>(), SettingApps.notSelected(HyperGoSubPage.SHARE_SEARCH, search, all, selected))
        val taplus = with { copy(system = system.copy(hyperAi = system.hyperAi.copy(portalOpenInAnyBrowser = true))) }
        assertEquals(listOf("com.miui.contentextension"), SettingApps.notSelected(HyperGoSubPage.HYPER_AI, taplus, all, selected))
    }

    @Test
    fun `a port that HyperGO opens itself needs no scope`() {
        val port = with { copy(system = system.copy(framework = system.framework.copy(adbFixedTcpPortEnabled = true))) }
        assertEquals(emptyList<String>(), SettingApps.notSelected(HyperGoSubPage.WIRELESS_DEBUGGING, port, all, all - "system"))
        val alive = with { copy(system = system.copy(framework = system.framework.copy(adbWifiKeepAlive = true))) }
        assertEquals(listOf("system"), SettingApps.notSelected(HyperGoSubPage.WIRELESS_DEBUGGING, alive, all, all - "system"))
    }

    @Test
    fun `an app that was added has started once it reports`() {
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
