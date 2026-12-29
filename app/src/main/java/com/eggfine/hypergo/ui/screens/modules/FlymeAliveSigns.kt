package com.eggfine.hypergo.ui.screens.modules

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

// Signs, drawn on 24 by 24

private fun DrawScope.pen() = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)

internal fun DrawScope.undoSign(ink: Color) {
    val s = size.width / 24
    drawPath(Path().apply {
        moveTo(8 * s, 4 * s); lineTo(4 * s, 8 * s); lineTo(8 * s, 12 * s)
        moveTo(4 * s, 8 * s); lineTo(14.5f * s, 8 * s)
        cubicTo(18 * s, 8 * s, 20.5f * s, 10.5f * s, 20.5f * s, 14 * s)
        cubicTo(20.5f * s, 17.5f * s, 18 * s, 20 * s, 14.5f * s, 20 * s)
        lineTo(8 * s, 20 * s)
    }, ink, style = pen())
}

internal fun DrawScope.sunSign(ink: Color) {
    val s = size.width / 24
    drawCircle(ink, 4.2f * s, style = pen())
    for (i in 0 until 8) {
        val a = i * Math.PI.toFloat() / 4
        val way = Offset(kotlin.math.cos(a), kotlin.math.sin(a))
        drawLine(ink, center + way * (7.8f * s), center + way * (10 * s), 1.8.dp.toPx(), StrokeCap.Round)
    }
}

internal fun DrawScope.moonSign(ink: Color) {
    val s = size.width / 24
    drawPath(Path().apply {
        moveTo(20 * s, 14 * s)
        cubicTo(18.8f * s, 18 * s, 15.6f * s, 20.5f * s, 11.8f * s, 20.5f * s)
        cubicTo(7 * s, 20.5f * s, 3.5f * s, 17 * s, 3.5f * s, 12.2f * s)
        cubicTo(3.5f * s, 8.4f * s, 6 * s, 5.2f * s, 10 * s, 4 * s)
        cubicTo(8 * s, 9.5f * s, 13.5f * s, 16.5f * s, 20 * s, 14 * s)
        close()
    }, ink, style = pen())
}

/** A die. */
internal fun DrawScope.shuffleSign(ink: Color) {
    val s = size.width / 24
    drawRoundRect(ink, Offset(4 * s, 4 * s), Size(16 * s, 16 * s), CornerRadius(4 * s), style = pen())
    for ((x, y) in listOf(8.5f to 8.5f, 15.5f to 8.5f, 12f to 12f, 8.5f to 15.5f, 15.5f to 15.5f)) drawCircle(ink, 1.3f * s, Offset(x * s, y * s))
}

/** Three sliders. */
internal fun DrawScope.tuneSign(ink: Color) {
    val s = size.width / 24
    for ((y, x) in listOf(6f to 15f, 12f to 8f, 18f to 13f)) {
        drawLine(ink, Offset(3.5f * s, y * s), Offset((x - 2.4f) * s, y * s), 1.8.dp.toPx(), StrokeCap.Round)
        drawLine(ink, Offset((x + 2.4f) * s, y * s), Offset(20.5f * s, y * s), 1.8.dp.toPx(), StrokeCap.Round)
        drawCircle(ink, 2.4f * s, Offset(x * s, y * s), style = pen())
    }
}

internal fun DrawScope.photoSign(ink: Color) {
    val s = size.width / 24
    drawRoundRect(ink, Offset(3.5f * s, 5 * s), Size(17 * s, 14 * s), CornerRadius(3.5f * s), style = pen())
    drawCircle(ink, 1.5f * s, Offset(8.5f * s, 9.8f * s))
    drawPath(Path().apply { moveTo(6 * s, 17 * s); lineTo(11.5f * s, 12.5f * s); lineTo(14 * s, 14.8f * s); lineTo(16 * s, 13 * s); lineTo(19 * s, 15.8f * s) }, ink, style = pen())
}
