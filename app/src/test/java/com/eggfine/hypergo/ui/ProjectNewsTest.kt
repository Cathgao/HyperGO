package com.eggfine.hypergo.ui

import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.AppVersion
import com.eggfine.hypergo.data.HyperGoPreferences
import com.eggfine.hypergo.data.SupportRequest
import com.eggfine.hypergo.data.UpdateDownload
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
    private var onGitHub: AppVersion? = null
    private val news = ProjectNews(app, CoroutineScope(Dispatchers.Unconfined), state, prefs, searchPauseMs = 0) { onGitHub }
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
        onGitHub = AppVersion.parse("v999.0.0")
        news.searchForUpdate()
        assertEquals("v999.0.0", ProjectNews.knownUpdate(prefs)?.tag)
        news.setUpdateCheckEnabled(false)
        assertNull(state.value.update)
        news.setUpdateCheckEnabled(true)
        assertEquals("v999.0.0", state.value.update?.tag)
        news.ignore("v999.0.0")
        assertNull(state.value.update)
        onGitHub = AppVersion.parse("v999.0.1")
        news.searchForUpdate()
        assertEquals("v999.0.1", state.value.update?.tag)
    }

    @Test
    fun `an ignored version is still offered on the about page, and ignoring it can be undone`() {
        onGitHub = AppVersion.parse("v999.0.0")
        news.searchForUpdate()
        news.ignore("v999.0.0")
        assertEquals("v999.0.0", prefs.ignoredUpdate)
        news.searchForUpdate()
        assertNull(state.value.update)
        assertEquals("v999.0.0", state.value.newestVersion?.tag)
        news.ignore(null)
        assertNull(prefs.ignoredUpdate)
        assertEquals("v999.0.0", state.value.update?.tag)
    }

    @Test
    fun `asking for a new version works without the automatic check and says what came of it`() {
        news.setUpdateCheckEnabled(false)
        news.searchForUpdate()
        assertEquals(UpdateSearch.FAILED, state.value.updateSearch)
        onGitHub = AppVersion.current
        news.searchForUpdate()
        assertEquals(UpdateSearch.DONE, state.value.updateSearch)
        assertNull(state.value.newestVersion)
        onGitHub = AppVersion.parse("v999.0.0")
        news.searchForUpdate()
        assertEquals("v999.0.0", state.value.newestVersion?.tag)
        // The home page stays as the user wants it.
        assertNull(state.value.update)
    }

    @Test
    fun `an automatic check that fails says nothing unless the user asked meanwhile`() {
        prefs.lastUpdateCheck = 0
        news.checkForUpdate()
        assertEquals(UpdateSearch.NONE, state.value.updateSearch)
        val answer = CompletableDeferred<AppVersion?>()
        var asked = 0
        val slow = ProjectNews(app, CoroutineScope(Dispatchers.Unconfined), state, prefs, searchPauseMs = 0) { asked++; answer.await() }
        slow.checkForUpdate()
        assertEquals(UpdateSearch.NONE, state.value.updateSearch)
        slow.searchForUpdate()
        assertEquals(UpdateSearch.RUNNING, state.value.updateSearch)
        answer.complete(null)
        assertEquals(UpdateSearch.FAILED, state.value.updateSearch)
        assertEquals(1, asked)
    }

    @Test
    fun `asking again at once waits a moment`() {
        val job = Job()
        var asked = 0
        val news = ProjectNews(app, CoroutineScope(Dispatchers.Unconfined + job), state, prefs, searchPauseMs = 60_000) { asked++; null }
        news.searchForUpdate()
        assertEquals(UpdateSearch.FAILED, state.value.updateSearch)
        news.searchForUpdate()
        assertEquals(UpdateSearch.RUNNING, state.value.updateSearch)
        assertEquals(1, asked)
        job.cancel()
    }

    @Test
    fun `a download from the about page is also on the home page`() {
        val found = HyperGoUiState(newestVersion = AppVersion.parse("v999.0.0"), updateCheckEnabled = false)
        assertNull(found.update)
        for (download in listOf(UpdateDownload.Running(1, 2), UpdateDownload.Ready, UpdateDownload.Failed(R.string.update_failed_network))) {
            assertEquals("v999.0.0", found.copy(updateDownload = download).update?.tag)
        }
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
