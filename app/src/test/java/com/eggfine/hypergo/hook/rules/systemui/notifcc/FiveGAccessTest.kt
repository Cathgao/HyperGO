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

    class DualSimPhone {
        var available = true
        var dataSlot = 1
        var simCount = 2
        var dual = true
        val slots = mutableListOf(true, false)
        val brokenSlots = mutableSetOf<Int>()
        val writes = mutableListOf<Pair<Int, Boolean>>()
        var singleWrites = 0

        fun isFiveGCapable() = available
        fun getPhoneCount() = simCount
        fun isDualNrSupported() = dual
        fun isUserFiveGEnabled(): Boolean = slots[dataSlot]
        fun isUserFiveGEnabled(slotId: Int): Boolean {
            check(slotId !in brokenSlots) { "slot $slotId read failed" }
            return slots[slotId]
        }
        fun setUserFiveGEnabled(value: Boolean) {
            singleWrites++
            slots[dataSlot] = value
        }
        fun setUserFiveGEnabled(value: Boolean, slotId: Int) {
            writes += slotId to value
            slots[slotId] = value
        }

        companion object {
            var phone = DualSimPhone()
            @JvmStatic fun getDefault() = phone
        }
    }

    @Test fun dualSimToggleAffectsBothSlotsWhenNonDataAllowed() {
        DualSimPhone.phone = DualSimPhone().apply {
            dataSlot = 1
            slots[0] = true
            slots[1] = false
        }
        val radio = FiveGAccess.resolve(
            DualSimPhone::class.java,
            dataSlotProvider = { DualSimPhone.phone.dataSlot }
        )

        // Turning ON enables the data slot; non-data slot is already ON.
        radio.change(true, disableNonDataSimFiveG = false)
        assertEquals(listOf(true, true), DualSimPhone.phone.slots)
        assertEquals(listOf(1 to true), DualSimPhone.phone.writes)
        assertEquals(0, DualSimPhone.phone.singleWrites)

        // Turning OFF disables BOTH slots.
        DualSimPhone.phone.writes.clear()
        radio.change(false, disableNonDataSimFiveG = false)
        assertEquals(listOf(false, false), DualSimPhone.phone.slots)
        assertEquals(listOf(1 to false, 0 to false), DualSimPhone.phone.writes)

        // Turning ON again enables BOTH slots.
        DualSimPhone.phone.writes.clear()
        radio.change(true, disableNonDataSimFiveG = false)
        assertEquals(listOf(true, true), DualSimPhone.phone.slots)
        assertEquals(listOf(1 to true, 0 to true), DualSimPhone.phone.writes)
    }

    @Test fun disableNonDataSimFiveGKeepsSecondaryOffRegardlessOfToggle() {
        DualSimPhone.phone = DualSimPhone().apply {
            dataSlot = 1
            slots[0] = true
            slots[1] = false
        }
        val radio = FiveGAccess.resolve(
            DualSimPhone::class.java,
            dataSlotProvider = { DualSimPhone.phone.dataSlot }
        )

        // Toggle ON while non-data 5G is disabled: data turns ON, non-data turns OFF.
        radio.change(true, disableNonDataSimFiveG = true)
        assertEquals(listOf(false, true), DualSimPhone.phone.slots)
        assertEquals(listOf(1 to true, 0 to false), DualSimPhone.phone.writes)

        // Toggle OFF while non-data 5G is disabled: data turns OFF, non-data stays OFF.
        DualSimPhone.phone.writes.clear()
        radio.change(false, disableNonDataSimFiveG = true)
        assertEquals(listOf(false, false), DualSimPhone.phone.slots)
        assertEquals(listOf(1 to false), DualSimPhone.phone.writes)

        // Even if data is already OFF and non-data somehow became ON, clicking OFF clears non-data.
        DualSimPhone.phone.writes.clear()
        DualSimPhone.phone.slots[0] = true
        radio.change(false, disableNonDataSimFiveG = true)
        assertEquals(listOf(false, false), DualSimPhone.phone.slots)
        assertEquals(listOf(0 to false), DualSimPhone.phone.writes)
    }

    @Test fun otherSimStaysOffWhereOnlyOneCanHaveFiveG() {
        DualSimPhone.phone = DualSimPhone().apply {
            dataSlot = 1
            dual = false
            slots[0] = false
            slots[1] = false
        }
        val radio = FiveGAccess.resolve(
            DualSimPhone::class.java,
            dataSlotProvider = { DualSimPhone.phone.dataSlot }
        )

        radio.change(true)
        assertEquals(listOf(1 to true), DualSimPhone.phone.writes)

        // Turning it off still reaches a slot that was left on.
        DualSimPhone.phone.slots[0] = true
        DualSimPhone.phone.writes.clear()
        radio.change(false)
        assertEquals(listOf(1 to false, 0 to false), DualSimPhone.phone.writes)
    }

    @Test fun invalidDataSlotFallsBackToSingleArgSetter() {
        DualSimPhone.phone = DualSimPhone().apply {
            dataSlot = 1
            slots[0] = true
            slots[1] = false
        }
        val radio = FiveGAccess.resolve(
            DualSimPhone::class.java,
            dataSlotProvider = { -1 }
        )
        radio.change(true, disableNonDataSimFiveG = true)
        assertEquals(listOf(true, true), DualSimPhone.phone.slots)
        assertEquals(1, DualSimPhone.phone.singleWrites)
        assertTrue(DualSimPhone.phone.writes.isEmpty())
    }

    @Test fun failedNonDataSlotReadDoesNotWriteThatSlot() {
        DualSimPhone.phone = DualSimPhone().apply {
            dataSlot = 1
            slots[0] = true
            slots[1] = false
            brokenSlots += 0
        }
        val failures = mutableListOf<Throwable>()
        val radio = FiveGAccess.resolve(
            DualSimPhone::class.java,
            dataSlotProvider = { DualSimPhone.phone.dataSlot },
            onFailure = { failures += it }
        )
        radio.change(true, disableNonDataSimFiveG = true)
        assertEquals(listOf(1 to true), DualSimPhone.phone.writes)
        assertEquals(1, failures.size)
        assertEquals("slot 0 read failed", failures.single().message)
    }

    @Test fun emptySecondarySlotIsSkippedCompletely() {
        DualSimPhone.phone = DualSimPhone().apply {
            dataSlot = 1
            slots[0] = true
            slots[1] = false
        }
        val radio = FiveGAccess.resolve(
            DualSimPhone::class.java,
            dataSlotProvider = { DualSimPhone.phone.dataSlot },
            hasIccCardProvider = { slot -> slot == 1 }
        )

        radio.change(true, disableNonDataSimFiveG = true)
        assertEquals(listOf(true, true), DualSimPhone.phone.slots)
        assertEquals(listOf(1 to true), DualSimPhone.phone.writes)

        DualSimPhone.phone.writes.clear()
        DualSimPhone.phone.slots[0] = false
        radio.change(true, disableNonDataSimFiveG = false)
        // Data slot already true; empty slot 0 must not be touched even when non-data 5G is allowed.
        assertEquals(listOf(false, true), DualSimPhone.phone.slots)
        assertTrue(DualSimPhone.phone.writes.isEmpty())
    }
}
