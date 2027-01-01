package com.eggfine.hypergo.ui.share

import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.BackupContent
import com.eggfine.hypergo.hook.core.KeyTrigger
import com.eggfine.hypergo.hook.core.PrefKeys
import com.eggfine.hypergo.hook.core.SystemPrefKeys
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import com.eggfine.hypergo.ui.catalog.SettingEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the user typed in, and which apps they have, only leaves the phone when they choose so. */
class PersonalContentTest {
    private val defaults = ConfigSnapshot().toValues()

    /** Every personal text by the name it is stored under. Those kept as JSON cannot be read in tests on the computer. */
    private val personal: Map<String, String> = mapOf(
        PrefKeys.NOTIF_GLYPH_SKIP to APP,
        "fly_left" to APP, "fly_right" to APP, "fly_favorites" to APP, "fly_pinned_right" to APP,
        "fly_rules" to "$APP||ANY|FREE",
        "mdev_title_text" to APP, "mdev_version_text" to APP, "mdev_update_text" to APP, "mdev_device_name" to APP,
        "mdev_storage" to APP, "mdev_os_version" to APP, "mdev_rows" to "$APP\t$APP", "mdev_specs_name" to APP, "mdev_specs_processor" to APP,
        SystemPrefKeys.NCC_CC_LAYOUT to "1\ntile:custom($APP/.Tile) 0 0 2 1",
        SystemPrefKeys.NAV_HIDDEN_RECENTS_PACKAGES to "$APP, $APP.two",
        SystemPrefKeys.PKG_SPOOF_SOURCE to APP,
        SystemPrefKeys.MKT_SPOOF_DEVICE to APP,
        SystemPrefKeys.UPD_SPOOF_MOD_DEVICE to APP, SystemPrefKeys.UPD_SOTA_FILTER_PACKAGES to APP,
        SystemPrefKeys.UPD_SPOOF_ANDROID_VERSION to APP, SystemPrefKeys.UPD_SPOOF_OS_VERSION to APP,
        SystemPrefKeys.HAI_XIAOAI_CUSTOM_SEARCH_URL to APP,
        SystemPrefKeys.SSN_APP_ICON_NAMES to "$APP\tOne, two",
        SystemPrefKeys.SSN_SHARE_PINNED_PACKAGES to APP, SystemPrefKeys.SSN_SHARE_HIDDEN_PACKAGES to APP,
        SystemPrefKeys.SSN_TEXT_MENU_HIDDEN_PACKAGES to APP,
        SystemPrefKeys.SSN_SEARCH_CUSTOM_ENGINE_NAME to APP, SystemPrefKeys.SSN_SEARCH_CUSTOM_ENGINE_URL to APP,
        SystemPrefKeys.FW_APP_REFRESH_RATES to "$APP:60", SystemPrefKeys.FW_BG_CLIPBOARD_READ_WHITELIST to APP,
        SystemPrefKeys.SET_ENTRY_TITLE to APP
    ) + KeyTrigger.entries.associate { it.key to "APP:$APP" }

    private val general = setOf(
        PrefKeys.CENTER_SHADE_DATE_PATTERN, PrefKeys.CLOCK_PATTERN_STATUSBAR, PrefKeys.CLOCK_PATTERN_BIG, PrefKeys.CLOCK_PATTERN_DATE,
        PrefKeys.CLOCK_PATTERN_LANDSCAPE, PrefKeys.CLOCK_PATTERN_CC_DATE, PrefKeys.CLOCK_SEGMENTS, PrefKeys.MOBILE_CUSTOM_TYPE_MAP,
        PrefKeys.WIFI_STANDARD_CUSTOM_MAP, PrefKeys.ICON_HIDE_SB_SLOTS, PrefKeys.ICON_HIDE_CC_SLOTS, PrefKeys.ICON_CUSTOM_ORDER_LIST,
        PrefKeys.BATTERY_DETAIL_BEFORE_ICON,
        PrefKeys.LEFT_CONTAINER_SLOTS, PrefKeys.LEFT_CONTAINER_BLOCK_SLOTS, PrefKeys.COMPOUND_ICON_PRIORITY, PrefKeys.DUAL_ROW_LAYOUT,
        PrefKeys.FUSED_ICON_STYLE, SystemPrefKeys.NAV_MBACK_TAP, SystemPrefKeys.NAV_MBACK_HOLD, SystemPrefKeys.NAV_BAR_LIGHT_COLOR_HEX,
        SystemPrefKeys.NAV_BAR_DARK_COLOR_HEX, SystemPrefKeys.MKT_HIDDEN_TABS, "fly_scenes", "mdev_bg_colors"
    )

