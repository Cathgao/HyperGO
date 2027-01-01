package com.eggfine.hypergo.hook.rules.systemui.notifcc

import android.animation.ArgbEvaluator
import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.animation.PathInterpolator
import com.eggfine.hypergo.ccapi.CcCard
import com.eggfine.hypergo.hook.core.CcLayout
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The control centre of Flyme 12.7 on the grid of [CcGrid].
 *
 * The list, its items and their touch handling stay those of HyperOS, which only get another look. Each part has its own
 * file and is installed for itself, so a part that does not find its place leaves the look of HyperOS and nothing else.
 *
 * Sizes and colours are those of the firmware of the Meizu 22. Read in the plugin 18.3.2.57.0 (HyperOS 4.0.6) and
 * 18.3.2.91.0 (4.0.10), which are the same here.
 */
internal class FlymeSkin(
    val module: XposedModule,
    val loader: ClassLoader,
    private val config: HookConfigStore,
    /** The pictures of Flyme have come, and everything is to be drawn anew. */
    private val arrived: () -> Unit,
    /** Words that HyperOS does not have, by key. Blank where there is none. */
    private val words: (String) -> String
) {
    val glyphs = FlymeGlyphs(config) {
        generation++
        arrived()
    }

    /** Goes up when there are other pictures. */
    var generation = 0
        private set
    val ringer = Ringer(loader)
    val header = FlymeHeader(this, arrived)
    private val tiles = FlymeTiles(this)
    private val sliders = FlymeSliders(this)
    private val motion = FlymeMotion(this)
    private val network = FlymeNetworkCard(this)
    private val media = FlymeMediaCard(this)
    private val dnd = FlymeDndCard(this)
    private val hub = FlymeHubCard(this)
    private val sheets = FlymeSheets(this)
    private val editor = FlymeEditor(this)

    private val common by lazy { ReflectHelper.loadClassOrNull(loader, "miui.systemui.util.CommonUtils", module)?.let { ReflectHelper.getStaticFieldValue<Any>(it, "INSTANCE") } }
    private var devices = WeakReference<Any>(null)

    /** The controller of the cards and the one of the other tiles. */
    var controllers: Pair<Any?, Any?> = null to null
        private set

    /** The card of the device centre is left out where nothing would open. */
    val cards: Map<String, CcCard> by lazy {
        linkedMapOf<String, CcCard>(CcLayout.NETWORK to network, MEDIA to media, DND to dnd).also { if (hub.usable()) it[HUB] = hub }
    }

    fun active(): Boolean = config.moduleEnabled && config.system.notifCc.ccFlyme

    /** The normal panel of a phone, upright or on its side. The others are for the small screens of foldables. */
    fun suits(style: Any?): Boolean = (style as? Enum<*>)?.name.let { it == "VERTICAL" || it == "HORIZONTAL" }

    /** Flyme only leaves out the names of the small tiles. Its cards and sliders stay as they are. */
    val noLabels: Boolean get() = config.system.notifCc.ccFlymeNoLabels

    fun source(cards: Any?, tiles: Any?) {
        controllers = cards to tiles
    }

    fun install(handles: MutableList<XposedInterface.HookHandle>) {
        // Only remembered: it knows how to start activities from the control centre.
        val centre = ReflectHelper.loadClassOrNull(loader, PANEL + "devicecenter.entry.DeviceCenterEntryController", module)
        for (made in centre?.let { ReflectHelper.findConstructors(it) }.orEmpty().filter { it.parameterCount > 5 }) {
            ReflectHelper.hookAfter(module, "fly_device_centre", made) { chain, _ -> devices = WeakReference(chain.thisObject) }?.let(handles::add)
        }
        part("tiles") { tiles.install(handles) }
        part("sliders") { sliders.install(handles) }
        part("backdrop") { FlymeBackdrop.install(this, handles) }
        part("motion") { motion.install(handles) }
        part("header") { header.install(handles) }
        part("sheets") { sheets.install(handles) }
        part("editor") { editor.install(handles) }
    }

    /** After the switch was changed: everything native is put back, or dressed again. */
    fun refresh() {
        part("tiles") { tiles.refresh() }
        part("sliders") { sliders.refresh() }
        part("backdrop") { FlymeBackdrop.refresh() }
        part("motion") { motion.refresh() }
        part("header") { header.refresh() }
        part("sheets") { sheets.refresh() }
        part("editor") { editor.refresh() }
        if (active()) glyphs.look() else release()
    }

    /** Gives the tiles behind the cards back. */
    fun release() {
        network.release()
        media.release()
        dnd.release()
    }

    private fun part(name: String, run: () -> Unit) {
        runCatching(run).onFailure { warn("part=$name", it) }
    }

    fun warn(details: String, error: Throwable? = null) = HookLogger.warn(module, "cc_flyme", details, error)

    /** Runs [run] with the object after its [method] with [count] parameters. */
    fun after(handles: MutableList<XposedInterface.HookHandle>, owner: Class<*>?, method: String, count: Int, run: (Any, XposedInterface.Chain) -> Unit) {
        val found = ReflectHelper.findMethodByNameOrR8(owner ?: return, method, count) ?: return warn("missing=${owner.simpleName}.$method")
        ReflectHelper.hookAfter(module, "fly_${owner.simpleName}_$method", found) { chain, _ -> chain.thisObject?.let { run(it, chain) } }?.let(handles::add)
    }

    /** Short methods may be a part of their callers in the compiled code, and hooks do not reach them there. */
    fun loosen(owner: Class<*>?, vararg callers: String) {
        for (name in callers) for (method in ReflectHelper.findAllMethodsByNameOrR8(owner ?: return, name)) runCatching { module.deoptimize(method) }
    }

    /** Takes away the material of HyperOS, which would cover a plain colour. */
    fun plain(view: View) {
        ReflectHelper.invokeMethod(common, "clearMiBlurBlendEffect", view)
    }

    /** Flyme's picture for a tile or a role, white with alpha. Each view gets its own, as it tints and places it for itself. */
    fun glyph(context: Context, name: String): Drawable? = runCatching { glyphs.still(context, FlymeFiles.nameOf(name) ?: name) }.getOrNull()

    private val clicks = HashMap<String, Long>()

    fun clicked(spec: String) {
        clicks[spec] = SystemClock.uptimeMillis()
    }

    /** The films only play for a tile that was touched just now, and not when something else changed it. */
    fun film(spec: String, name: String): FlymeFilm? {
        val at = clicks.remove(spec) ?: return null
        return if (SystemClock.uptimeMillis() - at < 4000L) glyphs.film(name) else null
    }

    private var switcher = WeakReference<Any>(null)

    /** While a finger swipes from one panel to the other: 0 for the control centre and 1 for the notifications. Otherwise null. */
    fun swiping(): Float? {
        val it = switcher.get() ?: header.button()?.let { button ->
            ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(button, "shadeSwitchController"), "get")
        }?.also { switcher = WeakReference(it) } ?: return null
        return if (ReflectHelper.invokeMethod(it, "getSwitching") == true) (ReflectHelper.invokeMethod(it, "getSwitchProgress") as? Float)?.coerceIn(0f, 1f) else null
    }

    /** Flyme's tile for the ringer goes round. */
    fun turnRinger(context: Context) {
        val next = when (ringer.state(context)) {
            Ringer.RING -> Ringer.SHAKE
            Ringer.SHAKE -> Ringer.SILENT
            else -> Ringer.RING
        }
        ringer.set(context, next) { tiles.refresh() }
    }

    private fun copy(it: Drawable, context: Context): Drawable = (it.constantState?.newDrawable(context.resources) ?: it).mutate()

    /** The picture of a tile of HyperOS as it looks once its animation is over. */
    fun picture(state: Any?): Drawable? {
        val icon = ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(state, "iconSupplier"), "get")
            ?: ReflectHelper.getFieldValue<Any>(state, "icon") ?: return null
        val context = ReflectHelper.currentApplication() ?: return null
        val found = ReflectHelper.invokeMethod(icon, "getInvisibleDrawable", context) ?: ReflectHelper.invokeMethod(icon, "getDrawable", context)
        return (found as? Drawable)?.let { copy(it, context) }
    }

    /** The glyph for a role, drawn by the module where Flyme's is not there. */
    fun role(context: Context, name: String): Drawable = glyph(context, name) ?: FlymeShape(name)

    fun word(key: String): String? = runCatching { words(key) }.getOrNull()?.takeIf { it.isNotBlank() }

    private fun starter(): Any? = ReflectHelper.getFieldValue<Any>(devices.get(), "activityStarter")

    /** Starts [intent] as the panel does. [close] says whether the panel goes away for it. */
    fun open(context: Context, intent: Intent, close: Boolean) {
        val starter = starter()
        if (starter != null) {
            ReflectHelper.invokeMethod(starter, "startActivity", intent, close)
            return
        }
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onSuccess { shut(context) }.onFailure { warn("start", it) }
    }

    fun open(context: Context, intent: PendingIntent) {
        val starter = starter()
        if (starter != null) {
            ReflectHelper.invokeMethod(starter, "startPendingIntentDismissingKeyguard", intent)
            return
        }
        runCatching { intent.send() }.onSuccess { shut(context) }.onFailure { warn("start", it) }
    }

    private fun shut(context: Context) = collapsePanels(context)

    companion object {
        const val MEDIA = "fly:media"
        const val DND = "fly:dnd"
        const val HUB = "fly:hub"
        const val PANEL = "miui.systemui.controlcenter.panel.main."

        /** Tiles that a card shows, so that the list need not show them again. */
        val SPECS = NetworkCard.SPECS + "quietmode"

        const val CORNER = 22f
    }
}

