package com.eggfine.hypergo.hook.rules.systemui.notifcc

import org.junit.Assert.*
import org.junit.Test

class FiveGAccessTest {
    class Phone {
        var available = true
        var broken = false
        var on = false
        var writes = 0
        fun isFiveGCapable() = available
        fun isUserFiveGEnabled(): Boolean { check(!broken); return on }
        fun setUserFiveGEnabled(value: Boolean) { writes++; on = value }
        companion object {
            val phone = Phone()
            @JvmStatic fun getDefault() = phone
        }
    }

    class ReadOnly {
        fun isFiveGCapable() = true
        fun isUserFiveGEnabled() = true
        companion object { @JvmStatic fun getDefault() = ReadOnly() }
    }

    @Test(expected = NoSuchMethodException::class)
    fun missingWriterRejectsTheWholeInterface() {
        FiveGAccess.resolve(ReadOnly::class.java)
    }

    @Test fun noWritesAfterFailedReadOrLossOfCapability() {
        val radio = FiveGAccess.resolve(Phone::class.java)
        val phone = Phone.phone
        assertEquals(false, radio.read())
        radio.change(true)
        radio.change(true)
        assertTrue(phone.on)
        assertEquals(1, phone.writes)
        phone.broken = true
        assertNull(radio.read())
        radio.change(null)
        phone.broken = false
        phone.available = false
        assertNull(radio.read())
        radio.change(false)
        assertEquals(1, phone.writes)
    }
}