    private val filled = configOf(defaults + personal)
    private val stored = filled.toValues()
    private val pages = HyperGoSubPage.entries.filter(Sharing::canShare)

    private fun Map<String, Any?>.leaks() = filterValues { APP in it.toString() }.keys

    @Test
    fun `every text and list says whether it is personal`() {
        val silent = SettingCatalog.backupEntries.filter { it.lacksPersonalCount }
        assertEquals("give these a PersonalCount", emptyList<String>(), silent.map { "${it.page} ${it.valueName()}" })
    }

    /** Only the number of the resource is known here, so it is looked up. */
    private fun SettingEntry.valueName() =
        R.string::class.java.fields.firstOrNull { it.getInt(null) == titleRes }?.name ?: "$titleRes"

    @Test
    fun `every stored text is known to this test`() {
        val texts = defaults.filterValues { it is String }.keys - setOf("mdev_look", "mdev_saved_looks")
        assertEquals("add new texts to one of the two lists above", texts, personal.keys + general)
        assertEquals("not all of them were taken", personal.keys, stored.leaks())
    }

    @Test
    fun `personal content is not shared unless it is selected`() {
        for (page in pages) assertEquals("$page", emptySet<String>(), Sharing.create(Sharing.draft(filled, page, emptyList())).values.leaks())
        val all = Sharing.draft(filled, null, emptyList())
        val ticked = all.copy(selected = all.entries.filterTo(HashSet()) { Sharing.isPlain(it, filled) })
        assertEquals(emptySet<String>(), Sharing.create(ticked).values.leaks())
        assertEquals(personal.keys, Sharing.create(all.copy(selected = all.entries.toSet())).values.leaks())
    }

    @Test
    fun `whole pages without a list leave the own one alone`() {
        val shared = SharedConfig(pages = pages.mapTo(HashSet()) { it.name }, values = mapOf(SystemPrefKeys.NAV_HIDE_RECENTS_CLEAR_BTN to true))
        val mine = filled.copy(system = filled.system.run { copy(gestureNav = gestureNav.copy(fixPredictiveBackTravel = true)) })
        val draft = Sharing.preview(shared, mine)
        assertFalse(draft.changes.any { Sharing.isPersonal(it, mine) })
        assertEquals(personal.keys, draft.result.toValues().leaks())
        assertTrue(draft.result.system.gestureNav.hideRecentsClearButton)
        assertFalse("the rest of a whole page is taken over", draft.result.system.gestureNav.fixPredictiveBackTravel)
    }

    /** With something on every page that is shared at once, next to what is personal there. */
    private val sender = pages.fold(configOf(stored + (KeyTrigger.AI_PRESS.key to "FLASHLIGHT"))) { config, page ->
        SettingCatalog.shareEntries.filter { it.page == page && it.switch != null }.map { it.switch!!.turn(config, !it.switch.isOn(config)) }
            .firstOrNull { changed -> SettingCatalog.shareEntries.none { it.differs(config, changed) && !Sharing.isPlain(it, changed) } } ?: config
    }

    /** The settings that have something personal at the sender. */
    private val leftOut = SettingCatalog.shareEntries.filter { Sharing.isPersonal(it, sender) }

    private fun assertKept(page: HyperGoSubPage, mine: ConfigSnapshot, result: ConfigSnapshot) =
        assertEquals("$page", emptyList<String>(), leftOut.filter { it.differs(mine, result) }.map { it.valueName() })

