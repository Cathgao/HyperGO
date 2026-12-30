package com.eggfine.flymeui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Tones of Flyme 12.7 Settings beside its [FlymeColors]. */
@Immutable
class FlymeTones(
    val track: Color, val mark: Color, val strong: Color, val onBrand: Color, val pressed: Color,
    val button: Color, val ring: Color, val picker: Color, val pickerDim: Color, val dim: Color,
    val soft: Color, val hint: Color, val offText: Color, val error: Color, val menu: Color
) {
    companion object {
        val Light = FlymeTones(
            track = Color(0x1A8F8F9A), mark = Color(0x404D4D4D), strong = Color(0x664D4D4D), onBrand = Color.White,
            pressed = Color(0x1A767680), button = Color(0x05000000), ring = Color(0xFFD9D9D9), picker = Color.White,
            pickerDim = Color(0x1A000000), dim = Color(0x1A000000),
            soft = Color(0xFFE1ECFE), hint = Color(0x33000000), offText = Color(0x4D000000), error = Color.Red, menu = Color(0xE6000000)
        )
        val Dark = FlymeTones(
            track = Color(0x1F747480), mark = Color(0x4088888C), strong = Color(0x6679797E), onBrand = Color(0xFFEFF6FF),
            pressed = Color(0x24767680), button = Color(0x0A747480), ring = Color(0xFF262626), picker = Color(0xFF17171A),
            pickerDim = Color(0x80000000), dim = Color(0x80000000),
            soft = Color(0xFF172747), hint = Color(0x33EEEEEE), offText = Color(0x4DEEEEEE), error = Color(0xFFE7000C), menu = Color(0xFFEEEEEE)
        )
    }
}

val LocalFlymeTones = staticCompositionLocalOf { FlymeTones.Light }

/** The card a row lies on. The first and the last row reach to its edge when pressed. */
internal class FlymeCard { var place: LayoutCoordinates? = null }

internal val LocalFlymeCard = staticCompositionLocalOf<FlymeCard?> { null }

/** Space of a card above its first and below its last row. */
internal val FlymeCardEdge = 8.dp

private val PressCurve = CubicBezierEasing(.4f, 0f, .58f, 1f)

/** MzPressAnimationDrawable: one flat tone that fades in and out. */
internal data class FlymePress(val color: Color) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = FlatPress(interactionSource, color)
}

private class FlatPress(private val source: InteractionSource, private val color: Color) :
    Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
    private val glow = Animatable(0f)

    override fun onAttach() {
        coroutineScope.launch {
            var arrival: Job? = null
            source.whileHeld { held ->
                val previous = arrival
                arrival = launch {
                    // A short tap still shows the whole tone.
                    if (!held) previous?.join()
                    glow.animateTo(if (held) 1f else 0f, tween(200, easing = PressCurve))
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        if (glow.value > 0f) {
            var top = 0f
            var bottom = size.height
            val own = requireLayoutCoordinates()
            val card = currentValueOf(LocalFlymeCard)?.place?.takeIf { it.isAttached }
            if (card != null && card.findRootCoordinates() == own.findRootCoordinates()) {
                val y = card.localPositionOf(own, Offset.Zero).y
                val edge = FlymeCardEdge.toPx() + 1f
                if (y in 0f..edge) top = -y
                if (card.size.height - y - size.height in 0f..edge) bottom = card.size.height - y
            }
            drawRect(color, Offset(0f, top), Size(size.width, bottom - top), alpha = glow.value)
        }
        drawContent()
    }
}

/** MzPressAnimationHelper for icons: a little smaller and paler while held. */
data object FlymeIconPress : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = IconPress(interactionSource)
}

private class IconPress(private val source: InteractionSource) : Modifier.Node(), DrawModifierNode {
    private val hold = Animatable(0f)

    override fun onAttach() {
        coroutineScope.launch {
            source.whileHeld { held -> launch { hold.animateTo(if (held) 1f else 0f, spring(.9f, 250f)) } }
        }
    }

    override fun ContentDrawScope.draw() {
        val h = hold.value
        scale(1f - .05f * h) { this@draw.drawContent() }
        if (h > 0f) drawRect(Color.Black, alpha = (1f - .4f * h).coerceIn(0f, 1f), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
    }
}

/** The same spring for parts that also change their own shape. */
@Composable
fun rememberFlymeHold(source: InteractionSource): State<Float> {
    val held by source.collectIsPressedAsState()
    return animateFloatAsState(if (held) 1f else 0f, spring(.9f, 250f), label = "hold")
}

/** An icon needs its own layer, otherwise its paler state would reach what lies below. */
internal fun Modifier.flymeIconLayer() = graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }

private suspend fun InteractionSource.whileHeld(change: (Boolean) -> Unit) {
    val active = HashSet<Interaction>()
    interactions.collect { event ->
        val before = active.isNotEmpty()
        when (event) {
            is PressInteraction.Press, is FocusInteraction.Focus, is HoverInteraction.Enter -> active += event
            is PressInteraction.Release -> active -= event.press
            is PressInteraction.Cancel -> active -= event.press
            is FocusInteraction.Unfocus -> active -= event.focus
            is HoverInteraction.Exit -> active -= event.enter
        }
        if (active.isNotEmpty() != before) change(!before)
    }
}
