package com.eggfine.hypergo.hook.rules.gesture

import com.eggfine.hypergo.data.MapPreferences
import com.eggfine.hypergo.data.collectValues
import com.eggfine.hypergo.hook.core.*
import com.eggfine.hypergo.hook.core.SettingReader
import com.eggfine.hypergo.hook.core.SettingWriter
import com.eggfine.hypergo.hook.rules.framework.lightScene
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import org.junit.Assert.*
import org.junit.Test

class FlymeSuiteTest {
    private val active = FlymeConfig(corners = true, index = true, light = true, hover = true)

    @Test fun launcherMayRedirectCancelledDownButNotReplayAnAlreadyFinishedTap() {
        val input = CompletedTouch()
        assertTrue(input.accept(-1, 500, DOWN, 600f, 2600f, 500))
        assertTrue(input.accept(-1, 500, CANCEL, 600f, 2600f, 520)) // Followed by the replacement DOWN
        assertTrue(input.accept(-1, 500, DOWN, 600f, 2600f, 521))
        assertTrue(input.accept(-1, 500, UP, 600f, 2600f, 560))
        assertFalse(input.accept(-1, 500, DOWN, 600f, 2600f, 570))
        assertFalse(input.accept(-1, 500, UP, 600f, 2600f, 571))
        assertTrue(input.accept(-1, 501, UP, 600f, 2600f, 580))
    }

    /** A finger comes from a device with a number, and what the launcher sends after it from -1. */
    @Test fun oneTapOfAFingerIsOneTapHoweverItIsSentAgain() {
        for (again in listOf(1000L, 1093L)) {
            val input = CompletedTouch()
            assertTrue(input.accept(4, 1000, DOWN, 612f, 2630f, 1001))
            assertTrue(input.accept(4, 1000, UP, 613f, 2631f, 1090))
            assertFalse("down time $again", input.accept(-1, again, DOWN, 612f, 2630f, 1093))
            assertFalse(input.accept(-1, again, MOVE, 613f, 2631f, 1094))
            assertFalse(input.accept(-1, again, UP, 613f, 2631f, 1094))
            // The next tap of the finger counts, however fast it comes.
            assertTrue(input.accept(4, 1180, DOWN, 612f, 2630f, 1180))
            assertTrue(input.accept(4, 1180, UP, 612f, 2630f, 1230))
        }
    }

    @Test fun touchesThatNoFingerMadeStillCount() {
        val input = CompletedTouch()
        assertTrue(input.accept(4, 1000, DOWN, 612f, 2630f, 1001))
        assertTrue(input.accept(4, 1000, UP, 612f, 2630f, 1090))
        // Somewhere else, or later: an accessibility service or a script.
        assertTrue(input.accept(-1, 1200, DOWN, 300f, 900f, 1200))
        assertTrue(input.accept(-1, 1200, UP, 300f, 900f, 1240))
        assertTrue(input.accept(-1, 2000, DOWN, 612f, 2630f, 2000))
        assertTrue(input.accept(-1, 2000, UP, 612f, 2630f, 2050))
        assertTrue(input.accept(-1, 2100, DOWN, 612f, 2630f, 2100))
    }

    private companion object { const val DOWN = 0; const val UP = 1; const val MOVE = 2; const val CANCEL = 3 }

    @Test fun typingNeverClosesTheWindow() {
        fun closes(y: Float, keyboard: Int = 0, typing: Boolean = false) = FlymeWindows.closesOutside(y, 2656, 102f, keyboard, typing)
        assertTrue(closes(900f))
        assertTrue(closes(2300f))
        // SystemUI is told no height, so the keys look like any other place below the window.
        assertFalse(closes(2300f, typing = true))
        assertFalse(closes(900f, typing = true))
        assertFalse(closes(2300f, keyboard = 1023))
        assertTrue(closes(900f, keyboard = 1023))
        // Status bar and gesture bar
        assertFalse(closes(60f))
        assertFalse(closes(2600f))
    }

