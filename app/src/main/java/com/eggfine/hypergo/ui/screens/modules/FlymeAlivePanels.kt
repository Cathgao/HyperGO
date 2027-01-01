package com.eggfine.hypergo.ui.screens.modules

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.flymex.*
import com.eggfine.hypergo.R
import com.eggfine.hypergo.alive.*
import com.eggfine.hypergo.alive.scene.WordSetup
import com.eggfine.hypergo.ui.designsystem.*
import kotlin.math.roundToInt


/** A row of colours that belong together. */
private class ColorRow(val name: Int, vararg val keys: String)
private class NumberRow(val key: String, val name: Int)

/** What the panels of a series offer. The series with scenes can also be moved with a finger. */
private class Panel(val colors: List<ColorRow>, val shape: List<NumberRow>, val moving: List<NumberRow>, val movingHint: Int? = null)

private val BACK = ColorRow(R.string.alive_make_back, "back1", "back2")
private val EDGES = ColorRow(R.string.alive_make_edge, "line1", "line2", "line3")
private val SHINE = ColorRow(R.string.alive_make_shine, "shine")
private val SHINING = listOf(NumberRow(AliveKnobs.SHINE_WIDTH, R.string.alive_make_shine_width), NumberRow(AliveKnobs.SHINE_FORCE, R.string.alive_make_shine_force))

private val PANELS = mapOf(
    AliveSeries.COSMIC to Panel(
        listOf(BACK, ColorRow(R.string.alive_cosmic, "body"), EDGES, SHINE),
        listOf(NumberRow(AliveKnobs.BUMPS, R.string.alive_make_bumps), NumberRow(AliveKnobs.EDGE, R.string.alive_make_edge_width),
            NumberRow(AliveKnobs.WAVE, R.string.alive_make_edge_wave)) + SHINING,
        listOf(NumberRow(AliveKnobs.SPIN, R.string.alive_make_spin))
    ),
    AliveSeries.PHOENIX to Panel(
        listOf(BACK, ColorRow(R.string.alive_make_face, "line1", "line2", "line3"), ColorRow(R.string.alive_make_rim, "body"), SHINE,
            ColorRow(R.string.alive_make_veil, "veil1", "veil2", "veil3", "veil4")),
        listOf(NumberRow(AliveKnobs.DEPTH, R.string.alive_make_depth), NumberRow(AliveKnobs.TWIST, R.string.alive_make_twist)) + SHINING,
        listOf(NumberRow(AliveKnobs.SPEED, R.string.alive_make_change))
    ),
    AliveSeries.BUBBLE to Panel(
        listOf(ColorRow(R.string.alive_make_back, "back1", "back2", "back3"), ColorRow(R.string.alive_make_ball_big, "ball1a", "ball1b", "ball1c"),
            ColorRow(R.string.alive_make_ball_middle, "ball2a", "ball2b", "ball2c"), ColorRow(R.string.alive_make_ball_small, "ball0a", "ball0b", "ball0c")),
        emptyList(),
        listOf(NumberRow(AliveKnobs.SPEED, R.string.alive_make_drift), NumberRow(AliveKnobs.SWAY, R.string.alive_make_sway), NumberRow(AliveKnobs.LEAN, R.string.alive_make_lean))
    ),
    AliveSeries.MUSIC to Panel(
        listOf(ColorRow(R.string.alive_make_bands, "band1", "band2", "band3")),
        listOf(NumberRow(AliveKnobs.BANDS, R.string.alive_make_band_count), NumberRow(AliveKnobs.CURVE, R.string.alive_make_curve)),
        listOf(NumberRow(AliveKnobs.SPEED, R.string.light_speed)), R.string.alive_make_music_hint
    ),
    AliveSeries.FLOW to Panel(
        listOf(ColorRow(R.string.alive_make_play, "flow1", "flow2", "flow3", "flow4")),
        listOf(NumberRow(AliveKnobs.SCALE, R.string.alive_make_scale), NumberRow(AliveKnobs.CURVE, R.string.alive_make_curve),
            NumberRow(AliveKnobs.TURN, R.string.alive_make_turn), NumberRow(AliveKnobs.SHINE_FORCE, R.string.alive_make_shine_force)),
        listOf(NumberRow(AliveKnobs.SPEED, R.string.light_speed))
    ),
    AliveSeries.RIBBON to Panel(
        listOf(BACK, ColorRow(R.string.alive_ribbon, "line1", "line2", "line3")),
        listOf(NumberRow(AliveKnobs.COUNT, R.string.alive_make_count), NumberRow(AliveKnobs.WIDTH, R.string.alive_make_ribbon_width),
            NumberRow(AliveKnobs.WAVE, R.string.alive_make_waves), NumberRow(AliveKnobs.CURVE, R.string.alive_make_curve),
            NumberRow(AliveKnobs.TURN, R.string.alive_make_turn), NumberRow(AliveKnobs.EDGE, R.string.alive_make_edge)),
        listOf(NumberRow(AliveKnobs.SPEED, R.string.light_speed))
    )
)

