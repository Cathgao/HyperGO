package com.eggfine.hypergo.hook.rules.systemui.notifcc

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.controls.Control
import android.service.controls.actions.BooleanAction
import android.service.controls.templates.ControlTemplate
import android.service.controls.templates.TemperatureControlTemplate
import android.service.controls.templates.ToggleRangeTemplate
import android.service.controls.templates.ToggleTemplate
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import com.eggfine.hypergo.hook.core.CcLayout
import com.eggfine.hypergo.hook.core.CcSize
import com.eggfine.hypergo.hook.core.CcSlots
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.SafeModeFuse
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.concurrent.Executors

/**
 * The first devices of the smart home panel, as round switches in the card that opens it.
 *
 * Only a view is laid into the card of HyperOS. The card decides as ever whether it is there, and opens the panel where no
 * device is touched. Devices, their pictures and their states come from the part of HyperOS that fills the panel as well: it
 * is asked for the few devices of the card while the control centre is open, and never while the panel itself is in use.
 *
 * Read in the plugin 18.3.2.57.0 (HyperOS 4.0.6) and 18.3.2.91.0 (4.0.10), which are the same here.
 */
internal class HomeCard(private val module: XposedModule, private val loader: ClassLoader, private val config: HookConfigStore) {
    /** A device of the panel. [info] is what HyperOS wants back to act on it. */
    private class Device(val id: String, val name: String, val info: Any)

    private val main = Handler(Looper.getMainLooper())
    private val worker by lazy { Executors.newSingleThreadExecutor { Thread(it, "HyperGO-home") } }

    /** `DeviceControlsEntryController` */
    private var entry: Any? = null
    private var card: ViewGroup? = null
    private var view: HomeView? = null
    private var devices = emptyList<Device>()
    private var provider: ComponentName? = null

    // What is known about the devices, kept for the next time
    private val states = HashMap<String, Control>()
    private val pictures = HashMap<String, Pair<Icon, Drawable?>>()
    private val taps = HomeTaps()

    /** The subscription of this card. The panel has its own, which is none of our business. */
    private var mine: Any? = null

    private fun wanted() = config.moduleEnabled && config.system.notifCc.run { ccLayoutOn && ccHomeDevices && !ccFlyme } && !SafeModeFuse.isTripped(FUSE)

    fun install(handles: MutableList<XposedInterface.HookHandle>) {
        val owner = ReflectHelper.loadClassOrNull(loader, ENTRY, module) ?: return
        val bind = ReflectHelper.findMethodByNameOrR8(owner, "onBindViewHolder", 0) ?: return
        ReflectHelper.hookAfter(module, "cc_home_bind", bind) { chain, _ ->
            entry = chain.thisObject
            card = ReflectHelper.getFieldValue<View>(ReflectHelper.invokeMethod(entry, "getHolder"), "itemView") as? ViewGroup
            sync()
        }?.let(handles::add) ?: return
        val controller = ReflectHelper.loadClassOrNull(loader, "miui.systemui.devicecontrols.controller.ControlsControllerImpl", module) ?: return
        ReflectHelper.findMethodExactOrR8(controller, "refreshStatus", ComponentName::class.java, Control::class.java)?.let { method ->
            ReflectHelper.hookAfter(module, "cc_home_state", method) { chain, _ ->
                val control = chain.getArg(1) as? Control
                if (control != null && wanted()) main.post { learn(control) }
            }?.let(handles::add)
        }
        // The panel has taken the subscription for itself, and the card may have been there all the time.
        val panel = ReflectHelper.loadClassOrNull(loader, "miui.systemui.devicecontrols.ui.MiuiControlsUiControllerImpl", module) ?: return
        ReflectHelper.findMethodByNameOrR8(panel, "hide", 0)?.let { method ->
            ReflectHelper.hookAfter(module, "cc_home_panel", method) { _, _ -> main.post { if (view?.isShown == true) seen(true) } }?.let(handles::add)
        }
    }

