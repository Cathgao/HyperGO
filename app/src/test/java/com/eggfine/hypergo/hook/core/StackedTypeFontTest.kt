package com.eggfine.hypergo.hook.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class StackedTypeFontTest {
    @Test
    fun `the type is narrow unless a font is chosen for it`() {
        val config = StatusBarConfig(mobileTypeFontWeight = 500, stackedSignalEnabled = true)
        assertEquals(config.copy(mobileTypeFontMode = MobileTypeFontStyle.MI_SANS_CONDENSED.code), config.withStackedTypeFont())
        val other = config.copy(stackedSignalCondensedFont = 1)
        assertEquals(other.copy(mobileTypeFontMode = MobileTypeFontStyle.ROBOTO_FLEX.code), other.withStackedTypeFont())
        for (font in MobileTypeFontStyle.entries - MobileTypeFontStyle.DEFAULT) {
            val chosen = other.copy(mobileTypeFontMode = font.code)
            assertSame(chosen, chosen.withStackedTypeFont())
        }
    }
}
