package com.eggfine.hypergo.ui.festive

import android.graphics.Canvas
import android.graphics.Path
import androidx.compose.runtime.Stable
import com.eggfine.hypergo.ui.light.TreeShape
import com.eggfine.hypergo.data.Festival
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val COLUMNS = 48
private val MOVING_ACTIONS = setOf(
    "reverse", "carry", "light", "leaf", "egg", "boat", "yuanxiao", "mooncake", "skate", "flag", "kite", "bug"
)

/** The upper edge of a card, on which snow gathers. In dp. */
internal class Ledge {
    var x = 0f
    var y = 0f
    var width = 0f
    var height = 0f

    /** How deep the snow is, from 0 to 1, column by column. */
    val snow = FloatArray(COLUMNS)

    val left: Float get() = x + 11f
    val right: Float get() = x + width - 11f
    val middle: Float get() = x + width / 2f
    val fill: Float get() = snow.average().toFloat()

    fun depthAt(part: Float): Float {
        val at = part.coerceIn(0f, 1f) * (COLUMNS - 1)
        val i = at.toInt()
        return mix(snow[i], snow[min(COLUMNS - 1, i + 1)], at - i)
    }

    fun columnX(i: Int): Float = mix(left, right, i / (COLUMNS - 1f))

    fun press(at: Float, reach: Float, most: Float) {
        for (i in 0 until COLUMNS) if (abs(columnX(i) - at) < reach) snow[i] = min(snow[i], most)
    }
}

/** What the festive tree on the home page looks like when it stands, and where its picture is in the page, in dp. */
internal class TreePlace(val tree: TreeShape, val left: Float, val top: Float, val unit: Float, private val isMirrored: Boolean) {
    private fun toX(x: Float) = left + (if (isMirrored) 1f - x else x) * unit
    private fun toY(y: Float) = top + y * unit

    val starX: Float = toX(tree.x(tree.starX, 0f))
    val starY: Float = toY(tree.y(tree.starX, 0f))
    val lamps: List<FloatArray> = buildList { tree.forEachLamp { _, x, y, _, _ -> add(floatArrayOf(toX(x), toY(y))) } }

    /** The ways down to the left and to the right. */
    val slopes: List<List<FloatArray>> = listOf(-1f, 1f)
        .map { side -> tree.slope(side).map { (x, y) -> floatArrayOf(toX(x), toY(y)) } }
        .sortedBy { it.last()[0] }

    fun contains(x: Float, y: Float): Boolean =
        x in slopes[0].last()[0] - 6f..slopes[1].last()[0] + 6f && y in starY - 16f..slopes[0].last()[1] + 14f
}

internal enum class Mood { WAIT, SKI, FALL, SLIDE, SWAP, WALK, SWEEP, BUILD, TOSS, BALLOON, SLEEP, DIZZY, WAVE, UNWRAP, REST, HELD }

internal enum class Outfit { SCARF, HAT, ANTLERS, SHADES }

/**
 * Capy the capybara, who lives on the cards of the home page: skis down the tree, sweeps the snow, builds snowmen and
 * plays with whoever touches the screen. Everything is in dp from the top of the page's content.
 */
