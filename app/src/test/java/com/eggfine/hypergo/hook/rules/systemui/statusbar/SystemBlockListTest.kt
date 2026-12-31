package com.eggfine.hypergo.hook.rules.systemui.statusbar

import com.eggfine.hypergo.hook.core.StatusBarConfig
import org.junit.Assert.assertEquals
import org.junit.Test

class SystemBlockListTest {
    /** Stands for `MiuiIconManagerUtils`. */
    @Suppress("unused")
    class Lists {
        companion object {
            @JvmField val RIGHT_BLOCK_LIST = arrayListOf("nfc", "headset")
        }
    }

    @Test
    fun `an icon that is hidden and shown again was never hidden by the system`() {
        val tuner = IconTunerAndOrderStrategy()
        fun bySystem() = IconTunerAndOrderStrategy.systemRightBlockList(Lists::class.java)
        val untouched = listOf("nfc", "headset")
        assertEquals(untouched, bySystem())

        tuner.applyStaticBlockLists(Lists::class.java, StatusBarConfig(hiddenStatusBarSlots = setOf("bluetooth", "nfc")))
        assertEquals(listOf("nfc", "headset", "bluetooth"), Lists.RIGHT_BLOCK_LIST)
        assertEquals(untouched, bySystem())

        tuner.applyStaticBlockLists(Lists::class.java, StatusBarConfig())
        assertEquals(untouched, Lists.RIGHT_BLOCK_LIST)
        assertEquals(untouched, bySystem())
    }
}