    /** A tap beside the window is taken from the app, but never one with which a gesture of the system may begin. */
    @Test fun gesturesOfTheSystemKeepTheirTouches() {
        fun inZone(x: Float, y: Float, side: Float = FlymeWindows.BACK_ZONE_DP) = FlymeWindows.inGestureZone(x, y, 1200, 2608, 3f, side)
        assertFalse(inZone(600f, 300f))
        // An icon in the first or last column, and one in the dock
        assertFalse(inZone(150f, 1200f))
        assertFalse(inZone(1050f, 1200f))
        assertFalse(inZone(150f, 2400f))
        // Back, home and the shade
        assertTrue(inZone(20f, 1200f))
        assertTrue(inZone(1190f, 1200f))
        assertFalse(inZone(100f, 1200f))
        assertTrue("made twice as wide", inZone(100f, 1200f, side = 48f))
        assertTrue(inZone(600f, 2590f))
        assertTrue(inZone(600f, 40f))
    }

    @Test fun aWindowThatCannotBeClosedDoesNotKeepTheTouches() {
        assertTrue(FlymeWindows.takesTouch(closingUntil = 0, now = 9000))
        assertTrue("a double tap", FlymeWindows.takesTouch(closingUntil = 9440, now = 9200))
        assertFalse(FlymeWindows.takesTouch(closingUntil = 9440, now = 9440))
    }

    @Test fun aWindowIsResizedFromJustOutside() {
        fun nextTo(x: Float, y: Float) = FlymeWindows.nextTo(x, y, 240, 500, 960, 1900, 36f)
        assertTrue(nextTo(600f, 1000f))
        assertTrue(nextTo(980f, 1920f))
        assertTrue(nextTo(210f, 1000f))
        assertFalse(nextTo(150f, 1000f))
        assertFalse(nextTo(600f, 1950f))
        assertFalse(nextTo(1000f, 1000f))
    }

    @Test fun cornerIgnoresOnlyTheImmediateLauncherCancel() {
        val claim = CornerClaim()
        assertFalse(claim.consumesClose("homekey", 100))
        claim.mark(100)
        assertTrue(claim.consumesClose("homekey", 120))
        assertFalse(claim.consumesClose("homekey", 121))
        claim.mark(300)
        assertFalse(claim.consumesClose("recentapps", 305))
        claim.mark(400)
        assertFalse(claim.consumesClose(null, 414))
        claim.mark(500)
        assertFalse(claim.consumesClose("homekey", 710))
        claim.mark(800)
        claim.clear()
        assertFalse(claim.consumesClose("homekey", 810))
    }

    @Test fun mBackCanOpenTheMenusWithoutEnablingEdgeRecognition() {
        val cfg = SystemModulesConfig(gestureNav = GestureNavConfig(
            mBackEnabled = true, mBackTap = KeyShortcut(KeyAction.CORNER), mBackHold = KeyShortcut(KeyAction.INDEX)))
        assertFalse(cfg.flyme.panels)
        assertTrue(cfg.flymeForButtons.corners && cfg.flymeForButtons.index)
        assertFalse(cfg.flymeForButtons.hover)
        assertFalse(cfg.copy(gestureNav = cfg.gestureNav.copy(mBackEnabled = false)).flymeForButtons.any)
    }

    @Test fun onlyInwardDiagonalStrokeClaimsBottomCorners() {
        val e = FlymeEdge()
        fun start(x: Float = 8f) = e.begin(x, 792f, 390f, 800f, active) { error("corners must not query home") }
        assertFalse(start(195f))
        assertTrue(start())
        assertNull(e.move(8f, 760f))
        assertNull(e.move(98f, 690f))
        assertTrue(start())
        assertNull(e.move(40f, 792f))
        assertTrue(start())
        assertNull(e.move(25f, 777f))
        assertEquals(FlymeEdge.Kind.CORNER, e.move(45f, 750f))
        assertNull(e.move(35f, 750f))
        assertTrue(start(388f))
        assertTrue(e.right)
        assertEquals(FlymeEdge.Kind.CORNER, e.move(344f, 746f))
    }

