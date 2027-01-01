package com.eggfine.hypergo.ui.catalog

import android.content.res.Resources
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.GestureNavConfig
import com.eggfine.hypergo.hook.core.MobileTypeFontStyle
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.HyperGoSubPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.text.Bidi

/**
 * A default is written in two ways only: 100% (default) where the value is known, and System default where the system decides.
 * Where another setting decides, the value names that one.
 */
class DefaultWordingTest {
    private val names = R.string::class.java.fields.associate { it.getInt(null) to it.name }

    /** The texts of [folder], enough of an app to ask the catalog for its labels. */
    @Suppress("DEPRECATION")
    private class Texts(folder: String, private val names: Map<Int, String>) : Resources(null, null, null) {
        val all = File("src/main/res/$folder").listFiles { file -> file.extension == "xml" }!!.flatMap { file ->
            Regex("""<string name="(\w+)"[^>]*>([^<]*)</string>""").findAll(file.readText()).map { it.groupValues[1] to it.groupValues[2] }
        }.toMap()

        override fun getString(id: Int) = all.getValue(names.getValue(id))
        override fun getString(id: Int, vararg formatArgs: Any?) = getString(id).format(*formatArgs)
    }

    @Test
    fun `every setting names its default in one of two ways`() {
        for ((folder, word) in listOf("values-zh-rCN" to "默认", "values" to "default", "values-de" to "Standard", "values-ar" to "افتراضي")) {
            val texts = Texts(folder, names)
            val system = texts.all.getValue("system_default")
            val (before, after) = texts.all.getValue("value_default").split("%1\$s")
            assertTrue(listOf(system, before + after).all { word.lowercase() in it.lowercase() })
            val labels = SettingCatalog.entries.associateWith { it.valueText(texts, SettingEntry.DEFAULTS) }
            assertTrue(labels.size > 400)
            val known = Regex(".*" + Regex.escape(before) + ".+" + Regex.escape(after) + "\u2069?")
            val unknown = Regex(".*" + Regex.escape(system) + """([ （(].*[）)])?\u2069?""")
            val others = labels.filterValues { word.lowercase() in it.lowercase() && !known.matches(it) && !unknown.matches(it) }
            assertEquals(emptyMap<String, String>(), others.map { (entry, label) -> entry.title(texts) to label }.toMap())
        }
    }

    @Test
    fun `a number keeps its unit behind it in Arabic`() {
        val texts = Texts("values-ar", names)
        assertTrue("dp 0" in seen("(0 dp)"))
        val withValue = listOf(R.string.value_default, R.string.import_change, R.string.text_with_detail, R.string.setting_group_value)
        for (id in withValue) for (value in listOf("7.5 dp", "0 sp", "300 ms", "80%")) {
            val shown = seen(texts.getString(id, value, value))
            assertTrue("${names[id]}: $shown", value in shown)
        }
        val withNumber = listOf(
            R.string.inward_dp to "dp", R.string.outward_dp to "dp", R.string.up_dp to "dp", R.string.down_dp to "dp", R.string.value_times to "×"
        )
        for ((id, unit) in withNumber) {
            val shown = seen(texts.getString(id, "7.5"))
            assertTrue("${names[id]}: $shown", Regex("7\\.5 ?$unit") in shown)
        }
    }

    /** [text] from left to right as it is drawn in an interface that runs from right to left. */
    private fun seen(text: String): String {
        val order = Bidi(text, Bidi.DIRECTION_RIGHT_TO_LEFT)
        val runs = Array<Any>(order.runCount) { text.substring(order.getRunStart(it), order.getRunLimit(it)) }
        Bidi.reorderVisually(ByteArray(runs.size) { order.getRunLevel(it).toByte() }, 0, runs, 0, runs.size)
        return runs.joinToString("").filterNot { it.category == CharCategory.FORMAT }
    }

    @Test
    fun `a value that is not up to the system says what decides it`() {
        val texts = Texts("values-zh-rCN", names)
        fun label(title: Int, statusBar: StatusBarConfig = StatusBarConfig(), system: SystemModulesConfig = SystemModulesConfig()) =
            (SettingCatalog.entries + SettingCatalog.extraEntries)
                .first { it.titleRes == title && it.groupRes in listOf(null, R.string.setting_group_font_weight) && it.page != HyperGoSubPage.CLOCK }
                .valueText(texts, ConfigSnapshot(statusBar, system))

        assertEquals("无", label(R.string.import_excluded_icons))

        val weight = R.string.type_font_weight
        val font = StatusBarConfig(fontEnabled = true)
        assertEquals("系统默认", label(weight))
        // The font of the status bar alone leaves the network type as it is.
        assertEquals("系统默认", label(weight, font))
        assertEquals("650（默认）", label(weight, font.copy(mobileTypeWidthScale = 1.1f)))
        assertEquals("650（默认）", label(weight, StatusBarConfig(mobileTypeFontMode = MobileTypeFontStyle.MI_SANS.code)))
        assertEquals("650（默认）", label(weight, StatusBarConfig(stackedSignalEnabled = true)))
        assertEquals("跟随字体文件", label(weight, StatusBarConfig(mobileTypeFontMode = MobileTypeFontStyle.CUSTOM_FILE.code)))
        assertEquals("700", label(weight, StatusBarConfig(mobileTypeFontWeight = 700)))

        assertEquals("系统默认", label(R.string.type_font, font))
        assertEquals("跟随状态栏字体", label(R.string.type_font, font.copy(mobileTypeFontWeight = 700)))

        val misans = font.copy(fontMode = 1)
        assertTrue(label(R.string.status_bar_time, misans).endsWith("500（默认）"))
        assertTrue(label(R.string.status_bar_time, font).endsWith("系统默认"))
        assertTrue(label(R.string.lock_screen_carrier, misans).endsWith("系统默认"))

        assertEquals("系统默认", label(R.string.maximum_notification_icons))
        assertEquals("24 个（默认）", label(R.string.maximum_notification_icons, StatusBarConfig(notifTwoLines = true)))

        val mBack = SystemModulesConfig(gestureNav = GestureNavConfig(mBackEnabled = true))
        assertEquals("系统默认", label(R.string.custom_navigation_bar_height))
        assertEquals("25 dp（默认）", label(R.string.custom_navigation_bar_height, system = mBack))
        assertEquals("${mBack.gestureNav.mBackTimeout} ms（默认）", label(R.string.mback_time, system = mBack))
    }

    @Test
    fun `no page calls its default just default`() {
        val uses = File("src/main/java").walkTopDown().filter { it.extension == "kt" }.flatMap { file ->
            file.readLines().filter { "R.string.default_value" in it }.map { "${file.name}: ${it.trim()}" }
        }.toList()
        // The button that goes back to it.
        assertEquals(listOf("HyperGoComponents.kt: text = stringResource(R.string.default_value),"), uses)
    }
}
