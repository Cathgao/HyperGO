package com.eggfine.hypergo.hook.rules.systemui.notifcc

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.ImageView
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrings
import com.eggfine.hypergo.hook.rules.systemui.HostIds
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.SafeModeFuse
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference

/** Opens the editor of the panel as the button of HyperOS below the tiles does. */
internal object PanelEditor {
    /** `EditButtonController`, which also knows everything that has to be asked here. [host] is the `MainPanelContentDistributor`. */
    fun button(host: Any?): Any? = (ReflectHelper.invokeMethod(host, "getChildControllers") as? List<*>)
        ?.firstOrNull { it?.javaClass?.simpleName == "EditButtonController" }

    fun open(host: Any?, loader: ClassLoader) {
        val button = button(host) ?: return
        fun lazy(name: String) = ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(button, name), "get")
        if (ReflectHelper.invokeMethod(lazy("shadeSwitchController"), "getSwitching") == true) return
        if (ReflectHelper.invokeMethod(lazy("secondaryPanelRouter"), "getInIdleState") != true) return
        val mode = loader.loadClass("miui.systemui.controlcenter.panel.main.MainPanelController\$Mode").enumConstants.orEmpty().first { (it as Enum<*>).name == "EDIT" }
        ReflectHelper.invokeMethod(lazy("qsListController"), "startQuery", mode)
    }
}

/**
 * Two buttons in the free room above the status icons: one edits the tiles, the other one opens the power menu. They lie beside
 * the header of HyperOS in the same frame, and come and go with it.
 */
