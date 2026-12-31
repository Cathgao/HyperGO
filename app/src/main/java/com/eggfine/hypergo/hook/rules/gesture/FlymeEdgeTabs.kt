package com.eggfine.hypergo.hook.rules.gesture

import android.app.ActivityManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import kotlin.math.abs
import kotlin.math.roundToInt

/** A window that has been put away at the side of the screen. */
internal data class EdgeWindow(val task: Int, val pkg: String, val free: Boolean, val right: Boolean)

/**
 * The tabs of windows at the side. HyperOS can do that as well, but only when the user drags a window there; nothing in its
 * interface starts it. So the window is closed, its app goes on in the background like after any other closing, and the tab
 * opens the same task again. Tabs are above the apps and below the shade and the lock screen. Main thread only.
 */
internal class FlymeEdgeTabs(
    private val main: Handler,
    /** Told about the task of every tab that is gone, except by [clear]. */
    private val onGone: (Int) -> Unit,
    private val open: (EdgeWindow) -> Boolean
) {
    private class Tab(val window: EdgeWindow, val view: View, val params: WindowManager.LayoutParams, val since: Long)

    private val tabs = mutableListOf<Tab>()
    private var context: Context? = null

    operator fun contains(task: Int) = tabs.any { it.window.task == task }

    /** Whether a point on the screen is on one of them. */
    fun isAt(x: Float, y: Float): Boolean = tabs.any { tab ->
        val at = IntArray(2).also(tab.view::getLocationOnScreen)
        tab.view.isShown && x >= at[0] && x < at[0] + tab.view.width && y >= at[1] && y < at[1] + tab.view.height
    }

    /** @param y the middle of the tab, on the screen */
    fun add(from: Context, window: EdgeWindow, y: Int, now: Long): Boolean {
        remove(window.task)
        // Has to make room, but only once the new one is there.
        val oldest = tabs.firstOrNull()?.takeIf { tabs.size >= MAX }
        return runCatching {
            val ctx = context ?: from.applicationContext.createWindowContext(from.display, FlymeGestureStrategy.LOW_PANEL_TYPE, null).also { context = it }
            val icon = ctx.packageManager.getApplicationIcon(window.pkg)
            val name = ctx.packageManager.getApplicationInfo(window.pkg, 0).loadLabel(ctx.packageManager)
            val view = EdgeTabView(ctx, icon, window.right)
            view.contentDescription = name
            val dp = ctx.resources.displayMetrics.density
            val params = WindowManager.LayoutParams((WIDTH_DP * dp).roundToInt(), (HEIGHT_DP * dp).roundToInt(), FlymeGestureStrategy.LOW_PANEL_TYPE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT).apply {
                gravity = Gravity.TOP or if (window.right) Gravity.RIGHT else Gravity.LEFT
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                setFitInsetsTypes(0)
                title = "HyperGO-EdgeWindow"
            }
            val tab = Tab(window, view, params, now)
            params.y = place(ctx, tab, y - params.height / 2, except = oldest) ?: return false
            view.setOnTouchListener(Drag(ctx, tab))
            view.setOnClickListener { if (open(tab.window)) remove(tab.window.task) }
            view.visibility = if (isUpright(ctx)) View.VISIBLE else View.GONE
            ctx.getSystemService(WindowManager::class.java)!!.addView(view, params)
            tabs += tab
            oldest?.let { remove(it.window.task) }
            view.translationX = params.width * if (window.right) 1f else -1f
            view.animate().translationX(0f).setDuration(260).setStartDelay(120).start()
        }.isSuccess
    }

    fun remove(task: Int) {
        val tab = tabs.find { it.window.task == task } ?: return
        tabs.remove(tab)
        detach(tab)
        onGone(task)
    }

    /** The window of a tab is there again, unless that is only because it has not gone yet. */
    fun opened(task: Int, now: Long) {
        if (tabs.any { it.window.task == task && now - it.since > CLOSING_MS }) remove(task)
    }

    fun clear() {
        main.removeCallbacks(checkFront)
        tabs.forEach(::detach)
        tabs.clear()
        context = null
    }

    /** Like Flyme only while the screen is upright. The app that is turned is a video or a game. */
    fun turned() {
        val ctx = context ?: return
        val upright = isUpright(ctx)
        for (tab in tabs) {
            tab.view.visibility = if (upright) View.VISIBLE else View.GONE
            if (upright) move(tab, tab.params.y)
        }
    }

    /** Nobody says so when the app is opened from the home screen, which needs a touch. */
    fun touched() {
        if (tabs.isEmpty()) return
        main.removeCallbacks(checkFront)
        main.postDelayed(checkFront, 900)
    }

    private val checkFront = Runnable {
        val manager = context?.getSystemService(ActivityManager::class.java) ?: return@Runnable
        @Suppress("DEPRECATION")
        val front = runCatching { manager.getRunningTasks(1).firstOrNull() }.getOrNull() ?: return@Runnable
        remove(front.taskId)
        // The app may have begun anew after its task was cleared away. The other one can also be of a mini program, which stays.
        val same = tabs.filter { it.window.pkg == front.topActivity?.packageName }.map { it.window.task }
        if (same.isEmpty()) return@Runnable
        @Suppress("DEPRECATION")
        val known = runCatching { manager.getRecentTasks(Int.MAX_VALUE, ActivityManager.RECENT_WITH_EXCLUDED).map { it.persistentId } }.getOrNull()
        if (!known.isNullOrEmpty()) same.filter { it !in known }.forEach(::remove)
    }

    private fun detach(tab: Tab) {
        tab.view.animate().cancel()
        runCatching { tab.view.context.getSystemService(WindowManager::class.java)?.removeViewImmediate(tab.view) }
    }

    private fun screen(ctx: Context) = ctx.getSystemService(WindowManager::class.java)!!.maximumWindowMetrics.bounds
    private fun isUpright(ctx: Context) = screen(ctx).let { it.height() >= it.width() }

    private fun place(ctx: Context, tab: Tab, y: Int, except: Tab? = null): Int? {
        val dp = ctx.resources.displayMetrics.density
        val others = tabs.filter { it !== tab && it !== except && it.window.right == tab.window.right }.map { it.params.y }
        return FlymeWindowMoves.freeSlot(y, tab.params.height, (GAP_DP * dp).roundToInt(), others, (TOP_DP * dp).roundToInt(),
            screen(ctx).height() - (BOTTOM_DP * dp).roundToInt())
    }

    private fun move(tab: Tab, y: Int) {
        val ctx = tab.view.context
        tab.params.y = place(ctx, tab, y) ?: return
        runCatching { ctx.getSystemService(WindowManager::class.java)?.updateViewLayout(tab.view, tab.params) }
    }

    /** Up and down moves the tab, towards the middle opens it like a tap, and holding it takes it away. */
    private inner class Drag(ctx: Context, private val tab: Tab) : View.OnTouchListener {
        private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
        private var x = 0f
        private var y = 0f
        private var from = 0
        private var moved = false
        private var isHeld = false
        private val hold = Runnable {
            isHeld = true
            tab.view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            remove(tab.window.task)
        }

        override fun onTouch(view: View, e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    x = e.rawX
                    y = e.rawY
                    from = tab.params.y
                    moved = false
                    isHeld = false
                    main.postDelayed(hold, ViewConfiguration.getLongPressTimeout().toLong())
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!moved && maxOf(abs(e.rawX - x), abs(e.rawY - y)) > slop) {
                        moved = true
                        main.removeCallbacks(hold)
                    }
                    if (moved && abs(e.rawY - y) > abs(e.rawX - x)) move(tab, from + (e.rawY - y).roundToInt())
                }
                MotionEvent.ACTION_UP -> {
                    main.removeCallbacks(hold)
                    val inwards = if (tab.window.right) x - e.rawX else e.rawX - x
                    if (!isHeld && (!moved || inwards > 2 * slop && inwards > abs(e.rawY - y))) view.performClick()
                }
                MotionEvent.ACTION_CANCEL -> main.removeCallbacks(hold)
            }
            return true
        }
    }

    private companion object {
        const val MAX = 4
        const val WIDTH_DP = 48f
        const val HEIGHT_DP = 52f
        const val GAP_DP = 8f
        const val TOP_DP = 72f
        const val BOTTOM_DP = 110f

        /** So long a window that is being closed may still be reported. */
        const val CLOSING_MS = 1500L
    }
}