/** The three panels of a series that is drawn from numbers. */
internal fun numberTabs(): List<WorkshopTab> = listOf(
    WorkshopTab(R.string.light_tab_colors) { bench, _, _ -> Colors(bench) },
    WorkshopTab(R.string.light_tab_shape, places = true) { bench, ball, select -> Shape(bench, ball, select) },
    WorkshopTab(R.string.light_tab_motion) { bench, _, _ -> Moving(bench) }
)

@Composable
private fun Colors(bench: Bench) {
    val rows = PANELS.getValue(bench.series).colors
    ColorRows(bench, rows.map { stringResource(it.name) to bench.colors(it.keys.asList()) }, rows[1.coerceAtMost(rows.lastIndex)].keys[0])
    if (bench.series == AliveSeries.MUSIC) FlymeGroup {
        FlymeToggle(stringResource(R.string.alive_make_shuffle), null, bench.design.shuffle) { bench.change(bench.design.copy(shuffle = it)) }
    } else FlymeGroup {
        FlymeToggle(stringResource(R.string.alive_make_own_screens), stringResource(R.string.alive_make_own_screens_hint), bench.design.ownScreens) {
            bench.change(bench.design.copy(ownScreens = it))
        }
        NightToggle(bench)
    }
}

@Composable
internal fun NightToggle(bench: Bench) =
    FlymeToggle(stringResource(R.string.alive_make_own_night), stringResource(R.string.alive_make_own_night_hint), bench.design.ownNight) {
        if (it) bench.night = true
        bench.change(bench.design.copy(ownNight = it))
    }

/** Each row has a name and its colours. The bars of the chosen one open below it, which is [first] in the beginning. */
@Composable
internal fun ColorRows(bench: Bench, rows: List<Pair<String, List<ColorKnob>>>, first: String?) = FlymeGroup { PlainColorRows(bench, rows, first) }

/** The same without a card of its own. */
@Composable
internal fun PlainColorRows(bench: Bench, rows: List<Pair<String, List<ColorKnob>>>, first: String? = null) {
    var chosen by rememberSaveable { mutableStateOf(first) }
    Column {
        rows.forEach { (name, knobs) ->
            if (knobs.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, Modifier.weight(1f).padding(end = 8.dp), color = LocalHyperGoColors.current.primaryText, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
                    knobs.forEachIndexed { i, knob ->
                        Chip(Color(0xff000000.toInt() or bench.color(knob)), knob.key == chosen, if (knobs.size == 1) name else "$name ${i + 1}") {
                            chosen = if (chosen == knob.key) null else knob.key
                            if (chosen != null) bench.lookAt(knob)
                        }
                    }
                }
                val open = knobs.firstOrNull { it.key == chosen }
                var last by remember { mutableStateOf(open) }
                SideEffect { if (open != null) last = open }
                AnimatedVisibility(open != null) { (open ?: last)?.let { ColorBars(bench, it, name) } }
            }
        }
    }
}

@Composable
internal fun Chip(color: Color, selected: Boolean, name: String, click: () -> Unit) {
    val c = LocalHyperGoColors.current
    Canvas(Modifier.size(44.dp).flymePressLayer().selectable(selected, remember { MutableInteractionSource() }, FlymeIconPress, role = Role.RadioButton, onClick = click).semantics { contentDescription = name }) {
        drawCircle(color, 13.dp.toPx())
        drawCircle(c.divider, 13.dp.toPx(), style = Stroke(1.dp.toPx()))
        if (selected) drawCircle(c.accent, 17.dp.toPx(), style = Stroke(2.dp.toPx()))
    }
}

