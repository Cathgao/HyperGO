package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Matrix
import android.graphics.Picture
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.Display
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.eggfine.hypergo.hook.core.BatteryValues
import com.eggfine.hypergo.hook.core.DualRowLayout
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.RowItem
import com.eggfine.hypergo.hook.core.RowZone
import com.eggfine.hypergo.hook.core.SegmentCodec
import com.eggfine.hypergo.hook.core.SegmentRenderer
import com.eggfine.hypergo.hook.core.SegmentScale
import com.eggfine.hypergo.hook.core.SegmentText
import com.eggfine.hypergo.hook.core.SegmentTokens
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.clockText
import com.eggfine.hypergo.hook.core.plainClockText
import com.eggfine.hypergo.hook.rules.systemui.HostIds
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.Collections
import java.util.Date
import java.util.Locale
import java.util.WeakHashMap

/**
 * Two rows in the status bar (`MiuiPhoneStatusBarView`), each with a start and an end zone.
 *
 * The row of the system stays the first one and moves up ([StatusBarRowLayoutStrategy]); a
 * [SecondRowView] over the same area is the second. What goes where:
 *
 * - Status icons: one more icon group per zone, managed by [LeftAndCompoundIconStrategy] in
 *   containers that are created here. The group of the system keeps the top end zone.
 * - Custom texts: [StatusBarTextView]s, in the first row next to the clock or in [SystemIconExtras].
 * - Hardware info beside the clock: wherever that is, see [BesideClock].
 * - Clock: the system view in the top start zone, a text anywhere else. It keeps its place with a
 *   width of 0 then, because the notification shade animates from there.
 * - Notification icons: the system view moves to the second row.
 * - Battery: stays a child of `system_icons`, which Control Center reads, and is only drawn in the
 *   second row with an animation matrix.
 *
 * SystemUI animates the first row into Control Center itself. Everything that belongs to this class
 * is faded out instead, as a picture in the header of the shade.
 *
 * Landscape keeps a single row: the status bar is not high enough for two there.
 */
class DualRowStatusBarStrategy : HookStrategy {
    override val id: String = "statusbar_dual_row"
    override val targetPackage: String = "com.android.systemui"
    override val helpers: List<Class<*>> get() = listOf(DualRowBar::class.java)

    override fun switchedOff(config: StatusBarConfig) = config.copy(dualRowEnabled = false)

    private val mainHandler = Handler(Looper.getMainLooper())
    private val bars = WeakHashMap<ViewGroup, DualRowBar>()

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        fun sync(root: ViewGroup) = mainHandler.post {
            val sb = config.statusBar
            // The rear display has a status bar of its own; the layout is made for the main one.
            if (root.display?.displayId != Display.DEFAULT_DISPLAY) return@post
            if (!sb.dualRowEnabled && root !in bars) return@post
            runCatching { bars.getOrPut(root) { DualRowBar(module, classLoader, root, mainHandler) }.apply(sb) }
                .onFailure { HookLogger.error(module, "dual_row_failed", "id=$id", it) }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.phone.MiuiPhoneStatusBarView",
            module
        )?.let { cls ->
            for (name in listOf("onAttachedToWindow", "onConfigurationChanged")) {
                val method = cls.declaredMethods.firstOrNull { it.name == name } ?: continue
                ReflectHelper.hookAfter(module, "${id}_$name", method) { chain, _ ->
                    (chain.thisObject as? ViewGroup)?.let { sync(it) }
                }?.let { handles.add(it) }
            }
        }
        // The notification icons are added when the status bar is bound.
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.shared.ui.binder.HomeStatusBarViewBinderImpl"
        )?.let { cls ->
            ReflectHelper.findMethodByNameOrR8(cls, "bind", 4)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_bind", m) { chain, _ ->
                    (chain.getArg(0) as? ViewGroup)?.let { sync(it) }
                }?.let { handles.add(it) }
            }
        }

        for ((controller, callback) in SHADE_CALLBACKS) {
            hookShade(module, classLoader, controller, callback)?.let { handles.add(it) }
        }

        config.observeStatusBar(RefreshOn::dualRow) {
            mainHandler.post { bars.keys.toList().forEach { sync(it) } }
            if (it.dualRowEnabled && bars.isEmpty()) attachedRoot?.let { root -> sync(root) }
        }
        rememberRoot(module, classLoader)?.let { handles.add(it) }
        BesideClock.placeInRows = { root -> (bars[root]?.isActive == true).also { if (it) sync(root) } }
        return handles
    }

    /** The status bar that is on screen, for switching the layout on later. */
    private var attachedRoot: ViewGroup? = null

    private fun rememberRoot(module: XposedModule, classLoader: ClassLoader): XposedInterface.HookHandle? {
        val cls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.phone.MiuiPhoneStatusBarView"
        ) ?: return null
        val method = ReflectHelper.findMethodExactOrR8(cls, "onFinishInflate") ?: return null
        return ReflectHelper.hookAfter(module, "${id}_inflate", method) { chain, _ ->
            val root = chain.thisObject as? ViewGroup ?: return@hookAfter
            root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    if (v.display?.displayId == Display.DEFAULT_DISPLAY) attachedRoot = root
                }

                /** The system may have made a new one. Attached again, it is set up anew. */
                override fun onViewDetachedFromWindow(v: View) {
                    bars[root]?.rest()
                }
            })
        }
    }

    private fun hookShade(
        module: XposedModule,
        classLoader: ClassLoader,
        controllerName: String,
        callbackField: String
    ): XposedInterface.HookHandle? {
        val controllerCls = ReflectHelper.loadClassOrNull(classLoader, controllerName) ?: return null
        val callbackCls = ReflectHelper.findFieldOrNull(controllerCls, callbackField)?.type ?: return null
        val method = ReflectHelper.findMethodExactOrR8(
            callbackCls,
            "onExpansionChanged",
            Float::class.javaPrimitiveType!!
        ) ?: return null
        val controllerOf = callbackCls.declaredFields.firstOrNull { it.type == controllerCls }
            ?.apply { isAccessible = true } ?: return null
        return ReflectHelper.hookAfter(module, "${id}_$callbackField", method) { chain, _ ->
            val bar = bars.values.firstOrNull { it.isActive && it.isAttached } ?: return@hookAfter
            val controller = controllerOf.get(chain.thisObject) ?: return@hookAfter
            val expansion = chain.getArg(0) as? Float ?: return@hookAfter
            // Both SystemUI controllers ignore spring overshoot. Do not end the snapshot early.
            if (expansion !in 0f..1f) return@hookAfter
            bar.onShadeExpansion(controller, expansion, callbackField == "controlCenterCallback")
        }
    }

    private companion object {
        val SHADE_CALLBACKS = listOf(
            "com.android.systemui.controlcenter.shade.ControlCenterHeaderExpandController" to "controlCenterCallback",
            "com.android.systemui.controlcenter.shade.NotificationHeaderExpandController" to "notificationCallback"
        )
    }
}