    fun refresh() = sync()

    /** Puts the devices into the card, or gives it back. */
    private fun sync() {
        val card = card ?: return
        try {
            devices = if (wanted()) read() else emptyList()
            if (devices.isEmpty()) return undress()
            val view = view?.takeIf { it.parent === card } ?: HomeView(card.context, ::seen).also {
                undress()
                // Its card asks for the names of all views in it.
                it.id = View.generateViewId()
                card.addView(it, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                view = it
            }
            for (part in native(card)) part.alpha = 0f
            view.fill(devices.size + 1) { spot, i -> prepare(spot, i) }
            show()
        } catch (error: Throwable) {
            HookLogger.warn(module, "cc_home", "card", error)
            SafeModeFuse.recordFailure(module, FUSE, error)
            runCatching(::undress)
        }
    }

    private fun undress() {
        stop()
        val old = view ?: return
        val parent = old.parent as? ViewGroup
        parent?.removeView(old)
        parent?.let(::native)?.forEach { it.alpha = 1f }
        view = null
    }

    /** The picture and the name of HyperOS */
    private fun native(card: ViewGroup) = (0 until card.childCount).map(card::getChildAt).filter { it !is HomeView }

    private fun controller(): Any? {
        val presenter = (ReflectHelper.getFieldValue<Any>(entry, "deviceControlsPresenter") as? java.util.Optional<*>)?.orElse(null)
        return ReflectHelper.getFieldValue<Any>(ReflectHelper.getFieldValue<Any>(presenter, "deviceControlsModel"), "controlsController")
    }

    /** The home that the panel shows, and the devices that come first there. Scenes are no devices. */
    private fun read(): List<Device> {
        val controller = controller() ?: return emptyList()
        val home = ReflectHelper.invokeMethod(controller, "getPreferredStructure") ?: return emptyList()
        provider = ReflectHelper.getFieldValue<ComponentName>(home, "componentName")
        return ReflectHelper.getFieldValue<List<*>>(home, "controls").orEmpty().filterNotNull().mapNotNull { info ->
            val id = ReflectHelper.getFieldValue<String>(info, "controlId") ?: return@mapNotNull null
            if (id.startsWith(SCENE)) null else Device(id, ReflectHelper.getFieldValue<CharSequence>(info, "controlTitle")?.toString().orEmpty(), info)
        }.take(HomeTaps.devices(cells()))
    }

    private fun cells() = CcLayout.parse(config.system.notifCc.ccLayout)?.get(CcLayout.HOME)?.w ?: CcLayout.COLUMNS

    // region While the control centre is open

    private val start = Runnable { subscribe() }
    private val leave = Runnable { unbind() }

    private fun seen(isSeen: Boolean) {
        main.removeCallbacks(start)
        if (!isSeen) return stop()
        main.removeCallbacks(leave)
        show()
        // Not while everything still moves.
        main.postDelayed(start, AFTER_OPENING)
    }

    private fun binding() = ReflectHelper.getFieldValue<Any>(controller(), "bindingController")
    private fun subscriber() = ReflectHelper.getFieldValue<Any>(binding(), "statefulControlSubscriber")

    private fun subscribe() {
        val controller = controller() ?: return
        // The order may have changed in the panel.
        val before = devices.map { it.id }
        if (read().map { it.id } != before) sync()
        if (view == null || devices.isEmpty() || ReflectHelper.invokeMethod(controller, "getLoadingData") == true) return
        runCatching {
            val home = ReflectHelper.invokeMethod(controller, "getPreferredStructure") ?: return
            val part = home.javaClass.declaredConstructors.first { it.parameterCount == 4 }.apply { isAccessible = true }
                .newInstance(provider, ReflectHelper.getFieldValue<CharSequence>(home, "structure"), devices.map { it.info }, false)
            ReflectHelper.invokeMethod(controller, "subscribeToFavorites", part)
            mine = subscriber()
        }.onFailure { HookLogger.warn(module, "cc_home", "subscribe", it) }
    }

    private fun stop() {
        main.removeCallbacks(start)
        val old = mine ?: return
        mine = null
        if (subscriber() !== old) return
        ReflectHelper.invokeMethod(controller(), "unsubscribe")
        // The app of the devices need not stay awake for a closed panel. It is kept for a moment, as many open it again.
        main.postDelayed(leave, AFTER_CLOSING)
    }

    private fun unbind() {
        if (mine == null && subscriber() == null) ReflectHelper.invokeMethod(binding(), "unbind")
    }

    // endregion

    // region The devices

    private fun learn(control: Control) {
        states[control.controlId] = control
        val icon = control.customIcon
        if (icon != null && pictures[control.controlId]?.first !== icon) {
            val old = pictures[control.controlId]?.second
            pictures[control.controlId] = icon to old
            val context = view?.context
            if (context != null) worker.execute {
                val picture = runCatching { icon.loadDrawable(context) }.getOrNull() ?: return@execute
                main.post {
                    pictures[control.controlId] = icon to picture
                    show()
                }
            }
        }
        if (devices.any { it.id == control.controlId }) show()
    }

    private fun isOn(control: Control?): Boolean? = when (val template = control?.controlTemplate) {
        is ToggleTemplate -> template.isChecked
        is ToggleRangeTemplate -> template.isChecked
        is TemperatureControlTemplate -> (template.template as? ToggleTemplate)?.isChecked
        else -> null
    }

    /** The part of a device that switches it, where it has one. */
    private fun switchOf(control: Control): ControlTemplate? =
        control.controlTemplate.let { if (it is TemperatureControlTemplate) it.template else it }.takeIf { it is ToggleTemplate || it is ToggleRangeTemplate }

    private fun show() {
        val view = view ?: return
        val now = SystemClock.uptimeMillis()
        for ((i, device) in devices.withIndex()) {
            val control = states[device.id]
            val spot = view.getChildAt(i) as? HomeSpot ?: continue
            val on = isOn(control)?.let { taps.shown(device.id, it, now) }
            spot.show(pictures[device.id]?.second, device.name, on == true, control == null || control.status == Control.STATUS_OK)
            spot.contentDescription = listOf(device.name, control?.statusText).filterNot { it.isNullOrBlank() }.joinToString(", ")
        }
    }

    private fun prepare(spot: HomeSpot, index: Int) {
        val device = devices.getOrNull(index)
        if (device == null) {
            spot.more()
            spot.contentDescription = (native(card ?: return).firstOrNull { it is android.widget.TextView } as? android.widget.TextView)?.text
        }
        spot.setOnClickListener { if (device == null) card?.performClick() else tap(it, device) }
        spot.setOnLongClickListener { if (device == null) card?.performLongClick() else page(it, device); true }
    }

    /** Switches the device. The panel is for all that is not simply on or off, and for a phone that is locked. */
    private fun tap(view: View, device: Device) {
        val control = states[device.id]
        val template = control?.let(::switchOf)
        val isLocked = view.context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false
        if (control == null || template == null || control.status != Control.STATUS_OK || isLocked) {
            card?.performClick()
            return
        }
        // HyperOS only passes on what is said during a subscription. Right after opening there may be none yet.
        if (mine == null || mine !== subscriber()) subscribe()
        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        val now = SystemClock.uptimeMillis()
        val goal = !taps.shown(device.id, isOn(control) == true, now)
        ReflectHelper.invokeMethod(controller(), "action", provider, device.info, BooleanAction(template.templateId, goal))
        taps.tap(device.id, goal, now)
        show()
        // By then it has happened, or it did not work.
        main.postDelayed(::show, HomeTaps.PATIENCE + 100)
    }

    /** The page of the device in its app */
    private fun page(view: View, device: Device) {
        val intent = states[device.id]?.appIntent ?: return Unit.also { card?.performLongClick() }
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(entry, "activityStarter"), "startPendingIntentDismissingKeyguard", intent)
    }