/** The colours of Flyme for the day and for the night. */
internal class FlymeColors(val dark: Boolean) {
    constructor(context: Context) :
        this(context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES)

    private fun pick(light: Long, night: Long) = (if (dark) night else light).toInt()

    /** The ground of cards and of tiles that are off. */
    val card = pick(0x80FFFFFF, 0x4D000000)
    val blue = pick(0xFF206CFF, 0xFF1564ED)
    val yellow = 0xFFFFBE0A.toInt()
    private val boosted = pick(0xFFFFBE0A, 0xFFF9BD4C)

    val track = pick(0x80FFFFFF, 0x59000000)
    val trackAlone = pick(0x73E5E5E5, 0x59333333)

    val discOn = pick(0xFF206CFF, 0xFF1368FB)
    val discData = pick(0xFF2EB860, 0xFF2CC155)
    val discOff = pick(0x0C000000, 0x0DFFFFFF)

    val iconOff = pick(0x96000000, 0x96FFFFFF)
    val iconNone = pick(0x59000000, 0x4DFFFFFF)
    val nameOff = pick(0x993C3C43, 0x73FFFFFF)
    val nameNone = pick(0x59000000, 0x40FFFFFF)

    val title = pick(0xFF000000, 0xFFFFFFFF)
    val titleNone = pick(0x80000000, 0x80FFFFFF)
    val second = pick(0x993C3C43, 0x96FFFFFF)

