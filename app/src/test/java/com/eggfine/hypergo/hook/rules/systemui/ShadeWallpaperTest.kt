package com.eggfine.hypergo.hook.rules.systemui

import com.eggfine.hypergo.hook.rules.systemui.shade.CommandPace
import com.eggfine.hypergo.hook.rules.systemui.shade.PullTrack
import com.eggfine.hypergo.hook.rules.systemui.shade.SceneTurn
import com.eggfine.hypergo.hook.rules.systemui.shade.ShadeInk
import com.eggfine.hypergo.hook.rules.systemui.shade.ShadeCurve
import com.eggfine.hypergo.hook.rules.systemui.shade.ShadeReport
import com.eggfine.hypergo.hook.rules.systemui.shade.ShadeSource
import com.eggfine.hypergo.hook.rules.systemui.shade.SheetSpring
import com.eggfine.hypergo.hook.rules.systemui.shade.SoftPicture
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The numbers are those of `LockscreenWallpaperManager` in Flyme 12.7, unless a test says otherwise. */
class ShadeWallpaperTest {
    private val full = 2670
    private val alive = "com.eggfine.hypergo/com.eggfine.hypergo.alive.AliveWallpaperService"
    private val other = "com.example.live/.Wallpaper"
    private val stock = "com.miui.miwallpaper/com.miui.miwallpaper.wallpaperservice.ImageWallpaper"
    private val stockOnLock = "com.miui.miwallpaper/com.miui.miwallpaper.wallpaperservice.MiuiKeyguardPictorialWallpaper"

    // region Source

    @Test
    fun `pictures are drawn`() {
        assertEquals(ShadeSource.PICTURE, ShadeSource.of(hasOwnLock = false, lock = null, home = null))
        assertEquals(ShadeSource.PICTURE, ShadeSource.of(hasOwnLock = true, lock = null, home = null))
        // The service of HyperOS for the lock screen is transparent once the phone is unlocked.
        assertEquals(ShadeSource.PICTURE, ShadeSource.of(hasOwnLock = true, lock = stockOnLock, home = stock))
        assertEquals(ShadeSource.PICTURE, ShadeSource.of(hasOwnLock = false, lock = null, home = stock))
    }

    @Test
    fun `a picture on the lock screen counts even over a live wallpaper at home`() {
        assertEquals(ShadeSource.PICTURE, ShadeSource.of(hasOwnLock = true, lock = null, home = alive))
        assertEquals(ShadeSource.PICTURE, ShadeSource.of(hasOwnLock = true, lock = stockOnLock, home = alive))
    }

    @Test
    fun `a live wallpaper on both is mirrored`() {
        assertEquals(ShadeSource.MIRROR, ShadeSource.of(hasOwnLock = false, lock = null, home = alive))
        assertEquals(ShadeSource.MIRROR, ShadeSource.of(hasOwnLock = true, lock = alive, home = alive))
        assertEquals(ShadeSource.MIRROR, ShadeSource.of(hasOwnLock = false, lock = null, home = other))
    }

    @Test
    fun `a live wallpaper of the lock screen alone is asked for in another way`() {
        assertEquals(ShadeSource.LOCK_MIRROR, ShadeSource.of(hasOwnLock = true, lock = alive, home = stock))
        assertEquals(ShadeSource.LOCK_MIRROR, ShadeSource.of(hasOwnLock = true, lock = alive, home = null))
        assertEquals(ShadeSource.LOCK_MIRROR, ShadeSource.of(hasOwnLock = true, lock = alive, home = other))
    }

    // endregion

    // region Curves

    @Test
    fun `the sheet comes down with the finger`() {
        assertEquals(1, ShadeCurve.height(0f, full))
        assertEquals(1335, ShadeCurve.height(.5f, full))
        assertEquals(full, ShadeCurve.height(1f, full))
        assertEquals(full, ShadeCurve.height(1.05f, full))
        assertEquals(-2670f, ShadeCurve.offset(0f, full), 0f)
        assertEquals(-667.5f, ShadeCurve.offset(.75f, full), .01f)
        assertEquals(0f, ShadeCurve.offset(1f, full), 0f)
        // The spring goes a little too far, the notifications do not.
        assertEquals(0f, ShadeCurve.offset(1.05f, full), 0f)
    }

