package com.eggfine.hypergo.hook.rules.security

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AppOpsManager
import android.app.usage.UsageEvents.Event
import android.app.usage.UsageEventsQuery
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Process
import android.text.format.DateUtils
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrings
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.util.concurrent.Executors

/** The vendor detail fragment drops the whole details category when the screen component has no duration. */
internal class ScreenUsageDetails {
    private companion object {
        const val HISTOGRAM_ITEM = "com.miui.powercenter.batteryhistory.BatteryHistogramItem"
    }

    @Volatile private var selection: ScreenTimeWindow? = null
    private val worker by lazy { Executors.newSingleThreadExecutor { Thread(it, "HyperGO-screen-time") } }

    fun install(
        module: XposedModule,
        loader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        fun enabled() = config.moduleEnabled && config.system.security.showBatteryScreenUsage
        val model = ReflectHelper.loadClassOrNull(loader, "com.miui.powercenter.PowerMainModel")
        val lists = model?.declaredFields.orEmpty().filter {
            List::class.java.isAssignableFrom(it.type) && !java.lang.reflect.Modifier.isStatic(it.modifiers)
        }.onEach { it.isAccessible = true }
        // OS 4.0.6: v(long firstBucket, long lastBucket, Pair selection). The name is obfuscated.
        model?.declaredMethods?.singleOrNull {
            it.returnType == Void.TYPE && it.parameterTypes.contentEquals(
                arrayOf(Long::class.javaPrimitiveType, Long::class.javaPrimitiveType, android.util.Pair::class.java)
            )
        }?.let { select ->
            ReflectHelper.hookAfter(module, "power_screen_period", select) { chain, _ ->
                selection = null
                if (!enabled()) return@hookAfter
                val first = chain.getArg(0) as Long
                val last = chain.getArg(1) as Long
                if (first < 0 || last < first) return@hookAfter
                // The unfiltered chart passes 0..Long.MAX_VALUE even just after a stats reset.
                // Restrict the query to the same non-shutdown buckets that the ranking summed.
                val buckets = lists.firstNotNullOfOrNull { field ->
                    val items = field.get(chain.thisObject) as? List<*> ?: return@firstNotNullOfOrNull null
                    synchronized(items) {
                        if (items.firstOrNull()?.javaClass?.name != HISTOGRAM_ITEM) return@synchronized null
                        items.mapNotNull { item ->
                            if (ReflectHelper.getFieldValue<Int>(item, "type") == 1) null
                            else ReflectHelper.getFieldValue<Long>(item, "startUTCTime")
                                ?.takeIf { it > 0 && it in first..last }
                        }
                    }
                }
                selection = ScreenTimeWindow.forChart(
                    buckets?.minOrNull() ?: first, buckets?.maxOrNull() ?: last, System.currentTimeMillis()
                )
            }?.let(handles::add)
        } ?: HookLogger.warn(module, "screen_period_missing", "model=PowerMainModel")

        val fragment = ReflectHelper.loadClassOrNull(
            loader, "com.miui.powercenter.legacypowerrank.PowerDetailActivity\$PowerDetailFragment", module
        ) ?: return
        val create = ReflectHelper.findMethodExactOrR8(fragment, "onCreate", Bundle::class.java) ?: return
        ReflectHelper.hookAfter(module, "power_screen_duration", create) { chain, _ ->
            if (!enabled()) return@hookAfter
            val page = chain.thisObject ?: return@hookAfter
            val activity = ReflectHelper.invokeMethod(page, "getActivity") as? Activity ?: return@hookAfter
            if (activity.intent.getIntExtra("drainType", -1) != 5) return@hookAfter
            // Leave a populated vendor details row intact, even when it shows less than one minute.
            val details = ReflectHelper.invokeMethod(page, "findPreference", "category_key_power_usage_details")
            if (details != null && (ReflectHelper.invokeMethod(details, "getPreferenceCount") as? Int ?: 0) > 0) {
                return@hookAfter
            }
            val title = ReflectHelper.invokeMethod(page, "findPreference", "preference_key_power_usage_details_title")
                ?: return@hookAfter
            val window = selection
            if (window == null) HookLogger.warn(module, "screen_period_unavailable", "source=power_chart")
            val context = activity.applicationContext
            val target = WeakReference(title)
            val host = WeakReference(activity)
            worker.execute {
                val duration = runCatching { window?.let { readScreenTime(context, it) } }
                    .onFailure { HookLogger.warn(module, "screen_usage_unavailable", "source=usage_events", it) }
                    .getOrNull()
                val label = if (duration == null) {
                    HookStrings.get(module, context, R.string.screen_duration_unavailable)
                } else {
                    HookStrings.get(module, context, R.string.screen_duration_value,
                        DateUtils.formatElapsedTime(duration / 1000))
                }
                host.get()?.runOnUiThread {
                    val owner = host.get() ?: return@runOnUiThread
                    if (!enabled() || owner.isDestroyed || owner.isFinishing || label.isBlank()) return@runOnUiThread
                    ReflectHelper.invokeMethod(target.get(), "setSummary", label)
                }
            }
        }?.let(handles::add)
    }

    // This runs under Security Center's UID. HyperGO itself neither declares nor requests usage access.
    @SuppressLint("MissingPermission")
    private fun readScreenTime(context: Context, window: ScreenTimeWindow): Long? {
        val ops = context.getSystemService(AppOpsManager::class.java) ?: return null
        when (ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.opPackageName)) {
            AppOpsManager.MODE_ALLOWED -> Unit
            AppOpsManager.MODE_DEFAULT -> {
                if (context.checkSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) != PackageManager.PERMISSION_GRANTED) {
                    return null
                }
            }
            else -> return null
        }
        val manager = context.getSystemService(UsageStatsManager::class.java) ?: return null
        // API 35+. Filter in the service so no app usage history is requested or retained.
        // Android can report DEVICE_STARTUP just after the first SCREEN_INTERACTIVE of a boot.
        // Only an actual screen-off or shutdown event ends an interactive interval.
        val query = UsageEventsQuery.Builder(window.start - 24 * ScreenTimeWindow.HOUR, window.end)
            .setEventTypes(Event.SCREEN_INTERACTIVE, Event.SCREEN_NON_INTERACTIVE,
                Event.DEVICE_SHUTDOWN)
            .build()
        val events = manager.queryEvents(query) ?: return null
        val item = Event()
        val counter = ScreenTimeCounter(window)
        while (events.getNextEvent(item)) {
            when (item.eventType) {
                Event.SCREEN_INTERACTIVE -> counter.record(item.timeStamp, true)
                Event.SCREEN_NON_INTERACTIVE, Event.DEVICE_SHUTDOWN ->
                    counter.record(item.timeStamp, false)
            }
        }
        return counter.durationMillis()
    }
}
