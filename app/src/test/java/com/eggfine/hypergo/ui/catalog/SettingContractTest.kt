package com.eggfine.hypergo.ui.catalog

import android.content.SharedPreferences
import com.eggfine.hypergo.data.LightShape
import com.eggfine.hypergo.data.MapPreferences
import com.eggfine.hypergo.hook.core.CcLayout
import com.eggfine.hypergo.hook.core.DeviceScene
import com.eggfine.hypergo.hook.core.KeyShortcut
import com.eggfine.hypergo.hook.core.MyDeviceConfig
import com.eggfine.hypergo.hook.core.PrefKeys
import com.eggfine.hypergo.hook.core.SavedLook
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.HomeCategory
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.share.configOf
import com.eggfine.hypergo.ui.share.toValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Modifier

/**
 * A new setting has to be added in several files, and the app still builds without one of them: the setting is then lost
 * at the next start, left out of backups, or cannot be searched. Each failure names the setting and the file to go to.
 */
class SettingContractTest {
    private val defaults = ConfigSnapshot()
    private val stored = defaults.toValues()

    /** What [key] can be tried with. The first one that is not cleaned up when it is read is a valid value. */
    private fun candidates(key: String, value: Any): List<Any> = SAMPLES[key]?.let(::listOf) ?: when (value) {
        is Boolean -> listOf(!value)
        is Int -> listOf(value + 1, value - 1, 5, 20, 50, 500)
        is Long -> listOf(value + 1, value - 1)
        is Float -> listOf(value + .1f, value - .1f, value + 1f, 10f)
        else -> listOf("${value}x")
    }

    /** All that is stored when only [key] is changed. */
    private fun with(key: String, value: Any): Map<String, Any> = (if (key in OLDER_THAN_LOOKS) stored - LOOK else stored) + (key to value)

    /** A valid value for each key that is not its default; a key without one is not read, or not as it was written. */
    private val changed: Map<String, Any> = buildMap {
        for ((key, value) in stored) candidates(key, value).firstOrNull { configOf(with(key, it)).toValues()[key] == it }?.let { put(key, it) }
    }

    @Test
    fun `every key is both written and read`() {
        val read = LinkedHashSet<String>()
        val recording = object : SharedPreferences by MapPreferences(stored) {
            override fun getString(key: String, defValue: String?) = defValue.also { read += key }
            override fun getStringSet(key: String, defValues: Set<String>?) = defValues.also { read += key }
            override fun getInt(key: String, defValue: Int) = defValue.also { read += key }
            override fun getLong(key: String, defValue: Long) = defValue.also { read += key }
            override fun getFloat(key: String, defValue: Float) = defValue.also { read += key }
            override fun getBoolean(key: String, defValue: Boolean) = defValue.also { read += key }
        }
        StatusBarConfig.fromPreferences(recording)
        SystemModulesConfig.fromPreferences(recording)
        assertTrue(stored.size > 450)
        report(
            (read - stored.keys - ONLY_READ.keys).map { "${place(it)} is read but never written: read it from the SettingStore in stored()" } +
                (stored.keys - read).map { "${place(it)} is written but never read: write it to the SettingStore in stored()" } +
                (ONLY_READ.keys - (read - stored.keys)).map { "$it is no longer only read: take it out of ONLY_READ in this test" }
        )
    }

    @Test
    fun `every key brings back what was stored`() = report((stored.keys - changed.keys).map {
        "${place(it)} does not come back as it was stored (tried ${candidates(it, stored.getValue(it))}): give its line in " +
            "stored() the property that it sets, or, if it only takes certain texts or numbers, add a valid one to SAMPLES in this test"
    })