    @Test
    fun `the wallpaper appears between 2 and 80 percent`() {
        assertEquals(0f, ShadeCurve.alpha(.02f, false), 0f)
        assertEquals(.5f, ShadeCurve.alpha(.41f, false), .001f)
        assertEquals(1f, ShadeCurve.alpha(.8f, false), .001f)
        assertEquals(1f, ShadeCurve.alpha(1f, false), 0f)
        assertEquals(1f, ShadeCurve.alpha(.1f, true), 0f)
    }

    @Test
    fun `it becomes sharp after 70 percent and never in landscape`() {
        assertEquals(80f, ShadeCurve.blur(.1f, false), 0f)
        assertEquals(80f, ShadeCurve.blur(.7f, false), .01f)
        assertEquals(40f, ShadeCurve.blur(.85f, false), .01f)
        assertEquals(0f, ShadeCurve.blur(1f, false), 0f)
        assertEquals(0f, ShadeCurve.blur(1.05f, false), 0f)
        assertEquals(80f, ShadeCurve.blur(1f, true), 0f)
        assertEquals(0f, ShadeCurve.sharpness(80f), 0f)
        assertEquals(.5f, ShadeCurve.sharpness(40f), 0f)
        assertEquals(1f, ShadeCurve.sharpness(0f), 0f)
    }

    // endregion

    // region Spring and finger

    private fun SheetSpring.end(): Float = generateSequence(0f) { it + 1f / 120f }.first { isDone(it) }

    @Test
    fun `the spring starts where the finger let go and with its pace`() {
        val spring = SheetSpring()
        spring.toward(.4f, isOpening = true, pace = 2f)
        assertEquals(.4f, spring.at(0f), .0001f)
        assertEquals(2f, (spring.at(.001f) - spring.at(0f)) / .001f, .15f)
    }

    @Test
    fun `it opens with a small swing and closes without a visible one`() {
        val spring = SheetSpring()
        spring.toward(.3f, isOpening = true, pace = 0f)
        val way = (0..120).map { spring.at(it / 120f) }
        assertTrue(way.max() in 1.001f..1.05f)
        assertEquals(1f, way.last(), .002f)

        spring.toward(1f, isOpening = false, pace = 0f)
        assertTrue((0..120).minOf { spring.at(it / 120f) } > -.005f)
        assertEquals(0f, spring.goal, 0f)
    }

    /** HyperOS hides the window when its own spring of .35 seconds has come to rest. */
    @Test
    fun `it is nearly closed after 350 milliseconds`() {
        val spring = SheetSpring()
        spring.toward(1f, isOpening = false, pace = 0f)
        assertTrue(spring.at(.35f) < .03f)
        assertTrue(spring.end() < .6f)
    }

    @Test
    fun `a panel that is there already does not move`() {
        val spring = SheetSpring()
        spring.toward(1f, isOpening = true, pace = 0f)
        assertTrue(spring.isDone(0f))
    }

    @Test
    fun `pulling open follows the finger one to one`() {
        val track = PullTrack()
        assertEquals(.1f, track.pull(267f, full, 0f, 0L), .0001f)
        assertEquals(.5f, track.pull(1335f, full, .1f, 100L), .0001f)
        assertEquals(1f, track.pull(4000f, full, .5f, 200L), 0f)
        assertEquals(0f, track.pull(-50f, full, 1f, 300L), 0f)
    }

    /** An open panel rests at 200 pixels, whatever the height of the screen. */
    @Test
    fun `pushing shut starts from where the sheet is`() {
        val track = PullTrack()
        track.rest(200f, 0L)
        assertEquals(1f, track.pull(200f, full, 1f, 10L), 0f)
        assertEquals(.9f, track.pull(200f - 267f, full, 1f, 20L), .0001f)
    }

    @Test
    fun `the pace of the finger counts only while it moves`() {
        val track = PullTrack()
        for (step in 0..20) track.pull(step * 26.7f, full, 0f, step * 10L)
        // A hundredth of the screen every ten milliseconds.
        assertEquals(1f, track.rest(200f, 205L), .05f)

        for (step in 0..20) track.pull(200f + step * 26.7f, full, 0f, 1000L + step * 10L)
        assertEquals(0f, track.rest(200f, 1400L), 0f)
        assertEquals(0f, track.rest(200f, 1401L), 0f)
    }

