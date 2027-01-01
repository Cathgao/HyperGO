package com.eggfine.hypergo.hook.rules.gesture

import android.content.SharedPreferences
import com.eggfine.hypergo.hook.core.FlymeConfig
import com.eggfine.hypergo.hook.core.SettingReader
import com.eggfine.hypergo.hook.rules.gesture.WindowMove.*
import org.junit.Assert.*
import org.junit.Test
import java.lang.reflect.Proxy

class FlymeWindowMovesTest {
    /** 3 px for a dp, a window of 960 x 1655 px. */
    private fun release(dx: Float = 0f, dy: Float = 0f, vx: Float = 0f, vy: Float = 0f, free: Boolean = false, size: Float = 1f, upright: Boolean = true) =
        FlymeWindowMoves.release(dx, dy, vx, vy, free, size, 1655, upright, 3f)

    @Test fun aQuickSwipeOfTheBarChoosesTheState() {
        assertEquals(MINI, release(dy = -200f, vy = -1600f))
        assertEquals(FULL, release(dy = 200f, vy = 1600f))
        assertEquals(EDGE_LEFT, release(dx = -200f, vx = -1600f))
        assertEquals(EDGE_RIGHT, release(dx = 200f, dy = 90f, vx = 1600f, vy = 700f))
    }

    @Test fun aFreeWindowNeedsAQuickerOne() {
        assertEquals(RESIZE, release(dy = -200f, vy = -1900f, free = true, size = .9f))
        assertEquals(MINI, release(dy = -200f, vy = -2100f, free = true, size = .9f))
        assertEquals(NONE, release(dx = 200f, vx = 1900f, free = true))
        assertEquals(EDGE_RIGHT, release(dx = 200f, vx = 2100f, free = true))
    }

    @Test fun aSlowDragGoesByTheSizeThatComesOut() {
        assertEquals("hardly moved", NONE, release(dy = -26f))
        assertEquals("still as good as before", NONE, release(dy = -80f))
        assertEquals(RESIZE, release(dy = -300f))
        assertEquals(MINI, release(dy = -900f))
        assertEquals(NONE, release(dy = 100f))
        assertEquals(FULL, release(dy = 200f))
        // One that has been made smaller before
        assertEquals(RESIZE, release(dy = 200f, free = true, size = .7f))
        assertEquals("back to where it was", DEFAULT, release(dy = 600f, free = true, size = .7f))
        assertEquals(FULL, release(dy = 1100f, free = true, size = .7f))
        assertEquals(MINI, release(dy = -700f, free = true, size = .7f))
        assertEquals("made smaller from a corner", DEFAULT, release(dy = 600f, size = .7f))
    }

    @Test fun aChangeOfMindIsNoSwipe() {
        assertEquals(RESIZE, release(dy = -300f, vy = 1700f))
        assertEquals(NONE, release(dx = 300f, vx = -1700f))
        assertEquals(NONE, release(dx = 300f, vx = 200f))
        assertEquals("a video or a game", NONE, release(dx = 300f, vx = 3000f, upright = false))
        assertEquals("up at first, then to the side", NONE, release(dx = 40f, dy = -60f, vx = 1700f, vy = -200f))
    }

    @Test fun theWindowFollowsTheFinger() {
        assertEquals(.9f, FlymeWindowMoves.factor(-160f, 1600), .001f)
        assertEquals(1.25f, FlymeWindowMoves.factor(400f, 1600), .001f)
        assertEquals(1f, FlymeWindowMoves.factor(0f, 0), .001f)
    }

    /** A window of 960 x 1655 px that its app takes for one of 1200 px, on a screen of 1200 px. */
    private fun follow(dx: Float = 0f, dy: Float = 0f) =
        FlymeWindowMoves.follow(WindowPlace(120, 400, .8f), 960f, 1655f, dx, dy, 1200)

    @Test fun theLowerEdgeStaysUnderTheFinger() {
        assertEquals(WindowPlace(120, 400, .8f), follow())
        val smaller = follow(dy = -331f)
        assertEquals(.64f, smaller.scale, .001f)
        assertEquals("the upper edge stays", 400, smaller.top)
        assertEquals("and so does the middle", 600f, smaller.left + 1200 * smaller.scale / 2, 1f)
        assertEquals(WindowPlace(-30, 400, .8f), follow(dx = -150f))
    }

    @Test fun aWindowUnderTheFingerKeepsWithinReason() {
        assertEquals("as wide as the screen", 1f, follow(dy = 1500f).scale, .001f)
        assertEquals(.28f, follow(dy = -1600f).scale, .001f)
        val full = FlymeWindowMoves.follow(WindowPlace(-20, 0, 1f), 1240f, 2000f, 0f, 300f, 1200)
        assertEquals("one that is wider already does not jump", WindowPlace(-20, 0, 1f), full)
    }

    @Test fun aWindowThatIsPutAwayIsQuiteGone() {
        assertEquals(1200, FlymeWindowMoves.beyond(true, 960f, 1200))
        assertEquals(-961, FlymeWindowMoves.beyond(false, 960.2f, 1200))
    }

