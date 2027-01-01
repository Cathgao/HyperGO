package com.eggfine.hypergo.hook.rules.systemui.notifcc

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.util.SparseArray
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.animation.AnimationUtils
import android.widget.CompoundButton
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.eggfine.hypergo.alive.Ease
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import java.lang.ref.WeakReference
import kotlin.math.min

/**
 * What opens behind Wi-Fi, mobile data, Bluetooth and every other tile, as Flyme shows it: a sheet in the middle of the
 * screen that the card turns into, with a large title and its switch at the top and the way to the settings at the bottom.
 *
 * HyperOS keeps its panel, what is listed in it and what a tap does, and only gets another look, another size and another
 * pace. The rows of the first three are dressed by [FlymeSheetList]. What another tile lists, like the speeds of the fan, is
 * as HyperOS made it, and so is the height of its sheet, which is dark by day as well.
 *
 * Sizes, colours and times are those of `CustomTileDialog` in the firmware of the Meizu 22. Read in the plugin 18.3.2.57.0
 * (HyperOS 4.0.6) and 18.3.2.91.0 (4.0.10), which are the same here.
 */
internal class FlymeSheets(private val skin: FlymeSkin) {
    private var sheet: FlymeSheet? = null
    private var isOurs = false
    private val motion = SheetMotion()

    /** The tile that a sheet was opened from, which is not to be seen meanwhile */
    private var veiled = WeakReference<FlymeFace?>(null)

    fun install(handles: MutableList<XposedInterface.HookHandle>) {
        fun type(name: String) = ReflectHelper.loadClassOrNull(skin.loader, DETAILS + name, skin.module)
        val owner = type("detail.DetailPanelController") ?: return
        val params = type("DetailPanelParams") ?: return
        val show = ReflectHelper.findMethodExactOrR8(owner, "prepareShow", params) ?: return skin.warn("missing=prepareShow")
        skin.loosen(owner, "prepareShow")
        ReflectHelper.hookAfter(skin.module, "fly_sheet_show", show) { chain, isShown ->
            if (isShown == true) chain.thisObject?.let { shown(it, chain.getArg(0)) }
        }?.let(handles::add) ?: return
        // HyperOS dresses its panel again, and does so piece by piece.
        skin.after(handles, owner, "onConfigurationChanged", 1) { _, _ -> sheet?.takeIf { isOurs }?.dressLater() }

        type("detail.DetailPanelAnimator")?.let { move(it, handles) }

        // A touch puts the material of HyperOS on this button.
        val button = ReflectHelper.loadClassOrNull(skin.loader, "miui.systemui.controlcenter.widget.DetailPanelMoreButtonView", skin.module)
        ReflectHelper.findMethodByNameOrR8(button ?: return, "dispatchSetPressed", 1)?.let { press ->
            ReflectHelper.hookSafe(skin.module, "fly_sheet_press", press) { chain ->
                val it = sheet?.takeIf { sheet -> isOurs && sheet.more === chain.thisObject }
                if (it == null) chain.proceed() else it.press(chain.getArg(0) == true)
            }?.let(handles::add)
        }
        FlymeSheetList.install(skin, handles)
    }

    /** All of this or nothing, as the sheet would not open with only a part of it. */
    private fun move(animator: Class<*>, handles: MutableList<XposedInterface.HookHandle>) {
        val expand = ReflectHelper.findMethodByNameOrR8(animator, "expand", 0) ?: return
        val collapse = ReflectHelper.findMethodByNameOrR8(animator, "collapse", 1) ?: return
        val frame = ReflectHelper.findMethodByNameOrR8(animator, "frameCallback", 0) ?: return
        ReflectHelper.hookBefore(skin.module, "fly_sheet_expand", expand) { if (isOurs) motion.start(true) }?.let(handles::add) ?: return
        ReflectHelper.hookBefore(skin.module, "fly_sheet_collapse", collapse) {
            if (isOurs) {
                // The card may say something else by now.
                sheet?.ghost?.take()
                motion.start(false)
            }
        }?.let(handles::add) ?: return
        ReflectHelper.hookSafe(skin.module, "fly_sheet_frame", frame, onIntercept = ::frame)?.let(handles::add)
        // HyperOS hides its card, but of a tile only the picture, which is not the one that is seen.
        val visible = ReflectHelper.findMethodExactOrR8(animator, "onSecondaryVisible", Boolean::class.javaPrimitiveType!!) ?: return
        skin.loosen(animator, "expand", "collapse", "onAnimComplete")
        ReflectHelper.hookAfter(skin.module, "fly_sheet_tile", visible) { chain, _ ->
            val from = ReflectHelper.getFieldValue<Any>(chain.thisObject, "fromView").takeIf { isOurs && chain.getArg(0) == true }
            veil(FlymeFace.of(ReflectHelper.invokeMethod(from, "getItemFrame") as? View))
        }?.let(handles::add)
    }

