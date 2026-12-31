package com.eggfine.hypergo.ui.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageNoticeTest {
    private fun notice(problem: PageProblem?) = PageNotice(title = "$problem", problem = problem)

    @Test
    fun `what has to be solved first is shown, in any order`() {
        val all = PageProblem.entries.map(::notice)
        assertEquals(PageProblem.NOT_INSTALLED, mostUrgent(all)?.problem)
        assertEquals(PageProblem.NOT_INSTALLED, mostUrgent(all.reversed())?.problem)
        assertEquals(PageProblem.NOT_IN_SCOPE, mostUrgent(listOf(notice(PageProblem.NOT_WORKING), notice(PageProblem.NOT_IN_SCOPE)))?.problem)
    }

    @Test
    fun `notices about other settings are no problems`() {
        assertNull(mostUrgent(emptyList()))
        assertNull(mostUrgent(listOf(notice(null))))
        assertEquals(PageProblem.NOT_WORKING, mostUrgent(listOf(notice(null), notice(PageProblem.NOT_WORKING)))?.problem)
    }
}
