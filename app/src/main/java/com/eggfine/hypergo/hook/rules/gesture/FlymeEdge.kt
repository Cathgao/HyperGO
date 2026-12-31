package com.eggfine.hypergo.hook.rules.gesture

import com.eggfine.hypergo.hook.core.FlymeConfig
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.math.hypot
import kotlin.math.atan2

/** HyperOS can broadcast homekey when its launcher loses a touch to our monitor, as with the corner stroke. */
internal class CornerClaim {
    private var claimedAt: Long? = null

    fun mark(now: Long) { claimedAt = now }
    fun clear() { claimedAt = null }

    fun consumesClose(reason: String?, now: Long): Boolean {
        val start = claimedAt ?: return false
        clear()
        return reason == "homekey" && now - start in 0L..180L
    }
}

/** Coordinates are dp. Ignore straight swipes up, horizontal back swipes and the mBack strip. */
internal class FlymeEdge {
    enum class Kind { CORNER, INDEX }
    var right = false
        private set
    var pending: Kind? = null
        private set
    private var threshold = 50f
    private var x = 0f
    private var y = 0f

    fun begin(px: Float, py: Float, w: Float, h: Float, cfg: FlymeConfig, home: () -> Boolean): Boolean {
        right = px > w / 2
        val edge = if (right) w - px else px
        val bottom = h - py
        fun accepts(side: Int) = side == 0 || side == if (right) 2 else 1
        pending = when {
            edge < 0 || bottom < 0 || edge >= w / 2 - 60 || py < 42 -> null
            cfg.corners && accepts(cfg.cornerSide) && edge <= cfg.cornerSize && bottom <= cfg.cornerSize -> Kind.CORNER
            cfg.index && accepts(cfg.indexSide) && edge <= cfg.edgeWidth &&
                bottom > maxOf(48, cfg.cornerSize) && home() -> Kind.INDEX
            else -> null
        }
        threshold = cfg.cornerDistance.toFloat()
        x = px
        y = py
        return pending != null
    }

    fun move(px: Float, py: Float): Kind? {
        val kind = pending ?: return null
        val inward = (px - x) * if (right) -1 else 1
        val up = y - py
        val distance = hypot(inward, up)
        if (kind == Kind.CORNER && distance <= threshold) {
            if (distance >= 17 && (up < 0 || inward < 0 || min(up, inward) < .15f * distance)) cancel()
            return null
        }
        val activate = when (kind) {
            Kind.CORNER -> inward >= 9f && up >= 7f && min(inward, up) >= maxOf(inward, up) * .27f
            Kind.INDEX -> abs(up) >= 12f && abs(up) >= abs(inward) * 1.45f
        }
        if (activate || kind == Kind.CORNER || maxOf(abs(inward), abs(up)) > 21f) cancel()
        return kind.takeIf { activate }
    }

    fun cancel() { pending = null }
}

internal data class PanelPoint(val x: Float, val y: Float)

/**
 * ASAppGroupLayout of the Flyme launcher, in dp: a list of up to three lines whose five columns run away from the
 * letters, under the chosen letter in large. The icons of the first line stay level with the [level] of the letter
 * at the edge, so a finger only has to go sideways to reach them. Where the lines do not fit below, they go up.
 */
