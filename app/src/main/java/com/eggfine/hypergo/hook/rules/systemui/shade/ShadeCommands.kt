package com.eggfine.hypergo.hook.rules.systemui.shade

import android.app.WallpaperManager
import android.content.Context
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.SystemClock

/**
 * Tells our Alive wallpaper how far the shade is open, as Flyme tells its own. The window manager passes this on only while
 * the shade window counts as the one that stands on the wallpaper, for which [ShadeWallpaperStrategy] sets a flag.
 *
 * Each command says everything there is to know, since any of them may get lost: how far the shade is open in ten
 * thousandths, one of the phases in [CommandPace], and whether it is going to stay open. After the finger let go the phase
 * stays the same while the share goes on to its end.
 */
internal class ShadeCommands(looper: Looper) : Handler.Callback {
    private val handler = Handler(looper, this)
    private val pace = CommandPace()

    @Volatile
    private var context: Context? = null

    @Volatile
    private var token: IBinder? = null

    /** Counted on the worker, and read for the log. */
    @Volatile
    var sent = 0
        private set

    @Volatile
    var lost = 0
        private set

    private var place = 0
    private var state = 0
    private val isOn: Boolean get() = token != null

    fun begin(context: Context, token: IBinder?) {
        handler.removeMessages(REPEAT)
        this.context = context
        this.token = token
        sent = 0
        lost = 0
        pace.reset()
    }

    fun tell(open: Float, phase: Int, staysOpen: Boolean) {
        if (!isOn || !pace.takes(open, phase, staysOpen, SystemClock.uptimeMillis())) return
        place = CommandPace.placeOf(open)
        state = phase * 2 + if (staysOpen) 1 else 0
        handler.removeMessages(REPEAT)
        // The wallpaper only needs to know where the finger is now.
        handler.removeMessages(MOVE)
        handler.obtainMessage(if (phase == CommandPace.MOVES) MOVE else SAY, place, state).sendToTarget()
    }

    /** Nothing moves any more, so what was said last has to arrive. */
    fun insist() {
        if (!isOn) return
        handler.removeMessages(REPEAT)
        for (delay in CommandPace.REPEATS) handler.sendMessageDelayed(handler.obtainMessage(REPEAT, place, state), delay)
    }

    /** The wallpaper is there now, so it listens from here on. */
    fun again() {
        if (isOn && state != 0) handler.obtainMessage(SAY, place, state).sendToTarget()
    }

    fun away() {
        tell(0f, CommandPace.AWAY, false)
        insist()
    }

    override fun handleMessage(message: Message): Boolean {
        val context = context ?: return true
        val token = token ?: return true
        try {
            WallpaperManager.getInstance(context)
                .sendWallpaperCommand(token, ACTION, message.arg1, message.arg2 / 2, message.arg2 % 2, null)
            sent++
        } catch (_: Throwable) {
            lost++
        }
        return true
    }

    private companion object {
        /** `AliveWallpaperService` waits for it. */
        const val ACTION = "com.eggfine.hypergo.alive.SHADE"
        const val SAY = 1
        const val MOVE = 2
        const val REPEAT = 3
    }
}