    @Test fun indexIsVerticalHomeOnlyAndRespectsSideAndCancel() {
        val e = FlymeEdge()
        fun start(x: Float, home: Boolean) = e.begin(x, 332f, 380f, 860f, active.copy(indexSide = 1)) { home }
        assertFalse(start(365f, true))
        assertFalse(start(5f, false))
        assertTrue(start(5f, true))
        assertNull(e.move(44f, 333f))
        assertNull(e.move(6f, 440f))
        assertTrue(start(5f, true))
        assertEquals(FlymeEdge.Kind.INDEX, e.move(8f, 360f))
        assertTrue(start(7f, true))
        e.cancel()
        assertNull(e.move(8f, 289f))
    }

    @Test fun theFirstLineOfTheIndexIsLevelWithItsLetter() {
        for (height in listOf(320f, 414f, 602f, 817f, 890f)) for (size in listOf(32f, 50f, 60f)) for (count in listOf(1, 5, 6, 12, 27)) for (right in listOf(true, false)) {
            val inset = IndexGrid.inset(size)
            for (step in 0..26) {
                // Where the letters stand, from the first to the last.
                val level = inset + (height - 2 * inset) * step / 26
                val g = IndexGrid(360f, height, size, right, count, level)
                assertEquals(level, g.icon(0).y, .01f)
                assertTrue(g.listTop >= 0f && g.listBottom <= height - 29f)
                assertTrue(g.shown in 1..3 && g.shown <= g.lines)
                assertEquals((count + 4) / 5, g.lines)
                g.letter?.let { assertTrue(it.y - 25f >= 0f && it.y + 25f <= height && (it.y + 25f <= g.listTop || it.y - 25f >= g.listBottom)) }
                // Sideways from the letter lies the first app.
                assertEquals(0, g.at(g.icon(0).x, level, 0f))
                for (i in 0 until count) {
                    val p = g.icon(i)
                    val line = i / 5
                    val scroll = ((line - g.shown + 1) * g.row).coerceIn(0f, g.hidden)
                    assertEquals(i, g.at(p.x, p.y + g.drift(scroll), scroll))
                    assertTrue(p.x in 4f..356f)
                }
            }
        }
        // The first column lies next to the letters.
        val phone = IndexGrid(400f, 890f, 50f, true, 12, 400f)
        assertTrue(phone.icon(0).x > phone.icon(4).x)
        assertEquals(-1, phone.at(399f, phone.listTop + 5f, 0f))
        assertEquals(-1, phone.at(300f, phone.listTop - 5f, 0f))
    }

    @Test fun theIndexGrowsUpOnlyWhereItDoesNotFitBelow() {
        val high = IndexGrid(375f, 817f, 50f, true, 27, 195f)
        assertFalse(high.up)
        assertEquals(3, high.shown)
        assertTrue(high.icon(5).y > high.icon(0).y)
        assertEquals(1, high.way(high.listBottom + 5f))
        assertEquals(-1, high.way(high.listTop - 5f))
        val low = IndexGrid(375f, 817f, 50f, true, 27, 620f)
        assertTrue(low.up)
        assertEquals(3, low.shown)
        assertTrue(low.icon(5).y < low.icon(0).y)
        // What is still hidden lies above the list.
        assertEquals(1, low.way(low.listTop - 5f))
        assertEquals(-1, low.way(low.listBottom + 5f))
        // Two lines still fit below here.
        assertFalse(IndexGrid(375f, 817f, 50f, true, 10, 620f).up)
    }

    @Test fun flymeReachabilityNeedsAStrokeIntoTheBarAndNeverTakesAnMBackTap() {
        assertTrue(hoverStart(180f, 751f, 360f, 840f, 25f))
        assertFalse(hoverStart(180f, 819f, 360f, 840f, 25f))
        assertFalse(hoverStart(50f, 750f, 360f, 840f, 25f))
        assertFalse(hoverStart(220f, 688f, 360f, 840f, 25f))
        assertTrue(hoverEnd(0f, 44f, 600, .1f, true))
        assertFalse(hoverEnd(2f, 70f, 601, 1f, true))
        assertFalse(hoverEnd(0f, 44f, 300, -.45f, true))
        assertFalse(hoverEnd(95f, 44f, 300, 1f, true))
        assertFalse(hoverEnd(0f, 44f, 300, 1f, false))
        assertEquals(0f, hoverFraction(0f), 0f)
        assertEquals(1f, hoverFraction(1f), 0f)
        for (t in 1..99) assertTrue(hoverFraction(t / 100f) in 0f..1.01f)
    }

