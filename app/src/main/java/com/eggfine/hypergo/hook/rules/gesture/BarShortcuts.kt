package com.eggfine.hypergo.hook.rules.gesture

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.KeyAction
import com.eggfine.hypergo.hook.core.KeyPlace
import com.eggfine.hypergo.hook.core.KeyShortcut
import com.eggfine.hypergo.hook.core.KeyTrigger
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import kotlin.math.min

/** Does what SystemUI can do by itself, and asks `system_server` for the rest. */
internal typealias PerformAction = (XposedModule, Context, KeyTrigger, KeyShortcut) -> Unit

/**
 * The actions the user has given to the gesture bar of the system. While mBack is on, tapping and holding are its own,
 * and a swipe down belongs to the small screen where that is on. Main thread only.
 */
internal class BarShortcuts(
    private val module: XposedModule,
    private val config: HookConfigStore,
    private val perform: PerformAction
) {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var loader: ClassLoader
    private var isListening = false
    private var gesture: BarGesture? = null
    private var bar = WeakReference<View>(null)
    private var downTime = -1L
    private val location = IntArray(2)
    private val timeout = Runnable { gesture?.timeout(SystemClock.uptimeMillis())?.let(::act) }

    fun install(loader: ClassLoader) {
        this.loader = loader
        GestureBars.onNavigation = { if (!isListening && wanted().isNotEmpty()) sync() }
        sync()
    }

    /** What is not left to somebody else at the moment. */
    private fun wanted(): Set<KeyTrigger> {
        val system = config.system
        val nav = system.gestureNav
        if (!config.moduleEnabled || nav.gestureBarHidden) return emptySet()
        return KeyTrigger.entries.filterTo(HashSet()) { trigger ->
            trigger.place == KeyPlace.GESTURE_BAR && nav.shortcut(trigger).isSet && if (trigger == KeyTrigger.BAR_SWIPE_DOWN) {
                !system.oneHanded.enabled && !system.flyme.hover
            } else {
                !nav.mBackEnabled
            }
        }
    }

    fun sync() {
        reset()
        val isWanted = wanted().isNotEmpty()
        if (isWanted == isListening) return
        runCatching {
            GestureTouches.listen("bar_shortcuts", loader, if (isWanted) ::onTouch else null)
            isListening = isWanted
        }.onFailure { HookLogger.warn(module, "bar_shortcuts_monitor_failed", "enabled=$isWanted", it) }
    }

    private fun reset() {
        handler.removeCallbacks(timeout)
        gesture?.cancel()
        downTime = -1L
    }

    private fun onTouch(event: MotionEvent) {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            downTime = -1L
            val view = barUnder(event) ?: return run {
                handler.removeCallbacks(timeout)
                gesture?.leave()?.let(::act)
            }
            val gesture = gesture ?: BarGesture(
                slop = ViewConfiguration.get(view.context).scaledTouchSlop.toFloat(),
                swipe = SWIPE_DP * view.resources.displayMetrics.density
            ).also { gesture = it }
            bar = WeakReference(view)
            downTime = event.downTime
            val wanted = wanted()
            gesture.down(event.rawX, event.rawY, event.eventTime, wanted)?.let(::act)
            if (KeyTrigger.BAR_TAP in wanted || KeyTrigger.BAR_DOUBLE_TAP in wanted) BarTouches.keep()
            schedule(gesture)
            return
        }
        val gesture = gesture ?: return
        if (downTime == -1L || event.downTime != downTime || event.actionMasked == MotionEvent.ACTION_OUTSIDE) return
        val result = when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> gesture.move(event.rawX, event.rawY)
            MotionEvent.ACTION_UP -> gesture.up(event.rawX, event.rawY, event.eventTime)
            else -> null.also { gesture.cancel() }
        }
        schedule(gesture)
        result?.let(::act)
    }

    private fun schedule(gesture: BarGesture) {
        handler.removeCallbacks(timeout)
        if (gesture.deadline != BarGesture.NEVER) handler.postAtTime(timeout, gesture.deadline)
    }

    private fun barUnder(event: MotionEvent): View? {
        if (GestureBars.panelVisible || event.pointerCount != 1 || !event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN)) return null
        val controller = GestureBars.navigation.get() ?: return null
        val root = ReflectHelper.getFieldValue<View>(controller, "mFrame") ?: return null
        val view = GestureBars.handleOf(controller, root) ?: return null
        val density = view.resources.displayMetrics.density
        view.getLocationOnScreen(location)
        val middle = location[0] + view.width * view.scaleX / 2
        val half = min(view.width * view.scaleX / 2, WIDEST_HALF_DP * density)
        val bottom = location[1] + view.height * view.scaleY
        val top = bottom - min(view.height * view.scaleY, MBackPill.HIT_HEIGHT_DP * density)
        return view.takeIf { event.rawX in middle - half..middle + half && event.rawY in top..bottom && GestureBars.canAct(it) }
    }

    private fun act(trigger: KeyTrigger) {
        val view = bar.get() ?: return
        // Nobody else may take the rest of this touch for something of its own.
        if (trigger == KeyTrigger.BAR_HOLD || trigger == KeyTrigger.BAR_SWIPE_DOWN) {
            GestureBars.heldSince = downTime
            GestureTouches.claim()
        }
        val shortcut = config.system.gestureNav.shortcut(trigger)
        if (!shortcut.isSet || shortcut.action == KeyAction.NONE || !GestureBars.canAct(view)) return
        view.performHapticFeedback(
            if (trigger == KeyTrigger.BAR_HOLD) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.VIRTUAL_KEY
        )
        // SystemUI knows its own way back, also with a keyboard on the screen.
        if (shortcut.action == KeyAction.BACK) perform(module, view.context, trigger, shortcut)
        else if (!KeyActions.request(trigger)) HookLogger.warn(module, "key_action_refused", "trigger=$trigger")
    }

    private companion object {
        const val SWIPE_DP = 7f
        const val WIDEST_HALF_DP = 90f
    }
}
