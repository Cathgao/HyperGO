package com.eggfine.hypergo.hook.core

import android.content.SharedPreferences
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.BackupContent
import com.eggfine.hypergo.data.MapPreferences
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.PinnedItem
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import com.eggfine.hypergo.ui.share.Sharing
import com.eggfine.hypergo.ui.share.toValues
import com.eggfine.hypergo.ui.share.upgraded
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

/** The icon for no SIM card once had a switch besides those of all icons, which hid it in both places. */
class NoSimIconTest {
    private val older = mapOf<String, Any>(PrefKeys.MOBILE_HIDE_NO_SIM to true, PrefKeys.HIDDEN_STATUS_BAR_ICONS to "vpn")

    private fun read(values: Map<String, Any>) = StatusBarConfig.fromPreferences(MapPreferences(values))

    @Test
    fun `whoever had hidden it in either way keeps it hidden where it was`() {
        val both = read(older)
        assertEquals(setOf("vpn", "no_sim"), both.hiddenStatusBarSlots)
        assertEquals(setOf("no_sim"), both.hiddenControlCenterSlots)
        val one = read(mapOf(PrefKeys.HIDDEN_STATUS_BAR_ICONS to "no_sim", PrefKeys.MOBILE_HIDE_NO_SIM to false))
        assertEquals(setOf("no_sim"), one.hiddenStatusBarSlots)
        assertEquals(emptySet<String>(), one.hiddenControlCenterSlots)
    }

    @Test
    fun `once it is shown again it stays like that`() {
        val kept = HashMap<String, Any?>(older)
        read(older).withNoSimHidden(false).writeTo(editorOf(kept))
        assertFalse("the older key has to go", PrefKeys.MOBILE_HIDE_NO_SIM in kept)
        assertEquals(setOf("vpn"), StatusBarConfig.fromPreferences(MapPreferences(kept)).hiddenStatusBarSlots)
        assertFalse(PrefKeys.MOBILE_HIDE_NO_SIM in ConfigSnapshot(read(older)).toValues())
    }

    @Test
    fun `older backups and codes still hide it`() {
        val values = upgraded(older)
        assertFalse(PrefKeys.MOBILE_HIDE_NO_SIM in values)
        assertEquals(read(older), read(values))
        assertEquals("what was off changes nothing", mapOf<String, Any>(), upgraded(mapOf(PrefKeys.MOBILE_HIDE_NO_SIM to false)))

        val draft = Sharing.preview(BackupContent(older, exportedAt = 0), ConfigSnapshot())
        assertEquals(setOf("vpn", "no_sim"), draft.imported.statusBar.hiddenStatusBarSlots)
        assertEquals(setOf("no_sim"), draft.imported.statusBar.hiddenControlCenterSlots)
    }

    @Test
    fun `a pinned row still turns it in both places`() {
        val feature = (PinnedItem.fromKey("mobile_hide_no_sim_icon") as PinnedItem.Setting).feature
        val switch = feature.switch!!
        assertTrue(switch.isOn(ConfigSnapshot(read(older))))
        val off = switch.turn(ConfigSnapshot(read(older)), false).statusBar
        assertEquals(setOf("vpn"), off.hiddenStatusBarSlots)
        assertEquals(emptySet<String>(), off.hiddenControlCenterSlots)
        val row = SettingCatalog.find(HyperGoSubPage.ICON_VISIBILITY, R.string.no_sim_card, null, null)
        assertEquals("the row leads to the icon", R.string.icon_place_status_bar, row?.groupRes)
    }

    @Test
    fun `hidden in one place only, no switch can undo that, and its row leads there`() {
        val switch = (PinnedItem.fromKey("mobile_hide_no_sim_icon") as PinnedItem.Setting).feature.switch!!
        val statusBar = ConfigSnapshot(StatusBarConfig(hiddenStatusBarSlots = setOf("no_sim")))
        val controlCenter = ConfigSnapshot(StatusBarConfig(hiddenControlCenterSlots = setOf("no_sim")))
        fun place(config: ConfigSnapshot) = SettingCatalog.findChanged(HyperGoSubPage.ICON_VISIBILITY, R.string.no_sim_card, config)?.groupRes
        for ((config, name) in listOf(statusBar to R.string.icon_place_status_bar, controlCenter to R.string.icon_place_control_center)) {
            assertEquals(name, switch.onlyIn(config))
            assertEquals(name, place(config))
        }
        for (config in listOf(ConfigSnapshot(), ConfigSnapshot(read(older)))) {
            assertEquals("the switch says it all", null, switch.onlyIn(config))
            assertEquals(R.string.icon_place_status_bar, place(config))
        }
    }

    /** Puts what is stored into [values]. */
    private fun editorOf(values: MutableMap<String, Any?>): SharedPreferences.Editor =
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SharedPreferences.Editor::class.java)) { editor, method, args ->
            if (method.name == "remove") values.remove(args[0]) else values[args[0] as String] = args[1]
            editor
        } as SharedPreferences.Editor
}
