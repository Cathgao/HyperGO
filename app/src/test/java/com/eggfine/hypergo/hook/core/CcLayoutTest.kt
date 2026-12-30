package com.eggfine.hypergo.hook.core

import com.eggfine.hypergo.ccapi.CcPlan
import com.eggfine.hypergo.hook.core.CcEntry.Place.CARD
import com.eggfine.hypergo.hook.core.CcEntry.Place.HEAD
import com.eggfine.hypergo.hook.core.CcEntry.Place.TAIL
import com.eggfine.hypergo.hook.core.CcEntry.Place.TILE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CcLayoutTest {
    private val cell = 100

    private fun entries(layout: CcLayout, tiles: Int, away: Set<String> = emptySet()) =
        listOf(CcEntry(HEAD, 130)) +
            layout.cells.filter { it.key !in away }.map { CcEntry(CARD, it.h * cell, it.key, CcSize(it.w, it.h)) } +
            List(tiles) { CcEntry(TILE, cell, "tile:$it") } + listOf(CcEntry(TAIL, 60), CcEntry(TAIL, 40))

    private fun CcPlan.at(i: Int) = listOf(left[i], top[i], right[i], bottom[i])

    @Test fun textKeepsEverything() {
        for (l in listOf(CcLayout.STOCK, CcLayout.MIXED, CcLayout.SWITCHES, CcLayout.BLOCKS)) assertEquals(l, CcLayout.parse(l.encode()))
    }

    private val group = CcLayout.GROUPS[0]
    private val other = CcLayout.GROUPS[1]

    @Test fun aGroupKeepsItsTilesInTheirOrder() {
        val key = CcLayout.STOCK.freeGroup()!!
        val l = CcLayout.STOCK.plus(key, CcSize(2, 2)).fill(key, listOf("wifi", "custom(a.b/.C)", "bt", "wifi"))
        assertEquals(listOf("wifi", "custom(a.b/.C)", "bt"), CcLayout.parse(l.encode())!!.shown(key))
        assertNull("a tile is only in one place", l["card:wifi"])
        assertTrue("card:wifi" in l.hidden)
        assertEquals("the others stay", CcLayout.STOCK["card:cell"]!!.w, l["card:cell"]!!.w)
        assertEquals(other, l.freeGroup())
    }

    @Test fun aTileGoesFromOneGroupToTheOther() {
        val l = CcLayout.SWITCHES.fill(other, listOf("bt", "night"))
        assertFalse("bt" in l.shown(group))
        assertEquals(listOf("bt", "night"), l.shown(other))
        val wide = CcLayout.MIXED.plus(group, CcSize(2, 1)).fill(group, listOf("flashlight"))
        assertNull(wide[CcLayout.TILE + "flashlight"])
    }

    @Test fun aSmallerGroupShowsFewerAndForgetsNone() {
        val l = CcLayout.SWITCHES.with(group, 0, 0, CcSize(2, 1))
        assertEquals(3, l.shown(group).size)
        assertFalse("nfc" in l.grouped())
        assertEquals(7, l.with(group, 0, 0, CcSize(2, 2)).shown(group).size)
    }

    @Test fun aGroupThatIsGoneLeavesNothing() {
        val l = CcLayout.SWITCHES.minus(group)
        assertFalse(group in l.hidden)
        assertFalse("wifi" in l.grouped())
        assertEquals(l, CcLayout.parse(l.encode()))
        assertEquals("moving another card keeps the tiles", 3, l.with(CcLayout.MEDIA, 0, 0, CcSize(2, 2)).shown(other).size)
    }

    @Test fun nonsenseInGroupsIsLeftOut() {
        val l = CcLayout.parse("1\n$group 0 0 2 1\n=\n=foo a b\n=$group a a b\n=$group c\n=$other d\n-$group")!!
        assertEquals(mapOf(group to listOf("a", "b")), l.groups)
        assertTrue(l.hidden.isEmpty())
    }

    @Test fun switchesStayInsideTheirCardAndApart() {
        for (size in CcLayout.sizes(group)) for (n in 0..CcSlots.room(size) + 2) {
            val slots = CcSlots.place(size, n)
            assertEquals(minOf(n, CcSlots.room(size)), slots.size)
            for ((i, a) in slots.withIndex()) {
                val r = a.size / 2
                assertTrue("$size $n $a", a.x - r >= 5 && a.y - r >= 5 && a.x + r <= CcSlots.width(size) - 5 && a.y + r <= CcSlots.height(size) - 5)
                for (b in slots.drop(i + 1)) assertTrue("$size $n $a $b", kotlin.math.hypot(a.x - b.x, a.y - b.y) >= r + b.size / 2 + 3)
            }
        }
    }

    @Test fun nothingAndNonsenseLeaveThePanelAsItIs() {
        for (bad in listOf(null, "", "2\nmedia 0 0 2 2", "1", "1\nmedia", "1\nmedia 3 0 2 2", "1\nmedia 0 0 1 1", "1\nmedia 0 99 2 2", "{}", "1\nfoo 0 0 1 1"))
            assertNull(bad, CcLayout.parse(bad))
    }

    @Test fun oneBadCardDoesNotSpoilTheOthers() {
        val l = CcLayout.parse("1\nmedia 0 0 2 2\nvolume 1 1 1 2\nbrightness 2 0 1 2\nmedia 0 4 2 2\n-media\n-card:wifi\n-tile:bt\n-foo")!!
        assertEquals(listOf("media", "brightness"), l.cells.map { it.key })
        assertEquals(setOf("card:wifi"), l.hidden)
    }

    @Test fun tilesFillTheGapsInTheirOrder() {
        val l = CcLayout.MIXED
        val plan = CcPlanner.plan(entries(l, 10), l, 400, cell, false)
        val first = 1 + l.cells.size
        val places = List(10) { (plan.left[first + it] / cell) to ((plan.top[first + it] - 130) / cell) }
        assertEquals(listOf(2 to 0, 3 to 0, 0 to 3, 1 to 3, 0 to 4, 1 to 4, 0 to 5, 1 to 5, 0 to 8, 1 to 8), places)
        assertEquals(listOf(0, 130, 200, 330), plan.at(1))
        val network = 1 + l.cells.indexOfFirst { it.key == CcLayout.NETWORK }
        assertEquals(listOf(200, 230, 400, 430), plan.at(network))
        // The header, nine rows, the button and the footer
        assertEquals(130 + 9 * cell + 100, plan.height)
        assertEquals(listOf(0, 1030, 400, 1090), plan.at(plan.top.size - 2))
    }

    @Test fun nobodyOverlapsAndNobodyIsLost() {
        for (l in listOf(CcLayout.STOCK, CcLayout.MIXED)) for (tiles in 0..30) for (rtl in listOf(false, true)) {
            val plan = CcPlanner.plan(entries(l, tiles), l, 1077, 257, rtl)
            val n = plan.top.size
            for (a in 0 until n) {
                assertTrue(plan.left[a] >= 0 && plan.right[a] <= 1077 && plan.right[a] > plan.left[a] && plan.bottom[a] > plan.top[a])
                for (b in a + 1 until n) assertFalse("$a $b",
                    plan.left[a] < plan.right[b] && plan.left[b] < plan.right[a] && plan.top[a] < plan.bottom[b] && plan.top[b] < plan.bottom[a])
            }
            assertEquals(plan.height, plan.bottom.max())
        }
    }

    @Test fun rightToLeftIsTheMirrorImage() {
        val l = CcLayout.MIXED
        val a = CcPlanner.plan(entries(l, 8), l, 400, cell, false)
        val b = CcPlanner.plan(entries(l, 8), l, 400, cell, true)
        for (i in a.top.indices) assertEquals(listOf(400 - a.right[i], a.top[i], 400 - a.left[i], a.bottom[i]), b.at(i))
    }

    @Test fun aCardThatIsAwayLeavesNoGapAndMovesNoTile() {
        val l = CcLayout.MIXED
        val all = CcPlanner.plan(entries(l, 8), l, 400, cell, false)
        val some = CcPlanner.plan(entries(l, 8, setOf(CcLayout.HOME, CcLayout.DEVICES)), l, 400, cell, false)
        assertEquals(all.height - 2 * cell, some.height)
        assertEquals(List(8) { all.at(1 + l.cells.size + it) }, List(8) { some.at(1 + l.cells.size - 2 + it) })
        // Away in the middle: what is below moves up.
        val gone = CcPlanner.plan(entries(CcLayout.STOCK, 4, setOf(CcLayout.DEVICES, CcLayout.HOME)), CcLayout.STOCK, 400, cell, false)
        assertEquals(130 + 3 * cell, gone.top[6])
    }

    @Test fun unknownCardsFollowAfterTheLastRow() {
        val l = CcLayout.STOCK
        val more = entries(l, 3).toMutableList().apply { add(1, CcEntry(CARD, cell, "card:vowifi1", CcSize(2, 1))) }
        val plan = CcPlanner.plan(more, l, 400, cell, false)
        assertEquals(listOf(0, 130 + 5 * cell, 200, 130 + 6 * cell), plan.at(1))
        // and the tiles go on beside it
        assertEquals(listOf(200, 130 + 5 * cell, 300, 130 + 6 * cell), plan.at(1 + 1 + l.cells.size))
    }

    @Test fun labelsAndMoreDevicesMakeTheirRowHigher() {
        val l = CcLayout.STOCK
        val list = entries(l, 4).map { if (it.place == TILE) CcEntry(TILE, 137, it.key) else if (it.key == CcLayout.DEVICES) CcEntry(CARD, 180, it.key, it.size) else it }
        val plan = CcPlanner.plan(list, l, 400, cell, false)
        assertEquals(130 + 3 * cell + 180 + cell + 137 + 100, plan.height)
        assertEquals(180, plan.bottom[6] - plan.top[6])
    }

    @Test fun rowsAreCountedFromTheTop() {
        val l = CcLayout.STOCK
        val plan = CcPlanner.plan(entries(l, 5, setOf(CcLayout.DEVICES)), l, 400, cell, false)
        assertEquals(listOf(0, 1, 1, 2, 2, 2, 4, 5, 5, 5, 5, 6, 7, 8), plan.row.toList())
    }

    @Test fun cardsOfTheSameSizeChangePlaces() {
        val l = CcLayout.STOCK.with(CcLayout.VOLUME, 2, 1, CcSize(1, 2))
        assertEquals(CcCell(CcLayout.VOLUME, 2, 1, 1, 2), l[CcLayout.VOLUME])
        assertEquals(CcCell(CcLayout.BRIGHTNESS, 3, 1, 1, 2), l[CcLayout.BRIGHTNESS])
        assertEquals(CcLayout.STOCK.cells.size, l.cells.size)
    }

    @Test fun othersMakeRoom() {
        val l = CcLayout.STOCK.with(CcLayout.MEDIA, 0, 0, CcSize(4, 1))
        assertEquals(CcCell(CcLayout.MEDIA, 0, 0, 4, 1), l[CcLayout.MEDIA])
        assertEquals(1, l["card:wifi"]!!.y)
        for (a in l.cells) for (b in l.cells) if (a !== b) assertFalse("$a $b", a.meets(b))
        assertEquals(CcLayout.STOCK.cells.map { it.key }.toSet(), l.cells.map { it.key }.toSet())
        // Beyond the edge it stays inside.
        assertEquals(2, CcLayout.STOCK.with(CcLayout.MEDIA, 3, 0, CcSize(2, 2))[CcLayout.MEDIA]!!.x)
    }

    @Test fun hiddenCardsComeBackWhereThereIsRoom() {
        val away = CcLayout.STOCK.minus(CcLayout.MEDIA)
        assertNull(away[CcLayout.MEDIA])
        assertTrue(CcLayout.MEDIA in away.hidden)
        val back = away.plus(CcLayout.MEDIA, CcSize(2, 2))
        assertEquals(CcCell(CcLayout.MEDIA, 0, 1, 2, 2), back[CcLayout.MEDIA])
        assertFalse(CcLayout.MEDIA in back.hidden)
        assertFalse("tile:bt" in CcLayout.STOCK.plus("tile:bt", CcSize(2, 1)).minus("tile:bt").hidden)
    }

    /** Name and priority, as HyperOS has them. */
    private val left = listOf("head" to 0, "home" to 51, "tiles" to 100, "foot" to Int.MAX_VALUE)
    private val right = listOf("head" to 0, "cards" to 20, "media" to 30, "brightness" to 31, "volume" to 32, "notice" to 1000, "foot" to Int.MAX_VALUE)

    @Test fun onItsSideTheCardsAreLeftAndTheTilesRight() {
        val (cards, tiles) = CcPlanner.sides(left, right, listOf("network" to -1)) { it.second }
        assertEquals(listOf("head", "network", "cards", "media", "brightness", "volume", "home", "foot"), cards.map { it.first })
        assertEquals(listOf("head", "tiles", "notice", "foot"), tiles.map { it.first })
        assertEquals(left.size + right.size + 1, cards.size + tiles.size)
    }

    @Test fun bothHalvesOfFlymeHaveFourRows() {
        val cards = CcPlanner.plan(entries(CcLayout.FLYME, 0), CcLayout.FLYME, 400, cell, false)
        val bare = CcLayout.FLYME.copy(cells = emptyList())
        val tiles = CcPlanner.plan(entries(bare, 16), bare, 400, cell, false)
        assertEquals(cards.height, tiles.height)
        // Without its cards the layout keeps no room for them.
        val first = entries(bare, 16).indexOfFirst { it.place == CcEntry.Place.TILE }
        assertEquals(0, tiles.left[first])
        assertEquals(tiles.top[first], tiles.top[first + 3])
        assertEquals(tiles.top[first] + cell, tiles.top[first + 4])
    }

    @Test fun onlyTheRoomAtTheEndIsNoReasonToScroll() {
        val items = entries(CcLayout.FLYME, 0)
        fun height(screen: Int) = CcPlanner.plan(items, CcLayout.FLYME, 400, cell, false).also { CcPlanner.fit(it, items, screen) }.height
        // Head 130, four rows of 100, something of 60, and the empty 40.
        assertEquals(630, height(700))
        assertEquals(600, height(600))
        assertEquals(590, height(590))
        assertEquals(630, height(589))
    }
}
