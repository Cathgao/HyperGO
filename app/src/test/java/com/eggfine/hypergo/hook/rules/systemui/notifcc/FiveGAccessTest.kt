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

    class LazyPhone {
        var on = false
        var writes = 0
        fun isFiveGCapable() = true
        fun isUserFiveGEnabled() = on
        fun setUserFiveGEnabled(value: Boolean) { writes++; on = value }
        companion object {
            var defaultCalls = 0
            var ready = false
            val phone = LazyPhone()
            @JvmStatic fun getDefault(): LazyPhone {
                defaultCalls++
                check(ready) { "Context not ready" }
                return phone
            }
        }
    }

    @Test fun resolveDefersGetDefaultUntilFirstUseAndCachesInstance() {
        LazyPhone.defaultCalls = 0
        LazyPhone.ready = false
        LazyPhone.phone.on = false
        LazyPhone.phone.writes = 0

        val radio = FiveGAccess.resolve(LazyPhone::class.java)
        assertEquals(0, LazyPhone.defaultCalls)

        assertNull(radio.read())
        assertEquals(1, LazyPhone.defaultCalls)
        radio.change(true)
        assertEquals(0, LazyPhone.phone.writes)

        LazyPhone.ready = true
        assertEquals(false, radio.read())
        assertEquals(3, LazyPhone.defaultCalls)
        radio.change(true)
        assertTrue(LazyPhone.phone.on)
        assertEquals(1, LazyPhone.phone.writes)
        assertEquals(3, LazyPhone.defaultCalls)
    }

    @Test fun aFailedReadIsReportedWithItsRealCause() {
        val failures = mutableListOf<Throwable>()
        LazyPhone.ready = false
        val lazy = FiveGAccess.resolve(LazyPhone::class.java) { failures += it }
        assertTrue(failures.isEmpty())
        assertNull(lazy.read())
        assertEquals("Context not ready", failures.single().message)
        LazyPhone.ready = true
        assertNotNull(lazy.read())
        assertEquals(1, failures.size)

        // A phone without 5G is not a failure.
        val phone = Phone.phone
        phone.available = false
        assertNull(FiveGAccess.resolve(Phone::class.java) { failures += it }.read())
        phone.available = true
        assertEquals(1, failures.size)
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
