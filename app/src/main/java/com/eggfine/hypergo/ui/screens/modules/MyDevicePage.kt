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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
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
import com.eggfine.hypergo.hook.core.MyDeviceConfig
import com.eggfine.hypergo.hook.core.MyDeviceRow
import com.eggfine.hypergo.hook.core.SystemModulesConfig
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
import com.eggfine.hypergo.ui.designsystem.formatColorCode
import com.eggfine.hypergo.ui.designsystem.parseColorCode
import com.eggfine.hypergo.ui.light.canMove
import com.eggfine.hypergo.ui.screens.LightPalettes
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val SETTINGS = "com.android.settings"

/** The look of the "My device" page of the system settings, with that page as it then looks. */
@Composable
fun MyDevicePage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem,
    onImportImage: (String, Uri) -> Unit
) {
    val style = config.myDevice
    val context = LocalContext.current
    fun update(change: MyDeviceConfig.() -> MyDeviceConfig) = onUpdate { it.copy(myDevice = it.myDevice.change()) }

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
        pinned = if (style.enabled) ({ MyDevicePreview(style) }) else null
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
                        valueLabel = { "${tens(it)}" },
                        onValueChangeFinished = { v -> update { copy(titleWeight = tens(v)) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.my_device_title_gradient),
                        summary = stringResource(R.string.my_device_title_gradient_summary),
                        checked = style.titleGradient,
                        onCheckedChange = { v -> update { copy(titleGradient = v) } }
                    )
                    if (style.titleGradient) {
                        HyperGoDivider()
                        ColorRow(R.string.my_device_color_start, style.titleColorStart, MyDeviceConfig().titleColorStart) { v ->
                            update { copy(titleColorStart = v) }
                        }
                        HyperGoDivider()
                        ColorRow(R.string.my_device_color_end, style.titleColorEnd, MyDeviceConfig().titleColorEnd) { v ->
                            update { copy(titleColorEnd = v) }
                        }
                    }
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
                        stringResource(R.string.my_device_picture)
                    ),
                    selectedIndex = style.backgroundMode,
                    onSelectedIndexChange = { v -> update { copy(backgroundMode = v) } }
                )
                when (style.backgroundMode) {
                    MyDeviceConfig.BACKGROUND_COLORS -> {
                        HyperGoDivider()
                        LightPalettes(style.backgroundColors, count = 4) { v -> update { copy(backgroundColors = v) } }
                        val labels = listOf(R.string.zone_top_right, R.string.zone_bottom_right, R.string.zone_bottom_left, R.string.zone_top_left)
                        // The lights of the system start at the top right; people read from the top left.
                        for (light in listOf(3, 0, 2, 1)) {
                            HyperGoDivider()
                            ColorRow(labels[light], style.backgroundColors[light], MyDeviceConfig.DEFAULT_COLORS[light]) { v ->
                                update { copy(backgroundColors = backgroundColors.toMutableList().also { it[light] = v }) }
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
                HyperGoDivider()
                val usual = stringResource(R.string.system_default)
                HyperGoSliderItem(
                    title = stringResource(R.string.segment_corner),
                    value = style.cardCorner.toFloat(),
                    valueRange = -1f..40f,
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
                    HyperGoActionItem(title = row.title, trailingText = row.value, onClick = { edited = index to row })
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
        onDelete = { index ->
            update { copy(rows = rows.filterIndexed { i, _ -> i != index }) }
            edited = null
        },
        onSave = { index, row ->
            update { copy(rows = if (index < rows.size) rows.toMutableList().also { it[index] = row } else rows + row) }
            edited = null
        }
    )
}

private fun tens(value: Float): Int = (value / 10f).roundToInt() * 10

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
private fun MyDevicePreview(style: MyDeviceConfig) {
    val isDark = LocalIsDarkTheme.current
    val context = LocalContext.current
    val shape = RoundedCornerShape(18.dp)
    val ink = if (isDark) Color.White else Color.Black
    val files by HyperGoApp.remoteFileVersion.collectAsState()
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
                } else {
                    MovingLights(style.takeIf { it.backgroundMode == MyDeviceConfig.BACKGROUND_COLORS }, isDark, Modifier.fillMaxSize())
                }

                // The logo of the system is 40 dp high, 208 dp below the top edge.
                Box(Modifier.fillMaxWidth().offset(y = 178.dp).height(100.dp), contentAlignment = Alignment.Center) {
                    when (style.titleMode) {
                        MyDeviceConfig.TITLE_HIDDEN -> Unit
                        MyDeviceConfig.TITLE_IMAGE -> title?.let {
                            Image(it, null, Modifier.height(64.dp * style.titleScale).widthIn(max = PAGE_WIDTH - 48.dp), contentScale = ContentScale.Fit)
                        } ?: SystemLogo(logo, ink)

                        MyDeviceConfig.TITLE_TEXT -> if (style.titleText.isBlank()) SystemLogo(logo, ink) else {
                            val size = 38.sp * style.titleScale
                            val weight = FontWeight(style.titleWeight)
                            BasicText(
                                text = style.titleText,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Clip,
                                style = if (style.titleGradient) {
                                    TextStyle(
                                        brush = Brush.horizontalGradient(listOf(opaque(style.titleColorStart), opaque(style.titleColorEnd))),
                                        fontSize = size, fontWeight = weight
                                    )
                                } else {
                                    TextStyle(color = ink.copy(alpha = 0.75f), fontSize = size, fontWeight = weight)
                                }
                            )
                        }

                        else -> SystemLogo(logo, ink)
                    }
                }
                if (!style.hideVersion) {
                    BasicText(
                        text = style.versionText.ifEmpty { Build.VERSION.INCREMENTAL.removePrefix("OS").split('.').take(4).joinToString(".") },
                        style = TextStyle(color = ink.copy(alpha = 0.6f), fontSize = 14.sp),
                        modifier = Modifier.align(Alignment.TopCenter).offset(y = 272.dp)
                    )
                }
                if (!style.hideUpdateButton) {
                    Box(
                        Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = 398.dp)
                            .size(256.dp, 50.dp)
                            .background((if (isDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.6f)), RoundedCornerShape(18.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        BasicText(
                            style.updateButtonText.ifEmpty { stringResource(R.string.my_device_update_sample) },
                            style = TextStyle(color = ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
                PreviewRows(style, isDark, ink, Modifier.offset(y = 512.dp))
            }
        }
    }
}

@Composable
private fun PreviewRows(style: MyDeviceConfig, isDark: Boolean, ink: Color, modifier: Modifier) {
    val context = LocalContext.current
    val name = remember(context) { Settings.Global.getString(context.contentResolver, "device_name") ?: Build.MODEL }
    val rows = listOf(
        stringResource(R.string.my_device_name) to style.deviceName.ifEmpty { name },
        stringResource(R.string.my_device_storage) to style.storage.ifEmpty { "128GB/512GB" },
        stringResource(R.string.my_device_os_version) to style.osVersion.ifEmpty { Build.VERSION.INCREMENTAL.removePrefix("OS") }
    ) + style.rows.map { it.title to it.value }
    val corner = if (style.cardCorner == MyDeviceConfig.CORNER_SYSTEM) 20 else style.cardCorner
    val color = if (isDark) Color.White.copy(alpha = 0.14f * style.cardOpacity / 100f) else Color.White.copy(alpha = style.cardOpacity / 100f)
    Column(
        modifier
            .padding(horizontal = 12.dp)
            .fillMaxWidth()
            .background(color, RoundedCornerShape(corner.dp))
    ) {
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
        HyperGoApp.getMirroredRemoteFile(file)?.let { android.graphics.BitmapFactory.decodeFile(it.path) }?.asImageBitmap()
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
    val sets = remember(style?.backgroundColors, isDark) {
        if (style == null) {
            (if (isDark) SYSTEM_NIGHT else SYSTEM_DAY).let { listOf(it, it.copyOfRange(4, 16) + it.copyOfRange(0, 4)) }
        } else {
            listOf(0, 1).map { MyDeviceConfig.lightColors(style.backgroundColors, isDark, it) }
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
        var last = withFrameNanos { it }
        while (true) {
            delay(24)
            withFrameNanos { now ->
                time += (now - last) / 1e9f * speed
                last = now
            }
        }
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
