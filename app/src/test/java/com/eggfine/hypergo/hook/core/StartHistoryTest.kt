package com.eggfine.hypergo.hook.core

import com.eggfine.hypergo.hook.core.StartHistory.End
import com.eggfine.hypergo.hook.core.StartHistory.Start
import com.eggfine.hypergo.hook.core.StartHistory.Traces
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When starts of the system stop HyperGO. A phone that somebody restarts all the time must not. */
class StartHistoryTest {
    private val minute = 60_000L
    private val noon = 1_800_000_000_000L

    /** Plays one start after the other, as a phone would write them down. */
    private inner class Phone(var now: Long = noon) {
        var starts = emptyList<Start>()
        var kernel = 1
        val crashes = ArrayList<Long>()
        val completed = ArrayList<Long>()
        val tombstones = ArrayList<Long>()
        var bootReason = "reboot,userrequested"
        lateinit var begun: StartHistory.Begun

        fun start(): Phone = apply {
            begun = StartHistory.begin(starts, now, "kernel $kernel", Traces(bootReason, crashes.toList(), completed.toList(), tombstones.toList()))
            // As the file has it.
            starts = JSONObject().also { StartHistory.write(it, begun.starts, "OS4") }.let { StartHistory.read(JSONObject(it.toString()), "OS4") }
        }

        /** Runs for [time] after a start. */
        fun run(time: Long) = apply {
            val at = now
            if (time > 30_000) completed += at + 30_000
            if (time >= StartHistory.SETTLED_MS) starts = StartHistory.settled(starts, at, at)
            now += time
        }

        fun crash() = apply {
            crashes += now
            now += 15_000
        }

        fun reboot(reason: String) = apply {
            kernel++
            bootReason = reason
            now += 40_000
        }

        fun softReboot() = apply { now += 15_000 }
    }

    @Test
    fun `three crashes long after the start are too much, two are not`() {
        val phone = Phone().start()
        repeat(2) {
            phone.run(5 * minute).crash().start()
            assertFalse(phone.begun.isTooMuch)
        }
        phone.run(5 * minute).crash().start()
        assertTrue(phone.begun.isTooMuch)
        assertEquals(3, phone.begun.crashes)
        assertEquals("all of them had lasted", 0, phone.begun.failed)
    }

    @Test
    fun `crashes far apart are not too much`() {
        val phone = Phone().start()
        repeat(20) {
            phone.run(16 * minute).crash().start()
            assertFalse(phone.begun.isTooMuch)
        }
    }

    @Test
    fun `a crash is too old at the end of the time`() {
        fun crashes(age: Long) = StartHistory.begin(
            listOf(Start(noon - 90 * minute, isSettled = true, end = End.CRASHED, endedAt = noon - age), Start(noon - minute)), noon, "", Traces()
        ).crashes
        assertEquals(1, crashes(StartHistory.CRASH_WINDOW_MS - 1))
        assertEquals(0, crashes(StartHistory.CRASH_WINDOW_MS))
        assertEquals(1, crashes(0))
        assertEquals("the clock went back", 0, crashes(-1))
    }

    @Test
    fun `starts that do not last count without any proof`() {
        val phone = Phone().start()
        repeat(2) {
            phone.run(20_000).softReboot().start()
            assertFalse(phone.begun.isTooMuch)
        }
        phone.run(20_000).softReboot().start()
        assertTrue(phone.begun.isTooMuch)
        assertEquals(3, phone.begun.failed)
    }

    @Test
    fun `a phone that hangs and is forced to restart`() {
        val phone = Phone().start()
        repeat(3) { phone.run(minute).reboot("reboot,longkey").start() }
        assertTrue(phone.begun.isTooMuch)
    }

    @Test
    fun `the reason of the first start does not excuse the soft restarts after it`() {
        val phone = Phone().reboot("reboot,userrequested").start()
        repeat(3) { phone.run(20_000).softReboot().start() }
        assertTrue(phone.begun.isTooMuch)
    }

    @Test
    fun `somebody restarts the phone again and again`() {
        for (reason in listOf("reboot,userrequested", "shutdown,userrequested")) for (time in listOf(20_000L, minute, 3 * minute)) {
            val phone = Phone().start()
            repeat(12) {
                phone.run(time).reboot(reason).start()
                assertFalse("$reason after $time", phone.begun.isTooMuch)
                assertEquals(0, phone.begun.failed + phone.begun.crashes)
            }
        }
    }

    @Test
    fun `somebody restarts only the system again and again`() {
        for (time in listOf(minute, 3 * minute)) {
            val phone = Phone().start()
            repeat(12) {
                phone.run(time).softReboot().start()
                assertFalse("after $time", phone.begun.isTooMuch)
            }
        }
    }

    @Test
    fun `a soft restart that native code may have caused counts when the start did not last`() {
        val phone = Phone().start()
        repeat(3) {
            phone.run(minute).tombstones += phone.now
            phone.softReboot().start()
        }
        assertTrue(phone.begun.isTooMuch)
    }

