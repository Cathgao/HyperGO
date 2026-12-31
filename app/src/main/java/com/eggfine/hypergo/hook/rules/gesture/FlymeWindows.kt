package com.eggfine.hypergo.hook.rules.gesture

import android.animation.ValueAnimator
import android.app.ActivityManager
import android.app.KeyguardManager
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.FlymeConfig
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.util.concurrent.Executor
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Bind only windows launched by our menu, index or light-open rules. Snapshot shell state
 * on its own executor and send only immutable geometry to the main thread. No polling
 * outside of a short launch/animation window.
 */
internal class FlymeWindows(
    private val module: XposedModule,
    private val loader: ClassLoader,
    private val main: Handler,
    /** How wide the sides are from where the launcher goes back, in dp. */
    private val backZone: () -> Float,
    private val onClaim: () -> Unit,
    private val config: () -> FlymeConfig
) {
    private data class Launch(val pkg: String, val task: Int, val free: Boolean, val whenMs: Long)
    private data class Window(val id: Int, val pkg: String, val uid: Int, val rect: Rect, val mini: Boolean)
    private data class Tracked(val pkg: String, var free: Boolean, var closingUntil: Long = 0)
    private var context: Context? = null
    private var audio: WindowAudio? = null
    @Volatile private var shell = WeakReference<Any>(null)
    private val pending = mutableListOf<Launch>()
    private val appeared = mutableMapOf<Int, Long>()
    private val tracked = mutableMapOf<Int, Tracked>()
    private var visible = emptyList<Window>()

    /** Those that are none of our business, such as one at the edge or of a dual app. They keep their touches. */
    private var foreign = emptyList<Rect>()
    private var revision = 0
    private var menu: View? = null
    private var menuOwner = -1
    private var menuLeft = -1L
    private var handle: Window? = null
    private var outside: Window? = null
    private var dragging = false
    private var downX = 0f
    private var downY = 0f
    private val dp get() = context?.resources?.displayMetrics?.density ?: 1f

    /**
     * Whether a keyboard is open. The shell knows, as it moves the windows out of its way. `InputMethodManager` tells only
     * the app that is being typed into and says 0 to everybody else, so also here.
     */
    @Volatile var typing = false
        private set

    fun attach(ctx: Context) {
        context = ctx
        if (audio == null) audio = WindowAudio(ctx.applicationContext, main)
    }

    fun install(handles: MutableList<XposedInterface.HookHandle>) {
        val type = ReflectHelper.loadClassOrNull(loader,
            "com.android.wm.shell.multitasking.miuifreeform.MiuiFreeformModeController", module) ?: return
        fun watch(name: String, count: Int) {
            val m = ReflectHelper.findMethodByNameOrR8(type, name, count) ?: return
            ReflectHelper.hookAfter(module, "flyme_window_$name", m) { chain, _ ->
                val host = chain.thisObject ?: return@hookAfter
                if (shell.get() !== host) shell = WeakReference(host)
                if (name == "onInit" || !config().windows) return@hookAfter
                val id = if (count == 1) chain.getArg(0) as? Int else null
                main.post {
                    if (id != null && name == "onTaskVanished") release(id)
                    if (id != null && name == "onTaskAppeared") {
                        val now = SystemClock.uptimeMillis()
                        appeared.entries.removeAll { now - it.value > 5000 }
                        appeared[id] = now
                    }
                    if (pending.isNotEmpty() || tracked.isNotEmpty()) schedule(80)
                }
            }?.let(handles::add)
        }
        watch("onInit", 0)
        watch("onTaskAppeared", 1)
        watch("onTaskVanished", 1)
        watch("onTaskModeChanged", 4)
        watch("onTaskStateChanged", 3)
        watch("onConfigurationChanged", 1)
        ReflectHelper.findMethodByNameOrR8(type, "onImeVisibilityChanged", 3)?.let { m ->
            ReflectHelper.hookAfter(module, "flyme_window_keyboard", m) { chain, _ ->
                typing = chain.getArg(0) == true
                // The window makes room for the keyboard: once while it moves, and once where it comes to rest.
                main.post {
                    if (tracked.isEmpty()) return@post
                    schedule(80)
                    main.postDelayed(refresh, 520)
                }
            }?.let(handles::add)
        }
    }

    fun expect(pkg: String, task: Int = -1, free: Boolean = false) {
        if (context == null || !config().windows) return
        pending.removeAll { it.pkg == pkg }
        pending.add(Launch(pkg, task, free, SystemClock.uptimeMillis()))
        schedule(120)
    }

    private fun onShell(action: (Any, Any) -> Unit) {
        val host = shell.get() ?: return
        val executor = ReflectHelper.getFieldValue<Executor>(host, "mMainExecutor") ?: return
        runCatching {
            executor.execute {
                runCatching {
                    val tasks = ReflectHelper.getFieldValue<Any>(host, "mMultiTaskingTaskRepository") ?: return@execute
                    action(host, tasks)
                }.onFailure { HookLogger.warn(module, "flyme_shell_task", "operation=window", it) }
            }
        }.onFailure { HookLogger.warn(module, "flyme_shell_unavailable", "operation=window", it) }
    }

    private fun schedule(delay: Long) {
        main.removeCallbacks(refresh)
        main.postDelayed(refresh, delay)
    }

    private val refresh = Runnable {
        val now = SystemClock.uptimeMillis()
        pending.removeAll { now - it.whenMs > 4500 }
        if (pending.isEmpty() && tracked.isEmpty()) return@Runnable
        if (pending.isNotEmpty()) schedule(240)
        val ticket = ++revision
        onShell { host, repo ->
            val display = ReflectHelper.getFieldValue<Any>(host, "mMiuiFreeformModeDisplayInfo")
            (ReflectHelper.invokeMethod(display, "isImeShowing") as? Boolean)?.let { typing = it }
            val ids = ReflectHelper.invokeMethod(repo, "getFreeformTasksInZOrder") as? List<*> ?: return@onShell
            val others = mutableListOf<Rect>()
            val list = ids.filterIsInstance<Int>().mapNotNull { id ->
                val task = ReflectHelper.invokeMethod(repo, "getMiuiFreeformTaskInfo", id) ?: return@mapNotNull null
                val info = ReflectHelper.invokeMethod(task, "getTaskInfo") as? ActivityManager.RunningTaskInfo ?: return@mapNotNull null
                if (ReflectHelper.getFieldValue<Int>(info, "displayId") != 0 ||
                    ReflectHelper.getFieldValue<Boolean>(info, "isVisible") == false
                ) return@mapNotNull null
                val rect = ReflectHelper.invokeMethod(task, "getActiveTaskScaleBounds") as? Rect ?: return@mapNotNull null
                if (rect.isEmpty) return@mapNotNull null
                val pkg = ReflectHelper.invokeMethod(task, "getPackageName") as? String
                if (pkg == null || ReflectHelper.getFieldValue<Int>(info, "userId") != 0 ||
                    ReflectHelper.invokeMethod(task, "isInPinMode") == true
                ) {
                    others += Rect(rect)
                    return@mapNotNull null
                }
                val uid = ReflectHelper.getFieldValue<android.content.pm.ActivityInfo>(info, "topActivityInfo")
                    ?.takeIf { it.packageName == pkg }?.applicationInfo?.uid ?: -1
                Window(id, pkg, uid, Rect(rect), ReflectHelper.invokeMethod(task, "isMiniState") == true)
            }
            main.post {
                if (ticket == revision && context != null) {
                    foreign = others
                    update(list)
                }
            }
        }
    }

    private fun update(list: List<Window>) {
        visible = list
        var changed = false
        pending.removeAll { launch ->
            val match = list.firstOrNull { w ->
                w.pkg == launch.pkg && if (launch.task >= 0) w.id == launch.task
                else (appeared[w.id] ?: 0L) >= launch.whenMs - 500L
            } ?: return@removeAll false
            tracked[match.id] = Tracked(match.pkg, launch.free)
            changed = true
            true
        }
        for (id in tracked.keys.toList()) {
            if (list.none { it.id == id && it.pkg == tracked[id]?.pkg }) release(id)
        }
        if (changed) schedule(440)
    }

    private fun release(id: Int) {
        tracked.remove(id)
        appeared.remove(id)
        audio?.release(id)
        if (id == menuOwner) dismissMenu()
        if (id == handle?.id || id == outside?.id) cancelTouch()
    }

    fun clear() {
        cancelTouch()
        revision++
        main.removeCallbacks(refresh)
        visible = emptyList()
        foreign = emptyList()
        tracked.clear()
        pending.clear()
        appeared.clear()
        audio?.clear()
        audio = null
        context = null
    }

    fun cancelTouch() {
        main.removeCallbacks(hold)
        handle = null
        outside = null
        dragging = false
        dismissMenu()
    }

    private val hold = Runnable {
        val w = handle ?: return@Runnable
        if (config().windowTools && tracked.containsKey(w.id) && GestureTouches.claim()) {
            handle = null
            runCatching { showMenu(w) }.onFailure { HookLogger.warn(module, "flyme_tools_failed", "window", it) }
        }
    }

    /** Only the narrow handle and an actual outside tap affect a transient window. */
    fun observe(e: MotionEvent): Boolean {
        val ctx = context ?: return false
        // The tools may have heard of the touch first and be gone already.
        if (menu != null || menuLeft == e.downTime) {
            if (e.actionMasked == MotionEvent.ACTION_DOWN && !typing) keepFromApp(ctx, e)
            return true
        }
        if (tracked.isEmpty()) return false
        val x = e.rawX
        val y = e.rawY
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                cancelTouch()
                if (ctx.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false) return false
                downX = x
                downY = y
                val w = visible.firstOrNull { it.rect.contains(x.toInt(), y.toInt()) ||
                    (abs(x - it.rect.centerX()) < 44 * dp && abs(y - it.rect.bottom) < 12 * dp) }
                if (w == null) {
                    val height = ctx.resources.displayMetrics.heightPixels
                    val insets = GestureBars.current?.rootWindowInsets
                    val ime = ctx.getSystemService(InputMethodManager::class.java)
                    val keyboard = maxOf(insets?.getInsets(WindowInsets.Type.ime())?.bottom ?: 0,
                        ReflectHelper.invokeMethod(ime, "getInputMethodWindowVisibleHeight") as? Int ?: 0)
                    if (config().dismissOutside && closesOutside(y, height, EDGE_DP * dp, keyboard, typing)) {
                        outside = visible.firstOrNull { tracked[it.id]?.free == false && !it.mini }
                        val entry = tracked[outside?.id]
                        if (entry != null && takesTouch(entry.closingUntil, SystemClock.uptimeMillis())) keepFromApp(ctx, e)
                    }
                } else if (tracked[w.id]?.pkg == w.pkg &&
                    (w.mini || abs(x - w.rect.centerX()) < 44 * dp && abs(y - w.rect.bottom) <= 17 * dp)
                ) {
                    handle = w
                    if (config().windowTools) main.postDelayed(hold, ViewConfiguration.getLongPressTimeout().toLong())
                }
                return handle != null
            }
            MotionEvent.ACTION_MOVE -> {
                val moved = hypot(x - downX, y - downY)
                if (moved > ViewConfiguration.get(ctx).scaledTouchSlop) {
                    main.removeCallbacks(hold)
                    outside = null
                    val w = handle ?: return false
                    if (!dragging && (w.mini || abs(x - downX) > abs(y - downY) || !GestureTouches.claim())) {
                        handle = null
                        return false
                    }
                    dragging = true
                }
                return handle != null
            }
            MotionEvent.ACTION_UP -> {
                main.removeCallbacks(hold)
                val w = handle
                val previous = outside
                val wasDrag = dragging
                handle = null
                outside = null
                dragging = false
                if (w != null && wasDrag) {
                    val dy = y - downY
                    if (tracked[w.id]?.free == false && dy < -9 * dp) promote(w)
                    else if (tracked[w.id]?.free == true && abs(dy) > 9 * dp) {
                        resize(w, 1f + dy / w.rect.height().coerceAtLeast(1))
                    }
                } else if (previous != null && hypot(x - downX, y - downY) <= ViewConfiguration.get(ctx).scaledTouchSlop &&
                    e.eventTime - e.downTime < ViewConfiguration.getLongPressTimeout() && tracked[previous.id]?.free == false
                ) close(previous)
                schedule(330)
                return w != null
            }
        }
        return false
    }

    /**
     * A touch beside a window is for the window, so what lies below must not open. It has to be taken when it begins: the
     * app gets its end at the same time as we do. That also stops the app from being scrolled there until the window is
     * closed or kept open.
     */
    private fun keepFromApp(ctx: Context, down: MotionEvent) {
        val x = down.rawX
        val y = down.rawY
        // A tap beside the small screen ends the one-handed mode.
        if (GestureBars.oneHanded) return
        val screen = ctx.getSystemService(WindowManager::class.java)?.maximumWindowMetrics?.bounds ?: return
        if (inGestureZone(x, y, screen.width(), screen.height(), dp, backZone())) return
        if ((visible.map { it.rect } + foreign).any { nextTo(x, y, it.left, it.top, it.right, it.bottom, RESIZE_ZONE_DP * dp) }) return
        if (!TouchedWindow.isApp(x.toInt(), y.toInt())) return
        // Whatever is going on now would be taken. After so long that may already be the next touch.
        if (SystemClock.uptimeMillis() - down.eventTime > LATE_MS) return
        if (GestureTouches.claim()) onClaim()
    }

    private fun operate(w: Window, action: (Any, Any, Any) -> Unit) {
        if (tracked[w.id]?.pkg != w.pkg) return
        onShell { host, repo ->
            val task = ReflectHelper.invokeMethod(repo, "getMiuiFreeformTaskInfo", w.id) ?: return@onShell
            val info = ReflectHelper.invokeMethod(task, "getTaskInfo") ?: return@onShell
            if (ReflectHelper.invokeMethod(task, "getPackageName") != w.pkg ||
                ReflectHelper.getFieldValue<Int>(info, "displayId") != 0 ||
                ReflectHelper.getFieldValue<Int>(info, "userId") != 0 ||
                ReflectHelper.getFieldValue<Boolean>(info, "isVisible") == false ||
                ReflectHelper.invokeMethod(task, "isInPinMode") == true) return@onShell
            val anim = ReflectHelper.getFieldValue<Any>(host, "mMiuiFreeformModeAnimation") ?: return@onShell
            action(host, anim, task)
        }
        schedule(440)
    }

    private fun close(w: Window) {
        val entry = tracked[w.id] ?: return
        val now = SystemClock.uptimeMillis()
        if (now < entry.closingUntil) return
        // The shell adds its animation type asynchronously. Guard the gap until it starts.
        entry.closingUntil = now + 440L
        operate(w) { _, anim, task -> closeTask(anim, task) }
    }

    private fun closeTask(anim: Any, task: Any) {
        if (ReflectHelper.invokeMethod(task, "isMiniState") != true && ValueAnimator.areAnimatorsEnabled()) {
            val running = ReflectHelper.invokeMethod(task, "getAnimatingTypes") as? Collection<*>
            if (running?.contains(BOTTOM_CAPTION_ANIMATION) == true) return
            if (animateClose(anim, task)) return
        }
        ReflectHelper.invokeMethod(anim, "startExitFreeformShellTransition", task, false)
    }

    // The shell transition itself is only the final cleanup. Use HyperOS's bottom-handle
    // close animation, whose completion callback performs that transition exactly once.
    private fun animateClose(anim: Any, task: Any): Boolean {
        val bounds = ReflectHelper.invokeMethod(task, "getBounds") as? Rect ?: return false
        val visible = ReflectHelper.invokeMethod(task, "getActiveTaskScaleBounds") as? Rect ?: return false
        if (bounds.isEmpty || visible.isEmpty) return false
        val scale = visible.width().toFloat() / bounds.width() * .2f
        val rect = Rect(bounds).apply {
            offsetTo((visible.exactCenterX() - width() * scale / 2).roundToInt(),
                (visible.exactCenterY() - height() * scale / 2).roundToInt())
        }
        val action = ReflectHelper.invokeMethod(task, "getActionMode") as? Int ?: return false
        val caption = ReflectHelper.invokeMethod(task, "getBottomCaptionActionMode") as? Int ?: return false
        val enter = ReflectHelper.invokeMethod(task, "getEnterState") as? Int ?: return false
        val int = Int::class.javaPrimitiveType!!
        val setAction = ReflectHelper.findMethodExactOrR8(task.javaClass, "setActionMode", int) ?: return false
        val setCaption = ReflectHelper.findMethodExactOrR8(task.javaClass, "setBottomCaptionActionMode", int) ?: return false
        val setEnter = ReflectHelper.findMethodExactOrR8(task.javaClass, "setEnterState", int) ?: return false
        val start = ReflectHelper.findMethodByNameOrR8(anim.javaClass, "startGestureAnimation", 3) ?: return false
        return runCatching {
            val type = start.parameterTypes[2]
            val target = type.getDeclaredConstructor().newInstance()
            val float = Float::class.javaPrimitiveType!!
            type.getMethod("setAnimParam", Rect::class.java, float, float, float).invoke(target, rect, scale, scale, 0f)
            type.getMethod("setAlpha", float).invoke(target, 0f)
            ReflectHelper.invokeMethod(task, "getCornerRadius")?.let { ReflectHelper.invokeMethod(target, "setCornerRadius", it) }
            setAction.invoke(task, MotionEvent.ACTION_UP)
            setCaption.invoke(task, CAPTION_CLOSE)
            setEnter.invoke(task, 1)
            start.invoke(anim, BOTTOM_CAPTION_ANIMATION, task, target)
        }.onFailure {
            runCatching {
                setAction.invoke(task, action)
                setCaption.invoke(task, caption)
                setEnter.invoke(task, enter)
            }
            HookLogger.warn(module, "flyme_window_close", "fallback=exit", it)
        }.isSuccess
    }

    internal companion object {
        private const val BOTTOM_CAPTION_ANIMATION = 2
        private const val CAPTION_CLOSE = 1

        /** Status bar and gesture bar. */
        private const val EDGE_DP = 34

        /** The launcher goes back from the sides, and would lose that with the touch. */
        const val BACK_ZONE_DP = 24f

        private const val LATE_MS = 200L

        /** HyperOS lets a window be resized from just outside of it (11 dp, `MiuiMultiWindowUtils.HOT_SPACE_OFFSITE`). */
        private const val RESIZE_ZONE_DP = 12

        /** Where gestures of the system begin. Whoever recognises them would lose them with the touch. */
        fun inGestureZone(x: Float, y: Float, width: Int, height: Int, dp: Float, side: Float): Boolean =
            x < side * dp || x > width - side * dp || y < EDGE_DP * dp || y > height - EDGE_DP * dp

        /**
         * Whether the touches beside a window are still its own. A second tap comes while it closes. Later on it should be
         * gone: if it could not be closed, the app must not stay out of reach.
         */
        fun takesTouch(closingUntil: Long, now: Long): Boolean = closingUntil == 0L || now < closingUntil

        /** Whether a point is in a window or less than [margin] away from it. */
        fun nextTo(x: Float, y: Float, left: Int, top: Int, right: Int, bottom: Int, margin: Float): Boolean =
            x > left - margin && x < right + margin && y > top - margin && y < bottom + margin

        /**
         * Whether a tap beside a window at [y] closes it. While somebody types it never does: it may be meant for the
         * keyboard, which can also float, or for putting the keyboard away. Neither do the edges of the screen.
         */
        fun closesOutside(y: Float, height: Int, edge: Float, keyboard: Int, typing: Boolean): Boolean =
            !typing && y > edge && y < height - maxOf(edge, keyboard.toFloat())
    }

    private fun promote(w: Window) {
        tracked[w.id]?.free = true
        if (config().haptics) GestureBars.current?.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
    }

    private fun resize(w: Window, factor: Float) {
        val dm = context?.resources?.displayMetrics ?: return
        val width = dm.widthPixels
        val height = dm.heightPixels
        val margin = (8 * dp).toInt()
        promote(w)
        operate(w) { _, anim, task ->
            val original = ReflectHelper.invokeMethod(task, "getBounds") as? Rect ?: return@operate
            if (original.isEmpty) return@operate
            val cap = min((width - 2f * margin) / original.width(), (height - 7f * margin) / original.height())
            if (cap < .3f) return@operate
            val scale = (w.rect.width() * factor / original.width()).coerceIn(.3f, min(1f, cap))
            val scaledWidth = (original.width() * scale).roundToInt()
            val scaledHeight = (original.height() * scale).roundToInt()
            val left = (w.rect.centerX() - scaledWidth / 2).coerceIn(margin, width - margin - scaledWidth)
            val top = w.rect.top.coerceIn(3 * margin, height - 3 * margin - scaledHeight)
            val target = Rect(original).apply { offsetTo(left, top) }
            // Same final bounds/scale and animation type as MiuiFreeformModeResizeHandler.
            ReflectHelper.invokeMethod(anim, "startAnim", task, target, scale, scale, 3)
        }
    }

    private fun showMenu(w: Window) {
        val ctx = context ?: return
        val wm = ctx.getSystemService(WindowManager::class.java) ?: return
        dismissMenu()
        val res = runCatching { ctx.createPackageContext("com.eggfine.hypergo", 0) }.getOrNull()
        val box = object : LinearLayout(ctx) {
            override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
                if (ev.actionMasked == MotionEvent.ACTION_OUTSIDE) { menuLeft = ev.downTime; dismissMenu(); return true }
                return super.dispatchTouchEvent(ev)
            }
        }
        val dark = ctx.resources.configuration.isNightModeActive
        box.background = GradientDrawable().apply {
            setColor(if (dark) 0xFA303036.toInt() else 0xFAFFFFFF.toInt())
            cornerRadius = 22f * dp
        }
        box.elevation = 8f * dp
        fun item(label: Int, fallback: String, run: () -> Unit) {
            box.addView(TextView(ctx).apply {
                text = runCatching { res?.getString(label) }.getOrNull() ?: fallback
                textSize = 12f
                setTextColor(if (dark) Color.WHITE else Color.BLACK)
                gravity = Gravity.CENTER
                setOnClickListener {
                    dismissMenu()
                    runCatching { if (tracked[w.id]?.pkg == w.pkg) run() }
                        .onFailure { HookLogger.warn(module, "flyme_tool_failed", "window", it) }
                }
            }, LinearLayout.LayoutParams(0, (48 * dp).toInt(), 1f))
        }
        val muted = audio?.isMuted(w.id) == true
        item(if (muted) R.string.fly_unmute else R.string.fly_mute, if (muted) "Unmute" else "Mute") {
            if (audio?.toggle(w.id, w.uid, w.pkg) != true) {
                Toast.makeText(ctx, res?.getString(R.string.fly_audio_error) ?: "Audio unavailable", Toast.LENGTH_SHORT).show()
            }
        }
        item(R.string.fly_smaller, "−") { resize(w, .86f) }
        item(R.string.fly_larger, "+") { resize(w, 1.14f) }
        if (!w.mini) item(R.string.fly_mini, "Mini") {
            promote(w)
            operate(w) { host, _, _ -> ReflectHelper.invokeMethod(host, "fromFreeformToMini", w.id) }
        }
        item(R.string.fly_full, "Full") {
            operate(w) { _, anim, task -> ReflectHelper.invokeMethod(anim, "startMaximizeShellTransition", task, false) }
        }
        item(R.string.fly_close, "Close") { close(w) }
        val width = min((340 * dp).toInt(), ctx.resources.displayMetrics.widthPixels - (16 * dp).toInt())
        val lp = WindowManager.LayoutParams(width, -2, FlymeGestureStrategy.PANEL_TYPE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            x = (w.rect.centerX() - width / 2).coerceIn(0, ctx.resources.displayMetrics.widthPixels - width)
            y = (w.rect.bottom - 77 * dp).roundToInt().coerceAtLeast((32 * dp).toInt())
            setFitInsetsTypes(0)
            title = "HyperGO-WindowTools"
        }
        box.alpha = 0f
        box.translationY = 8 * dp
        wm.addView(box, lp)
        menu = box
        menuOwner = w.id
        box.animate().alpha(1f).translationY(0f).setDuration(config().timing(200)).start()
        main.postDelayed({ if (menu === box) dismissMenu() }, 6000)
    }

    private fun dismissMenu() {
        val view = menu ?: return
        menu = null
        menuOwner = -1
        runCatching { view.context.getSystemService(WindowManager::class.java)?.removeViewImmediate(view) }
    }
}
