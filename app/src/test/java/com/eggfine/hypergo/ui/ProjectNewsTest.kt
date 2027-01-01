package com.eggfine.hypergo.ui

import com.eggfine.hypergo.data.HyperGoPreferences
import com.eggfine.hypergo.data.SupportRequest
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectNewsTest {
    private val app = FakeApp()
    private val prefs = HyperGoPreferences(app).apply {
        // Asked just now, so that no test reaches for the network.
        lastUpdateCheck = System.currentTimeMillis()
        lastAnnouncementCheck = System.currentTimeMillis()
    }
    private val state = MutableStateFlow(HyperGoUiState())
    private val news = ProjectNews(app, CoroutineScope(Dispatchers.Unconfined), state, prefs)
    private val today = LocalDate.now()

    private fun announce(vararg daysAgo: Pair<String, Long>) {
        prefs.announcements = daysAgo.joinToString(prefix = """{"announcements": [""", postfix = "]}") { (id, days) ->
            """{"id": "$id", "date": "${today.minusDays(days)}", "title": {"en": "Title"}, "text": {"en": "Text"}}"""
        }
    }

    @Test
    fun `a version is offered unless it is old, ignored or not asked for`() {
        assertNull(ProjectNews.knownUpdate(prefs))
        prefs.knownUpdate = "v0.0.1"
        assertNull(ProjectNews.knownUpdate(prefs))
        prefs.knownUpdate = "v999.0.0"
        assertEquals("v999.0.0", ProjectNews.knownUpdate(prefs)?.tag)
        news.setUpdateCheckEnabled(false)
        assertNull(state.value.update)
        news.setUpdateCheckEnabled(true)
        assertEquals("v999.0.0", state.value.update?.tag)
        news.ignoreUpdate()
        assertNull(state.value.update)
        assertNull(ProjectNews.knownUpdate(prefs))
        prefs.knownUpdate = "v999.0.1"
        assertEquals("v999.0.1", ProjectNews.knownUpdate(prefs)?.tag)
    }

    @Test
    fun `closing the card is about what it showed and what is older, and forgets what is gone`() {
        announce("new" to 1, "shown" to 2, "old" to 3)
        prefs.seenAnnouncements = setOf("gone")
        news.refreshNews()
        news.dismissAnnouncement(state.value.announcements.single { it.id == "shown" })
        assertEquals(setOf("shown", "old"), state.value.seenAnnouncements)
        assertEquals(setOf("shown", "old"), prefs.seenAnnouncements)
    }

    @Test
    fun `turned off there are no announcements, and those seen before stay seen`() {
        announce("a" to 1)
        prefs.seenAnnouncements = setOf("a")
        news.refreshNews()
        val shown = state.value.announcements.single()
        news.setAnnouncementsEnabled(false)
        assertEquals(emptyList<Any>(), state.value.announcements)
        news.dismissAnnouncement(shown)
        assertEquals(setOf("a"), prefs.seenAnnouncements)
        news.setAnnouncementsEnabled(null)
        assertEquals(listOf("a"), state.value.announcements.map { it.id })
        assertEquals(setOf("a"), state.value.seenAnnouncements)
    }

    @Test
    fun `an answer to the request for support is remembered`() {
        prefs.supportRequest = SupportRequest(daysUsed = SupportRequest.DAYS_OF_USE - 1, lastDay = today.toEpochDay() - 1)
        news.refreshNews()
        assertTrue(state.value.asksForSupport)
        news.answerSupportRequest(again = true)
        assertFalse(state.value.asksForSupport)
        news.refreshNews()
        assertFalse(state.value.asksForSupport)
    }
}