    @Test
    fun `what the sender left out is not reset for the recipient`() {
        // Nothing here names an app, so it is not personal for the recipient.
        val keys = KeyTrigger.entries.associate { it.key to "FLASHLIGHT" }
        val mine = configOf(defaults + keys + (SystemPrefKeys.NCC_CC_LAYOUT to "1\ntile:flashlight 0 0 2 1"))
        assertFalse(SettingCatalog.shareEntries.any { Sharing.isPersonal(it, mine) })
        for (page in leftOut.map { it.page }.distinct()) {
            val shared = Sharing.create(Sharing.draft(sender, page, emptyList()))
            assertTrue("$page", shared.values.isNotEmpty())
            assertFalse("$page", page.name in shared.pages)
            assertKept(page, mine, Sharing.preview(shared, mine).result)
        }
        // A page that is passed on as it is still resets the rest.
        assertTrue(HyperGoSubPage.BATTERY.name in Sharing.create(Sharing.draft(sender, HyperGoSubPage.BATTERY, emptyList())).pages)
    }

    /** Up to 1.6.4 only the settings in this list were left alone when a whole page came without them. */
    @Test
    fun `older versions keep their lists as well`() {
        val known = setOf(
            R.string.super_xiaoai_custom_search_url, R.string.custom_search_engine_url_template, R.string.rename_app_icons,
            R.string.packages_allowed_read_clipboard_in_background, R.string.custom_installer_package_name, R.string.app_store_device_spoofing,
            R.string.spoof_device_codename_mod_device, R.string.spoof_android_version, R.string.spoof_hyperos_xms_version,
            R.string.my_device_title_text, R.string.my_device_version_text, R.string.my_device_update_text, R.string.my_device_name,
            R.string.my_device_storage, R.string.my_device_os_version, R.string.my_device_specs_name, R.string.my_device_processor, R.string.my_device_rows
        )
        fun isPlain(entry: SettingEntry, config: ConfigSnapshot) = entry.titleRes !in known && Sharing.riskOf(entry, config) == null
        val mine = configOf(stored.mapValues { (_, value) -> if (value is String) value.replace(APP, "com.mine.app") else value })
        for (page in leftOut.map { it.page }.distinct()) {
            val shared = Sharing.create(Sharing.draft(sender, page, emptyList()))
            val source = configOf(shared.values)
            val taken = SettingCatalog.shareEntries.filter {
                it.differs(mine, source) && (it.isModified(source) || it.page.name in shared.pages && isPlain(it, mine))
            }.filter { isPlain(it, source) }
            assertTrue("$page", taken.isNotEmpty())
            assertKept(page, mine, taken.fold(mine) { config, entry -> entry.copyInto(config, source) })
        }
    }

    @Test
    fun `lists of others are offered but not selected`() {
        val draft = Sharing.preview(SharedConfig(values = stored.filterKeys { it in personal }), ConfigSnapshot())
        assertEquals(personal.keys, draft.imported.toValues().leaks())
        assertEquals(emptySet<String>(), draft.result.toValues().leaks())
        assertEquals(filled, draft.copy(selected = draft.changes.toSet()).result)
    }

    @Test
    fun `blank text of others does not clear a list`() {
        val shared = SharedConfig(values = mapOf(SystemPrefKeys.NAV_HIDDEN_RECENTS_PACKAGES to " ", SystemPrefKeys.SSN_APP_ICON_NAMES to "\n"))
        assertEquals(personal.keys, Sharing.preview(shared, filled).result.toValues().leaks())
    }

    @Test
    fun `a report only counts what is personal`() {
        val others = mapOf("app_theme" to "GLASS", "custom_lights" to "[$APP]", "left_by_an_old_version" to APP, "_hypergo_pinned" to APP)
        val report = reportSettings(stored + others)
        assertEquals(emptySet<String>(), report.values.leaks())
        assertEquals(personal.keys + "custom_lights" + "left_by_an_old_version", report.personal.keys)
        assertEquals(2, report.personal[SystemPrefKeys.NAV_HIDDEN_RECENTS_PACKAGES])
        assertEquals(1, report.personal[SystemPrefKeys.SSN_APP_ICON_NAMES])
        assertEquals("rules that cannot be read may be anything", mapOf("fly_rules" to ""), reportSettings(mapOf("fly_rules" to "ABC")).values)
        assertEquals("everything else is in it", stored.filterKeys { it !in personal } + ("app_theme" to "GLASS"), report.values)
    }

    @Test
    fun `a backup stays complete`() {
        val draft = Sharing.preview(BackupContent(stored, 1L), ConfigSnapshot())
        assertEquals(filled, draft.imported)
        assertEquals(filled, draft.result)
    }

    private companion object {
        const val APP = "com.leak.app"
    }
}