/** Hue, saturation and brightness of one colour. The picture follows the finger. */
@Composable
internal fun ColorBars(bench: Bench, knob: ColorKnob, name: String) {
    val c = LocalHyperGoColors.current
    val slot = bench.design.slot(knob.key, bench.scene, bench.night)
    // Kept apart from the colour, or grey would forget its hue.
    val hsv = remember(slot, bench.tick, bench.photoColors) { mutableStateOf(FloatArray(3).also { android.graphics.Color.colorToHSV(0xff000000.toInt() or bench.color(knob), it) }) }
    val (hue, saturation, light) = hsv.value.toList()
    fun set(h: Float = hue, s: Float = saturation, v: Float = light) {
        hsv.value = floatArrayOf(h, s, v)
        bench.paint(knob, Color.hsv(h, s, v).toArgb() and 0xffffff)
    }
    var exact by remember { mutableStateOf(false) }
    val shown = Color.hsv(hue, saturation, light)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 2.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FlymeColorBar(stringResource(R.string.color_hue), hue / 360f, FlymeHues, BAR, bench::settle) { set(h = (it * 360f).coerceAtMost(359.9f)) }
        FlymeColorBar(stringResource(R.string.color_saturation), saturation, listOf(Color.White, Color.hsv(hue, 1f, 1f)), BAR, bench::settle) { set(s = it) }
        FlymeColorBar(stringResource(R.string.color_brightness), 1f - light, listOf(Color.hsv(hue, saturation, 1f), Color.Black), BAR, bench::settle, fallsOff = true) { set(v = 1f - it) }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // In layers of their own, otherwise the card would turn paler with them
            Text(formatColorCode(shown), Modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .clickable(remember { MutableInteractionSource() }, FlymeIconPress, role = Role.Button) { exact = true }.padding(vertical = 8.dp),
                color = c.accent, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            if (bench.isPainted(knob)) Text(stringResource(R.string.reset), Modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .clickable(remember { MutableInteractionSource() }, FlymeIconPress, role = Role.Button) { bench.forget(knob) }
                .padding(vertical = 8.dp), color = c.accent, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
        }
    }
    FlymeColorWindow(exact, name, shown, { exact = false }) {
        bench.change(bench.design.copy(colors = bench.design.colors + (slot to (it.toArgb() and 0xffffff)), shuffle = false))
    }
}

@Composable
private fun Shape(bench: Bench, ball: Int, select: (Int) -> Unit) {
    val rows = PANELS.getValue(bench.series).shape
    if (AliveKnobs.hasScenes(bench.series)) {
        val bubble = bench.series == AliveSeries.BUBBLE
        HyperGoFlymeSection(stringResource(R.string.alive_make_place))
        FlymeGroup {
            if (bubble) {
                // From the largest to the smallest.
                val balls = listOf(1, 2, 0)
                FlymeChoice(stringResource(R.string.alive_bubble), listOf(R.string.alive_make_ball_big, R.string.alive_make_ball_middle, R.string.alive_make_ball_small)
                    .map { stringResource(it) }, balls.indexOf(ball)) { select(balls[it]); bench.lookAt(balls[it]) }
            }
            fun key(name: String) = if (bubble) AliveKnobs.ofBall(ball, name) else name
            Hint(R.string.alive_make_drag)
            Number(bench, key(AliveKnobs.X), R.string.alive_make_x)
            Number(bench, key(AliveKnobs.Y), R.string.alive_make_y)
            Number(bench, key(AliveKnobs.SIZE), R.string.alive_make_size)
            if (bubble) Number(bench, key(AliveKnobs.OPACITY), R.string.alive_make_opacity)
        }
    }
    if (rows.isNotEmpty()) FlymeGroup { rows.forEach { Number(bench, it.key, it.name) } }
}

@Composable
private fun Moving(bench: Bench) = FlymeGroup {
    val panel = PANELS.getValue(bench.series)
    panel.movingHint?.let { Hint(it) }
    panel.moving.forEach { Number(bench, it.key, it.name) }
}

@Composable
internal fun Hint(text: Int) = Text(stringResource(text), Modifier.padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 4.dp),
    color = LocalHyperGoColors.current.secondaryText, fontSize = 13.sp, lineHeight = 18.sp)

/** Counts as they are, and everything else in percent. */
@Composable
internal fun Number(bench: Bench, key: String, title: Int) {
    val knob = AliveKnobs.number(bench.series, key)
    val sign = when (key) {
        AliveKnobs.BANDS, AliveKnobs.COUNT, WordSetup.WEIGHT -> ""
        AliveKnobs.TURN -> "°"
        else -> "%"
    }
    val unit = if (sign == "%") 100f else 1f
    val range = knob.range(bench.scene)
    val usual = bench.usual(knob)
    fun live(value: Float) = bench.set(knob, value.roundToInt() / unit)
    key(key, if (knob.perScreen) bench.scene else null) {
        HyperGoSliderItem(
            title = stringResource(title), value = bench.number(knob) * unit, valueRange = range.start * unit..range.endInclusive * unit,
            valueLabel = { "${it.roundToInt()}$sign" }, defaultValue = usual * unit,
            unitSuffix = sign, isInteger = true, onLiveValueChange = ::live
        ) {
            live(it)
            bench.settle()
        }
    }
}

private val BAR: Dp = 32.dp
