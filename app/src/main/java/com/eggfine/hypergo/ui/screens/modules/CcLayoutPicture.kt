package com.eggfine.hypergo.ui.screens.modules

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.hook.core.CcEntry
import com.eggfine.hypergo.hook.core.CcLayout
import com.eggfine.hypergo.hook.core.CcPlanner
import com.eggfine.hypergo.hook.core.CcSize
import com.eggfine.hypergo.hook.core.CcSlots

/** What shines through the control centre on the page for its layout. */
internal val CC_BACKDROP = Brush.linearGradient(listOf(Color(0xFF3F5F8E), Color(0xFF4C5A56), Color(0xFF3A4A2C)))

/** The panel of the page for the layout, too small for names, with [devices] on the card for them. What is below the end of the picture is not shown. */
@Composable
internal fun CcLayoutPicture(layout: CcLayout, corner: Int, square: Boolean, devices: Boolean, modifier: Modifier = Modifier.size(60.dp, 74.dp)) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val plan = remember(layout, rtl) {
        CcPlanner.plan(
            layout.cells.map { CcEntry(CcEntry.Place.CARD, UNIT, it.key, CcSize(it.w, it.h)) } + List(TILES) { CcEntry(CcEntry.Place.TILE, UNIT, "$it") },
            layout, UNIT * CcLayout.COLUMNS, UNIT, rtl
        )
    }
    Canvas(modifier.clip(RoundedCornerShape(12.dp)).clearAndSetSemantics {}) {
        drawRect(CC_BACKDROP)
        val margin = size.width * .05f
        val cell = (size.width - 2 * margin) / CcLayout.COLUMNS
        val inset = cell * .06f
        val round = cell / CcSlots.CELL * corner
        for (i in plan.top.indices) {
            val card = layout.cells.getOrNull(i)
            val at = Offset(margin + plan.left[i] * cell / UNIT + inset, margin + plan.top[i] * cell / UNIT + inset)
            val box = Size((plan.right[i] - plan.left[i]) * cell / UNIT - 2 * inset, (plan.bottom[i] - plan.top[i]) * cell / UNIT - 2 * inset)
            drawRoundRect(Color.White.copy(if (card == null) .16f else .32f), at, box, CornerRadius(if (card != null || square) round else box.height / 2))
            if (card == null) continue
            val slots = CcSize(card.w, card.h)
            val unit = box.width / CcSlots.width(slots)
            val count = if (devices && card.key == CcLayout.HOME) CcSlots.room(slots) else layout.shown(card.key).size
            for (slot in CcSlots.place(slots, count)) drawCircle(
                Color.White.copy(.5f), unit * slot.size / 2, at + Offset(unit * slot.x, box.height / 2 + unit * (slot.y - CcSlots.height(slots) / 2))
            )
        }
    }
}

private const val UNIT = 100
private const val TILES = 12
