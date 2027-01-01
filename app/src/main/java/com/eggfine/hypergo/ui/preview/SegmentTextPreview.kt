package com.eggfine.hypergo.ui.preview

import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.AppLanguage
import com.eggfine.hypergo.hook.core.BatteryValues
import com.eggfine.hypergo.hook.core.DualRowLayout
import com.eggfine.hypergo.hook.core.RowItem
import com.eggfine.hypergo.hook.core.SegmentCodec
import com.eggfine.hypergo.hook.core.SegmentRenderer
import com.eggfine.hypergo.hook.core.SegmentScale
import com.eggfine.hypergo.hook.core.SegmentText
import com.eggfine.hypergo.hook.core.SegmentTokens
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.WeatherValues
import java.util.Date
import kotlin.math.ceil

/** Size of the status bar clock, which custom texts use unless a segment has its own. */
private const val CLOCK_SIZE_SP = 13.6f

/** Draws [text] with the renderer of the status bar. [scale] is the size compared to the real one. */
@Composable
fun SegmentTextPreview(
    text: SegmentText,
    nowMillis: Long,
    color: Color,
    scale: Float,
    typeface: Typeface,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val locale = remember(context) { AppLanguage.systemLocale(context) }
    val battery = remember(text, nowMillis / 3000L) {
        if (SegmentTokens.needsBattery(text)) BatteryValues.read(context) else null
    }
    val weather = sampleWeather()
    val layout = remember(text, nowMillis, color, scale, typeface, battery, weather, density) {
        val sp = density.density * density.fontScale * scale
        val content = SegmentRenderer.build(
            text, Date(nowMillis), locale, battery, weather, SegmentScale(density.density * scale, sp)
        ) { backgroundLightFor(color) }
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG or TextPaint.SUBPIXEL_TEXT_FLAG).apply {
            this.typeface = typeface
            this.color = color.toArgb()
            textSize = CLOCK_SIZE_SP * sp
        }
        val width = ceil(Layout.getDesiredWidth(content, paint)).toInt().coerceAtLeast(1)
        StaticLayout.Builder.obtain(content, 0, content.length, paint, width)
            .setIncludePad(false)
            .setLineSpacing(0f, text.lineSpacing)
            .setAlignment(
                when (text.align) {
                    1 -> Layout.Alignment.ALIGN_CENTER
                    2 -> Layout.Alignment.ALIGN_OPPOSITE
                    else -> Layout.Alignment.ALIGN_NORMAL
                }
            )
            .build()
    }
    val size = with(density) { layout.width.toDp() to layout.height.toDp() }
    Canvas(modifier.size(size.first, size.second)) {
        drawIntoCanvas { layout.draw(it.nativeCanvas) }
    }
}

/** The background of a preview that is drawn in [ink], as the status bar would see it. */
internal fun backgroundLightFor(ink: Color): Float = if (ink.luminance() < 0.5f) 1f else 0f

/** The weather app only answers the system, so previews show an example. */
@Composable
internal fun sampleWeather(): WeatherValues {
    val condition = stringResource(R.string.weather_sample)
    return remember(condition) { WeatherValues(condition, temperature = 23, high = 27, low = 18) }
}

/** How often a preview of [config] has to be drawn again. */
internal fun previewInterval(config: StatusBarConfig): Long {
    val texts = buildList {
        if (config.clockEnabled && config.clockSegmentsEnabled) add(config.clockSegmentText)
        if (config.dualRowEnabled) addAll(config.dualRowLayout.decodedTexts())
    }
    val seconds = config.clockEnabled && !config.clockSegmentsEnabled &&
        (config.clockShowSeconds || SegmentTokens.dateHasSeconds(config.clockPatternStatusBar))
    return if (seconds || texts.any { SegmentTokens.paceOf(it) == SegmentTokens.Pace.SECOND }) 1000L else 3000L
}

private fun DualRowLayout.decodedTexts(): List<SegmentText> = texts.values.map { SegmentCodec.decode(it).text }

internal fun DualRowLayout.text(item: RowItem.Text): SegmentText = SegmentCodec.decode(texts[item.id].orEmpty()).text
