package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.net.Uri
import android.os.CancellationSignal
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.os.UserHandle
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.WeatherValues

/**
 * The weather for the texts of the status bar, as the weather app of Xiaomi (`com.miui.weather2`) last had it. That app only
 * answers the system, SystemUI among it, and the clocks of the lock screen ask it in the same way.
 *
 * It is read on a thread of its own: when the app says that something changed, and every half hour besides that, both only
 * while the screen is on. Without a text that needs it nothing runs.
 *
 * Verified against weather 18.0.1.4 (the provider and its columns) and `com.miui.clock.utils.DataUtils` in SystemUI of
 * HyperOS 4.0.6 and 4.0.10 (what it asks for). Main thread only.
 */
internal object WeatherSource {
    private val main = Handler(Looper.getMainLooper())
    private val followers = HashMap<Any, () -> Unit>()
    private var reader: Reader? = null
    private var weather: WeatherValues? = null
    private var weatherAt = 0L

    /**
     * What is known by now. [onChange] is called whenever that is something else, until [release]. To be asked with every
     * minute, as a value that is too old only goes then.
     */
    fun follow(context: Context, owner: Any, onChange: () -> Unit): WeatherValues? {
        followers[owner] = onChange
        val now = SystemClock.elapsedRealtime()
        // The call may never come back. What was known is too old by now, and another reader gets to try.
        if (reader?.isStuck == true && now - weatherAt > KEEP_MS) drop()
        if (reader == null) {
            weatherAt = now
            reader = Reader(context.applicationContext ?: context).also { it.start() }
        }
        return weather
    }

    fun release(owner: Any) {
        followers.remove(owner) ?: return
        // Turning the phone or a new theme makes another status bar, which should not have to begin without it.
        main.removeCallbacks(stopUnused)
        main.postDelayed(stopUnused, LINGER_MS)
    }

    private val stopUnused = Runnable {
        if (followers.isEmpty()) drop()
    }

    private fun drop() {
        reader?.stop()
        reader = null
        weather = null
    }

    private fun publish(from: Reader, values: WeatherValues?) {
        if (from !== reader) return
        weatherAt = SystemClock.elapsedRealtime()
        if (values == weather) return
        weather = values
        followers.values.toList().forEach { it() }
    }

    /** Everything but [start], [stop] and [isStuck] belongs to its own thread. */
    private class Reader(private val context: Context) {
        /** The weather app has not answered for far longer than it should take. Main thread only. */
        var isStuck = false
            private set

        private val thread = HandlerThread("HyperGO-weather", Process.THREAD_PRIORITY_BACKGROUND).apply { start() }
        private val handler = Handler(thread.looper)
        private val power = context.getSystemService(PowerManager::class.java)

        private var pace = WeatherPace()
        private var own: Context = context
        private var isObserving = false
        private var wasTold = false
        private var known: WeatherValues? = null
        private var knownAt = 0L

        private val read = Runnable { readNow() }

