package com.eggfine.hypergo.ui.screens.modules

import android.content.Context
import android.graphics.RuntimeShader
import android.graphics.drawable.Drawable
import android.os.Build
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.CustomLight
import com.eggfine.hypergo.data.LightEffect
import com.eggfine.hypergo.data.RemoteFiles
import com.eggfine.hypergo.hook.core.DeviceScene
import com.eggfine.hypergo.hook.core.MyDeviceConfig
import com.eggfine.hypergo.hook.core.MyDeviceRow
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.catalog.tens
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoColorItem
import com.eggfine.hypergo.ui.designsystem.HyperGoDialogButton
import com.eggfine.hypergo.ui.designsystem.HyperGoDialogTextField
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoDropdownItem
import com.eggfine.hypergo.ui.designsystem.HyperGoModalDialog
import com.eggfine.hypergo.ui.designsystem.HyperGoPageList
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSliderItem
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.HyperGoTextInputItem
import com.eggfine.hypergo.ui.designsystem.LocalIsDarkTheme
import com.eggfine.hypergo.ui.designsystem.LocalReplaceWithUndo
import com.eggfine.hypergo.ui.designsystem.formatColorCode
import com.eggfine.hypergo.ui.designsystem.parseColorCode
import com.eggfine.hypergo.ui.light.canMove
import com.eggfine.hypergo.ui.light.everyFrame
import com.eggfine.hypergo.ui.screens.LIGHT_PALETTES
import com.eggfine.hypergo.ui.screens.LightPalettes
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val SETTINGS = "com.android.settings"

