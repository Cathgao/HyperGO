package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.telephony.SubscriptionManager
import com.eggfine.hypergo.hook.core.StatusBarConfig

/** Which SIM cards have no signal in the status bar. */
internal object MobileSignalRule {
    /** Whether that depends on the card at all. */
    fun byCard(sb: StatusBarConfig) = sb.mobileHideSim1 || sb.mobileHideSim2 || sb.mobileOnlyDataSim

    /** [slot] counts from 0. [dataSubId] is not above 0 while no card is chosen for data, and then none is left out for it. */
    fun hides(sb: StatusBarConfig, slot: Int, subId: Int, dataSubId: Int): Boolean =
        sb.mobileHideSim1 && slot == 0 || sb.mobileHideSim2 && slot == 1 || sb.mobileOnlyDataSim && dataSubId > 0 && subId != dataSubId

    /**
     * The cards of [subIds] that keep their signal, in the same order. What draws several cards into one icon must
     * choose from these, as the icon container leaves out the view of every other card.
     */
    fun shown(sb: StatusBarConfig, subIds: Collection<Int>, dataSubId: Int, slotOf: (Int) -> Int): List<Int> =
        if (byCard(sb)) subIds.filterNot { hides(sb, slotOf(it), it, dataSubId) } else subIds.toList()

    /** The same for the cards as they are in the phone right now. */
    fun shownNow(sb: StatusBarConfig, subIds: Collection<Int>): List<Int> =
        if (byCard(sb)) shown(sb, subIds, dataSubId(), ::slotOf) else subIds.toList()

    fun slotOf(subId: Int): Int = runCatching { SubscriptionManager.getSlotIndex(subId) }.getOrDefault(-1)

    fun dataSubId(): Int = runCatching { SubscriptionManager.getDefaultDataSubscriptionId() }.getOrDefault(-1)
}
