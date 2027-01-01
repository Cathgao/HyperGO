package com.eggfine.hypergo.hook.rules.systemui.statusbar

import com.eggfine.hypergo.hook.rules.systemui.statusbar.AlarmIconRule.Answer
import org.junit.Assert.assertEquals
import org.junit.Test

class AlarmIconRuleTest {
    private val hour = 3_600_000L
    private val now = 1_800_000_000_000L

    private fun at(ringsAt: Long?, hours: Int = 1, isSet: Boolean = true, now: Long = this.now) =
        AlarmIconRule.at(now, isSet, ringsAt, hours)

    @Test
    fun `a far alarm is hidden and looked at again when its time comes`() {
        val ringsAt = now + 62 * 60_000L
        val hidden = at(ringsAt)
        assertEquals(Answer(false, now + 2 * 60_000L), hidden)
        assertEquals("then it stays until something else changes", Answer(true), at(ringsAt, now = hidden.nextLookAt!!))
    }

    @Test
    fun `the limit itself is close enough`() {
        assertEquals(Answer(false, now + 1), at(now + hour + 1))
        assertEquals(Answer(true), at(now + hour))
        assertEquals(Answer(true), at(now + hour - 1))
        assertEquals(Answer(false, now + 1), at(now + 24 * hour + 1, hours = 24))
        assertEquals(Answer(true), at(now + 24 * hour, hours = 24))
    }

    @Test
    fun `an alarm that is ringing or over does not hide the icon`() {
        assertEquals(Answer(true), at(now))
        assertEquals(Answer(true), at(now - hour))
    }

    @Test
    fun `another time, alarm or clock counts at once`() {
        val ringsAt = now + 3 * hour
        assertEquals(Answer(false, now + hour), at(ringsAt, hours = 2))
        assertEquals(Answer(true), at(ringsAt, hours = 3))
        assertEquals(Answer(false, now + 7 * hour), at(now + 8 * hour))
        assertEquals("the clock was set back", Answer(false, ringsAt - hour), at(ringsAt, now = now - 5 * hour))
    }

    @Test
    fun `nothing is timed without an alarm, a limit or a known time`() {
        assertEquals(Answer(false), at(now + 8 * hour, isSet = false))
        assertEquals(Answer(true), at(now + 8 * hour, hours = 0))
        assertEquals(Answer(false), at(now + 8 * hour, hours = 0, isSet = false))
        assertEquals(Answer(true), AlarmIconRule.at(now, true, null, 1, isTimeKnown = false))
    }

    @Test
    fun `the icon does not come back for a moment when the last alarm is deleted`() {
        assertEquals(Answer(false), at(null))
        assertEquals("without a limit the system decides", Answer(true), at(null, hours = 0))
    }
}
