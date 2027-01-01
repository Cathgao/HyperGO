package com.eggfine.hypergo.hook.rules.gesture

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.view.Display
import android.view.HapticFeedbackConstants
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.KeyAction
import com.eggfine.hypergo.hook.core.KeyShortcut
import com.eggfine.hypergo.hook.core.KeyTrigger
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Observe the handle through the shared input channel. On HyperOS the launcher owns
 * the swipe-up/overview stream. Adding the handle to NavigationBar0's touch region
 * steals the initial DOWN, so even forwarding subsequent moves cannot restore it.
 */
internal class MBackController(
    private val module: XposedModule,
    private val config: HookConfigStore,
    private val perform: PerformAction
) {
    private val button = MBackButton { bar, trigger ->
        runCatching { dispatch(bar, trigger) }
            .onFailure { HookLogger.warn(module, "mback_action_failed", "gesture=$trigger", it) }
    }
    private val hit = Rect()
    private val location = IntArray(2)
    private var stream = WeakReference<View>(null)
    private var listening = false
    private lateinit var loader: ClassLoader
    private var downTime = -1L
    private val enabled get() = listening && config.moduleEnabled && config.system.gestureNav.mBackEnabled

    fun install(loader: ClassLoader, handles: MutableList<XposedInterface.HookHandle>) {
        this.loader = loader
        val nav = ReflectHelper.loadClassOrNull(loader, "com.android.systemui.navigationbar.views.NavigationBar") ?: return
        val bool = Boolean::class.javaPrimitiveType!!
        ReflectHelper.findMethodExactOrR8(nav, "getButtonLocations", bool, bool)?.let { method ->
            ReflectHelper.hookAfter(module, "mback_navigation", method) { chain, _ ->
                val controller = chain.thisObject ?: return@hookAfter
                val root = ReflectHelper.getFieldValue<View>(controller, "mFrame") ?: return@hookAfter
                if (root.display?.displayId != Display.DEFAULT_DISPLAY) return@hookAfter
                if (GestureBars.navigation.get() !== controller) GestureBars.navigation = WeakReference(controller)
                GestureBars.onNavigation?.invoke()
                if (!listening && config.moduleEnabled && config.system.gestureNav.mBackEnabled) sync()
            }?.let(handles::add)
        }
        sync()
    }

    fun sync() {
        reset()
        val wanted = config.moduleEnabled && config.system.gestureNav.mBackEnabled
        if (wanted == listening) return
        runCatching {
            GestureTouches.listen("mback", loader, if (wanted) ::touch else null)
            listening = wanted
        }.onFailure { HookLogger.warn(module, "mback_monitor_failed", "enabled=$wanted", it) }
    }

    private fun handle(controller: Any, root: View): View? {
        val nav = config.system.gestureNav
        if (!allowed(controller, nav.mBackTap) && !allowed(controller, nav.mBackHold)) return null
        return GestureBars.handleOf(controller, root)
    }

    private fun hitTest(bar: View, event: MotionEvent): Boolean {
        val density = bar.resources.displayMetrics.density
        bar.getLocationOnScreen(location)
        val cx = location[0] + bar.width * bar.scaleX / 2
        val half = (MBackButton.width(bar, config.system.gestureNav.mBackWidth) / 2 + MBackPill.HIT_MARGIN_DP * density) * bar.scaleX
        val bottom = location[1] + bar.height * bar.scaleY
        val height = min(bar.height.toFloat(), MBackPill.HIT_HEIGHT_DP * density) * bar.scaleY
        hit.set((cx - half).roundToInt(), (bottom - height).roundToInt(), (cx + half).roundToInt(), bottom.roundToInt())
        return hit.contains(event.rawX.toInt(), event.rawY.toInt())
    }

    private fun allowed(controller: Any, shortcut: KeyShortcut) = shortcut.isSet && shortcut.action.allowed(
        ReflectHelper.getFieldValue<Int>(controller, "mDisabledFlags1") ?: 0,
        ReflectHelper.getFieldValue<Int>(controller, "mDisabledFlags2") ?: 0
    )

    private fun touch(event: MotionEvent) {
        if (!enabled || GestureBars.panelVisible) {
            if (stream.get() != null) reset()
            return
        }
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            if (stream.get() != null) reset()
            if (event.pointerCount != 1 || !event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN)) return
            val controller = GestureBars.navigation.get() ?: return
            val root = ReflectHelper.getFieldValue<View>(controller, "mFrame") ?: return
            val bar = handle(controller, root) ?: return
            if (!hitTest(bar, event) || !GestureBars.canAct(bar)) return
            stream = WeakReference(root)
            downTime = event.downTime
            button.down(bar, event, config.system.gestureNav.mBackTimeout)
            BarTouches.keep()
            return
        }
        if (stream.get() == null || event.actionMasked == MotionEvent.ACTION_OUTSIDE) return
        if (event.downTime != downTime) {
            reset()
            return
        }
        button.next(event)
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) stream.clear()
    }

    private fun dispatch(bar: View, trigger: MBackGesture.Trigger) {
        val controller = GestureBars.navigation.get() ?: return
        val root = stream.get() ?: return
        if (!enabled || GestureBars.panelVisible || handle(controller, root) !== bar || !GestureBars.canAct(bar)) return
        val nav = config.system.gestureNav
        val hold = trigger == MBackGesture.Trigger.HOLD
        if (hold) GestureBars.heldSince = downTime
        val shortcut = if (hold) nav.mBackHold else nav.mBackTap
        if (!allowed(controller, shortcut)) return
        if (hold) GestureTouches.claim()
        if (nav.mBackHaptics) {
            bar.performHapticFeedback(if (hold) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.VIRTUAL_KEY)
        }
        val key = if (hold) KeyTrigger.MBACK_HOLD else KeyTrigger.MBACK_TAP
        when (shortcut.action) {
            KeyAction.CORNER -> GestureBars.openPanel?.invoke(FlymeEdge.Kind.CORNER)
            KeyAction.INDEX -> GestureBars.openPanel?.invoke(FlymeEdge.Kind.INDEX)
            KeyAction.HOVER -> GestureBars.toggleHover?.invoke()
            KeyAction.ASSISTANT -> if (ReflectHelper.invokeMethod(controller, "onHomeLongClick", bar) != true) {
                perform(module, bar.context, key, shortcut)
            }
            else -> perform(module, bar.context, key, shortcut)
        }
    }

    fun reset() {
        stream.clear()
        button.reset()
    }

    fun onDetached(bar: View) {
        if (stream.get() === bar.rootView) reset()
    }

    fun draw(bar: View, canvas: Canvas, stock: Paint): Boolean {
        if (!enabled || bar.display?.displayId != Display.DEFAULT_DISPLAY) return false
        button.draw(bar, canvas, mBackInk(stock.color), config.system.gestureNav.mBackWidth)
        return true
    }
}