    private fun veil(face: FlymeFace?) {
        veiled.get()?.takeIf { it !== face }?.visibility = View.VISIBLE
        face?.visibility = View.INVISIBLE
        veiled = WeakReference(face)
    }

    fun refresh() {
        if (skin.active()) return
        veil(null)
        sheet?.undress()
        sheet = null
        isOurs = false
        FlymeBackdrop.tinted = 1f
    }

    /** HyperOS has everything ready and lays it out next. */
    private fun shown(panel: Any, params: Any?) {
        val adapter = ReflectHelper.invokeMethod(params, "getAdapter")
        val spec = SPECS[ReflectHelper.invokeMethod(adapter, "getMetricsCategory") as? Int] ?: OTHER
        val old = sheet
        isOurs = false
        if (adapter == null || !skin.active()) {
            old?.undress()
            sheet = null
            return
        }
        val now = old?.takeIf { it.panel === panel } ?: FlymeSheet.of(skin, panel) ?: return skin.warn("missing=sheet")
        sheet = now
        now.dress(spec)
        now.grow(params)
        motion.reset()
        isOurs = true
    }

    /** HyperOS moves the panel by five numbers from springs of its own. Here they come from Flyme's curves. */
    private fun frame(chain: XposedInterface.Chain): Any? {
        val animator = chain.thisObject
        val sheet = sheet
        if (animator == null || sheet == null || !isOurs) return chain.proceed()
        val moves = ReflectHelper.invokeMethod(animator, "isExpanding") == true || ReflectHelper.invokeMethod(animator, "isCollapsing") == true
        if (moves) motion.at(AnimationUtils.currentAnimationTimeMillis()) else motion.end()
        if (moves) for (i in PARTS.indices) ReflectHelper.setFieldValue(animator, PARTS[i], motion.now[i])
        val result = chain.proceed()
        sheet.fade(motion.now[SheetMotion.NEW])
        FlymeBackdrop.tinted = 1f - motion.now[SheetMotion.AWAY]
        return result
    }

    companion object {
        private const val DETAILS = "miui.systemui.controlcenter.panel.secondary."

        /** The categories by which HyperOS itself tells the panels apart */
        private val SPECS = mapOf(152 to "wifi", 117 to "cell", 150 to "bt")

        /** A tile whose list and whose name are those of HyperOS */
        const val OTHER = ""

        /**
         * HyperOS has dark panels by day as well, and what it lists on them is white. Only the lists that [FlymeSheetList]
         * dresses can be read on the light sheet of Flyme, so that every other one gets the sheet of the night.
         */
        fun colors(spec: String, now: FlymeColors): FlymeColors = if (spec == OTHER && !now.dark) FlymeColors(true) else now

        /** What is behind the sheet is lighter by day, and would show through the one of the night. */
        fun ground(spec: String, now: FlymeColors): Int = if (spec == OTHER && !now.dark) 0xF01A1A1A.toInt() else now.sheet

        /** The fields of the animator, in the order of [SheetMotion] */
        private val PARTS = listOf("position", "size", "color", "fromContentColor", "toContentColor")
    }
}

/**
 * How far the sheet is on its way, by the times of Flyme: it takes 350 ms both ways. First what was there goes, and then what
 * is new comes. It may turn round anywhere.
 */