    /** The buttons of the media card: the bar that pauses, the others, and all of them while nothing plays */
    val button = pick(0xD9000000, 0xD9FFFFFF)
    val titleIdle = pick(0x99000000, 0x99FFFFFF)
    val buttonIdle = pick(0x80000000, 0x80FFFFFF)

    /** The arrow of a row and the button for where the sound goes */
    val hint = pick(0x38000000, 0x38FFFFFF)

    /** The record in place of an album, and the note on it */
    val record = pick(0x1A000000, 0x2DFFFFFF)
    val note = 0xCCFFFFFF.toInt()

    /** Over the blurred screen behind the panel. */
    val tint = pick(0x73CCCCCC, 0x734D4D4D)

    /** The sheets that open behind a card: the ground, the button at the bottom, the title, and the rows with their second lines */
    val sheet = pick(0xAAFFFFFF, 0xCC1A1A1A)
    val foot = pick(0x05000000, 0x0AFFFFFF)
    val footTouched = pick(0x12000000, 0x1AFFFFFF)
    val label = pick(0xE6000000, 0xCCFFFFFF)
    val ink = pick(0xFF000000, 0xFFEEEEEE)
    val faint = pick(0x993C3C43, 0x73EBEBF5)
    val empty = pick(0xFF3C3C43, 0xFFFFFFFF)

