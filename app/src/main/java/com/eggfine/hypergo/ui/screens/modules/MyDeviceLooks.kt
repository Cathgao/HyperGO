package com.eggfine.hypergo.ui.screens.modules

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.PowerManager
import android.animation.ValueAnimator
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.CustomLight
import com.eggfine.hypergo.data.LightEffect
import com.eggfine.hypergo.hook.core.DeviceLook
import com.eggfine.hypergo.hook.core.DeviceScene
import com.eggfine.hypergo.hook.core.DeviceTitle
import com.eggfine.hypergo.hook.core.DeviceTokens
import com.eggfine.hypergo.hook.core.MyDeviceConfig
import com.eggfine.hypergo.hook.core.SavedLook
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.light.everyFrame
import com.eggfine.hypergo.ui.share.SharedConfigCodec
import com.eggfine.hypergo.ui.share.Sharing
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoBottomSheet
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDialogButton
import com.eggfine.hypergo.ui.designsystem.HyperGoDialogTextField
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoDropdownItem
import com.eggfine.hypergo.ui.designsystem.HyperGoModalDialog
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoFeedback
import com.eggfine.hypergo.ui.designsystem.LocalIsDarkTheme
import com.eggfine.hypergo.ui.designsystem.LocalReplaceWithUndo
import com.eggfine.hypergo.ui.light.DeviceSceneRenderer
import com.eggfine.hypergo.ui.screens.statusbar.EditorText
import kotlinx.coroutines.delay

internal val TITLE_EFFECTS = listOf(
    R.string.device_effect_blend, R.string.device_effect_gradient, R.string.device_effect_sheen,
    R.string.device_effect_outline, R.string.device_effect_glass, R.string.device_effect_rise
)
internal val TITLE_LAYOUTS = listOf(
    R.string.device_layout_center, R.string.device_layout_start, R.string.device_layout_low, R.string.device_layout_badge
)
internal val CARD_STYLES = listOf(
    R.string.device_card_solid, R.string.device_effect_glass, R.string.device_effect_outline, R.string.device_card_none
)
internal val SCENE_COLORS = listOf(R.string.device_color_1, R.string.device_color_2, R.string.device_color_3, R.string.device_color_4)

internal val DeviceScene.labelRes: Int
    @StringRes get() = when (this) {
        DeviceScene.AURORA -> R.string.device_scene_aurora
        DeviceScene.DUST -> R.string.device_scene_dust
        DeviceScene.LINES -> R.string.device_scene_lines
        DeviceScene.WAVE -> R.string.device_scene_wave
        DeviceScene.REFRACTION -> R.string.light_refraction
        DeviceScene.FLOW -> R.string.light_flow
    }

internal val DeviceLook.labelRes: Int
    @StringRes get() = when (this) {
        DeviceLook.MIST -> R.string.device_look_mist
        DeviceLook.POLAR -> R.string.device_look_polar
        DeviceLook.LAVA -> R.string.device_look_lava
        DeviceLook.STARS -> R.string.device_look_stars
        DeviceLook.RIDGE -> R.string.device_look_ridge
        DeviceLook.TIDE -> R.string.device_look_tide
        DeviceLook.PAPER -> R.string.device_look_paper
        DeviceLook.NEON -> R.string.device_look_neon
    }

/** Looks to start from; texts stay as they are. */
@Composable
internal fun DeviceLooks(style: MyDeviceConfig, onSelect: (DeviceLook) -> Unit) {
    val colors = LocalHyperGoColors.current
    val isDark = LocalIsDarkTheme.current
    val current = remember(style) { style.lookJson().toString() }
    Row(
        Modifier
            .horizontalScroll(rememberScrollState())
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        for (look in DeviceLook.entries) {
            val isSelected = remember(current) { look.config.lookJson().toString() == current }
            val shape = RoundedCornerShape(14.dp)
            Column(
                Modifier
                    .clip(shape)
                    .semantics { selected = isSelected }
                    .clickable(role = Role.Button) { onSelect(look) },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                SceneCanvas(
                    look.config, isDark, moves = false,
                    Modifier
                        .size(76.dp, 112.dp)
                        .clip(shape)
                        .border(if (isSelected) 2.5.dp else 1.dp, if (isSelected) colors.accent else colors.divider, shape)
                )
                EditorText(
                    stringResource(look.labelRes),
                    if (isSelected) colors.accent else colors.primaryText,
                    Modifier.padding(vertical = 6.dp)
                )
            }
        }
    }
}

