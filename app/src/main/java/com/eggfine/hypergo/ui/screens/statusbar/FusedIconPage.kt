package com.eggfine.hypergo.ui.screens.statusbar

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.FusedIconPreset
import com.eggfine.hypergo.hook.core.FusedIconState
import com.eggfine.hypergo.hook.core.FusedIconStyle
import com.eggfine.hypergo.hook.core.FusedLine
import com.eggfine.hypergo.hook.core.FusedMarks
import com.eggfine.hypergo.hook.core.FusedMiddle
import com.eggfine.hypergo.hook.core.FusedShape
import com.eggfine.hypergo.hook.core.FusedSlot
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.designsystem.rememberWhile
import com.eggfine.hypergo.ui.share.SharedConfigCodec
import com.eggfine.hypergo.ui.share.Sharing
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoBackgroundColorItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoDropdownItem
import com.eggfine.hypergo.ui.designsystem.HyperGoPageList
import com.eggfine.hypergo.ui.designsystem.HyperGoReveal
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSliderItem
import com.eggfine.hypergo.ui.designsystem.HyperGoStatusBarLivePreview
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.HyperGoVisualStyleSelector
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoFeedback
import com.eggfine.hypergo.ui.designsystem.LocalReplaceWithUndo
import com.eggfine.hypergo.ui.designsystem.VisualStyleOption
import com.eggfine.hypergo.ui.designsystem.parseColorCode
import com.eggfine.hypergo.ui.preview.FusedIconPreview
import kotlin.math.roundToInt

private val FusedIconPreset.labelRes: Int
    @StringRes get() = when (this) {
        FusedIconPreset.PILL -> R.string.fused_pill
        FusedIconPreset.RING -> R.string.fused_ring
        FusedIconPreset.DOUBLE -> R.string.fused_double
        FusedIconPreset.SQUARE -> R.string.fused_square
        FusedIconPreset.COLOR -> R.string.fused_color_ring
        FusedIconPreset.MINIMAL -> R.string.fused_minimal
    }

private val FusedShape.labelRes: Int
    @StringRes get() = when (this) {
        FusedShape.PILL -> R.string.fused_pill
        FusedShape.RING -> R.string.fused_ring
        FusedShape.SQUARE -> R.string.fused_square
        FusedShape.DOUBLE -> R.string.fused_double
    }

private val FusedMarks.labelRes: Int
    @StringRes get() = when (this) {
        FusedMarks.DOT -> R.string.fused_dots
        FusedMarks.DASH -> R.string.fused_dashes
        FusedMarks.BARS -> R.string.fused_bars
    }

private val FusedLine.labelRes: Int
    @StringRes get() = when (this) {
        FusedLine.BATTERY -> R.string.fused_level
        FusedLine.SIGNAL -> R.string.fused_data_signal
        FusedLine.WIFI -> R.string.fused_wifi_strength
        FusedLine.NONE -> R.string.fused_nothing
    }

private val FusedSlot.labelRes: Int
    @StringRes get() = when (this) {
        FusedSlot.SIM1 -> R.string.fused_sim1
        FusedSlot.SIM2 -> R.string.fused_sim2
        FusedSlot.BOTH -> R.string.fused_both_sims
        FusedSlot.LEVEL -> R.string.fused_level
        FusedSlot.TYPE -> R.string.page_network_type
        FusedSlot.NONE -> R.string.fused_nothing
    }

private val FusedMiddle.labelRes: Int
    @StringRes get() = when (this) {
        FusedMiddle.WIFI -> R.string.page_wifi
        FusedMiddle.WIFI_LEVEL -> R.string.fused_wifi_and_level
        FusedMiddle.LEVEL -> R.string.fused_level
        FusedMiddle.TYPE -> R.string.page_network_type
        FusedMiddle.BOLT -> R.string.fused_bolt
        FusedMiddle.NONE -> R.string.fused_nothing
    }