/** The two-row layout of one status bar. Main thread only. */
private class DualRowBar(
    private val module: XposedModule,
    private val classLoader: ClassLoader,
    private val root: ViewGroup,
    private val handler: Handler
) {
    private val context: Context = root.context
    private var config = StatusBarConfig()

    var isActive = false
        private set
    val isAttached: Boolean get() = root.isAttachedToWindow

    // Views of the system, looked up again whenever the layout is applied.
    private lateinit var frame: ViewGroup
    private lateinit var contents: View
    private lateinit var startBlock: LinearLayout
    private lateinit var systemIcons: ViewGroup
    private lateinit var statusIcons: View
    private lateinit var clock: TextView
    private lateinit var battery: View
    private var notificationArea: View? = null
    private var cameraSpace: View? = null

    private var secondRow: SecondRowView? = null
    private val iconHosts = HashMap<RowZone, ViewGroup>()
    private val textViews = HashMap<RowItem, StatusBarTextView>()
    private val batterySpace = BatterySpace(context)

    private class TextContent(val text: SegmentText, val inFirstRow: Boolean, val onStartSide: Boolean)

    private val contentOf = HashMap<RowItem, TextContent>()

    private var clockParams: Triple<Int, Int, Int>? = null
    private var notificationParams: ViewGroup.LayoutParams? = null

    private fun <T : View> find(name: String): T? {
        val id = HostIds.id(context.resources, "com.android.systemui", name)
        @Suppress("UNCHECKED_CAST")
        return if (id != 0) root.findViewById<View>(id) as? T else null
    }

    private fun resolveViews(): Boolean {
        frame = find("status_bar_icons") ?: return false
        contents = find("status_bar_contents") ?: return false
        startBlock = find("phone_status_bar_left_container") ?: return false
        systemIcons = find("system_icons") ?: return false
        statusIcons = find("statusIcons") ?: return false
        clock = find("clock") ?: return false
        battery = find("battery") ?: return false
        notificationArea = find("notification_icon_area")
        cameraSpace = find("cutout_space_view")
        return true
    }

    fun apply(sb: StatusBarConfig) {
        config = sb
        val portrait = context.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
        if (!sb.dualRowEnabled || !portrait) {
            restore()
            return
        }
        if (!resolveViews()) {
            HookLogger.warn(module, "dual_row_unsupported", "reason=views_missing")
            return
        }
        isActive = true
        val layout = sb.shownRowLayout
        FusedIcons.twoRowScale = if (sb.isFusedIconHigh) sb.rowScale * sb.dualRowTopScale else null
        allowDrawingOutside(sb.isFusedIconHigh)
        val row = secondRow ?: SecondRowView(context).also {
            secondRow = it
            frame.addView(it, FrameLayout.LayoutParams(MATCH, MATCH))
        }

        prepareItems(layout)
        fillFirstStart(layout)
        fillFirstEnd(layout)
        fillSecond(layout, row)

        row.scale = sb.dualRowBottomScale * sb.rowScale
        val dy = dp(sb.dualRowDistanceDp / 2f + sb.rowOffsetYDp).toFloat()
        RowTransforms.attach(row.start, RowTransform(anchorStart = true, row.scale, dy))
        RowTransforms.attach(row.end, RowTransform(anchorStart = false, row.scale, dy))

        DualRowHosts.setIconHosts(iconHosts)
        watch(true)
        refreshTexts()
        schedule()
    }

    /** Nobody sees it any more, so it need not follow the time and the system. */
    fun rest() {
        watch(false)
        handler.removeCallbacks(tick)
        WeatherSource.release(this)
    }

    private fun restore() {
        if (!isActive) return
        isActive = false
        rest()
        handler.removeCallbacks(hideSecondRow)
        dropSnapshot()
        DualRowHosts.setIconHosts(emptyMap())

        val extras = SystemIconExtras.obtain(systemIcons)
        for (item in textViews.keys) extras.remove(extraKey(item))
        extras.batteryOutOfRow = false
        resetBattery()
        FusedIcons.twoRowScale = null
        allowDrawingOutside(false)
        systemIcons.requestLayout()
        (textViews.values + iconHosts.values).forEach { (it.parent as? ViewGroup)?.removeView(it) }
        textViews.clear()
        iconHosts.clear()
        contentOf.clear()

        showSystemClock(true)
        BesideClock.of(root)?.putAfterSystemClock()
        moveNotificationsBack()
        secondRow?.let { frame.removeView(it) }
        secondRow = null
        DualRowHosts.secondRowShown = false
        DualRowHosts.notificationIndent = 0
    }

    // region Items

    private fun prepareItems(layout: DualRowLayout) {
        contentOf.clear()
        for (zone in RowZone.entries) {
            for (item in layout.items(zone)) {
                val text = when (item) {
                    is RowItem.Text -> SegmentCodec.decode(layout.texts[item.id].orEmpty()).text
                    RowItem.Clock -> if (zone == RowZone.TOP_LEFT) null else clockText(config, DateFormat.is24HourFormat(context))
                    else -> null
                } ?: continue
                contentOf[item] = TextContent(text, zone.isTop, zone.isLeft)
            }
        }
        val extras = SystemIconExtras.obtain(systemIcons)
        for (item in textViews.keys - contentOf.keys) {
            extras.remove(extraKey(item))
            textViews.remove(item)?.let { (it.parent as? ViewGroup)?.removeView(it) }
        }
        for (item in contentOf.keys) textViews.getOrPut(item) { StatusBarTextView(context) }

        for (zone in RowZone.entries) {
            val wanted = zone != RowZone.TOP_RIGHT && layout.iconSlots(zone).isNotEmpty()
            if (wanted) {
                iconHosts.getOrPut(zone) { DualRowHosts.createIconContainer(classLoader, context) }
            } else {
                iconHosts.remove(zone)?.let { (it.parent as? ViewGroup)?.removeView(it) }
            }
        }
    }

    /** The views of [zone] from start to end; a group of icons is one view. */
    private fun viewsOf(layout: DualRowLayout, zone: RowZone): List<Pair<RowItem, View>> {
        var iconsAdded = false
        return layout.items(zone).flatMap { item ->
            val view: View? = when (item) {
                is RowItem.Text -> textViews[item]
                RowItem.Clock -> if (zone == RowZone.TOP_LEFT) clock else textViews[item]
                RowItem.Notifications -> notificationArea
                RowItem.Battery -> if (zone.isTop) battery else batterySpace.also { it.battery = battery }
                is RowItem.Icon -> if (iconsAdded) null else iconHosts[zone].also { iconsAdded = true }
            }
            // In the first row, the views at the start and at the end have places of their own for it.
            val beside = if (item == RowItem.Clock && !zone.isTop) BesideClock.of(root)?.view else null
            listOfNotNull(view, beside).map { item to it }
        }
    }

    private fun fillFirstStart(layout: DualRowLayout) {
        val views = viewsOf(layout, RowZone.TOP_LEFT)
        val clockShown = views.any { it.first == RowItem.Clock }
        showSystemClock(clockShown)
        if (views.any { it.first == RowItem.Notifications }) moveNotificationsBack()

        val own = views.filter { it.first != RowItem.Clock && it.first != RowItem.Notifications }
        val before = if (clockShown) own.filter { views.indexOf(it) < views.indexOfFirst { v -> v.first == RowItem.Clock } } else emptyList()
        val after = own - before.toSet()
        own.forEach { (_, view) -> (view.parent as? ViewGroup)?.removeView(view) }
        before.forEach { (_, view) -> startBlock.addView(view, startBlock.indexOfChild(clock), firstRowParams()) }
        val beside = if (clockShown) BesideClock.of(root) else null
        beside?.putAfterSystemClock()
        val last = beside?.view ?: clock
        after.forEachIndexed { i, (_, view) -> startBlock.addView(view, startBlock.indexOfChild(last) + 1 + i, firstRowParams()) }
    }

    private fun firstRowParams() = LinearLayout.LayoutParams(WRAP, MATCH).apply { marginEnd = dp(config.dualRowItemGapDp) }

    private fun fillFirstEnd(layout: DualRowLayout) {
        val items = layout.items(RowZone.TOP_RIGHT)
        val extras = SystemIconExtras.obtain(systemIcons)
        val lastIcon = items.indexOfLast { it is RowItem.Icon }
        val batteryAt = items.indexOf(RowItem.Battery)
        items.forEachIndexed { index, item ->
            val view = textViews[item] ?: return@forEachIndexed
            val place = when {
                batteryAt >= 0 && index > batteryAt -> SystemIconExtras.Place.AFTER_BATTERY
                lastIcon >= 0 && index > lastIcon ->
                    if (batteryAt >= 0) SystemIconExtras.Place.BEFORE_BATTERY else SystemIconExtras.Place.AFTER_BATTERY
                else -> SystemIconExtras.Place.BEFORE_ICONS
            }
            val gap = dp(config.dualRowItemGapDp)
            val (padStart, padEnd) = if (place == SystemIconExtras.Place.BEFORE_ICONS) 0 to gap else gap to 0
            view.setPaddingRelative(padStart, 0, padEnd, 0)
            extras.put(systemIcons, extraKey(item), view, place, order = index * 2)
            if (item == RowItem.Clock) BesideClock.of(root)?.putAmongIcons(place, order = index * 2 + 1, padStart, padEnd)
        }
        // Texts that moved to another zone.
        for (item in textViews.keys - items.toSet()) {
            val view = textViews.getValue(item)
            if (view.parent === systemIcons) extras.remove(extraKey(item))
            view.setPaddingRelative(0, 0, 0, 0)
        }
        val outOfRow = batteryAt < 0
        if (extras.batteryOutOfRow != outOfRow) {
            extras.batteryOutOfRow = outOfRow
            systemIcons.requestLayout()
        }
        if (!outOfRow && !config.isFusedIconHigh) resetBattery()
    }

    private fun resetBattery() {
        batteryMatrix.reset()
        battery.animationMatrix = null
    }

    private fun fillSecond(layout: DualRowLayout, row: SecondRowView) {
        for ((zone, view) in listOf(RowZone.BOTTOM_LEFT to row.start, RowZone.BOTTOM_RIGHT to row.end)) {
            val views = viewsOf(layout, zone)
            if (views.any { it.first == RowItem.Notifications }) rememberNotificationPlace()
            if (views.any { it.first == RowItem.Clock }) BesideClock.of(root)?.prepareForSecondRow()
            view.gapPx = dp(config.dualRowItemGapDp)
            view.flexible = views.firstOrNull { it.first == RowItem.Notifications }?.second
            view.setItems(views.map { it.second })
        }
    }

    private fun showSystemClock(show: Boolean) {
        BackgroundLight.standIn(clock, if (show) null else startBlock)
        val params = clock.layoutParams as? LinearLayout.LayoutParams ?: return
        val current = Triple(params.width, params.marginStart, params.marginEnd)
        val original = (if (params.width != 0) current else clockParams ?: return).also { clockParams = it }
        val wanted = if (show) original else Triple(0, 0, 0)
        if (current == wanted) return
        params.width = wanted.first
        params.marginStart = wanted.second
        params.marginEnd = wanted.third
        clock.layoutParams = params
    }

    private fun rememberNotificationPlace() {
        val area = notificationArea ?: return
        if (area.parent === startBlock) notificationParams = area.layoutParams
    }

    private fun moveNotificationsBack() {
        val area = notificationArea ?: return
        if (area.parent === startBlock) return
        (area.parent as? ViewGroup)?.removeView(area)
        startBlock.addView(area, notificationParams ?: LinearLayout.LayoutParams(0, MATCH, 1f))
    }

    private fun extraKey(item: RowItem) = "dual:${item.key}"

    // endregion

    // region Following the system

    private var watching: ViewTreeObserver? = null
    private val preDraw = ViewTreeObserver.OnPreDrawListener {
        runCatching { follow() }
        true
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            refreshTexts()
            schedule()
        }
    }
    private var receiving = false

    private fun watch(on: Boolean) {
        watching?.takeIf { it.isAlive }?.removeOnPreDrawListener(preDraw)
        watching = null
        if (on) {
            watching = root.viewTreeObserver.also { it.addOnPreDrawListener(preDraw) }
        }
        if (on != receiving) {
            receiving = on
            if (on) {
                val filter = IntentFilter().apply {
                    addAction(Intent.ACTION_TIME_TICK)
                    addAction(Intent.ACTION_TIME_CHANGED)
                    addAction(Intent.ACTION_TIMEZONE_CHANGED)
                    addAction(Intent.ACTION_LOCALE_CHANGED)
                    addAction(Intent.ACTION_SCREEN_ON)
                }
                context.registerReceiver(receiver, filter, null, handler, Context.RECEIVER_NOT_EXPORTED)
            } else {
                runCatching { context.unregisterReceiver(receiver) }
            }
        }
    }

    /** Before every frame: takes over what the system changed in the first row. */
    private fun follow() {
        val row = secondRow ?: return
        if (!isActive) return

        // Hiding icons, heads-up notifications and the shade fade the blocks or single views.
        row.start.alpha = clock.alpha * startBlock.alpha
        row.start.visibility = if (isHidden(clock) || isHidden(startBlock)) View.INVISIBLE else View.VISIBLE
        val endAlpha = chainAlpha(systemIcons)
        row.end.alpha = endAlpha.coerceAtLeast(0f)
        row.end.visibility = if (endAlpha < 0f) View.INVISIBLE else View.VISIBLE
        // The icons at the start of the first row are among what the system does not know.
        iconHosts[RowZone.TOP_LEFT]?.alpha = systemIcons.shownAlpha
        row.alpha = contents.alpha
        row.visibility = if (contents.visibility == View.VISIBLE) View.VISIBLE else View.INVISIBLE

        val island = islandPlace.rect(statusIcons, frame.height)
        val batteryColor = BatteryHookStrategy.tintOf(battery)
        val clockColor = BackgroundLight.inkOf(clock)
        row.bounds = measureBounds(island)
        for ((item, view) in textViews) {
            val content = contentOf[item] ?: continue
            val color = if (content.onStartSide) clockColor else batteryColor
            if (view.currentTextColor != color) view.setTextColor(color)
            if (content.text.hasColorsOnLight) view.backgroundLight = BackgroundLight.of(if (content.onStartSide) clock else battery)
            if (content.inFirstRow) {
                val visible = island == null || !overlaps(view, island)
                view.alpha = when {
                    !visible || (content.onStartSide && isHidden(clock)) -> 0f
                    content.onStartSide -> clock.alpha
                    else -> 1f
                }
            }
        }
        placeBattery()
        updateSecondRowShown(row.start.hasContent || row.end.hasContent)
        DualRowHosts.notificationIndent = notificationIndent(row)
    }

    private fun isHidden(view: View) = view.visibility != View.VISIBLE

    /** Product of the alphas up to `status_bar_icons`, or -1 when something on the way is hidden. */
    private fun chainAlpha(view: View): Float {
        var alpha = 1f
        var current: View = view
        while (current !== frame && current !== contents) {
            if (isHidden(current)) return -1f
            alpha *= current.alpha
            current = current.parent as? View ?: return alpha
        }
        return alpha
    }

    private fun positionInFrame(view: View): Rect {
        val rect = Rect(0, 0, view.width, view.height)
        var current: View = view
        while (current !== frame) {
            rect.offset(current.left, current.top)
            current = current.parent as? View ?: break
        }
        return rect
    }

    private fun measureBounds(island: Rect?): SecondRowView.Bounds {
        val rtl = root.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val start = positionInFrame(startBlock)
        val icons = positionInFrame(systemIcons)
        val clockMargin = clockParams?.second ?: 0
        // Level with what is drawn: the picture of the battery ends a little before its view does
        val batteryInset = when {
            SystemIconExtras.obtain(systemIcons).batteryOutOfRow || isHidden(battery) -> 0
            // The second row ends next to the icon that is as high as both.
            config.isFusedIconHigh -> (battery.width * endTransform().scale).toInt() + dp(config.dualRowItemGapDp)
            else -> dp(BATTERY_INSET_DP)
        }
        val outerLeft = if (rtl) icons.left + systemIcons.paddingLeft + batteryInset else start.left + clockMargin
        val outerRight = if (rtl) start.right - clockMargin else icons.right - systemIcons.paddingRight - batteryInset

        val camera = cameraSpace?.takeIf { it.visibility == View.VISIBLE && it.width > 0 }?.let(::positionInFrame)
        var innerLeft = camera?.left ?: (frame.width / 2)
        var innerRight = camera?.right ?: (frame.width / 2)
        if (island != null) {
            innerLeft = minOf(innerLeft, island.left)
            innerRight = maxOf(innerRight, island.right)
        }
        val inset = dp(config.dualRowBottomInsetDp)
        val gap = dp(INNER_GAP_DP)
        return SecondRowView.Bounds(
            startFrom = outerLeft + inset,
            startTo = maxOf(outerLeft + inset, innerLeft - gap),
            endFrom = minOf(outerRight - inset, innerRight + gap),
            endTo = outerRight - inset
        )
    }

    /** In the coordinates of the first row, which may have another size than the second. */
    private fun notificationIndent(row: SecondRowView): Int {
        val area = notificationArea?.takeIf { config.notifTwoLines && it.parent === startBlock && it.width > 0 } ?: return 0
        if (!row.start.hasContent) return 0
        val rtl = root.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val block = positionInFrame(startBlock)
        val icons = positionInFrame(area)
        return NotificationLines.indent(
            contentFrom = if (rtl) block.right - row.bounds.endTo else row.bounds.startFrom - block.left,
            contentWidth = row.start.measuredWidth * row.scale,
            gap = dp(INNER_GAP_DP),
            iconsFrom = if (rtl) block.right - icons.right else icons.left - block.left,
            iconsScale = transformOf(startBlock)?.scale ?: 1f
        )
    }

    private val islandPlace = IslandPlace()

    private fun overlaps(view: View, island: Rect): Boolean =
        positionInFrame(view).let { IslandPlace.covers(island.left, island.right, it.left, it.right) }

    private val batteryMatrix = Matrix()

    /** How the first row moves the block with the status icons. */
    private fun endTransform(): RowTransform =
        transformOf(systemIcons) ?: RowTransform(anchorStart = false, scale = 1f, dyPx = 0f)

    private fun transformOf(view: View): RowTransform? =
        generateSequence(view) { it.parent as? View }.firstNotNullOfOrNull { RowTransforms.of(it) }

    /** From the first row to the middle of both, inside of the block that [endTransform] moves. */
    private fun shiftToMiddle(): Float = endTransform().let { (config.rowOffsetYDp * context.resources.displayMetrics.density - it.dyPx) / it.scale }

    private val clipping = HashMap<ViewGroup, Boolean>()

    /** The icons in the header of Control Center that [shrinkIntoHeader] has moved. */
    private val headerIcons: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())

    /** The high icon reaches over the lower edge of the views around it, which are moved up with the first row. */
    private fun allowDrawingOutside(allow: Boolean) {
        if (!allow) {
            headerIcons.forEach { it.animationMatrix = null }
            headerIcons.clear()
        }
        if (allow == clipping.isNotEmpty()) return
        if (!allow) {
            clipping.forEach { (view, clips) -> view.clipChildren = clips }
            clipping.clear()
            return
        }
        var parent = battery.parent as? ViewGroup
        while (parent != null) {
            clipping[parent] = parent.clipChildren
            parent.clipChildren = false
            if (parent === frame) break
            parent = parent.parent as? ViewGroup
        }
    }

    private fun setBatteryMatrix(wanted: Matrix) {
        if (wanted == batteryMatrix) return
        batteryMatrix.set(wanted)
        battery.animationMatrix = Matrix(wanted)
    }

    /** Draws the battery over [batterySpace]; its place in the view tree does not change. */
    private fun placeBattery() {
        if (config.isFusedIconHigh) {
            setBatteryMatrix(Matrix().apply { setTranslate(0f, shiftToMiddle()) })
            return
        }
        if (!SystemIconExtras.obtain(systemIcons).batteryOutOfRow || batterySpace.parent == null) return
        if (battery.visibility != View.GONE && batterySpace.measuredWidth != battery.measuredWidth) batterySpace.requestLayout()

        // On screen: outer * position * animation matrix. That has to equal the matrix of the space.
        val outer = matrixTo(systemIcons, frame).apply { preTranslate(battery.left.toFloat(), battery.top.toFloat()) }
        val inverse = Matrix()
        if (!outer.invert(inverse)) return
        val wanted = if (batterySpace.width > 0) {
            matrixTo(batterySpace, frame).apply { postConcat(inverse) }
        } else {
            Matrix().apply { setScale(0f, 0f) } // no room for it
        }
        setBatteryMatrix(wanted)
    }

    /** Notification icons come and go; the first row should not jump for a moment without them. */
    private val hideSecondRow = Runnable { DualRowHosts.secondRowShown = false }
    private var hidePending = false

    private fun updateSecondRowShown(shown: Boolean) {
        if (shown) {
            if (hidePending) handler.removeCallbacks(hideSecondRow)
            hidePending = false
            DualRowHosts.secondRowShown = true
        } else if (!hidePending && DualRowHosts.secondRowShown) {
            hidePending = true
            handler.postDelayed(hideSecondRow, EMPTY_ROW_DELAY_MS)
        }
    }

    // endregion

    // region Texts

    /** Of what is shown, which is not always what was asked for: see [refreshTexts]. */
    private var pace = SegmentTokens.Pace.MINUTE

    private val onWeather: () -> Unit = {
        refreshTexts()
        schedule()
    }

    private fun refreshTexts() {
        val needsWeather = isActive && contentOf.values.any { SegmentTokens.needsWeather(it.text) }
        val weather = if (needsWeather) WeatherSource.follow(context, this, onWeather) else null
        if (!needsWeather) WeatherSource.release(this)
        if (!isActive || contentOf.isEmpty()) return
        val now = Date()
        val locale = Locale.getDefault()
        val metrics = context.resources.displayMetrics
        val scale = SegmentScale(
            dp = metrics.density,
            sp = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 1f, metrics)
        )
        val battery = if (contentOf.values.any { SegmentTokens.needsBattery(it.text) }) BatteryValues.read(context) else null
        pace = SegmentTokens.Pace.MINUTE
        for ((item, content) in contentOf) {
            val view = textViews[item] ?: continue
            if (view.textSize != clock.textSize) view.setTextSize(TypedValue.COMPLEX_UNIT_PX, clock.textSize)
            if (view.typeface !== clock.typeface) view.typeface = clock.typeface
            var text = SegmentTokens.shown(content.text, battery, weather)
            val hasLostAll = text.segments.isEmpty() && content.text.segments.isNotEmpty()
            if (hasLostAll && item == RowItem.Clock) text = plainClockText(config, DateFormat.is24HourFormat(context))
            // A value of the battery that is missing now can be there the next time.
            val needed = if (SegmentTokens.needsBattery(content.text)) SegmentTokens.Pace.SENSOR else SegmentTokens.Pace.MINUTE
            pace = maxOf(pace, needed, SegmentTokens.paceOf(text))
            // A text that has nothing to show takes its gap to the next one along.
            view.visibility = if (hasLostAll && item != RowItem.Clock) View.GONE else View.VISIBLE
            view.show(
                content = SegmentRenderer.build(text, now, locale, battery, weather, scale) { view.backgroundLight },
                lines = text.lineCount,
                align = text.align,
                spacing = text.lineSpacing,
                key = text to scale
            )
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            if (!isActive) return
            // With the screen off nothing is shown; ACTION_SCREEN_ON starts this again.
            if (context.getSystemService(PowerManager::class.java)?.isInteractive == false) return
            if (root.isShown) refreshTexts()
            schedule()
        }
    }

    private fun schedule() {
        handler.removeCallbacks(tick)
        if (contentOf.isEmpty()) return
        when (pace) {
            // ACTION_TIME_TICK is enough.
            SegmentTokens.Pace.MINUTE -> Unit
            SegmentTokens.Pace.SENSOR -> handler.postDelayed(tick, SENSOR_INTERVAL_MS)
            SegmentTokens.Pace.SECOND -> handler.postDelayed(tick, 1000L - System.currentTimeMillis() % 1000L)
        }
    }

    // endregion

    // region Notification shade and Control Center

    private var snapshot: StatusBarSnapshot? = null
    private var snapshotHost: ViewGroup? = null

    /** Both controllers report their expansion, also while the other one is opened. */
    private var snapshotOwner: Any? = null
    private var snapshotTakenAt = 0L

    fun onShadeExpansion(controller: Any, expansion: Float, controlCenter: Boolean) {
        val header = ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(controller, "headerController"), "get")
        val collapsed = 1f - expansion
        // On the lock screen there is another status bar.
        val isLocked = ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(controller, "statusBarStateController"), "getState") != 0
        if (controlCenter) {
            ReflectHelper.getFieldValue<Any>(header, "controlCenterFakeStatusBar")?.let { copy ->
                val own = ReflectHelper.getFieldValue<View>(header, "controlCenterSystemIcons")
                mirrorFirstRow(copy, own, if (isLocked) 0f else collapsed, if (isLocked) 1f else endTransform().scale)
            }
        }

        // Only record during the visible part of the fade. A picture captured on the first frame
        // of a closing shade can contain old notification positions by the time it becomes visible.
        val opacity = DualRowTransition.snapshotAlpha(expansion)
        if (isLocked || opacity <= 0f || expansion == 0f) {
            if (snapshotOwner === controller) dropSnapshot()
            return
        }
        val host = ReflectHelper.getFieldValue<View>(header, "controlCenterHeaderView")?.parent as? ViewGroup ?: return
        if (snapshotOwner !== controller || (snapshot != null && snapshotHost !== host)) dropSnapshot()
        snapshotOwner = controller
        val view = snapshot ?: takeSnapshot(host) ?: return
        view.alpha = opacity
    }

    private fun takeSnapshot(host: ViewGroup): StatusBarSnapshot? {
        val row = secondRow ?: return null
        if (!root.isAttachedToWindow || !host.isAttachedToWindow || root.width <= 0 || root.height <= 0) return null
        // Without a second row there may be nothing to draw; do not try again for every frame.
        val now = SystemClock.uptimeMillis()
        if (now - snapshotTakenAt < SNAPSHOT_RETRY_MS) return null
        snapshotTakenAt = now

        val views = buildList {
            if (row.start.hasContent) add(row.start)
            if (row.end.hasContent) add(row.end)
            for ((item, view) in textViews) if (contentOf[item]?.inFirstRow == true && view.alpha > 0f) add(view)
            BesideClock.of(root)?.view?.takeIf { it.parent !is RowZoneView && it.visibility == View.VISIBLE && it.alpha > 0f }?.let { add(it) }
            iconHosts[RowZone.TOP_LEFT]?.let { add(it) }
        }.filter { it.isAttachedToWindow && it.width > 0 }
        if (views.isEmpty()) return null

        // A Picture, unlike a bitmap canvas, accepts the hardware bitmaps of notification icons.
        val picture = Picture()
        val canvas = picture.beginRecording(root.width, root.height)
        for (view in views) {
            canvas.save()
            canvas.concat(matrixTo(view, root))
            view.draw(canvas)
            canvas.restore()
        }
        picture.endRecording()
        return StatusBarSnapshot(context, picture).also {
            // The shade overlay and the phone status bar may be in windows with different insets.
            val source = IntArray(2).also(root::getLocationOnScreen)
            val target = IntArray(2).also(host::getLocationOnScreen)
            val x = source[0] - target[0]
            val y = source[1] - target[1]
            it.layout(x, y, x + root.width, y + root.height)
            host.overlay.add(it)
            snapshot = it
            snapshotHost = host
        }
    }

    private fun dropSnapshot() {
        snapshot?.let { snapshotHost?.overlay?.remove(it) }
        snapshot = null
        snapshotHost = null
        snapshotOwner = null
        snapshotTakenAt = 0L
    }

    /** The icons that move into Control Center start from the layout of the real ones. */
    private fun mirrorFirstRow(copy: Any, ownIcons: View?, collapsed: Float, rowScale: Float) {
        val area = ReflectHelper.getFieldValue<ViewGroup>(ReflectHelper.getFieldValue<Any>(copy, "delegate"), "statusBarArea")
            ?: return
        val real = SystemIconExtras.obtain(systemIcons)
        val extras = SystemIconExtras.obtain(area)
        if (extras.mirrorOf !== real || extras.batteryOutOfRow != real.batteryOutOfRow) {
            extras.mirrorOf = real
            extras.batteryOutOfRow = real.batteryOutOfRow
            area.requestLayout()
        }
        val copied = ReflectHelper.getFieldValue<View>(area, "mBattery")
        if (config.isFusedIconHigh) {
            shrinkIntoHeader(copied ?: return, ReflectHelper.getFieldValue<View>(ownIcons, "mBattery") ?: return, collapsed, rowScale)
            return
        }
        copied?.let { icon ->
            if (icon.animationMatrix != battery.animationMatrix) icon.animationMatrix = battery.animationMatrix?.let { Matrix(it) }
        }
    }

    /** The high icon becomes as small as the one in Control Center on its way there, and both stay the same size. */
    private fun shrinkIntoHeader(copy: View, own: View, collapsed: Float, rowScale: Float) {
        // The copy can fit the full 38 dp while the real status bar constrains the icon's height.
        val high = FusedIcons.of(battery)?.iconHeight ?: return
        val usual = FusedIcons.of(own)?.iconHeight ?: return
        // SystemUI's blocks get the scale and offset of the row as well, fading out in the same way.
        val row = 1f + (rowScale - 1f) * collapsed
        val shift = shiftToMiddle() * endTransform().scale * collapsed / row
        for (icon in listOf(copy, own)) {
            val measured = FusedIcons.of(icon)?.iconHeight?.takeIf { it > 0f } ?: continue
            var parent = icon.parent as? ViewGroup
            repeat(3) {
                parent?.clipChildren = false
                parent = parent?.parent as? ViewGroup
            }
            val end = if (icon.layoutDirection == View.LAYOUT_DIRECTION_RTL) 0f else icon.width.toFloat()
            val scale = DualRowTransition.iconScale(collapsed, rowScale, high, usual, measured) ?: continue
            headerIcons += icon
            icon.animationMatrix = Matrix().apply {
                setScale(scale, scale, end, icon.height / 2f)
                postTranslate(0f, shift)
            }
        }
    }

    // endregion

    private fun dp(value: Float): Int = Math.round(value * context.resources.displayMetrics.density)

    private companion object {
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val INNER_GAP_DP = 4f
        const val BATTERY_INSET_DP = 2.5f

        const val SENSOR_INTERVAL_MS = 3000L
        const val EMPTY_ROW_DELAY_MS = 400L
        const val SNAPSHOT_RETRY_MS = 300L
    }
}