    /** Behind the network in use */
    val chosen = 0x0D1368FB

    val switchOff = pick(0x404D4D4D, 0x4088888C)
    val thumb = pick(0xFFFFFFFF, 0xFFEFF6FF)

    /** What rises in a slider. */
    fun fill(isOff: Boolean, isBoosted: Boolean) = if (isOff) iconNone else if (isBoosted) boosted else blue
}

/** The colours of a view, which change within 200 ms like those of Flyme. */
internal class FlymeFade(private val view: View, count: Int) {
    private val mix = ArgbEvaluator()
    private val from = IntArray(count)
    private val now = IntArray(count)
    private var goal = IntArray(count)
    private var run: ValueAnimator? = null
    private var isSet = false

    operator fun get(index: Int) = now[index]

    fun show(animate: Boolean, vararg colors: Int) {
        if (isSet && goal.contentEquals(colors) && (animate || run == null)) return
        run?.cancel()
        run = null
        goal = colors
        if (!animate || !isSet) {
            isSet = true
            colors.copyInto(now)
            view.invalidate()
            return
        }
        now.copyInto(from)
        run = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 200
            interpolator = EASE
            addUpdateListener {
                val at = it.animatedFraction
                for (i in now.indices) now[i] = mix.evaluate(at, from[i], colors[i]) as Int
                if (at >= 1f) run = null
                view.invalidate()
            }
            start()
        }
    }

    private companion object {
        val EASE = PathInterpolator(.4f, 0f, .58f, 1f)
    }
}

/** A spring from 0 to 1 that starts at rest and is over after [millis]. */
internal class FlymeSpring(stiffness: Float, private val damping: Float, millis: Long) : TimeInterpolator {
    private val speed = sqrt(stiffness)
    private val swing = speed * sqrt(1f - damping * damping)
    private val seconds = millis / 1000f

    override fun getInterpolation(input: Float): Float {
        if (input >= 1f) return 1f
        val t = input * seconds
        return 1f - exp(-damping * speed * t) * (cos(swing * t) + damping * speed / swing * sin(swing * t))
    }
}

internal object FlymeDraw {
    private const val PRESS = 420L
    private val soft = FlymeSpring(250f, .9f, PRESS)
    private val firm = FlymeSpring(250f, .95f, PRESS)

    fun ground(color: Int, corner: Float) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = corner
    }

    fun weight(weight: Int): Typeface = Typeface.create(Typeface.DEFAULT, weight, false)

    /** While [view] is touched, [moved] is smaller. Clicks and long presses stay those of the view. */
    @SuppressLint("ClickableViewAccessibility")
    fun press(view: View, scale: Float = .9f, moved: () -> View = { view }) {
        val curve = if (scale < .9f) firm else soft
        fun to(value: Float) = moved().animate().scaleX(value).scaleY(value).setDuration(PRESS).setInterpolator(curve).start()
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> to(scale)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> to(1f)
            }
            false
        }
    }
}

