package com.eggfine.hypergo.hook.rules.systemui.notifcc

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.ProgressBar
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrings
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.Executors
import kotlin.math.hypot

/**
 * A tap on the sun of the brightness slider switches the automatic brightness, and an A beside the sun says that it is on.
 *
 * To HyperOS any finger on the slider is a change of the brightness, and it writes the value even if the finger never
 * moved. So one that comes down on the sun is kept from it until it is known what it wants, see [IconPress].
 *
 * The slider of the panel, in every layout and under the look of Flyme, and the large one that a long press opens are the
 * same views of HyperOS.
 */
internal class BrightnessIcon(private val module: XposedModule, private val loader: ClassLoader, private val config: HookConfigStore) {
    private val suns: MutableSet<Sun> = Collections.newSetFromMap(WeakHashMap())
    private val main = Handler(Looper.getMainLooper())
    private val worker by lazy { Executors.newSingleThreadExecutor { Thread(it, "HyperGO-auto-brightness") } }

    private fun isOn() = config.moduleEnabled && config.system.notifCc.ccBrightnessIconAuto

    fun install(handles: MutableList<XposedInterface.HookHandle>) {
        val slider = ReflectHelper.loadClassOrNull(loader, "miui.systemui.controlcenter.widget.VerticalSeekBar", module) ?: return
        val touch = ReflectHelper.findMethodExactOrR8(slider, "onTouchEvent", MotionEvent::class.java) ?: return
        // The volume has the same slider, so nothing is hooked there before it is needed.
        config.whenSystemNeeds({ it.notifCc.ccBrightnessIconAuto }) {
            ReflectHelper.hookSafe(module, "cc_sun_touch", touch) { chain ->
                val sun = (chain.thisObject as? View)?.getTag(TAG) as? Sun
                val event = chain.args[0] as? MotionEvent
                if (sun != null && event != null && sun.takes(event)) true else chain.proceed()
            }?.let(handles::add)
        }
        after(handles, "panel.main.brightness.BrightnessSliderController", "onBindViewHolder", 0) { owner ->
            val binding = ReflectHelper.invokeMethod(ReflectHelper.invokeMethod(owner, "getSliderHolder"), "getBinding")
            know(ReflectHelper.getFieldValue(binding, "slider"), ReflectHelper.getFieldValue(binding, "icon"), owner)
        }
        after(handles, "panel.secondary.brightness.BrightnessPanelSliderDelegate", "prepareShow", 1) { owner ->
            know(ReflectHelper.invokeMethod(owner, "getVSlider") as? ProgressBar, ReflectHelper.invokeMethod(owner, "getVIcon") as? View, owner)
        }
    }

    private fun after(handles: MutableList<XposedInterface.HookHandle>, owner: String, name: String, count: Int, action: (Any) -> Unit) {
        val type = ReflectHelper.loadClassOrNull(loader, "miui.systemui.controlcenter.$owner", module) ?: return
        val method = ReflectHelper.findMethodByNameOrR8(type, name, count) ?: return
        ReflectHelper.hookAfter(module, "cc_sun_$name", method) { chain, _ -> chain.thisObject?.let(action) }?.let(handles::add)
    }

    /** The slider is bound again whenever the panel is laid out anew. */
    private fun know(slider: ProgressBar?, icon: View?, owner: Any) {
        if (slider == null || icon == null) return
        val sun = slider.getTag(TAG) as? Sun ?: Sun(slider, icon, ReflectHelper.getFieldValue(owner, "brightnessController")).also {
            slider.setTag(TAG, it)
            suns += it
        }
        sun.refresh()
    }

    fun refresh() = suns.toList().forEach { it.refresh() }

    /** One slider with its icon. It is kept by the slider. */
    private inner class Sun(private val slider: ProgressBar, private val icon: View, private val controller: Any?) :
        ContentObserver(main), View.OnAttachStateChangeListener {
        private val press = IconPress(ViewConfiguration.get(slider.context).scaledTouchSlop.toFloat(), ViewConfiguration.getLongPressTimeout().toLong())
        private val letter = AutoLetter(icon, slider)
        private val at = IntArray(2)
        private var isAuto = false
        private var isListening = false
        private var isHandingOver = false
        /** How many switches are not written yet. */
        private var pending = 0
        /** Another user has a setting of their own, and nothing tells the observer that it is another one now. */
        private val users = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = refresh()
        }