@Stable
internal class CapyWorld(
    private val paint: SnowPaint,
    private val scenery: Scenery,
    private val art: FestivalArt?
) {
    private var activity = 0
    private var visits = 0
    private var performing = false
    var rtl = false
    var inGallery = false
    private class Puff(var x: Float, var y: Float, var speedX: Float, var speedY: Float, val radius: Float, var life: Float)
    private class Spark(var x: Float, var y: Float, var speedX: Float, var speedY: Float, val color: Int, val size: Float, var life: Float)
    private class Target(val x: Float, val y: Float, val lamp: Int = -1, val isStar: Boolean = false, val isGlass: Boolean = false)
    private class Ball(val x: Float, val y: Float, val speedX: Float, val speedY: Float, val flight: Float, val target: Target, val isBig: Boolean) {
        var time = 0f
    }

    private class Splat(val x: Float, val y: Float, val radius: Float, val seed: Float) {
        var time = 0f
    }

    private class Snowman(val on: Int, val x: Float) {
        var done = 0f
    }

    private class Gift(val x: Float) {
        var y = -30f
        var landed = 0f
    }

    private val random = Random(System.nanoTime())
    private val ledges = mutableListOf<Ledge>()
    private val puffs = mutableListOf<Puff>()
    private val sparks = mutableListOf<Spark>()
    private val balls = mutableListOf<Ball>()
    private val splats = mutableListOf<Splat>()
    private val path = Path()

    /** Of the page, and how far down the screen reaches at the moment. */
    var width = 0f
    var bottom = 0f
    var tree: TreePlace? = null

    /** Whether the page has a tree at all, which then has to stand before anything happens. */
    var expectsTree = false

    // ---- Capy ----
    var mood = Mood.WAIT
        private set
    private var moodTime = 0f
    var x = 0f
        private set
    var y = 0f
        private set
    private var speedX = 0f
    private var speedY = 0f
    private var facing = -1f
    private var tilt = 0f
    private var hop = 0f
    private var isFlip = false
    private var walked = 0f
    private var heap = 0f

    /** Index of the ledge below. */
    private var on = 0
    private var hasSkis = false
    private var outfit = Outfit.SCARF
    private var pause = 4f
    private var lastTask: Mood? = null
    private var way: List<FloatArray> = emptyList()
    private var startSpeed = 0f
    private var goal = 0f
    private var afterWalk = Mood.REST
    private var shots = 0
    private var isBigShot = false
    private var aim: () -> Target = { Target(0f, 0f) }
    private var target: Target? = null
    private var hasThrown = false
    private val from = FloatArray(2)
    private val to = FloatArray(2)

    private var snowman: Snowman? = null
    private var gift: Gift? = null
    private var nextGift = 22f
    private var time = 0f
    private var taps = listOf<Float>()
    private var reaction = 0
    private var notice = 0f

    /** Whether something moves fast, so that every frame counts. */
    val isLively: Boolean
        get() = mood in LIVELY || hop > 0f || balls.isNotEmpty() || sparks.isNotEmpty() || puffs.isNotEmpty()

    private val isAway: Boolean get() = mood in AWAY
    private val ledge: Ledge? get() = ledges.getOrNull(on) ?: ledges.firstOrNull()

    // ---- The page ----

    fun add(ledge: Ledge) {
        // Snow kept falling while the page was closed.
        ledge.snow.fill((time / 20f).coerceAtMost(0.7f))
        ledges += ledge
    }

    fun remove(ledge: Ledge) {
        ledges -= ledge
    }

    fun place(ledge: Ledge, x: Float, y: Float, width: Float, height: Float) {
        val isMoved = ledge.y != y
        ledge.x = x
        ledge.y = y
        ledge.width = width
        ledge.height = height
        if (isMoved) ledges.sortBy { it.y }
    }

    fun ledgeAt(x: Float, y: Float): Ledge? = ledges.firstOrNull { x in it.x..it.x + it.width && y in it.y..it.y + it.height }

    // ---- Touch ----

    fun isOnCapy(x: Float, y: Float): Boolean = mood != Mood.WAIT && abs(x - this.x) < 25f && y - this.y in -48f..8f

    fun isOnGift(x: Float, y: Float): Boolean = gift?.let { abs(x - it.x) < 24f && y - it.y in -62f..8f } == true

    fun grab() {
        hasSkis = false
        hop = 0f
        go(Mood.HELD)
    }

    fun drag(toX: Float, toY: Float, speed: Float) {
        if (mood != Mood.HELD) return
        x = toX
        y = toY
        tilt = (-speed * facing / 900f).coerceIn(-0.7f, 0.7f)
    }

    fun letGo(speedX: Float, speedY: Float) {
        if (mood != Mood.HELD) return
        fall(speedX.coerceIn(-700f, 700f), speedY.coerceIn(-900f, 500f))
        if (abs(this.speedX) > 40f) facing = sign(this.speedX)
    }

    /** It takes a moment until Capy notices. */
    fun tap() {
        if (mood != Mood.HELD) notice = if (art != null) .07f else .38f
    }

    private fun react() {
        if (art?.day == Festival.DEVELOPER_BIRTHDAY && !isAway) {
            rest(2.8f, hops = true)
            return
        }
        taps = taps.filter { time - it < 2.2f } + time
        when {
            isAway -> Unit
            taps.size >= 5 -> {
                taps = emptyList()
                go(Mood.DIZZY)
            }
            mood == Mood.SLEEP -> rest(2f, hops = true)
            else -> when (reaction++ % (if (art == null) 4 else 3)) {
                0 -> hop()
                1 -> wave()
                2 -> hop(flips = true)
                else -> toss(1, isBig = true) { Target(width / 2f, bottom - VISIBLE_MIDDLE, isGlass = true) }
            }
        }
    }

    /** Throws a snowball at a free spot. */
    fun aimAt(x: Float, y: Float) {
        if (isAway) return
        if (art == null) toss(1) { Target(x, y, isGlass = true) }
        else {
            facing = if (this.x > x) -1f else 1f
            hop()
        }
    }

    /** The snow falls off a card that is pressed. */
    fun shake(ledge: Ledge) {
        if (ledge.fill > 0.05f) puff(ledge.middle, ledge.y - 3f, (ledge.width / 7f).toInt(), ledge.width * 0.85f)
        ledge.snow.fill(0f)
        val index = ledges.indexOf(ledge)
        if (snowman?.on == index) topple()
        if (on == index && !isAway) {
            heap = 0f
            hop = 1f
        }
    }

    /** Snow comes down from the tree. */
    fun shakeTree() {
        tree?.lamps?.forEach { (x, y) -> puff(x, y - 4f, 3, 22f) }
    }

    fun unwrap() {
        val opened = gift ?: return
        repeat(46) {
            sparks += Spark(opened.x, opened.y - 8f, between(-120f, 120f), between(-260f, -60f), CONFETTI.random(random), between(2f, 4.5f), 1.5f)
        }
        gift = null
        nextGift = time + 45f
        outfit = Outfit.entries[(outfit.ordinal + 1) % Outfit.entries.size]
        if (!isAway) wave().also { hop = 1f }
    }

    /** The picture for phones that show no motion. */
    fun settle() {
        ledges.forEach { it.snow.fill(1f) }
        listOf(puffs, sparks, balls, splats).forEach { it.clear() }
        val home = ledges.firstOrNull() ?: return
        rest(Float.MAX_VALUE)
        moodTime = 3f
        on = 0
        x = if (rtl) home.left + 36f else home.right - 36f
        y = home.y + 1f
        facing = -1f
        hasSkis = false
        hop = 0f
        tilt = 0f
        gift = null
    }

    // ---- What Capy does ----

    private fun go(next: Mood) {
        if (mood == Mood.SWEEP && next != Mood.SWEEP && heap > 0.03f) puff(x + facing * 34f, y - 6f, 12, 18f)
        if (next != Mood.SWEEP) heap = 0f
        if (next != Mood.TOSS) target = null
        performing = false
        mood = next
        moodTime = 0f
    }

    private fun rest(seconds: Float, hops: Boolean = false) {
        go(Mood.REST)
        pause = seconds
        tilt = 0f
        if (hops) hop()
    }

    private fun hop(flips: Boolean = false) {
        hop = 1f
        isFlip = flips
    }

    private fun wave() = go(Mood.WAVE)

    private fun fall(speedX: Float, speedY: Float) {
        go(Mood.FALL)
        this.speedX = speedX
        this.speedY = speedY
    }

    private fun ski(way: List<FloatArray>, speed: Float) {
        go(Mood.SKI)
        this.way = way
        startSpeed = speed
        facing = if (way.last()[0] < way.first()[0]) -1f else 1f
        hasSkis = true
        target = null
    }

    private fun toss(count: Int, isBig: Boolean = false, aim: () -> Target) {
        go(Mood.TOSS)
        shots = count
        isBigShot = isBig
        this.aim = aim
        target = null
    }

    private fun fly(toX: Float, toY: Float) {
        go(Mood.BALLOON)
        hasSkis = false
        from[0] = x
        from[1] = y
        to[0] = toX
        to[1] = toY
    }

    private fun walkTo(x: Float, next: Mood) {
        val below = ledge ?: return
        goal = x.coerceIn(below.left + 14f, below.right - 14f)
        if (abs(goal - this.x) < 6f) return arrive(next)
        go(Mood.WALK)
        facing = sign(goal - this.x)
        afterWalk = next
    }

    private fun arrive(next: Mood) {
        val below = ledge ?: return
        if (art != null && performing) activity = (activity + 1) % art.moves.size
        when (next) {
            Mood.SWEEP -> facing = if (x < below.middle) 1f else -1f
            Mood.BUILD -> facing = 1f
            else -> Unit
        }
        go(next)
    }

    private fun sweep() {
        val below = ledge ?: return
        walkTo(if (x < below.middle) below.left else below.right, Mood.SWEEP)
    }

    /** Picks something to do, but not the same twice. */
    private fun think() {
        val below = ledge ?: return
        val present = gift
        if (present != null && present.landed > 6f && on == 0) return walkTo(present.x + if (x < present.x) -24f else 24f, Mood.UNWRAP)
        if (art != null) {
            if (performing) {
                activity = (activity + 1) % art.moves.size
                return rest(between(.68f, 1.45f))
            }
            // Vary the pace and destination. Keep the space above a section heading free.
            val moving = art.moves[activity] in MOVING_ACTIONS
            val wantsWalk = moving || visits % 2 == 1
            visits++
            when {
                visits % 9 == 0 -> go(Mood.SLEEP)
                visits % 5 == 0 && !moving -> wave()
                wantsWalk && below.width >= 110f -> {
                    val band = if (inGallery) .19f else .46f
                    val left = if (rtl) below.left + 40f else below.x + below.width * band
                    val right = if (rtl) below.x + below.width * (1f - band) else below.right - 40f
                    val dest = if (x < (left + right) / 2f) right else left
                    walkTo(dest, Mood.REST)
                    pause = between(.45f, .9f)
                    performing = moving
                }
                else -> {
                    rest(2.95f)
                    performing = true
                }
            }
            return
        }
        val ideas = mutableListOf(Mood.TOSS, Mood.TOSS, Mood.BALLOON, Mood.SLEEP, Mood.WAVE)
        if (present == null) {
            if (below.fill > 0.4f) repeat(3) { ideas += Mood.SWEEP }
            if (snowman == null && below.width > 220f && below.fill > 0.2f) repeat(3) { ideas += Mood.BUILD }
        }
        val idea = ideas.filter { it != lastTask }.random(random)
        lastTask = idea
        when (idea) {
            Mood.SWEEP -> sweep()
            Mood.BUILD -> walkTo(between(below.left + 40f, below.right - 70f), Mood.BUILD)
            Mood.BALLOON -> tree.let { if (it != null) fly(it.slopes[0].first()[0], it.slopes[0].first()[1]) else fly(width * 0.3f, 40f) }
            Mood.TOSS -> {
                val lamps = tree?.lamps
                if (lamps == null) {
                    toss(2) { Target(between(40f, width - 40f), between(70f, below.y - 40f), isGlass = true) }
                } else {
                    toss(3) {
                        val lamp = random.nextInt(lamps.size)
                        if (shots == 1) Target(tree?.starX ?: 0f, tree?.starY ?: 0f, isStar = true) else Target(lamps[lamp][0], lamps[lamp][1], lamp)
                    }
                }
            }
            Mood.WAVE -> wave()
            else -> go(idea)
        }
    }

    private fun topple() {
        val fallen = snowman ?: return
        ledges.getOrNull(fallen.on)?.let { puff(fallen.x, it.y - 12f, 26, 20f) }
        snowman = null
    }

    private fun land(index: Int) {
        val below = ledges[index]
        val impact = speedY
        on = index
        y = below.y + 1f
        tilt = 0f
        puff(x, y - 3f, if (art != null) 5 else (6 + impact / 45f).toInt(), 30f)
        below.press(x, 18f, 0.3f)
        snowman?.let { if (it.on == index && abs(it.x - x) < 24f) topple() }
        when {
            hasSkis -> {
                val speed = speedX
                go(Mood.SLIDE)
                speedX = abs(speed) * 0.8f + 45f
                if (speed != 0f) facing = sign(speed)
            }
            impact > 760f -> go(Mood.DIZZY)
            art != null -> {
                rest(if (visits == 0) .34f else between(.6f, 1.6f))
                facing = if (x > below.middle) -1f else 1f
            }
            else -> rest(between(2.5f, 4f))
        }
    }

    // ---- Time ----

    fun advance(seconds: Float) {
        time += seconds
        for (below in ledges) for (i in below.snow.indices) below.snow[i] = min(1f, below.snow[i] + seconds / (if (art == null) 17f else 4f))
        advanceParticles(seconds)
        if (ledges.isEmpty() || width <= 0f) return
        if (mood == Mood.WAIT) {
            val stands = tree
            when {
                expectsTree && (stands == null || scenery.age < 1.9f) -> return
                stands != null -> {
                    on = 0
                    x = stands.slopes[0].first()[0]
                    y = stands.slopes[0].first()[1]
                    ski(stands.slopes[0], 26f)
                }
                art != null && time > .65f -> {
                    val first = ledges[0]
                    on = 0
                    val start = if (inGallery) .70f else .74f
                    x = first.x + first.width * (if (rtl) 1f - start else start)
                    facing = if (rtl) 1f else -1f
                    y = first.y - 38f
                    fall(15f * facing, -82f)
                }
                time > 1f -> {
                    on = 0
                    x = width * 0.32f
                    y = -20f
                    fall(30f, 0f)
                }
                else -> return
            }
            nextGift = time + 20f
        }
        moodTime += seconds
        if (notice > 0f) {
            notice -= seconds
            if (notice <= 0f && mood != Mood.HELD) react()
        }
        hop = max(0f, hop - seconds / 0.5f)
        if (hop == 0f) isFlip = false
        if (on >= ledges.size) on = 0
        if (snowman?.let { it.on >= ledges.size } == true) snowman = null
        act(seconds)
        if (!inGallery && gift == null && time > nextGift) ledges.first().let { gift = Gift(between(it.left + 40f, it.right - 40f)) }
        gift?.let { present ->
            val ground = ledges.first().y + 1f
            if (present.y < ground) {
                present.y = min(ground, present.y + 58f * seconds)
            } else {
                if (present.landed == 0f) puff(present.x, ground - 3f, 8, 18f)
                present.y = ground
                present.landed += seconds
            }
        }
    }

    private fun act(seconds: Float) {
        val below = ledges[on]
        if (!isAway || mood == Mood.SLIDE || mood == Mood.SWAP) {
            y = below.y + 1f
            x = x.coerceIn(below.x + 4f, below.x + below.width - 4f)
        }
        when (mood) {
            Mood.SKI -> {
                var gone = startSpeed * moodTime + 95f * moodTime * moodTime
                val speed = startSpeed + 190f * moodTime
                tilt = PI.toFloat() / 4f
                val isDown = way.zipWithNext().none { (a, b) ->
                    val length = hypot(b[0] - a[0], b[1] - a[1])
                    val isHere = gone < length
                    if (isHere) {
                        x = mix(a[0], b[0], gone / length)
                        y = mix(a[1], b[1], gone / length)
                    } else {
                        gone -= length
                    }
                    isHere
                }
                if (moodTime > 0.2f && random.nextFloat() < seconds * 28f) puff(x - facing * 8f, y - 2f, 1, 4f)
                if (isDown) fall(facing * speed * 0.72f, speed * 0.7f - 330f)
            }

            Mood.FALL -> fallOn(seconds)

            Mood.SLIDE -> {
                tilt = -0.12f * max(0f, 1f - moodTime * 3f)
                speedX *= exp(-1.5f * seconds)
                x += facing * speedX * seconds
                below.press(x, 7f, 0.45f)
                if (random.nextFloat() < seconds * speedX * 0.16f) puff(x - facing * 12f, y - 3f, 1, 6f)
                snowman?.let { if (it.on == on && abs(it.x - x) < 20f) topple() }
                if (speedX < 24f || x < below.left + 12f || x > below.right - 12f) {
                    x = x.coerceIn(below.left, below.right)
                    go(Mood.SWAP)
                    hop = 1f
                }
            }

            Mood.SWAP -> {
                if (moodTime > 0.28f) hasSkis = false
                if (moodTime > 0.55f) sweep()
            }

            Mood.WALK -> {
                val stride = if (art == null) 48f else {
                    val near = min(moodTime / .24f, abs(goal - x) / 12f).coerceIn(0f, 1f)
                    val speed = when (art.moves[activity]) {
                        "boat", "skate" -> 58f
                        "leaf", "light", "reverse" -> 30f
                        else -> 39f
                    }
                    speed * (.58f + .42f * near)
                }
                walked += stride * seconds
                x += facing * stride * seconds
                if ((goal - x) * facing <= 0f) {
                    x = goal
                    arrive(afterWalk)
                }
            }

            Mood.SWEEP -> sweepOn(below, seconds)

            Mood.BUILD -> {
                val built = snowman ?: Snowman(on, x + 27f).also { snowman = it }
                built.done = min(4f, built.done + seconds / 0.95f)
                below.press(built.x, 34f, 0.35f)
                if (random.nextFloat() < seconds * 7f) puff(built.x + between(-8f, 8f), y - built.done * 8f, 1, 4f)
                if (built.done >= 4f) rest(between(3f, 6f), hops = true)
            }

            Mood.TOSS -> {
                val aimed = target ?: aim().also {
                    target = it
                    if (abs(it.x - x) > 8f) facing = sign(it.x - x)
                    moodTime = 0f
                    hasThrown = false
                }
                if (moodTime > 0.38f && !hasThrown) {
                    hasThrown = true
                    throwAt(aimed)
                }
                if (moodTime > 0.85f) {
                    target = null
                    if (--shots < 1) rest(between(2f, 5f))
                }
            }

            Mood.BALLOON -> {
                val flight = (hypot(to[0] - from[0], to[1] - from[1]) / 75f).coerceIn(2f, 6f)
                val part = ((moodTime - 0.7f) / flight).coerceIn(0f, 1f)
                val way = part * part * (3f - 2f * part)
                x = mix(from[0], to[0], way) + sin(moodTime * 1.9f) * 9f * sin(PI.toFloat() * part)
                y = mix(from[1], to[1], way)
                tilt = 0.13f * sin(moodTime * 1.9f)
                if (part >= 1f) {
                    repeat(12) { sparks += Spark(x, y - 58f, between(-90f, 90f), between(-90f, 60f), BALLOON, between(2f, 4f), 0.7f) }
                    tilt = 0f
                    val slope = tree?.slopes?.get(0)
                    if (slope != null && hypot(slope.first()[0] - x, slope.first()[1] - y) < 12f) ski(slope, 26f) else fall(0f, 0f)
                }
            }

            Mood.SLEEP -> if (moodTime > 13f) rest(2f, hops = true)
            Mood.DIZZY -> if (moodTime > 2.4f) rest(2f)
            Mood.WAVE -> if (moodTime > 1.9f) rest(between(2f, 5f))
            Mood.UNWRAP -> if (gift == null) rest(2f) else if (moodTime > 0.4f) unwrap()
            Mood.REST -> if (moodTime > pause) think()
            Mood.HELD, Mood.WAIT -> Unit
        }
    }

    private fun fallOn(seconds: Float) {
        val oldX = x
        val oldY = y
        speedY += GRAVITY * seconds
        x += speedX * seconds
        y += speedY * seconds
        if (x < 16f || x > width - 16f) {
            x = x.coerceIn(16f, width - 16f)
            speedX *= -0.55f
            if (speedX != 0f) facing = sign(speedX)
        }
        tilt = if (hasSkis) mix(PI.toFloat() / 4f, -0.12f, (moodTime * 2f).coerceAtMost(1f)) else tilt + speedX * facing * seconds * 0.02f
        if (speedY <= 0f) return
        // Whoever falls onto the tree skis down on that side.
        if (!hasSkis) for (slope in tree?.slopes.orEmpty()) for (i in 0 until slope.lastIndex) {
            val (aX, aY) = slope[i]
            val (bX, bY) = slope[i + 1]
            if ((x - aX) * (x - bX) > 0f || aX == bX) continue
            val edge = mix(aY, bY, (x - aX) / (bX - aX))
            if (oldY <= edge + 4f && y >= edge) {
                puff(x, edge, 10, 18f)
                return ski(listOf(floatArrayOf(x, edge)) + slope.drop(i + 1), 60f)
            }
        }
        ledges.forEachIndexed { i, below ->
            if (oldY <= below.y + 2f && y >= below.y + 1f && x > below.x + 4f && x < below.x + below.width - 4f) return land(i)
        }
        if (y > bottom + 60f) {
            // Comes back from below the screen on a balloon.
            x = oldX.coerceIn(40f, width - 40f)
            on = 0
            fly(ledges[0].middle, ledges[0].y - 34f)
        }
    }

    private fun sweepOn(below: Ledge, seconds: Float) {
        val speed = 22f * (1f + 0.75f * sin(moodTime * 5.2f))
        walked += speed * seconds
        x += facing * speed * seconds
        val broom = x + facing * 27f
        for (i in 0 until COLUMNS) {
            val ahead = (broom - below.columnX(i)) * facing
            if (ahead < 0f || ahead > (below.right - below.left) * 0.12f) continue
            val swept = max(0f, below.snow[i] - 0.07f)
            below.snow[i] -= swept
            heap += swept / COLUMNS
        }
        snowman?.let {
            if (it.on == on && abs(it.x - broom) < 14f) {
                topple()
                heap += 0.25f
            }
        }
        val isOver = if (facing > 0f) broom > below.right + 3f else broom < below.left - 3f
        if (!isOver) return
        val edge = if (facing > 0f) below.right + 9f else below.left - 9f
        repeat((12 + heap * 26f).toInt()) {
            puffs += Puff(edge + between(-5f, 7f) * facing, y - 4f - random.nextFloat() * 12f, facing * between(8f, 42f), between(-50f, -20f), between(2f, 6.5f), 1.25f)
        }
        heap = 0f
        rest(between(3f, 6f), hops = true)
    }

    private fun throwAt(aimed: Target) {
        val startX = x + facing * 12f
        val startY = y - 24f
        val flight = 0.42f + hypot(aimed.x - startX, aimed.y - startY) / 800f
        balls += Ball(startX, startY, (aimed.x - startX) / flight, (aimed.y - startY) / flight - DROP * flight, flight, aimed, isBigShot)
    }

    private fun puff(x: Float, y: Float, count: Int, spread: Float) = repeat(count) {
        puffs += Puff(
            x + (random.nextFloat() - 0.5f) * spread, y, between(-23f, 23f), between(-46f, -10f), between(2f, 6f), 1f
        )
    }

    private fun advanceParticles(seconds: Float) {
        for (puff in puffs) {
            puff.speedY += 150f * seconds
            puff.x += puff.speedX * seconds
            puff.y += puff.speedY * seconds
            puff.life -= seconds * 0.9f
        }
        puffs.removeAll { it.life <= 0f }
        for (spark in sparks) {
            spark.speedY += 420f * seconds
            spark.speedX *= 1f - 1.2f * seconds
            spark.x += spark.speedX * seconds
            spark.y += spark.speedY * seconds
            spark.life -= seconds
        }
        sparks.removeAll { it.life <= 0f }
        for (splat in splats) splat.time += seconds
        splats.removeAll { it.time > SPLAT_SECONDS }
        val hits = balls.onEach { it.time += seconds }.filter { it.time >= it.flight }
        balls.removeAll(hits)
        for (ball in hits) {
            val aimed = ball.target
            puff(aimed.x, aimed.y, if (ball.isBig) 4 else 9, 14f)
            when {
                aimed.isGlass -> splats += Splat(aimed.x, aimed.y, if (ball.isBig) 34f else 17f, random.nextFloat() * 9f)
                aimed.isStar -> scenery.shine()
                else -> scenery.flash(aimed.lamp)
            }
        }
    }

    private fun between(low: Float, high: Float): Float = if (high <= low) low else low + random.nextFloat() * (high - low)

    // ---- Drawing ----

    fun draw(canvas: Canvas, isDark: Boolean) {
        for (below in ledges) {
            if (art != null) art.border(canvas, below, isDark) else drawSnow(canvas, below, isDark)
        }
        snowman?.let { drawSnowman(canvas, it, isDark) }
        gift?.let { drawGift(canvas, it, isDark) }
        if (heap > 0.01f) {
            val wide = 9f + 34f * sqrt(heap)
            val high = 5f + 17f * sqrt(heap)
            val at = x + facing * (29f + wide * 0.36f)
            path.rewind()
            path.moveTo(at - wide / 2f, y)
            path.cubicTo(at - wide / 2f, y - high * 1.3f, at + wide / 2f, y - high * 1.3f, at + wide / 2f, y)
            path.close()
            paint.snow(canvas, path, y - high, y + 1f, isDark)
        }
        if (mood != Mood.WAIT && ledges.isNotEmpty()) {
            if (art == null) drawCapy(canvas, isDark) else drawGuest(canvas, art)
        }
        for (ball in balls) {
            val part = ball.time / ball.flight
            val radius = 3.6f + if (ball.isBig) 16f * part * part else 0f
            drawBall(canvas, ball.x + ball.speedX * ball.time, ball.y + ball.speedY * ball.time + DROP * ball.time * ball.time, radius, isDark)
        }
        for (splat in splats) drawSplat(canvas, splat, isDark)
        for (puff in puffs) {
            val alpha = puff.life * if (art == null) 1.6f else .74f
            if (art != null) art.particle(canvas, puff.x.toInt().coerceAtLeast(0), puff.x, puff.y, puff.radius, alpha, isDark)
            else if (isDark) paint.grain(canvas, puff.x, puff.y, puff.radius, alpha) else paint.flake(canvas, puff.x, puff.y, puff.radius, alpha, false)
        }
        for (spark in sparks) {
            val color = spark.color and 0xFFFFFF or ((spark.life * 2f).coerceIn(0f, 1f) * 255).toInt().shl(24)
            paint.box(canvas, spark.x, spark.y, spark.size, spark.size * (0.5f + 0.5f * abs(sin(spark.life * 9f))), color)
        }
    }

    /** The animation is relative to the feet. Gravity, throwing, landing and card bounds stay live. */
    private fun drawGuest(canvas: Canvas, art: FestivalArt) {
        val walking = mood == Mood.WALK
        val reverse = art.day == Festival.APRIL_FOOLS
        val move = art.moves[activity]
        val travelling = move in MOVING_ACTIONS
        val playing = performing && (walking == travelling) && moodTime < 3f
        val reverseWalk = reverse && walking
        val direction = when {
            playing && (move == "board" || move == "code") -> 1f
            reverseWalk -> -facing
            playing && !walking -> if (x > (ledge?.middle ?: width / 2)) -1f else 1f
            else -> facing
        }
        val bob = if (walking) .75f * abs(sin(walked * .39f)) else 0f
        val breathe = if (mood == Mood.REST && !playing) .017f * sin(time * 2.4f) else 0f
        val land = if (mood == Mood.REST && moodTime < .23f) .08f * sin(moodTime * PI.toFloat() / .23f) else 0f
        canvas.save()
        canvas.translate(x, y - bob - 17f * sin(hop * PI.toFloat()))
        canvas.scale(direction * (1f + land), 1f + breathe - land)
        val angle = when (mood) {
            Mood.WAVE -> 9f * sin(moodTime * 8f)
            Mood.DIZZY -> 5f * sin(moodTime * 7f)
            else -> tilt * 57.29578f
        }
        canvas.rotate(angle + if (isFlip) (1f - hop) * 360f else 0f, 0f, -15f)
        art.companion(canvas, mood, moodTime, walked, if (playing) activity else null)
        canvas.restore()
    }

    private fun drawBall(canvas: Canvas, x: Float, y: Float, radius: Float, isDark: Boolean) {
        if (radius <= 0f) return
        path.rewind()
        path.addCircle(x, y, radius, Path.Direction.CW)
        paint.snow(canvas, path, y - radius, y + radius, isDark)
    }

    private fun drawSnow(canvas: Canvas, below: Ledge, isDark: Boolean) {
        if (below.width < 40f || below.snow.max() < 0.02f) return
        val steps = (below.width / 3f).toInt()
        val waves = below.width / 9f
        val seed = below.x + below.y % 97f
        fun tapered(part: Float, slope: Float) = (min(part, 1f - part) * slope).coerceIn(0f, 1f)
        // Follows the round corners of the card.
        fun edge(part: Float): Float {
            val near = min(part, 1f - part) * (below.right - below.left)
            return below.y + if (near < 9f) (9f - near).pow(2) / 22f else 0f
        }
        path.rewind()
        for (i in 0..steps) {
            val part = i / steps.toFloat()
            val high = 10f * sqrt(below.depthAt(part)) * (0.72f + 0.28f * sin(part * waves * 0.55f + seed) * sin(part * 7f + seed * 0.3f)) *
                tapered(part, 7f).pow(0.55f)
            val x = mix(below.left, below.right, part)
            if (i == 0) path.moveTo(x, edge(part) - high) else path.lineTo(x, edge(part) - high)
        }
        for (i in steps downTo 0) {
            val part = i / steps.toFloat()
            val low = (1.4f + 2.6f * (0.5f + 0.5f * sin(part * waves * 1.15f + seed * 2f))) * sqrt(below.depthAt(part)) * tapered(part, 9f).pow(0.6f)
            path.lineTo(mix(below.left, below.right, part), edge(part) + low)
        }
        path.close()
        paint.snow(canvas, path, below.y - 10f, below.y + 4f, isDark)
    }

    private fun drawSnowman(canvas: Canvas, man: Snowman, isDark: Boolean) {
        val ground = (ledges.getOrNull(man.on) ?: return).y + 2f
        val done = man.done
        drawBall(canvas, man.x, ground - 8f, 11f * done.coerceIn(0f, 1f), isDark)
        drawBall(canvas, man.x, ground - 23f, 8.5f * (done - 1f).coerceIn(0f, 1f), isDark)
        drawBall(canvas, man.x, ground - 35.5f, 6.5f * (done - 2f).coerceIn(0f, 1f), isDark)
        if (done <= 3f) return
        fun box(x: Float, y: Float, width: Float, height: Float, color: Int) = paint.box(canvas, man.x + x, ground + y, width, height, color)
        box(-3.4f, -38f, 1.8f, 2f, INK)
        box(1.6f, -38f, 1.8f, 2f, INK)
        box(-1f, -25f, 2f, 2f, INK)
        box(-1f, -20f, 2f, 2f, INK)
        if (done <= 3.4f) return
        box(-1f, -35.6f, 6f, 2f, 0xFFF08A2C.toInt())
        box(-6f, -31.5f, 12f, 3f, RED)
        box(2.5f, -29f, 3f, 6f, RED)
    }

    private fun drawGift(canvas: Canvas, present: Gift, isDark: Boolean) {
        val isFlying = present.landed == 0f
        canvas.save()
        canvas.translate(present.x + if (isFlying) sin(present.y * 0.035f) * 9f else 0f, present.y)
        if (isFlying) {
            path.rewind()
            for (end in floatArrayOf(-15f, 0f, 15f)) {
                path.moveTo(end * 0.25f, -18f)
                path.lineTo(end, -42f)
            }
            paint.line(canvas, path, if (isDark) 0xFFCFD8DE.toInt() else 0xFF7B8891.toInt(), 0.8f)
            for ((wide, color) in listOf(17f to 0xFF3BB489.toInt(), 6f to 0xFFFFFFFF.toInt())) {
                path.rewind()
                path.moveTo(-wide, -42f)
                path.quadTo(-wide * 0.88f, -60f, 0f, -60f)
                path.quadTo(wide * 0.88f, -60f, wide, -42f)
                path.close()
                paint.shape(canvas, path, color)
            }
        } else if (present.landed > 2f) {
            // Something in it wants to get out.
            canvas.rotate(4f * sin(present.landed * 9f) * max(0f, sin(present.landed * 1.3f)))
        }
        paint.box(canvas, -9f, -14f, 18f, 14f, 0xFFD83C37.toInt())
        paint.box(canvas, -10.5f, -18f, 21f, 5f, 0xFFEC5A50.toInt())
        paint.box(canvas, -2f, -18f, 4f, 18f, GOLD)
        paint.box(canvas, -7f, -22f, 5f, 4f, GOLD)
        paint.box(canvas, 2f, -22f, 5f, 4f, GOLD)
        canvas.restore()
    }

    /** A snowball on the screen, which slides down and melts. */
    private fun drawSplat(canvas: Canvas, splat: Splat, isDark: Boolean) {
        val slid = max(0f, splat.time - 0.5f).pow(2) * 7f
        path.rewind()
        for (k in 0 until 40) {
            val angle = k / 40f * 2f * PI.toFloat()
            val radius = splat.radius * (0.72f + 0.16f * sin(angle * 5f + splat.seed) + 0.12f * sin(angle * 9f + splat.seed * 2f))
            val px = splat.x + sin(angle + PI.toFloat() / 2f) * radius
            val down = sin(angle)
            val py = splat.y + slid + down * radius * (1f + if (down > 0f) slid / 60f else 0f)
            if (k == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        paint.snow(canvas, path, splat.y - splat.radius, splat.y + splat.radius + slid, isDark, ((SPLAT_SECONDS - splat.time) / 1.2f).coerceIn(0f, 1f) * 0.95f)
    }

    private fun drawCapy(canvas: Canvas, isDark: Boolean) = CapyFigure.draw(
        canvas, paint,
        CapyPose(
            x = x, y = y, mood = mood, moodTime = moodTime, time = time, facing = facing, tilt = tilt, hop = hop, isFlip = isFlip,
            walked = walked, hasSkis = hasSkis, hasBroom = (mood == Mood.SWEEP || mood == Mood.SWAP) && !hasSkis,
            carriesBroom = mood == Mood.WALK && afterWalk == Mood.SWEEP, hasBall = mood == Mood.TOSS && !hasThrown,
            isStarting = mood == Mood.SKI && startSpeed < 30f, outfit = outfit
        ),
        isDark
    )

    private companion object {
        const val GRAVITY = 1100f

        /** Half the pull on a snowball. */
        const val DROP = 260f
        const val SPLAT_SECONDS = 3.4f

        /** From the lower end of the screen to about its middle. */
        const val VISIBLE_MIDDLE = 380f
        const val INK = 0xFF241712.toInt()
        const val RED = 0xFFC8322F.toInt()
        const val GOLD = 0xFFFFC247.toInt()
        const val BALLOON = 0xFFE5484D.toInt()
        val CONFETTI = listOf(0xFFF0483E.toInt(), GOLD, 0xFF3BB489.toInt(), 0xFF4A8CF0.toInt(), 0xFFFFFFFF.toInt())
        val AWAY = setOf(Mood.WAIT, Mood.SKI, Mood.FALL, Mood.HELD, Mood.BALLOON, Mood.SLIDE, Mood.SWAP)
        val LIVELY = setOf(Mood.SKI, Mood.FALL, Mood.HELD, Mood.BALLOON, Mood.SLIDE, Mood.SWAP, Mood.SWEEP, Mood.WALK, Mood.WAVE, Mood.DIZZY, Mood.TOSS, Mood.BUILD)
    }
}
