package com.eggfine.hypergo.hook.rules.systemui.notifcc

import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Method
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * How the items follow the finger, spring back and go away.
 *
 * HyperOS already moves each item for itself by its own values. Here it only gets other numbers for that: how far a row
 * hangs down, how soft its spring is, and that nothing but the alpha changes when the panel closes. All else, like when
 * the items appear, stays as it is.
 */
internal class FlymeMotion(private val skin: FlymeSkin) {
    private enum class Phase { NONE, DRAG, RELEASE }

    /** The items whose springs are Flyme's now */
    private val sprung: MutableSet<Any> = Collections.newSetFromMap(WeakHashMap())

    /** The items that went away without getting smaller */
    private val faded: MutableSet<Any> = Collections.newSetFromMap(WeakHashMap())

    private var phase = Phase.NONE
    private var isFresh = true
    private var isOpening = true

    fun install(handles: MutableList<XposedInterface.HookHandle>) {
        val item = ReflectHelper.loadClassOrNull(skin.loader, FlymeSkin.PANEL + "recyclerview.MainPanelItemViewHolder", skin.module) ?: return
        val mover = ReflectHelper.findMethodByNameOrR8(item, "changeExpand", 5) ?: return
        val measure = ReflectHelper.findMethodByNameOrR8(item, "calExpandedStretch", 5) ?: return
        val result = Result(measure)
        skin.loosen(item, "changeExpand", "calExpandedStretch\$default")
        ReflectHelper.hookSafe(skin.module, "fly_motion_stretch", measure) { chain ->
            val native = chain.proceed()
            val holder = chain.thisObject
            when (phase) {
                Phase.NONE -> native
                Phase.RELEASE -> { spring(holder); native }
                Phase.DRAG -> result.with(offset(holder, chain.getArg(0) as Float, chain.getArg(1) as Float), native)
            }
        }?.let(handles::add) ?: return
        ReflectHelper.hookSafe(skin.module, "fly_motion_expand", mover) { chain -> expand(chain) }?.let(handles::add)

        // Only there to fade the panel out while the brightness is changed, and just as good for closing it.
        ReflectHelper.findMethodByNameOrR8(item, "mirrorWithAnimate", 1) ?: return
        ReflectHelper.findMethodByNameOrR8(item, "changeVisible", 3)?.let { method ->
            ReflectHelper.hookSafe(skin.module, "fly_motion_visible", method) { chain -> visible(chain) }?.let(handles::add)
        }
    }

    fun refresh() {
        if (skin.active()) return
        // HyperOS works its springs out anew where this has changed.
        for (item in sprung.toList()) ReflectHelper.setFieldValue(item, "delayPer", Float.NaN)
        sprung.clear()
    }

    private fun applies(item: Any?) = skin.active() && skin.suits(ReflectHelper.getFieldValue<Any>(item, "style"))

    /** The distance of the finger, the one from which the panel is open, the friction, and whether it is let go and moves. */
    private fun expand(chain: XposedInterface.Chain): Any? {
        val item = chain.thisObject
        val far = chain.getArg(0) as Float
        val start = chain.getArg(1) as Float
        val isRelease = chain.getArg(3) == true
        if (isRelease || chain.getArg(4) != true) isFresh = true
        if (item == null || !applies(item)) return chain.proceed()
        if (isRelease && far < start && item in faded) return null
        if (!isRelease && chain.getArg(4) != true) return chain.proceed()
        if (!isRelease && isFresh) {
            isFresh = false
            // On the open panel the count starts at the point where it opens.
            isOpening = far < start / 2
        }
        phase = if (isRelease) Phase.RELEASE else Phase.DRAG
        try {
            return chain.proceed()
        } finally {
            phase = Phase.NONE
        }
    }

    private fun row(item: Any?) = ((ReflectHelper.getFieldValue<Int>(item, "spreadRow") ?: 0) + 1).coerceIn(ROWS.indices)

    private fun offset(item: Any?, far: Float, start: Float): Float {
        val height = (ReflectHelper.invokeMethod(item, "getScreenHeight") as? Int)?.toFloat() ?: return 0f
        val down = if (isOpening) hang(far, height) else max(0f, hang(far, height) - hang(start, height))
        return down * ROWS[row(item)]
    }

    /** With the finger over a tenth of the screen, and less and less from there on */
    private fun hang(far: Float, height: Float): Float {
        val part = far / height
        return if (part <= .1f) max(0f, far) else height * (.1f + .4f * sin((part - .1f) * PI.toFloat() / 2))
    }

    private fun spring(item: Any?) {
        val ease = ReflectHelper.getFieldValue<Any>(item, "releaseTransYEase") ?: return
        val stiffness = max(240 - 15 * row(item), 80).toDouble()
        ReflectHelper.invokeMethod(ease, "setFactors", doubleArrayOf(.85, 2 * PI / sqrt(stiffness)))
        sprung += item ?: return
    }

    /** Whether the item is to be seen, whether it moves there, and whether it makes room for the slider of the brightness */
    private fun visible(chain: XposedInterface.Chain): Any? {
        val item = chain.thisObject ?: return chain.proceed()
        val isShown = chain.getArg(0) == true
        if (chain.getArg(2) == true) return chain.proceed()
        if (isShown && faded.remove(item)) {
            // It still has its full size, and HyperOS lets it grow from a smaller one.
            if ((ReflectHelper.getFieldValue<Float>(item, "expandAlpha") ?: 1f) < .05f) ReflectHelper.invokeMethod(item, "changeVisible", false, false, false)
        }
        if (isShown || chain.getArg(1) != true || !applies(item)) return chain.proceed()
        ReflectHelper.setFieldValue(item, "mirrorShowing", false)
        ReflectHelper.invokeMethod(item, "mirrorWithAnimate", false)
        faded += item
        return null
    }

    /** The two numbers that HyperOS gets back, in a class whose names were taken away. */
    private class Result(method: Method) {
        private val make = method.returnType.getConstructor(Any::class.java, Any::class.java)
        private val second = make.newInstance("first", "second").let { sample ->
            method.returnType.declaredFields.onEach { it.isAccessible = true }.first { it.type == Any::class.java && it.get(sample) == "second" }
        }

        fun with(offset: Float, native: Any?): Any? = if (native == null) null else make.newInstance(offset, second.get(native))
    }

    private companion object {
        /** By how much of the finger's way the status bar, the header and the rows move */
        val ROWS = floatArrayOf(.5f, .51f, .54f, .6f, .64f, .68f, .7f, .72f, .75f, .77f, .79f)
    }
}
