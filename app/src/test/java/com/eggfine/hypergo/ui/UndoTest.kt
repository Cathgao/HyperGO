package com.eggfine.hypergo.ui

import com.eggfine.hypergo.data.AppTheme
import com.eggfine.hypergo.data.Appearance
import com.eggfine.hypergo.data.LightEffect
import com.eggfine.hypergo.hook.core.CcLayout
import com.eggfine.hypergo.hook.core.DeviceLook
import com.eggfine.hypergo.hook.core.DualRowPreset
import com.eggfine.hypergo.hook.core.FiveGaStyle
import com.eggfine.hypergo.hook.core.FlymeConfig
import com.eggfine.hypergo.hook.core.FusedIconPreset
import com.eggfine.hypergo.hook.core.KeyAction
import com.eggfine.hypergo.hook.core.KeyShortcut
import com.eggfine.hypergo.hook.core.MyDeviceRow
import com.eggfine.hypergo.hook.core.SavedLook
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UndoTest {
    private fun ConfigSnapshot.bar(change: StatusBarConfig.() -> StatusBarConfig) = copy(statusBar = statusBar.change())
    private fun ConfigSnapshot.system(change: SystemModulesConfig.() -> SystemModulesConfig) = copy(system = system.change())

    /** Something arranged in every block that a page can overwrite. */
    private val own = ConfigSnapshot().bar {
        copy(
            dualRowEnabled = true,
            dualRowLayoutCode = dualRowLayout.withText("mine", "{temp}℃ | size=9").encode(),
            fusedIconEnabled = true,
            fusedIconCode = fusedIconStyle.copy(size = 120, gap = 40).encode(),
            clockSegments = "{HH:mm} | size=13\n{EEE} | size=9",
            clockPatternStatusBar = "EEE HH:mm",
            iconCustomOrder = iconCustomOrder.reversed(),
            compoundIconPriority = compoundIconPriority.reversed(),
            mobileCustomTypeNames = mobileCustomTypeNames.map { "$it!" },
            fiveGa = FiveGaStyle(enabled = true, size = 60)
        )
    }.system {
        copy(
            notifCc = notifCc.copy(ccLayoutOn = true, ccLayout = CcLayout.MIXED.encode(), ccCorner = 31, ccHomeDevices = true),
            myDevice = myDevice.copy(
                enabled = true, titleText = "Mine", backgroundColors = listOf(1, 2, 3, 4), backgroundNightColors = listOf(5, 6, 7, 8),
                rows = listOf(MyDeviceRow("a", "1"), MyDeviceRow("b", "2")), savedLooks = listOf(SavedLook("x", "{}"))
            ),
            gestureNav = gestureNav.copy(mBackEnabled = true, mBackTap = KeyShortcut(KeyAction.LOCK), mBackWidth = 120),
            flyme = flyme.copy(accent = 0x123456, roundness = 20, iconSize = 50, dim = 30, speed = 150)
        )
    }

    /** What the pages do to these blocks. */
    private val replacements: List<(ConfigSnapshot) -> ConfigSnapshot> = listOf(
        { it.bar { copy(dualRowLayoutCode = DualRowPreset.SPLIT_ICONS.layout.encode()) } },
        { it.bar { copy(dualRowLayoutCode = dualRowLayout.withoutText("mine").encode()) } },
        { it.bar { copy(fusedIconCode = FusedIconPreset.entries.last().style.encode()) } },
        { it.bar { copy(clockSegments = "{HH:mm} | size=13") } },
        { it.bar { copy(clockPatternStatusBar = "") } },
        { it.bar { copy(iconCustomOrder = StatusBarConfig().iconCustomOrder) } },
        { it.bar { copy(compoundIconPriority = StatusBarConfig().compoundIconPriority) } },
        { it.bar { copy(mobileCustomTypeNames = StatusBarConfig().mobileCustomTypeNames) } },
        { it.bar { copy(fiveGa = FiveGaStyle(enabled = true)) } },
        { it.system { copy(notifCc = notifCc.copy(ccLayout = CcLayout.SWITCHES.encode(), ccCorner = 36, ccTopButtons = true, ccHomeDevices = false)) } },
        { it.system { copy(myDevice = myDevice.withLook(DeviceLook.NEON.config)) } },
        { it.system { copy(myDevice = myDevice.copy(backgroundColors = listOf(9, 8, 7, 6), backgroundNightColors = null)) } },
        { it.system { copy(myDevice = myDevice.copy(rows = myDevice.rows.drop(1))) } },
        { it.system { copy(myDevice = myDevice.copy(savedLooks = emptyList())) } },
        { it.system { copy(gestureNav = gestureNav.copy(mBackTap = KeyShortcut(KeyAction.BACK), mBackWidth = 80)) } },
        { it.system { copy(flyme = FlymeConfig()) } }
    )

    /** Settings that none of the replacements touch. */
    private fun changedElsewhere(config: ConfigSnapshot) =
        config.bar { copy(rowScale = 1.2f, dualRowItemGapDp = 9f) }.system { copy(oneHanded = oneHanded.copy(enabled = true)) }

    @Test
    fun `every block comes back as it was, and what was changed elsewhere stays`() {
        for ((index, replace) in replacements.withIndex()) {
            val after = replace(own)
            assertNotEquals("$index changes something", own, after)
            assertEquals("$index", own, undoConfig(own, after, after, keepsEdits = false))
            assertEquals("$index", changedElsewhere(own), undoConfig(own, after, changedElsewhere(after), keepsEdits = false))
        }
    }

    @Test
    fun `a block that was edited after the preset still comes back as it was`() {
        val preset = own.bar { copy(dualRowLayoutCode = DualRowPreset.DATE_BELOW.layout.encode()) }
        val edited = preset.bar { copy(dualRowLayoutCode = dualRowLayout.withText("new", "x").encode()) }
        assertEquals(own, undoConfig(own, preset, edited, keepsEdits = false))
    }

    @Test
    fun `an import keeps what was changed again since`() {
        val imported = own.bar { copy(rowScale = 0.8f, rowOffsetYDp = 2f) }
        val edited = imported.bar { copy(rowScale = 1.3f) }
        assertEquals(own.bar { copy(rowScale = 1.3f) }, undoConfig(own, imported, edited, keepsEdits = true))
    }

    @Test
    fun `two replacements in a row lead back step by step`() {
        val history = UndoHistory<String>()
        history.add("first")
        val first = history.newestId!!
        history.add("second")
        val second = history.newestId!!
        // The message of the first one goes as soon as the second comes.
        history.offerEnded(first)
        assertNull("its button cannot be used any more", history.take(first))
        assertEquals("second", history.take(second))
        assertEquals("first", history.take(history.newestId!!))
        assertNull(history.newestId)
    }

    private fun UndoHistory<String>.offer(scope: CoroutineScope, undone: MutableList<String>, show: suspend () -> Boolean) {
        val id = newestId!!
        scope.launch { offerUndo(show, onUndo = { take(id)?.let { undone += it } }, onEnd = { offerEnded(id) }) }
    }

    @Test
    fun `a message that goes with its theme leaves nothing to undo`() {
        val history = UndoHistory<String>()
        val undone = mutableListOf<String>()
        val theme = CoroutineScope(Dispatchers.Unconfined)
        history.add("first")
        history.offer(theme, undone) { awaitCancellation() }
        assertEquals("it is still offered", 1, history.newestId)
        theme.cancel()
        assertNull(history.newestId)

        history.add("second")
        history.offer(CoroutineScope(Dispatchers.Unconfined), undone) { true }
        assertEquals(listOf("second"), undone)
        assertNull("the first one does not come back", history.newestId)
    }

    @Test
    fun `a replacement that changes the theme itself can be undone`() {
        val history = UndoHistory<String>()
        val theme = CoroutineScope(Dispatchers.Unconfined)
        history.add("first")
        history.offer(theme, mutableListOf()) { awaitCancellation() }
        history.add("backup")
        theme.cancel()
        assertEquals("backup", history.take(history.newestId!!))
    }

    @Test
    fun `a later message about the same change still offers to undo it`() {
        val history = UndoHistory<String>()
        val undone = mutableListOf<String>()
        val first = CoroutineScope(Dispatchers.Unconfined)
        history.add("import")
        history.offer(first, undone) { awaitCancellation() }
        history.offerAgain()
        // The message of the import goes as the later one comes.
        first.cancel()
        history.offer(CoroutineScope(Dispatchers.Unconfined), undone) { true }
        assertEquals(listOf("import"), undone)
        history.offerAgain()
        assertNull("the button is not there when its time was over", history.newestId)
    }

    @Test
    fun `undo never changes a theme that was chosen since`() {
        val own = Appearance(AppTheme.GLASS, LightEffect.FLOW)
        val default = Appearance.defaultFor(AppTheme.GLASS)
        val classic = Appearance.defaultFor(AppTheme.CLASSIC)
        assertEquals(own, undoAppearance(own, default, default))
        assertEquals("edited since", own, undoAppearance(own, default, Appearance(AppTheme.GLASS, LightEffect.REFRACTION)))
        assertEquals(classic, undoAppearance(own, default, classic))
        assertEquals("a backup brought the theme", own, undoAppearance(own, classic, classic))
    }

    @Test
    fun `nothing is left to undo once the message is gone`() {
        val history = UndoHistory<String>()
        history.add("first")
        history.add("second")
        val second = history.newestId!!
        history.offerEnded(second)
        assertNull(history.newestId)
        assertNull(history.take(second))
        history.add("third")
        assertNotEquals("an old message never takes back a new change", second, history.newestId)
    }
}
