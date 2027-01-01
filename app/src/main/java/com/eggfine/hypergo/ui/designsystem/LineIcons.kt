package com.eggfine.hypergo.ui.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** What Miuix has only filled or not at all, drawn with the lines of its other symbols. */
internal object LineIcons {
    /** An arrow back around a clock, like the one of Material. The plain arrow back is read as undo. */
    val Restore: ImageVector by lazy {
        lines("Restore", "M4.2 12.4A8.6 8.6 0 1 1 6.9 18.2", "M1.6 9.8L4.2 12.6L7 9.8", "M12.8 7.4V12.3L16 14.1")
    }

    val Compass: ImageVector by lazy { lines("Compass", circle(12f, 12f, 9.2f), "M16 8L13.7 13.7L8 16L10.3 10.3Z") }

    val Tap: ImageVector by lazy {
        lines(
            "Tap",
            "M9.2 14.6V7.1A1.6 1.6 0 0 1 12.4 7.1V11.8L17 12.8C18.3 13.1 19.1 14.3 18.9 15.6L18.3 19.1C18.1 20.4 17.1 21.3 15.8 21.3H12.1" +
                "C11.2 21.3 10.4 20.9 9.8 20.2L5.9 15.6C5.4 15 5.5 14.1 6.1 13.6C6.7 13.1 7.5 13.2 8 13.7L9.2 14.9",
            "M6.9 9.6A4.6 4.6 0 1 1 14.7 9.6"
        )
    }

    val Car: ImageVector by lazy {
        lines(
            "Car",
            "M4.5 11.6L6 7.1C6.3 6.2 7.1 5.6 8 5.6H16C16.9 5.6 17.7 6.2 18 7.1L19.5 11.6",
            "M4.8 11.6H19.2A2 2 0 0 1 21.2 13.6V17.4H2.8V13.6A2 2 0 0 1 4.8 11.6Z",
            "M5.3 17.6V19.2M18.7 17.6V19.2M6.3 14.6H7.9M16.1 14.6H17.7"
        )
    }

    val RearScreen: ImageVector by lazy { lines("RearScreen", *rearScreen) }

    val Key: ImageVector by lazy { lines("Key", circle(12f, 7.2f, 4.4f), "M12 11.6V21.2M12 16.8H14.8M12 20.4H14.8") }

    val Sim: ImageVector by lazy {
        lines(
            "Sim",
            "M7.9 2.8H13.2L18.7 8.3V18.8A2.4 2.4 0 0 1 16.3 21.2H7.9A2.4 2.4 0 0 1 5.5 18.8V5.2A2.4 2.4 0 0 1 7.9 2.8Z",
            box(8.7f, 11.6f, 15.5f, 17.6f, 1.4f), "M8.7 14.6H15.5"
        )
    }

    val Keyboard: ImageVector by lazy {
        lines("Keyboard", box(2.6f, 5.4f, 21.4f, 18.6f, 2.8f), "M6.5 9.4H6.6M10.1 9.4H10.2M13.8 9.4H13.9M17.4 9.4H17.5M6.5 12.4H6.6M10.1 12.4H10.2M13.8 12.4H13.9M17.4 12.4H17.5M8.6 15.4H15.4")
    }

    val Rocket: ImageVector by lazy {
        lines(
            "Rocket",
            "M12 2.6C15 4.9 16.4 8.1 16.4 11.6V16.2H7.6V11.6C7.6 8.1 9 4.9 12 2.6Z", circle(12f, 10f, 1.7f),
            "M7.6 12L4.8 14.8V18.4L7.6 16.8M16.4 12L19.2 14.8V18.4L16.4 16.8M12 18.8V21.2"
        )
    }

    val Megaphone: ImageVector by lazy {
        lines(
            "Megaphone",
            "M4.8 8.6H8.6L16.2 4.6C16.7 4.3 17.2 4.7 17.2 5.2V17.2C17.2 17.7 16.7 18.1 16.2 17.8L8.6 13.8H4.8A1.8 1.8 0 0 1 3 12V10.4A1.8 1.8 0 0 1 4.8 8.6Z",
            "M7 13.8L8.2 19.2C8.3 19.6 8.7 19.9 9.1 19.9H10.9L9.9 14.6M20.6 9.2V13.2"
        )
    }

