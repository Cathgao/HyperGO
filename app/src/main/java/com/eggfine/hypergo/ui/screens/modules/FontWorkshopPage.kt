package com.eggfine.hypergo.ui.screens.modules

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.font.FontAdjust
import com.eggfine.hypergo.font.FontFile
import com.eggfine.hypergo.font.FontWorkshop
import com.eggfine.hypergo.font.ThemeFont
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoBottomSheet
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoPageList
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSliderItem
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.HyperGoTextInputItem
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

private const val THEME_MANAGER = "com.android.thememanager"

/** Adjusts a font file and turns it into a font for the theme manager. */
@Composable
fun FontWorkshopPage(
    contentPadding: PaddingValues,
    modifier: Modifier,
    onUseInStatusBar: (ByteArray) -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var font by remember { mutableStateOf<FontFile?>(null) }
    var adjust by remember { mutableStateOf(FontWorkshop.adjust(context)) }
    var title by remember { mutableStateOf(FontWorkshop.title(context)) }
    var typeface by remember { mutableStateOf<Typeface?>(null) }
    var busy by remember { mutableStateOf(false) }
    var themeFonts by remember { mutableStateOf<List<ThemeFont>?>(null) }

    fun update(newAdjust: FontAdjust = adjust, newTitle: String = title) {
        adjust = newAdjust
        title = newTitle
        FontWorkshop.save(context, newAdjust, newTitle)
    }

    /** Runs one thing at a time; the font is large enough that two would fight for memory. */
    fun work(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                onMessage(context.getString(R.string.workshop_font_unusable))
            } catch (_: OutOfMemoryError) {
                onMessage(context.getString(R.string.workshop_font_unusable))
            } finally {
                busy = false
            }
        }
    }

    fun load(read: suspend () -> FontFile) = work {
        val loaded = read()
        font = loaded
        update(FontAdjust(), loaded.name.ifBlank { context.getString(R.string.workshop_default_name) })
    }

    LaunchedEffect(Unit) { font = FontWorkshop.open(context) }
    LaunchedEffect(font, adjust) {
        val current = font ?: return@LaunchedEffect
        delay(120)
        typeface = FontWorkshop.preview(context, current, adjust)
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) load { FontWorkshop.import(context, uri) }
    }

    fun export(uri: Uri?, write: suspend (FontFile, Uri) -> Boolean) {
        val current = font
        if (uri == null || current == null) return
        work {
            onMessage(context.getString(if (write(current, uri)) R.string.workshop_exported else R.string.workshop_export_failed))
        }
    }

    val themeExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        export(uri) { file, target -> FontWorkshop.exportTheme(context, target, file, adjust, title) }
    }
    val fontExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("font/ttf")) { uri ->
        export(uri) { file, target -> FontWorkshop.exportFont(context, target, file, adjust, title) }
    }

    HyperGoPageList(
        contentPadding = contentPadding,
        modifier = modifier,
        pinned = { if (font != null) FontPreview(typeface) }
    ) {
        item {
            HyperGoCard {
                font?.let {
                    HyperGoActionItem(title = it.name.ifBlank { title }, summary = describe(it))
                    HyperGoDivider()
                }
                HyperGoActionItem(
                    title = stringResource(R.string.workshop_open_file),
                    summary = stringResource(R.string.workshop_open_file_summary),
                    trailingText = stringResource(if (busy) R.string.workshop_working else R.string.choose),
                    onClick = { if (!busy) picker.launch(arrayOf("*/*")) }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.workshop_from_themes),
                    summary = stringResource(R.string.workshop_from_themes_summary),
                    trailingText = stringResource(R.string.choose),
                    onClick = {
                        work {
                            val found = FontWorkshop.themeFonts()
                            when {
                                found == null -> onMessage(context.getString(R.string.workshop_needs_root))
                                found.isEmpty() -> onMessage(context.getString(R.string.workshop_no_theme_fonts))
                                else -> themeFonts = found
                            }
                        }
                    }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        val current = font ?: return@HyperGoPageList
        item {
            HyperGoSectionTitle(stringResource(R.string.workshop_adjust))
            HyperGoCard {
                HyperGoActionItem(
                    title = stringResource(R.string.workshop_match_system),
                    summary = stringResource(R.string.workshop_match_system_summary),
                    onClick = { work { update(FontWorkshop.matchSystem(context, current, adjust)) } }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = stringResource(R.string.workshop_size),
                    value = (adjust.scale * 100f).roundToInt().toFloat(),
                    valueRange = FontWorkshop.SCALE_RANGE.start * 100f..FontWorkshop.SCALE_RANGE.endInclusive * 100f,
                    valueLabel = { "${it.roundToInt()}%" },
                    defaultValue = 100f,
                    unitSuffix = "%",
                    isInteger = true,
                    onValueChangeFinished = { update(adjust.copy(scale = it.roundToInt() / 100f)) }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = stringResource(R.string.row_vertical_position),
                    summary = stringResource(R.string.workshop_position_summary),
                    value = (adjust.offset * 100f).roundToInt().toFloat(),
                    valueRange = FontWorkshop.OFFSET_RANGE.start * 100f..FontWorkshop.OFFSET_RANGE.endInclusive * 100f,
                    valueLabel = { signed(it) },
                    defaultValue = 0f,
                    isInteger = true,
                    onValueChangeFinished = { update(adjust.copy(offset = it.roundToInt() / 100f)) }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = stringResource(R.string.segment_weight),
                    summary = stringResource(
                        when {
                            current.weightAxis != null -> R.string.workshop_weight_variable
                            current.canChangeWeight -> R.string.workshop_weight_outline
                            else -> R.string.workshop_weight_unsupported
                        }
                    ),
                    value = adjust.weight.toFloat(),
                    valueRange = -100f..100f,
                    valueLabel = { signed(it) },
                    enabled = current.canChangeWeight,
                    defaultValue = 0f,
                    isInteger = true,
                    onValueChangeFinished = { update(adjust.copy(weight = it.roundToInt())) }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.workshop_line_height),
                    summary = stringResource(R.string.workshop_line_height_summary),
                    checked = adjust.systemLineHeight,
                    onCheckedChange = { update(adjust.copy(systemLineHeight = it)) }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.workshop_export))
            HyperGoCard {
                HyperGoTextInputItem(
                    title = stringResource(R.string.workshop_name),
                    value = title,
                    onValueConfirm = { name -> if (name.isNotBlank()) update(newTitle = name.trim()) }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.workshop_export_theme),
                    summary = stringResource(R.string.workshop_export_theme_summary),
                    onClick = { if (!busy) themeExport.launch("${fileName(title)}.mtz") }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.workshop_open_themes),
                    summary = stringResource(R.string.workshop_open_themes_summary),
                    onClick = { if (!openThemes(context)) onMessage(context.getString(R.string.workshop_themes_missing)) }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.workshop_export_font),
                    summary = stringResource(R.string.workshop_export_font_summary),
                    onClick = { if (!busy) fontExport.launch("${fileName(title)}.ttf") }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.workshop_use_in_status_bar),
                    summary = stringResource(R.string.workshop_use_in_status_bar_summary),
                    onClick = {
                        work {
                            val bytes = withContext(Dispatchers.Default) {
                                ByteArrayOutputStream().also { current.write(it, adjust, title) }.toByteArray()
                            }
                            onUseInStatusBar(bytes)
                        }
                    }
                )
            }
            Spacer(Modifier.height(6.dp))
        }
    }

    // Stays filled while the sheet slides out.
    var shownFonts by remember { mutableStateOf(emptyList<ThemeFont>()) }
    themeFonts?.let { shownFonts = it }
    HyperGoBottomSheet(
        show = themeFonts != null,
        title = stringResource(R.string.workshop_from_themes),
        onDismiss = { themeFonts = null }
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            shownFonts.forEachIndexed { index, item ->
                if (index > 0) HyperGoDivider()
                HyperGoActionItem(
                    title = item.title,
                    summary = Formatter.formatShortFileSize(context, item.sizeBytes),
                    onClick = {
                        themeFonts = null
                        load { FontWorkshop.import(context, item) }
                    }
                )
            }
        }
    }
}

