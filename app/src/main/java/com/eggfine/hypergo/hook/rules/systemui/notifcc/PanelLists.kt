package com.eggfine.hypergo.hook.rules.systemui.notifcc

import com.eggfine.hypergo.ccapi.CcStandIn
import com.eggfine.hypergo.hook.core.ReflectHelper
import java.util.Collections
import java.util.WeakHashMap

/**
 * The layout managers of the lists in the control centre. A list has the one from here only while there is a layout, and
 * otherwise the very one that it came with: that of a changed plugin may have columns, a direction or a class of its own.
 *
 * @param make a [CcStandIn] for the original of an adapter, with the columns of the original
 */
internal class PanelLists(private val make: (adapter: Any, original: Any, spans: Int) -> Any) {
    private val adapters: MutableSet<Any> = Collections.newSetFromMap(WeakHashMap())

    /** The adapter need not have its list yet. */
    fun add(adapter: Any) {
        adapters += adapter
    }

    /** @param isOurs whether there is a layout now */
    fun arrange(isOurs: Boolean, failed: (Throwable) -> Unit) {
        for (adapter in adapters.toList()) runCatching { arrange(adapter, isOurs) }.onFailure(failed)
    }

    private fun arrange(adapter: Any, isOurs: Boolean) {
        val now = checkNotNull(ReflectHelper.getFieldValue<Any>(adapter, MANAGER)) { "no $MANAGER" }
        if (now is CcStandIn == isOurs) return
        val spans = checkNotNull(ReflectHelper.invokeMethod(now, "getSpanCount") as? Int) { "no columns" }
        val next = if (now is CcStandIn) now.original() else make(adapter, now, spans)
        // The panel may have got other columns in the meantime, as that of a foldable does.
        if (now is CcStandIn && spans != now.spans()) ReflectHelper.invokeMethod(next, "setSpanCount", spans)
        ReflectHelper.getFieldValue<Any>(adapter, "recyclerView")?.let { list ->
            ReflectHelper.invokeMethod(list, "setLayoutManager", next)
            check(ReflectHelper.invokeMethod(list, "getLayoutManager") === next) { "the list kept its layout manager" }
        }
        check(ReflectHelper.setFieldValue(adapter, MANAGER, next)) { "$MANAGER not set" }
    }

    private companion object {
        const val MANAGER = "layoutManager"
    }
}

/** Which tiles are cards, or are none, only because the layout says so. */
internal class TileKinds {
    private class Kind(val isCard: Any?, val type: Any?)

    private val originals = WeakHashMap<Any, Kind>()

    /** Makes the tile of [record] a card or a small tile. Without a layout, [isCard] is null and it is again what it was. */
    fun set(record: Any, isCard: Boolean?) {
        if (isCard == null) {
            put(record, originals.remove(record) ?: return)
            return
        }
        val now = ReflectHelper.invokeMethod(record, "isCard")
        if (now == isCard) return
        originals.getOrPut(record) { Kind(now, ReflectHelper.invokeMethod(record, "getType")) }
        put(record, Kind(isCard, if (isCard) CcGrid.CARD else CcGrid.TILE))
    }

    private fun put(record: Any, kind: Kind) {
        ReflectHelper.setFieldValue(record, "isCard", kind.isCard)
        ReflectHelper.setFieldValue(record, "type", kind.type)
    }
}
