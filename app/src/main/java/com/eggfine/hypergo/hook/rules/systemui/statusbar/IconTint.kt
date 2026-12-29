package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.content.res.ColorStateList
import android.graphics.Color
import android.widget.ImageView
import com.eggfine.hypergo.hook.core.ReflectHelper

/** How HyperOS paints the icons of the status bar: in one colour, or with a light or dark picture. */
internal data class IconTint(val useTint: Boolean, val isLight: Boolean, val value: Int) {

    /** The colour for an icon that HyperGO draws itself. */
    val color: Int get() = SignalAndWifiDrawableRenderer.resolveHyperOsTintColor(useTint, isLight, value)

    /** The system's picture for [resId], as [helper] (`MiuiStatusBarIconViewHelper`) picks it for this tint. */
    fun picture(helper: Class<*>?, resId: Int): Int {
        if (resId == 0 || helper == null) return resId
        return (ReflectHelper.invokeStaticMethod(helper, "transformResId", resId, useTint, isLight) as? Int)?.takeIf { it != 0 } ?: resId
    }

    fun tint(view: ImageView) {
        view.imageTintList = if (useTint) ColorStateList.valueOf(value) else null
    }

    companion object {
        /** Until the system has said anything. */
        val UNKNOWN = IconTint(useTint = false, isLight = true, value = Color.WHITE)

        /** From the `Triple` that the system sends around. */
        fun of(triple: Any?): IconTint? = triple?.let {
            IconTint(
                useTint = ReflectHelper.invokeMethod(it, "getFirst") as? Boolean ?: false,
                isLight = ReflectHelper.invokeMethod(it, "getSecond") as? Boolean ?: true,
                value = ReflectHelper.invokeMethod(it, "getThird") as? Int ?: -1
            )
        }

        /** What [binding], the system's link between an icon and its data, says at the moment. */
        fun ofBinding(binding: Any?): IconTint? =
            of(ReflectHelper.readStateFlowValue(ReflectHelper.getFieldValue<Any>(binding, "\$tintLightColorFlow")))

        fun colorOf(triple: Any?): Int = of(triple)?.color ?: Color.WHITE
        fun colorOfBinding(binding: Any?): Int = ofBinding(binding)?.color ?: Color.WHITE
    }
}
