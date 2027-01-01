package com.eggfine.hypergo.ui

import android.app.Application
import com.eggfine.hypergo.BuildConfig
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.Announcement
import com.eggfine.hypergo.data.Announcements
import com.eggfine.hypergo.data.AppVersion
import com.eggfine.hypergo.data.HyperGoPreferences
import com.eggfine.hypergo.data.Project
import com.eggfine.hypergo.data.UpdateChecker
import com.eggfine.hypergo.data.UpdateDownload
import com.eggfine.hypergo.data.UpdateDownloader
import com.eggfine.hypergo.data.UpdateException
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What HyperGO tells about itself: newer versions, announcements, its stars, and the request for support. */
internal class ProjectNews(
    private val app: Application,
    private val scope: CoroutineScope,
    private val localState: MutableStateFlow<HyperGoUiState>,
    private val prefs: HyperGoPreferences,
    private val searchPauseMs: Long = SEARCH_PAUSE_MS,
    private val newestVersion: suspend (onReached: () -> Unit) -> AppVersion? = UpdateChecker::newestVersion
) {
    fun setUpdateCheckEnabled(enabled: Boolean) {
        prefs.updateCheckEnabled = enabled
        localState.value = localState.value.copy(updateCheckEnabled = enabled)
        if (enabled) checkForUpdate()
        showAnnouncements()
        checkForAnnouncements()
    }

    /** With `null` they go with the update check again. */
    fun setAnnouncementsEnabled(enabled: Boolean?) {
        prefs.announcementsChoice = enabled
        showAnnouncements()
        checkForAnnouncements()
    }

    /** Whenever the app comes to the front: it may have been in the background for days. */
    fun refreshNews() {
        showAnnouncements()
        checkForAnnouncements()
        countDayOfUse()
    }

    private fun showAnnouncements() {
        localState.value = localState.value.copy(
            announcementsChoice = prefs.announcementsChoice,
            announcements = knownAnnouncements(prefs),
            seenAnnouncements = prefs.seenAnnouncements
        )
    }

    private var announcementsJob: Job? = null

    /** Asks GitHub every few hours at most. Without an answer everything stays as it is. */
    fun checkForAnnouncements() {
        val sinceLastCheck = System.currentTimeMillis() - prefs.lastAnnouncementCheck
        if (!prefs.announcementsEnabled || sinceLastCheck in 0..PROJECT_AGE_MS || announcementsJob?.isActive == true) return
        announcementsJob = scope.launch {
            prefs.announcements = Project.announcements(
                onReached = { prefs.lastAnnouncementCheck = System.currentTimeMillis() }
            ) ?: return@launch
            showAnnouncements()
        }
    }

    /** For the page with all of them. */
    fun markAnnouncementsSeen() {
        scope.launch {
            // Wait until the page covers the home screen, so that its card does not vanish in view.
            delay(PAGE_TRANSITION_MS)
            markSeen { true }
        }
    }

    /** Closes the card on the home page. What is older and was not shown is no news any more either. */
    fun dismissAnnouncement(shown: Announcement) = markSeen { it.id == shown.id || it.date < shown.date }

    private fun markSeen(isSeen: (Announcement) -> Boolean) {
        // Turned off there are none to see, which says nothing about those seen before.
        if (!localState.value.announcementsEnabled) return
        val before = localState.value.seenAnnouncements
        // Those that are gone from the file need no memory.
        val seen = localState.value.announcements.filter { it.id in before || isSeen(it) }.map { it.id }.toSet()
        if (seen == before) return
        prefs.seenAnnouncements = seen
        localState.value = localState.value.copy(seenAnnouncements = seen)
    }

    private fun countDayOfUse() {
        val today = LocalDate.now().toEpochDay()
        val request = prefs.supportRequest.usedOn(today)
        if (request != prefs.supportRequest) prefs.supportRequest = request
        localState.value = localState.value.copy(asksForSupport = request.isDue(today))
    }

    /** [again] asks once more after a while; who has helped, or was asked twice, is left in peace. */
    fun answerSupportRequest(again: Boolean) {
        val request = prefs.supportRequest
        prefs.supportRequest = if (again) request.later(LocalDate.now().toEpochDay()) else request.never()
        localState.value = localState.value.copy(asksForSupport = false)
    }

    /** The home page does not offer the version [tag] any more, or with `null` whatever there is. */
    fun ignore(tag: String?) {
        cancelUpdateDownload()
        prefs.ignoredUpdate = tag
        localState.value = localState.value.copy(ignoredUpdate = tag)
        // What was downloaded of an ignored one is still there as long as this can be undone.
        if (wantedVersion != null) findDownloadedUpdate()
    }

    fun removeIgnoredDownload() {
        if (localState.value.newestVersion != null && wantedVersion == null) UpdateDownloader.clean(app, null)
    }

    private val wantedVersion: AppVersion? get() = localState.value.run { newestVersion?.takeIf { it.tag != ignoredUpdate } }

    private var downloadJob: Job? = null

    /** Downloads the newer version and opens the installer with it. */
    fun downloadUpdate() {
        val update = localState.value.newestVersion ?: return
        if (localState.value.updateDownload is UpdateDownload.Running) return
        // On the about page. Whoever wants it after all sees on the home page how far it is.
        if (wantedVersion == null) ignore(null)
        val previous = downloadJob
        showDownload(UpdateDownload.Running(0, 0))
        downloadJob = scope.launch {
            // Two of them would write into the same file.
            previous?.cancelAndJoin()
            try {
                UpdateDownloader.download(app, update) { done, total ->
                    showDownload(UpdateDownload.Running(done, total))
                }
                showDownload(UpdateDownload.Ready)
                installUpdate()
            } catch (e: UpdateException) {
                showDownload(UpdateDownload.Failed(e.reasonRes))
            }
        }
    }

    /** What is there already stays for the next attempt. */
    fun cancelUpdateDownload() {
        downloadJob?.cancel()
        showDownload(UpdateDownload.None)
    }

    fun installUpdate() {
        val update = localState.value.newestVersion ?: return
        if (!UpdateDownloader.install(app, update)) {
            showDownload(UpdateDownload.Failed(R.string.update_failed_installer))
        }
    }

    private fun showDownload(download: UpdateDownload) {
        localState.value = localState.value.copy(updateDownload = download)
    }

    /** Offers what was downloaded before the app was closed, and removes files of other versions. */
    fun findDownloadedUpdate() {
        val update = wantedVersion
        scope.launch(Dispatchers.IO) {
            UpdateDownloader.clean(app, update)
            if (update == null || !UpdateDownloader.isReady(app, update)) return@launch
            withContext(Dispatchers.Main) {
                if (localState.value.updateDownload == UpdateDownload.None) showDownload(UpdateDownload.Ready)
            }
        }
    }

    /** Asks GitHub at most once a day. Without an answer everything stays as it is. */
    fun checkForUpdate() {
        val sinceLastCheck = System.currentTimeMillis() - prefs.lastUpdateCheck
        if (!prefs.updateCheckEnabled || sinceLastCheck in 0 until UPDATE_CHECK_INTERVAL_MS) return
        askForNewest()
    }

    /** Asks GitHub because the user wants to know. An automatic check under way will tell them as well. */
    fun searchForUpdate() {
        localState.value = localState.value.copy(updateSearch = UpdateSearch.RUNNING)
        askForNewest()
    }

    private var searchJob: Job? = null
    private var askedAt: Long? = null

    private fun askForNewest() {
        if (searchJob?.isActive == true) return
        searchJob = scope.launch {
            // GitHub soon stops answering somebody who taps again and again.
            askedAt?.let { delay(it + searchPauseMs - System.nanoTime() / 1_000_000) }
            askedAt = System.nanoTime() / 1_000_000
            val newest = newestVersion { prefs.lastUpdateCheck = System.currentTimeMillis() }
            if (newest == null) {
                // Nobody waits for the answer to an automatic check.
                if (localState.value.updateSearch == UpdateSearch.RUNNING) {
                    localState.value = localState.value.copy(updateSearch = UpdateSearch.FAILED)
                }
                return@launch
            }
            prefs.knownUpdate = newest.tag
            val before = localState.value.newestVersion
            localState.value = localState.value.copy(newestVersion = knownUpdate(prefs), updateSearch = UpdateSearch.DONE)
            if (localState.value.newestVersion != before) {
                cancelUpdateDownload()
                findDownloadedUpdate()
            }
        }
    }

    /** For the about page; asks at most every few hours, and never when HyperGO may not look for updates. */
    fun refreshStars() {
        val known = prefs.stars
        localState.value = localState.value.copy(stars = known)
        val age = System.currentTimeMillis() - prefs.starsReadAt
        if (!prefs.updateCheckEnabled || known != null && age in 0..PROJECT_AGE_MS) return
        scope.launch {
            val stars = Project.stars() ?: return@launch
            prefs.stars = stars
            localState.value = localState.value.copy(stars = stars)
        }
    }

    companion object {
        /** What GitHub says about the project, its stars and announcements, is good for this long. */
        private const val PROJECT_AGE_MS = 6 * 60 * 60_000L
        private const val UPDATE_CHECK_INTERVAL_MS = 24 * 60 * 60 * 1000L
        private const val SEARCH_PAUSE_MS = 10_000L

        // Not members, as the first state needs these two before there is a ProjectNews.

        /** What the last check found, if it is newer than this version. */
        fun knownUpdate(prefs: HyperGoPreferences): AppVersion? = prefs.knownUpdate
            ?.let(AppVersion::parse)
            ?.takeIf { it.isUpdateFor(AppVersion.current) }

        fun knownAnnouncements(prefs: HyperGoPreferences): List<Announcement> = prefs.announcements?.takeIf { prefs.announcementsEnabled }
            ?.let { Announcements.parse(it, BuildConfig.VERSION_CODE, LocalDate.now()) }.orEmpty()
    }
}