    @Test
    fun `every property of the settings is stored`() {
        // Each property that still has its default has no key at all, or its key is not used for it.
        val before = properties(defaults.statusBar) + properties(defaults.system)
        val after = configOf(stored + changed).let { properties(it.statusBar) + properties(it.system) }
        assertTrue(before.size > 450)
        val lost = before.keys.filter { before[it] == after[it] }
        report((lost - NOT_STORED.keys).map { name ->
            val owner = name.substringBefore('.')
            "$name keeps its default whatever is stored: give it a line in stored() in ${fileWith("class $owner(")}"
        } + (NOT_STORED.keys - lost.toSet()).map { "$it is stored now or is gone: take it out of NOT_STORED in this test" })
    }

    @Test
    fun `no setting goes on while HyperGO is paused`() {
        fun inForce(values: Map<String, Any>, isOn: Boolean) =
            MapPreferences(values + (PrefKeys.MODULE_ENABLED to isOn)).let { StatusBarConfig.inForce(it) to SystemModulesConfig.inForce(it) }
        fun all(config: Pair<StatusBarConfig, SystemModulesConfig>) = properties(config.first) + properties(config.second)

        val everything = configOf(stored + changed)
        assertEquals(everything.statusBar to everything.system, inForce(stored + changed, isOn = true))

        // Whatever is saved, a pause has to look the same, and nothing may be on in it.
        val paused = all(inForce(stored + changed, isOn = false))
        val untouched = all(inForce(stored, isOn = false))
        val kept = paused.keys.filter { paused[it] != untouched[it] }
        val on = untouched.filterValues { it == true }.keys.filter { it.substringBefore('.') != "StatusBarConfig" }
        report(
            (kept - KEPT_IN_PAUSE.keys).map {
                "$it still has the saved value while HyperGO is paused: leave it out of inForce(), or add the reason to KEPT_IN_PAUSE in this test"
            } + (KEPT_IN_PAUSE.keys - kept.toSet()).map { "$it is not kept in a pause or is gone: take it out of KEPT_IN_PAUSE in this test" } +
                (on - KEPT_IN_PAUSE.keys - ON_IN_PAUSE.keys).map {
                    "$it is on by default, and so also while HyperGO is paused: turn it off in inForce(), or add what it needs to do anything " +
                        "to ON_IN_PAUSE in this test"
                } + (ON_IN_PAUSE.keys - on.toSet()).map { "$it is off in a pause or is gone: take it out of ON_IN_PAUSE in this test" }
        )
    }

    @Test
    fun `no two properties share a key`() {
        report((changed - LOOK).mapNotNull { (key, value) ->
            val before = configOf(with(key, stored.getValue(key))).let { properties(it.statusBar) + properties(it.system) }
            val after = configOf(with(key, value)).let { properties(it.statusBar) + properties(it.system) }
            val owners = before.keys.filter { before[it] != after[it] }
            if (owners.size < 2) null else "${place(key)} is used for ${owners.joinToString(" and ")}: give each of them a key of its own"
        })
    }

    @Test
    fun `every part of a look has a place of its own`() {
        for (look in listOf(OWN_LOOK, MyDeviceConfig(titleTwoLines = true), MyDeviceConfig(tiles = true))) {
            val config = ConfigSnapshot(system = SystemModulesConfig(myDevice = look))
            assertEquals("lookJson() and lookFrom() in hook/core/MyDeviceConfig.kt", look, configOf(config.toValues()).system.myDevice)
        }
    }

    @Test
    fun `every key belongs to an entry of the catalogue`() {
        // An import takes over the entries that differ, so the value has to arrive with them.
        val without = changed.filter { (key, value) ->
            val config = configOf(with(key, value))
            val before = configOf(with(key, stored.getValue(key)))
            val entries = SettingCatalog.backupEntries.filter { it.differs(before, config) }
            entries.fold(before) { acc, entry -> entry.copyInto(acc, config) }.toValues()[key] != value
        }.keys
        report(
            (without - WITHOUT_ENTRY.keys).map {
                "${place(it)} has no entry that restores, counts and backs it up: add one to ui/catalog/SettingCatalog.kt, " +
                    "or the reason why it has none to WITHOUT_ENTRY in this test"
            } + (WITHOUT_ENTRY.keys - without).map { "$it has an entry or is gone: take it out of WITHOUT_ENTRY in this test" }
        )
    }

    @Test
    fun `every page is listed where it is opened`() {
        val opened = HomeCategory.entries.map { it.page } + HomeCategory.settingPages + HyperGoSubPage.entries.filter { it.flymeDetail }
        val others = HyperGoSubPage.entries - opened.toSet()
        val twice = HomeCategory.entries.flatMap { it.subPages }.groupBy { it }.filterValues { it.size > 1 }.keys
        report(
            (others - OPENED_ELSEWHERE).map {
                "$it is on no list of pages: add it to ui/HomeCategory.kt, or to OPENED_ELSEWHERE in this test if another page opens it"
            } + (OPENED_ELSEWHERE - others.toSet()).map { "$it is on a list of pages now: take it out of OPENED_ELSEWHERE in this test" } +
                twice.map { "$it is listed twice in ui/HomeCategory.kt" }
        )
    }

    private fun report(problems: List<String>) = assertTrue(problems.joinToString("\n", "\n", "\n"), problems.isEmpty())

    /** All values of [config] by the name of their property, also those in the configs that it consists of. */
    private fun properties(config: Any): Map<String, Any?> = buildMap {
        for (field in config.javaClass.declaredFields) {
            if (Modifier.isStatic(field.modifiers) || field.name.endsWith("\$delegate")) continue
            field.isAccessible = true
            val value = field.get(config)
            if (value != null && value !is Enum<*> && value !is KeyShortcut && value.javaClass.name.startsWith("com.eggfine.")) putAll(properties(value))
            else put("${config.javaClass.simpleName}.${field.name}", value)
        }
    }

    private fun place(key: String) = "$key (${fileWith("\"$key\"")})"

    private fun fileWith(text: String): String = SOURCES.firstOrNull { text in it.value }?.key ?: "hook/core"

    private companion object {
        val SOURCES by lazy {
            val root = File("src/main/java/com/eggfine/hypergo")
            listOf("hook/core", "data").flatMap { File(root, it).walk().filter { file -> file.extension == "kt" } }
                .associate { it.relativeTo(root).path to it.readText() }.entries
        }

        const val LOOK = "mdev_look"

        /** Still written for older versions of HyperGO. Since there are looks, they only count without [LOOK]. */
        val OLDER_THAN_LOOKS = setOf(
            "mdev_title_scale", "mdev_title_weight", "mdev_title_color_start", "mdev_title_color_end", "mdev_bg_mode",
            "mdev_bg_colors", "mdev_bg_speed", "mdev_card_opacity", "mdev_card_corner"
        )

        val OWN_LOOK = MyDeviceConfig(
            titleScale = 1.2f, titleWeight = 700, titleEffect = MyDeviceConfig.EFFECT_GLASS, titleLayout = MyDeviceConfig.LAYOUT_LOW,
            titleTwoLines = true, titleColorStart = 0x112233, titleColorEnd = 0x445566, backgroundMode = MyDeviceConfig.BACKGROUND_SCENE,
            scene = DeviceScene.FLOW, sceneShape = LightShape(bend = .5f, slope = .6f, height = .7f, gap = .8f, folds = 3f, foldDepth = .4f),
            backgroundColors = listOf(1, 2, 3, 4), backgroundNightColors = listOf(5, 6, 7, 8), backgroundSpeed = 2f, cardStyle = MyDeviceConfig.CARD_GLASS, tiles = true,
            cardOpacity = 50, cardCorner = 20, savedLooks = listOf(SavedLook("Mine", "{}"))
        )

        /** Valid values of the settings that only take certain ones. */
        val SAMPLES: Map<String, Any> = mapOf(
            "sb_mobile_type_font_weight" to 500,
            "sb_left_container_slots" to "alarm_clock,zen",
            "sb_icon_hide_sb" to "wifi",
            "sb_bat_detail_before_icon" to "wifi",
            "sb_icon_hide_cc" to "wifi",
            "mkt_hidden_tabs" to "game",
            "ncc_cc_layout" to CcLayout.STOCK.encode(),
            "sb_gesture_single_action" to "FLASHLIGHT",
            "sb_gesture_double_action" to "APP:com.a.b",
            "nav_mback_tap" to "HOME",
            "nav_mback_hold" to "HOME",
            "nav_key_bar_tap" to "APP:com.a.b",
            "nav_key_bar_double" to "HOME",
            "nav_key_bar_hold" to "HOME",
            "nav_key_bar_down" to "HOME",
            "nav_key_ai_press" to "HOME",
            "nav_key_ai_double" to "HOME",
            "nav_key_ai_hold" to "HOME",
            "fly_scenes" to "SHARE,LINK",
            "fly_rules" to "com.a.b|com.c.d|SHARE|LIGHT",
            "mdev_bg_colors" to "000001,000002,000003,000004",
            "mdev_rows" to "Title\tValue"
        ) + ConfigSnapshot(system = SystemModulesConfig(myDevice = OWN_LOOK)).toValues().filterKeys { it == LOOK || it == "mdev_saved_looks" }

        /** What only older versions of HyperGO stored. */
        val ONLY_READ = mapOf(
            "mdev_title_gradient" to "became the effect of the title in mdev_look",
            PrefKeys.MOBILE_HIDE_NO_SIM to "became one of the icons in sb_icon_hide_sb and sb_icon_hide_cc"
        )

        /** Properties of the settings that nobody can change. */
        val NOT_STORED = mapOf(
            "LightShape.speed" to "only for lights; the background of the page has backgroundSpeed"
        )

        /** System settings that a pause leaves as they were saved, with the reason. Everything else is off then. */
        val KEPT_IN_PAUSE = mapOf(
            "EngineeringConfig.hideLauncherIcon" to "belongs to HyperGO itself",
            "EngineeringConfig.enableHotReload" to "belongs to HyperGO itself",
            "EngineeringConfig.safeModeFuseEnabled" to "the protection against crashes goes on",
            "EngineeringConfig.safeModeFuseThreshold" to "the protection against crashes goes on",
            "EngineeringConfig.dexKitCacheEnabled" to "belongs to HyperGO itself",
            "EngineeringConfig.dexKitCacheEpoch" to "belongs to HyperGO itself",
            "GestureNavConfig.enableZeroDexNativeHomePatch" to "the launcher is told of the pause by itself",
            "OneHandedConfig.scale" to "the small screen goes back from there",
            "OneHandedConfig.side" to "the small screen goes back from there",
            "OneHandedConfig.marginDp" to "the small screen goes back from there",
            "OneHandedConfig.background" to "is behind the small screen until it has gone back",
            "OneHandedConfig.backgroundColor" to "is behind the small screen until it has gone back",
            "OneHandedConfig.keepOnSwitch" to "only counts while the small screen is on",
            "FlymeConfig.duration" to "how long the screen takes to go back up"
        )

        /** Switches that are on by default but only change how something else works, which is off in a pause. */
        val ON_IN_PAUSE = mapOf(
            "GestureNavConfig.mBackHaptics" to "needs mBackEnabled",
            "FlymeConfig.holdForWindow" to "needs index",
            "FlymeConfig.returnOnTap" to "needs hover",
            "FlymeConfig.dismissOutside" to "needs windowLogic",
            "FlymeConfig.windowTools" to "needs windowLogic",
            "FlymeConfig.haptics" to "needs one of the gestures"
        )

        /** Keys that are no choice of the user, with the reason. */
        val WITHOUT_ENTRY = mapOf(
            "sb_fw_mobile_type" to "the older weight of the network type, which the entry for sb_mobile_type_font_weight replaces",
            "sb_file_revision" to "counts the fonts and icons that were imported, which stay on the phone",
            "mdev_image_revision" to "counts the pictures that were imported, which stay on the phone",
            "eng_dexkit_cache_epoch" to "counts how often the cache was cleared"
        )

        /** Pages that are opened from the tabs for settings and about, or from other pages. */
        val OPENED_ELSEWHERE = setOf(
            HyperGoSubPage.CC_LAYOUT,
            HyperGoSubPage.APPEARANCE,
            HyperGoSubPage.LIGHT_WORKSHOP,
            HyperGoSubPage.SCOPE_HOT_RELOAD,
            HyperGoSubPage.DIAGNOSTICS_LOGS,
            HyperGoSubPage.FULL_LOG,
            HyperGoSubPage.ADVANCED_TOOLS,
            HyperGoSubPage.SHARE_SETTINGS,
            HyperGoSubPage.IMPORT_SETTINGS,
            HyperGoSubPage.MODIFIED,
            HyperGoSubPage.ANNOUNCEMENTS
        )
    }
}
