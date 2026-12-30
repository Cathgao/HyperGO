package com.eggfine.hypergo.ui.screens.modules

import com.eggfine.hypergo.hook.core.OneHandedConfig
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Rect
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.animation.core.animateFloatAsState
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
import com.eggfine.hypergo.ui.designsystem.LocalIsDarkTheme
import com.eggfine.hypergo.R
import kotlin.math.min

@Composable
internal fun FlymeDiagram(page: HyperGoSubPage, modifier: Modifier) {
    val colors = LocalHyperGoColors.current
    val blue = colors.accent
    if (page == HyperGoSubPage.FLYME_MBACK) {
        val nav = ImageBitmap.imageResource(R.drawable.flyme_nav_preview)
        Canvas(modifier) {
            val h = nav.width * 64 / 112
            val w = min(size.width, size.height * 1.75f).toInt()
            val left = (size.width.toInt() - w) / 2
            drawImage(nav, IntOffset(0, nav.height - h), IntSize(nav.width, h),
                IntOffset(left, 0), IntSize(w, size.height.toInt()), filterQuality = FilterQuality.Medium)
            drawRect(Brush.verticalGradient(listOf(colors.cardSurface, Color.Transparent), 0f, size.height * .46f))
            val point = Offset(center.x, size.height * .79f)
            drawCircle(blue.copy(.13f), size.height * .21f, point)
            drawCircle(blue.copy(.32f), size.height * .12f, point)
        }
        return
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        // Match the 60 x 108 dp scene drawings shipped by SystemUITools.
        val phone = Modifier.size(60.dp, 108.dp)
        when (page) {
            HyperGoSubPage.FLYME_LIGHT -> Image(painterResource(R.drawable.flyme_scene_link), null, phone)
            HyperGoSubPage.FLYME_CORNER -> Image(painterResource(R.drawable.flyme_corner_preview), null,
                Modifier.size(52.dp, 108.dp).clip(RoundedCornerShape(8.dp)))
            else -> PreviewPhone(page, phone)
        }
    }
}

@Composable
private fun PreviewPhone(page: HyperGoSubPage, modifier: Modifier) {
    val dark = LocalIsDarkTheme.current
    val blue = LocalHyperGoColors.current.accent
    val rim = if (dark) Color(0xFF424246) else Color(0xFFDCDCE0)
    val paper = if (dark) Color(0xFF212125) else Color(0xFFFAFAFC)
    val block = if (dark) Color(0xFF58585E) else Color(0xFFE1E1E6)
    val font = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = android.graphics.Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textSize = 5.2f
    } }
    Canvas(modifier) {
        fun DrawScope.rect(x: Float, y: Float, w: Float, h: Float, r: Float, color: Color) =
            drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(r))
        withTransform({ scale(size.width / 60f, size.height / 108f, Offset.Zero) }) {
            rect(0f, 0f, 60f, 108f, 7f, rim)
            rect(2f, 2f, 56f, 104f, 5.5f, paper)
            if (page == HyperGoSubPage.FLYME_HOVER) {
                rect(5f, 44f, 50f, 58f, 4f, block)
                rect(10f, 51f, 40f, 14f, 2f, paper)
                for (i in 0..3) rect(10f + i * 10.5f, 70f, 8f, 8f, 2f, paper)
                rect(10f, 83f, 15f, 10f, 2f, paper)
                rect(28f, 84f, 22f, 3f, 1.5f, paper)
                rect(28f, 90f, 16f, 3f, 1.5f, paper)
                for (y in 13..22 step 4) drawCircle(blue, 1f, Offset(30f, y.toFloat()))
                drawLine(blue, Offset(30f, 25f), Offset(30f, 35f), 2f, StrokeCap.Round)
                for (s in listOf(-1, 1)) drawLine(blue, Offset(30f, 35f),
                    Offset(30f + s * 5, 30f), 2f, StrokeCap.Round)
            } else if (page == HyperGoSubPage.FLYME_SHADE) {
                for (i in 0..3) rect(6f + i * 6.5f, 6f, 4.4f, 4.4f, if (i % 2 == 0) 1.1f else 2.2f, if (i == 0) blue else block)
                rect(43f, 7f, 10f, 2.6f, 1.3f, block)
                for (i in 0..2) {
                    rect(6f, 18f + i * 19f, 48f, 16f, 4f, block)
                    rect(10f, 22f + i * 19f, 8f, 8f, 2.5f, if (i == 0) blue else paper)
                    rect(22f, 23f + i * 19f, 18f, 2.4f, 1.2f, paper)
                    rect(22f, 28f + i * 19f, 26f, 2.4f, 1.2f, paper)
                }
            } else if (page == HyperGoSubPage.FLYME_CC) {
                val c = 12.3f
                fun tile(x: Int, y: Int, w: Int, h: Int, color: Color) = rect(6f + x * c, 14f + y * c, w * c - 1.6f, h * c - 1.6f, 3f, color)
                tile(0, 0, 2, 2, block)
                tile(2, 0, 2, 2, block)
                tile(0, 2, 2, 1, block)
                tile(0, 3, 2, 1, block)
                tile(2, 2, 1, 2, block)
                tile(3, 2, 1, 2, block)
                rect(6f + 2 * c, 14f + 3 * c, c - 1.6f, c - 1.6f, 3f, blue)
                for (y in 4..6) for (x in 0..3) tile(x, y, 1, 1, if (y == 4 && x == 1) blue else block)
            } else {
                for (i in 0..6) {
                    font.color = (if (i == 3) blue else Color(0xFF92939C)).toArgb()
                    drawContext.canvas.nativeCanvas.drawText(('A' + i).toString(), 51f, 28.7f + i * 9f, font)
                }
                for (row in 0..1) for (col in 0..2) {
                    rect(8f + col * 13f, 49.5f + row * 16, 9f, 9f, 2.5f,
                        if (col == 2 && row == 0) blue else block)
                    rect(9f + col * 13f, 60f + row * 16, 7f, 1.4f, .7f, rim)
                }
            }
        }
    }
}