internal class SheetMotion {
    /** The place, the size, the ground, the card, what is on the sheet, and how much of the control centre behind it is gone */
    val now = SHUT.copyOf()
    private val from = SHUT.copyOf()
    private var goal = SHUT
    private var startAt = -1L

    fun reset() {
        SHUT.copyInto(now)
        goal = SHUT
        startAt = -1L
    }

    fun start(opens: Boolean) {
        now.copyInto(from)
        goal = if (opens) OPEN else SHUT
        startAt = -1L
    }

    /** The first picture is the start of the way, however long HyperOS took to get there. */
    fun at(millis: Long) {
        if (startAt < 0) startAt = millis
        val time = (millis - startAt).toFloat()
        for (i in now.indices) now[i] = from[i] + (goal[i] - from[i]) * part(i, time)
    }

    fun end() {
        goal.copyInto(now)
        startAt = -1L
    }

    private fun part(which: Int, time: Float): Float = if (goal === OPEN) when (which) {
        PLACE, SIZE -> OPENS.at(time / WAY)
        NEW -> COMES.at((time - 100f) / 200f)
        else -> (time / 100f).coerceIn(0f, 1f)
    } else when (which) {
        PLACE, SIZE -> CLOSES.at(time / WAY)
        NEW -> (time / 35f).coerceIn(0f, 1f)
        AWAY -> (time / 200f).coerceIn(0f, 1f)
        else -> COMES.at((time - 100f) / 250f)
    }

    companion object {
        const val PLACE = 0
        const val SIZE = 1
        const val NEW = 4
        const val AWAY = 5
        private const val WAY = 350f
        private val SHUT = floatArrayOf(0f, 0f, 0f, 1f, 0f, 0f)
        private val OPEN = floatArrayOf(1f, 1f, 1f, 0f, 1f, 1f)
        private val OPENS = Ease.cubic(.2f, 0f, .2f, 1f)
        private val CLOSES = Ease.cubic(.4f, 0f, .2f, 1f)
        private val COMES = Ease.cubic(.37f, 0f, .63f, 1f)

        /** The size of the sheet on a screen of [width] and [height]. Flyme only knows phones, so elsewhere it does not get wider. */
        fun size(width: Int, height: Int, dp: Float): Pair<Int, Int> =
            if (height >= width) min(width * .908f, 440f * dp).toInt() to min(512f * dp, height * .837f).toInt()
            else min(width * .409f, 440f * dp).toInt() to (height * .837f).toInt()

        /** What is in the sheet of another tile is as high as HyperOS says, which may be no number, but not higher than any other. */
        fun height(spec: String, native: Int, full: Int): Int = when {
            spec != FlymeSheets.OTHER -> full
            native > 0 -> min(native, full)
            else -> native
        }
    }
}