    // endregion

    private companion object {
        const val ENTRY = "miui.systemui.controlcenter.panel.main.devicecontrol.DeviceControlsEntryController"
        const val FUSE = "cc_home"

        /** How HyperOS tells scenes from devices */
        const val SCENE = "mise:"
        const val AFTER_OPENING = 400L
        const val AFTER_CLOSING = 30_000L
    }
}

/** Shows what a tap is going to do until the device says so itself, which takes a moment. Nothing here knows Android. */
internal class HomeTaps {
    private class Tap(val goal: Boolean, val at: Long)

    private val open = HashMap<String, Tap>()

    fun tap(id: String, goal: Boolean, now: Long) {
        open[id] = Tap(goal, now)
    }

    /** [real] is the last that the device said. */
    fun shown(id: String, real: Boolean, now: Long): Boolean {
        val tap = open[id] ?: return real
        if (tap.goal != real && now - tap.at < PATIENCE) return tap.goal
        open -= id
        return real
    }

    companion object {
        const val PATIENCE = 5000L

        /** How many devices a card of so many [cells] has beside the button for all of them. */
        fun devices(cells: Int) = CcSlots.room(CcSize(cells, 1)) - 1
    }
}

/** Lies in the card of HyperOS, and says when somebody can see it. */
@SuppressLint("ViewConstructor")
internal class HomeView(context: Context, private val seen: (Boolean) -> Unit) : GroupView(context) {
    private var wasSeen = false

