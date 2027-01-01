package com.eggfine.hypergo.hook.rules.gesture

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.LinearGradient
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.text.TextPaint
import android.text.TextUtils
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.PathInterpolator
import android.view.animation.LinearInterpolator
import com.eggfine.hypergo.hook.core.FlymeConfig
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** Shared by the system gesture and the touchable, non-launching settings preview. */
internal class FlymePalette(context: Context) : View(context) {
    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, 550, false)
    }
    private var grid: IndexGrid? = null
    private val rail = RectF()
    private val dst = RectF()
    private val iconClip = Path()
    private var config = FlymeConfig()
    private var apps = FlymeApps.EMPTY
    private var right = false
    private var corner = false
    private var alphabet = emptyList<String>()
    private var groups = emptyMap<String, List<PanelApp>>()
    private var group = 0
    private var scroll = 0f
    private var direction = 0
    private var scrolledAt = 0L
    private var lastX = -1f
    private var lastY = -1f
    private var points = emptyList<PanelPoint>()
    private var entries = emptyList<PanelApp>()
    private var more = false
    private var selected = -1
    private var selectedAt = 0L
    private var previous = -1
    private var sink = 0f
    private var lower: ValueAnimator? = null
    private var size = 0f
    private var show = 0f
    private var spin = 0f
    private var iconScale = 1f
    private var travel = 1f
    private var offset = 0f
    private var closing = false
    private val blurCurve = AccelerateDecelerateInterpolator()
    private val alphaCurve = PathInterpolator(.33f, 0f, .67f, 1f)
    private val rotateIn = PathInterpolator(.24f, .17f, .53f, .82f)
    private val scaleIn = PathInterpolator(.24f, .74f, .53f, .92f)
    private val travelIn = PathInterpolator(.24f, .55f, .53f, .8f)
    private val rotateRest = PathInterpolator(.19f, -7.6f, .48f, 1f)
    private val scaleRest = PathInterpolator(.19f, .31f, .48f, 1f)
    private val travelRest = PathInterpolator(.19f, 1.23f, .67f, 1f)
    private val rotateOut = PathInterpolator(.17f, 0f, .53f, -6.56f)
    private val scaleOut = PathInterpolator(.17f, 0f, .53f, .7f)
    private val travelOut = PathInterpolator(.33f, 0f, .53f, -.22f)
    private val collapse = PathInterpolator(.19f, -.06f, .32f, 1f)
    private val scaleEnd = PathInterpolator(.19f, 0f, .32f, 1f)
    private val travelEnd = PathInterpolator(.19f, .06f, .32f, 1f)
    private val selectIndex = PathInterpolator(.30f, 0f, .67f, 1f)
    private val selectCorner = PathInterpolator(.33f, 0f, .66f, 1f)
    private var appear: ValueAnimator? = null
    private var highlight = 0f
    private var pulse: ValueAnimator? = null
    private var startY = 0f
    private var held = false
    private val tint get() = config.accent or Color.BLACK
    private val fade = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
    var onPick: (PanelApp, Boolean, Int, Int) -> Unit = { _, _, _, _ -> }
    var onDismiss: () -> Unit = {}
    /** The dots after the last app of the corner. */
    var onMore: () -> Unit = {}
    /** Whether the wallpaper behind the index is bright. Null while there is an app behind it. */
    var brightWallpaper: Boolean? = null
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    var onIndexBlur: ((Float) -> Unit)? = null

    fun present(catalog: FlymeApps, settings: FlymeConfig, kind: FlymeEdge.Kind, fromRight: Boolean, y: Float) {
        apps = catalog
        config = settings
        right = fromRight
        corner = kind == FlymeEdge.Kind.CORNER
        groups = apps.groups(settings, right)
        alphabet = groups.keys.toList()
        startY = y
        group = 0
        scroll = 0f
        move(0)
        lastX = -1f
        lastY = -1f
        select(-1)
        updateLayout()
        animatePanel(false)
    }

    fun dismiss(done: Runnable) {
        select(-1)
        animatePanel(true, done)
    }

    private fun animatePanel(exit: Boolean, done: Runnable? = null) {
        appear?.cancel()
        closing = exit
        // The names fade faster than the blur behind them.
        val ms = if (corner) (if (exit) 200 else 380) else if (exit) 280 else 175
        appear = ValueAnimator.ofFloat(0f, ms.toFloat()).apply {
            duration = config.timing(ms)
            interpolator = LinearInterpolator()
            addUpdateListener {
                val time = it.animatedValue as Float
                if (!corner) {
                    show = alphaCurve.getInterpolation((time / 150f).coerceAtMost(1f)).let { a -> if (exit) 1f - a else a }
                    onIndexBlur?.invoke(blurCurve.getInterpolation(time / ms).let { a -> if (exit) 1f - a else a })
                    spin = 0f
                    iconScale = 1f
                    travel = 1f
                    offset = 0f
                } else if (!exit) {
                    val a = (time / 130f).coerceAtMost(1f)
                    val b = ((time - 130f) / 250f).coerceIn(0f, 1f)
                    show = alphaCurve.getInterpolation(a)
                    spin = -270f + 275f * rotateIn.getInterpolation(a) - 5f * rotateRest.getInterpolation(b)
                    iconScale = .8f + .25f * scaleIn.getInterpolation(a) - .05f * scaleRest.getInterpolation(b)
                    travel = travelIn.getInterpolation(a)
                    offset = (1f - travelRest.getInterpolation(b)) * 18f / dp
                } else {
                    val a = (time / 100f).coerceAtMost(1f)
                    val b = ((time - 100f) / 100f).coerceIn(0f, 1f)
                    show = 1f - alphaCurve.getInterpolation(b)
                    spin = 5f * rotateOut.getInterpolation(a) - 275f * collapse.getInterpolation(b)
                    iconScale = 1f + .05f * scaleOut.getInterpolation(a) - .25f * scaleEnd.getInterpolation(b)
                    travel = 1f - travelEnd.getInterpolation(b)
                    offset = 18f * travelOut.getInterpolation(a) / dp
                }
                alpha = show
                invalidate()
            }
            if (done != null) addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) = done.run()
            })
            start()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = updateLayout()

    private fun updateLayout() {
        if (width <= 0 || height <= 0) return
        val w = width / dp
        val h = height / dp
        size = if (corner) min(config.iconSize.toFloat(), min(w, h) / 5.65f)
            else min(config.indexIconSize.toFloat(), (w - 42f) / 5.6f)
        if (corner) {
            entries = apps.shelf(config, right)
            more = true
            points = cornerPoints(w, h, size, entries.size + 1, right,
                resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
            return
        }
        if (alphabet.isEmpty()) return
        // Every letter needs room for a line of icons beside it.
        val railHeight = min(h - 2 * IndexGrid.inset(size) + 16f, alphabet.size * (16f + 1f / dp) + 16f).coerceAtLeast(18f)
        val railTop = ((h - railHeight) / 2).coerceAtLeast(0f)
        rail.set(if (right) w - 28f else 0f, railTop, if (right) w else 28f, railTop + railHeight)
        if (startY > 0) group = groupAt(startY / dp)
        arrange()
    }

    /** Puts the apps next to their letter. */
    private fun arrange() {
        entries = groups.getValue(alphabet[group])
        more = false
        val next = IndexGrid(width / dp, height / dp, size, right, entries.size, letterY(group))
        grid = next
        points = List(entries.size, next::icon)
        scroll = scroll.coerceIn(0f, next.hidden)
        invalidate()
    }

    private fun groupAt(y: Float) = (((y - rail.top - 8f) / (rail.height() - 16f).coerceAtLeast(1f)) *
        alphabet.size).toInt().coerceIn(0, alphabet.lastIndex)
    private fun letterY(i: Int) = rail.top + 8f + (i + .5f) * (rail.height() - 16f) / alphabet.size

    private fun tick() {
        if (config.haptics) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    /** The list moves for as long as the finger stays above or below it. */
    private val scroller = object : Runnable {
        override fun run() {
            val g = grid ?: return
            if (direction == 0 || closing) return
            val now = SystemClock.uptimeMillis()
            scroll = (scroll + direction * g.row * (now - scrolledAt).coerceAtMost(50L) / 225f).coerceIn(0f, g.hidden)
            scrolledAt = now
            invalidate()
            postOnAnimation(this)
        }
    }

    private fun move(to: Int) {
        if (direction == to) return
        direction = to
        removeCallbacks(scroller)
        scrolledAt = SystemClock.uptimeMillis()
        if (to != 0 && (grid?.hidden ?: 0f) > 0f) postOnAnimation(scroller)
    }

    private val hold = Runnable {
        if (!corner && selected in entries.indices && config.holdForWindow) {
            held = true
            if (config.haptics) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            invalidate()
        }
    }

    private fun select(i: Int) {
        if (selected == i) return
        removeCallbacks(hold)
        if (!corner && selected >= 0) {
            previous = selected
            sink = highlight
            lower?.cancel()
            lower = ValueAnimator.ofFloat(highlight, 0f).apply {
                duration = config.timing(100)
                interpolator = selectIndex
                addUpdateListener { sink = it.animatedValue as Float; invalidate() }
                start()
            }
        }
        selected = i
        held = false
        selectedAt = SystemClock.uptimeMillis()
        pulse?.cancel()
        highlight = 0f
        if (i >= 0) {
            tick()
            if (!corner && config.holdForWindow) postDelayed(hold, ViewConfiguration.getLongPressTimeout().toLong())
            pulse = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = config.timing(if (corner) 130 else 100)
                interpolator = if (corner) selectCorner else selectIndex
                addUpdateListener { highlight = it.animatedValue as Float; invalidate() }
                start()
            }
        }
        invalidate()
    }

    /** The monitor forwards the original stroke. Subsequent taps arrive at the panel itself. */
    fun track(px: Float, py: Float, up: Boolean, opening: Boolean = false) {
        if (closing) return
        val x = px / dp
        val y = py / dp
        if (!corner && alphabet.isNotEmpty() && (if (right) x >= rail.left else x <= rail.right)) {
            select(-1)
            move(0)
            // A stroke that already leaves for the apps does not change the letter any more.
            val steep = lastX < 0f || abs(x - lastX) <= abs(y - lastY) * .577f
            if (steep) {
                val next = groupAt(y)
                if (group != next) {
                    group = next
                    scroll = 0f
                    arrange()
                    tick()
                }
                lastX = x
                lastY = y
            }
            if (up) { lastX = -1f; lastY = -1f }
            // An opening edge swipe ends here if it never entered an app. A separate
            // tap on a letter in the button-opened picker still lets the user browse.
            if (up && opening) onDismiss()
            return
        }
        val i = if (corner) {
            cornerSelection(width / dp, height / dp, x, y, right, points, size, ViewConfiguration.get(context).scaledTouchSlop / dp)
        } else {
            val g = grid ?: return
            move(if (up) 0 else g.way(y))
            g.at(x, y, scroll)
        }
        if (up) { lastX = -1f; lastY = -1f }
        select(i)
        if (!up) return
        val app = entries.getOrNull(i)
        if (app != null) {
            val pt = points[i]
            val small = corner || held || config.holdForWindow && SystemClock.uptimeMillis() - selectedAt >= ViewConfiguration.getLongPressTimeout()
            select(-1)
            onPick(app, small, (pt.x * dp).roundToInt(), ((pt.y + (grid?.takeIf { !corner }?.drift(scroll) ?: 0f)) * dp).roundToInt())
        } else if (more && i == entries.size) {
            select(-1)
            onMore()
        } else onDismiss()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) parent?.requestDisallowInterceptTouchEvent(true)
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL)
            parent?.requestDisallowInterceptTouchEvent(false)
        when {
            event.pointerCount != 1 || event.actionMasked == MotionEvent.ACTION_CANCEL -> onDismiss()
            event.actionMasked == MotionEvent.ACTION_DOWN || event.actionMasked == MotionEvent.ACTION_MOVE ->
                track(event.x, event.y, false)
            event.actionMasked == MotionEvent.ACTION_UP -> track(event.x, event.y, true)
        }
        return true
    }

    /** The names as far as there is room for them, and for how much room that was. */
    private val shortNames = HashMap<String, String>()
    private var nameRoom = 0f

    private fun shortened(name: String, room: Float): String {
        if (room != nameRoom) {
            nameRoom = room
            shortNames.clear()
        }
        return shortNames.getOrPut(name) { TextUtils.ellipsize(name, text, room, TextUtils.TruncateAt.END).toString() }
    }

    private fun label(c: Canvas, s: String, x: Float, y: Float, sp: Float, color: Int, space: Float = 0f) {
        text.textSize = sp
        text.color = color
        val value = if (space > 0) shortened(s, space) else s
        c.drawText(value, x, y - (text.ascent() + text.descent()) / 2f, text)
    }

    override fun onDraw(canvas: Canvas) {
        val save = canvas.save()
        canvas.scale(dp, dp)
        val dim = if (corner || readable()) config.dim else maxOf(config.dim, 45)
        if (dim > 0) canvas.drawColor((dim * 255 / 100 shl 24) or config.backdrop)
        if (corner) drawFan(canvas)
        else grid?.let { drawIndex(canvas, it, IndexInk.isBlack(brightWallpaper == true, dim, config.backdrop)) }
        canvas.restoreToCount(save)
    }

    /** Nobody knows the colours of an app, and without a blur a wallpaper has too many details for white names. */
    private fun readable(): Boolean {
        val bright = brightWallpaper ?: return false
        return onIndexBlur != null || IndexInk.isBlack(bright, config.dim, config.backdrop)
    }

    private fun drawFan(canvas: Canvas) {
        val h = height / dp
        val origin = if (right) width / dp else 0f
        val r = size / 2f * iconScale
        for (i in points.indices) {
            val pt = points[i]
            val cx = origin + ((pt.x - origin) + if (right) -offset else offset) * travel
            val cy = h + (pt.y - h) * travel
            if (i == selected) {
                paint.color = Color.argb(64, 255, 255, 255)
                canvas.drawCircle(cx, cy, r + 3.25f * highlight, paint)
            }
            val item = entries.getOrNull(i)
            if (item == null) {
                paint.color = tint
                canvas.drawCircle(cx, cy, r, paint)
                paint.color = Color.WHITE
                for (j in -1..1) canvas.drawCircle(cx + j * r * .36f, cy, r * .12f, paint)
            } else {
                paint.color = Color.WHITE
                dst.set(cx - r, cy - r, cx + r, cy + r)
                val before = canvas.save()
                canvas.rotate(spin, cx, cy)
                iconClip.rewind()
                val curve = r * config.roundness / 100f
                iconClip.addRoundRect(dst, curve, curve, Path.Direction.CW)
                canvas.clipPath(iconClip)
                canvas.drawBitmap(item.icon, null, dst, paint)
                canvas.restoreToCount(before)
            }
        }
    }

    private fun drawIndex(canvas: Canvas, g: IndexGrid, black: Boolean) {
        val w = width / dp
        val ink = if (black) Color.BLACK else Color.WHITE
        val faint = ink and 0xFFFFFF or (120 shl 24)
        // ASLetterBarView: the chosen letter stands out in white, and steps back from black ones.
        for (i in alphabet.indices) label(canvas, alphabet[i], if (right) w - 10f else 10f, letterY(i),
            min(12f, (rail.height() - 16f) / alphabet.size), if ((i == group) == black) faint else ink)
        g.letter?.let {
            paint.color = 0x7f000000
            canvas.drawCircle(it.x, it.y, 25f, paint)
            label(canvas, alphabet[group], it.x, it.y, 32f, Color.WHITE)
        }
        val drift = g.drift(scroll)
        val faded = g.hidden > 0f
        val before = if (faded) canvas.saveLayer(0f, g.listTop, w, g.listBottom, null) else canvas.save()
        canvas.clipRect(0f, g.listTop, w, g.listBottom)
        for (i in entries.indices) {
            val lift = 18f * when (i) { selected -> highlight; previous -> sink; else -> 0f }
            val pt = points[i]
            val cy = pt.y + drift - lift
            if (cy < g.listTop - g.row || cy > g.listBottom + g.row) continue
            val r = size / 2f * if (i == selected && held) 1.1f else 1f
            paint.color = Color.WHITE
            dst.set(pt.x - r, cy - r, pt.x + r, cy + r)
            canvas.drawBitmap(entries[i].icon, null, dst, paint)
            label(canvas, entries[i].label, pt.x, cy + g.name, 12f, ink, g.column - 6f)
        }
        if (faded) {
            if (if (g.up) scroll < g.hidden else scroll > 0f) edge(canvas, g.listTop, g.listTop + EDGE, w)
            if (if (g.up) scroll > 0f else scroll < g.hidden) edge(canvas, g.listBottom, g.listBottom - EDGE, w)
        }
        canvas.restoreToCount(before)
        if (faded) {
            val length = min(184f, g.listBottom - g.listTop - 18f)
            val part = if (g.up) 1f - scroll / g.hidden else scroll / g.hidden
            val y = g.listTop + 18f + (g.listBottom - g.listTop - 18f - length) * part
            val x = if (right) w - IndexGrid.SIDE - 4f else IndexGrid.SIDE
            paint.color = ink and 0xFFFFFF or (0x0d shl 24)
            canvas.drawRoundRect(x, y, x + 4f, y + length, 2f, 2f, paint)
        }
    }

    private val edges = HashMap<Pair<Float, Float>, Shader>(4)

    /** Names dissolve where the list goes on. */
    private fun edge(canvas: Canvas, from: Float, to: Float, w: Float) {
        fade.shader = edges.getOrPut(from to to) { LinearGradient(0f, from, 0f, to, Color.TRANSPARENT, Color.BLACK, Shader.TileMode.CLAMP) }
        canvas.drawRect(0f, min(from, to), w, maxOf(from, to), fade)
    }

    override fun onDetachedFromWindow() {
        onIndexBlur = null
        removeCallbacks(hold)
        removeCallbacks(scroller)
        pulse?.cancel()
        lower?.cancel()
        appear?.cancel()
        super.onDetachedFromWindow()
    }

    private companion object {
        const val EDGE = 12f
    }
}
