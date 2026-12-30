package com.eggfine.hypergo.hook.rules.systemui.notifcc

import android.animation.ArgbEvaluator
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.eggfine.hypergo.ccapi.CcCard
import com.eggfine.hypergo.hook.core.ReflectHelper
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.min

/** What the cards of the module take from the control centre, so that they look like its own. */
internal class PanelLook(val context: Context) {
    private val res get() = context.resources
    private val density get() = res.displayMetrics.density
    fun dp(value: Float) = value * density
    fun size(name: String, fallback: Float) = id(name, "dimen").let { if (it != 0) res.getDimension(it) else dp(fallback) }
    fun color(name: String, fallback: Int) = id(name, "color").let { if (it != 0) context.getColor(it) else fallback }
    fun text(name: String) = id(name, "string").let { if (it != 0) res.getString(it) else "" }
    fun drawable(name: String): Drawable? = id(name, "drawable").let { if (it != 0) context.getDrawable(it) else null }
    fun style(name: String) = id(name.replace('.', '_'), "style").takeIf { it != 0 } ?: id(name, "style")

    @SuppressLint("DiscouragedApi")
    private fun id(name: String, type: String) = res.getIdentifier(name, type, CcGrid.PLUGIN)

    /** The size of a card, with the room around it. */
    fun place(view: View) {
        val margin = size("control_center_universal_margin", 7f).toInt()
        view.layoutParams = ViewGroup.MarginLayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, size("control_center_universal_1_row_size", 71.5f).toInt())
            .apply { setMargins(margin, margin, margin, margin) }
    }

    fun ground(view: View) {
        view.background = drawable("external_entry_background")
    }
}

/** Whether the phone rings, vibrates or does neither. */
internal class Ringer(private val loader: ClassLoader) {
    private val worker by lazy { Executors.newSingleThreadExecutor() }
    private val main = Handler(Looper.getMainLooper())

    /**
     * HyperOS knows no silent mode of its own: it always sets the one for vibrating, and [VIBRATE] says whether the phone
     * really does.
     */
    fun state(context: Context): Int {
        val audio = context.getSystemService(AudioManager::class.java)
        val mode = ReflectHelper.invokeMethod(audio, "getRingerModeInternal") as? Int ?: audio.ringerMode
        return when {
            mode == AudioManager.RINGER_MODE_NORMAL -> RING
            mode == AudioManager.RINGER_MODE_SILENT || Settings.System.getInt(context.contentResolver, VIBRATE, 1) == 0 -> SILENT
            else -> SHAKE
        }
    }

    /** [done] comes on the main thread. */
    fun set(context: Context, state: Int, done: () -> Unit) {
        worker.execute {
            runCatching {
                if (state != RING) Settings.System.putInt(context.contentResolver, VIBRATE, if (state == SHAKE) 1 else 0)
                // This also ends a silent mode that was set for some time.
                loader.loadClass("com.android.systemui.miui.volume.VolumeUtil")
                    .getMethod("setSilenceMode", Context::class.java, Boolean::class.javaPrimitiveType).invoke(null, context, state != RING)
            }.onFailure { android.util.Log.w("HyperGO-CcGrid", "ringer mode", it) }
            main.post(done)
        }
    }

    companion object {
        const val SILENT = 0
        const val SHAKE = 1
        const val RING = 2
        const val VIBRATE = "vibrate_in_silent"
        const val INTERNAL = "android.media.INTERNAL_RINGER_MODE_CHANGED_ACTION"
    }
}

/** Silent, vibrate and ring beside each other, with a plate behind the one that is on. */
internal class RingerCard(loader: ClassLoader) : CcCard {
    private val ringer = Ringer(loader)
    private val main = Handler(Looper.getMainLooper())
    private var view: RingerView? = null
    private var listening = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = update()
    }
    private val observer = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) = update()
    }

    override fun type() = 7340101

    override fun create(parent: ViewGroup): View = RingerView(PanelLook(parent.context), ::choose)

    override fun bind(view: View, holder: Any) {
        this.view = view as RingerView
        view.show(ringer.state(view.context), false)
    }

    override fun refresh(view: View) {
        (view as RingerView).look()
    }

    override fun icon(): Any? = null
    override fun corner() = view?.let { PanelLook(it.context).size("control_center_universal_corner_radius", 24f) } ?: 0f

    override fun listen(on: Boolean) {
        val context = view?.context ?: return
        if (on == listening) return
        listening = on
        if (on) {
            context.registerReceiver(receiver, IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION).apply { addAction(Ringer.INTERNAL) }, Context.RECEIVER_EXPORTED)
            context.contentResolver.registerContentObserver(Settings.System.getUriFor(Ringer.VIBRATE), false, observer)
            update()
        } else {
            runCatching { context.unregisterReceiver(receiver) }
            context.contentResolver.unregisterContentObserver(observer)
        }
    }

    private fun update() {
        val v = view ?: return
        v.show(ringer.state(v.context), v.isShown)
    }

    private fun choose(state: Int) {
        val context = view?.context ?: return
        ringer.set(context, state, ::update)
    }
}

