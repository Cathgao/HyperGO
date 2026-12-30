package com.eggfine.hypergo.hook.rules.systemui.notifcc

import android.graphics.Color
import android.view.View
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import java.util.WeakHashMap

/**
 * The colour over the blurred screen behind the control centre.
 *
 * System UI and not the plugin puts it there, on one background for this panel and the notifications. So it is mixed: as
 * much of Flyme's as the control centre is open, and the rest stays that of HyperOS. The hooks are made only once, as
 * System UI stays while the plugin can be loaded again.
 *
 * Read in System UI of HyperOS 4.0.10. Where a name is missing, the colours of HyperOS stay.
 */
internal object FlymeBackdrop {
    private const val OWNER = "com.miui.systemui.shade.blur.ShadeBlendBlurControllerImpl"

    /** `BlendMode.SRC_ATOP`, which is how System UI lays a plain colour over the blur elsewhere, too */
    private const val PLAIN = 9

    @Volatile private var skin: FlymeSkin? = null
    private var isInstalled = false

    /** The colours that a background had from HyperOS, and the ones it got instead. HyperOS makes new ones with each frame. */
    private class Colors(val own: IntArray, val mixed: IntArray?)

    private val grounds = WeakHashMap<Any, Colors>()

    /** How much of Flyme's tint is left. A sheet stands on the blurred screen alone, without the tint of the panel. */
    var tinted = 1f
        set(value) {
            if (field == value) return
            field = value
            refresh()
        }

    fun install(skin: FlymeSkin, handles: MutableList<XposedInterface.HookHandle>) {
        this.skin = skin
        val app = ReflectHelper.currentApplication() ?: return
        if (isInstalled || app.packageName != "com.android.systemui") return
        val ground = ReflectHelper.loadClassOrNull(app.classLoader, "$OWNER\$BlendBackground", skin.module) ?: return
        val painter = ReflectHelper.findMethodExactOrR8(ground, "applyBlendColors") ?: return
        val owner = ReflectHelper.loadClassOrNull(app.classLoader, OWNER, skin.module)
        skin.loosen(ground, "updateBlendColors", "setEnabled")
        skin.loosen(owner, "updateCombined")
        runCatching { app.classLoader.loadClass("$OWNER\$start\$2\$1") }.onSuccess { skin.loosen(it, "emit") }
        ReflectHelper.hookBefore(skin.module, "fly_backdrop", painter) { chain -> chain.thisObject?.let { mix(it) } }?.let(handles::add) ?: return
        isInstalled = true
        // The ratio of both together stays the same while one panel takes the place of the other.
        val panel = ReflectHelper.loadClassOrNull(app.classLoader, "com.miui.systemui.controlcenter.container.ControlCenterExpandControllerDelegate", skin.module)
        skin.after(handles, panel, "onBlurRatioChanged", 1) { _, _ -> refresh() }
        // Nor does it change while a finger swipes from one to the other.
        val headers = ReflectHelper.loadClassOrNull(app.classLoader, "com.android.systemui.controlcenter.shade.CombinedHeaderController", skin.module)
        for (method in listOf("onSwitchProgressChanged", "onSwitchingChanged")) skin.after(handles, headers, method, 1) { _, _ -> refresh() }
    }

    fun refresh() {
        // One that is off gets its colours when it is switched on.
        for (ground in grounds.keys.toList())
            if (ReflectHelper.getFieldValue<Boolean>(ground, "enabled") == true && mix(ground)) ReflectHelper.invokeMethod(ground, "applyBlendColors")
    }

    /** Before the colours are given to the view, which happens with each frame while a panel opens. Says whether they changed. */
    private fun mix(ground: Any): Boolean {
        val now = ReflectHelper.getFieldValue<IntArray>(ground, "blendColors") ?: return false
        val own = grounds[ground]?.takeIf { it.mixed === now }?.own ?: now
        val part = if (skin?.active() == true) part(ground) else 0f
        val view = ReflectHelper.getFieldValue<View>(ground, "view")
        val next = if (part <= 0f || view == null) own else colors(own, faded(FlymeColors(view.context).tint, tinted), part)
        if (next === now || next.contentEquals(now)) {
            if (now === own) grounds[ground] = Colors(own, null)
            return false
        }
        grounds[ground] = Colors(own, next.takeIf { it !== own })
        return ReflectHelper.setFieldValue(ground, "blendColors", next)
    }

    /** How much of what is blurred belongs to the control centre, 0 to 1 */
    private fun part(ground: Any): Float {
        val owner = ReflectHelper.getFieldValue<Any>(ground, "this\$0") ?: return 0f
        // Only on the lock screen each panel has a background of its own.
        if (ReflectHelper.getFieldValue<Any>(owner, "controlCenterBlendBackground") === ground) return 1f
        if (ReflectHelper.getFieldValue<Any>(owner, "combinedBlendBackground") !== ground) return 0f
        val blur = ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(owner, "shadeBlurController"), "get")
        fun ratio(getter: String) = ReflectHelper.readStateFlowValue(ReflectHelper.invokeMethod(blur, getter)) as? Float ?: 0f
        return share(ratio("getControlCenterBlurRatioState"), ratio("getNotificationBlurRatioState"), skin?.swiping())
    }

    /** [here] and [there] are how much each panel blurs, and [swiped] how far it is from this one to the other. */
    fun share(here: Float, there: Float, swiped: Float?): Float {
        val mine = here * (1f - (swiped ?: 0f))
        val other = there * (swiped ?: 1f)
        return if (mine <= 0f) 0f else mine / (mine + other)
    }

    private fun faded(color: Int, by: Float) = Color.argb((Color.alpha(color) * by).toInt(), Color.red(color), Color.green(color), Color.blue(color))

    /** Pairs of a colour and how it is laid over the ones before it */
    private fun colors(own: IntArray, tint: Int, part: Float): IntArray {
        if (part >= 1f) return intArrayOf(tint, PLAIN)
        return IntArray(own.size) { if (it % 2 == 0) faded(own[it], 1 - part) else own[it] } + intArrayOf(faded(tint, part), PLAIN)
    }
}
