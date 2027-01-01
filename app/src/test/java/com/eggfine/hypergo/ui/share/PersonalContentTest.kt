package com.eggfine.hypergo.ui.share

import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.BackupContent
import com.eggfine.hypergo.hook.core.KeyTrigger
import com.eggfine.hypergo.hook.core.PrefKeys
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
        "sb_notif_glyph_skip" to APP,
        "fly_left" to APP, "fly_right" to APP, "fly_favorites" to APP, "fly_pinned_right" to APP,
        "fly_rules" to "$APP||ANY|FREE",
        "mdev_title_text" to APP, "mdev_version_text" to APP, "mdev_update_text" to APP, "mdev_device_name" to APP,
        "mdev_storage" to APP, "mdev_os_version" to APP, "mdev_rows" to "$APP\t$APP", "mdev_specs_name" to APP, "mdev_specs_processor" to APP,
        "ncc_cc_layout" to "1\ntile:custom($APP/.Tile) 0 0 2 1",
        "nav_hidden_recents_packages" to "$APP, $APP.two",
        "pkg_spoof_source" to APP,
        "mkt_spoof_device" to APP,
        "upd_spoof_mod_device" to APP, "upd_sota_filter_packages" to APP,
        "upd_spoof_android_version" to APP, "upd_spoof_os_version" to APP,
        "hai_xiaoai_custom_search_url" to APP,
        "ssn_app_icon_names" to "$APP\tOne, two",
        "ssn_share_pinned_packages" to APP, "ssn_share_hidden_packages" to APP,
        "ssn_text_menu_hidden_packages" to APP,
        "ssn_search_custom_engine_name" to APP, "ssn_search_custom_engine_url" to APP,
        "fw_app_refresh_rates" to "$APP:60", "fw_bg_clipboard_read_whitelist" to APP,
        "set_entry_title" to APP
    ) + KeyTrigger.entries.associate { it.key to "APP:$APP" }

    private val general = setOf(
        "sb_center_shade_date_pattern", "sb_clock_pat_sb", "sb_clock_pat_big", "sb_clock_pat_date",
        "sb_clock_pat_land", "sb_clock_pat_cc_date", "sb_clock_segments", "sb_mobile_custom_type_map",
        "sb_wifi_std_custom", "sb_icon_hide_sb", "sb_icon_hide_cc", "sb_icon_order_list",
        PrefKeys.BATTERY_DETAIL_BEFORE_ICON,
        "sb_left_container_slots", "sb_left_container_block", "sb_compound_priority", "sb_dual_row_layout",
        "sb_fused_icon_style", "nav_bar_light_color_hex",
        "nav_bar_dark_color_hex", "mkt_hidden_tabs", "fly_scenes", "mdev_bg_colors"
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
        val shared = SharedConfig(pages = pages.mapTo(HashSet()) { it.name }, values = mapOf("nav_hide_recents_clear_btn" to true))
        val mine = filled.copy(system = filled.system.run { copy(gestureNav = gestureNav.copy(fixPredictiveBackTravel = true)) })
        val draft = Sharing.preview(shared, mine)
        assertFalse(draft.changes.any { Sharing.isPersonal(it, mine) })
        assertEquals(personal.keys, draft.result.toValues().leaks())
        assertTrue(draft.result.system.gestureNav.hideRecentsClearButton)
        assertFalse("the rest of a whole page is taken over", draft.result.system.gestureNav.fixPredictiveBackTravel)
    }

    /** With something on every page that is shared at once, next to what is personal there. */
    private val sender = pages.fold(configOf(stored + listOf(KeyTrigger.AI_PRESS, KeyTrigger.STATUS_TAP).associate { it.key to "FLASHLIGHT" })) { config, page ->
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
        val mine = configOf(defaults + keys + ("ncc_cc_layout" to "1\ntile:flashlight 0 0 2 1"))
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
        val shared = SharedConfig(values = mapOf("nav_hidden_recents_packages" to " ", "ssn_app_icon_names" to "\n"))
        assertEquals(personal.keys, Sharing.preview(shared, filled).result.toValues().leaks())
    }

    @Test
    fun `a report only counts what is personal`() {
        val others = mapOf("app_theme" to "GLASS", "custom_lights" to "[$APP]", "left_by_an_old_version" to APP, "_hypergo_pinned" to APP)
        val report = reportSettings(stored + others)
        assertEquals(emptySet<String>(), report.values.leaks())
        assertEquals(personal.keys + "custom_lights" + "left_by_an_old_version", report.personal.keys)
        assertEquals(2, report.personal["nav_hidden_recents_packages"])
        assertEquals(1, report.personal["ssn_app_icon_names"])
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