/** Situations the icon can be looked at in. */
private enum class Sample(@StringRes val labelRes: Int, val state: FusedIconState) {
    WIFI(R.string.fused_sample_wifi, FusedIconState(level = 91, sim1 = 4, sim2 = 3, dataSignal = 4, wifi = 4, networkType = "5G")),
    MOBILE(R.string.fused_sample_mobile, FusedIconState(level = 64, sim1 = 3, sim2 = 2, dataSignal = 3, networkType = "5G")),
    ONE_SIM(R.string.fused_sample_one_sim, FusedIconState(level = 100, sim1 = 3, dataSignal = 3, wifi = 2, networkType = "5G")),
    CHARGING(R.string.fused_sample_charging, FusedIconState(level = 48, isCharging = true, sim1 = 4, sim2 = 3, dataSignal = 4, wifi = 4, networkType = "5G")),
    LOW(R.string.fused_sample_low, FusedIconState(level = 12, sim1 = 2, sim2 = 1, dataSignal = 2, networkType = "4G")),
    SAVER(R.string.fused_sample_saver, FusedIconState(level = 37, isSaving = true, sim1 = 4, sim2 = 3, dataSignal = 4, wifi = 3, networkType = "5G")),
    PERFORMANCE(R.string.fused_sample_performance, FusedIconState(level = 78, isPerformanceMode = true, sim1 = 4, sim2 = 3, dataSignal = 4, networkType = "5GA"))
}

