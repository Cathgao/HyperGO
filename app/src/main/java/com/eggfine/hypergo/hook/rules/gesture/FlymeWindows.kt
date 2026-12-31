package com.eggfine.hypergo.hook.rules.gesture

import android.animation.ValueAnimator
import android.app.ActivityManager
import android.app.KeyguardManager
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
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
 * Lets every ordinary small window be used like one of Flyme, whoever has opened it. What is at the side or in the picture,
 * of a dual app or on another display stays with HyperOS. Snapshot shell state on its own executor and send only immutable
 * geometry to the main thread. No polling outside of a short launch/animation window. How a gesture is read is in
 * [FlymeWindowMoves].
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
    private data class Window(val id: Int, val pkg: String, val uid: Int, val rect: Rect, val mini: Boolean, val moving: Boolean)

    /** @property free whether it stays when something beside it is touched */
    private class Tracked(val pkg: String, var free: Boolean, var since: Long) {
        var closingUntil = 0L

        private var screen: Rect? = null
        private var wide = false
        private val homes = mutableMapOf<Boolean, Rect>()

        /** Where it has been opened. A window turns by itself as well, for a video, and has a place of its own then. */
        var home: Rect?
            get() = homes[wide]
            set(value) { if (value == null) homes.remove(wide) else homes[wide] = value }

        /** To be called before [home] is used. */
        fun turn(screen: Rect?, wide: Boolean, now: Long) {
            if (screen == this.screen && wide == this.wide) return
            if (screen != this.screen) homes.clear()
            this.screen = screen
            this.wide = wide
            since = now
        }
    }
    private var context: Context? = null
    private var audio: WindowAudio? = null
    @Volatile private var shell = WeakReference<Any>(null)
    private val pending = mutableListOf<Launch>()
    private val appeared = mutableMapOf<Int, Long>()
    private val tracked = mutableMapOf<Int, Tracked>()
    private var visible = emptyList<Window>()

    /** Whether the windows have been looked at since the switch is on. */
    private var started = false
    private val edge = FlymeEdgeHandles(module, loader, ::closeBehindEdge) { config().windowLogic }

    /** The window under the finger. Belongs to the executor of the shell. */
    private var drag: FlymeWindowDrag? = null
    private val bar = WindowBarOwner()

    /** Without it the bars stay with HyperOS. */
    private var canClaim = true

    /** Those that are none of our business, such as one of a dual app. They keep their touches. */
    private var foreign = emptyList<Rect>()

    /** What is left of the windows that have been put away. */
    private var atEdge = emptyList<Rect>()
    private var revision = 0
    private var menu: View? = null
    private var menuOwner = -1
    private var menuLeft = -1L
    private var handle: Window? = null
    private var outside: Window? = null
    private var dragging = false

    /** The touch may become a gesture of the system, so only a long press of the bar counts. */
    private var isBarForSystem = false
    private var speed: VelocityTracker? = null

    /** A tap on a mini window, which HyperOS answers at once by opening it. A second one makes it fill the screen. */
    private var tapped: Window? = null
    private var tappedAt = 0L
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
        edge.redraw()
        schedule(80)
    }

    fun install(handles: MutableList<XposedInterface.HookHandle>) {
        val type = ReflectHelper.loadClassOrNull(loader,
            "com.android.wm.shell.multitasking.miuifreeform.MiuiFreeformModeController", module) ?: return
        fun watch(name: String, count: Int) {
            val m = ReflectHelper.findMethodByNameOrR8(type, name, count) ?: return
            ReflectHelper.hookAfter(module, "flyme_window_$name", m) { chain, _ ->
                val host = chain.thisObject ?: return@hookAfter
                if (shell.get() !== host) shell = WeakReference(host)
                if (name == "onInit" || !config().windowLogic) return@hookAfter
                val id = if (count == 1) chain.getArg(0) as? Int else null
                main.post {
                    if (id != null && name == "onTaskVanished") release(id)
                    if (id != null && name == "onTaskAppeared") {
                        val now = SystemClock.uptimeMillis()
                        appeared.entries.removeAll { now - it.value > 5000 }
                        // Opened anew, so nothing of the last time counts.
                        if (visible.none { it.id == id }) release(id)
                        appeared[id] = now
                    }
                    if (context != null) schedule(80)
                }
            }?.let(handles::add)
        }
        edge.install(handles)
        leaveBars(handles)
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
                    if (context == null || tracked.isEmpty()) return@post
                    schedule(80)
                    main.postDelayed(refresh, 520)
                }
            }?.let(handles::add)
        }
    }

    /** HyperOS would move a window by its bar at the same time as we do. */
    private fun leaveBars(handles: MutableList<XposedInterface.HookHandle>) {
        val type = ReflectHelper.loadClassOrNull(loader,
            "com.android.wm.shell.multitasking.miuifreeform.MiuiFreeformModeMoveHandler", module) ?: return
        val method = ReflectHelper.findMethodByNameOrR8(type, "onBottomCaptionHandleMotionEvents", 5)
            ?: return HookLogger.warn(module, "method_missing", "id=flyme_window_bar")
        ReflectHelper.hookSafe(module, "flyme_window_bar", method) { chain ->
            val from = chain.getArg(2) as? PointF
            val id = ReflectHelper.invokeMethod(chain.getArg(3), "getTaskId") as? Int
            if (chain.getArg(4) == MotionEvent.ACTION_DOWN && !config().windowLogic) bar.leave()
            if (from != null && id != null && bar.isOurs(id, from.x, from.y)) null else chain.proceed()
        }?.let(handles::add)
    }

    /** Every new window is a light one. Whoever opens a free one has to say so. */
    fun expect(pkg: String, task: Int = -1, free: Boolean = false) {
        if (context == null || !config().windowLogic) return
        val launch = Launch(pkg, task, free, SystemClock.uptimeMillis())
        pending.add(launch)
        forget { it.pkg == pkg && it !== launch }
        schedule(120)
    }

    private fun forget(which: (Launch) -> Boolean) {
        val gone = pending.filter(which)
        pending.removeAll { launch -> gone.any { it === launch } }
        gone.forEach { unmuteGone(it.task) }
    }

    /** One that is behind the edge is still tracked, so it stays muted. */
    private fun unmuteGone(task: Int) {
        if (task !in tracked && pending.none { it.task == task }) audio?.release(task)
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

    /** An app may turn its window some time after a touch, and nobody says so. Not put off by [schedule]. */
    private val refreshLate = Runnable { schedule(0) }

    private val refresh = Runnable {
        val now = SystemClock.uptimeMillis()
        if (context == null || !config().windowLogic) return@Runnable
        forget { now - it.whenMs > 4500 }
        // It may take a moment until a new window can be seen.
        if (pending.isNotEmpty() || appeared.any { (id, at) -> id !in tracked && now - at < 1200 }) schedule(240)
        val ticket = ++revision
        onShell { host, repo ->
            val display = ReflectHelper.getFieldValue<Any>(host, "mMiuiFreeformModeDisplayInfo")
            (ReflectHelper.invokeMethod(display, "isImeShowing") as? Boolean)?.let { typing = it }
            val ids = ReflectHelper.invokeMethod(repo, "getFreeformTasksInZOrder") as? List<*> ?: return@onShell
            val others = mutableListOf<Rect>()
            val away = mutableListOf<Rect>()
            val known = mutableSetOf<Int>()
            val pinned = mutableSetOf<Int>()
            val list = ids.filterIsInstance<Int>().mapNotNull { id ->
                val task = ReflectHelper.invokeMethod(repo, "getMiuiFreeformTaskInfo", id) ?: return@mapNotNull null
                val info = ReflectHelper.invokeMethod(task, "getTaskInfo") as? ActivityManager.RunningTaskInfo ?: return@mapNotNull null
                if (ReflectHelper.getFieldValue<Int>(info, "displayId") != 0) return@mapNotNull null
                known += id
                if (ReflectHelper.invokeMethod(task, "isInPinMode") == true) {
                    pinned += id
                    (ReflectHelper.invokeMethod(task, "getPinFloatingWindowPos") as? Rect)?.let { away += Rect(it) }
                    return@mapNotNull null
                }
                if (ReflectHelper.getFieldValue<Boolean>(info, "isVisible") == false) return@mapNotNull null
                val rect = ReflectHelper.invokeMethod(task, "getActiveTaskScaleBounds") as? Rect ?: return@mapNotNull null
                if (rect.isEmpty) return@mapNotNull null
                val pkg = ReflectHelper.invokeMethod(task, "getPackageName") as? String
                if (pkg == null || ReflectHelper.getFieldValue<Int>(info, "userId") != 0) {
                    others += Rect(rect)
                    return@mapNotNull null
                }
                val uid = ReflectHelper.getFieldValue<android.content.pm.ActivityInfo>(info, "topActivityInfo")
                    ?.takeIf { it.packageName == pkg }?.applicationInfo?.uid ?: -1
                Window(id, pkg, uid, Rect(rect), ReflectHelper.invokeMethod(task, "isMiniState") == true, isMoving(task))
            }
            main.post {
                if (ticket == revision && context != null) {
                    foreign = others
                    atEdge = away
                    update(list, known, pinned)
                }
            }
        }
    }

    /** @param known also those that are at the side or behind the lock screen. They stay what they are until they are gone. */
    private fun update(list: List<Window>, known: Set<Int>, pinned: Set<Int>) {
        visible = list
        val now = SystemClock.uptimeMillis()
        val screen = screen()
        for (id in tracked.keys.toList()) {
            val entry = tracked[id] ?: continue
            val window = list.find { it.id == id }
            // Whatever was meant to close it came too late.
            if (id in pinned) entry.closingUntil = 0L
            val isClosed = window == null && entry.closingUntil != 0L && now >= entry.closingUntil
            if (id !in known || isClosed || window != null && window.pkg != entry.pkg) release(id)
        }
        for (w in list) {
            // Those from before the switch was turned on are not closed by the first touch.
            val entry = tracked.getOrPut(w.id) { Tracked(w.pkg, free = !started && w.id !in appeared, since = now) }
            entry.turn(screen, w.rect.width() > w.rect.height(), now)
            val age = now - entry.since
            if (entry.home == null && !w.mini && !(dragging && w.id == handle?.id) && (age >= SETTLED_MS && !w.moving || age >= SETTLED_AT_LAST_MS)) {
                entry.home = Rect(w.rect)
            }
        }
        started = true
        pending.removeAll { launch ->
            val match = list.firstOrNull { w ->
                w.pkg == launch.pkg && if (launch.task >= 0) w.id == launch.task
                else (appeared[w.id] ?: 0L) >= launch.whenMs - 500L
            } ?: return@removeAll false
            tracked[match.id]?.free = launch.free
            true
        }
        if (list.any { !it.mini && tracked[it.id]?.home == null }) schedule(SETTLED_MS / 2)
    }

    private fun isMoving(task: Any) = (ReflectHelper.invokeMethod(task, "getAnimatingTypes") as? Collection<*>)?.isNotEmpty() == true

    private fun screen() = context?.getSystemService(WindowManager::class.java)?.maximumWindowMetrics?.bounds

    private fun isUpright() = screen()?.let { it.height() >= it.width() } != false

    private fun release(id: Int) {
        tracked.remove(id)
        appeared.remove(id)
        unmuteGone(id)
        if (id == menuOwner) dismissMenu()
        if (id == handle?.id || id == outside?.id) cancelTouch()
    }

    fun clear() {
        cancelTouch()
        revision++
        main.removeCallbacks(refresh)
        main.removeCallbacks(refreshLate)
        visible = emptyList()
        foreign = emptyList()
        atEdge = emptyList()
        tracked.clear()
        pending.clear()
        appeared.clear()
        started = false
        tapped = null
        audio?.clear()
        audio = null
        context = null
        edge.redraw()
    }

    fun cancelTouch() {
        main.removeCallbacks(hold)
        if (dragging) letGo() else bar.giveBack()
        handle = null
        outside = null
        dragging = false
        speed?.recycle()
        speed = null
        dismissMenu()
    }

    fun isAtEdge(x: Float, y: Float) = atEdge.any { it.contains(x.toInt(), y.toInt()) }

    private val hold = Runnable {
        val w = handle ?: return@Runnable
        if (config().windowTools && tracked.containsKey(w.id) && GestureTouches.claim()) {
            handle = null
            tapped = null
            runCatching { showMenu(w) }.onFailure { HookLogger.warn(module, "flyme_tools_failed", "window", it) }
        }
    }

    /** Only the narrow handle and an actual outside tap affect a transient window. */
    fun observe(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) bar.leave()
        val ctx = context ?: return false
        if (!config().windowLogic) return false
        // The handle at the side may have been moved.
        if (e.actionMasked == MotionEvent.ACTION_UP && atEdge.isNotEmpty()) schedule(700)
        // The tools may have heard of the touch first and be gone already.
        if (menu != null || menuLeft == e.downTime) {
            if (e.actionMasked == MotionEvent.ACTION_DOWN && !typing && TouchedWindow.isApp(e.rawX.toInt(), e.rawY.toInt()) == true) keepFromApp(ctx, e)
            return true
        }
        if (visible.isEmpty()) return false
        val x = e.rawX
        val y = e.rawY
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                cancelTouch()
                val first = tapped
                tapped = null
                if (ctx.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false) return false
                val again = first != null && e.eventTime - tappedAt < ViewConfiguration.getDoubleTapTimeout() &&
                    hypot(x - downX, y - downY) < ViewConfiguration.get(ctx).scaledDoubleTapSlop
                downX = x
                downY = y
                // The window is on its way from the first tap and gets its new one when it is there.
                if (first != null && again && GestureTouches.claim()) {
                    main.postDelayed({ fillWhenStill(first, 4) }, 300)
                    return true
                }
                val w = visible.firstOrNull { it.rect.contains(x.toInt(), y.toInt()) ||
                    (abs(x - it.rect.centerX()) < 44 * dp && abs(y - it.rect.bottom) < 12 * dp) }
                if (w == null) {
                    val height = ctx.resources.displayMetrics.heightPixels
                    val insets = GestureBars.current?.rootWindowInsets
                    val ime = ctx.getSystemService(InputMethodManager::class.java)
                    val keyboard = maxOf(insets?.getInsets(WindowInsets.Type.ime())?.bottom ?: 0,
                        ReflectHelper.invokeMethod(ime, "getInputMethodWindowVisibleHeight") as? Int ?: 0)
                    if (config().dismissOutside && closesOutside(y, height, EDGE_DP * dp, keyboard, typing)) {
                        val light = visible.firstOrNull { tracked[it.id]?.free == false && !it.mini }
                        val entry = tracked[light?.id]
                        // The shade, the volume, a handle and other windows are in front of the app, not beside the window.
                        if (entry != null && !isAtEdge(x, y) && foreign.none { it.contains(x.toInt(), y.toInt()) }) {
                            val isApp = TouchedWindow.isApp(x.toInt(), y.toInt())
                            if (isApp != false) outside = light
                            if (isApp == true && takesTouch(entry.closingUntil, SystemClock.uptimeMillis())) keepFromApp(ctx, e)
                        }
                    }
                } else if (tracked[w.id]?.pkg == w.pkg &&
                    (w.mini || abs(x - w.rect.centerX()) < FlymeWindowMoves.barReach(w.rect.width(), dp) && abs(y - w.rect.bottom) <= 17 * dp)
                ) {
                    handle = w
                    isBarForSystem = isForSystem(ctx, x, y)
                    if (!w.mini && !isBarForSystem && canClaim) bar.take(w.id, x, y)
                    speed = VelocityTracker.obtain().also { it.addMovement(e) }
                    if (config().windowTools) main.postDelayed(hold, ViewConfiguration.getLongPressTimeout().toLong())
                }
                return handle != null
            }
            MotionEvent.ACTION_MOVE -> {
                speed?.addMovement(e)
                val moved = hypot(x - downX, y - downY)
                if (moved > ViewConfiguration.get(ctx).scaledTouchSlop) {
                    main.removeCallbacks(hold)
                    outside = null
                    val w = handle ?: return false
                    if (!dragging) {
                        // HyperOS moves a mini window itself.
                        val isOurs = !w.mini && !isBarForSystem && !bar.isTheirs(downX, downY)
                        if (isOurs) canClaim = GestureTouches.claim()
                        if (!isOurs || !canClaim) {
                            handle = null
                            return false
                        }
                    }
                    dragging = true
                    follow(w, x - downX, y - downY)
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
                val tracker = speed
                speed = null
                val isTap = hypot(x - downX, y - downY) <= ViewConfiguration.get(ctx).scaledTouchSlop &&
                    e.eventTime - e.downTime < ViewConfiguration.getLongPressTimeout()
                if (w != null && wasDrag && tracker != null) {
                    tracker.addMovement(e)
                    tracker.computeCurrentVelocity(1000)
                    drop(w, x - downX, y - downY, tracker.xVelocity, tracker.yVelocity)
                } else if (w != null && w.mini && isTap) {
                    tapped = w
                    tappedAt = e.eventTime
                } else if (previous != null && isTap && tracked[previous.id]?.free == false) close(previous, downX.toInt(), downY.toInt())
                tracker?.recycle()
                schedule(330)
                main.removeCallbacks(refreshLate)
                main.postDelayed(refreshLate, 1300)
                return w != null
            }
        }
        return false
    }

    /**
     * A touch beside a window is for the window, so what lies below must not open. It has to be taken when it begins: the
     * app gets its end at the same time as we do. That also stops the app from being scrolled there until the window is
     * closed or kept open. Only for one that would go to an app, see [TouchedWindow].
     */
    private fun keepFromApp(ctx: Context, down: MotionEvent) {
        val x = down.rawX
        val y = down.rawY
        // A tap beside the small screen ends the one-handed mode.
        if (GestureBars.oneHanded) return
        if (isForSystem(ctx, x, y)) return
        if ((visible.map { it.rect } + foreign + atEdge).any { nextTo(x, y, it.left, it.top, it.right, it.bottom, RESIZE_ZONE_DP * dp) }) return
        // Whatever is going on now would be taken. After so long that may already be the next touch.
        if (SystemClock.uptimeMillis() - down.eventTime > LATE_MS) return
        if (GestureTouches.claim()) onClaim()
    }

    private fun isForSystem(ctx: Context, x: Float, y: Float): Boolean {
        val screen = ctx.getSystemService(WindowManager::class.java)?.maximumWindowMetrics?.bounds ?: return true
        return inGestureZone(x, y, screen.width(), screen.height(), dp, backZone())
    }

    private fun operate(w: Window, action: (Any, Any, Any) -> Unit) {
        if (tracked[w.id]?.pkg != w.pkg) return
        onWindow(w, action)
        schedule(440)
    }

    /** Only while the window is still the same, can be seen and is not at the side. */
    private fun onWindow(w: Window, action: (Any, Any, Any) -> Unit) = onShell { host, repo ->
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

    /** Not when the window is by now where it has been touched, at [x] and [y]. */
    private fun close(w: Window, x: Int = -1, y: Int = -1) {
        val entry = tracked[w.id] ?: return
        val now = SystemClock.uptimeMillis()
        if (now < entry.closingUntil) return
        // The shell adds its animation type asynchronously. Guard the gap until it starts.
        entry.closingUntil = now + 440L
        operate(w) { _, anim, task ->
            if ((ReflectHelper.invokeMethod(task, "getActiveTaskScaleBounds") as? Rect)?.contains(x, y) == true) main.post { entry.closingUntil = 0L }
            else closeTask(anim, task)
        }
    }

    private fun drop(w: Window, dx: Float, dy: Float, vx: Float, vy: Float) {
        val entry = tracked[w.id]
        val size = entry?.home?.let { w.rect.width().toFloat() / it.width() } ?: 1f
        val move = if (entry == null) WindowMove.NONE else FlymeWindowMoves.release(dx, dy, vx, vy, entry.free, size, w.rect.height(), isUpright(), dp)
        when (move) {
            WindowMove.NONE -> {}
            WindowMove.DEFAULT -> restore(w)
            WindowMove.RESIZE -> resize(w, FlymeWindowMoves.factor(dy, w.rect.height()))
            WindowMove.MINI -> shrink(w)
            WindowMove.FULL -> fill(w)
            WindowMove.EDGE_LEFT -> putAway(w, right = false)
            WindowMove.EDGE_RIGHT -> putAway(w, right = true)
        }
        letGo()
        if (move != WindowMove.NONE) tick()
    }

    private fun follow(w: Window, dx: Float, dy: Float) {
        val width = screen()?.width() ?: return
        if (tracked[w.id]?.pkg != w.pkg) return
        onWindow(w) { _, anim, task ->
            val screen = edge.screen()
            // Again with each move, as the window may still be on its way from something else when the finger sets off.
            if (drag == null && ReflectHelper.invokeMethod(task, "isNormalState") == true) drag = FlymeWindowDrag.begin(anim, task, screen)
            val held = drag?.takeIf { it.isOf(task) && it.canGoOn(screen) } ?: return@onWindow
            held.follow(FlymeWindowMoves.follow(held.from, held.width, held.height, dx, dy, width))
        }
    }

    /** Whoever does something with the window under the finger also ends the drag. */
    private fun take(task: Any): FlymeWindowDrag? {
        val held = drag?.takeIf { it.isOf(task) } ?: return null
        drag = null
        if (held.canGoOn(edge.screen())) return held
        held.forget()
        return null
    }

    /** The window goes back to where it was, unless somebody has taken it. */
    private fun letGo() = onShell { _, repo ->
        val held = drag ?: return@onShell
        drag = null
        val isThere = (ReflectHelper.invokeMethod(repo, "getFreeformTasksInZOrder") as? List<*>)
            ?.any { held.isOf(ReflectHelper.invokeMethod(repo, "getMiuiFreeformTaskInfo", it)) } == true
        if (isThere && held.canGoOn(edge.screen())) held.settle(held.from) else held.forget()
    }

    /** Lets a window go to [to] from where it is, under the finger or not. */
    private fun moveTo(anim: Any, task: Any, to: WindowPlace) {
        (take(task) ?: FlymeWindowDrag.begin(anim, task, edge.screen()))?.settle(to)
    }

    private fun tick() {
        if (config().haptics) GestureBars.current?.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
    }

    private fun shrink(w: Window) = operate(w) { host, anim, task ->
        val held = take(task)
        held?.handOver()
        ReflectHelper.invokeMethod(host, "fromFreeformToMini", w.id)
        if (held == null) return@operate
        if (ReflectHelper.invokeMethod(task, "isMiniState") == true) {
            // A tap opens it as large as before, not as small as the finger has left it.
            ReflectHelper.invokeMethod(task, "setMiniRestoreScaleX", held.from.scale)
            ReflectHelper.invokeMethod(task, "setMiniRestoreScaleY", held.from.scale)
        } else moveTo(anim, task, held.from)
    }

    private fun fill(w: Window) = operate(w) { _, anim, task ->
        take(task)?.stay()
        ReflectHelper.invokeMethod(anim, "startMaximizeShellTransition", task, false)
    }

    private fun fillWhenStill(w: Window, tries: Int): Unit = operate(w) { _, anim, task ->
        if (tries > 0 && isMoving(task)) main.postDelayed({ fillWhenStill(w, tries - 1) }, 200)
        else ReflectHelper.invokeMethod(anim, "startMaximizeShellTransition", task, false)
    }

    /** Back to where it was opened, and a light one again. */
    private fun restore(w: Window) {
        val entry = tracked[w.id] ?: return
        entry.free = false
        val home = entry.home ?: return
        operate(w) { _, anim, task ->
            val original = ReflectHelper.invokeMethod(task, "getBounds") as? Rect ?: return@operate
            if (original.isEmpty) return@operate
            moveTo(anim, task, WindowPlace(home.left, home.top, home.width().toFloat() / original.width()))
        }
    }

    /** Behind the side of the screen, with a handle to bring it back. Where HyperOS has no such thing it is made small instead. */
    private fun putAway(w: Window, right: Boolean) {
        val entry = tracked[w.id] ?: return
        if (SystemClock.uptimeMillis() < entry.closingUntil) return
        operate(w) { host, anim, task ->
            val bounds = ReflectHelper.invokeMethod(task, "getBounds") as? Rect ?: return@operate
            val scale = ReflectHelper.invokeMethod(task, "getFreeformScale") as? Float ?: return@operate
            val held = take(task)
            val from = held?.from ?: WindowPlace(bounds.left, bounds.top, scale)
            held?.handOver()
            val pins = ReflectHelper.getFieldValue<Any>(host, "mMiuiFreeformModePinHandler")
            val result = edge.putAway(pins, task, right, w.rect.centerY(), from)
            if (result == FlymeEdgeHandles.Result.DONE) {
                // A touch beside it is no longer for this one.
                main.post { visible = visible.filter { it.id != w.id } }
                return@operate
            }
            // While the recent apps open HyperOS keeps it for later, when nobody expects it any more.
            ReflectHelper.invokeMethod(host, "clearPendingPinForRecents", w.id, "refused")
            if (held != null) moveTo(anim, task, from)
            if (result == FlymeEdgeHandles.Result.MISSING) main.post { shrink(w) }
        }
    }

    /** Called on the executor of the shell. */
    private fun closeBehindEdge(task: Any) {
        val anim = ReflectHelper.getFieldValue<Any>(shell.get(), "mMiuiFreeformModeAnimation") ?: return
        ReflectHelper.invokeMethod(anim, "startExitFreeformShellTransition", task, false)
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

        /** After that a new window is where it belongs. */
        private const val SETTLED_MS = 600L
        private const val SETTLED_AT_LAST_MS = 5000L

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

    private fun resize(w: Window, factor: Float) {
        val dm = context?.resources?.displayMetrics ?: return
        val width = dm.widthPixels
        val height = dm.heightPixels
        val margin = (8 * dp).toInt()
        tracked[w.id]?.free = true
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
            moveTo(anim, task, WindowPlace(left, top, scale))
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
            cornerRadius = 24f * dp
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
        if (!w.mini) item(R.string.fly_default, "Default") { restore(w) }
        if (isUpright()) item(R.string.fly_edge, "Edge") {
            putAway(w, right = w.rect.centerX() * 2 >= ctx.resources.displayMetrics.widthPixels)
        }
        if (!w.mini) item(R.string.fly_mini, "Mini") { shrink(w) }
        item(R.string.fly_full, "Full") { fill(w) }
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