    @Test fun cornerShelvesMirrorAndStayInBounds() {
        for ((w, h) in listOf(320f to 600f, 411f to 888f, 890f to 390f)) {
            for (count in 1..7) {
                val left = cornerPoints(w, h, 44f, count, false)
                val right = cornerPoints(w, h, 44f, count, true)
                left.forEachIndexed { i, p ->
                    assertEquals(w, p.x + right[i].x, .01f)
                    assertEquals(p.y, right[i].y, .01f)
                    assertTrue(p.x in 22f..w - 22f)
                    assertTrue(p.y in 22f..h - 22f)
                }
                // Slot zero is at the side. The last slot ("more") sits nearest the bottom.
                assertTrue(left.zipWithNext().all { (a, b) -> a.x < b.x && a.y < b.y })
                val radius = if (w > h) 277f else 242f
                for (p in left) assertEquals(radius, kotlin.math.hypot(p.x, h - p.y), .01f)
            }
        }
    }

    @Test fun selectionUsesTheActualArcWithInnerAndOuterDeadZones() {
        for (right in listOf(true, false)) {
            val points = cornerPoints(400f, 890f, 44f, 7, right)
            points.forEachIndexed { i, p ->
                assertEquals(i, cornerSelection(400f, 890f, p.x, p.y, right, points, 44f, 8f))
            }
            assertEquals(-1, cornerSelection(400f, 890f, 200f, 880f, right, points, 44f, 8f))
            assertEquals(-1, cornerSelection(400f, 890f, 200f, 550f, right, points, 44f, 8f))
        }
    }

    @Test fun crossAppRoutingUsesSpecificityThenLatestRule() {
        val f = active.copy(rules = listOf(
            WindowRule("chat", "browser", WindowScene.LINK, WindowChoice.FREE),
            WindowRule("", "browser", WindowScene.LINK, WindowChoice.SYSTEM),
            WindowRule("chat", "", WindowScene.ANY, WindowChoice.SYSTEM)
        ))
        assertEquals(WindowChoice.FREE, f.choose("chat", "browser", WindowScene.LINK))
        assertEquals(WindowChoice.SYSTEM, f.choose("mail", "browser", WindowScene.LINK))
        assertEquals(WindowChoice.SYSTEM, f.choose("chat", "mail", WindowScene.SHARE))
        assertEquals(WindowChoice.LIGHT, f.choose("mail", "chat", WindowScene.SHARE))
        assertEquals(WindowChoice.SYSTEM, f.choose("mail", "chat", WindowScene.OTHER))
        val later = f.copy(rules = f.rules + WindowRule("mail", "", WindowScene.LINK, WindowChoice.FREE))
        assertEquals(WindowChoice.FREE, later.choose("mail", "browser", WindowScene.LINK))
        assertEquals(WindowChoice.SYSTEM, f.copy(light = false).choose("chat", "browser", WindowScene.LINK))
    }

    @Test fun ordinaryLaunchersAndProtectedDialogsDoNotBecomeWindows() {
        assertNull(lightScene("android.intent.action.MAIN", null, "app"))
        assertNull(lightScene("android.intent.action.CHOOSER", null, "android"))
        assertNull(lightScene("android.settings.MANAGE_OVERLAY_PERMISSION", null, "com.android.settings"))
        assertEquals(WindowScene.SETTINGS, lightScene("android.settings.WIFI_SETTINGS", null, "com.android.settings"))
        assertEquals(WindowScene.LINK, lightScene("android.intent.action.VIEW", "https", "browser"))
        assertEquals(WindowScene.TEXT, lightScene("android.intent.action.PROCESS_TEXT", null, "translate"))
        assertEquals(WindowScene.SHARE, lightScene("android.intent.action.SEND_MULTIPLE", null, "messenger"))
        assertEquals(WindowChoice.SYSTEM, active.choose("chat", "chat", WindowScene.LINK))
        assertEquals(WindowChoice.SYSTEM, active.choose("chat", "com.android.permissioncontroller", WindowScene.SHARE))
    }