internal class PanelButtons(private val module: XposedModule, private val loader: ClassLoader, private val config: HookConfigStore, private val arrived: () -> Unit) :
    ViewTreeObserver.OnPreDrawListener {
    private val main = Handler(Looper.getMainLooper())

    /** `MainPanelContentDistributor`, set by the grid. */
    var host = WeakReference<Any>(null)

    private class Stock(val frame: ViewGroup, val header: ViewGroup) {
        private fun find(name: String): View? = HostIds.id(header.resources, SYSTEM_UI, name).takeIf { it != 0 }?.let(header::findViewById)
        val date: View = checkNotNull(find("normal_control_center_date_view")) { "date" }
        val rows = listOfNotNull(date, find("normal_control_center_status_bar"), find("normal_control_center_carrier_layout"))
    }

    private var stock: Stock? = null
    private var buttons = emptyList<View>()

    /** They are in their place, so the button below the tiles can go. */
    val isThere: Boolean get() = buttons.isNotEmpty()

    private fun wanted() = config.moduleEnabled && config.system.notifCc.run { ccLayoutOn && ccTopButtons && !ccFlyme } && !SafeModeFuse.isTripped(FUSE)

    fun install(handles: MutableList<XposedInterface.HookHandle>) {
        val panel = ReflectHelper.loadClassOrNull(loader, "miui.systemui.controlcenter.panel.main.MainPanelController", module) ?: return
        val method = ReflectHelper.findMethodByNameOrR8(panel, "overrideHeaderLayoutParams", 1) ?: return
        ReflectHelper.hookAfter(module, "cc_buttons", method) { _, _ -> if (wanted() && !isThere) main.post(::refresh) }?.let(handles::add)
    }

    fun refresh() {
        if (!wanted()) return detach()
        if (!isThere && attach()) arrived()
    }

    private fun attach(): Boolean = runCatching {
        val view = ReflectHelper.invokeMethod(host.get(), "getView") as? View ?: return false
        val root = view.rootView
        val header = HostIds.id(root.resources, SYSTEM_UI, "normal_control_center_header_view").takeIf { it != 0 }?.let { root.findViewById<View>(it) } as? ViewGroup ?: return false
        val frame = header.parent as? FrameLayout ?: return false
        val stock = Stock(frame, header)
        val context = view.context
        val made = listOf(
            button(context, "edit", R.string.cc_fly_edit, Gravity.START) { PanelEditor.open(host.get(), loader) },
            button(context, "power", R.string.cc_power, Gravity.END) { power() }
        )
        for (it in made) frame.addView(it)
        this.stock = stock
        buttons = made
        frame.viewTreeObserver.addOnPreDrawListener(this)
        true
    }.getOrElse { failed(it); false }

    private fun button(context: Context, mark: String, words: Int, side: Int, click: () -> Unit) = ImageView(context).apply {
        val look = PanelLook(context)
        val size = look.dp(SIZE).toInt()
        layoutParams = FrameLayout.LayoutParams(size, size, Gravity.TOP or side)
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0x24FFFFFF)
            setStroke(look.dp(1f).toInt(), 0x40FFFFFF)
        }
        setImageDrawable(PanelMark(mark))
        scaleType = ImageView.ScaleType.FIT_XY
        contentDescription = HookStrings.get(module, context, words)
        visibility = View.INVISIBLE
        FlymeDraw.press(this)
        setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            runCatching(click).onFailure { error -> HookLogger.warn(module, "cc_buttons", mark, error) }
        }
    }

    /** The menu of the power key. System UI may ask the window manager for it. */
    private fun power() {
        val manager = ReflectHelper.invokeStaticMethod(Class.forName("android.view.WindowManagerGlobal"), "getWindowManagerService")
        ReflectHelper.invokeMethod(manager, "showGlobalActions")
    }

    private fun detach() {
        val stock = stock ?: return
        runCatching { stock.frame.viewTreeObserver.removeOnPreDrawListener(this) }
        buttons.forEach(stock.frame::removeView)
        buttons = emptyList()
        this.stock = null
    }

    private fun failed(error: Throwable) {
        HookLogger.warn(module, "cc_buttons", "header", error)
        SafeModeFuse.recordFailure(module, FUSE, error)
        // Not from within a frame, as the views must not change there.
        main.post { runCatching(::detach) }
    }

    override fun onPreDraw(): Boolean {
        runCatching(::follow).onFailure(::failed)
        return true
    }

    /** With each frame: as visible as the header, right above what stands there first, and hanging down with it. */
    private fun follow() {
        val stock = stock ?: return
        val isUpright = stock.header.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
        val alpha = if (isUpright && stock.header.visibility == View.VISIBLE) stock.header.alpha * stock.date.alpha else 0f
        val visibility = if (alpha > .01f) View.VISIBLE else View.INVISIBLE
        for (it in buttons) if (it.visibility != visibility) it.visibility = visibility
        if (visibility != View.VISIBLE) return
        val look = PanelLook(buttons.first().context)
        val size = look.dp(SIZE)
        val top = stock.rows.filter { it.isShown && it.height > 0 }.minOfOrNull { top(it, stock.frame) + it.translationY } ?: return
        // Beside the camera, and not in the edge of the screen.
        val y = maxOf(top - size - look.dp(8f), look.dp(6f))
        val inset = (stock.frame.width - stock.header.width) / 2f + look.size("control_center_universal_margin", 7f) + look.dp(8f)
        for ((i, button) in buttons.withIndex()) {
            button.alpha = alpha
            button.translationY = y - button.top
            val inward = if ((i == 0) == (button.layoutDirection == View.LAYOUT_DIRECTION_LTR)) inset else -inset
            // From one panel to the other the headers of HyperOS move towards each other.
            button.translationX = inward + stock.date.translationX
        }
    }

    private fun top(view: View, frame: View): Float {
        var sum = 0
        var at: View? = view
        while (at != null && at !== frame) {
            sum += at.top
            at = at.parent as? View
        }
        return sum.toFloat()
    }

    private companion object {
        const val SYSTEM_UI = "com.android.systemui"
        const val FUSE = "cc_buttons"
        const val SIZE = 38f
    }
}

/** The pictures of the two buttons, drawn on a field of 38 by 38. */
private class PanelMark(private val name: String) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    override fun draw(canvas: Canvas) {
        val unit = bounds.width() / 38f
        val x = bounds.exactCenterX()
        val y = bounds.exactCenterY()
        paint.strokeWidth = 2.2f * unit
        if (name == "edit") {
            canvas.drawLine(x - 9 * unit, y, x + 9 * unit, y, paint)
            canvas.drawLine(x, y - 9 * unit, x, y + 9 * unit, paint)
        } else {
            val r = 9.5f * unit
            canvas.drawArc(x - r, y - r, x + r, y + r, -52f, 284f, false, paint)
            canvas.drawLine(x, y - 11.5f * unit, x, y - 2.5f * unit, paint)
        }
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(filter: ColorFilter?) {
        paint.colorFilter = filter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
