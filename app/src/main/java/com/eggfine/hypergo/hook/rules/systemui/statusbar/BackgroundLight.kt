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
 * in `MiuiBatteryMeterView`, and `DarkIconDispatcherExt.getDarkIntensity`, which is 0 for a view outside of the areas. More
 * than half of its width has to be in one of them, so a view without any width is always outside.
 */
internal object BackgroundLight {
    private const val TAG_LIGHT = 0x7A080002
    private const val TAG_PLACE = 0x7A080003

    /**
     * For a clock or battery of the system, whenever the system has told it about its background.
     *
     * @param areas what the system has passed on, or `null` for what the view remembers
     * @param intensity like [areas]. While the phone goes to sleep the two are not the same: the battery fades without
     *     remembering it
     * @return whether it has to be drawn again
     */
    fun update(view: View, config: StatusBarConfig, areas: Any? = null, intensity: Any? = null): Boolean {
        val before = view.getTag(TAG_LIGHT) as? Float
        val now = if (config.hasColorsOnLight) measure(view, areas ?: areasOf(view), intensity) else null
        if (now == before) return false
        view.setTag(TAG_LIGHT, now)
        return now != null
    }

    fun of(view: View): Float = view.getTag(TAG_LIGHT) as? Float ?: measure(view, areasOf(view), null)

    /** Looks at the background behind [place] instead of [clock], which has no width while it is hidden; `null` to stop that. */
    fun standIn(clock: TextView, place: View?) {
        if (clock.getTag(TAG_PLACE) === place) return
        clock.setTag(TAG_PLACE, place)
        // Its width only changes with the next layout, so it is measured again from then on.
        clock.setTag(TAG_LIGHT, null)
    }

    /** The colour of [clock], or the one it would have at its stand-in. */
    fun inkOf(clock: TextView): Int {
        val usual = clock.currentTextColor
        val place = placeOf(clock) ?: return usual
        val areas = areasOf(clock) as? Collection<*> ?: return usual
        // Without areas the whole status bar has one background.
        if (areas.isEmpty() || lightAt(place, clock, areas, intensityOf(null, field(clock, "mDarkIntensity"))) <= 0f) return usual
        return field(clock, if (field<Boolean>(clock, "mUseTint") == true) "mTint" else "mDarkColor") ?: usual
    }

    /** What the system passed on, or else what the view remembers; in any case something to mix colours with. */
    internal fun intensityOf(passed: Any?, remembered: Float?): Float =
        (passed as? Float ?: remembered)?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f

    private fun measure(view: View, areas: Any?, passed: Any?): Float {
        val intensity = intensityOf(passed, field(view, "mDarkIntensity"))
        if (areas == null) return intensity
        return lightAt((view as? TextView)?.let(::placeOf) ?: view, view, areas, intensity)
    }

    private fun lightAt(place: View, view: View, areas: Any, intensity: Float): Float {
        val helper = view.javaClass.classLoader
            ?.let { ReflectHelper.loadClassOrNull(it, "com.android.systemui.statusbar.DarkIconDispatcherExt") } ?: return intensity
        return ReflectHelper.invokeStaticMethod(helper, "getDarkIntensity", areas, place, intensity) as? Float ?: intensity
    }

    private fun placeOf(clock: TextView): View? = (clock.getTag(TAG_PLACE) as? View)?.takeIf { clock.width == 0 && it.width > 0 }

    private fun areasOf(view: View): Any? = field(view, if (view is TextView) "mAreas" else "mTintAreas")

    private fun <T> field(view: View, name: String): T? = ReflectHelper.getFieldValue<T>(view, name)
}
