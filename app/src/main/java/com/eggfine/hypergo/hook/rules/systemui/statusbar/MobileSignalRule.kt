package com.eggfine.hypergo.hook.rules.systemui.statusbar

import com.eggfine.hypergo.hook.core.StatusBarConfig

/** Which SIM cards have no signal in the status bar. */
internal object MobileSignalRule {
    /** Whether that depends on the card at all. */
    fun byCard(sb: StatusBarConfig) = sb.mobileHideSim1 || sb.mobileHideSim2 || sb.mobileOnlyDataSim

    /** [slot] counts from 0. [dataSubId] is not above 0 while no card is chosen for data, and then none is left out for it. */
    fun hides(sb: StatusBarConfig, slot: Int, subId: Int, dataSubId: Int): Boolean =
        sb.mobileHideSim1 && slot == 0 || sb.mobileHideSim2 && slot == 1 || sb.mobileOnlyDataSim && dataSubId > 0 && subId != dataSubId
}