/** Storing the look, sharing it as a code, and the ones that are stored. */
@Composable
internal fun SavedLooks(style: MyDeviceConfig, update: (MyDeviceConfig.() -> MyDeviceConfig) -> Unit) {
    val context = LocalContext.current
    val showFeedback = LocalHyperGoFeedback.current
    val copied = stringResource(R.string.segment_code_copied)
    val noCode = stringResource(R.string.device_no_code)
    val replace = LocalReplaceWithUndo.current
    var isNaming by remember { mutableStateOf(false) }
    var opened by remember { mutableStateOf<SavedLook?>(null) }
    fun copy(look: MyDeviceConfig, name: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(name, Sharing.codeOf(HyperGoSubPage.MY_DEVICE, ConfigSnapshot(system = SystemModulesConfig(myDevice = look.copy(enabled = true))))))
        showFeedback(copied)
    }

    HyperGoSectionTitle(stringResource(R.string.device_my_looks))
    HyperGoCard {
        for (saved in style.savedLooks) {
            HyperGoActionItem(title = saved.name, onClick = { opened = saved })
            HyperGoDivider()
        }
        if (style.savedLooks.size < MyDeviceConfig.MAX_SAVED_LOOKS) {
            HyperGoActionItem(title = stringResource(R.string.device_save_look), onClick = { isNaming = true })
            HyperGoDivider()
        }
        HyperGoActionItem(
            title = stringResource(R.string.device_copy_look),
            summary = stringResource(R.string.device_copy_look_summary),
            onClick = { copy(style, "HyperGO") }
        )
        HyperGoDivider()
        HyperGoActionItem(
            title = stringResource(R.string.device_paste_look),
            onClick = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val text = clipboard?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
                val look = text?.let(SharedConfigCodec::parse)?.let(Sharing::deviceLookOf)
                if (look == null) showFeedback(noCode)
                else replace(HyperGoApp.str(R.string.item_replaced, HyperGoApp.str(R.string.page_my_device))) { update { withLook(look) } }
            }
        )
    }

    var name by remember(isNaming) { mutableStateOf(TextFieldValue("")) }
    HyperGoModalDialog(
        show = isNaming,
        title = stringResource(R.string.device_save_look),
        onDismissRequest = { isNaming = false },
        content = {
            HyperGoDialogTextField(name, { name = it }, placeholder = stringResource(R.string.device_look_name))
            Spacer(Modifier.height(16.dp))
        },
        actions = {
            HyperGoDialogButton(stringResource(R.string.cancel), { isNaming = false }, Modifier.weight(1f))
            HyperGoDialogButton(
                text = stringResource(R.string.light_save),
                onClick = {
                    val look = SavedLook(name.text.trim().take(CustomLight.MAX_NAME_LENGTH), style.lookJson().toString())
                    update { copy(savedLooks = savedLooks + look) }
                    isNaming = false
                },
                modifier = Modifier.weight(1f),
                isPrimary = true,
                enabled = name.text.isNotBlank()
            )
        }
    )

    // Stays filled while the sheet goes away.
    var shown by remember { mutableStateOf(opened) }
    if (opened != null) shown = opened
    HyperGoBottomSheet(show = opened != null, title = shown?.name.orEmpty(), onDismiss = { opened = null }) {
        val saved = shown ?: return@HyperGoBottomSheet
        val look = remember(saved) { MyDeviceConfig.lookFrom(saved.look, MyDeviceConfig()) }
        Column(Modifier.padding(bottom = 16.dp)) {
            HyperGoCard {
                HyperGoActionItem(
                    title = stringResource(R.string.device_use_look),
                    onClick = {
                        look?.let { replace(HyperGoApp.str(R.string.preset_applied, saved.name)) { update { withLook(it) } } }
                        opened = null
                    }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.device_copy_look),
                    onClick = {
                        look?.let { copy(it, saved.name) }
                        opened = null
                    }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.light_delete),
                    onClick = {
                        replace(HyperGoApp.str(R.string.item_removed, saved.name)) { update { copy(savedLooks = savedLooks - saved) } }
                        opened = null
                    }
                )
            }
        }
    }
}

