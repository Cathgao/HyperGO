package com.eggfine.hypergo.hook.rules.systemui

import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.RestartScope
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class LockKeypadTest {
    private val keys = List(10) { "key$it" }
    private val rows = listOf<Array<String?>>(
        arrayOf("key1", "key2", "key3"), arrayOf("key4", "key5", "key6"), arrayOf("key7", "key8", "key9"), arrayOf(null, "key0", "verify")
    )

    private fun digits(rows: List<Array<String?>>) = LockKeypad.read(rows, keys)?.map { keys.indexOf(it) }

    @Test
    fun `every digit is there once however it is shuffled`() {
        val orders = List(500) { LockKeypad.order(true, Random(it.toLong())) }
        for (order in orders) assertEquals((0..9).toList(), order.sorted())
        // Each digit gets everywhere.
        for (place in 0..9) assertEquals(10, orders.map { it[place] }.toSet().size)
    }

    @Test
    fun `turned off the usual order comes back`() {
        val shuffled = LockKeypad.order(true, Random(1))
        assertEquals(LockKeypad.USUAL, digits(rows))
        LockKeypad.replace(rows, LockKeypad.USUAL.map { keys[it] }, shuffled.map { keys[it] })
        assertEquals(shuffled, digits(rows))
        LockKeypad.replace(rows, shuffled.map { keys[it] }, LockKeypad.order(false, Random(2)).map { keys[it] })
        assertEquals(LockKeypad.USUAL, digits(rows))
    }

    @Test
    fun `a row that two grids share is changed once, and the other buttons stay`() {
        val last = arrayOf<String?>(null, "key0", "delete")
        val order = listOf(2, 3, 1, 4, 5, 6, 7, 8, 0, 9)
        LockKeypad.replace(rows + rows.take(3) + listOf(last), LockKeypad.USUAL.map { keys[it] }, order.map { keys[it] })
        assertEquals(order, digits(rows))
        assertArrayEquals(arrayOf(null, "key9", "verify"), rows[3])
        assertArrayEquals(arrayOf(null, "key9", "delete"), last)
    }

    @Test
    fun `a pad with other keys is left alone`() {
        assertNull(digits(rows.dropLast(1)))
        assertNull(digits(rows + listOf(arrayOf("key1"))))
        assertNull(LockKeypad.read(rows, keys.dropLast(1)))
    }

    @Test
    fun `it is off at first and needs the system interface to restart`() {
        val entry = SettingCatalog.entries.single { it.titleRes == R.string.shuffle_lock_screen_keypad }
        assertEquals(RestartScope.SYSTEM_UI, entry.scope)
        val switch = entry.switch!!
        assertFalse(switch.isOn(ConfigSnapshot()))
        assertTrue(switch.turn(ConfigSnapshot(), true).system.security.lockScreenShufflePin)
    }
}