    @Test fun theLineIsTenFromTheEdgeOnBothSides() {
        // 24 of 64 dp can be seen: the first ones at the right side of the screen, the last ones at the left.
        assertEquals(24f - 10f, EdgeHandle.lineLeft(64f, true) + 3f, 0f)
        assertEquals(40f + 10f, EdgeHandle.lineLeft(64f, false), 0f)
    }

    /** A phone of 400 x 868 dp, for which HyperOS makes windows as wide as the screen and then scales them down. */
    private fun shape(kind: Int, upright: Boolean = true, wide: Boolean = false, original: Float = 1f) =
        FlymeWindowShape.value(kind, upright, wide, original, 400f, 868f)

    @Test fun aNewWindowIsWhereFlymePutsIt() {
        assertEquals(.58f, shape(FlymeWindowShape.ASPECT)!!, 0f)
        assertEquals(.8f, shape(FlymeWindowShape.SCALE)!!, .001f)
        assertEquals("the same size from a smaller one", 1f, shape(FlymeWindowShape.SCALE, original = .8f)!!, .001f)
        val height = 320f / .58f
        assertEquals((868f - height) * .4f, shape(FlymeWindowShape.TOP)!! * 868f, .01f)
        assertEquals("centred", -1f, shape(FlymeWindowShape.LEFT)!!, 0f)
    }

    @Test fun wideWindowsLeaveTwelveDpAtTheSides() {
        val height = 400f * shape(FlymeWindowShape.SCALE, wide = true)!!
        assertEquals(376f, height * shape(FlymeWindowShape.ASPECT, wide = true)!!, .01f)
        assertEquals((868f - height) * .45f, shape(FlymeWindowShape.TOP, wide = true)!! * 868f, .01f)
    }

    @Test fun aTurnedScreenHasTheWindowAtTheLeft() {
        val width = 400f * shape(FlymeWindowShape.SCALE, upright = false)!!
        assertEquals("the bar is above where going home begins", 332f, width / .58f, .01f)
        assertEquals(33.6f, shape(FlymeWindowShape.LEFT, upright = false)!! * 868f, .01f)
        assertNull("HyperOS centres it", shape(FlymeWindowShape.TOP, upright = false))
    }

    @Test fun whatHyperOsDoesNotKnowStaysAsItIs() {
        assertNull(shape(FlymeWindowShape.SCALE, original = 0f))
        assertNull(shape(FlymeWindowShape.ORIGINAL))
        assertNull(FlymeWindowShape.value(FlymeWindowShape.TOP, true, false, 1f, 0f, 0f))
    }

    /** What is stored by a version that had no switch of its own for it. */
    private fun stored(vararg values: Pair<String, Any>): FlymeConfig {
        val map = values.toMap()
        return FlymeConfig().stored(SettingReader(Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SharedPreferences::class.java)) { _, _, args ->
            map[args[0]] ?: args[1]
        } as SharedPreferences))
    }

    @Test fun openingWindowsDoesNotChangeHowTheyAreUsed() {
        val old = stored("fly_corners" to true, "fly_index" to true, "fly_light" to true, "fly_outside" to false, "fly_tools" to true, "fly_scale" to 60)
        assertTrue(old.corners && old.index && old.light)
        assertFalse(old.windowLogic)
        assertFalse(old.windowLook)
        assertEquals("the size still counts", 60, old.openScale)
        assertFalse("what was chosen is there again with the switch", old.copy(windowLogic = true).dismissOutside)
        assertEquals("the look has its own size", 0, old.copy(windowLook = true).openScale)
    }

    @Test
    fun aTouchOfTheBarBelongsToWhoeverDecidesFirst() {
        val bar = WindowBarOwner()
        bar.take(7, 300f, 900f)
        assertTrue(bar.isOurs(7, 300.2f, 900f))
        assertFalse(bar.isTheirs(300f, 900f))
        // HyperOS goes on asking after we are done, until the finger is gone.
        assertTrue(bar.isOurs(7, 300f, 900f))

        // Another window, or a touch that we have left alone.
        assertFalse(bar.isOurs(8, 300f, 900f))
        bar.leave()
        assertFalse(bar.isOurs(7, 200f, 900f))
        assertTrue(bar.isTheirs(200f, 900f))

        // HyperOS has already begun to move the window, so it also ends that.
        assertFalse(bar.isOurs(7, 100f, 900f))
        bar.take(7, 100f, 900f)
        assertFalse(bar.isOurs(7, 100f, 900f))
        assertTrue(bar.isTheirs(100f, 900f))
    }

    @Test
    fun aTouchOfTheBarIsOnlyGivenBackBeforeHyperOsHasMissedItsBeginning() {
        val bar = WindowBarOwner()
        bar.take(7, 300f, 900f)
        bar.giveBack()
        assertFalse(bar.isOurs(7, 300f, 900f))

        bar.take(7, 200f, 900f)
        assertTrue(bar.isOurs(7, 200f, 900f))
        bar.giveBack()
        assertTrue(bar.isOurs(7, 200f, 900f))
    }

    @Test
    fun theBarOfANarrowWindowLeavesTheCornersToHyperOs() {
        assertEquals(132f, FlymeWindowMoves.barReach(1000, 3f), .01f)
        assertEquals(108f, FlymeWindowMoves.barReach(480, 3f), .01f)
        assertEquals(48f, FlymeWindowMoves.barReach(300, 3f), .01f)
    }
}
