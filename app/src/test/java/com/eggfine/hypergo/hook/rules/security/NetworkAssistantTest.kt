package com.eggfine.hypergo.hook.rules.security

import com.eggfine.hypergo.ui.HyperGoSubPage.*
import com.eggfine.hypergo.ui.pagesOf
import org.junit.Assert.*
import org.junit.Test

class NetworkAssistantTest {
    @Test fun realUsageUpdatesAreKept() {
        assertFalse(isPromotionUpdate("updateOverseaTraffic", Void.TYPE))
        assertFalse(isPromotionUpdate("updateOverSeaTraffic", Void.TYPE))
        assertTrue(isPromotionUpdate("updateOverseaListItem", Void.TYPE))
        assertFalse(isPromotionUpdate("updateOverseaListItem", Boolean::class.java))
    }

    @Test fun diagnosticsLinkBothStrategies() {
        assertEquals(listOf(ADS, PERMISSIONS), pagesOf("security_center_network_assistant"))
        assertEquals(listOf(NOTIF_CONTROL_CENTER), pagesOf("cellular_detail_fiveg"))
    }
}
