package com.eggfine.hypergo.hook.rules.systemui.notifcc

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.StateListAnimator
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.icu.util.ChineseCalendar
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.Settings
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.SafeModeFuse
import com.eggfine.hypergo.hook.rules.systemui.HostIds
import com.eggfine.hypergo.hook.rules.systemui.shade.ShadeInk
import io.github.libxposed.api.XposedInterface
import java.lang.ref.WeakReference
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.abs

/**
 * Time, date and two buttons above the cards. With the phone on its side Flyme only leaves the status icons.
 *
 * HyperOS has its header in System UI and tells it from the plugin how high it is. The bar of Flyme lies beside that
 * header in the same frame, so that it comes and goes with it. HyperOS's date is made invisible and moved up, and the
 * status icons, which stand beside it, go along with all of their animations.
 */
internal class FlymeHeader(private val skin: FlymeSkin, private val arrived: () -> Unit) : ViewTreeObserver.OnPreDrawListener {
    private val main = Handler(Looper.getMainLooper())

    /** `MainPanelContentDistributor`, set by the grid. */
    var host = WeakReference<Any>(null)

    /** The views of HyperOS */
    private class Stock(val header: ViewGroup, val frame: ViewGroup) {
        private fun <T : View> find(name: String): T? = HostIds.id(header.resources, SYSTEM_UI, name).takeIf { it != 0 }?.let { header.findViewById(it) }
        val date: View = checkNotNull(find("normal_control_center_date_view")) { "date" }
        val icons: View = checkNotNull(find("normal_control_center_status_bar")) { "icons" }
        val carrier: View? = find("normal_control_center_carrier_layout")
        val ink = ShadeInk(header)
    }

    private var stock: Stock? = null
    private var bar: FlymeHeaderBar? = null

    /** What can be read on the wallpaper */
    val ink: Int get() = bar?.ink ?: FlymeHeaderBar.LIGHT

    /** The bar is in its place, and has the button that opens the editor. */
    val isThere: Boolean get() = bar?.parent != null

    private fun wanted() = skin.active() && !SafeModeFuse.isTripped(FUSE)

    fun install(handles: MutableList<XposedInterface.HookHandle>) {
        val panel = ReflectHelper.loadClassOrNull(skin.loader, FlymeSkin.PANEL + "MainPanelController", skin.module)
        skin.after(handles, panel, "overrideHeaderLayoutParams", 1) { controller, chain ->
            if (!wanted() || !skin.suits(ReflectHelper.invokeMethod(controller, "getStyle"))) return@after
            val context = ReflectHelper.invokeMethod(controller, "getContext") as? Context ?: return@after
            (chain.getArg(0) as? ViewGroup.LayoutParams)?.height = metrics(context).height
            main.post { if (attach()) arrived() }
        }
    }

    /** Where Flyme has everything, for a panel with eight rows in the middle of the screen. In pixels. */
    private class Metrics(context: Context) {
        private val look = PanelLook(context)
        private val screen = context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds.height()
        val margin = look.size("control_center_universal_margin", 7f)
        private val row = look.size("control_center_universal_1_row_size", 71.5f) + 2 * margin

        /** The upper edge of the bar */
        val top = ((screen - look.dp(BAR + GAP) - ROWS * row + 2 * margin) / 2).coerceAtLeast(look.dp(44f))

        /** Between the status icons and the bar */
        val gap = look.dp(4f)

        /** HyperOS leaves this free above the first row, whose items have room around them. */
        val height = ((if (isTurned(context)) look.dp(36f) else top + look.dp(BAR + GAP)) - margin).toInt()
    }

    private var metrics: Metrics? = null
    private val measuredFor = Configuration()

    private fun metrics(context: Context): Metrics {
        val now = context.resources.configuration
        return metrics?.takeIf { measuredFor.diff(now) == 0 } ?: Metrics(context).also {
            metrics = it
            measuredFor.setTo(now)
        }
    }

    /** True when the bar was not there before. */
    private fun attach(): Boolean = runCatching {
        if (!wanted() || isThere) return false
        val view = ReflectHelper.invokeMethod(host.get(), "getView") as? View ?: return false
        val root = view.rootView
        val header = HostIds.id(root.resources, SYSTEM_UI, "normal_control_center_header_view").takeIf { it != 0 }?.let { root.findViewById<View>(it) } as? ViewGroup ?: return false
        val frame = header.parent as? FrameLayout ?: return false
        val stock = Stock(header, frame)
        val bar = FlymeHeaderBar(view.context, skin, ::edit)
        bar.visibility = View.INVISIBLE
        frame.addView(bar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, PanelLook(view.context).dp(BAR).toInt(), Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        this.stock = stock
        this.bar = bar
        for (it in listOfNotNull(stock.date, stock.carrier)) it.transitionAlpha = 0f
        frame.viewTreeObserver.addOnPreDrawListener(this)
        colour()
        true
    }.getOrElse { failed(it); false }

    fun refresh() {
        if (wanted()) {
            bar?.fresh()
            resize()
            return
        }
        detach()
        resize()
    }

    /** HyperOS asks for the height anew. */
    private fun resize() {
        val space = ReflectHelper.getFieldValue<Any>(host.get(), "rightHeaderSpace") ?: return
        ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(space, "mainPanelHeaderController"), "updateResources")
    }

