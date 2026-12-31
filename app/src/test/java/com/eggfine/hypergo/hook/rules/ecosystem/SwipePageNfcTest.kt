package com.eggfine.hypergo.hook.rules.ecosystem

import org.junit.Assert.*
import org.junit.Test

class SwipePageNfcTest {
    private class Phone(override var isOn: Boolean = false, val allows: Boolean = true) : SwipePageNfc.Device<String> {
        var asked = 0
        val reloaded = mutableListOf<String>()
        private var whenOn: () -> Unit = {}
        private var pendingOff: (() -> Unit)? = null

        override fun turnOn(whenOn: () -> Unit): Boolean {
            asked++
            this.whenOn = whenOn
            return allows
        }

        override fun turnOffLater(then: () -> Unit) { pendingOff = then }
        override fun keepOn() { pendingOff = null }
        override fun reload(page: String) { reloaded += page }

        fun getsOn() { isOn = true; whenOn() }
        fun waits() { pendingOff?.let { it(); isOn = false }; pendingOff = null }
    }

    @Test fun pageIsMadeAnewOnceNfcIsOn() {
        // #81: the page looked before NFC was on, and kept saying that it is off.
        val phone = Phone()
        val nfc = SwipePageNfc(phone)
        nfc.onShown("page")
        assertEquals(emptyList<String>(), phone.reloaded)
        phone.getsOn()
        assertEquals(listOf("page"), phone.reloaded)

        nfc.onHidden("page", comesBack = true)
        phone.waits()
        assertTrue("making it anew must not turn NFC off", phone.isOn)
        nfc.onShown("page again")
        phone.getsOn()
        assertEquals("and must not repeat", listOf("page"), phone.reloaded)
        assertEquals(1, phone.asked)

        nfc.onHidden("page again", comesBack = false)
        assertTrue(phone.isOn)
        phone.waits()
        assertFalse(phone.isOn)
    }

    @Test fun comingBackInTimeKeepsNfcOn() {
        val phone = Phone()
        val nfc = SwipePageNfc(phone)
        nfc.onShown("page")
        phone.getsOn()
        nfc.onHidden("page", comesBack = false)
        nfc.onShown("page")
        phone.waits()
        assertTrue(phone.isOn)
        nfc.onHidden("page", comesBack = false)
        phone.waits()
        assertFalse("NFC was off before the first visit", phone.isOn)
    }

    @Test fun pausingWithoutLeavingDoesNotKeepNfcOnForever() {
        // A dialog over the page resumes it twice, and it is stopped once.
        val phone = Phone()
        val nfc = SwipePageNfc(phone)
        nfc.onShown("page")
        phone.getsOn()
        nfc.onShown("page")
        nfc.onHidden("page", comesBack = false)
        phone.waits()
        assertFalse(phone.isOn)
    }

    @Test fun nfcThatWasOnStaysOn() {
        val phone = Phone(isOn = true)
        val nfc = SwipePageNfc(phone)
        nfc.onShown("page")
        nfc.onHidden("page", comesBack = false)
        phone.waits()
        assertTrue(phone.isOn)
        assertEquals(0, phone.asked)
        assertEquals(emptyList<String>(), phone.reloaded)
    }

    @Test fun leavingBeforeNfcIsOnDoesNotReload() {
        val phone = Phone()
        val nfc = SwipePageNfc(phone)
        nfc.onShown("page")
        nfc.onHidden("page", comesBack = false)
        phone.getsOn()
        assertEquals(emptyList<String>(), phone.reloaded)
        phone.waits()
        assertFalse(phone.isOn)
    }

    @Test fun refusedByTheSystem() {
        val phone = Phone(allows = false)
        val nfc = SwipePageNfc(phone)
        nfc.onShown("page")
        phone.getsOn() // by hand, in the system settings
        assertEquals(emptyList<String>(), phone.reloaded)
        nfc.onHidden("page", comesBack = false)
        phone.waits()
        assertTrue(phone.isOn)
    }
}