        private val observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) {
                // The first of several counts, or an app that never stops reporting would never be read.
                if (wasTold) return
                wasTold = true
                schedule()
            }
        }

        private val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == USER_SWITCHED) switchUser()
                schedule()
            }
        }

        fun start() {
            handler.post {
                val filter = IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(USER_SWITCHED) }
                runCatching { context.registerReceiver(receiver, filter, null, handler, Context.RECEIVER_NOT_EXPORTED) }
                switchUser()
                schedule()
            }
        }

        fun stop() {
            handler.post {
                handler.removeCallbacks(read)
                runCatching { context.unregisterReceiver(receiver) }
                stopObserving()
                thread.quitSafely()
            }
        }

        /** SystemUI runs once for all users, but each has a weather app of their own. */
        private fun switchUser() {
            stopObserving()
            own = contextOfCurrentUser()
            pace = WeatherPace()
            wasTold = false
            keep(null)
        }

        private fun contextOfCurrentUser(): Context = runCatching {
            val id = ReflectHelper.invokeStaticMethod(ActivityManager::class.java, "getCurrentUser") as? Int ?: return context
            if (id == Process.myUid() / UIDS_PER_USER) return context
            context.javaClass.getMethod("createContextAsUser", UserHandle::class.java, Int::class.javaPrimitiveType)
                .invoke(context, UserHandle.getUserHandleForUid(id * UIDS_PER_USER), 0) as Context
        }.getOrDefault(context)

        private fun observe() {
            if (isObserving) return
            // Refused for as long as there is no weather app.
            isObserving = runCatching { own.contentResolver.registerContentObserver(ALL, true, observer) }.isSuccess
        }

        private fun stopObserving() {
            if (isObserving) runCatching { own.contentResolver.unregisterContentObserver(observer) }
            isObserving = false
        }

        private fun schedule() {
            val now = SystemClock.elapsedRealtime()
            val delay = if (wasTold) minOf(pace.afterChange(now), pace.untilDue(now)) else pace.untilDue(now)
            handler.removeCallbacks(read)
            handler.postDelayed(read, delay)
        }

        private fun readNow() {
            // ACTION_SCREEN_ON makes up for it.
            if (power?.isInteractive == false) return
            observe()
            val told = wasTold
            wasTold = false
            val answer = runCatching { queryInTime() }
            val now = SystemClock.elapsedRealtime()
            val values = answer.getOrNull()?.values
            val result = when {
                answer.getOrNull() == null -> WeatherPace.Result.FAILED
                values != known -> WeatherPace.Result.NEW
                else -> WeatherPace.Result.SAME
            }
            HookLogger.debug { "event=weather_read result=$result told=$told reason=${answer.exceptionOrNull()?.javaClass?.simpleName}" }
            pace.onRead(now, result, told)
            // It may only be busy; what it said before is good for a while.
            if (result != WeatherPace.Result.FAILED) keep(values) else if (now - knownAt > KEEP_MS) keep(null)
            schedule()
        }

        private fun keep(values: WeatherValues?) {
            known = values
            knownAt = SystemClock.elapsedRealtime()
            main.post { publish(this, values) }
        }

        private class Answer(val values: WeatherValues?)

        private fun queryInTime(): Answer? {
            val cancel = CancellationSignal()
            val late = Runnable {
                isStuck = true
                // The app is free to ignore it, so nothing relies on this.
                cancel.cancel()
            }
            main.postDelayed(late, TIMEOUT_MS)
            try {
                return query(cancel)
            } finally {
                main.removeCallbacks(late)
                // There as well, or it could overtake the one that is just running.
                main.post { isStuck = false }
            }
        }

        /** Null while the app does not answer, for one because its terms have not been accepted. */
        private fun query(cancel: CancellationSignal): Answer? =
            // Unstable: if the app ends in the middle of it, SystemUI does not go with it.
            own.contentResolver.acquireUnstableContentProviderClient(ALL)?.use { client ->
                client.query(STORED, null, null, null, null, cancel)?.use { cursor ->
                    if (!cursor.moveToFirst()) return@use Answer(null)
                    Answer(WeatherValues.of { name ->
                        cursor.getColumnIndex(name).takeIf { it >= 0 && !cursor.isNull(it) }?.let(cursor::getString)
                    })
                }
            }
    }

    private val ALL: Uri = Uri.parse("content://weather")

    /** The number says how new it has to be. The clocks of the lock screen use this one, for what the app has stored. */
    private val STORED: Uri = Uri.parse("content://weather/actualWeatherData/1")

    private const val USER_SWITCHED = "android.intent.action.USER_SWITCHED"
    private const val UIDS_PER_USER = 100_000
    private const val TIMEOUT_MS = 10_000L
    private const val LINGER_MS = 5 * 60_000L
    private const val KEEP_MS = 2 * 60 * 60_000L
}