    @Test
    fun `restarts in between do not hide the crashes`() {
        val phone = Phone().start()
        repeat(3) {
            phone.run(3 * minute).crash().start()
            phone.run(3 * minute).reboot("reboot,userrequested").start()
        }
        assertTrue(phone.begun.isTooMuch)
        assertEquals(3, phone.begun.crashes)
    }

    @Test
    fun `an unknown reason alone does not count once the start lasted`() {
        val phone = Phone().start()
        repeat(12) {
            phone.run(3 * minute).reboot("kernel_panic").start()
            assertFalse(phone.begun.isTooMuch)
        }
    }

    @Test
    fun `an old crash of the system does not count for a later start`() {
        val phone = Phone().start().run(3 * minute).crash().start()
        repeat(5) { phone.run(3 * minute).softReboot().start() }
        assertEquals(1, phone.begun.crashes)
        assertEquals(1, phone.starts.count { it.end == End.CRASHED })
    }

    @Test
    fun `one start that lasted clears those that did not`() {
        val phone = Phone().start()
        repeat(2) { phone.run(20_000).softReboot().start() }
        phone.run(StartHistory.SETTLED_MS).softReboot().start()
        repeat(2) { phone.run(20_000).softReboot().start() }
        assertEquals(2, phone.begun.failed)
        assertFalse(phone.begun.isTooMuch)
    }

    @Test
    fun `the clock is set back`() {
        val phone = Phone().start()
        repeat(2) { phone.run(3 * minute).crash().start() }
        phone.now -= 24 * 60 * minute
        phone.start()
        assertFalse(phone.begun.isTooMuch)
        repeat(5) { phone.run(3 * minute).reboot("reboot,userrequested").start() }
        assertEquals(0, phone.begun.crashes)
        assertFalse(phone.begun.isTooMuch)
    }

    @Test
    fun `a phone whose clock is wrong at every start`() {
        val phone = Phone(now = 20_000L)
        phone.crashes += listOf(noon - minute, noon - 2 * minute)
        repeat(12) {
            phone.now = 20_000L
            phone.start()
            // It is right before two minutes are over.
            phone.starts = StartHistory.settled(phone.starts, 20_000L, noon + it * 60 * minute)
            phone.kernel++
            phone.bootReason = "cold,powerkey"
            assertFalse(phone.begun.isTooMuch)
        }
    }

    @Test
    fun `an update of the system starts over`() {
        val state = JSONObject()
        StartHistory.write(state, List(3) { Start(noon - it, end = End.CRASHED, endedAt = noon) }, "OS4.0.1")
        assertEquals(3, StartHistory.read(state, "OS4.0.1").size)
        assertEquals(0, StartHistory.read(state, "OS4.0.2").size)
        val phone = Phone().start().run(3 * minute).reboot("reboot,recovery-update").start()
        assertEquals(0, phone.begun.failed + phone.begun.crashes)
    }

    @Test
    fun `the file of an older version`() {
        fun old(vararg boots: Long) = JSONObject().put("boots", JSONArray(boots.toList())).put("paused", JSONObject().put("com.miui.home", JSONObject()))
        fun begin(state: JSONObject) = StartHistory.begin(StartHistory.read(state, "OS4"), noon, "kernel", Traces("reboot,userrequested"))
        assertFalse(begin(old()).isTooMuch)
        assertFalse(begin(JSONObject()).isTooMuch)
        assertFalse(begin(old(noon - 3 * minute, noon - minute)).isTooMuch)
        assertTrue(begin(old(noon - 5 * minute, noon - 3 * minute, noon - minute)).isTooMuch)
        assertFalse("too long ago", begin(old(noon - 25 * minute, noon - 24 * minute, noon - 23 * minute)).isTooMuch)
        val state = old(noon)
        StartHistory.write(state, StartHistory.read(state, "OS4"), "OS4")
        assertFalse(state.has("boots"))
        assertTrue("what is paused stays so", state.getJSONObject("paused").has("com.miui.home"))
        assertEquals(1, StartHistory.read(state, "OS4").size)
    }

    @Test
    fun `an older version ran in between`() {
        val state = JSONObject()
        StartHistory.write(state, listOf(Start(noon - 60 * minute, "kernel", isSettled = true)), "OS4")
        state.put("boots", JSONArray(listOf(noon - minute)))
        assertEquals(listOf(noon - 60 * minute, noon - minute), StartHistory.read(state, "OS4").map { it.at })
    }

    @Test
    fun `only as many as needed are kept`() {
        val phone = Phone().start()
        repeat(40) { phone.run(3 * minute).softReboot().start() }
        assertEquals(12, phone.starts.size)
    }

    @Test
    fun `the times in the names of the files`() {
        val names = listOf(
            "system_server_crash@1800000000000.txt.gz", "system_server_crash@1800000000001.lost", "system_server_watchdog@1800000000002.txt",
            "system_server_pre_watchdog@1800000000003.txt.gz", "system_server_wtf@1800000000004.txt.gz", "system_app_crash@1800000000005.txt",
            "drop12.tmp", "system_server_crash@.txt", "@5.txt", ""
        )
        assertEquals(listOf(noon, noon + 1, noon + 2), StartHistory.entryTimes(names, "system_server_crash", "system_server_watchdog"))
    }
}
