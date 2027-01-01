package com.eggfine.hypergo.ui.preview

import com.eggfine.hypergo.hook.core.FiveGaStyle
import com.eggfine.hypergo.hook.core.StatusBarCatalog
import com.eggfine.hypergo.hook.core.StatusBarConfig
import org.junit.Assert.assertEquals
import org.junit.Test

class NetworkTypeLabelTest {
    private fun named(index: Int, name: String) = StatusBarConfig(
        mobileCustomTypeEnabled = true,
        mobileCustomTypeNames = StatusBarCatalog.defaultMobileTypeNames.toMutableList().also { it[index] = name }
    )

    @Test
    fun `an empty name of 5G shows nothing, as in the status bar`() {
        assertEquals("", resolve5GLabel(named(10, "")))
        assertEquals("NR", resolve5GLabel(named(10, "NR")))
        assertEquals("5G", resolve5GLabel(named(10, "").copy(mobileCustomTypeEnabled = false)))
    }

    @Test
    fun `the sample of 5GA stays`() {
        assertEquals("5GA", resolve5GLabel(StatusBarConfig(fiveGa = FiveGaStyle(enabled = true))))
    }
}
