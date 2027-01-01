package com.eggfine.hypergo.hook.core

import com.eggfine.hypergo.hook.core.v164.FusedIconStyle as OldFusedIconStyle
import com.eggfine.hypergo.hook.core.v164.MyDeviceLook as OldMyDeviceLook
import com.eggfine.hypergo.hook.core.v164.SegmentCodec as OldSegmentCodec
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.share.configOf
import com.eggfine.hypergo.ui.share.toValues
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Colours that are different on a light background: how they mix, are stored, and what version 1.6.4 makes of them. */
class ColorsOnLightTest {
    private val white = 0xFFFFFFFF.toInt()
    private val black = 0xFF000000.toInt()

    // region Mixing

    @Test fun `without a second colour the background does not matter`() {
        for (light in listOf(0f, 0.3f, 1f, Float.NaN)) assertEquals(0x803482FF.toInt(), colorOn(light, 0x803482FF.toInt(), null))
    }

    @Test fun `the colour goes along with the background and does not jump`() {
        assertEquals(white, colorOn(0f, white, black))
        assertEquals(0xFFBFBFBF.toInt(), colorOn(0.25f, white, black))
        assertEquals(0xFF808080.toInt(), colorOn(0.5f, white, black))
        assertEquals(black, colorOn(1f, white, black))
        val steps = (0..20).map { colorOn(it / 20f, white, black) and 0xFF }
        assertEquals(steps.sortedDescending(), steps)
        assertEquals(21, steps.distinct().size)
        assertTrue(steps.zipWithNext().all { (a, b) -> a - b <= 13 })
    }

    @Test fun `opacity is mixed like the other parts`() {
        assertEquals(0x80806040.toInt(), colorOn(0.5f, 0x00000000, 0xFFFFC080.toInt()))
        assertEquals(white, colorOn(7f, black, white))
        assertEquals(black, colorOn(-1f, black, white))
    }

    // endregion

    // region Custom texts

    private val pair = TextSegment("{HH:mm}", sizeSp = 15f, weight = 600, color = white, colorOnLight = 0xFF222222.toInt())
    private val full = SegmentText(
        listOf(
            pair.copy(lineBreak = true),
            TextSegment(
                "{M/d} | {EEE}", color = 0x80FF8800.toInt(), backgroundColor = 0x333482FF, backgroundOnLight = 0x66000000,
                cornerDp = 6f, paddingHDp = 4f, paddingVDp = 1f
            ),
            TextSegment("{lunar}", color = white, colorOnLight = white),
            TextSegment("{battery}%")
        ),
        align = 1, lineSpacing = 0.8f
    )

    private fun withoutLight(text: SegmentText) = text.copy(segments = text.segments.map { it.copy(colorOnLight = null, backgroundOnLight = null) })

    @Test fun `a text keeps both colours`() {
        val code = SegmentCodec.encode(full)
        assertTrue(code, "{HH:mm} | size=15 weight=600 color=#222222 color=#FFFFFF br" in code.lines())
        val read = SegmentCodec.decode(code)
        assertEquals(emptyList<SegmentError>(), read.errors)
        assertEquals(full, read.text)
        assertTrue(read.text.hasColorsOnLight)
        assertEquals(listOf(true, true, true, false), read.text.segments.map { it.hasColorsOnLight })
    }

    @Test fun `version 1_6_4 reads the same text with only the usual colours`() {
        val old = OldSegmentCodec.decode(SegmentCodec.encode(full))
        // An error would keep its code editor from accepting the text.
        assertEquals(emptyList<Any>(), old.errors)
        assertEquals(full.segments.size, old.text.segments.size)
        assertEquals(SegmentCodec.encode(withoutLight(full)), OldSegmentCodec.encode(old.text))
    }

    @Test fun `codes of version 1_6_4 mean the same as before`() {
        val codes = listOf(
            "@ align=center line=0.8\n{HH:mm} | size=15 weight=600 br\n{EEEE} | size=9 color=#FF8800 y=-1 bg=#33FFFFFF radius=4 pad=3,1",
            "{temp}℃ {power}W | size=9.5 weight=500", "{HH:mm}", "@text | ", "{M/d} | color=#80FFFFFF"
        ) + OldSegmentCodec.encode(OldSegmentCodec.decode(SegmentCodec.encode(full)).text)
        for (code in codes) {
            val text = SegmentCodec.decode(code).text
            assertFalse(code, text.hasColorsOnLight)
            assertEquals(OldSegmentCodec.encode(OldSegmentCodec.decode(code).text), SegmentCodec.encode(text))
        }
    }

    @Test fun `a second colour is not stored without the first`() {
        assertEquals("{HH:mm}", SegmentCodec.encode(SegmentText(listOf(TextSegment("{HH:mm}", colorOnLight = black, backgroundOnLight = black)))))
    }

    // endregion

    // region One icon for all

    private val icon = FusedIconStyle(
        shape = FusedShape.RING, color = 0xFFFFFF, colorOnLight = 0x111111, lowOnLight = 0xAA0000, chargingOnLight = 0x008800,
        saverOnLight = 0x885500, performanceColor = 0x3482FF, performanceOnLight = 0x0000AA
    )

    @Test fun `the icon keeps both colours`() {
        assertEquals(icon, FusedIconStyle.decode(icon.encode()))
        assertTrue(icon.hasColorsOnLight)
        assertFalse(FusedIconStyle().hasColorsOnLight)
    }