internal class IndexGrid(
    private val width: Float, height: Float, private val icon: Float, private val right: Boolean, private val apps: Int, level: Float
) {
    val column = min(icon + 16f, (width - SIDE - 4f) / 5f)
    val row = icon + 58f
    val lines = ((apps + 4) / 5).coerceAtLeast(1)
    /** Where the icons of the first line have their middle. */
    val first = min(height / 2f, inset(icon)).let { level.coerceIn(it, height - it) }
    private val above = ((first - inset(icon)) / row).toInt().coerceAtLeast(0)
    private val below = ((height - inset(icon) - first) / row).toInt().coerceAtLeast(0)
    val up = below < min(lines, 3) - 1 && above > below
    val shown = min(min(lines, 3), 1 + if (up) above else below)
    val listTop = first - icon / 2 - 38f - if (up) (shown - 1) * row else 0f
    val listBottom = listTop + shown * row
    /** How far the list can move. */
    val hidden = (lines - shown) * row
    /** Over the list, or under it where the screen ends. A low screen may have no place for it. */
    val letter: PanelPoint? = when {
        listTop >= HEAD -> listTop - 33f
        listBottom + HEAD <= height -> listBottom + 33f
        else -> null
    }?.let { PanelPoint(if (right) width - SIDE - 29f else SIDE + 29f, it) }

    private fun x(i: Int) = (SIDE + (i % 5 + .5f) * column).let { if (right) width - it else it }
    fun icon(i: Int) = PanelPoint(x(i), first + (if (up) -(i / 5) else i / 5) * row)
    /** The middle of the name below the middle of its icon. */
    val name = icon / 2 + 12f

    /** How far the list stands from its place when it has been scrolled that much. */
    fun drift(scroll: Float) = if (up) scroll else -scroll

    /** Which way to scroll for a finger at this height: 1 on, -1 back. */
    fun way(py: Float) = (if (py < listTop) -1 else if (py >= listBottom) 1 else 0) * if (up) -1 else 1

    fun at(px: Float, py: Float, scroll: Float): Int {
        val along = (if (right) width - px else px) - SIDE
        if (along < 0f || along >= 5 * column || py < listTop || py >= listBottom) return -1
        val line = ((if (up) listBottom - py else py - listTop) + scroll) / row
        val i = line.toInt() * 5 + (along / column).toInt()
        return if (i < apps) i else -1
    }

    companion object {
        const val SIDE = 32f
        const val HEAD = 58f

        /** How far the middle of an icon has to stay from the top and the bottom of the screen. */
        fun inset(icon: Float) = icon / 2 + 50f
    }
}

/** Icon centers in the curved corner shelf, starting at the vertical edge. */
internal fun cornerPoints(
    width: Float, height: Float, size: Float, count: Int, right: Boolean, landscape: Boolean = width > height
): List<PanelPoint> {
    // Flyme 12.7 GestureAppLauncher. Leave three degrees clear at each end on phones.
    val safe = if (landscape) 0.0 else 3.0
    val radius = min(if (landscape) 277f else 242f, min(width, height) - size * .62f).coerceAtLeast(0f)
    return List(count) { i ->
        val angle = if (landscape) 90.0 * (i + 1) / (count + 1) else safe + (90.0 - 2 * safe) * (i + .5) / count
        val radians = Math.toRadians(angle)
        val x = radius * sin(radians).toFloat()
        PanelPoint(if (right) width - x else x, height - radius * cos(radians).toFloat())
    }
}

internal fun cornerSelection(
    width: Float, height: Float, x: Float, y: Float, right: Boolean, points: List<PanelPoint>, size: Float, slop: Float
): Int {
    if (points.isEmpty()) return -1
    fun along(px: Float) = if (right) width - px else px
    val distance = hypot(along(x), height - y)
    val radius = hypot(along(points.first().x), height - points.first().y)
    val half = size / 2f + 3.25f
    if (distance < radius - half || distance > radius + half + slop) return -1
    val angle = atan2(along(x), height - y)
    val step = Math.PI.toFloat() / (4f * points.size)
    return points.indices.minByOrNull { abs(atan2(along(points[it].x), height - points[it].y) - angle) }
        ?.takeIf { abs(atan2(along(points[it].x), height - points[it].y) - angle) <= step } ?: -1
}

/** Unit step response of the 12.7 reachability spring. Time is normalized by the chosen duration. */
internal fun hoverFraction(t: Float): Float {
    if (t <= 0f) return 0f
    if (t >= 1f) return 1f
    val omega = sqrt(220.0)
    val damping = .9
    val wd = omega * sqrt(1 - damping * damping)
    val time = .6 * t
    return (1 - exp(-damping * omega * time) * (cos(wd * time) + damping * omega / wd * sin(wd * time))).toFloat()
}

internal fun hoverStart(x: Float, y: Float, width: Float, height: Float, bar: Float) =
    x >= 60f && x <= width - 60f && y >= height * (5f / 6f) && y < height - bar

internal fun hoverEnd(dx: Float, dy: Float, elapsed: Long, velocityY: Float, reachedBar: Boolean) =
    reachedBar && elapsed in 0..600L && velocityY > -.4f && dy > 0 && abs(dx) < dy * 1.732051f