    fun fill(count: Int, prepare: (HomeSpot, Int) -> Unit) {
        while (childCount > count) removeViewAt(childCount - 1)
        while (childCount < count) addView(HomeSpot(context))
        for (i in 0 until count) prepare(getChildAt(i) as HomeSpot, i)
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (isVisible == wasSeen) return
        wasSeen = isVisible
        seen(isVisible)
    }
}

/** A device, or the three dots for all of them */
@SuppressLint("ViewConstructor")
internal class HomeSpot(context: Context) : View(context) {
    private val look = PanelLook(context)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fade = FlymeFade(this, 1)
    private var picture: Drawable? = null
    private var name = ""
    private var isMore = false
    private var isThere = true

    init {
        FlymeDraw.press(this)
    }

    fun more() {
        isMore = true
        fade.show(false, OFF)
    }

    fun show(picture: Drawable?, name: String, isOn: Boolean, isThere: Boolean) {
        isMore = false
        this.picture = picture
        this.name = name
        this.isThere = isThere
        fade.show(isShown, if (isOn) ON else OFF)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val x = width / 2f
        val y = height / 2f
        paint.color = fade[0]
        canvas.drawCircle(x, y, minOf(x, y), paint)
        if (isMore) {
            paint.color = 0xCCFFFFFF.toInt()
            for (i in -1..1) canvas.drawCircle(x + i * look.dp(8f), y, look.dp(2.3f), paint)
            return
        }
        val it = picture
        if (it == null) {
            // Until the picture comes, and for devices without one
            paint.color = 0xCCFFFFFF.toInt()
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = width * .36f
            canvas.drawText(name.take(1), x, y - (paint.ascent() + paint.descent()) / 2, paint)
            return
        }
        // The pictures are photos of the devices, as wide or as high as they like.
        val most = width * .62f
        val wide = it.intrinsicWidth.takeIf { side -> side > 0 }?.toFloat() ?: most
        val high = it.intrinsicHeight.takeIf { side -> side > 0 }?.toFloat() ?: most
        val part = most / maxOf(wide, high) / 2
        it.setBounds((x - wide * part).toInt(), (y - high * part).toInt(), (x + wide * part).toInt(), (y + high * part).toInt())
        it.alpha = if (isThere) 255 else 100
        it.draw(canvas)
    }

    private companion object {
        const val ON = 0xEBFFFFFF.toInt()
        const val OFF = 0x24FFFFFF
    }
}