/** One icon for battery, Wi-Fi and signal: what it looks like and what it shows. */
@Composable
fun FusedIconPage(
    config: StatusBarConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((StatusBarConfig) -> StatusBarConfig) -> Unit
) {
    val style = config.fusedIconStyle
    var sample by rememberSaveable { mutableIntStateOf(0) }
    fun change(edit: (FusedIconStyle) -> FusedIconStyle) =
        onUpdate { it.copy(fusedIconCode = edit(it.fusedIconStyle).encode()) }
    val replace = LocalReplaceWithUndo.current

    HyperGoPageList(
        contentPadding = contentPadding,
        modifier = modifier,
        pinned = { LargeIcon(style, Sample.entries[sample].state.copy(fiveGa = config.fiveGa)) }
    ) {
        item {
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.fused_icon),
                    summary = stringResource(R.string.fused_icon_summary),
                    checked = config.fusedIconEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(fusedIconEnabled = v) } }
                )
                HyperGoDivider()
                HyperGoDropdownItem(
                    title = stringResource(R.string.fused_sample),
                    options = Sample.entries.map { stringResource(it.labelRes) },
                    selectedIndex = sample,
                    onSelectedIndexChange = { sample = it }
                )
            }
            Spacer(Modifier.height(6.dp))
        }
        if (!config.fusedIconEnabled) return@HyperGoPageList

        item {
            HyperGoStatusBarLivePreview(config = config)
            Spacer(Modifier.height(12.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.dual_row_presets))
            HyperGoCard {
                HyperGoVisualStyleSelector(
                    options = FusedIconPreset.entries.map { preset ->
                        VisualStyleOption(preset.ordinal, stringResource(preset.labelRes)) { _, color, _ ->
                            FusedIconPreview(preset.style, Sample.WIFI.state, color, 34.dp)
                        }
                    },
                    selectedIndex = FusedIconPreset.entries.indexOfFirst { it.style == style },
                    columns = 3,
                    onSelect = { index ->
                        val preset = FusedIconPreset.entries[index]
                        replace(HyperGoApp.str(R.string.preset_applied, HyperGoApp.str(preset.labelRes))) { change { preset.style } }
                    }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.fused_look))
            HyperGoCard {
                Choice(R.string.fused_shape, FusedShape.entries, style.shape, { it.labelRes }) { v ->
                    change {
                        it.copy(shape = v, inner = if (v == FusedShape.DOUBLE && it.inner == FusedLine.NONE) FusedLine.SIGNAL else it.inner)
                    }
                }
                HyperGoDivider()
                Amount(R.string.fused_size, style.size, FusedIconStyle.SIZE, 100) { v -> change { it.copy(size = v) } }
                HyperGoReveal(style.hasWifiSign) {
                    HyperGoDivider()
                    Amount(R.string.fused_wifi_size, style.wifiSize, FusedIconStyle.WIFI_SIZE, 100) { v ->
                        if (Sample.entries[sample].state.wifi == null) sample = Sample.WIFI.ordinal
                        change { it.copy(wifiSize = v) }
                    }
                }
                HyperGoReveal(style.showsType) {
                    HyperGoDivider()
                    Amount(R.string.fused_type_size, style.typeSize, FusedIconStyle.TYPE_SIZE, 100) { v ->
                        // With Wi-Fi the sign stands where the text would be.
                        if (style.hasWifiSign && Sample.entries[sample].state.wifi != null) sample = Sample.MOBILE.ordinal
                        change { it.copy(typeSize = v) }
                    }
                }
                HyperGoDivider()
                Amount(R.string.fused_stroke, style.stroke, FusedIconStyle.STROKE, 10) { v -> change { it.copy(stroke = v) } }
                HyperGoReveal(style.shape == FusedShape.PILL) {
                    HyperGoDivider()
                    Amount(R.string.fused_length, style.length, FusedIconStyle.LENGTH, 185) { v -> change { it.copy(length = v) } }
                }
                HyperGoDivider()
                Choice(R.string.fused_marks, FusedMarks.entries, style.marks, { it.labelRes }) { v -> change { it.copy(marks = v) } }
                HyperGoDivider()
                Amount(R.string.fused_gap, style.gap, FusedIconStyle.GAP, 100) { v -> change { it.copy(gap = v) } }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.fused_content))
            HyperGoCard {
                Choice(R.string.fused_edge, FusedLine.entries, style.edge, { it.labelRes }) { v -> change { it.copy(edge = v) } }
                HyperGoReveal(style.shape == FusedShape.DOUBLE) {
                    HyperGoDivider()
                    Choice(R.string.fused_inner, FusedLine.entries, style.inner, { it.labelRes }) { v -> change { it.copy(inner = v) } }
                }
                HyperGoDivider()
                Choice(R.string.fused_top, FusedSlot.entries, style.top, { it.labelRes }) { v -> change { it.copy(top = v) } }
                HyperGoDivider()
                Choice(R.string.fused_middle, FusedMiddle.entries, style.middle, { it.labelRes }) { v -> change { it.copy(middle = v) } }
                HyperGoDivider()
                Choice(R.string.fused_bottom, FusedSlot.entries, style.bottom, { it.labelRes }) { v -> change { it.copy(bottom = v) } }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            val usual = FusedIconStyle()
            HyperGoSectionTitle(stringResource(R.string.fused_colors))
            HyperGoCard {
                OwnColor(R.string.fused_own_color, R.string.fused_own_color_value, style.color, style.colorOnLight, 0x3482FF) { v, light ->
                    change { it.copy(color = v, colorOnLight = light) }
                }
                HyperGoDivider()
                OwnColor(R.string.fused_low_color, R.string.fused_low_color_value, style.lowColor, style.lowOnLight, usual.lowColor!!) { v, light ->
                    change { it.copy(lowColor = v, lowOnLight = light) }
                }
                HyperGoDivider()
                OwnColor(R.string.fused_charging_color, R.string.fused_charging_color_value, style.chargingColor, style.chargingOnLight, usual.chargingColor!!) { v, light ->
                    change { it.copy(chargingColor = v, chargingOnLight = light) }
                }
                HyperGoDivider()
                OwnColor(R.string.fused_saver_color, R.string.fused_saver_color_value, style.saverColor, style.saverOnLight, usual.saverColor!!) { v, light ->
                    change { it.copy(saverColor = v, saverOnLight = light) }
                }
                HyperGoDivider()
                OwnColor(R.string.fused_performance_color, R.string.fused_performance_color_value, style.performanceColor, style.performanceOnLight, 0x3482FF) { v, light ->
                    sample = Sample.PERFORMANCE.ordinal
                    change { it.copy(performanceColor = v, performanceOnLight = light) }
                }
                HyperGoDivider()
                Amount(R.string.fused_dim, style.dim, FusedIconStyle.DIM, 30) { v -> change { it.copy(dim = v) } }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.fused_place))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.fused_hide_originals),
                    summary = stringResource(R.string.fused_hide_originals_summary),
                    checked = config.fusedHidesOriginals,
                    onCheckedChange = { v -> onUpdate { it.copy(fusedHidesOriginals = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.fused_two_rows),
                    summary = stringResource(R.string.fused_two_rows_summary),
                    checked = config.fusedInTwoRows,
                    onCheckedChange = { v -> onUpdate { it.copy(fusedInTwoRows = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            ShareCard(style) { shared ->
                replace(HyperGoApp.str(R.string.item_replaced, HyperGoApp.str(R.string.fused_icon))) { change { shared } }
            }
        }
    }
}

/** Settings with nothing but this icon. */
private fun shareable(style: FusedIconStyle) =
    ConfigSnapshot(statusBar = StatusBarConfig(fusedIconEnabled = true, fusedIconCode = style.encode()))

@Composable
private fun ShareCard(style: FusedIconStyle, onPaste: (FusedIconStyle) -> Unit) {
    val context = LocalContext.current
    val showFeedback = LocalHyperGoFeedback.current
    val copied = stringResource(R.string.segment_code_copied)
    val noCode = stringResource(R.string.fused_no_code)
    val name = stringResource(R.string.fused_icon)
    HyperGoSectionTitle(stringResource(R.string.fused_share_section))
    HyperGoCard {
        HyperGoActionItem(
            title = stringResource(R.string.fused_copy),
            onClick = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText(name, Sharing.codeOf(HyperGoSubPage.FUSED_ICON, shareable(style))))
                showFeedback(copied)
            }
        )
        HyperGoDivider()
        HyperGoActionItem(
            title = stringResource(R.string.fused_paste),
            onClick = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val text = clipboard?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
                val shared = text?.let(SharedConfigCodec::parse)?.let(Sharing::fusedIconOf)
                if (shared == null) showFeedback(noCode) else onPaste(shared)
            }
        )
    }
}

