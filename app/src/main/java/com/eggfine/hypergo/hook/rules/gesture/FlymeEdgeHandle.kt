package com.eggfine.hypergo.hook.rules.gesture

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewTreeObserver
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.rules.systemui.notifcc.FlymeSpring
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.util.concurrent.Executor
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Windows that have been put away at the side of the screen. HyperOS (4.0.10) can do that itself: the window goes on living
 * behind the edge, and an icon that sticks out brings it back. HyperOS keeps all of that in order, over the shade, the lock
 * screen and turns of the screen. Only how it looks and moves is that of Flyme 12.7 here: the window slides out as it is, a
 * grey handle comes in, and the window comes back to where it was. There is one at a time. Everything here runs on the
 * executor of the shell, which also draws the handle.
 *
 * @param close closes the window of a task
 */
internal class FlymeEdgeHandles(
    private val module: XposedModule,
    private val loader: ClassLoader,
    private val close: (Any) -> Unit,
    private val isOn: () -> Boolean
) {
    enum class Result { DONE, REFUSED, MISSING }

    private class Origin(val place: WindowPlace, val width: Int, val height: Int)

    private val origins = mutableMapOf<Int, Origin>()

    /** Windows that slide in and out as they are, without the icon that HyperOS lays over them. */
    private val plain = mutableSetOf<Int>()
    private var asked = -1
    private var pin: Method? = null
    @Volatile private var shown = WeakReference<View>(null)
    private val display by lazy { ReflectHelper.loadClassOrNull(loader, "com.android.wm.shell.multitasking.common.MultiTaskingDisplayInfo", module) }

    fun install(hooks: MutableList<XposedInterface.HookHandle>) {
        val root = "com.android.wm.shell.multitasking.miuifreeform"
        val pins = ReflectHelper.loadClassOrNull(loader, "$root.MiuiFreeformModePinHandler", module) ?: return
        val view = ReflectHelper.loadClassOrNull(loader, "$root.miuibubbles.views.MiuiBubbleImageView", module)
        fun find(type: Class<*>, name: String, count: Int): Method? = ReflectHelper.findMethodByNameOrR8(type, name, count)
            .also { if (it == null) HookLogger.warn(module, "method_missing", "id=flyme_edge method=$name") }

        val start = find(pins, "startPinAnimation", 5) ?: return
        ReflectHelper.hookSafe(module, "flyme_edge_start", start) { chain ->
            val task = chain.getArg(0)
            val id = task?.let(::idOf)
            // One that the user has dragged to the side has no place to go back to but the one HyperOS finds.
            if (id != null && id != asked) origins.remove(id)
            val result = chain.proceed()
            if (isOn() && id != null && isPinned(task)) runCatching { started(chain.thisObject, task, id) }
                .onFailure { HookLogger.warn(module, "flyme_edge_start", "id=$id", it) }
            result
        }?.let(hooks::add) ?: return
        pin = start
        find(pins, "setPinAnimInfo", 4)?.let { method ->
            ReflectHelper.hookAfter(module, "flyme_edge_out", method) { chain, _ ->
                val task = chain.getArg(0)
                val bubble = chain.getArg(1) as? Rect
                if (isOn() && task != null && bubble != null) slideOut(task, bubble, chain.getArg(2))
            }?.let(hooks::add)
        }
        find(pins, "setUnPinAnimInfo", 5)?.let { method ->
            ReflectHelper.hookAfter(module, "flyme_edge_in", method) { chain, _ ->
                val task = chain.getArg(0) ?: return@hookAfter
                val id = idOf(task) ?: return@hookAfter
                val origin = origins.remove(id)
                plain.remove(id)
                // One that has been dragged out is by now where the finger has left it.
                if (isOn() && chain.getArg(2) == true) slideIn(task, id, chain.getArg(4), origin.takeIf { chain.getArg(3) != true })
            }?.let(hooks::add)
        }
        find(pins, "drawIcon", 3)?.let { method ->
            ReflectHelper.hookSafe(module, "flyme_edge_icon", method) { chain ->
                if (isOn() && idOf(chain.getArg(0)) in plain) null else chain.proceed()
            }?.let(hooks::add)
        }
        find(pins, "onTaskVanished", 1)?.let { method ->
            ReflectHelper.hookAfter(module, "flyme_edge_gone", method) { chain, _ ->
                origins.remove(chain.getArg(0))
                plain.remove(chain.getArg(0))
            }?.let(hooks::add)
        }
        if (view == null) return
        find(view, "onDraw", 1)?.takeIf { it.declaringClass == view }?.let { method ->
            ReflectHelper.hookSafe(module, "flyme_edge_draw", method) { chain ->
                val bubble = chain.thisObject as View
                if (shown.get() !== bubble) shown = WeakReference(bubble)
                val canvas = chain.getArg(0) as Canvas
                // While it is dragged out HyperOS shows how large the window will be.
                val isWindow = ReflectHelper.getFieldValue<Int>(bubble, "mScaledWidth") != bubble.width
                when {
                    !isOn() -> chain.proceed()
                    isWindow -> handleOf(bubble).run { hasShadow = true; chain.proceed() }
                    else -> handleOf(bubble).draw(canvas, ReflectHelper.getFieldValue<Int>(bubble, "mAlpha") ?: 255)
                }
            }?.let(hooks::add)
        }
        find(view, "dispatchTouchEvent", 1)?.takeIf { it.declaringClass == view }?.let { method ->
            ReflectHelper.hookAfter(module, "flyme_edge_touch", method) { chain, result ->
                val action = (chain.getArg(0) as MotionEvent).actionMasked
                // One that the view does not want never ends for it.
                if (isOn() && (action != MotionEvent.ACTION_DOWN || result == true)) handleOf(chain.thisObject as View).touched(action)
            }?.let(hooks::add)
        }
    }

    /**
     * @param pins `MiuiFreeformModePinHandler`
     * @param middle where the handle will be
     * @param from where the window comes back to
     */
    fun putAway(pins: Any?, task: Any, right: Boolean, middle: Int, from: WindowPlace): Result {
        val method = pin?.takeIf { it.declaringClass.isInstance(pins) } ?: return Result.MISSING
        val id = idOf(task) ?: return Result.MISSING
        val (width, height) = screen() ?: return Result.MISSING
        val size = ReflectHelper.getFieldValue<Int>(pins, "mFloatingWindowHeight") ?: return Result.MISSING
        origins[id] = Origin(from, width, height)
        asked = id
        try {
            // HyperOS takes the scale of the window from when it was touched.
            ReflectHelper.invokeMethod(task, "setDownParams")
            method.invoke(pins, task, if (right) width - 1f else 0f, middle - size / 2f, 0f, 0f)
        } catch (e: ReflectiveOperationException) {
            HookLogger.warn(module, "flyme_edge_put_away", "id=$id", e)
        } finally {
            asked = -1
        }
        if (isPinned(task)) return Result.DONE
        origins.remove(id)
        return Result.REFUSED
    }

    private fun idOf(task: Any?) = ReflectHelper.invokeMethod(task, "getTaskId") as? Int
    private fun isPinned(task: Any?) = ReflectHelper.invokeMethod(task, "isInPinMode") == true

    /** How wide and high it is. */
    fun screen(): Pair<Int, Int>? {
        val type = display ?: return null
        val width = ReflectHelper.invokeStaticMethod(type, "getDisplayWidth") as? Int ?: return null
        val height = ReflectHelper.invokeStaticMethod(type, "getDisplayHeight") as? Int ?: return null
        return Pair(width, height)
    }

    private fun started(pins: Any?, task: Any?, id: Int) {
        val repo = ReflectHelper.getFieldValue<Any>(pins, "mMultiTaskingTaskRepository")
        (ReflectHelper.invokeMethod(repo, "getFreeformTasksInZOrder") as? List<*>)?.toList()?.forEach { other ->
            if (other == id || other !is Int) return@forEach
            val before = ReflectHelper.invokeMethod(repo, "getMiuiFreeformTaskInfo", other)?.takeIf(::isPinned) ?: return@forEach
            ReflectHelper.invokeMethod(pins, "removeBubble", other)
            close(before)
        }
        // HyperOS shows it only when the window has come to rest, which takes longer now that all of it goes.
        ReflectHelper.getFieldValue<Handler>(pins, "mHandler")?.postDelayed({
            if (!isOn() || !isPinned(task)) return@postDelayed
            val bubbles = ReflectHelper.getFieldValue<Any>(pins, "mMiuiBubbleController")
            val isThere = ReflectHelper.invokeMethod(ReflectHelper.invokeMethod(bubbles, "getBubbleData"), "hasBubbleInStackWithKey", id)
            if (isThere == false) ReflectHelper.invokeMethod(bubbles, "addBubbleWithAnimation", task)
        }, HANDLE_DELAY_MS)
    }

    /** HyperOS cuts the window down to the size of the icon on its way to the edge. */
    private fun slideOut(task: Any, bubble: Rect, target: Any?) {
        val id = idOf(task) ?: return
        val (width, _) = screen() ?: return
        val scale = origins[id]?.place?.scale ?: ReflectHelper.invokeMethod(target, "getScaleX") as? Float ?: return
        val size = ReflectHelper.invokeMethod(task, "getTaskBounds") as? Rect ?: return
        if (size.isEmpty) return
        val top = bubble.exactCenterY() - size.height() * scale / 2
        val out = Rect(size).apply { offsetTo(FlymeWindowMoves.beyond(bubble.centerX() * 2 > width, size.width() * scale, width), top.roundToInt()) }
        ReflectHelper.invokeMethod(target, "setAnimParam", out, scale, scale, 0f)
        whole(target, size)
        plain += id
    }

    private fun slideIn(task: Any, id: Int, target: Any?, origin: Origin?) {
        val (width, height) = screen() ?: return
        val bubble = ReflectHelper.invokeMethod(task, "getPinFloatingWindowPos") as? Rect ?: return
        val size = ReflectHelper.invokeMethod(task, "getTaskBounds") as? Rect ?: return
        if (size.isEmpty) return
        // After a turn of the screen the old place means nothing.
        origin?.takeIf { it.width == width && it.height == height }?.place?.let {
            ReflectHelper.invokeMethod(target, "setAnimParam", Rect(size).apply { offsetTo(it.left, it.top) }, it.scale, it.scale, 0f)
        }
        val scale = ReflectHelper.invokeMethod(target, "getScaleX") as? Float ?: return
        val to = ReflectHelper.invokeMethod(target, "getCurrentBounds") as? Rect ?: return
        val out = Rect(size).apply { offsetTo(FlymeWindowMoves.beyond(bubble.centerX() * 2 > width, size.width() * scale, width), to.top) }
        val now = ReflectHelper.invokeMethod(task, "getBaseAnimTarget")
        ReflectHelper.invokeMethod(now, "setBaseAnimTargetParam", out, scale, scale, 0f)
        whole(now, size)
        whole(target, size)
        plain += id
    }

    private fun whole(target: Any?, size: Rect) {
        ReflectHelper.invokeMethod(target, "setClipWidth", size.width().toFloat())
        ReflectHelper.invokeMethod(target, "setClipHeight", size.height().toFloat())
    }

    private fun handleOf(view: View) = view.getTag(TAG) as? EdgeHandle ?: EdgeHandle(view, luma).also { view.setTag(TAG, it) }

    /** After the switch has been turned on or off, as nobody else draws the handle again. */
    fun redraw() {
        val view = shown.get() ?: return
        view.post {
            if (!isOn()) (view.getTag(TAG) as? EdgeHandle)?.stop()
            view.invalidate()
        }
    }

    /** Tells whether what is below a view is dark, which HyperOS does for its own bars. */
    private val luma: ((View, Handler, () -> Rect, (Boolean) -> Unit) -> Any?) = { view, handler, area, onDark ->
        ReflectHelper.loadClassOrNull(loader, "com.android.wm.shell.shared.handles.RegionSamplingHelper")?.let { type ->
            runCatching {
                val callback = loader.loadClass("${type.name}\$SamplingCallback")
                val proxy = Proxy.newProxyInstance(loader, arrayOf(callback)) { self, method, args ->
                    when (method.name) {
                        "getSampledRegion" -> area()
                        "isSamplingEnabled" -> true
                        "onRegionDarknessChanged" -> { onDark(args[0] == true); null }
                        "equals" -> self === args?.getOrNull(0)
                        "hashCode" -> System.identityHashCode(self)
                        "toString" -> "EdgeHandle"
                        else -> null
                    }
                }
                val back = Executor { android.os.AsyncTask.SERIAL_EXECUTOR.execute(it) }
                type.getConstructor(View::class.java, callback, Executor::class.java, Executor::class.java)
                    .newInstance(view, proxy, Executor { handler.post(it) }, back)
                    .also { ReflectHelper.invokeMethod(it, "setWindowVisible", true) }
            }.onFailure { HookLogger.warn(module, "flyme_edge_luma", "fallback=white", it) }.getOrNull()
        }
    }

    private companion object {
        const val HANDLE_DELAY_MS = 200L

        /** Has to look like the id of a resource, and no app has any of this package. */
        const val TAG = 0x7A0D0001
    }
}