/** The panel of HyperOS and everything on it that looks different here. */
private class FlymeSheet(
    private val skin: FlymeSkin, val panel: Any, private val box: ViewGroup, private val inner: View, private val header: LinearLayout,
    private val title: TextView, private val button: CompoundButton, private val content: ViewGroup, val more: TextView
) {
    private val context = box.context
    private val look = PanelLook(context)
    private val ring = FlymeRing(context)
    private val gap = View(context)
    private val switch = FlymeSwitch(context).apply { looked = ::watch }
    var ghost: FlymeGhost? = null
        private set

    // As HyperOS had them
    private val titlePlace = LinearLayout.LayoutParams(title.layoutParams as LinearLayout.LayoutParams)
    private val buttonPlace = LinearLayout.LayoutParams(button.layoutParams as LinearLayout.LayoutParams)
    private val headerPlace = LinearLayout.LayoutParams(header.layoutParams as LinearLayout.LayoutParams)
    private val morePlace = LinearLayout.LayoutParams(more.layoutParams as LinearLayout.LayoutParams)
    private val moreGround = more.background

    private var spec = ""
    private var isDressed = false
    private var foot = 0 to 0
    private var emptySince = -1L

    private fun px(dp: Float) = look.dp(dp).toInt()

    fun dressLater() {
        box.post { if (isDressed) dress(spec) }
    }

    fun dress(spec: String) {
        this.spec = spec
        isDressed = true
        emptySince = -1L
        val now = FlymeColors(context)
        val colors = FlymeSheets.colors(spec, now)
        val screen = box.rootView
        val metrics = context.resources.displayMetrics
        val (width, height) = SheetMotion.size(
            screen.width.takeIf { it > 0 } ?: metrics.widthPixels, screen.height.takeIf { it > 0 } ?: metrics.heightPixels, look.dp(1f)
        )
        skin.plain(box)
        box.background = FlymeDraw.ground(FlymeSheets.ground(spec, now), look.dp(CORNER))
        ReflectHelper.invokeMethod(panel, "setContentBgRadius", look.dp(CORNER))
        (box.layoutParams as? ViewGroup.MarginLayoutParams)?.let {
            it.width = width
            it.height = SheetMotion.height(spec, it.height, height)
            it.marginStart = 0
            it.marginEnd = 0
            box.layoutParams = it
        }

        header.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(32f)).apply {
            topMargin = px(30f)
            // The lists that are dressed bring their own room.
            if (spec == FlymeSheets.OTHER) bottomMargin = look.size("qs_detail_header_margin_bottom", 16f).toInt()
            marginStart = px(24f)
            marginEnd = px(24f)
        }
        title.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        title.maxWidth = width - px(24f + 8f + 16f + 8f + 40f + 24f)
        title.setTextSize(TypedValue.COMPLEX_UNIT_PX, look.dp(25f))
        title.typeface = FlymeDraw.weight(500)
        title.includeFontPadding = false
        title.setTextColor(colors.label)
        skin.word(spec)?.let {
            title.text = it
            header.contentDescription = it
        }
        button.layoutParams = LinearLayout.LayoutParams(buttonPlace)
        if (switch.parent == null) {
            val round = px(16f)
            header.addView(ring, header.indexOfChild(title) + 1, LinearLayout.LayoutParams(round, round).apply { marginStart = px(8f) })
            header.addView(gap, header.indexOfChild(ring) + 1, LinearLayout.LayoutParams(0, 1, 1f))
            header.addView(switch, LinearLayout.LayoutParams(px(40f), px(22f)))
        }
        ring.visibility = View.INVISIBLE
        switch.follow(button, colors)

        more.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(64f))
        more.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        more.typeface = FlymeDraw.weight(500)
        more.setTextColor(colors.discOn)
        foot = colors.foot to colors.footTouched
        press(false)
        content.getChildAt(0)?.let { FlymeSheetList.dress(it, colors) }
    }

    fun press(isPressed: Boolean): Any? {
        skin.plain(more)
        more.background = ColorDrawable(if (isPressed) foot.second else foot.first)
        return null
    }

    /** Runs before each picture. The ring turns while the list still has to come, but not for ever. */
    private fun watch() {
        val items = ReflectHelper.getFieldValue<Array<*>>(content.getChildAt(0), "items")
        val waits = spec != FlymeSheets.OTHER && button.isChecked && button.visibility == View.VISIBLE && items.isNullOrEmpty()
        val now = SystemClock.uptimeMillis()
        if (!waits) emptySince = -1L else if (emptySince < 0) emptySince = now
        val turns = waits && now - emptySince < if (spec == "wifi") 8000L else 2500L
        val wanted = if (turns) View.VISIBLE else View.INVISIBLE
        if (ring.visibility != wanted) ring.visibility = wanted
    }

    /** The card itself is hidden meanwhile, and a picture of it turns into the sheet. HyperOS would show its own card for that. */
    fun grow(params: Any?) {
        ghost = null
        val frame = ReflectHelper.invokeMethod(ReflectHelper.invokeMethod(params, "getFromView"), "getItemFrame") as? ViewGroup ?: return
        val card = frame.takeIf { it.background is GradientDrawable } ?: FlymeFace.of(frame) ?: return
        if (card.width == 0) return
        val tiles = ReflectHelper.invokeMethod(ReflectHelper.invokeMethod(panel, "getDelegate"), "getTilesDelegate") ?: return
        val place = ReflectHelper.getFieldValue<ViewGroup>(ReflectHelper.getFieldValue<Any>(panel, "secondaryBinding"), "fakeContainer") ?: return
        val now = FlymeGhost(card)
        place.removeAllViews()
        place.addView(now)
        place.visibility = View.INVISIBLE
        ReflectHelper.invokeMethod(tiles, "setFakeView", now)
        ReflectHelper.invokeMethod(tiles, "setFakeViewScaleContent", now.picture)
        ghost = now
    }

    /** HyperOS only fades its list, and shows the header and the button at once. */
    fun fade(alpha: Float) {
        inner.alpha = alpha
        content.alpha = 1f
    }

    fun undress() {
        if (!isDressed) return
        isDressed = false
        for (view in listOf(ring, gap, switch)) header.removeView(view)
        header.layoutParams = LinearLayout.LayoutParams(headerPlace)
        title.layoutParams = LinearLayout.LayoutParams(titlePlace)
        title.maxWidth = Int.MAX_VALUE
        title.includeFontPadding = true
        button.layoutParams = LinearLayout.LayoutParams(buttonPlace)
        button.clipBounds = null
        more.layoutParams = LinearLayout.LayoutParams(morePlace)
        more.background = moreGround
        inner.alpha = 1f
        val delegate = ReflectHelper.invokeMethod(panel, "getDelegate")
        // The lists are kept for the next time, and their rows are dressed.
        ReflectHelper.getFieldValue<SparseArray<*>>(delegate, "detailViews")?.clear()
        ReflectHelper.invokeMethod(delegate, "updateTextAppearance")
        ReflectHelper.invokeMethod(delegate, "updateSize")
        ReflectHelper.invokeMethod(delegate, "updateResources", true)
    }

    companion object {
        const val CORNER = 28f

        fun of(skin: FlymeSkin, panel: Any): FlymeSheet? {
            val binding = ReflectHelper.getFieldValue<Any>(panel, "binding")
            val head = ReflectHelper.getFieldValue<Any>(binding, "detailHeader")
            return FlymeSheet(
                skin, panel, ReflectHelper.getFieldValue(binding, "detailContainer") ?: return null,
                ReflectHelper.getFieldValue(binding, "scaleContent") ?: return null,
                ReflectHelper.getFieldValue(head, "detailHeader") ?: return null,
                ReflectHelper.getFieldValue(head, "title") ?: return null,
                ReflectHelper.getFieldValue(head, "toggle") ?: return null,
                ReflectHelper.getFieldValue(binding, "content") ?: return null,
                ReflectHelper.getFieldValue(binding, "moreButton") ?: return null
            )
        }
    }
}

