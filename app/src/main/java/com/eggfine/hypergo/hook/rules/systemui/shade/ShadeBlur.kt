package com.eggfine.hypergo.hook.rules.systemui.shade

import android.view.View
import com.eggfine.hypergo.hook.core.ReflectHelper

/**
 * Takes over the blur of HyperOS while the wallpaper is there, and gives it back.
 *
 * `ShadeBlendBlurControllerImpl` has the shade window blur the app behind it and lays a grey over that. Both go in the same
 * measure as the wallpaper comes. The cards of the notifications take their glass from the nearest view that blurs: in the
 * unlocked shade that is the window, and on the lock screen, with a wallpaper behind them, it is the list. So the list is
 * switched on here, too.
 *
 * The setters of HyperOS pass through this class, which notes what they wanted. Everything happens on the main thread.
 */
internal class ShadeBlur private constructor(
    private val root: Any,
    private val cards: Any,
    private val grey: Any,
    private val hasGlass: Boolean,
    private val onRatio: () -> Unit
) {
    /** How far HyperOS has blurred the background by now, which is how it opens the shade. */
    var ratio = float(root, "blurRatio")
        private set

    /** How many calls of HyperOS came out different. */
    var taken = 0
        private set

    private var isRootOn = flag(root, "enabled")
    private var isRootLookingThrough = flag(root, "passBlur")
    private var isGreyOn = flag(grey, "enabled")
    private var cardsRatio = float(cards, "blurRatio")
    private var cardsGlass = float(cards, "glassBlurRatio")
    private var areCardsOn = flag(cards, "enabled")
    private var areCardsLookingThrough = flag(cards, "passBlur")

    /** The part of the background that the wallpaper has taken over. */
    private var share = 0f
    private var isCovering = false

    /** These calls are our own. */
    private var isOwn = false

    // region What HyperOS sets

    fun ratio(target: Any?, value: Float): Float = when {
        isOwn -> value
        target === root -> {
            ratio = value
            onRatio()
            changed(value, value * (1f - share))
        }

        target === cards -> {
            cardsRatio = value
            if (isCovering) changed(value, 1f) else value
        }

        else -> value
    }

    fun enabled(target: Any?, value: Boolean): Boolean = when {
        isOwn -> value
        target === root -> {
            isRootOn = value
            changed(value, value && share < 1f)
        }

        target === grey -> {
            isGreyOn = value
            changed(value, value && share < 1f)
        }

        target === cards -> {
            areCardsOn = value
            if (isCovering) changed(value, true) else value
        }

        else -> value
    }

    fun lookingThrough(target: Any?, value: Boolean): Boolean = when {
        isOwn -> value
        target === root -> {
            isRootLookingThrough = value
            changed(value, value && share < 1f)
        }

        target === cards -> {
            areCardsLookingThrough = value
            if (isCovering) changed(value, true) else value
        }

        else -> value
    }

    /** The grey reads its strength from a field that HyperOS compares later, so it only differs while [draw] runs. */
    fun greyed(target: Any?, draw: () -> Any?): Any? {
        val strength = if (target === grey && share > 0f) ReflectHelper.getFieldValue<Float>(target, "blurRatio") else null
        if (strength == null) return draw()
        ReflectHelper.setFieldValue(target, "blurRatio", strength * (1f - share))
        try {
            return draw()
        } finally {
            ReflectHelper.setFieldValue(target, "blurRatio", strength)
        }
    }

    private fun <T> changed(wanted: T, given: T): T {
        if (wanted != given) taken++
        return given
    }

    // endregion

    /** [share] is 1 once nothing but the wallpaper is behind the notifications. */
    fun update(share: Float) {
        if (share > 0f && !isCovering) cover()
        val before = this.share
        if (share == before) return
        this.share = share
        // Each of these goes through the hooks again, so with every frame only what does change.
        own { showRoot(hasSwitched = (share < 1f) != (before < 1f)) }
    }

    private fun showRoot(hasSwitched: Boolean = true) {
        val isLeft = share < 1f
        if (hasSwitched) {
            call(root, "setEnabled", isRootOn && isLeft)
            call(root, "setPassBlur", isRootLookingThrough && isLeft)
            call(grey, "setEnabled", isGreyOn && isLeft)
        }
        call(root, "setBlurRatio", ratio * (1f - share))
        ReflectHelper.invokeMethod(grey, "applyBlendColors")
    }

    private fun cover() {
        isCovering = true
        own { showCards(isOn = true, isLookingThrough = true, ratio = 1f, glass = if (hasGlass) 1f else 0f) }
    }

    private fun showCards(isOn: Boolean, isLookingThrough: Boolean, ratio: Float, glass: Float) {
        call(cards, "setEnabled", isOn)
        call(cards, "setPassBlur", isLookingThrough)
        call(cards, "setBlurRatio", ratio)
        if (ReflectHelper.getFieldValue<Float>(cards, "glassBlurRatio") != glass) {
            ReflectHelper.setFieldValue(cards, "glassBlurRatio", glass)
            ReflectHelper.invokeMethod(cards, "applyGlassBlurBlurRatio")
        }
    }

    /** Puts back what HyperOS wanted last. */
    fun end() {
        share = 0f
        own {
            showRoot()
            if (isCovering) showCards(areCardsOn, areCardsLookingThrough, cardsRatio, cardsGlass)
        }
        isCovering = false
    }

    /** What HyperOS blurs with when it is all there, in pixels. */
    val fullRadius: Float by lazy { ReflectHelper.getFieldValue<Int>(root, "maxRadius")?.takeIf { it > 0 }?.toFloat() ?: ShadeCurve.BLUR }

    /** The mode, the radius in pixels and `+` for looking through the window, of the window and of the list. */
    fun describe(): String = "root:${describe(root)},cards:${describe(cards)}"

    private fun describe(provider: Any): String {
        val view = ReflectHelper.getFieldValue<View>(provider, "view") ?: return "?"
        val mode = ReflectHelper.invokeMethod(view, "getMiBackgroundBlurMode") ?: "?"
        val radius = ReflectHelper.invokeMethod(view, "getMiBackgroundBlurRadius") ?: "?"
        val mark = if (ReflectHelper.invokeMethod(view, "getPassWindowBlurEnabled") == true) "+" else ""
        return "$mode/$radius$mark"
    }

    private inline fun own(action: () -> Unit) {
        isOwn = true
        try {
            action()
        } finally {
            isOwn = false
        }
    }

    private fun call(target: Any, name: String, value: Any) {
        ReflectHelper.invokeMethod(target, name, value)
    }

    companion object {
        /** Null when this version of HyperOS has nothing that could be taken over. */
        fun of(controller: Any, onRatio: () -> Unit): ShadeBlur? {
            val root = ReflectHelper.getFieldValue<Any>(controller, "combinedBlurProvider") ?: return null
            val cards = ReflectHelper.getFieldValue<Any>(controller, "notificationBlurProvider") ?: return null
            val grey = ReflectHelper.getFieldValue<Any>(controller, "combinedBlendBackground") ?: return null
            val hasGlass = ReflectHelper.readStateFlowValue(ReflectHelper.getFieldValue<Any>(controller, "isBionicsEnabled")) == true
            return ShadeBlur(root, cards, grey, hasGlass, onRatio)
        }

        private fun float(target: Any, name: String) = ReflectHelper.getFieldValue<Float>(target, name) ?: 0f
        private fun flag(target: Any, name: String) = ReflectHelper.getFieldValue<Boolean>(target, name) == true
    }
}
