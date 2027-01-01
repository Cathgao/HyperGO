package com.eggfine.hypergo.ui.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

/** Text that has to be read needs a contrast of 4.5 to what it is on. */
class ContrastTest {
    private fun contrast(text: Color, ground: Color): Float {
        val (dark, light) = listOf(text.compositeOver(ground).luminance(), ground.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    @Test
    fun `section titles and values can be read in light and dark`() {
        for (colors in listOf(MIUIX_LIGHT, MIUIX_DARK)) {
            val title = contrast(colors.onBackgroundVariant, colors.surface)
            val value = contrast(colors.onSurfaceVariantActions, colors.surfaceContainer)
            assertTrue("title $title", title >= 4.5f)
            assertTrue("value $value", value >= 4.5f)
        }
    }
}