    /** An arrow back above the bar that is pressed for it. */
    val MBack: ImageVector by lazy { lines("MBack", *mBack) }

    /** What is pulled down to be in reach of the thumb. */
    val LoweredScreen: ImageVector by lazy {
        lines("LoweredScreen", "M4.6 21.2V13.4A2.6 2.6 0 0 1 7.2 10.8H16.8A2.6 2.6 0 0 1 19.4 13.4V21.2", "M12 2.6V7M9.2 4.6L12 7.4L14.8 4.6")
    }

    /** One in front of the edges of two others. */
    val Notifications: ImageVector by lazy {
        lines("Notifications", box(2.8f, 3.6f, 21.2f, 13.6f, 2.8f), circle(7.3f, 8.6f, 1.5f), "M11.8 7.2H17.4M11.8 10.1H15", "M5.4 17H18.6M8.2 20.4H15.8")
    }

    /** Two round switches next to a slider. */
    val ControlTiles: ImageVector by lazy {
        lines("ControlTiles", circle(7.2f, 7.4f, 3.7f), circle(7.2f, 16.6f, 3.7f), box(14f, 3.7f, 20.6f, 20.3f, 3.3f), "M14 12.4H20.6")
    }

    val Pulse: ImageVector by lazy { lines("Pulse", "M2.8 12.4H7L10 5L14 19.2L16.8 12.4H21.2") }

    val TwoSignals: ImageVector by lazy { lines("TwoSignals", *twoSignals) }

    /** A window and the corner that changes its size. */
    val ResizableWindow: ImageVector by lazy { lines("ResizableWindow", *resizableWindow) }

    val Wifi: ImageVector by lazy {
        lines("Wifi", "M2.8 9.6A13 13 0 0 1 21.2 9.6M6 13.1A8.5 8.5 0 0 1 18 13.1M9.1 16.4A4.1 4.1 0 0 1 14.9 16.4M12 19.5H12.1")
    }

    /** With the wider lines of the Material icons, for what those do not have. */
    object Wide {
        val RearScreen: ImageVector by lazy { lines("Wide.RearScreen", *rearScreen, width = 2f) }
        val MBack: ImageVector by lazy { lines("Wide.MBack", *mBack, width = 2f) }
        val TwoSignals: ImageVector by lazy { lines("Wide.TwoSignals", *twoSignals, width = 2f) }
        val ResizableWindow: ImageVector by lazy { lines("Wide.ResizableWindow", *resizableWindow, width = 2f) }
    }

    private val rearScreen = arrayOf(box(5.6f, 2.8f, 18.4f, 21.2f, 2.6f), box(8.4f, 5.6f, 15.6f, 10.6f, 1.4f))
    private val mBack = arrayOf("M10.4 3.4L6.8 7L10.4 10.6M7 7H17.2", box(3.4f, 14f, 20.6f, 20.4f, 3.2f))
    private val resizableWindow = arrayOf(box(3.4f, 3f, 16f, 16.8f, 2.6f), "M20.4 14V17.4A3.6 3.6 0 0 1 16.8 21H12.6")
    private val twoSignals = arrayOf("M4.8 10.4V9.2M9.6 10.4V7.4M14.4 10.4V5.4M19.2 10.4V3.2", "M4.8 20.8V19.6M9.6 20.8V17.8M14.4 20.8V15.8M19.2 20.8V13.6")

    private fun circle(x: Float, y: Float, r: Float) = "M${x - r} ${y}A$r $r 0 1 1 ${x + r} ${y}A$r $r 0 1 1 ${x - r} ${y}Z"

    private fun box(left: Float, top: Float, right: Float, bottom: Float, r: Float) =
        "M${left + r} ${top}H${right - r}A$r $r 0 0 1 $right ${top + r}V${bottom - r}A$r $r 0 0 1 ${right - r} ${bottom}" +
            "H${left + r}A$r $r 0 0 1 $left ${bottom - r}V${top + r}A$r $r 0 0 1 ${left + r} ${top}Z"

    private fun lines(name: String, vararg paths: String, width: Float = 1.6f): ImageVector =
        ImageVector.Builder("LineIcons.$name", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
            for (path in paths) addPath(
                addPathNodes(path), stroke = SolidColor(Color.Black), strokeLineWidth = width, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round
            )
        }.build()
}