/** Looks like a card or a tile at the moment, on a ground that can be pulled to any size. */
@SuppressLint("ViewConstructor")
internal class FlymeGhost(private val card: View) : FrameLayout(card.context) {
    val picture = ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_XY }

    init {
        clipToOutline = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        addView(picture, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        take()
    }

    fun take() {
        val tile = card as? FlymeFace
        background = FlymeDraw.ground(tile?.ground ?: FlymeColors(context).card, PanelLook(context).dp(FlymeSkin.CORNER))
        if (card.width <= 0 || card.height <= 0) return
        runCatching {
            val shot = Bitmap.createBitmap(card.width, card.height, Bitmap.Config.ARGB_8888)
            if (tile != null) {
                tile.write(Canvas(shot))
                picture.setImageBitmap(shot)
                return
            }
            val ground = card.background
            ground?.alpha = 0
            try {
                card.draw(Canvas(shot))
            } finally {
                ground?.alpha = 255
            }
            picture.setImageBitmap(shot)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        centre()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        centre()
    }

    /** HyperOS scales what is on a card with the sheet. What is on a tile stays in the middle, and it only pulls the ground. */
    private fun centre() {
        if (card !is FlymeFace || picture.width == 0) return
        picture.translationX = (width - picture.width) / 2f
        picture.translationY = (height - picture.height) / 2f
    }
}

/**
 * The switch of Flyme, which comes right after the one of HyperOS in the same row. That one stays in charge and gets the
 * touches, and this one only shows what it says.
 */
@SuppressLint("ViewConstructor")
internal class FlymeSwitch(context: android.content.Context) : View(context), ViewTreeObserver.OnPreDrawListener {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val mix = android.animation.ArgbEvaluator()
    private val dp = PanelLook(context).dp(1f)
    private var button: CompoundButton? = null
    private var isOn = false
    private var at = 0f
    private var run: android.animation.ValueAnimator? = null
    private var tones = intArrayOf(0, 0, 0)

    /** Called before each picture. */
    var looked: () -> Unit = {}

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun follow(button: CompoundButton, colors: FlymeColors) {
        tones = intArrayOf(colors.switchOff, colors.discOn, colors.thumb)
        if (this.button !== button) {
            this.button = button
            run?.cancel()
            isOn = button.isChecked
            at = if (isOn) 1f else 0f
        }
        hide(button)
        visibility = button.visibility
        invalidate()
    }

    /**
     * It has to count as visible for HyperOS, and takes its own size whatever it is given. So nothing of it is let through, and
     * it takes back the room it needs, which puts it below this one. Its alpha would not do: it says in `onSetAlpha` that it
     * sees to that itself, and Android then draws it in full.
     */
    private fun hide(button: CompoundButton) {
        button.clipBounds = NOTHING
        val any = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        button.measure(any, any)
        val lp = button.layoutParams as? android.widget.LinearLayout.LayoutParams ?: return
        lp.marginStart = 0
        lp.marginEnd = -button.measuredWidth
        button.layoutParams = lp
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnPreDrawListener(this)
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnPreDrawListener(this)
        run?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onPreDraw(): Boolean {
        val it = button ?: return true
        if (visibility != it.visibility) visibility = it.visibility
        if (it.isChecked != isOn) slide(it.isChecked)
        looked()
        return true
    }

    private fun slide(on: Boolean) {
        isOn = on
        run?.cancel()
        val goal = if (on) 1f else 0f
        if (!isShown) {
            at = goal
            return invalidate()
        }
        val from = at
        run = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = SLIDE
            interpolator = FlymeSpring(570f, if (on) .81f else .69f, SLIDE)
            addUpdateListener {
                at = from + (goal - from) * (it.animatedValue as Float)
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val high = height.toFloat()
        paint.color = mix.evaluate(at.coerceIn(0f, 1f), tones[0], tones[1]) as Int
        canvas.drawRoundRect(0f, 0f, width.toFloat(), high, high / 2, high / 2, paint)
        val place = (4f + 7f + 18f * at) * dp
        paint.color = tones[2]
        canvas.drawCircle(if (layoutDirection == LAYOUT_DIRECTION_RTL) width - place else place, high / 2, 7f * dp, paint)
    }

    private companion object {
        const val SLIDE = 420L
        val NOTHING = Rect()
    }
}

/** Flyme's ring for what is still to come. */
@SuppressLint("ViewConstructor")
internal class FlymeRing(context: android.content.Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onDraw(canvas: Canvas) {
        val thick = PanelLook(context).dp(3f)
        paint.strokeWidth = thick
        paint.strokeCap = Paint.Cap.BUTT
        paint.color = 0x14000000
        canvas.drawArc(thick / 2, thick / 2, width - thick / 2, height - thick / 2, 0f, 360f, false, paint)
        paint.color = 0xFF1F7FFB.toInt()
        paint.strokeCap = Paint.Cap.ROUND
        val (start, sweep) = arc(AnimationUtils.currentAnimationTimeMillis() % ROUND / ROUND.toFloat())
        canvas.drawArc(thick / 2, thick / 2, width - thick / 2, height - thick / 2, start, sweep, false, paint)
        postInvalidateOnAnimation()
    }

    companion object {
        const val ROUND = 1760L

        /** Where the arc begins and how long it is, in degrees, at [part] of its way round */
        fun arc(part: Float): Pair<Float, Float> =
            if (part < .5f) -90f + 840f * part to -288f * part else 330f + 600f * (part - .5f) to -288f * (1f - part)
    }
}
