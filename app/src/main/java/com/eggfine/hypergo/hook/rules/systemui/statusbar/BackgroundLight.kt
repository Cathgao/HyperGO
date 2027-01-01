package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.view.View
import android.widget.TextView
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.StatusBarConfig

/**
 * How light the background behind a part of the status bar is, from 0 to 1, as HyperOS tells its own icons.
 *
 * The system moves from one to the other in about a tenth of a second. Its icons only take part in that with some themes
 * (`mUseTint`); with the others they change at once, so the colour of a system text does not say how far it has come.
 *
 * Verified against both archived versions of SystemUI: `mDarkIntensity` with `mAreas` in `MiuiClock` and with `mTintAreas`
 * in `MiuiBatteryMeterView`, and `DarkIconDispatcherExt.getDarkIntensity`, which is 0 for a view outside of the areas.
 */
internal object BackgroundLight {
    private const val TAG_LIGHT = 0x7A080002

    /**
     * For a clock or battery of the system, whenever the system has told it about its background.
     *
     * @return whether it has to be drawn again
     */
    fun update(view: View, config: StatusBarConfig): Boolean {
        val before = view.getTag(TAG_LIGHT) as? Float
        val now = if (config.hasColorsOnLight) measure(view) else null
        if (now == before) return false
        view.setTag(TAG_LIGHT, now)
        return now != null
    }

    fun of(view: View): Float = view.getTag(TAG_LIGHT) as? Float ?: measure(view)

    private fun measure(view: View): Float {
        val intensity = ReflectHelper.getFieldValue<Float>(view, "mDarkIntensity") ?: return 0f
        val areas = ReflectHelper.getFieldValue<Any>(view, if (view is TextView) "mAreas" else "mTintAreas") ?: return intensity
        val helper = view.javaClass.classLoader
            ?.let { ReflectHelper.loadClassOrNull(it, "com.android.systemui.statusbar.DarkIconDispatcherExt") } ?: return intensity
        return ReflectHelper.invokeStaticMethod(helper, "getDarkIntensity", areas, view, intensity) as? Float ?: intensity
    }
}
