package com.eggfine.hypergo.ui.screens.statusbar

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.eggfine.hypergo.hook.core.DualRowLayout
import com.eggfine.hypergo.hook.core.RowItem
import com.eggfine.hypergo.hook.core.RowZone
import org.junit.Assert.assertEquals
import org.junit.Test

class DualRowDropTest {
    private val text = RowItem.Text("1")
    private val wifi = RowItem.Icon("wifi")
    private val mobile = RowItem.Icon("mobile")
    private val layout = DualRowLayout(
        mapOf(
            RowZone.TOP_LEFT to listOf(RowItem.Clock, text, RowItem.Notifications),
            RowZone.TOP_RIGHT to listOf(wifi, mobile, RowItem.Battery)
        ),
        mapOf("1" to "{HH:mm}")
    ).normalized()

    /** Two chips in a line, and one below. */
    private val chips = listOf(Rect(0f, 0f, 40f, 20f), Rect(46f, 0f, 90f, 20f), Rect(0f, 26f, 40f, 46f))

    @Test
    fun `chips are counted line by line`() {
        assertEquals(0, chipsBefore(chips, Offset(10f, 10f)))
        assertEquals(1, chipsBefore(chips, Offset(30f, 10f)))
        assertEquals(2, chipsBefore(chips, Offset(200f, 10f)))
        assertEquals(2, chipsBefore(chips, Offset(10f, 30f)))
        assertEquals(3, chipsBefore(chips, Offset(200f, 60f)))
        assertEquals(1, chipsBefore(listOf(null, chips[1]), Offset(200f, 10f)))
    }

    @Test
    fun `the place shown is the one the item gets`() {
        for (item in listOf(text, RowItem.Clock, wifi, RowItem.Battery, RowItem.Notifications)) {
            for (zone in RowZone.entries) for (index in 0..4) {
                val place = layout.placeOf(item, zone, index)!!
                val moved = layout.moved(item, zone, index)
                assertEquals(moved.zoneOf(item), place.zone)
                val items = moved.items(place.zone)
                assertEquals(place.next, items.getOrNull(items.indexOf(item) + 1))
            }
        }
        assertEquals(DropPlace(RowZone.TOP_LEFT, RowItem.Clock), layout.placeOf(text, RowZone.TOP_LEFT, 0))
    }

    @Test
    fun `an item that cannot be there goes to the other side`() {
        assertEquals(RowZone.TOP_LEFT, layout.placeOf(RowItem.Notifications, RowZone.TOP_RIGHT, 0)?.zone)
        assertEquals(RowZone.BOTTOM_RIGHT, layout.placeOf(RowItem.Battery, RowZone.BOTTOM_LEFT, 0)?.zone)
    }

    @Test
    fun `the line is between two chips, behind the last one, or at the start`() {
        val empty = Rect(8f, 100f, 200f, 120f)
        assertEquals(Offset(43f, 10f), insertionLine(chips[1], chips[2], empty, 6f))
        assertEquals(Offset(43f, 36f), insertionLine(null, chips[2], empty, 6f))
        assertEquals(Offset(11f, 110f), insertionLine(null, null, empty, 6f))
    }
}
