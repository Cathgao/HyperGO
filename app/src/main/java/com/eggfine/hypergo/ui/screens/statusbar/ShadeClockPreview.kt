package com.eggfine.hypergo.ui.screens.statusbar

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.AppLanguage
import com.eggfine.hypergo.hook.core.SegmentTokens
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.shadeDatePattern
import com.eggfine.hypergo.hook.core.shadeTimePattern
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
import java.text.SimpleDateFormat
import java.util.Date
import kotlinx.coroutines.delay

/** Show the notification header separately from the small clock in the pinned status bar. */
@Composable
internal fun ShadeClockPreview(config: StatusBarConfig) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val locale = remember(context) { AppLanguage.systemLocale(context) }
    val is24 = DateFormat.is24HourFormat(context)
    val timePattern = config.shadeTimePattern(is24)
    val datePattern = config.shadeDatePattern
    val (date, time) = remember(locale, is24) {
        fun formatter(skeleton: String) = SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
        formatter("MMMEd") to formatter(if (is24) "Hm" else "hm")
    }
    val interval = if (SegmentTokens.dateHasSeconds(timePattern) || SegmentTokens.dateHasSeconds(datePattern)) 1000L else 60_000L
    val now by produceState(Date(), owner, interval) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val epoch = System.currentTimeMillis()
                value = Date(epoch)
                delay(interval - epoch % interval)
            }
        }
    }
    val colors = LocalHyperGoColors.current
    Column(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
            .background(colors.primaryText.copy(alpha = .05f), RoundedCornerShape(18.dp))
            .heightIn(min = 116.dp).padding(12.dp),
        horizontalAlignment = if (config.centerShadeClock) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.Center
    ) {
        val align = if (config.centerShadeClock) TextAlign.Center else TextAlign.Start
        val dateRow = @Composable {
            BasicText(
                if (datePattern.isBlank()) date.format(now)
                else SegmentTokens.dateText(datePattern, now, locale) ?: stringResource(R.string.invalid_pattern),
                style = TextStyle(color = colors.secondaryText, fontSize = 14.sp, textAlign = align),
                maxLines = 2
            )
        }
        if (config.centerShadeClock) dateRow()
        BasicText(
            SegmentTokens.patternText(timePattern, now, locale) ?: time.format(now),
            style = TextStyle(
                color = colors.primaryText, fontWeight = FontWeight.Normal,
                textAlign = align, fontFeatureSettings = "tnum"
            ),
            autoSize = TextAutoSize.StepBased(16.sp, (46f * config.centerShadeClockScale).sp, 1.sp),
            maxLines = 2, softWrap = false
        )
        if (!config.centerShadeClock) dateRow()
    }
}