        init {
            slider.addOnAttachStateChangeListener(this)
            if (slider.accessibilityDelegate == null) slider.accessibilityDelegate = Speech()
        }

        /** HyperOS knows whether there is a sensor, and whether an administrator has the brightness locked. */
        private fun works() = isOn() && ReflectHelper.getFieldValue<Boolean>(controller, "mAutomaticAvailable") != false &&
            ReflectHelper.getFieldValue<Any>(slider, "enforcedAdmin") == null

        /** True when HyperOS is to know nothing of [event]. */
        fun takes(event: MotionEvent): Boolean {
            if (isHandingOver) return false
            // The panel has already found that the finger moves the slider.
            val isDragged = ReflectHelper.getFieldValue<Boolean>(slider, "tracking") == true
            val age = event.eventTime - event.downTime
            if (press.isHeld && !isDragged && isLongPress(event)) press.open()
            val next = when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> press.down(!isDragged && works() && isOnIcon(event), event.rawX, event.rawY)
                MotionEvent.ACTION_MOVE ->
                    if (isDragged) press.drag() else press.move(event.rawX, event.rawY, age, slider.hasOnLongClickListeners())
                MotionEvent.ACTION_UP -> if (isDragged) press.drag() else press.up(age)
                MotionEvent.ACTION_CANCEL -> press.cancel()
                else -> if (isDragged) press.drag() else press.another()
            }
            when (next) {
                IconPress.Next.PASS -> return false
                IconPress.Next.GIVE -> {
                    handOver(event)
                    return false
                }
                // As the slider does with a finger of its own, or the panel takes one that first goes sideways.
                IconPress.Next.KEEP -> if (event.actionMasked == MotionEvent.ACTION_DOWN) slider.parent?.requestDisallowInterceptTouchEvent(true)
                IconPress.Next.TAP -> switch()
            }
            // The slider still gives way under the finger, and a long press opens the large one.
            ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(slider, "touchAnim"), "onTouchEvent", event)
            return true
        }

        /**
         * Pressing firmly is a long press before its time. And one that has already opened the large slider counts even if
         * the event is a little older than that.
         */
        private fun isLongPress(event: MotionEvent): Boolean {
            if (!slider.hasOnLongClickListeners()) return false
            if (event.actionMasked == MotionEvent.ACTION_MOVE && event.classification == MotionEvent.CLASSIFICATION_DEEP_PRESS) return true
            val detector = ReflectHelper.getFieldValue<Any>(ReflectHelper.getFieldValue<Any>(slider, "touchAnim"), "gestureDetector")
            return ReflectHelper.getFieldValue<Boolean>(detector, "mInLongPress") == true
        }

        /** The brightness starts to follow the finger from where it is now, so that it does not jump. */
        private fun handOver(event: MotionEvent) {
            val down = MotionEvent.obtain(event)
            isHandingOver = true
            try {
                down.action = MotionEvent.ACTION_DOWN
                slider.onTouchEvent(down)
                // The finger has moved, and must not count as a long press if it rests from here on.
                down.action = MotionEvent.ACTION_CANCEL
                val touchAnim = ReflectHelper.getFieldValue<Any>(slider, "touchAnim")
                ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(touchAnim, "gestureDetector"), "onTouchEvent", down)
            } finally {
                isHandingOver = false
                down.recycle()
            }
        }

        private fun isOnIcon(event: MotionEvent): Boolean {
            if (!icon.isAttachedToWindow || icon.width == 0) return false
            icon.getLocationOnScreen(at)
            val room = ((TOUCH * icon.resources.displayMetrics.density - icon.width) / 2f).coerceAtLeast(0f)
            return event.rawX in at[0] - room..at[0] + icon.width + room && event.rawY in at[1] - room..at[1] + icon.height + room
        }

        private fun switch() {
            val resolver = slider.context.contentResolver
            val next = !(if (pending == 0) AutoBrightness.isOn(resolver) else isAuto)
            show(next, true)
            slider.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)
            pending++
            worker.execute {
                val isDone = AutoBrightness.set(resolver, next)
                main.post {
                    pending--
                    if (!isDone) HookLogger.warn(module, "auto_brightness_not_set", "on=$next")
                    refresh()
                }
            }
        }

        fun refresh() {
            listen(slider.isAttachedToWindow && works())
            if (pending == 0) show(isListening && AutoBrightness.isOn(slider.context.contentResolver), slider.isShown)
        }

        private fun show(on: Boolean, isAnimated: Boolean) {
            isAuto = on
            letter.show(on, isAnimated)
        }

        private fun listen(on: Boolean) {
            if (on == isListening) return
            isListening = on
            val resolver = slider.context.contentResolver
            // The system interface belongs to the first user, whoever is using the phone.
            if (on) {
                ReflectHelper.invokeMethod(resolver, "registerContentObserver", AutoBrightness.uri, false, this, AutoBrightness.ALL_USERS)
                runCatching { slider.context.registerReceiver(users, IntentFilter(USER_SWITCHED), Context.RECEIVER_NOT_EXPORTED) }
                    .onFailure { HookLogger.warn(module, "auto_brightness_users", "watch reason=${it.javaClass.simpleName}", it) }
            } else {
                resolver.unregisterContentObserver(this)
                runCatching { slider.context.unregisterReceiver(users) }
            }
        }

        override fun onChange(selfChange: Boolean) = refresh()
        override fun onViewAttachedToWindow(view: View) = refresh()
        override fun onViewDetachedFromWindow(view: View) {
            press.cancel()
            listen(false)
            show(false, false)
        }

        /** The icon cannot be reached with a screen reader, so the slider says the state and offers the switch. */
        private inner class Speech : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                if (!works()) return
                val state = text(if (isAuto) R.string.auto_brightness_is_on else R.string.auto_brightness_is_off)
                info.contentDescription = listOfNotNull(info.contentDescription, state).joinToString()
                info.addAction(AccessibilityNodeInfo.AccessibilityAction(TAG, text(R.string.switch_auto_brightness)))
            }

            override fun performAccessibilityAction(host: View, action: Int, args: Bundle?): Boolean {
                if (action != TAG || !works()) return super.performAccessibilityAction(host, action, args)
                switch()
                return true
            }

            private fun text(id: Int) = HookStrings.get(module, slider.context, id)
        }
    }

    private companion object {
        val TAG = R.string.tap_brightness_icon_for_auto

        /** How large the field of the finger is at least, in dp. */
        const val TOUCH = 48f

        /** `Intent.ACTION_USER_SWITCHED`. */
        const val USER_SWITCHED = "android.intent.action.USER_SWITCHED"
    }
}