/** Plain pictures of the module's own, for when there is no glyph of Flyme. They are drawn on a field of 24 by 24. */
internal class FlymeShape(name: String) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    private val path = Path()
    private val place = Path()
    private val matrix = android.graphics.Matrix()

    init {
        when (name) {
            "caret" -> soft(1.1f, 6.3f, 8.8f, 17.7f, 8.8f, 12f, 15.2f)
            "media_play" -> soft(2.5f, 6.2f, 2.1f, 23.3f, 12f, 6.2f, 21.9f)
            "media_pause" -> {
                bar(5.2f, 3.3f, 9.1f, 20.7f)
                bar(14.9f, 3.3f, 18.8f, 20.7f)
            }
            "media_next" -> {
                soft(2.5f, 4.6f, 3.5f, 19.3f, 12f, 4.6f, 20.5f)
                bar(16.7f, 5.1f, 19.4f, 18.9f)
            }
            "media_prev" -> {
                soft(2.5f, 19.4f, 3.5f, 19.4f, 20.5f, 4.7f, 12f)
                bar(4.6f, 5.1f, 7.3f, 18.9f)
            }
            "media_output" -> {
                for (r in listOf(2.5f, 6f, 9.4f)) ring(r)
                soft(1f, 6.9f, 21.8f, 17.1f, 21.8f, 12f, 15.7f)
            }
            // Its head is in the middle, and the rest stands out at the top.
            "media_note" -> {
                path.addCircle(12f, 12f, 4.8f, Path.Direction.CW)
                path.moveTo(14.8f, 12f)
                path.lineTo(14.8f, -.6f)
                path.quadTo(14.8f, -1.3f, 15.5f, -1.5f)
                path.lineTo(19.3f, -2.8f)
                path.quadTo(20f, -3f, 20f, -2.3f)
                path.lineTo(20f, -1.2f)
                path.quadTo(20f, -.7f, 19.5f, -.5f)
                path.lineTo(16.8f, .5f)
                path.lineTo(16.8f, 12f)
                path.close()
            }
            "settings" -> {
                stroke(1.9f)
                path.addCircle(12f, 12f, 3f, Path.Direction.CW)
                for (i in 0..12) {
                    val turn = Math.PI * i / 6
                    val r = if (i % 2 == 0) 9.4f else 7.6f
                    val x = 12f + r * cos(turn).toFloat()
                    val y = 12f + r * sin(turn).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
            }
            "edit" -> {
                stroke(1.9f)
                for ((x, y) in listOf(4f to 4f, 13.5f to 4f, 4f to 13.5f)) path.addRoundRect(x, y, x + 6.5f, y + 6.5f, 1.6f, 1.6f, Path.Direction.CW)
                path.moveTo(16.75f, 13.5f)
                path.lineTo(16.75f, 20f)
                path.moveTo(13.5f, 16.75f)
                path.lineTo(20f, 16.75f)
            }
            else -> {
                stroke(1.8f)
                path.addRoundRect(3f, 5f, 17f, 16f, 2.5f, 2.5f, Path.Direction.CW)
                path.addRoundRect(14.5f, 9.5f, 21f, 20f, 2f, 2f, Path.Direction.CW)
            }
        }
    }

    private fun stroke(width: Float) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = width
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
    }

    /** A shape through the points of [at], x and y in turn, whose corners begin at [cut] before the point */
    private fun soft(cut: Float, vararg at: Float) {
        val count = at.size / 2
        for (i in 0 until count) {
            val x = at[2 * i]
            val y = at[2 * i + 1]
            fun near(other: Int): Pair<Float, Float> {
                val dx = at[2 * (other % count)] - x
                val dy = at[2 * (other % count) + 1] - y
                val part = cut / sqrt(dx * dx + dy * dy)
                return x + dx * part to y + dy * part
            }
            val (fromX, fromY) = near(i + count - 1)
            val (toX, toY) = near(i + 1)
            if (i == 0) path.moveTo(fromX, fromY) else path.lineTo(fromX, fromY)
            path.quadTo(x, y, toX, toY)
        }
        path.close()
    }

    /** Open at the bottom */
    private fun ring(radius: Float) {
        val out = radius + 1.04f
        val inner = radius - 1.04f
        path.arcTo(12f - out, 12.7f - out, 12f + out, 12.7f + out, 138f, 264f, true)
        path.arcTo(12f - inner, 12.7f - inner, 12f + inner, 12.7f + inner, 42f, -264f, false)
        path.close()
    }

    private fun bar(left: Float, top: Float, right: Float, bottom: Float) = path.addRoundRect(left, top, right, bottom, .4f, .4f, Path.Direction.CW)

    override fun draw(canvas: Canvas) {
        val scale = minOf(bounds.width(), bounds.height()) / 24f
        matrix.setScale(scale, scale)
        matrix.postTranslate(bounds.exactCenterX() - 12f * scale, bounds.exactCenterY() - 12f * scale)
        path.transform(matrix, place)
        val width = paint.strokeWidth
        paint.strokeWidth = width * scale
        canvas.drawPath(place, paint)
        paint.strokeWidth = width
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(filter: ColorFilter?) {
        paint.colorFilter = filter
        invalidateSelf()
    }

    override fun setTintList(tint: android.content.res.ColorStateList?) {
        paint.color = tint?.defaultColor ?: 0xFFFFFFFF.toInt()
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