@Composable
internal fun WorkshopLights(style: MyDeviceConfig, lights: List<CustomLight>, onSelect: (CustomLight) -> Unit) {
    val scene = when (style.scene) {
        DeviceScene.FLOW -> LightEffect.FLOW
        DeviceScene.REFRACTION -> LightEffect.REFRACTION
        else -> null
    }
    val used = lights.indexOfFirst { it.base == scene && it.colors == style.backgroundColors && it.nightColors == style.backgroundNightColors && it.shape.copy(speed = 1f) == style.sceneShape.copy(speed = 1f) }
    HyperGoDropdownItem(
        title = stringResource(R.string.device_workshop_light),
        options = listOf(stringResource(R.string.device_card_none_chosen)) + lights.map { it.name },
        selectedIndex = used + 1,
        onSelectedIndexChange = { if (it > 0) onSelect(lights[it - 1]) }
    )
}

private class LiveValue(val token: String, @StringRes val labelRes: Int)

private val LIVE_VALUES = listOf(
    LiveValue("{temp}℃", R.string.token_temperature),
    LiveValue("{power}W", R.string.token_power),
    LiveValue("{battery}%", R.string.token_battery),
    LiveValue(DeviceTokens.UPTIME, R.string.device_token_uptime),
    LiveValue(DeviceTokens.MEMORY, R.string.device_token_memory),
    LiveValue(DeviceTokens.KERNEL, R.string.device_token_kernel),
    LiveValue(DeviceTokens.PATCH, R.string.device_token_patch)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LiveValues(onAdd: (String) -> Unit) {
    val colors = LocalHyperGoColors.current
    FlowRow(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        for (value in LIVE_VALUES) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.activeContainer)
                    .clickable { onAdd(value.token) }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) { EditorText(stringResource(value.labelRes), colors.onActiveContainer) }
        }
    }
}

/** [text] with its live values filled in. [currentRatio] is the setting for the unit of the current. */
@Composable
internal fun rememberTokens(text: String, currentRatio: Int): String {
    val context = LocalContext.current
    if (!DeviceTokens.hasTokens(text)) return text
    val value by produceState(DeviceTokens.render(context, text, currentRatio), text, currentRatio) {
        while (true) {
            this.value = DeviceTokens.render(context, text, currentRatio)
            delay(3000)
        }
    }
    return value
}

/** The background of [style] as HyperGO draws it. */
@Composable
internal fun SceneCanvas(style: MyDeviceConfig, isDark: Boolean, moves: Boolean, modifier: Modifier) {
    val colors = style.colorsFor(isDark)
    val renderer = remember(style.scene, colors, style.sceneShape, isDark) {
        DeviceSceneRenderer(style.scene, colors, style.sceneShape, isDark)
    }
    val brush = remember(renderer) { ShaderBrush(renderer.shader) }
    val time = rememberSeconds(moves && style.backgroundSpeed > 0f, 24)
    Canvas(modifier) {
        renderer.prepare(size.width, size.height, time() * style.backgroundSpeed)
        drawRect(brush)
    }
}

@Composable
internal fun rememberTitle(style: MyDeviceConfig, isDark: Boolean): DeviceTitle {
    val density = LocalDensity.current.density
    return remember(style.titleText, style.titleScale, style.titleWeight, style.titleEffect, style.titleLayout, style.titleTwoLines, style.titleColorStart, style.titleColorEnd, isDark, density) {
        DeviceTitle(style, density, isDark, isBlended = false, maxWidth = 359f * density)
    }
}

@Composable
internal fun TitleCanvas(look: DeviceTitle) {
    val density = LocalDensity.current
    val time = rememberSeconds(look.isMoving, 16, key = look)
    with(density) {
        Canvas(Modifier.size(look.width.toDp(), look.height.toDp())) {
            // In the preview the letters come again and again.
            val seconds = if (look.isFinished(4f)) time() % 5f else time()
            drawIntoCanvas { look.draw(it.nativeCanvas, seconds) }
        }
    }
}

/** Every letter has arrived by then, and no sheen passes. */
private const val STILL_SECONDS = 4f

/** Seconds since the first frame, to be read while drawing; stands still where the system does without motion. */
@Composable
private fun rememberSeconds(moves: Boolean, pauseMs: Long, key: Any? = null): () -> Float {
    val context = LocalContext.current
    var seconds by remember(key) { mutableFloatStateOf(if (moves) 0f else STILL_SECONDS) }
    LaunchedEffect(moves, key) {
        val saver = context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
        if (!moves || saver || !ValueAnimator.areAnimatorsEnabled()) {
            seconds = STILL_SECONDS
            return@LaunchedEffect
        }
        everyFrame(pauseMs) { seconds += it }
    }
    return { seconds }
}