@SuppressLint("ViewConstructor")
private class RingerView(private val look: PanelLook, private val choose: (Int) -> Unit) : FrameLayout(look.context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val mix = ArgbEvaluator()
    private val box = RectF()
    private var state = Ringer.RING
    private var at = 2f
    private var pressed = -1

    init {
        setWillNotDraw(false)
        look.place(this)
        look()
        isClickable = true
    }

    fun look() {
        look.ground(this)
        invalidate()
    }

    fun show(next: Int, animate: Boolean) {
        if (next == state && (at == next.toFloat() || animate)) return
        state = next
        contentDescription = null
        animate().cancel()
        if (!animate) {
            at = next.toFloat()
            invalidate()
            return
        }
        val from = at
        android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 260
            interpolator = android.view.animation.PathInterpolator(.3f, 1.2f, .5f, 1f)
            addUpdateListener { if (state == next) { at = from + (next - from) * (it.animatedValue as Float); invalidate() } }
            start()
        }
    }

    private fun slot(i: Int): Float {
        val step = min(look.dp(50f), width / 3.2f)
        val spread = if (width > look.dp(200f)) width / 3.4f else step
        val place = width / 2f + (i - 1) * spread
        return if (layoutDirection == LAYOUT_DIRECTION_RTL) width - place else place
    }

    override fun onDraw(canvas: Canvas) {
        val y = height / 2f
        val half = min(look.dp(24f), height * .4f)
        val low = at.toInt().coerceIn(0, 1)
        val x = slot(low) + (slot(low + 1) - slot(low)) * (at - low)
        paint.color = 0xEBFFFFFF.toInt()
        box.set(x - half, y - half, x + half, y + half)
        canvas.drawRoundRect(box, look.dp(16f), look.dp(16f), paint)
        val r = look.dp(13f)
        for (i in 0..2) {
            val near = (1f - abs(at - i)).coerceIn(0f, 1f)
            val on = if (i == Ringer.RING) 0xFF3482FF.toInt() else 0xFFFF4F3F.toInt()
            Bell.draw(canvas, paint, slot(i), y, r, mix.evaluate(near, Color.WHITE, on) as Int, i)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> pressed = (0..2).minBy { abs(slot(it) - event.x) }
            MotionEvent.ACTION_CANCEL -> pressed = -1
            MotionEvent.ACTION_UP -> {
                val hit = (0..2).minBy { abs(slot(it) - event.x) }
                if (hit == pressed && event.y in 0f..height.toFloat()) pick(hit)
                pressed = -1
            }
        }
        return true
    }

    private fun pick(i: Int) {
        if (i == state) return
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        show(i, true)
        choose(i)
    }

    override fun performClick(): Boolean {
        super.performClick()
        pick((state + 1) % 3)
        return true
    }
}

/** The three pictures of the ringer card. HyperOS has none that belong together. */
private object Bell {
    private val CUT = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)

    fun draw(canvas: Canvas, paint: Paint, x: Float, y: Float, r: Float, color: Int, state: Int) {
        val u = r / 13f
        paint.color = color
        if (state == Ringer.SHAKE) {
            canvas.drawRoundRect(x - 5 * u, y - 9 * u, x + 5 * u, y + 9 * u, 2 * u, 2 * u, paint)
            for (s in listOf(-1, 1)) {
                canvas.drawRoundRect(x + s * 8 * u - u, y - 6 * u, x + s * 8 * u + u, y + 6 * u, u, u, paint)
                canvas.drawRoundRect(x + s * 11.5f * u - u, y - 3.5f * u, x + s * 11.5f * u + u, y + 3.5f * u, u, u, paint)
            }
            return
        }
        // The stroke of the silent one keeps a gap to the bell.
        val silent = state == Ringer.SILENT
        val layer = if (silent) canvas.saveLayer(x - r, y - r, x + r, y + r, null) else 0
        val bell = Path().apply {
            moveTo(x - 9 * u, y + 6 * u)
            cubicTo(x - 6 * u, y + 3 * u, x - 7 * u, y - 1 * u, x - 6.5f * u, y - 3 * u)
            cubicTo(x - 6 * u, y - 12 * u, x + 6 * u, y - 12 * u, x + 6.5f * u, y - 3 * u)
            cubicTo(x + 7 * u, y - 1 * u, x + 6 * u, y + 3 * u, x + 9 * u, y + 6 * u)
            close()
        }
        canvas.drawPath(bell, paint)
        canvas.drawRoundRect(x - 3 * u, y + 7.5f * u, x + 3 * u, y + 10 * u, 1.25f * u, 1.25f * u, paint)
        if (!silent) return
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = 5.6f * u
        paint.xfermode = CUT
        canvas.drawLine(x - 12 * u, y - 9 * u, x + 10 * u, y + 13 * u, paint)
        paint.xfermode = null
        paint.strokeWidth = 2.2f * u
        canvas.drawLine(x - 10 * u, y - 10 * u, x + 10 * u, y + 10 * u, paint)
        canvas.restoreToCount(layer)
    }
}
