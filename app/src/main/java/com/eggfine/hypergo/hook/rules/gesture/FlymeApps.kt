package com.eggfine.hypergo.hook.rules.gesture

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.icu.text.Transliterator
import com.eggfine.hypergo.hook.core.FlymeConfig
import com.eggfine.hypergo.hook.core.ReflectHelper
import java.text.Collator
import java.util.Locale

internal data class PanelApp(val component: ComponentName, val label: String, val initial: String, val icon: Bitmap) {
    val pkg get() = component.packageName
}

/** Build off the main thread. Store one small raster per launcher icon, never an Activity. */
internal class FlymeApps private constructor(
    val all: List<PanelApp>,
    val home: ComponentName?
) {
    private val byPackage = all.associateBy { it.pkg }
    private val byInitial = all.groupBy { it.initial }.toSortedMap()
    private val preferred = listOf("com.tencent.mm", "com.tencent.mobileqq", "com.miui.notes", "com.miui.calculator",
        "com.android.browser", "com.miui.gallery", "com.android.settings", "com.android.deskclock",
        "com.google.android.calculator", "com.google.android.apps.messaging", "com.android.chrome")

    fun favorites(csv: String) = FlymeConfig.packages(csv).mapNotNull { byPackage[it] }

    fun shelf(cfg: FlymeConfig, right: Boolean): List<PanelApp> {
        val chosen = cfg.apps(right)
        if (chosen.isNotEmpty()) return chosen.mapNotNull { byPackage[it] }
        return (preferred.mapNotNull { byPackage[it] } + all).distinctBy { it.pkg }.take(FlymeConfig.MAX_APPS)
    }

    fun groups(cfg: FlymeConfig, right: Boolean): Map<String, List<PanelApp>> = buildMap {
        val first = favorites(cfg.pinned(right))
        if (first.isNotEmpty()) put("★", first)
        byInitial.forEach { (key, value) -> if (key != "#") put(key, value) }
        byInitial["#"]?.let { put("#", it) }
    }

    fun onHome(context: Context): Boolean {
        val top = topTask(context)?.topActivity ?: return false
        return top == home || (top.packageName == "com.miui.home" && top.className == "com.miui.home.launcher.Launcher")
    }

    companion object {
        val EMPTY = FlymeApps(emptyList(), null)

        /**
         * A rear display can have its own resumed launcher. Only look at the top task
         * of the default display, never a launcher somewhere underneath a regular app.
         */
        @Suppress("DEPRECATION")
        fun topTask(context: Context): ActivityManager.RunningTaskInfo? =
            context.getSystemService(ActivityManager::class.java)?.getRunningTasks(8)?.firstOrNull { task ->
                (ReflectHelper.getFieldValue<Int>(task, "displayId") ?: 0) == 0 &&
                    ReflectHelper.getFieldValue<Boolean>(task, "isVisible") != false
            }

        /** The app that is the home screen at the moment. */
        fun homeOf(context: Context): ComponentName? = context.packageManager.resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY
        )?.activityInfo?.let { ComponentName(it.packageName, it.name) }

        @Suppress("DEPRECATION")
        fun load(context: Context): FlymeApps {
            val pm = context.packageManager
            val locale = context.resources.configuration.locales[0] ?: Locale.getDefault()
            val collator = Collator.getInstance(locale)
            val pinyin = runCatching { Transliterator.getInstance("Han-Latin; Latin-ASCII") }.getOrNull()
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val home = homeOf(context)
            val launchers = pm.queryIntentActivities(launcher, 0)
            // Bound the process-wide icon cache on devices with large workspaces.
            val maxEdge = kotlin.math.sqrt(6_000_000.0 / launchers.size.coerceAtLeast(1)).toInt().coerceIn(32, 144)
            val px = (50 * context.resources.displayMetrics.density).toInt().coerceIn(32, maxEdge)
            val apps = launchers.asSequence()
                .filter { it.activityInfo.exported && it.activityInfo.enabled }
                .distinctBy { it.activityInfo.packageName }
                .mapNotNull { info ->
                    runCatching {
                        val ai = info.activityInfo
                        val label = info.loadLabel(pm).toString().trim().ifEmpty { ai.packageName }
                        val letter = (pinyin?.transliterate(label.take(4)) ?: label).firstOrNull()?.uppercaseChar()
                        val icon = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
                        info.loadIcon(pm).apply { setBounds(0, 0, px, px); draw(Canvas(icon)) }
                        PanelApp(ComponentName(ai.packageName, ai.name), label,
                            if (letter != null && letter in 'A'..'Z') letter.toString() else "#", icon)
                    }.getOrNull()
                }.toList().sortedWith { a, b -> collator.compare(a.label, b.label) }
            return FlymeApps(apps, home)
        }
    }
}
