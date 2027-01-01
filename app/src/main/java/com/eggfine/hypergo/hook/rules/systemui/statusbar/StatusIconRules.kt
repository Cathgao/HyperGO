package com.eggfine.hypergo.hook.rules.systemui.statusbar

import com.eggfine.hypergo.hook.core.RowItem
import com.eggfine.hypergo.hook.core.RowZone
import com.eggfine.hypergo.hook.core.StatusBarCatalog
import com.eggfine.hypergo.hook.core.StatusBarConfig

/** Which status icons show, and in which order. The preview and System UI both ask here. */
internal object StatusIconRules {
    val SYSTEM_ORDER get() = StatusBarCatalog.systemIconOrder

    /** [slots] from the start to the end of the status bar. [systemOrder] is null until it is known. */
    fun <T> arranged(
        slots: List<T>,
        systemOrder: List<String>?,
        sb: StatusBarConfig,
        isVisible: (T) -> Boolean = { true },
        nameOf: (T) -> String
    ): List<T> {
        val inSystem = systemOrder.orEmpty().withIndex().associate { it.value to it.index }
        val result = if (sb.hasIconOrder && sb.effectiveIconOrder.isNotEmpty()) {
            val order = sb.effectiveIconOrder.withIndex().associate { it.value to it.index }
            slots.sortedBy { slot ->
                val name = nameOf(slot)
                val rank = order[name] ?: (sb.effectiveIconOrder.size + (inSystem[name] ?: 0))
                if (sb.iconCustomOrderEnabled && sb.iconAutoMoveInvisible && !isVisible(slot)) rank - 10_000 else rank
            }
        } else if (systemOrder != null) {
            slots.sortedBy { inSystem[nameOf(it)] ?: Int.MAX_VALUE }
        } else {
            slots
        }
        if (!sb.wifiSwapMobile || sb.dualRowEnabled) return result
        val wifi = result.indexOfFirst { nameOf(it) == "wifi" }
        val mobile = result.indexOfFirst { nameOf(it) == "mobile" }
        if (wifi < 0 || mobile < 0) return result
        return result.toMutableList().apply {
            this[wifi] = result[mobile]
            this[mobile] = result[wifi]
        }
    }

    /** The icons next to the clock, in a single row. */
    fun leftSlots(sb: StatusBarConfig): Set<String> =
        if (sb.leftContainerEnabled) sb.leftContainerSlots - sb.leftContainerBlockSlots else emptySet()

    /** What the system settings hide only stays away from the icons that the system places itself, at the top right. */
    fun isPlacedByHyperGo(sb: StatusBarConfig, slot: String): Boolean {
        if (!sb.dualRowEnabled) return slot in leftSlots(sb)
        val item = if (slot in RowItem.ICON_SLOTS) slot else RowItem.Icon.OTHERS
        return RowZone.entries.any { it != RowZone.TOP_RIGHT && item in sb.dualRowLayout.iconSlots(it) }
    }

    /** Whether the system settings keep [slot] away from a place where it could show otherwise. */
    fun isHiddenBySystem(sb: StatusBarConfig, slot: String, hiddenBySystem: Set<String>, inControlCenter: Boolean): Boolean =
        !sb.ignoreSysIconHide && slot in hiddenBySystem &&
            if (inControlCenter) slot !in StatusBarCatalog.neverInControlCenter else !isPlacedByHyperGo(sb, slot)

    /** How many of [slots] show in the status bar or in Control Center once they have something to say. */
    fun countShown(sb: StatusBarConfig, slots: List<String>, hiddenBySystem: Set<String>, inControlCenter: Boolean): Int {
        val hidden = if (inControlCenter) sb.hiddenControlCenterSlots + StatusBarCatalog.neverInControlCenter else sb.hiddenStatusBarSlots
        return slots.count { it !in hidden && !isHiddenBySystem(sb, it, hiddenBySystem, inControlCenter) }
    }

    /** The icons out of [active] that can be seen, from the start to the end. */
    fun shown(
        sb: StatusBarConfig,
        active: Set<String>,
        hiddenBySystem: Set<String>,
        systemOrder: List<String> = SYSTEM_ORDER
    ): List<String> {
        val merged = if (sb.compoundIconEnabled) sb.compoundIconPriority.ifEmpty { StatusBarCatalog.defaultCompoundPriority } else emptyList()
        val winner = if (sb.compoundIconEnabled) CompoundIcon.pick(sb, hiddenBySystem) { it in active } else null
        return arranged(active.toList(), systemOrder, sb) { it }.filter { slot ->
            isShown(sb, slot, hiddenBySystem) && slot !in sb.slotsInFusedIcon && (slot !in merged || slot == winner)
        }
    }

    /** Whether the user hides [slot] in the status bar. The group on the left shows all that was put there. */
    fun isHidden(sb: StatusBarConfig, slot: String): Boolean =
        slot in sb.hiddenStatusBarSlots && (sb.dualRowEnabled || slot !in leftSlots(sb))

    private fun isShown(sb: StatusBarConfig, slot: String, hiddenBySystem: Set<String>): Boolean =
        !isHidden(sb, slot) && (sb.ignoreSysIconHide || slot !in hiddenBySystem || isPlacedByHyperGo(sb, slot))
}
