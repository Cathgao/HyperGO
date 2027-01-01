package com.eggfine.hypergo.hook.core

import android.app.ActivityManager
import android.content.Context
import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.os.Build
import android.os.SystemClock
import java.util.Date
import java.util.Locale

/** What the texts on the "My device" page can contain besides the tokens of [SegmentTokens]. */
object DeviceTokens {
    const val UPTIME = "{uptime}"
    const val MEMORY = "{ram}"
    const val KERNEL = "{kernel}"
    const val PATCH = "{patch}"

    fun hasTokens(text: String): Boolean = '{' in text

    /** [currentRatio] is the setting for the unit of the current, see [BatteryCurrent.milliamps]. */
    fun render(context: Context, text: String, currentRatio: Int): String {
        if (!hasTokens(text)) return text
        var out = text
        if (UPTIME in out) out = out.replace(UPTIME, uptime())
        if (MEMORY in out) out = out.replace(MEMORY, memory(context))
        if (KERNEL in out) out = out.replace(KERNEL, System.getProperty("os.version").orEmpty())
        if (PATCH in out) out = out.replace(PATCH, Build.VERSION.SECURITY_PATCH)
        return if (hasTokens(out)) SegmentTokens.render(out, Date(), Locale.getDefault(), BatteryValues.read(context, currentRatio)) else out
    }

    private fun uptime(): String {
        val minutes = SystemClock.elapsedRealtime() / 60_000
        val format = MeasureFormat.getInstance(Locale.getDefault(), MeasureFormat.FormatWidth.SHORT)
        val days = Measure(minutes / 1440, MeasureUnit.DAY)
        val hours = Measure(minutes / 60 % 24, MeasureUnit.HOUR)
        return if (minutes >= 1440) format.formatMeasures(days, hours) else format.formatMeasures(hours, Measure(minutes % 60, MeasureUnit.MINUTE))
    }

    private fun memory(context: Context): String {
        val info = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(info) ?: return ""
        val gigabyte = 1024f * 1024f * 1024f
        return "%.1f/%.1f GB".format(Locale.getDefault(), (info.totalMem - info.availMem) / gigabyte, info.totalMem / gigabyte)
    }
}