    // endregion

    // region Commands

    @Test
    fun `moves are told sixty times a second at most`() {
        val pace = CommandPace()
        assertTrue(pace.takes(.01f, CommandPace.FINGER, false, 0L))
        val told = (1..120).count { frame -> pace.takes(.01f + frame * .008f, CommandPace.MOVES, false, frame * 1000L / 120) }
        assertTrue("told $told", told in 55..62)
    }

    @Test
    fun `small moves are not worth a command`() {
        val pace = CommandPace()
        assertTrue(pace.takes(.5f, CommandPace.MOVES, true, 0L))
        assertFalse(pace.takes(.503f, CommandPace.MOVES, true, 100L))
        assertTrue(pace.takes(.506f, CommandPace.MOVES, true, 101L))
    }

    @Test
    fun `news and ends are never held back`() {
        val pace = CommandPace()
        assertTrue(pace.takes(.997f, CommandPace.MOVES, false, 0L))
        assertTrue(pace.takes(.997f, CommandPace.MOVES, true, 1L))
        assertTrue(pace.takes(.997f, CommandPace.RELEASED, true, 2L))
        assertTrue(pace.takes(1f, CommandPace.RELEASED, true, 3L))
        assertFalse(pace.takes(1f, CommandPace.RELEASED, true, 500L))
        assertTrue(pace.takes(0f, CommandPace.AWAY, false, 501L))
        assertFalse(pace.takes(0f, CommandPace.AWAY, false, 900L))
        pace.reset()
        assertTrue(pace.takes(0f, CommandPace.AWAY, false, 901L))
    }

    /** `AliveWallpaperService` reads the same numbers. */
    @Test
    fun `what the wallpaper hears`() {
        assertEquals(listOf(0, 1, 2, 3), listOf(CommandPace.AWAY, CommandPace.FINGER, CommandPace.MOVES, CommandPace.RELEASED))
        assertEquals(1234, CommandPace.placeOf(.1234f))
        assertEquals(10_000, CommandPace.placeOf(1.04f))
        assertArrayEquals(longArrayOf(100L, 300L), CommandPace.REPEATS)
    }

    // endregion

    // region Picture and log

