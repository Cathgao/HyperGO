package com.eggfine.hypergo.hook.rules.framework

import org.junit.Assert.*
import org.junit.Test

class FreeformPackagesTest {
    @Test fun allLauncherPackagesAreEligibleWithoutChangingTheSystemList() {
        val original = arrayListOf("vendor.app", "vendor.app/.Window")
        assertSame(original, mergeFreeformPackages(original, emptySet()))
        val result = mergeFreeformPackages(original, linkedSetOf("vendor.app", "landscape.game", "portrait.app"))
        assertEquals(listOf("vendor.app", "vendor.app/.Window", "landscape.game", "portrait.app"), result)
        assertEquals(listOf("vendor.app", "vendor.app/.Window"), original)
    }
}
