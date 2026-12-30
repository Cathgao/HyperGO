package com.eggfine.flymeui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Hangs a panel from its button. [inset] is empty room around the panel, [margin] the distance of the panel
 * itself from the end of the button, [gap] the distance below it.
 */
internal class FlymePopupPosition(
    private val inset: Int, private val top: Int, private val bottom: Int, private val margin: Int = inset, private val gap: Int = 0
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize
    ): IntOffset {
        val w = popupContentSize.width
        val h = popupContentSize.height
        val x = if (layoutDirection == LayoutDirection.Ltr) anchorBounds.right - w + inset - margin
            else anchorBounds.left - inset + margin
        val low = top.coerceAtMost((windowSize.height - h).coerceAtLeast(0))
        val high = (windowSize.height - h - bottom).coerceAtLeast(low)
        val below = anchorBounds.bottom + gap - inset
        val y = when {
            below <= high -> below
            anchorBounds.top - gap - h + inset >= low -> anchorBounds.top - gap - h + inset
            else -> anchorBounds.center.y - h / 2
        }
        return IntOffset(x.coerceIn(0, (windowSize.width - w).coerceAtLeast(0)), y.coerceIn(low, high))
    }
}

/** A line of a menu or of [FlymeActionSheet]. The sheet warns with the colour of one that is [destructive]. */
class FlymeMenuItem(val text: String, val destructive: Boolean = false, val click: () -> Unit)

/** FlymeSpringInterpolator of the firmware: swings a little past the end. */
internal val FlymeSpring = Easing { t ->
    if (t <= 0f) 0f else if (t >= 1f) 1f
    else (1.0 + 2.0.pow(-10.0 * t) * sin((t - SPRING / 4) * 2 * PI / SPRING)).toFloat()
}
private const val SPRING = 1.04
private val Fade = CubicBezierEasing(.65f, 0f, .35f, 1f)

/** The overflow menu of the title bar. It grows out of its upper outer corner. */
@Composable
fun FlymeMenu(show: Boolean, title: String, items: List<FlymeMenuItem>, dismiss: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    SideEffect { if (show) open = true }
    if (!show && !open) return
    val density = LocalDensity.current
    val safe = WindowInsets.safeDrawing
    val top = safe.getTop(density)
    val bottom = safe.getBottom(density)
    // The button is 48 dp wide here and 36 dp in the firmware.
    val position = remember(density, top, bottom) {
        with(density) { FlymePopupPosition(0, top, bottom, 14.dp.roundToPx(), 16.dp.roundToPx()) }
    }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val colors = LocalFlymeColors.current
    val shape = RoundedCornerShape(16.dp)
    val fade = remember { Animatable(0f) }
    val grow = remember { Animatable(.8f) }
    LaunchedEffect(show) {
        coroutineScope {
            if (show) {
                launch { fade.animateTo(1f, tween(200, easing = Fade)) }
                launch { grow.animateTo(1f, tween(430, easing = FlymeSpring)) }
            } else {
                launch { fade.animateTo(0f, tween(200, easing = FastOutSlowInEasing)) }
                launch { grow.animateTo(.6f, tween(200, easing = FastOutSlowInEasing)) }
            }
        }
        if (!show) open = false
    }
    Popup(popupPositionProvider = position, onDismissRequest = dismiss, properties = PopupProperties(focusable = true)) {
        Column(
            Modifier.graphicsLayer {
                alpha = fade.value
                scaleX = grow.value
                scaleY = grow.value
                transformOrigin = TransformOrigin(if (rtl) 0f else 1f, 0f)
            }.widthIn(168.dp, 280.dp).width(IntrinsicSize.Max).clip(shape).background(colors.cardSurface)
                .border(.5.dp, colors.divider, shape).verticalScroll(rememberScrollState()).padding(vertical = 8.dp)
                .semantics { paneTitle = title }
        ) {
            items.forEach { item ->
                Text(item.text, Modifier.fillMaxWidth().clickable(show, role = Role.Button) {
                    dismiss()
                    item.click()
                }.padding(horizontal = 18.dp, vertical = 12.dp), color = LocalFlymeTones.current.menu,
                    fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}
