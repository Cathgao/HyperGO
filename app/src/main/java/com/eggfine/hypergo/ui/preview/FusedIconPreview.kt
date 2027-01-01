package com.eggfine.hypergo.ui.preview

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.hook.core.FusedIconPainter
import com.eggfine.hypergo.hook.core.FusedIconState
import com.eggfine.hypergo.hook.core.FusedIconStyle
import com.eggfine.hypergo.hook.core.StatusBarConfig

// The one icon for battery, Wi-Fi and signal.

/** The icon for battery, Wi-Fi and signal, [height] high. */
@Composable
fun FusedIconPreview(style: FusedIconStyle, state: FusedIconState, color: Color, height: Dp, modifier: Modifier = Modifier) {
    val painter = remember { FusedIconPainter() }
    Canvas(modifier.size(height * style.aspect, height)) {
        drawIntoCanvas {
            painter.draw(
                it.nativeCanvas, size.width / 2f, size.height / 2f, size.height, style, state, color.toArgb(),
                light = backgroundLightFor(color)
            )
        }
    }
}

internal fun fusedStateOf(now: StatusBarNow, config: StatusBarConfig) = FusedIconState(
    level = now.battery.level,
    isCharging = now.battery.isCharging,
    wifi = if (now.showWifi) 4 else null,
    fiveGa = config.fiveGa
).withSims(config)

/** Two cards, of which the first one is for data, without those whose signal is hidden. */
internal fun FusedIconState.withSims(config: StatusBarConfig): FusedIconState {
    val first = if (config.mobileHideSim1) null else 4
    val second = if (config.mobileHideSim2 || config.mobileOnlyDataSim) null else 3
    return copy(sim1 = first, sim2 = second, dataSignal = first, networkType = if (first ?: second == null) "" else resolve5GLabel(config))
}

/** The icon that is as high as both rows. */
@Composable
internal fun HighFusedIcon(config: StatusBarConfig, state: FusedIconState, color: Color, scale: Float, modifier: Modifier = Modifier) {
    val style = config.fusedIconStyle
    FusedIconPreview(style, state, color, (FusedIconStyle.TWO_ROW_HEIGHT_DP * style.size / 100f * scale).dp, modifier)
}