/** Half a pill with the icon of the app. */
internal class EdgeTabView(context: Context, icon: Drawable, private val right: Boolean) : FrameLayout(context) {
    init {
        val dp = resources.displayMetrics.density
        paint(resources.configuration)
        val size = (32 * dp).roundToInt()
        addView(ImageView(context).apply { setImageDrawable(icon) }, LayoutParams(size, size, Gravity.CENTER_VERTICAL or if (right) Gravity.LEFT else Gravity.RIGHT).apply {
            val margin = (8 * dp).roundToInt()
            if (right) leftMargin = margin else rightMargin = margin
        })
    }

    /** It stays when the dark mode begins. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        paint(newConfig)
    }

    private fun paint(config: Configuration) {
        val dp = resources.displayMetrics.density
        val dark = config.isNightModeActive
        val round = 26 * dp
        background = GradientDrawable().apply {
            setColor(if (dark) 0xF2303036.toInt() else 0xF2FFFFFF.toInt())
            setStroke(dp.roundToInt().coerceAtLeast(1), if (dark) 0x33FFFFFF else 0x1F000000)
            cornerRadii = if (right) floatArrayOf(round, round, 0f, 0f, 0f, 0f, round, round) else floatArrayOf(0f, 0f, round, round, round, round, 0f, 0f)
        }
    }
}
