package com.eggfine.hypergo.utils

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.Handler
import android.os.Looper

/**
 * Gives pictures back that only the app itself needs. With an Alive wallpaper in use the process goes on for as long
 * as the phone runs, and whatever a page has cached would stay with it.
 */
object IdleMemory : Application.ActivityLifecycleCallbacks {
    private const val PAUSE_MS = 60_000L

    private val handler by lazy { Handler(Looper.getMainLooper()) }
    private val hidden = LinkedHashSet<() -> Unit>()
    private val closed = LinkedHashSet<() -> Unit>()
    private var started = 0
    private var alive = 0

    private val release = Runnable {
        if (started > 0) return@Runnable
        val actions = synchronized(this) { if (alive > 0) hidden.toList() else hidden + closed }
        actions.forEach { it() }
    }

    /** Runs [action] each time the app has been out of sight for a minute. */
    @Synchronized
    fun whenHidden(action: () -> Unit) {
        hidden += action
    }

    /** Like [whenHidden], but only once no page is left that may still show what is given back. */
    @Synchronized
    fun whenClosed(action: () -> Unit) {
        closed += action
    }

    private fun schedule() {
        handler.removeCallbacks(release)
        if (started == 0) handler.postDelayed(release, PAUSE_MS)
    }

    override fun onActivityCreated(activity: Activity, state: Bundle?) {
        alive++
    }

    override fun onActivityStarted(activity: Activity) {
        started++
        schedule()
    }

    override fun onActivityStopped(activity: Activity) {
        started--
        schedule()
    }

    override fun onActivityDestroyed(activity: Activity) {
        alive--
        schedule()
    }

    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
}