    private fun detach() {
        val stock = stock ?: return
        runCatching { stock.frame.viewTreeObserver.removeOnPreDrawListener(this) }
        bar?.let(stock.frame::removeView)
        for (it in listOfNotNull(stock.date, stock.carrier)) it.transitionAlpha = 1f
        stock.ink.update(0f)
        (stock.date.layoutParams as? ViewGroup.MarginLayoutParams)?.let {
            it.bottomMargin = 0
            stock.date.layoutParams = it
        }
        bar = null
        this.stock = null
    }

    private fun failed(error: Throwable) {
        skin.warn("header", error)
        SafeModeFuse.recordFailure(skin.module, FUSE, error)
        // Not from within a frame, as the views must not change there.
        main.post { runCatching(::detach) }
    }

    override fun onPreDraw(): Boolean {
        runCatching(::follow).onFailure(::failed)
        return true
    }

    /** With each frame: the bar is as visible as the header of HyperOS, and hangs down like the row above the first one. */
    private fun follow() {
        val stock = stock ?: return
        val bar = bar ?: return
        if (!bar.isAttachedToWindow) return
        val isSeen = !isTurned(bar.context) && stock.header.visibility == View.VISIBLE
        val alpha = if (isSeen) stock.header.alpha * stock.date.alpha else 0f
        bar.alpha = alpha
        val visibility = if (alpha > .01f) View.VISIBLE else View.INVISIBLE
        if (bar.visibility != visibility) {
            bar.visibility = visibility
            if (visibility == View.VISIBLE) {
                bar.fresh()
                colour()
            }
        }
        if (visibility != View.VISIBLE) return
        val at = metrics(bar.context)
        val space = ReflectHelper.getFieldValue<View>(ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(host.get(), "rightHeaderSpace"), "getHolder"), "itemView")
        bar.translationY = at.top - top(stock.frame) - bar.top + (space?.translationY ?: 0f)
        // From one panel to the other the headers of HyperOS move towards each other.
        bar.translationX = if (skin.swiping() != null) stock.date.translationX else 0f
        val width = (stock.header.width - 2 * at.margin).toInt()
        if (width > 0 && bar.layoutParams.width != width) {
            bar.layoutParams.width = width
            bar.requestLayout()
        }
        // The icons stand beside the date, so that is what has to move.
        val wanted = at.top - at.gap - stock.icons.height
        val off = (top(stock.icons) - wanted.coerceAtLeast(0f)).toInt()
        val lp = stock.date.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        if (stock.icons.height == 0 || stock.header.isLayoutRequested) return
        if (abs(off) <= 1) {
            stuckAt = 0
            return
        }
        // Where the last step changed nothing, another one would not either.
        if (off == stuckAt) return
        stuckAt = off
        lp.bottomMargin += off
        stock.date.layoutParams = lp
    }

    private var stuckAt = 0

    /** From the upper edge of the window, no matter how anything is moved at the moment. */
    private fun top(view: View): Float {
        var sum = 0
        var at: View? = view
        while (at != null) {
            sum += at.top
            at = at.parent as? View
        }
        return sum.toFloat()
    }

    /** Flyme takes the colour that can be read on the wallpaper of the lock screen, here as well. */
    private fun colour() {
        val stock = stock ?: return
        val bar = bar ?: return
        thread(name = "HyperGO-header") {
            val isBright = runCatching {
                val manager = WallpaperManager.getInstance(stock.header.context)
                val colors = manager.getWallpaperColors(WallpaperManager.FLAG_LOCK) ?: manager.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                ShadeInk.isBright(colors)
            }.getOrDefault(false)
            main.post {
                if (this.bar !== bar) return@post
                bar.ink = if (isBright) 0xCC000000.toInt() else FlymeHeaderBar.LIGHT
                stock.ink.update(if (isBright) 1f else 0f)
            }
        }
    }

    fun button(): Any? = PanelEditor.button(host.get())

    private fun edit() {
        runCatching { PanelEditor.open(host.get(), skin.loader) }.onFailure { skin.warn("edit", it) }
    }

    companion object {
        private const val SYSTEM_UI = "com.android.systemui"
        private const val FUSE = "fly_header"

        private fun isTurned(context: Context) = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

        /** The height of the bar, and the room below it, in dp */
        const val BAR = 36f
        const val GAP = 12f
        const val ROWS = 8
    }
}

/** What stands on the bar. */
internal object FlymeDates {
    private val MONTHS = listOf("正", "二", "三", "四", "五", "六", "七", "八", "九", "十", "冬", "腊")
    private val DIGITS = listOf("一", "二", "三", "四", "五", "六", "七", "八", "九", "十")