    @Test fun preferenceRoundtripRetainsEmptyScenesAndMirrorsOnlyEmptyRightList() {
        val legacy = FlymeConfig().stored(SettingReader(MapPreferences(emptyMap())))
        assertFalse(legacy.any)
        val custom = active.copy(leftApps = "app.b,app.a", favorites = "app.maps", scenes = emptySet(),
            rules = listOf(WindowRule("chat", "browser", WindowScene.LINK, WindowChoice.FREE)),
            windowScale = 65, edgeWidth = 12, iconSize = 48, dim = 83, duration = 290, accent = 0xCE3B81)
        val saved = FlymeConfig().stored(SettingReader(MapPreferences(collectValues { custom.stored(SettingWriter(it)) })))
        assertEquals(custom, saved)
        assertEquals(listOf("app.b", "app.a"), saved.apps(true))
        assertEquals(listOf("other"), saved.copy(rightApps = "other").apps(true))
        assertEquals(WindowChoice.SYSTEM, saved.choose("mail", "browser", WindowScene.LINK))
    }

    @Test fun badRulesDoNotBecomeCatchAllAndSliderImportsAreBounded() {
        val f = FlymeConfig().stored(SettingReader(MapPreferences(mapOf(
            "fly_rules" to "bad\n||ANY|FREE\nchat|browser|NONE|SYSTEM\n|||xx\na.*|to|LINK|LIGHT",
            "fly_drop" to 200, "fly_index_width" to -3, "fly_corner_size" to 500,
            "fly_left" to "a,b,c,b,d,e,f,g", "fly_duration" to 0
        ))))
        assertTrue(f.rules.isEmpty())
        assertEquals(60, f.drop)
        assertEquals(8, f.edgeWidth)
        assertEquals(84, f.cornerSize)
        assertEquals(120, f.duration)
        assertEquals("a,b,c,d,e,f", f.leftApps)
        val both = f.copy(favorites = "one,two")
        assertEquals("one,two", both.pinned(true))
        assertEquals("three", both.copy(rightFavorites = "three").pinned(true))
        assertEquals("one,two", both.copy(rightFavorites = "three").pinned(false))
    }

    @Test fun pageSharingPreservesAllOptionsWithoutTouchingOtherSettings() {
        val before = ConfigSnapshot()
        val custom = active.copy(indexSide = 1, cornerSide = 2, leftApps = "chat", rightApps = "shop",
            favorites = "music", rightFavorites = "gallery", drop = 39, returnOnTap = false, holdForWindow = false, windowLogic = true, windowLook = true, windowTools = false,
            windowScale = 67, scenes = emptySet(), rules = listOf(WindowRule("a","b",WindowScene.TEXT,WindowChoice.SYSTEM)),
            dismissOutside = false, duration = 360, iconSize = 39, dim = 75, accent = 0x414212, haptics = false,
            cornerSize = 59, edgeWidth = 21, cornerDistance = 64, indexIconSize = 47, speed = 136,
            backdrop = 0x233445, roundness = 54)
        val target = before.copy(system = before.system.copy(flyme = custom,
            gestureNav = GestureNavConfig(mBackEnabled = true, mBackTap = KeyShortcut(KeyAction.RECENTS))))
        val entries = SettingCatalog.shareEntries.filter { it.isOnPage(HyperGoSubPage.FLYME) }
        assertEquals(target, entries.fold(before) { s, row -> row.copyInto(s, target) })
        assertEquals(before, entries.fold(target) { s, row -> row.restoredToDefault(s) })
    }
}
