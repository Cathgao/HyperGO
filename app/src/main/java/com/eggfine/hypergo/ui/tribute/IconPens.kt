package com.eggfine.hypergo.ui.tribute

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform

/** What the signs of [SystemIcons] are drawn with, in a box of 100 by 100. */
internal object IconPens {
    val WHITE = Color.White

    fun DrawScope.box(x: Float, y: Float, w: Float, h: Float, c: Color, r: Float = 0f) = drawRoundRect(c, Offset(x, y), Size(w, h), CornerRadius(r))
    fun DrawScope.box(x: Float, y: Float, w: Float, h: Float, b: Brush, r: Float = 0f) = drawRoundRect(b, Offset(x, y), Size(w, h), CornerRadius(r))
    fun DrawScope.disc(x: Float, y: Float, r: Float, c: Color) = drawCircle(c, r, Offset(x, y))
    fun DrawScope.disc(x: Float, y: Float, r: Float, b: Brush) = drawCircle(b, r, Offset(x, y))
    fun DrawScope.ring(x: Float, y: Float, r: Float, c: Color, w: Float) = drawCircle(c, r, Offset(x, y), style = Stroke(w))
    fun DrawScope.line(x1: Float, y1: Float, x2: Float, y2: Float, c: Color, w: Float, cap: StrokeCap = StrokeCap.Butt) = drawLine(c, Offset(x1, y1), Offset(x2, y2), w, cap)
    fun DrawScope.plus(x: Float, y: Float, r: Float, c: Color, w: Float) { line(x - r, y, x + r, y, c, w); line(x, y - r, x, y + r, c, w) }
    fun DrawScope.shape(c: Color, vararg p: Float) = drawPath(Path().apply { moveTo(p[0], p[1]); for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1]); close() }, c)
    fun down(a: Color, b: Color) = Brush.verticalGradient(listOf(a, b), 0f, 100f)
    fun across(a: Color, b: Color) = Brush.linearGradient(listOf(a, b), Offset.Zero, Offset(100f, 100f))

    fun bubble(x: Float, y: Float, w: Float, h: Float, tail: Float, r: Float = 0f): Path = Path().apply {
        addRoundRect(RoundRect(Rect(x, y, x + w, y + h), CornerRadius(r)))
        moveTo(x + w * .18f, y + h - 1f); lineTo(x + w * .18f, y + h + tail); lineTo(x + w * .18f + tail * 1.2f, y + h - 1f); close()
    }

    fun DrawScope.umbrella(c: Color) = withTransform({ rotate(-28f, Offset(50f, 50f)) }) {
        drawPath(Path().apply { moveTo(24f, 48f); cubicTo(24f, 16f, 76f, 16f, 76f, 48f); close() }, c)
        drawPath(Path().apply { moveTo(50f, 46f); lineTo(50f, 70f); cubicTo(50f, 79f, 62f, 79f, 62f, 70f) }, c, style = Stroke(5.4f, cap = StrokeCap.Round))
    }
}
