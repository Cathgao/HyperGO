package com.eggfine.hypergo.alive

import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.WallpaperColors
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.res.Configuration
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.util.Log
import android.view.SurfaceHolder
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Puts an Alive wallpaper behind the lock screen and the home screen. */
class AliveWallpaperService : WallpaperService() {
    private val engines = mutableSetOf<AliveEngine>()

    override fun onCreateEngine(): Engine = AliveEngine()

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        engines.forEach { it.onNight(newConfig) }
    }

    inner class AliveEngine : Engine() {
        private val settings = AliveSettings.of(this@AliveWallpaperService)
        private val stage = AliveStage(this@AliveWallpaperService)
        private val main = Handler(Looper.getMainLooper())
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        private val keyguard = getSystemService(KeyguardManager::class.java)
        private val power = getSystemService(PowerManager::class.java)
        private val audio = getSystemService(AudioManager::class.java)
        private var attached = false
        private val guide = SceneGuide(SystemClock::elapsedRealtime) { keyguard.isKeyguardLocked }
        private val check = Runnable { go(guide.check(), "check") }
        private var colors: WallpaperColors? = null

        private val changes = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            when (key) {
                AliveSchedule.MODE, AliveSchedule.TIMES, AliveSchedule.LIST, AliveSchedule.AT -> followSchedule()
                "wallpaper" -> { series = settings.wallpaper.series; stage.select(settings.wallpaper); follow(); loadColors() }
                AliveSettings.DESIGNS -> settings.wallpaper.takeIf { it.own != null }?.let {
                    stage.select(it)
                    loadColors()
                }
                // Only these are made of what the user can change or download.
                "version" -> if (series == AliveSeries.PHOTO || series == AliveSeries.WORD || series == AliveSeries.FLOWER) {
                    stage.refresh()
                    loadColors()
                }
            }
        }

        private val screen = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    // By the time a broadcast arrives the phone may have changed its mind.
                    Intent.ACTION_SCREEN_OFF -> if (!power.isInteractive) {
                        go(guide.sleep(), "off")
                        followSchedule(watched = false)
                    }
                    Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> if (power.isInteractive) go(guide.wake(), "on")
                }
            }
        }

        private val music = object : AudioManager.AudioPlaybackCallback() {
            override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
                // The list changes a moment before the sound does.
                main.removeCallbacks(checkMusic)
                main.postDelayed(checkMusic, 300L)
            }
        }
        private val checkMusic = Runnable { stage.playing(audio.isMusicActive) }

        private val gravity = AliveTilt(this@AliveWallpaperService, stage)
        @Volatile
        private var series = settings.wallpaper.series

        private val alarms = getSystemService(AlarmManager::class.java)
        private val alarm = AlarmManager.OnAlarmListener { followSchedule() }

        /**
         * Another wallpaper never comes while the user looks at this one. That is why it is asked for when the wallpaper
         * comes and goes, and at the time itself only if the phone happens to be awake with the screen off.
         */
        private fun followSchedule(watched: Boolean = power.isInteractive && engines.any { it.isVisible }) {
            if (isPreview) return
            if (!watched) settings.follow()
            alarms.cancel(alarm)
            val next = settings.schedule.next(LocalDateTime.now()) ?: return
            alarms.set(AlarmManager.RTC, next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() + 1000L, "HyperGoAlive", alarm, main)
        }

        override fun onCreate(holder: SurfaceHolder) {
            super.onCreate(holder)
            engines += this
            onNight(resources.configuration)
            followSchedule(watched = false)
            series = settings.wallpaper.series
            // Bubbles that lie still do not mind how the phone is held.
            stage.onAwake = { if (series == AliveSeries.BUBBLE) if (it) gravity.start() else gravity.stop() }
            stage.select(settings.wallpaper)
            stage.show(if (isPreview) AliveScene.UNLOCKED else if (power.isInteractive) guide.wake() else guide.sleep(), animate = false)
            settings.listen(changes)
            if (!isPreview) {
                registerReceiver(screen, IntentFilter().apply {
                    addAction(Intent.ACTION_SCREEN_OFF)
                    addAction(Intent.ACTION_SCREEN_ON)
                    addAction(Intent.ACTION_USER_PRESENT)
                }, Context.RECEIVER_NOT_EXPORTED)
            }
            loadColors()
        }

        override fun onDestroy() {
            engines -= this
            settings.ignore(changes)
            if (!isPreview) runCatching { unregisterReceiver(screen) }
            runCatching { audio.unregisterAudioPlaybackCallback(music) }
            alarms.cancel(alarm)
            stage.onAwake = {}
            gravity.stop()
            main.removeCallbacksAndMessages(null)
            scope.cancel()
            stage.release()
            super.onDestroy()
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            // The original draws at 1080 pixels and lets the display scale it up. Only system apps may do that:
            // setFixedSize throws here, so the picture has the size of the screen.
            if (attached) stage.detach()
            stage.attach(holder.surface, width, height)
            attached = true
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            stage.detach()
            attached = false
            super.onSurfaceDestroyed(holder)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            // Another engine may still show the wallpaper, as that of the lock screen.
            followSchedule(watched = !visible && power.isInteractive && engines.any { it !== this && it.isVisible })
            stage.visible(visible)
            if (!visible && guide.hide()) stage.letGo(false)
            if (visible && !isPreview && power.isInteractive) go(guide.wake(), "visible")
            follow(visible)
        }

        override fun onCommand(action: String?, x: Int, y: Int, z: Int, extras: Bundle?, resultRequested: Boolean): Bundle? {
            if (!isPreview) when (action) {
                "android.wallpaper.goingtosleep" -> go(guide.sleep(), action)
                "android.wallpaper.wakingup" -> go(guide.wake(), action)
                "android.wallpaper.keyguardgoingaway" -> go(guide.leave(), action)
                SHADE -> shade(x / 10_000f, y, z == 1)
            }
            return super.onCommand(action, x, y, z, extras, resultRequested)
        }

        private var released = false

        /** The notification shade is on its way over the wallpaper, sent by `ShadeWallpaperStrategy`. */
        private fun shade(share: Float, phase: Int, open: Boolean) {
            if (phase == SHADE_FINGER || phase == SHADE_MOVES) stage.pull(share)
            else if (!released || phase == SHADE_AWAY) stage.letGo(open && phase != SHADE_AWAY)
            released = phase != SHADE_FINGER && phase != SHADE_MOVES
            val next = guide.shade(phase != SHADE_AWAY && share > .5f)
            if (next != shown) go(next, "shade")
        }

        override fun onComputeColors(): WallpaperColors? = colors

        fun onNight(configuration: Configuration) =
            stage.dark(configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES)

        private var shown: AliveScene? = null

        private fun go(scene: AliveScene, reason: String) {
            val changed = scene != shown
            if (changed) Log.i("HyperGoAlive", "scene $scene by ${reason.substringAfterLast('.')}")
            shown = scene
            stage.show(scene)
            if (changed && series == AliveSeries.WORD) follow()
            main.removeCallbacks(check)
            if (guide.watching && isVisible) main.postDelayed(check, CHECK_MS)
        }

        /** Listens only to what the chosen wallpaper needs, and only while it is on the screen. */
        private fun follow(visible: Boolean = isVisible) {
            // The stage tells when the bubbles need it.
            if (!visible || series != AliveSeries.BUBBLE) gravity.stop()
            runCatching { audio.unregisterAudioPlaybackCallback(music) }
            if (!visible) return
            when (series) {
                // The words only follow the phone on the lock screen.
                AliveSeries.WORD -> if (shown == AliveScene.KEYGUARD) gravity.start()
                AliveSeries.MUSIC -> {
                    audio.registerAudioPlaybackCallback(music, main)
                    checkMusic.run()
                }
                else -> Unit
            }
        }

        /** The system takes its accent colours from the wallpaper. */
        private fun loadColors() {
            scope.launch {
                val dark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
                val still = AliveSnapshots.take(this@AliveWallpaperService, settings.wallpaper, AliveScene.UNLOCKED, dark, 108, 240)
                    ?: return@launch
                colors = WallpaperColors.fromBitmap(still)
                notifyColorsChanged()
            }
        }
    }

    private companion object {
        /** How often a visible lock screen is asked whether it is still there. */
        const val CHECK_MS = 150L

        /** Comes with how far the shade is open in ten thousandths, a phase, and whether it stays open. */
        const val SHADE = "com.eggfine.hypergo.alive.SHADE"
        const val SHADE_AWAY = 0
        const val SHADE_FINGER = 1
        const val SHADE_MOVES = 2
    }
}