/** What a finger that came down on the icon wants: to tap it, to move the slider or to open the large one. */
internal class IconPress(private val slop: Float, private val longPress: Long) {
    enum class Next {
        /** Not for the icon. HyperOS does what it always does. */
        PASS,
        /** Not decided yet, or over. */
        KEEP,
        /** The slider gets the finger from here on. */
        GIVE,
        TAP
    }

    private enum class State { NONE, HELD, OPENED }

    private var state = State.NONE
    private var x = 0f
    private var y = 0f

    /** Not decided yet. */
    val isHeld get() = state == State.HELD

    fun down(isOnIcon: Boolean, x: Float, y: Float): Next {
        this.x = x
        this.y = y
        state = if (isOnIcon) State.HELD else State.NONE
        return if (isOnIcon) Next.KEEP else Next.PASS
    }

    /** [age] is the time since the finger came down, and [opens] says whether a long press does anything. */
    fun move(x: Float, y: Float, age: Long, opens: Boolean): Next = when {
        state != State.HELD -> kept()
        opens && age >= longPress -> open()
        hypot(x - this.x, y - this.y) > slop -> drag()
        else -> Next.KEEP
    }

    /** The long press has happened, and the rest of the gesture means nothing. */
    fun open(): Next {
        if (state == State.HELD) state = State.OPENED
        return kept()
    }

    /** Also after a long press, if HyperOS itself has taken the finger for one that moves the slider. */
    fun drag(): Next {
        if (state == State.NONE) return Next.PASS
        state = State.NONE
        return Next.GIVE
    }

    /** A second finger. The slider follows the two as it always does, but not once the large one is open. */
    fun another(): Next = if (state == State.HELD) drag() else kept()

    fun up(age: Long): Next {
        val isTap = state == State.HELD && age < longPress
        return kept().also { state = State.NONE }.let { if (isTap) Next.TAP else it }
    }

    fun cancel(): Next = kept().also { state = State.NONE }

    private fun kept() = if (state == State.NONE) Next.PASS else Next.KEEP
}