/** The icon on a light and a dark background. */
@Composable
private fun LargeIcon(style: FusedIconStyle, state: FusedIconState) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(18.dp))
    ) {
        for ((background, ink) in listOf(Color.White to Color(0xFF1D1F23), Color(0xFF101216) to Color.White)) {
            Box(
                Modifier
                    .weight(1f)
                    .height(112.dp)
                    .background(background),
                contentAlignment = Alignment.Center
            ) { FusedIconPreview(style, state, ink, (62 * style.size / 100f).dp) }
        }
    }
}

@Composable
private fun <T> Choice(@StringRes title: Int, options: List<T>, selected: T, label: (T) -> Int, onChange: (T) -> Unit) =
    HyperGoDropdownItem(
        title = stringResource(title),
        options = options.map { stringResource(label(it)) },
        selectedIndex = options.indexOf(selected),
        onSelectedIndexChange = { onChange(options[it]) }
    )

@Composable
internal fun Amount(@StringRes title: Int, value: Int, range: IntRange, default: Int, onChange: (Int) -> Unit) = HyperGoSliderItem(
    title = stringResource(title),
    value = value.toFloat(),
    valueRange = range.first.toFloat()..range.last.toFloat(),
    defaultValue = default.toFloat(),
    unitSuffix = "%",
    isInteger = true,
    valueLabel = { "${it.roundToInt()}%" },
    onLiveValueChange = { onChange(it.roundToInt()) },
    onValueChangeFinished = { onChange(it.roundToInt()) }
)

/** A switch, and the colour below it while it is on. */
@Composable
private fun OwnColor(
    @StringRes title: Int, @StringRes colorTitle: Int, value: Int?, onLight: Int?, default: Int, onChange: (color: Int?, onLight: Int?) -> Unit
) {
    var last by rememberSaveable(default) { mutableIntStateOf(value ?: default) }
    var lastOnLight by rememberSaveable(default) { mutableStateOf(onLight) }
    HyperGoSwitchItem(
        title = stringResource(title),
        checked = value != null,
        onCheckedChange = { enabled ->
            if (value != null) {
                last = value
                lastOnLight = onLight
            }
            if (enabled) onChange(last, lastOnLight) else onChange(null, null)
        }
    )
    val color = rememberWhile(value != null, value) ?: default
    val colorOnLight = rememberWhile(value != null, onLight)
    HyperGoReveal(value != null) {
        HyperGoDivider()
        fun colorOf(code: String) = parseColorCode(code)?.let { it.toArgb() and 0xFFFFFF }
        HyperGoBackgroundColorItem(
            title = stringResource(colorTitle),
            value = "#%06X".format(null, color),
            onLight = colorOnLight?.let { "#%06X".format(null, it) },
            defaultValue = "#%06X".format(null, default)
        ) { code, light -> colorOf(code)?.let { onChange(it, light?.let(::colorOf)) } }
    }
}
