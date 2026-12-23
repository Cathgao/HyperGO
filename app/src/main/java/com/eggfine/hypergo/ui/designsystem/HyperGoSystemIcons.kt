package com.eggfine.hypergo.ui.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.unit.dp

/**
 * Unified 24dp HyperOS linear icon set crafted with a consistent `1.9f` round stroke
 * (`StrokeCap.Round`, `StrokeJoin.Round`, zero solid fill blocks) so every entry row
 * shares identical optical weight and crisp semantic clarity.
 */
object HyperGoSystemIcons {

    private const val STROKE_WIDTH = 1.9f
    private val StrokeBrush = SolidColor(Color.White)

    private inline fun strokeIcon(
        name: String,
        block: PathBuilder.() -> Unit
    ): ImageVector {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).addPath(
            pathData = PathBuilder().apply(block).nodes,
            pathFillType = PathFillType.NonZero,
            name = name,
            fill = null,
            stroke = StrokeBrush,
            strokeAlpha = 1f,
            strokeLineWidth = STROKE_WIDTH,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            strokeLineMiter = 4f
        ).build()
    }

    private fun PathBuilder.addCirclePath(cx: Float, cy: Float, r: Float) {
        moveTo(cx, cy - r)
        arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, cx, cy + r)
        arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, cx, cy - r)
        close()
    }

    private fun PathBuilder.addRoundedRectPath(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        radius: Float
    ) {
        val r = radius.coerceAtMost(minOf(right - left, bottom - top) * 0.5f)
        moveTo(left + r, top)
        lineTo(right - r, top)
        arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, right, top + r)
        lineTo(right, bottom - r)
        arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, right - r, bottom)
        lineTo(left + r, bottom)
        arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, left, bottom - r)
        lineTo(left, top + r)
        arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, left + r, top)
        close()
    }

    private fun PathBuilder.addShieldOutline() {
        moveTo(12f, 3.3f)
        lineTo(19.2f, 6.2f)
        lineTo(19.2f, 11.4f)
        curveTo(19.2f, 16.1f, 16.0f, 19.3f, 12f, 20.8f)
        curveTo(8.0f, 19.3f, 4.8f, 16.1f, 4.8f, 11.4f)
        lineTo(4.8f, 6.2f)
        close()
    }

    /** Circular dial + hour/minute hands */
    val Clock: ImageVector by lazy {
        strokeIcon("HyperGoClock") {
            addCirclePath(12f, 12f, 8.5f)
            moveTo(12f, 7.4f)
            lineTo(12f, 12f)
            lineTo(15.2f, 14.0f)
        }
    }

    /** Base station emitter + symmetric dual radio wave arcs + mast */
    val Cellular5G: ImageVector by lazy {
        strokeIcon("HyperGoCellular5G") {
            addCirclePath(12f, 10.2f, 1.4f)
            // Inner wave arcs
            moveTo(8.9f, 7.1f)
            arcTo(4.4f, 4.4f, 0f, isMoreThanHalf = false, isPositiveArc = false, 8.9f, 13.3f)
            moveTo(15.1f, 7.1f)
            arcTo(4.4f, 4.4f, 0f, isMoreThanHalf = false, isPositiveArc = true, 15.1f, 13.3f)
            // Outer wave arcs
            moveTo(6.3f, 4.6f)
            arcTo(7.9f, 7.9f, 0f, isMoreThanHalf = false, isPositiveArc = false, 6.3f, 15.8f)
            moveTo(17.7f, 4.6f)
            arcTo(7.9f, 7.9f, 0f, isMoreThanHalf = false, isPositiveArc = true, 17.7f, 15.8f)
            // Base mast
            moveTo(12f, 11.8f)
            lineTo(9.4f, 20.0f)
            moveTo(12f, 11.8f)
            lineTo(14.6f, 20.0f)
            moveTo(10.3f, 17.2f)
            lineTo(13.7f, 17.2f)
        }
    }

    /** Concentric Wi-Fi arcs + focal base point */
    val Wifi: ImageVector by lazy {
        strokeIcon("HyperGoWifi") {
            moveTo(3.2f, 9.8f)
            arcTo(12.4f, 12.4f, 0f, isMoreThanHalf = false, isPositiveArc = true, 20.8f, 9.8f)
            moveTo(6.3f, 13.0f)
            arcTo(8.1f, 8.1f, 0f, isMoreThanHalf = false, isPositiveArc = true, 17.7f, 13.0f)
            moveTo(9.3f, 16.0f)
            arcTo(3.8f, 3.8f, 0f, isMoreThanHalf = false, isPositiveArc = true, 14.7f, 16.0f)
            addCirclePath(12f, 18.9f, 0.7f)
        }
    }

    /** Horizontal rounded battery body + positive ear + lightning bolt */
    val Battery: ImageVector by lazy {
        strokeIcon("HyperGoBattery") {
            addRoundedRectPath(2.8f, 6.6f, 19.0f, 17.4f, 2.8f)
            moveTo(21.4f, 10.2f)
            lineTo(21.4f, 13.8f)
            moveTo(11.7f, 9.0f)
            lineTo(9.5f, 12.0f)
            lineTo(12.3f, 12.0f)
            lineTo(10.1f, 15.0f)
        }
    }

    /** Speedometer gauge arc + top-right needle */
    val NetSpeed: ImageVector by lazy {
        strokeIcon("HyperGoNetSpeed") {
            moveTo(4.6f, 17.2f)
            arcTo(8.5f, 8.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 19.4f, 17.2f)
            addCirclePath(12f, 14.4f, 1.4f)
            moveTo(13.0f, 13.4f)
            lineTo(16.6f, 9.4f)
        }
    }

    /** Dual horizontal tracks with offset hollow tuning rings */
    val IconTuner: ImageVector by lazy {
        strokeIcon("HyperGoIconTuner") {
            moveTo(4.0f, 8.5f)
            lineTo(12.2f, 8.5f)
            addCirclePath(14.8f, 8.5f, 2.5f)
            moveTo(17.4f, 8.5f)
            lineTo(20.0f, 8.5f)

            moveTo(4.0f, 15.5f)
            lineTo(6.6f, 15.5f)
            addCirclePath(9.2f, 15.5f, 2.5f)
            moveTo(11.8f, 15.5f)
            lineTo(20.0f, 15.5f)
        }
    }

    /** 整行大小与位置 — Status bar strip with up / down arrows */
    val StatusBarRow: ImageVector by lazy {
        strokeIcon("HyperGoStatusBarRow") {
            moveTo(3.5f, 10.0f)
            lineTo(20.5f, 10.0f)
            lineTo(20.5f, 14.0f)
            lineTo(3.5f, 14.0f)
            close()
            moveTo(12.0f, 7.5f)
            lineTo(12.0f, 3.5f)
            moveTo(9.8f, 5.6f)
            lineTo(12.0f, 3.5f)
            lineTo(14.2f, 5.6f)
            moveTo(12.0f, 16.5f)
            lineTo(12.0f, 20.5f)
            moveTo(9.8f, 18.4f)
            lineTo(12.0f, 20.5f)
            lineTo(14.2f, 18.4f)
        }
    }

    /** Wide Super Island capsule + top-right sparkle */
    val DynamicIsland: ImageVector by lazy {
        strokeIcon("HyperGoDynamicIsland") {
            addRoundedRectPath(3.2f, 8.6f, 17.8f, 15.4f, 3.4f)
            addCirclePath(7.2f, 12.0f, 1.0f)
            moveTo(11.0f, 12.0f)
            lineTo(14.4f, 12.0f)
            // Sparkle cross at top-right
            moveTo(19.4f, 4.2f)
            lineTo(19.4f, 7.2f)
            moveTo(17.9f, 5.7f)
            lineTo(20.9f, 5.7f)
        }
    }

    /** Rounded package box + downward install arrow */
    val PackageInstaller: ImageVector by lazy {
        strokeIcon("HyperGoPackageInstaller") {
            addRoundedRectPath(3.8f, 3.8f, 20.2f, 20.2f, 4.0f)
            moveTo(12.0f, 7.6f)
            lineTo(12.0f, 14.2f)
            moveTo(9.3f, 11.7f)
            lineTo(12.0f, 14.4f)
            lineTo(14.7f, 11.7f)
            moveTo(8.6f, 16.8f)
            lineTo(15.4f, 16.8f)
        }
    }

    /** Rounded shopping tote bag + top handle + smile arc */
    val AppMarket: ImageVector by lazy {
        strokeIcon("HyperGoAppMarket") {
            addRoundedRectPath(4.5f, 7.6f, 19.5f, 20.2f, 3.2f)
            moveTo(9.0f, 7.6f)
            arcTo(3.0f, 3.2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 15.0f, 7.6f)
            moveTo(9.3f, 12.0f)
            quadTo(12.0f, 15.0f, 14.7f, 12.0f)
        }
    }

    /** Outer circle + upward upgrade arrow */
    val SystemUpdate: ImageVector by lazy {
        strokeIcon("HyperGoSystemUpdate") {
            addCirclePath(12f, 12f, 8.5f)
            moveTo(12.0f, 16.0f)
            lineTo(12.0f, 8.2f)
            moveTo(8.9f, 11.2f)
            lineTo(12.0f, 8.0f)
            lineTo(15.1f, 11.2f)
        }
    }

    /** Streamlined shield + interception exclamation */
    val AntiFraudShield: ImageVector by lazy {
        strokeIcon("HyperGoAntiFraudShield") {
            addShieldOutline()
            moveTo(12.0f, 8.4f)
            lineTo(12.0f, 12.8f)
            moveTo(12.0f, 15.8f)
            lineTo(12.01f, 15.8f)
        }
    }

    /** Streamlined shield + crisp checkmark */
    val SecurityCenter: ImageVector by lazy {
        strokeIcon("HyperGoSecurityCenter") {
            addShieldOutline()
            moveTo(9.0f, 12.1f)
            lineTo(11.2f, 14.3f)
            lineTo(15.2f, 10.0f)
        }
    }

    /** Square CPU/kernel chip + inner die + 8 side pins */
    val CorePatch: ImageVector by lazy {
        strokeIcon("HyperGoCorePatch") {
            addRoundedRectPath(6.6f, 6.6f, 17.4f, 17.4f, 2.2f)
            addRoundedRectPath(9.8f, 9.8f, 14.2f, 14.2f, 0.8f)
            // Top & bottom pins
            moveTo(9.6f, 3.6f)
            lineTo(9.6f, 6.6f)
            moveTo(14.4f, 3.6f)
            lineTo(14.4f, 6.6f)
            moveTo(9.6f, 17.4f)
            lineTo(9.6f, 20.4f)
            moveTo(14.4f, 17.4f)
            lineTo(14.4f, 20.4f)
            // Left & right pins
            moveTo(3.6f, 9.6f)
            lineTo(6.6f, 9.6f)
            moveTo(3.6f, 14.4f)
            lineTo(6.6f, 14.4f)
            moveTo(17.4f, 9.6f)
            lineTo(20.4f, 9.6f)
            moveTo(17.4f, 14.4f)
            lineTo(20.4f, 14.4f)
        }
    }

    /** Rounded screen frame + viewport corner brackets */
    val DisplaySecurity: ImageVector by lazy {
        strokeIcon("HyperGoDisplaySecurity") {
            addRoundedRectPath(3.4f, 5.0f, 20.6f, 19.0f, 3.0f)
            moveTo(7.2f, 11.2f)
            lineTo(7.2f, 8.4f)
            lineTo(10.0f, 8.4f)
            moveTo(16.8f, 12.8f)
            lineTo(16.8f, 15.6f)
            lineTo(14.0f, 15.6f)
        }
    }

    /** Thermometer bulb + stem + scale ticks */
    val ThermalPerf: ImageVector by lazy {
        strokeIcon("HyperGoThermalPerf") {
            moveTo(9.2f, 13.6f)
            lineTo(9.2f, 6.2f)
            arcTo(2.0f, 2.0f, 0f, isMoreThanHalf = false, isPositiveArc = true, 13.2f, 6.2f)
            lineTo(13.2f, 13.6f)
            arcTo(3.6f, 3.6f, 0f, isMoreThanHalf = true, isPositiveArc = true, 9.2f, 13.6f)

            moveTo(11.2f, 9.4f)
            lineTo(11.2f, 16.4f)

            moveTo(16.2f, 7.2f)
            lineTo(18.8f, 7.2f)
            moveTo(16.2f, 10.4f)
            lineTo(18.0f, 10.4f)
        }
    }

    /** Bottom gesture bar pill + upward swipe arrow */
    val GestureNav: ImageVector by lazy {
        strokeIcon("HyperGoGestureNav") {
            moveTo(6.4f, 19.2f)
            lineTo(17.6f, 19.2f)
            moveTo(12.0f, 15.4f)
            lineTo(12.0f, 5.4f)
            moveTo(8.6f, 8.8f)
            lineTo(12.0f, 5.4f)
            lineTo(15.4f, 8.8f)
        }
    }

    /** Smooth rounded HyperOS hexagon nut + center aperture */
    val SettingsGear: ImageVector by lazy {
        strokeIcon("HyperGoSettingsGear") {
            moveTo(10.6f, 3.9f)
            quadTo(12.0f, 3.1f, 13.4f, 3.9f)
            lineTo(18.5f, 6.8f)
            quadTo(19.9f, 7.6f, 19.9f, 9.3f)
            lineTo(19.9f, 14.7f)
            quadTo(19.9f, 16.4f, 18.5f, 17.2f)
            lineTo(13.4f, 20.1f)
            quadTo(12.0f, 20.9f, 10.6f, 20.1f)
            lineTo(5.5f, 17.2f)
            quadTo(4.1f, 16.4f, 4.1f, 14.7f)
            lineTo(4.1f, 9.3f)
            quadTo(4.1f, 7.6f, 5.5f, 6.8f)
            close()
            addCirclePath(12f, 12f, 3.0f)
        }
    }

    /** Rounded folder outline + inner crease */
    val FileStorage: ImageVector by lazy {
        strokeIcon("HyperGoFileStorage") {
            moveTo(3.5f, 8.0f)
            arcTo(2.4f, 2.4f, 0f, isMoreThanHalf = false, isPositiveArc = true, 5.9f, 5.6f)
            lineTo(9.4f, 5.6f)
            lineTo(11.4f, 8.0f)
            lineTo(18.1f, 8.0f)
            arcTo(2.4f, 2.4f, 0f, isMoreThanHalf = false, isPositiveArc = true, 20.5f, 10.4f)
            lineTo(20.5f, 16.8f)
            arcTo(2.4f, 2.4f, 0f, isMoreThanHalf = false, isPositiveArc = true, 18.1f, 19.2f)
            lineTo(5.9f, 19.2f)
            arcTo(2.4f, 2.4f, 0f, isMoreThanHalf = false, isPositiveArc = true, 3.5f, 16.8f)
            close()
            moveTo(3.8f, 11.4f)
            lineTo(20.2f, 11.4f)
        }
    }

    /** Rounded terminal window + `>_` prompt */
    val DiagnosticsTerminal: ImageVector by lazy {
        strokeIcon("HyperGoDiagnosticsTerminal") {
            addRoundedRectPath(3.2f, 4.8f, 20.8f, 19.2f, 3.0f)
            moveTo(7.6f, 9.6f)
            lineTo(10.6f, 12.0f)
            lineTo(7.6f, 14.4f)
            moveTo(12.2f, 14.4f)
            lineTo(16.2f, 14.4f)
        }
    }

    /** Globe outline + meridian arcs + equator */
    val BrowserGlobe: ImageVector by lazy {
        strokeIcon("HyperGoBrowserGlobe") {
            addCirclePath(12f, 12f, 8.5f)
            moveTo(12.0f, 3.5f)
            arcTo(3.9f, 8.5f, 0f, isMoreThanHalf = false, isPositiveArc = false, 12.0f, 20.5f)
            arcTo(3.9f, 8.5f, 0f, isMoreThanHalf = false, isPositiveArc = false, 12.0f, 3.5f)
            moveTo(3.7f, 12.0f)
            lineTo(20.3f, 12.0f)
        }
    }

    /** Artist palette contour + 3 hollow pigment rings */
    val ThemePalette: ImageVector by lazy {
        strokeIcon("HyperGoThemePalette") {
            moveTo(12.0f, 3.5f)
            arcTo(8.5f, 8.5f, 0f, isMoreThanHalf = true, isPositiveArc = false, 12.6f, 20.5f)
            quadTo(15.2f, 20.5f, 15.2f, 18.0f)
            quadTo(15.2f, 15.8f, 17.6f, 15.8f)
            quadTo(20.5f, 15.8f, 20.5f, 12.2f)
            arcTo(8.5f, 8.5f, 0f, isMoreThanHalf = false, isPositiveArc = false, 12.0f, 3.5f)
            close()
            addCirclePath(8.2f, 10.2f, 0.9f)
            addCirclePath(11.6f, 7.6f, 0.9f)
            addCirclePath(15.6f, 9.6f, 0.9f)
        }
    }

    /** Smooth handset silhouette + dual call signal arcs */
    val PhoneCall: ImageVector by lazy {
        strokeIcon("HyperGoPhoneCall") {
            moveTo(6.4f, 4.6f)
            lineTo(9.1f, 4.6f)
            lineTo(10.5f, 8.2f)
            lineTo(8.6f, 9.9f)
            arcTo(10.8f, 10.8f, 0f, isMoreThanHalf = false, isPositiveArc = false, 14.1f, 15.4f)
            lineTo(15.8f, 13.5f)
            lineTo(19.4f, 14.9f)
            lineTo(19.4f, 17.6f)
            arcTo(2.2f, 2.2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 17.0f, 19.8f)
            arcTo(13.2f, 13.2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 4.2f, 7.0f)
            arcTo(2.2f, 2.2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 6.4f, 4.6f)
            close()
            // Top-right signal arcs
            moveTo(14.4f, 6.6f)
            arcTo(3.2f, 3.2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 17.4f, 9.6f)
            moveTo(14.4f, 3.8f)
            arcTo(6.0f, 6.0f, 0f, isMoreThanHalf = false, isPositiveArc = true, 20.2f, 9.6f)
        }
    }

    /** Phone rear shell + upper sub-screen window + lens & live ticker */
    val SubScreenRear: ImageVector by lazy {
        strokeIcon("HyperGoSubScreenRear") {
            addRoundedRectPath(5.0f, 2.8f, 19.0f, 21.2f, 3.0f)
            addRoundedRectPath(7.3f, 5.2f, 16.7f, 11.4f, 1.8f)
            addCirclePath(9.7f, 8.3f, 1.0f)
            moveTo(12.3f, 8.3f)
            lineTo(14.7f, 8.3f)
            moveTo(9.8f, 17.6f)
            lineTo(14.2f, 17.6f)
        }
    }

    /** 4-point HyperAI star + companion sparkle */
    val SparkleAi: ImageVector by lazy {
        strokeIcon("HyperGoSparkleAi") {
            moveTo(11.2f, 3.4f)
            quadTo(11.6f, 11.4f, 19.6f, 11.8f)
            quadTo(11.6f, 12.2f, 11.2f, 20.2f)
            quadTo(10.8f, 12.2f, 2.8f, 11.8f)
            quadTo(10.8f, 11.4f, 11.2f, 3.4f)
            close()
            moveTo(18.4f, 3.8f)
            lineTo(18.4f, 7.2f)
            moveTo(16.7f, 5.5f)
            lineTo(20.1f, 5.5f)
        }
    }

    /** Toolbox / IME keyboard frame + top handle + spacebar */
    val ToolboxIme: ImageVector by lazy {
        strokeIcon("HyperGoToolboxIme") {
            addRoundedRectPath(3.4f, 6.6f, 20.6f, 19.4f, 2.8f)
            moveTo(9.0f, 6.6f)
            lineTo(9.0f, 4.8f)
            arcTo(1.4f, 1.4f, 0f, isMoreThanHalf = false, isPositiveArc = true, 10.4f, 3.4f)
            lineTo(13.6f, 3.4f)
            arcTo(1.4f, 1.4f, 0f, isMoreThanHalf = false, isPositiveArc = true, 15.0f, 4.8f)
            lineTo(15.0f, 6.6f)
            moveTo(7.0f, 11.2f)
            lineTo(8.6f, 11.2f)
            moveTo(11.2f, 11.2f)
            lineTo(12.8f, 11.2f)
            moveTo(15.4f, 11.2f)
            lineTo(17.0f, 11.2f)
            moveTo(8.0f, 15.4f)
            lineTo(16.0f, 15.4f)
        }
    }

    /** Dual horizontal control tracks + hollow thumb rings */
    val NotifControl: ImageVector by lazy {
        strokeIcon("HyperGoNotifControl") {
            moveTo(4.0f, 8.2f)
            lineTo(11.6f, 8.2f)
            addCirclePath(14.2f, 8.2f, 2.4f)
            moveTo(16.8f, 8.2f)
            lineTo(20.0f, 8.2f)

            moveTo(4.0f, 15.8f)
            lineTo(7.2f, 15.8f)
            addCirclePath(9.8f, 15.8f, 2.4f)
            moveTo(12.4f, 15.8f)
            lineTo(20.0f, 15.8f)
        }
    }

    /** Classic Bluetooth rune + acoustic wave arc */
    val BluetoothAudio: ImageVector by lazy {
        strokeIcon("HyperGoBluetoothAudio") {
            moveTo(6.8f, 7.8f)
            lineTo(14.8f, 15.8f)
            lineTo(10.8f, 19.8f)
            lineTo(10.8f, 4.2f)
            lineTo(14.8f, 8.2f)
            lineTo(6.8f, 16.2f)
            moveTo(17.4f, 8.8f)
            arcTo(4.6f, 4.6f, 0f, isMoreThanHalf = false, isPositiveArc = true, 17.4f, 15.2f)
        }
    }

    /** Steering wheel outer rim + center hub + 3 spokes */
    val CarWithWheel: ImageVector by lazy {
        strokeIcon("HyperGoCarWithWheel") {
            addCirclePath(12f, 12f, 8.5f)
            addCirclePath(12f, 12f, 2.2f)
            moveTo(3.7f, 10.8f)
            lineTo(9.9f, 11.4f)
            moveTo(20.3f, 10.8f)
            lineTo(14.1f, 11.4f)
            moveTo(12.0f, 14.2f)
            lineTo(12.0f, 20.4f)
        }
    }

    /** Overlapping tablet/screen & companion phone */
    val HyperConnectLink: ImageVector by lazy {
        strokeIcon("HyperGoHyperConnectLink") {
            moveTo(13.0f, 16.2f)
            lineTo(5.8f, 16.2f)
            arcTo(2.2f, 2.2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 3.6f, 14.0f)
            lineTo(3.6f, 6.8f)
            arcTo(2.2f, 2.2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 5.8f, 4.6f)
            lineTo(15.6f, 4.6f)
            arcTo(2.2f, 2.2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 17.8f, 6.8f)
            lineTo(17.8f, 8.2f)
            addRoundedRectPath(13.2f, 9.0f, 20.4f, 19.4f, 2.0f)
        }
    }

    /** Clipped-corner SIM card + inner gold-pad contour */
    val SimModem: ImageVector by lazy {
        strokeIcon("HyperGoSimModem") {
            moveTo(7.4f, 3.5f)
            lineTo(14.2f, 3.5f)
            lineTo(18.6f, 7.9f)
            lineTo(18.6f, 18.3f)
            arcTo(2.2f, 2.2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 16.4f, 20.5f)
            lineTo(7.4f, 20.5f)
            arcTo(2.2f, 2.2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 5.2f, 18.3f)
            lineTo(5.2f, 5.7f)
            arcTo(2.2f, 2.2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 7.4f, 3.5f)
            close()
            addRoundedRectPath(8.6f, 11.2f, 15.2f, 16.8f, 1.4f)
        }
    }

    /** Search lens + upward share arrow inside */
    val ShareSearch: ImageVector by lazy {
        strokeIcon("HyperGoShareSearch") {
            addCirclePath(10.6f, 10.6f, 6.6f)
            moveTo(15.4f, 15.4f)
            lineTo(20.2f, 20.2f)
            moveTo(10.6f, 13.4f)
            lineTo(10.6f, 8.0f)
            moveTo(8.3f, 10.2f)
            lineTo(10.6f, 7.9f)
            lineTo(12.9f, 10.2f)
        }
    }

    /** Circle with a slash, for what is kept from showing up */
    val Block: ImageVector by lazy {
        strokeIcon("HyperGoBlock") {
            addCirclePath(12.0f, 12.0f, 8.4f)
            moveTo(6.1f, 6.1f)
            lineTo(17.9f, 17.9f)
        }
    }

    /** Closed padlock */
    val Lock: ImageVector by lazy {
        strokeIcon("HyperGoLock") {
            addRoundedRectPath(5.0f, 10.6f, 19.0f, 20.4f, 2.8f)
            moveTo(8.0f, 10.6f)
            lineTo(8.0f, 7.6f)
            arcTo(4.0f, 4.0f, 0f, isMoreThanHalf = false, isPositiveArc = true, 16.0f, 7.6f)
            lineTo(16.0f, 10.6f)
            moveTo(12.0f, 14.4f)
            lineTo(12.0f, 16.6f)
        }
    }
    /** Open eye */
    val Eye: ImageVector by lazy {
        strokeIcon("HyperGoEye") {
            moveTo(2.8f, 12.0f)
            curveTo(5.2f, 7.8f, 8.4f, 5.8f, 12.0f, 5.8f)
            curveTo(15.6f, 5.8f, 18.8f, 7.8f, 21.2f, 12.0f)
            curveTo(18.8f, 16.2f, 15.6f, 18.2f, 12.0f, 18.2f)
            curveTo(8.4f, 18.2f, 5.2f, 16.2f, 2.8f, 12.0f)
            close()
            addCirclePath(12.0f, 12.0f, 2.8f)
        }
    }

    /** Two arrows trading places */
    val Arrange: ImageVector by lazy {
        strokeIcon("HyperGoArrange") {
            moveTo(4.4f, 8.4f)
            lineTo(19.6f, 8.4f)
            moveTo(16.0f, 4.8f)
            lineTo(19.6f, 8.4f)
            lineTo(16.0f, 12.0f)
            moveTo(19.6f, 16.2f)
            lineTo(4.4f, 16.2f)
            moveTo(8.0f, 12.6f)
            lineTo(4.4f, 16.2f)
            lineTo(8.0f, 19.8f)
        }
    }

    /** Capital letter A */
    val FontLetter: ImageVector by lazy {
        strokeIcon("HyperGoFontLetter") {
            moveTo(4.8f, 19.6f)
            lineTo(12.0f, 4.4f)
            lineTo(19.2f, 19.6f)
            moveTo(7.3f, 14.4f)
            lineTo(16.7f, 14.4f)
        }
    }

    /** Two rows of signal bars */
    val StackedBars: ImageVector by lazy {
        strokeIcon("HyperGoStackedBars") {
            for ((bottom, tops) in listOf(10.4f to listOf(9.4f, 7.6f, 5.8f, 4.0f), 20.0f to listOf(19.0f, 17.2f, 15.4f, 13.6f))) {
                tops.forEachIndexed { index, top ->
                    val x = 4.8f + index * 4.8f
                    moveTo(x, bottom)
                    lineTo(x, top)
                }
            }
        }
    }

    /** Label with a letter G */
    val NetworkLabel: ImageVector by lazy {
        strokeIcon("HyperGoNetworkLabel") {
            addRoundedRectPath(2.8f, 5.0f, 21.2f, 19.0f, 3.4f)
            moveTo(14.8f, 9.7f)
            arcTo(3.6f, 3.6f, 0f, isMoreThanHalf = true, isPositiveArc = false, 15.6f, 12.3f)
            lineTo(12.6f, 12.3f)
        }
    }

    /** Heartbeat line, for live readings */
    val Pulse: ImageVector by lazy {
        strokeIcon("HyperGoPulse") {
            moveTo(2.8f, 12.4f)
            lineTo(6.8f, 12.4f)
            lineTo(9.8f, 4.8f)
            lineTo(14.2f, 19.2f)
            lineTo(17.2f, 12.4f)
            lineTo(21.2f, 12.4f)
        }
    }

    /** Phone with the gesture bar at its bottom edge */
    val GestureBar: ImageVector by lazy {
        strokeIcon("HyperGoGestureBar") {
            addRoundedRectPath(5.6f, 3.2f, 18.4f, 20.8f, 3.2f)
            moveTo(9.8f, 17.4f)
            lineTo(14.2f, 17.4f)
        }
    }

    /** Arrow coming in from the edge of the screen */
    val BackSwipe: ImageVector by lazy {
        strokeIcon("HyperGoBackSwipe") {
            moveTo(3.8f, 4.6f)
            lineTo(3.8f, 19.4f)
            moveTo(20.2f, 12.0f)
            lineTo(8.4f, 12.0f)
            moveTo(13.0f, 7.4f)
            lineTo(8.4f, 12.0f)
            lineTo(13.0f, 16.6f)
        }
    }

    /** Two overlapping app cards */
    val RecentCards: ImageVector by lazy {
        strokeIcon("HyperGoRecentCards") {
            addRoundedRectPath(3.4f, 7.4f, 14.4f, 20.6f, 2.8f)
            moveTo(8.4f, 3.4f)
            lineTo(17.4f, 3.4f)
            arcTo(3.2f, 3.2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 20.6f, 6.6f)
            lineTo(20.6f, 16.6f)
        }
    }

    /** The letter A on a baseline */
    val FontBaseline: ImageVector by lazy {
        strokeIcon("HyperGoFontBaseline") {
            moveTo(5.6f, 16.4f); lineTo(12f, 3.8f); lineTo(18.4f, 16.4f)
            moveTo(8.1f, 11.6f); lineTo(15.9f, 11.6f)
            moveTo(3.6f, 20.4f); lineTo(20.4f, 20.4f)
        }
    }

    /** Two rows of a status bar */
    val TwoRows: ImageVector by lazy {
        strokeIcon("HyperGoTwoRows") {
            addRoundedRectPath(3.4f, 4.6f, 20.6f, 10.4f, 2.4f)
            addRoundedRectPath(3.4f, 13.6f, 20.6f, 19.4f, 2.4f)
        }
    }

    /** Small window in front of a phone screen */
    val FloatingWindow: ImageVector by lazy {
        strokeIcon("HyperGoFloatingWindow") {
            moveTo(9.4f, 20.6f)
            lineTo(7.4f, 20.6f)
            arcTo(2.8f, 2.8f, 0f, isMoreThanHalf = false, isPositiveArc = true, 4.6f, 17.8f)
            lineTo(4.6f, 6.2f)
            arcTo(2.8f, 2.8f, 0f, isMoreThanHalf = false, isPositiveArc = true, 7.4f, 3.4f)
            lineTo(14.6f, 3.4f)
            arcTo(2.8f, 2.8f, 0f, isMoreThanHalf = false, isPositiveArc = true, 17.4f, 6.2f)
            lineTo(17.4f, 7.2f)
            addRoundedRectPath(12.0f, 10.4f, 20.6f, 20.6f, 2.2f)
        }
    }

    /** Arrow pointing down into a tray */
    val InstallTray: ImageVector by lazy {
        strokeIcon("HyperGoInstallTray") {
            moveTo(12.0f, 3.8f)
            lineTo(12.0f, 14.6f)
            moveTo(7.8f, 10.4f)
            lineTo(12.0f, 14.6f)
            lineTo(16.2f, 10.4f)
            moveTo(4.2f, 15.4f)
            lineTo(4.2f, 17.4f)
            arcTo(2.8f, 2.8f, 0f, isMoreThanHalf = false, isPositiveArc = false, 7.0f, 20.2f)
            lineTo(17.0f, 20.2f)
            arcTo(2.8f, 2.8f, 0f, isMoreThanHalf = false, isPositiveArc = false, 19.8f, 17.4f)
            lineTo(19.8f, 15.4f)
        }
    }
}