    /** [month] and [day] of the lunar calendar, both from 1. */
    fun lunar(month: Int, day: Int, isLeap: Boolean): String {
        val name = when {
            day <= 10 -> "初" + DIGITS[day - 1]
            day < 20 -> "十" + DIGITS[day - 11]
            day == 20 -> "二十"
            day < 30 -> "廿" + DIGITS[day - 21]
            else -> "三十"
        }
        return "农历" + (if (isLeap) "闰" else "") + MONTHS[month - 1] + "月" + name
    }

    fun lunar(date: Date): String = ChineseCalendar(date).run {
        lunar(get(ChineseCalendar.MONTH) + 1, get(ChineseCalendar.DAY_OF_MONTH), get(ChineseCalendar.IS_LEAP_MONTH) == 1)
    }

    fun date(locale: Locale, date: Date): String {
        val pattern = if (locale.language == "zh") "M月d日 EEE" else DateFormat.getBestDateTimePattern(locale, "MMMdEEE")
        return java.text.SimpleDateFormat(pattern, locale).format(date)
    }
}

@SuppressLint("ViewConstructor")
internal class FlymeHeaderBar(context: Context, private val skin: FlymeSkin, edit: () -> Unit) : LinearLayout(context) {
    private val look = PanelLook(context)
    private val clock = text(32f)
    private val date = text(10f)
    private val lunar = text(10f)
    private val settings = button("settings", "Settings") { skin.open(it, Intent(Settings.ACTION_SETTINGS), true) }
    private val editor = button("edit", look.text("qs_customize_entry_button_text")) { edit() }
    private var isListening = false

    var ink = LIGHT
        set(value) {
            field = value
            colour()
        }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        clipChildren = false
        addView(clock, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = look.dp(2f).toInt() })
        addView(LinearLayout(context).apply {
            orientation = VERTICAL
            addView(date)
            addView(lunar)
        }, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = look.dp(8f).toInt() })
        val box = look.dp(36f).toInt()
        // The pictures end where the tiles do, and their fields a little further.
        val beyond = look.dp(6f).toInt()
        addView(settings, LayoutParams(box, box).apply { marginEnd = beyond })
        addView(editor, LayoutParams(box, box).apply { marginEnd = -beyond })
        clock.setOnClickListener { skin.open(context, Intent(AlarmClock.ACTION_SHOW_ALARMS), true) }
        for (it in listOf(date, lunar)) it.setOnClickListener {
            skin.open(context, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR), true)
        }
        fresh()
    }

    private fun text(size: Float) = TextView(context).apply {
        // Flyme's bar does not grow with the font size of the system.
        setTextSize(TypedValue.COMPLEX_UNIT_PX, look.dp(size))
        includeFontPadding = false
        isSingleLine = true
    }

    private fun button(role: String, words: String, click: (Context) -> Unit) = ImageView(context).apply {
        tag = role
        contentDescription = skin.word(role) ?: words
        scaleType = ImageView.ScaleType.FIT_CENTER
        val room = look.dp(6f).toInt()
        setPadding(room, room, room, room)
        background = RippleDrawable(ColorStateList.valueOf(0x4DFFFFFF), null, GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.WHITE)
        })
        stateListAnimator = StateListAnimator().apply {
            fun to(alpha: Float, millis: Long) = AnimatorSet().apply { play(ObjectAnimator.ofFloat(null, View.ALPHA, alpha).setDuration(millis)) }
            addState(intArrayOf(android.R.attr.state_pressed), to(.2f, 200))
            addState(intArrayOf(), to(1f, 1000))
        }
        setOnClickListener { click(it.context) }
    }

    private val ticks = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = tell()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (isVisible == isListening) return
        isListening = isVisible
        if (isVisible) {
            tell()
            context.registerReceiver(ticks, IntentFilter(Intent.ACTION_TIME_TICK).apply {
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            }, Context.RECEIVER_EXPORTED)
        } else runCatching { context.unregisterReceiver(ticks) }
    }

    /** The pictures and fonts may have come, and the phone may be locked or no longer. */
    fun fresh() {
        clock.typeface = skin.glyphs.font("clock") ?: FlymeDraw.weight(500)
        for (it in listOf(date, lunar)) it.typeface = skin.glyphs.font("date") ?: FlymeDraw.weight(500)
        settings.setImageDrawable(skin.role(context, "settings"))
        editor.setImageDrawable(skin.role(context, "edit"))
        settings.visibility = if (context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true) GONE else VISIBLE
        colour()
        tell()
    }

    private fun tell() {
        val now = Date()
        val locale = resources.configuration.locales[0]
        clock.text = DateFormat.format(if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm", Calendar.getInstance())
        date.text = FlymeDates.date(locale, now)
        val isChinese = locale.language == "zh"
        lunar.visibility = if (isChinese) VISIBLE else GONE
        if (isChinese) lunar.text = FlymeDates.lunar(now)
    }

    private fun colour() {
        for (it in listOf(clock, date, lunar)) it.setTextColor(ink)
        for (it in listOf(settings, editor)) it.drawable?.setTint(ink)
    }

    companion object {
        const val LIGHT = 0xE6FFFFFF.toInt()
    }
}