/** The setting of the user who is using the phone, written as the tile of HyperOS does. */
private object AutoBrightness {
    const val ALL_USERS = -1
    private const val CURRENT_USER = -2
    private const val FORGET = 16777214
    private const val SERVICE = "android.view.android.hardware.display.IDisplayManager"
    val uri get() = Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS_MODE)

    fun isOn(resolver: ContentResolver) = ReflectHelper.invokeStaticMethod(
        Settings.System::class.java, "getIntForUser", resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0, CURRENT_USER
    ) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC

    fun set(resolver: ContentResolver, on: Boolean): Boolean {
        if (!on) runCatching { forget() }
        val mode = if (on) Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC else Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        return ReflectHelper.invokeStaticMethod(
            Settings.System::class.java, "putIntForUser", resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, mode, CURRENT_USER
        ) == true
    }

    /** What the user has changed while it was automatic no longer counts once it is switched on again. */
    @SuppressLint("PrivateApi")
    private fun forget() {
        val display = ReflectHelper.invokeStaticMethod(Class.forName("android.os.ServiceManager"), "getService", "display") as? IBinder ?: return
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(SERVICE)
            display.transact(FORGET, data, reply, 0)
        } finally {
            reply.recycle()
            data.recycle()
        }
    }
}

/** The A at the upper right of the sun, where neither the icon of HyperOS nor that of Flyme has anything. */
private class AutoLetter(private val icon: View, private val slider: ProgressBar) : Drawable(), ViewTreeObserver.OnPreDrawListener {
    private val density = icon.resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        textSize = SIZE * density
    }
    private val sun = PanelLook(icon.context).color("toggle_slider_brightness_icon_color", SUN)
    private var parent: ViewGroup? = null
    private var animator: ValueAnimator? = null
    private var isWanted = false
    private var part = 0f
    private var alpha = 0

    fun show(on: Boolean, isAnimated: Boolean) {
        if (on == isWanted && (isAnimated || animator == null)) return
        isWanted = on
        animator?.cancel()
        animator = null
        if (on) enter()
        val target = if (on) 1f else 0f
        if (!isAnimated) return step(target)
        animator = ValueAnimator.ofFloat(part, target).apply {
            duration = 180
            addUpdateListener { step(it.animatedValue as Float) }
            start()
        }
    }

    private fun step(next: Float) {
        part = next
        invalidateSelf()
        if (next == 0f && !isWanted) leave()
    }

    private fun enter() {
        if (parent != null) return
        parent = (icon.parent as? ViewGroup)?.also { it.overlay.add(this) }
        slider.viewTreeObserver.addOnPreDrawListener(this)
        onPreDraw()
    }

    private fun leave() {
        parent?.overlay?.remove(this)
        parent = null
        slider.viewTreeObserver.removeOnPreDrawListener(this)
    }

    /** The icon and the bar below move without telling. */
    override fun onPreDraw(): Boolean {
        val parent = parent ?: return true
        // Flyme draws a sun of its own over the one of HyperOS, which it hides. The bar is blue there.
        val isFlyme = icon.transitionAlpha == 0f
        val reach = (if (isFlyme) FLYME else HYPER) * density * if (isFlyme || icon.width == 0) 1f else icon.width / (ICON * density)
        val x = icon.x + icon.width / 2f + reach
        val y = icon.y + icon.height / 2f - reach * .88f
        val half = SIZE * density * .6f
        setBounds((x - half).toInt(), (y - half).toInt(), (x + half).toInt(), (y + half).toInt())
        val filled = (slider.progress - slider.min).toFloat() / (slider.max - slider.min).coerceAtLeast(1)
        val color = if (!isFlyme && VolumeBadgeLayout.onFill(filled, y, parent.height)) sun else LIGHT
        val next = (part * icon.alpha * 255).toInt()
        if (next != alpha || paint.color or OPAQUE != color or OPAQUE) {
            alpha = next
            paint.color = color
            paint.alpha = next
            invalidateSelf()
        }
        return true
    }

    override fun draw(canvas: Canvas) {
        val box = bounds
        canvas.save()
        val scale = .6f + part * .4f
        canvas.scale(scale, scale, box.exactCenterX(), box.exactCenterY())
        canvas.drawText("A", box.exactCenterX(), box.exactCenterY() - (paint.ascent() + paint.descent()) / 2f, paint)
        canvas.restore()
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(filter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT

    private companion object {
        /** All in dp. The sun of HyperOS is drawn for a field of 34. */
        const val SIZE = 12f
        const val ICON = 34f
        const val HYPER = 18f
        const val FLYME = 14f
        const val LIGHT = Color.WHITE
        const val SUN = 0xffff9f05.toInt()
        const val OPAQUE = 0xff000000.toInt()
    }
}