/**
 * The handle, drawn into the view that HyperOS has for the icon. That one is as wide as high, and [VISIBLE_DP] of it are on
 * the screen. The rest of the plate lies behind the edge.
 */
internal class EdgeHandle(
    private val view: View,
    private val sampler: (View, Handler, () -> Rect, (Boolean) -> Unit) -> Any?
) {
    private val dp = view.resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val timer = Handler(Looper.myLooper() ?: Looper.getMainLooper())
    private var luma: Any? = null
    private var fade: ValueAnimator? = null
    private var tint: ValueAnimator? = null
    private var squeeze: ValueAnimator? = null

    /** 1 with the plate, 0 when only the line is left. */
    private var plate = 1f

    /** 1 when the line is black, for a light background. */
    private var black = 0f
    private var size = 1f

    /** HyperOS gives the view a shadow whenever it draws the icon, and that one stays. */
    var hasShadow = true
    private var isStopped = false

    /** HyperOS moves the view without a new layout, which is all that the sampler looks at. */
    private val place = ViewTreeObserver.OnPreDrawListener {
        ReflectHelper.invokeMethod(luma, "updateSamplingRect")
        true
    }

    private val rest = Runnable {
        if (!view.isAttachedToWindow) return@Runnable
        fade = animate(fade, plate, 0f, FADE_MS) { plate = it }
        if (luma == null) luma = sampler(view, timer, ::lineOnScreen) { isDark ->
            if (plate < 1f) tint = animate(tint, black, if (isDark) 0f else 1f, TINT_MS) { black = it }
        }
        ReflectHelper.invokeMethod(luma, "start", lineOnScreen())
        view.viewTreeObserver.run { removeOnPreDrawListener(place); addOnPreDrawListener(place) }
    }

    init {
        timer.postDelayed(rest, REST_MS)
        view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                wake()
                if (!isStopped) timer.postDelayed(rest, REST_MS)
            }
            override fun onViewDetachedFromWindow(v: View) {
                wake()
                // It has destroyed itself.
                luma = null
            }
        })
    }

    fun touched(action: Int) {
        when (action) {
            MotionEvent.ACTION_DOWN -> {
                wake()
                squeeze = animate(squeeze, size, PRESSED, PRESS_MS, PRESS) { size = it }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                squeeze = animate(squeeze, size, 1f, PRESS_MS, PRESS) { size = it }
                timer.removeCallbacks(rest)
                timer.postDelayed(rest, REST_MS)
            }
        }
    }

    /** Until it is drawn again. */
    fun stop() {
        isStopped = true
        hasShadow = true
        wake()
    }

    private fun wake() {
        timer.removeCallbacks(rest)
        view.viewTreeObserver.removeOnPreDrawListener(place)
        ReflectHelper.invokeMethod(luma, "stop")
        tint?.cancel()
        black = 0f
        if (plate < 1f) fade = animate(fade, plate, 1f, FADE_MS) { plate = it }
    }

    private fun animate(before: ValueAnimator?, from: Float, to: Float, millis: Long, ease: android.animation.TimeInterpolator? = null, set: (Float) -> Unit): ValueAnimator {
        before?.cancel()
        return ValueAnimator.ofFloat(from, to).apply {
            duration = millis
            ease?.let { interpolator = it }
            addUpdateListener { set(it.animatedValue as Float); view.invalidate() }
            start()
        }
    }

    private fun isRight() = view.translationX + view.width / 2f > view.rootView.width / 2f

    private fun lineOnScreen(): Rect {
        val at = IntArray(2).also(view::getLocationOnScreen)
        val left = at[0] + lineLeft(view.width / dp, isRight()) * dp
        val top = at[1] + (view.height - LINE_HEIGHT_DP * dp) / 2
        return Rect(left.roundToInt(), top.roundToInt(), ceil(left + LINE_DP * dp).toInt(), (top + LINE_HEIGHT_DP * dp).roundToInt())
    }

    /** @param alpha what HyperOS wants it to have, 0 to 255. It dims its icon to [STOCK_REST] at once when nobody touches it. */
    fun draw(canvas: Canvas, alpha: Int, right: Boolean = isRight()) {
        if (isStopped) {
            isStopped = false
            timer.postDelayed(rest, REST_MS)
        }
        if (hasShadow) {
            hasShadow = false
            ReflectHelper.invokeMethod(view, "setMiShadow", 0, 0f, 0f, 0f, 1f)
        }
        val shown = (alpha / STOCK_REST).coerceIn(0f, 1f)
        val width = view.width.toFloat()
        val middle = view.height / 2f
        val saved = canvas.save()
        val pivot = if (right) VISIBLE_DP / 2 * dp else width - VISIBLE_DP / 2 * dp
        canvas.scale(size, size, pivot, middle)
        if (plate > 0f) {
            paint.color = PLATE
            paint.alpha = (Color.alpha(PLATE) * plate * shown).roundToInt()
            canvas.drawRoundRect(0f, middle - HEIGHT_DP / 2 * dp, width, middle + HEIGHT_DP / 2 * dp, ROUND_DP * dp, ROUND_DP * dp, paint)
        }
        val grey = (255 * (1f - black)).roundToInt()
        paint.color = Color.rgb(grey, grey, grey)
        paint.alpha = ((WHITE_ALPHA + (BLACK_ALPHA - WHITE_ALPHA) * black) * shown).roundToInt()
        val left = lineLeft(width / dp, right) * dp
        val half = LINE_DP / 2 * dp
        canvas.drawRoundRect(left, middle - LINE_HEIGHT_DP / 2 * dp, left + LINE_DP * dp, middle + LINE_HEIGHT_DP / 2 * dp, half, half, paint)
        canvas.restoreToCount(saved)
    }

    internal companion object {
        // Flyme 12.7, mini_mode_handler_layout_main and mini_handler_*
        const val VISIBLE_DP = 24f
        const val HEIGHT_DP = 86f
        private const val ROUND_DP = 11f
        private const val LINE_DP = 3f
        private const val LINE_HEIGHT_DP = 48f
        private const val LINE_GAP_DP = 10f
        private const val PLATE = 0x8C4D4D4D.toInt()
        private const val WHITE_ALPHA = 230f
        private const val BLACK_ALPHA = 128f
        const val REST_MS = 10_000L
        private const val FADE_MS = 300L
        private const val TINT_MS = 1000L
        private const val PRESSED = .9f
        private const val PRESS_MS = 420L
        private val PRESS = FlymeSpring(250f, .99f, PRESS_MS)

        /** `MiuiBubbleImageView`, 0.4 of 255 */
        private const val STOCK_REST = 102f

        /** How far the line is from the left of a view as wide as [width]. */
        fun lineLeft(width: Float, right: Boolean): Float =
            if (right) VISIBLE_DP - LINE_GAP_DP - LINE_DP else width - VISIBLE_DP + LINE_GAP_DP
    }
}