    @Test fun `version 1_6_4 reads the same icon with only the usual colours`() {
        val old = OldFusedIconStyle.decode(icon.encode())
        assertEquals(
            OldFusedIconStyle(shape = FusedShape.RING, color = 0xFFFFFF, performanceColor = 0x3482FF), old
        )
    }

    @Test fun `an icon without second colours is stored as before`() {
        val plain = icon.copy(colorOnLight = null, lowOnLight = null, chargingOnLight = null, saverOnLight = null, performanceOnLight = null)
        val code = OldFusedIconStyle.decode(icon.encode()).encode()
        assertEquals(JSONObject(code).toMap(), JSONObject(plain.encode()).toMap())
        assertEquals(plain, FusedIconStyle.decode(code))
    }

    @Test fun `each state of the icon has its own pair`() {
        val ink = 0x70FFFFFF
        val normal = FusedIconState(level = 80)
        assertEquals(white, icon.edgeColor(normal, ink, 0f))
        assertEquals(0xFF111111.toInt(), icon.edgeColor(normal, ink, 1f))
        assertEquals(0xFF888888.toInt(), icon.edgeColor(normal, ink, 0.5f))
        assertEquals(0xFF008800.toInt(), icon.edgeColor(normal.copy(isCharging = true), ink, 1f))
        assertEquals(0xFFAA0000.toInt(), icon.edgeColor(normal.copy(level = 20), ink, 1f))
        assertEquals(0xFF885500.toInt(), icon.edgeColor(normal.copy(isSaving = true), ink, 1f))
        assertEquals(0xFF0000AA.toInt(), icon.edgeColor(normal.copy(isPerformanceMode = true), ink, 1f))
        // Following the status bar, and a colour for everything.
        assertEquals(ink, icon.copy(color = null).edgeColor(normal, ink, 1f))
        assertEquals(white, icon.copy(colorOnLight = null).edgeColor(normal, ink, 1f))
    }

    // endregion

    // region My device

    private val day = listOf(0xE8604C, 0xF2A541, 0xB8509A, 0x6A5AE0)
    private val night = listOf(0x1F86AE, 0x3DB39C, 0x3D97FF, 0x86E35E)
    private val look = MyDeviceConfig(
        backgroundMode = MyDeviceConfig.BACKGROUND_SCENE, scene = DeviceScene.FLOW, backgroundColors = day, backgroundNightColors = night
    )

    @Test fun `a look keeps the colours for dark mode`() {
        assertEquals(look, MyDeviceConfig.lookFrom(look.lookJson().toString(), MyDeviceConfig()))
        assertEquals(day, look.colorsFor(isDark = false))
        assertEquals(night, look.colorsFor(isDark = true))
        assertEquals(day, look.copy(backgroundNightColors = null).colorsFor(isDark = true))
    }

    @Test fun `a look without colours for dark mode takes them away`() {
        val plain = look.copy(backgroundNightColors = null)
        assertFalse(plain.lookJson().has("night"))
        assertNull(MyDeviceConfig.lookFrom(plain.lookJson().toString(), look)!!.backgroundNightColors)
        assertNull(look.withLook(plain).backgroundNightColors)
        assertEquals(night, MyDeviceConfig().withLook(look).backgroundNightColors)
    }

    @Test fun `version 1_6_4 reads the same look with the usual colours`() {
        assertEquals(look.copy(backgroundNightColors = null), OldMyDeviceLook.lookFrom(look.lookJson().toString(), MyDeviceConfig()))
    }

    // endregion

    @Test fun `a backup brings everything back`() {
        val config = ConfigSnapshot(
            statusBar = StatusBarConfig(clockEnabled = true, clockSegmentsEnabled = true, clockSegments = SegmentCodec.encode(full), fusedIconCode = icon.encode()),
            system = SystemModulesConfig(myDevice = look)
        )
        val read = configOf(config.toValues())
        assertEquals(full, read.statusBar.clockSegmentText)
        assertEquals(icon, read.statusBar.fusedIconStyle)
        assertEquals(look, read.system.myDevice)
    }

    @Test fun `the background is only followed for what is shown`() {
        val code = SegmentCodec.encode(full)
        assertFalse(StatusBarConfig(clockSegments = code, fusedIconCode = icon.encode()).hasColorsOnLight)
        assertTrue(StatusBarConfig(clockEnabled = true, clockSegmentsEnabled = true, clockSegments = code).hasColorsOnLight)
        assertTrue(StatusBarConfig(fusedIconEnabled = true, fusedIconCode = icon.encode()).hasColorsOnLight)
        val rows = DualRowPreset.DATE_BELOW.layout.withText("1", code).encode()
        assertTrue(StatusBarConfig(dualRowEnabled = true, dualRowLayoutCode = rows).hasColorsOnLight)
        assertFalse(StatusBarConfig(dualRowLayoutCode = rows).hasColorsOnLight)
        assertFalse(StatusBarConfig(clockEnabled = true, clockSegmentsEnabled = true, dualRowEnabled = true, fusedIconEnabled = true).hasColorsOnLight)
    }

    private fun JSONObject.toMap(): Map<String, Any> = keys().asSequence().associateWith { get(it) }
}
