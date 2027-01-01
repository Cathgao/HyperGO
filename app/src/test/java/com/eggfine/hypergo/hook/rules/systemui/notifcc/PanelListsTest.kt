package com.eggfine.hypergo.hook.rules.systemui.notifcc

import com.eggfine.hypergo.ccapi.CcStandIn
import org.junit.Assert.*
import org.junit.Test

class PanelListsTest {
    open class Manager(private var count: Int) {
        fun getSpanCount() = count
        fun setSpanCount(value: Int) { count = value }
    }

    class StandIn(private val original: Any, private val spans: Int) : Manager(spans), CcStandIn {
        override fun original() = original
        override fun spans() = spans
    }

    class Panel(private val isStuck: Boolean = false) {
        private var manager: Any? = null
        fun getLayoutManager() = manager
        fun setLayoutManager(value: Manager?) { if (!isStuck) manager = value }
    }

    /** Of a changed plugin, with five columns. */
    class Adapter(@JvmField val layoutManager: Manager = Manager(5)) {
        @JvmField var recyclerView: Panel? = null
        fun attach(panel: Panel = Panel()) = panel.also { it.setLayoutManager(layoutManager); recyclerView = it }
        fun manager(): Any = Adapter::class.java.getField("layoutManager").get(this)!!
    }

    private val errors = mutableListOf<Throwable>()
    private val lists = PanelLists { _, original, spans -> StandIn(original, spans) }
    private fun arrange(isOurs: Boolean) = lists.arrange(isOurs) { errors += it }

    @Test fun withoutALayoutTheListKeepsTheManagerItCameWith() {
        val adapter = Adapter()
        val original = adapter.manager()
        lists.add(adapter)
        arrange(false)
        val panel = adapter.attach()
        arrange(false)
        assertSame(original, adapter.manager())
        assertSame(original, panel.getLayoutManager())
        assertEquals(5, adapter.layoutManager.getSpanCount())
        assertEquals(emptyList<Throwable>(), errors)
    }

    @Test fun aLayoutSwitchedOnAndOffReplacesTheManagerAndGivesItBack() {
        val adapter = Adapter()
        val original = adapter.manager()
        lists.add(adapter)
        val panel = adapter.attach()
        arrange(true)
        val made = adapter.manager() as StandIn
        assertSame(original, made.original())
        assertEquals(5, made.spans())
        assertSame(made, panel.getLayoutManager())
        arrange(true)
        assertSame(made, adapter.manager())
        arrange(false)
        assertSame(original, adapter.manager())
        assertSame(original, panel.getLayoutManager())
        assertEquals(emptyList<Throwable>(), errors)
    }

    @Test fun columnsThatChangedInTheMeantimeAreKept() {
        val adapter = Adapter()
        val original = adapter.manager() as Manager
        lists.add(adapter)
        arrange(true)
        (adapter.manager() as Manager).setSpanCount(3)
        arrange(false)
        assertSame(original, adapter.manager())
        assertEquals(3, original.getSpanCount())
    }

    @Test fun aListThatRefusesDoesNotStopTheOthers() {
        val stuck = Adapter()
        val original = stuck.manager()
        stuck.attach(Panel(isStuck = true))
        val adapter = Adapter()
        lists.add(stuck)
        lists.add(adapter)
        arrange(true)
        assertSame(original, stuck.manager())
        assertTrue(adapter.manager() is StandIn)
        assertEquals(1, errors.size)
    }

    class Record(isCard: Boolean, type: Int) {
        private val isCard = isCard
        private val type = type
        fun isCard() = isCard
        fun getType() = type
        fun both() = isCard to type
    }

    @Test fun withoutALayoutTheTilesOfAChangedPluginStayAsTheyAre() {
        val card = Record(true, 77)
        val tile = Record(false, 78)
        val kinds = TileKinds()
        for (record in listOf(card, tile)) kinds.set(record, null)
        assertEquals(true to 77, card.both())
        assertEquals(false to 78, tile.both())
    }

    @Test fun afterALayoutTheTilesAreAgainWhatTheyWere() {
        val card = Record(true, 77)
        val tile = Record(false, CcGrid.TILE)
        val kinds = TileKinds()
        kinds.set(tile, true)
        kinds.set(card, false)
        assertEquals(true to CcGrid.CARD, tile.both())
        assertEquals(false to CcGrid.TILE, card.both())
        // Another layout, in which it is small
        kinds.set(tile, false)
        kinds.set(card, true)
        assertEquals(false to CcGrid.TILE, tile.both())
        kinds.set(tile, null)
        kinds.set(card, null)
        assertEquals(false to CcGrid.TILE, tile.both())
        assertEquals(true to 77, card.both())
    }
}