@Composable
private fun describe(font: FontFile): String {
    val kind = font.weightAxis?.let {
        stringResource(R.string.workshop_kind_variable, it.min.roundToInt(), it.max.roundToInt())
    } ?: stringResource(R.string.workshop_kind_static)
    return stringResource(R.string.workshop_font_info, kind, font.glyphCount)
}

private fun signed(value: Float): String = value.roundToInt().let { if (it > 0) "+$it" else "$it" }

private fun fileName(title: String): String = title.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_").take(60)

private fun openThemes(context: Context): Boolean = runCatching {
    val intent = context.packageManager.getLaunchIntentForPackage(THEME_MANAGER) ?: return false
    context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}.isSuccess

/**
 * Lines of text that start in the system font and go on in the new one, within the line height the new one
 * asks for, so differences in size and position stand out.
 */
@Composable
private fun FontPreview(typeface: Typeface?) {
    val colors = LocalHyperGoColors.current
    val systemLabel = stringResource(R.string.workshop_preview_system)
    val paint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    Canvas(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.elevatedSurface)
            .height(172.dp)
    ) {
        val canvas = drawContext.canvas.nativeCanvas
        val padding = 16.dp.toPx()
        var top = 12.dp.toPx()

        /** Draws [system] and [own] on one baseline, made to fit, and returns the paint size used. */
        fun line(system: String, own: String, size: Float) {
            fun width(text: String, face: Typeface?): Float {
                paint.typeface = face
                paint.textSize = size
                return paint.measureText(text)
            }
            val fit = ((this.size.width - padding * 2) / (width(system, Typeface.DEFAULT) + width(own, typeface))).coerceAtMost(1f)
            paint.typeface = typeface ?: Typeface.DEFAULT
            paint.textSize = size * fit
            val metrics = paint.fontMetrics
            val baseline = top - metrics.ascent
            val start = padding + if (system.isEmpty()) 0f else {
                paint.typeface = Typeface.DEFAULT
                paint.color = colors.secondaryText.toArgb()
                canvas.drawText(system, padding, baseline, paint)
                paint.measureText(system)
            }
            if (typeface != null) {
                paint.typeface = typeface
                paint.color = colors.primaryText.toArgb()
                canvas.drawText(own, start, baseline, paint)
            }
            top = baseline + metrics.descent
            drawLine(
                color = Color(colors.secondaryText.toArgb()).copy(alpha = 0.25f),
                start = Offset(padding, top),
                end = Offset(this.size.width - padding, top),
                strokeWidth = 1f
            )
            top += 4.dp.toPx()
        }

        line("", "09:41 永国", 40.dp.toPx())
        line("$systemLabel 国H8 ", "国H8 天地玄黄", 22.dp.toPx())
        line("", "AaBbCcGg 0123456789 ¥%", 18.dp.toPx())
        line("", "宇宙洪荒，日月盈昃。HyperOS", 14.dp.toPx())
    }
}