/** The phone of the scene drawings with its page pulled down as far as the setting says. */
@Composable
internal fun HoverPreview(mode: OneHandedConfig, drop: Int) {
    val dark = LocalIsDarkTheme.current
    val colors = LocalHyperGoColors.current
    val rim = if (dark) Color(0xFF424246) else Color(0xFFDCDCE0)
    val paper = if (dark) Color(0xFF212125) else Color(0xFFFAFAFC)
    val block = if (dark) Color(0xFF58585E) else Color(0xFFE1E1E6)
    val low by animateFloatAsState(drop / 100f, label = "drop")
    Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(116.dp, 236.dp).clearAndSetSemantics {}) {
            val unit = size.width / 58f
            val tall = size.height / unit
            fun rect(x: Float, y: Float, w: Float, h: Float, r: Float, color: Color) =
                drawRoundRect(color, Offset(x * unit, y * unit), Size(w * unit, h * unit), CornerRadius(r * unit))
            rect(0f, 0f, 58f, tall, 7f, rim)
            val screen = Path().apply { addRoundRect(RoundRect(Rect(1.5f * unit, 1.5f * unit, size.width - 1.5f * unit, size.height - 1.5f * unit), CornerRadius(5.5f * unit))) }
            clipPath(screen) {
                if (mode.background == OneHandedConfig.BACKGROUND_WALLPAPER) drawRect(Brush.linearGradient(
                    listOf(Color(0xFF5B86C9), Color(0xFF7C8FD6), Color(0xFF4AA3B5)), Offset.Zero, Offset(size.width, size.height)))
                else drawRect(Color(mode.backgroundColor or 0xFF000000.toInt()))
                val y = low * tall
                rect(1.5f, 1.5f + y, 55f, tall, 5.5f, paper)
                rect(6f, 9f + y, 46f, 17f, 2.5f, block)
                for (i in 0..3) rect(6f + i * 12.2f, 31f + y, 9.4f, 9.4f, 2.5f, block)
                for (i in 0..4) {
                    rect(6f, 47f + i * 13f + y, 26f, 2.6f, 1.3f, block)
                    rect(6f, 52f + i * 13f + y, 15f, 2.6f, 1.3f, block)
                    rect(39f, 46f + i * 13f + y, 13f, 9f, 2f, block)
                }
                // The bar stays where the finger pulls it.
                rect(21f, tall - 5.5f, 16f, 1.2f, .6f, colors.accent)
            }
        }
    }
}