/** The look of the "My device" page of the system settings, with that page as it then looks. */
@Composable
fun MyDevicePage(
    config: SystemModulesConfig,
    /** The lights of the light workshop. */
    lights: List<CustomLight>,
    /** The setting for the unit of the current, which a text can show. */
    currentRatio: Int,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem,
    onImportImage: (String, Uri) -> Unit
) {
    val style = config.myDevice
    val context = LocalContext.current
    fun update(change: MyDeviceConfig.() -> MyDeviceConfig) = onUpdate { it.copy(myDevice = it.myDevice.change()) }
    val replace = LocalReplaceWithUndo.current

    var importing by rememberSaveable { mutableStateOf(MyDeviceConfig.REMOTE_FILE_BACKGROUND) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportImage(importing, uri)
    }
    fun pickImage(file: String) {
        importing = file
        picker.launch(arrayOf("image/*"))
    }
    /** The row in the dialog, and its place in the list; one after the last is a new one. */
    var edited by remember { mutableStateOf<Pair<Int, MyDeviceRow>?>(null) }

    HyperGoPageList(
        contentPadding = contentPadding,
        modifier = modifier,
        pinned = if (style.enabled) ({ MyDevicePreview(style, currentRatio) }) else null
    ) {
        item {
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.my_device_custom),
                    summary = stringResource(R.string.my_device_custom_summary),
                    checked = style.enabled,
                    onCheckedChange = { v -> update { copy(enabled = v) } }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.my_device_open),
                    onClick = { openMyDevice(context) }
                )
            }
            Spacer(Modifier.height(6.dp))
        }
        if (!style.enabled) return@HyperGoPageList

        item {
            HyperGoSectionTitle(stringResource(R.string.device_looks))
            HyperGoCard {
                DeviceLooks(style) { look ->
                    replace(HyperGoApp.str(R.string.preset_applied, HyperGoApp.str(look.labelRes))) { update { withLook(look.config) } }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            SavedLooks(style, ::update)
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.my_device_title))
            HyperGoCard {
                HyperGoDropdownItem(
                    title = stringResource(R.string.my_device_title_kind),
                    options = listOf(
                        stringResource(R.string.system_default), stringResource(R.string.my_device_text),
                        stringResource(R.string.my_device_picture), stringResource(R.string.my_device_hidden)
                    ),
                    selectedIndex = style.titleMode,
                    onSelectedIndexChange = { v -> update { copy(titleMode = v) } }
                )
                if (style.titleMode == MyDeviceConfig.TITLE_TEXT) {
                    HyperGoDivider()
                    TextRow(R.string.my_device_title_text, style.titleText, "Xiaomi HyperOS") { v -> update { copy(titleText = v) } }
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = stringResource(R.string.segment_weight),
                        value = style.titleWeight.toFloat(),
                        valueRange = 100f..900f,
                        defaultValue = 600f,
                        isInteger = true,
                        step = 10f,
                        valueLabel = { "${tens(it)}" },
                        onValueChangeFinished = { v -> update { copy(titleWeight = tens(v)) } }
                    )
                    HyperGoDivider()
                    HyperGoDropdownItem(
                        title = stringResource(R.string.device_title_effect),
                        options = TITLE_EFFECTS.map { stringResource(it) },
                        selectedIndex = style.titleEffect,
                        onSelectedIndexChange = { v -> update { copy(titleEffect = v) } }
                    )
                    if (style.titleEffect == MyDeviceConfig.EFFECT_GRADIENT || style.titleEffect == MyDeviceConfig.EFFECT_SHEEN) {
                        HyperGoDivider()
                        ColorRow(R.string.my_device_color_start, style.titleColorStart, MyDeviceConfig().titleColorStart) { v ->
                            update { copy(titleColorStart = v) }
                        }
                        HyperGoDivider()
                        ColorRow(R.string.my_device_color_end, style.titleColorEnd, MyDeviceConfig().titleColorEnd) { v ->
                            update { copy(titleColorEnd = v) }
                        }
                    }
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.device_title_two_lines),
                        checked = style.titleTwoLines,
                        onCheckedChange = { v -> update { copy(titleTwoLines = v) } }
                    )
                }
                if (style.titleMode == MyDeviceConfig.TITLE_IMAGE) {
                    HyperGoDivider()
                    HyperGoActionItem(
                        title = stringResource(R.string.my_device_choose_picture),
                        summary = stringResource(R.string.my_device_title_picture_summary),
                        trailingText = stringResource(R.string.choose),
                        onClick = { pickImage(MyDeviceConfig.REMOTE_FILE_TITLE) }
                    )
                }
                if (style.titleMode == MyDeviceConfig.TITLE_TEXT || style.titleMode == MyDeviceConfig.TITLE_IMAGE) {
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = stringResource(R.string.my_device_size),
                        value = (style.titleScale * 100).roundToInt().toFloat(),
                        valueRange = MyDeviceConfig.TITLE_SCALE_RANGE.start * 100..MyDeviceConfig.TITLE_SCALE_RANGE.endInclusive * 100,
                        defaultValue = 100f,
                        unitSuffix = "%",
                        isInteger = true,
                        valueLabel = { "${it.roundToInt()}%" },
                        onValueChangeFinished = { v -> update { copy(titleScale = v.roundToInt() / 100f) } }
                    )
                }
                HyperGoDivider()
                HyperGoDropdownItem(
                    title = stringResource(R.string.device_title_layout),
                    options = TITLE_LAYOUTS.map { stringResource(it) },
                    selectedIndex = style.titleLayout,
                    onSelectedIndexChange = { v -> update { copy(titleLayout = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.my_device_version_hide),
                    checked = style.hideVersion,
                    onCheckedChange = { v -> update { copy(hideVersion = v) } }
                )
                if (!style.hideVersion) {
                    HyperGoDivider()
                    TextRow(R.string.my_device_version_text, style.versionText) { v -> update { copy(versionText = v) } }
                }
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.my_device_update_hide),
                    checked = style.hideUpdateButton,
                    onCheckedChange = { v -> update { copy(hideUpdateButton = v) } }
                )
                if (!style.hideUpdateButton) {
                    HyperGoDivider()
                    TextRow(R.string.my_device_update_text, style.updateButtonText) { v -> update { copy(updateButtonText = v) } }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.segment_background))
            HyperGoCard {
                HyperGoDropdownItem(
                    title = stringResource(R.string.my_device_background_kind),
                    options = listOf(
                        stringResource(R.string.system_default), stringResource(R.string.my_device_moving_colors),
                        stringResource(R.string.my_device_picture), stringResource(R.string.device_scene)
                    ),
                    selectedIndex = style.backgroundMode,
                    onSelectedIndexChange = { v -> update { copy(backgroundMode = v) } }
                )
                when (style.backgroundMode) {
                    MyDeviceConfig.BACKGROUND_COLORS, MyDeviceConfig.BACKGROUND_SCENE -> {
                        val isScene = style.backgroundMode == MyDeviceConfig.BACKGROUND_SCENE
                        if (isScene) {
                            HyperGoDivider()
                            HyperGoDropdownItem(
                                title = stringResource(R.string.device_scene_kind),
                                options = DeviceScene.entries.map { stringResource(it.labelRes) },
                                selectedIndex = style.scene.ordinal,
                                onSelectedIndexChange = { v -> update { copy(scene = DeviceScene.entries[v]) } }
                            )
                            if (lights.isNotEmpty()) {
                                HyperGoDivider()
                                WorkshopLights(style, lights) { light ->
                                    replace(HyperGoApp.str(R.string.preset_applied, light.name)) {
                                        update {
                                            copy(
                                                scene = if (light.base == LightEffect.FLOW) DeviceScene.FLOW else DeviceScene.REFRACTION,
                                                backgroundColors = light.colors, backgroundNightColors = light.nightColors,
                                                sceneShape = light.shape, backgroundSpeed = light.shape.speed
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        HyperGoDivider()
                        // Changes what the preview shows. Another palette is one for both modes again.
                        val editsNight = LocalIsDarkTheme.current && style.backgroundNightColors != null
                        val colors = style.colorsFor(editsNight)
                        LightPalettes(colors, count = 4) { v ->
                            val name = HyperGoApp.str(R.string.light_palette, LIGHT_PALETTES.indexOf(v) + 1)
                            replace(HyperGoApp.str(R.string.preset_applied, name)) { update { copy(backgroundColors = v, backgroundNightColors = null) } }
                        }
                        val labels = listOf(R.string.zone_top_right, R.string.zone_bottom_right, R.string.zone_bottom_left, R.string.zone_top_left)
                        // The lights of the system start at the top right; people read from the top left.
                        val shown = when {
                            !isScene -> listOf(3, 0, 2, 1)
                            style.scene == DeviceScene.REFRACTION -> listOf(0, 1)
                            else -> listOf(0, 1, 2, 3)
                        }
                        for (light in shown) {
                            HyperGoDivider()
                            ColorRow(if (isScene) SCENE_COLORS[light] else labels[light], colors[light], MyDeviceConfig.DEFAULT_COLORS[light]) { v ->
                                val changed = colors.toMutableList().also { it[light] = v }
                                update { if (editsNight) copy(backgroundNightColors = changed) else copy(backgroundColors = changed) }
                            }
                        }
                        HyperGoDivider()
                        val still = stringResource(R.string.light_speed_still)
                        HyperGoSliderItem(
                            title = stringResource(R.string.light_speed),
                            value = (style.backgroundSpeed * 100).roundToInt().toFloat(),
                            valueRange = 0f..MyDeviceConfig.SPEED_RANGE.endInclusive * 100,
                            defaultValue = 100f,
                            unitSuffix = "%",
                            isInteger = true,
                            valueLabel = { if (it.roundToInt() == 0) still else "${it.roundToInt()}%" },
                            onValueChangeFinished = { v -> update { copy(backgroundSpeed = v.roundToInt() / 100f) } }
                        )
                    }

                    MyDeviceConfig.BACKGROUND_IMAGE -> {
                        HyperGoDivider()
                        HyperGoActionItem(
                            title = stringResource(R.string.my_device_choose_picture),
                            trailingText = stringResource(R.string.choose),
                            onClick = { pickImage(MyDeviceConfig.REMOTE_FILE_BACKGROUND) }
                        )
                        HyperGoDivider()
                        HyperGoSliderItem(
                            title = stringResource(R.string.my_device_dim),
                            value = style.backgroundDim.toFloat(),
                            valueRange = 0f..80f,
                            defaultValue = 0f,
                            unitSuffix = "%",
                            isInteger = true,
                            valueLabel = { "${it.roundToInt()}%" },
                            onValueChangeFinished = { v -> update { copy(backgroundDim = v.roundToInt()) } }
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.my_device_cards))
            HyperGoCard {
                HyperGoDropdownItem(
                    title = stringResource(R.string.device_card_style),
                    options = CARD_STYLES.map { stringResource(it) },
                    selectedIndex = style.cardStyle,
                    onSelectedIndexChange = { v -> update { copy(cardStyle = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.device_tiles),
                    summary = stringResource(R.string.device_tiles_summary),
                    checked = style.tiles,
                    onCheckedChange = { v -> update { copy(tiles = v) } }
                )
                if (style.cardStyle == MyDeviceConfig.CARD_SOLID) {
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = stringResource(R.string.my_device_card_opacity),
                        value = style.cardOpacity.toFloat(),
                        valueRange = 0f..100f,
                        defaultValue = 100f,
                        unitSuffix = "%",
                        isInteger = true,
                        valueLabel = { "${it.roundToInt()}%" },
                        onValueChangeFinished = { v -> update { copy(cardOpacity = v.roundToInt()) } }
                    )
                }
                HyperGoDivider()
                val usual = stringResource(R.string.system_default)
                HyperGoSliderItem(
                    title = stringResource(R.string.segment_corner),
                    value = style.cardCorner.toFloat(),
                    valueRange = 0f..40f,
                    defaultValue = -1f,
                    unitSuffix = "dp",
                    isInteger = true,
                    valueLabel = { if (it < -0.5f) usual else "${it.roundToInt()} dp" },
                    onValueChangeFinished = { v -> update { copy(cardCorner = v.roundToInt()) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.my_device_warranty_hide),
                    checked = style.hideWarranty,
                    onCheckedChange = { v -> update { copy(hideWarranty = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.my_device_specs_hide),
                    checked = style.hideSpecs,
                    onCheckedChange = { v -> update { copy(hideSpecs = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.my_device_texts))
            HyperGoCard {
                TextRow(R.string.my_device_name, style.deviceName) { v -> update { copy(deviceName = v) } }
                HyperGoDivider()
                TextRow(R.string.my_device_storage, style.storage) { v -> update { copy(storage = v) } }
                HyperGoDivider()
                TextRow(R.string.my_device_os_version, style.osVersion) { v -> update { copy(osVersion = v) } }
                if (!style.hideSpecs) {
                    HyperGoDivider()
                    TextRow(R.string.my_device_specs_name, style.specsName) { v -> update { copy(specsName = v) } }
                    HyperGoDivider()
                    TextRow(R.string.my_device_processor, style.specsProcessor) { v -> update { copy(specsProcessor = v) } }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.my_device_rows))
            HyperGoCard {
                style.rows.forEachIndexed { index, row ->
                    if (index > 0) HyperGoDivider()
                    HyperGoActionItem(title = row.title, trailingText = rememberTokens(row.value, currentRatio), onClick = { edited = index to row })
                }
                if (style.rows.size < MyDeviceConfig.MAX_ROWS) {
                    if (style.rows.isNotEmpty()) HyperGoDivider()
                    HyperGoActionItem(
                        title = stringResource(R.string.my_device_row_add),
                        summary = stringResource(R.string.my_device_row_add_summary),
                        onClick = { edited = style.rows.size to MyDeviceRow("", "") }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }

    RowDialog(
        edited = edited,
        isNew = edited?.first == style.rows.size,
        onDismiss = { edited = null },
        onDelete = onDelete@{ index ->
            // The button can be tapped once more while the dialog goes away.
            if (edited == null) return@onDelete
            edited = null
            val row = style.rows.getOrNull(index) ?: return@onDelete
            replace(HyperGoApp.str(R.string.item_removed, row.title)) {
                update { copy(rows = rows.filterIndexed { i, _ -> i != index }) }
            }
        },
        onSave = { index, row ->
            update { copy(rows = if (index < rows.size) rows.toMutableList().also { it[index] = row } else rows + row) }
            edited = null
        }
    )
}

/** A text of the page; empty for what the system shows. */
@Composable
private fun TextRow(title: Int, value: String, placeholder: String = "", onChange: (String) -> Unit) = HyperGoTextInputItem(
    title = stringResource(title),
    summary = if (value.isEmpty()) stringResource(R.string.my_device_as_system) else null,
    value = value,
    placeholder = placeholder.ifEmpty { stringResource(R.string.my_device_as_system) },
    onValueConfirm = { onChange(it.replace(Regex("[\\t\\n\\r]"), " ").trim()) }
)

@Composable
private fun ColorRow(title: Int, value: Int, default: Int, onChange: (Int) -> Unit) = HyperGoColorItem(
    title = stringResource(title),
    value = formatColorCode(opaque(value)),
    defaultValue = formatColorCode(opaque(default)),
    onValueConfirm = { code -> parseColorCode(code)?.let { onChange(it.toArgb() and 0xFFFFFF) } }
)

private fun opaque(rgb: Int) = Color(rgb or 0xFF000000.toInt())

@Composable
private fun RowDialog(
    edited: Pair<Int, MyDeviceRow>?,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onDelete: (Int) -> Unit,
    onSave: (Int, MyDeviceRow) -> Unit
) {
    // Stays filled while the dialog goes away.
    var shown by remember { mutableStateOf(edited to isNew) }
    if (edited != null) shown = edited to isNew
    val (row, wasNew) = shown
    var title by remember(edited) { mutableStateOf(TextFieldValue(row?.second?.title.orEmpty(), TextRange(100))) }
    var value by remember(edited) { mutableStateOf(TextFieldValue(row?.second?.value.orEmpty(), TextRange(100))) }
    fun clean(text: String) = text.replace(Regex("[\\t\\n\\r]"), " ").trim()

    HyperGoModalDialog(
        show = edited != null,
        title = stringResource(if (wasNew) R.string.my_device_row_add else R.string.my_device_row_edit),
        onDismissRequest = onDismiss,
        content = {
            HyperGoDialogTextField(title, { title = it }, placeholder = stringResource(R.string.my_device_row_title))
            Spacer(Modifier.height(10.dp))
            HyperGoDialogTextField(value, { value = it }, placeholder = stringResource(R.string.my_device_row_value))
            LiveValues { token ->
                val text = value.text.replaceRange(value.selection.min, value.selection.max, token)
                value = TextFieldValue(text, TextRange(value.selection.min + token.length))
            }
            Spacer(Modifier.height(16.dp))
        },
        actions = {
            if (wasNew) {
                HyperGoDialogButton(stringResource(R.string.cancel), onDismiss, Modifier.weight(1f))
            } else {
                HyperGoDialogButton(
                    stringResource(R.string.light_delete), { row?.let { onDelete(it.first) } }, Modifier.weight(1f), isDestructive = true
                )
            }
            HyperGoDialogButton(
                text = stringResource(R.string.light_save),
                onClick = { row?.let { onSave(it.first, MyDeviceRow(clean(title.text), clean(value.text))) } },
                modifier = Modifier.weight(1f),
                isPrimary = true,
                enabled = title.text.isNotBlank()
            )
        }
    )
}

private fun openMyDevice(context: Context) {
    val intents = listOf(
        android.content.Intent("android.settings.DEVICE_INFO_SETTINGS").setPackage(SETTINGS),
        android.content.Intent(Settings.ACTION_SETTINGS)
    )
    for (intent in intents) {
        if (runCatching { context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
    }
}

// ---- Preview ----

private val PAGE_WIDTH = 407.dp
private val PAGE_HEIGHT = 690.dp
private const val PREVIEW_SCALE = 0.42f

/** The top of the page with the sizes it has in the system settings, only smaller. */
@Composable
private fun MyDevicePreview(style: MyDeviceConfig, currentRatio: Int) {
    val isDark = LocalIsDarkTheme.current
    val context = LocalContext.current
    val shape = RoundedCornerShape(18.dp)
    val ink = if (isDark) Color.White else Color.Black
    val files by RemoteFiles.version.collectAsState()
    val background by rememberImage(MyDeviceConfig.REMOTE_FILE_BACKGROUND, files, style.imageRevision)
    val title by rememberImage(MyDeviceConfig.REMOTE_FILE_TITLE, files, style.imageRevision)
    val logo = remember(context, isDark) { systemDrawable(context, "xiaomi_os_logo_new_lite") }

    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .clearAndSetSemantics {}
                .size(PAGE_WIDTH * PREVIEW_SCALE, PAGE_HEIGHT * PREVIEW_SCALE)
                .clip(shape)
                .background(if (isDark) Color.Black else Color(0xFFF7F7F7))
                .border(1.dp, ink.copy(alpha = 0.12f), shape)
        ) {
            // Sizes of the page stay whole; the picture of it is made smaller.
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .graphicsLayer {
                        scaleX = PREVIEW_SCALE
                        scaleY = PREVIEW_SCALE
                        transformOrigin = TransformOrigin(0f, 0f)
                    }
                    .wrapContentSize(Alignment.TopStart, unbounded = true)
                    .size(PAGE_WIDTH, PAGE_HEIGHT)
            ) {
                val picture = background
                if (style.backgroundMode == MyDeviceConfig.BACKGROUND_IMAGE && picture != null) {
                    Image(picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = style.backgroundDim / 100f)))
                } else if (style.backgroundMode == MyDeviceConfig.BACKGROUND_SCENE) {
                    SceneCanvas(style, isDark, moves = true, Modifier.fillMaxSize())
                } else {
                    MovingLights(style.takeIf { it.backgroundMode == MyDeviceConfig.BACKGROUND_COLORS }, isDark, Modifier.fillMaxSize())
                }

                val isAtStart = style.titleLayout == MyDeviceConfig.LAYOUT_START || style.titleLayout == MyDeviceConfig.LAYOUT_LOW
                val isLow = style.titleLayout == MyDeviceConfig.LAYOUT_LOW
                val text = if (style.titleMode == MyDeviceConfig.TITLE_TEXT && style.titleText.isNotBlank()) rememberTitle(style, isDark) else null
                // The version keeps its distance from a title that is higher than the logo.
                val extra = if (text == null || isLow) 0.dp else with(LocalDensity.current) { ((text.height - text.margin * 2f).toDp() - 46.dp) / 2 }.coerceAtLeast(0.dp)
                val across = if (isAtStart) Alignment.Start else Alignment.CenterHorizontally
                val side = if (isAtStart) 26.dp else 0.dp
                // The logo of the system is 40 dp high, 208 dp below the top edge.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .offset(y = if (isLow) 126.dp else 148.dp)
                        .padding(horizontal = side)
                        .height(if (isLow) 180.dp else 160.dp),
                    contentAlignment = BiasAlignment(if (isAtStart) -1f else 0f, if (isLow) 1f else 0f)
                ) {
                    when (style.titleMode) {
                        MyDeviceConfig.TITLE_HIDDEN -> Unit
                        MyDeviceConfig.TITLE_IMAGE -> title?.let {
                            Image(it, null, Modifier.height(64.dp * style.titleScale).widthIn(max = PAGE_WIDTH - 48.dp), contentScale = ContentScale.Fit)
                        } ?: SystemLogo(logo, ink)

                        MyDeviceConfig.TITLE_TEXT -> if (text == null) SystemLogo(logo, ink) else TitleCanvas(text)
                        else -> SystemLogo(logo, ink)
                    }
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .offset(y = if (isLow) 326.dp else 272.dp + extra)
                        .padding(horizontal = side),
                    horizontalAlignment = across
                ) {
                    if (!style.hideVersion) {
                        val isBadge = style.titleLayout == MyDeviceConfig.LAYOUT_BADGE
                        BasicText(
                            text = rememberTokens(style.versionText.ifEmpty { Build.VERSION.INCREMENTAL.removePrefix("OS").split('.').take(4).joinToString(".") }, currentRatio),
                            style = TextStyle(color = ink.copy(alpha = if (isBadge) 1f else 0.6f), fontSize = 14.sp),
                            modifier = if (isBadge) {
                                Modifier
                                    .background(Color.White.copy(alpha = if (isDark) 0.3f else 0.6f), RoundedCornerShape(50))
                                    .padding(horizontal = 14.dp, vertical = 4.dp)
                            } else {
                                Modifier
                            }
                        )
                    }
                }
                if (!style.hideUpdateButton) {
                    Box(
                        Modifier
                            .align(if (isAtStart) Alignment.TopStart else Alignment.TopCenter)
                            .offset(x = if (isLow) 12.dp else side, y = if (isLow) 434.dp else 398.dp)
                            .size(if (isLow) PAGE_WIDTH - 24.dp else if (isAtStart) 178.dp else 256.dp, 50.dp)
                            .background((if (isDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.6f)), RoundedCornerShape(18.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        BasicText(
                            rememberTokens(style.updateButtonText.ifEmpty { stringResource(R.string.my_device_update_sample) }, currentRatio),
                            style = TextStyle(color = ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
                PreviewRows(style, isDark, ink, currentRatio, Modifier.offset(y = 512.dp))
            }
        }
    }
}

@Composable
private fun PreviewRows(style: MyDeviceConfig, isDark: Boolean, ink: Color, currentRatio: Int, modifier: Modifier) {
    val context = LocalContext.current
    val name = remember(context) { Settings.Global.getString(context.contentResolver, "device_name") ?: Build.MODEL }
    val rows = listOf(
        stringResource(R.string.my_device_name) to style.deviceName.ifEmpty { name },
        stringResource(R.string.my_device_storage) to style.storage.ifEmpty { "128GB/512GB" },
        stringResource(R.string.my_device_os_version) to style.osVersion.ifEmpty { Build.VERSION.INCREMENTAL.removePrefix("OS") }
    ).map { (title, value) -> title to rememberTokens(value, currentRatio) } + style.rows.map { it.title to rememberTokens(it.value, currentRatio) }
    val corner = if (style.cardCorner == MyDeviceConfig.CORNER_SYSTEM) 20 else style.cardCorner
    val shape = RoundedCornerShape(corner.dp)
    val card = when (style.cardStyle) {
        MyDeviceConfig.CARD_GLASS -> Modifier
            .background(if (isDark) Color(0x52484A52) else Color(0x70FFFFFF), shape)
            .border(1.dp, Color.White.copy(alpha = if (isDark) 0.2f else 0.55f), shape)
        MyDeviceConfig.CARD_OUTLINE -> Modifier.border(1.4.dp, ink.copy(alpha = 0.34f), shape)
        MyDeviceConfig.CARD_NONE -> Modifier
        else -> Modifier.background(Color.White.copy(alpha = (if (isDark) 0.14f else 1f) * style.cardOpacity / 100f), shape)
    }
    val place = modifier.padding(horizontal = 12.dp).fillMaxWidth()
    if (style.tiles) {
        Column(place, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (pair in rows.chunked(2)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for ((title, value) in pair) {
                        Column(card.weight(1f).padding(horizontal = 16.dp, vertical = 13.dp)) {
                            BasicText(value, style = TextStyle(color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(5.dp))
                            BasicText(title, style = TextStyle(color = ink.copy(alpha = 0.6f), fontSize = 13.sp), maxLines = 1)
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        return
    }
    Column(place.then(card)) {
        for ((title, value) in rows) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicText(title, style = TextStyle(color = ink, fontSize = 17.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                Spacer(Modifier.weight(1f))
                BasicText(value, style = TextStyle(color = ink.copy(alpha = 0.5f), fontSize = 14.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun SystemLogo(logo: Drawable?, ink: Color) {
    if (logo == null) {
        BasicText("Xiaomi HyperOS", style = TextStyle(color = ink.copy(alpha = 0.75f), fontSize = 38.sp, fontWeight = FontWeight.SemiBold))
        return
    }
    Canvas(Modifier.size(280.dp, 40.dp)) {
        logo.setBounds(0, 0, size.width.roundToInt(), size.height.roundToInt())
        drawIntoCanvas { logo.draw(it.nativeCanvas) }
    }
}

@Composable
private fun rememberImage(file: String, files: Int, revision: Int) = produceState<ImageBitmap?>(null, file, files, revision) {
    value = withContext(Dispatchers.IO) {
        RemoteFiles.file(file)?.let { android.graphics.BitmapFactory.decodeFile(it.path) }?.asImageBitmap()
    }
}

private fun systemDrawable(context: Context, name: String): Drawable? = runCatching {
    val resources = context.packageManager.getResourcesForApplication(SETTINGS)
    val id = resources.getIdentifier(name, "drawable", SETTINGS)
    if (id != 0) resources.getDrawable(id, null) else null
}.getOrNull()

/** The background as the system draws it, with the shader of the system settings if there is one. */
@Composable
private fun MovingLights(style: MyDeviceConfig?, isDark: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val shader = remember(context) {
        runCatching {
            val resources = context.packageManager.getResourcesForApplication(SETTINGS)
            val id = resources.getIdentifier("bg_frag", "raw", SETTINGS)
            RuntimeShader(resources.openRawResource(id).bufferedReader().use { it.readText() })
        }.getOrNull()
    }
    val sets = remember(style?.colorsFor(isDark), isDark) {
        if (style == null) {
            (if (isDark) SYSTEM_NIGHT else SYSTEM_DAY).let { listOf(it, it.copyOfRange(4, 16) + it.copyOfRange(0, 4)) }
        } else {
            listOf(0, 1).map { MyDeviceConfig.lightColors(style.colorsFor(isDark), isDark, it) }
        }
    }
    if (shader == null) {
        val colors = sets[0].toList().chunked(4).map { Color(it[0], it[1], it[2], it[3]) }
        Box(modifier.background(Brush.linearGradient(listOf(colors[3], colors[0], colors[2], colors[1]))))
        return
    }
    val speed = style?.backgroundSpeed ?: 1f
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(speed) {
        if (speed == 0f || !canMove(context)) return@LaunchedEffect
        everyFrame(24) { time += it * speed }
    }
    val brush = remember(shader) { ShaderBrush(shader) }
    Canvas(modifier.graphicsLayer()) {
        // One set of colours turns into the next every few seconds, as on the page itself.
        val phase = (time / 5f) % 2f
        val mix = (if (phase < 1f) phase else 2f - phase).let { it * it * (3 - 2 * it) }
        shader.setFloatUniform("uResolution", size.width, size.height)
        shader.setFloatUniform("uAnimTime", time)
        shader.setFloatUniform("uBound", floatArrayOf(0f, 0.4489f, 1f, 0.5511f))
        shader.setFloatUniform("uTranslateY", 0f)
        shader.setFloatUniform("uPoints", floatArrayOf(0.8f, 0.2f, 1f, 0.8f, 0.9f, 1f, 0.2f, 0.9f, 1f, 0.2f, 0.2f, 1f))
        shader.setFloatUniform("uColors", FloatArray(16) { sets[0][it] + (sets[1][it] - sets[0][it]) * mix })
        shader.setFloatUniform("uAlphaMulti", 1f)
        shader.setFloatUniform("uNoiseScale", 1.5f)
        shader.setFloatUniform("uPointOffset", if (isDark) 0.4f else 0.2f)
        shader.setFloatUniform("uPointRadiusMulti", 1f)
        shader.setFloatUniform("uSaturateOffset", if (isDark) 0.17f else 0.2f)
        shader.setFloatUniform("uLightOffset", if (isDark) 0f else 0.1f)
        drawRect(brush)
    }
}

private val SYSTEM_DAY = floatArrayOf(
    0.58f, 0.74f, 1f, 1f, 1f, 0.9f, 0.93f, 1f, 0.74f, 0.76f, 1f, 1f, 0.97f, 0.77f, 0.84f, 1f
)
private val SYSTEM_NIGHT = floatArrayOf(
    0.07f, 0.15f, 0.79f, 0.5f, 0.62f, 0.21f, 0.67f, 0.5f, 0.06f, 0.25f, 0.84f, 0.5f, 0f, 0.2f, 0.78f, 0.5f
)