    @Test
    fun `an even picture stays as it is and an edge becomes soft`() {
        val width = 40
        val height = 60
        val even = IntArray(width * height) { 0xFF336699.toInt() }
        assertArrayEquals(even, SoftPicture.blur(even, width, height))

        val halves = IntArray(width * height) { if (it % width < width / 2) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
        val soft = SoftPicture.blur(halves, width, height)
        val row = (0 until width).map { soft[30 * width + it] and 0xFF }
        assertEquals(row.sorted(), row)
        assertEquals(0, row.first())
        assertTrue(row.last() >= 250)
        assertTrue(row[width / 2] in 100..160)
        // Rows and columns are where they were.
        assertEquals(row, (0 until width).map { soft[5 * width + it] and 0xFF })
    }

    @Test
    fun `the log says it in one line each`() {
        val report = ShadeReport(3).apply {
            source = ShadeSource.MIRROR
            live = "com.eggfine.hypergo"
            style = "curtain"
            place = "under_window"
            hasSurface = true
            hasLayer = true
            readyMs = 42
            tries = 5
            open = .114f
            mostOpen = 1.02f
            hasFlag = true
            hasHaze = true
            blurState = "root:0/0,cards:1/275+"
        }
        assertFalse(report.isOpeningWritten)
        assertEquals(
            "open n=3 source=mirror live=com.eggfine.hypergo style=curtain place=under_window surface=yes layer=yes " +
                "ready_ms=42 tries=5 p=0.11 flag=yes haze=yes blur=root:0/0,cards:1/275+ clock=- why=-",
            report.opening()
        )
        assertTrue(report.isOpeningWritten)
        report.why = "no_mirror"
        assertTrue(report.closing().startsWith("close n=3 p_max=1.02 ready_ms=42 "))
        report.run { swipes = 40; swipeFrames = 20; lateFrames = 2; cost = 3000; mostCost = 400 }
        assertTrue(" swipes=40 late=2/20 cost_us=150/400 " in report.closing())
        assertTrue(report.closing().endsWith(" why=no_mirror"))
    }

    /** On the way between both panels nothing behind them may ever be seen sharply. */
    @Test
    fun `the app stays blurred all the way`() {
        for (step in 0..100) {
            val side = step / 100f
            val above = ShadeCurve.handover(side)
            val below = ShadeCurve.below(side)
            assertEquals("at $side", 1f, kotlin.math.sqrt(above * above + below * below), 1e-3f)
        }
        assertEquals("all of it is HyperOS's at the control centre", 1f, ShadeCurve.handover(0f), 0f)
        assertEquals("and nothing blurs the wallpaper once there is much of it", 0f, ShadeCurve.handover(.3f), 1e-6f)
    }

    /** Over to the control centre, half way back, and there after all. */
    @Test
    fun `the wallpaper changes with the finger and not after it`() {
        val turn = SceneTurn().apply { begin(1f) }
        assertFalse("only a little", turn.move(.85f))
        assertTrue("clearly on its way", turn.move(.79f))
        assertFalse(turn.isLock)
        assertFalse("once is enough", turn.move(.4f))
        assertFalse(turn.move(.55f))
        assertTrue("it turns back", turn.move(.61f))
        assertTrue(turn.isLock)
        assertFalse(turn.move(.7f))
        assertTrue(turn.move(.45f))
        assertFalse(turn.isLock)

        // From the control centre it looks as on the lock screen from the start, and stays so.
        turn.begin(0f)
        for (step in 0..10) assertFalse(turn.move(step / 10f))
        assertTrue(turn.isLock)
    }

    @Test
    fun `a wallpaper left half way comes back`() {
        var side = .4f
        repeat(12) { side = ShadeCurve.returning(side, 1 / 120f) }
        assertEquals(1f, side, 0f)
        assertEquals(.45f, ShadeCurve.returning(.4f, .0075f), 1e-4f)
    }

    /** From the control centre to the notifications and back, the wallpaper comes and goes with the finger. */
    @Test
    fun `a swipe ends on one of both sides`() {
        assertEquals(.3f, ShadeCurve.side(1f, .3f), 0f)
        assertEquals("the control centre is there now", 0f, ShadeCurve.side(.004f, null), 0f)
        assertEquals("and stays when the notifications close", 0f, ShadeCurve.side(0f, null), 0f)
        assertEquals(1f, ShadeCurve.side(.998f, null), 0f)
    }

    // endregion

    @Test
    fun theHeaderTurnsDarkOnBrightWallpapersOnly() {
        val white = -1
        val black = 0xFF000000.toInt()
        assertTrue(ShadeInk.isBright(intArrayOf(white, white, 0xFFE0E0E0.toInt())))
        assertFalse(ShadeInk.isBright(intArrayOf(black, 0xFF206CFF.toInt())))
        assertFalse(ShadeInk.isBright(intArrayOf(white, black), 0))
        // Only the part behind the header counts.
        assertTrue(ShadeInk.isBright(intArrayOf(white, black, black, black), 1))
    }

    @Test
    fun theInkTurnsWhiteIntoBlackAndKeepsTheHue() {
        fun drawn(strength: Float, vararg colour: Float): List<Float> {
            val m = ShadeInk.matrix(strength)
            return List(3) { row -> (0..2).sumOf { (m[row * 5 + it] * colour[it]).toDouble() }.toFloat() + m[row * 5 + 4] }
        }
        for (part in drawn(1f, 255f, 255f, 255f)) assertEquals(0f, part, .5f)
        for (part in drawn(0f, 255f, 255f, 255f)) assertEquals(255f, part, .01f)
        // The green of a charging battery is darker, and still green.
        val (red, green, blue) = drawn(1f, 52f, 199f, 89f)
        assertTrue(green > red && green > blue)
        assertTrue(green < 199f)
        assertEquals(1f, ShadeInk.matrix(.4f)[18], .001f)
    }
}
