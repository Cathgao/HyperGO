package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.database.ContentObserver
import android.net.TrafficStats
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.NetSpeedText
import com.eggfine.hypergo.hook.core.NetworkSpeedStyle
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.StatusBarConfig
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/**
 * Module 1.3c: Real-time Network Speed Indicator aligned with Hyper Helper styles
 * (default / singleLine / dualRow / separated / ↑↓ / ▲▼ / △▽) + refresh interval (1-6s),
 * unit format, scale, variable font weight, swap icon/value, and low-speed auto-hide.
 *
 * Verified against HyperOS 4.0.6.0 (`com.android.systemui.apk`):
 * - `NetworkSpeedController`: fields `mBgHandler`, `mHandler`, `mIsStatusBarHidden`, `mLastTime`,
 *   method `updateText([Ljava/lang/String;)V`
 * - `NetworkSpeedController$5.handleMessage(Message)`: `what == 0x30d41` (200001) subtracts `"lo"` loopback
 *   bytes and reschedules `mBgHandler.sendEmptyMessageDelayed(0x30d41, 4000L)`
 * - The same class handles `what == 100002` on the main thread: `obj` is the system's own switch
 *   (`status_bar_show_network_speed`), read again whenever `mShowNetworkSpeedObserver` is told of a change
 * - `NetworkSpeedView`: `mNetworkSpeedNumberText`, `mNetworkSpeedUnitText`, `mVisibleByController`,
 *   `mBlocked`, `mEmptyWidth`, `updateNetworkSpeed$1()`, `updateResources$15()`, `updateVisibility()`
 * - `layout/network_speed`: both texts are `wrap_content` with `layout_gravity="center"` in one `FrameLayout`
 */
class NetworkSpeedHookStrategy : HookStrategy {
    override val id: String = "statusbar_network_speed"
    override val targetPackage: String = "com.android.systemui"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val trackedSpeedViews = ConcurrentHashMap<Int, WeakReference<View>>()

    @Volatile
    private var controllerRef: WeakReference<Any>? = null

    @Volatile
    private var lastSampleTimeMs: Long = 0L

    @Volatile
    private var lastTxBytes: Long = -1L

    @Volatile
    private var lastRxBytes: Long = -1L

    @Volatile
    private var currentUpBytesPerSec: Long = 0L

    @Volatile
    private var currentDownBytesPerSec: Long = 0L

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        // 1. Hook NetworkSpeedController$5.handleMessage(Message) directly (avoids hooking global Handler.sendEmptyMessageDelayed!)
        val bgHandlerCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.policy.NetworkSpeedController\$5"
        )
        var samplesInBackground = false
        if (bgHandlerCls != null) {
            ReflectHelper.findMethodExactOrR8(bgHandlerCls, "handleMessage", Message::class.java)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_bg_tick", m) { chain ->
                    val message = chain.getArg(0) as? Message
                    if (message?.what == MSG_SYSTEM_SWITCH) {
                        message.obj = switchFor(message.obj, config.statusBar.netSpeedEnabled)
                    }
                    val isTick = message?.what == MSG_UPDATE_NET_SPEED
                    // Before the system passes its own numbers on to the main thread, which is spared the reading.
                    if (isTick && config.statusBar.netSpeedEnabled) sampleUpDownRates()
                    val result = chain.proceed()
                    if (isTick) scheduleNextTick(chain.thisObject, config.statusBar)
                    result
                }?.let {
                    handles.add(it)
                    samplesInBackground = true
                }
            }
        }

        // 2. Sample independent Tx / Rx rates (excluding loopback "lo") inside NetworkSpeedController.updateText([String])
        val ctrlCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.policy.NetworkSpeedController",
            module
        )
        if (ctrlCls != null) {
            // Without the system's own switch nothing else is called that would give the controller away.
            ReflectHelper.findConstructors(ctrlCls).forEachIndexed { idx, ctor ->
                ReflectHelper.hookAfter(module, "${id}_ctrl_init_$idx", ctor) { chain, _ ->
                    val ctrl = chain.thisObject ?: return@hookAfter
                    controllerRef = WeakReference(ctrl)
                    if (config.statusBar.netSpeedEnabled) readSystemSwitch(ctrl)
                }?.let { handles.add(it) }
            }
            ReflectHelper.findMethodByNameOrR8(ctrlCls, "updateText", 1)?.let { m ->
                ReflectHelper.hookBefore(module, "${id}_sample_tx_rx", m) { chain ->
                    val ctrl = chain.thisObject
                    if (ctrl != null) {
                        controllerRef = WeakReference(ctrl)
                    }
                    if (!samplesInBackground && config.statusBar.netSpeedEnabled) {
                        sampleUpDownRates()
                    }
                }?.let { handles.add(it) }
            }
        }

        // 3. Hook NetworkSpeedView.updateNetworkSpeed$1, updateResources$15, & updateVisibility
        val viewCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.views.NetworkSpeedView",
            module
        )
        if (viewCls != null) {
            ReflectHelper.findMethodByNameOrR8(viewCls, "updateResources", 0)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_update_res", m) { chain, _ ->
                    val view = chain.thisObject as? View ?: return@hookAfter
                    trackedSpeedViews[System.identityHashCode(view)] = WeakReference(view)
                    captureNativeSpeedMetrics(view, overwrite = true)
                    applySpeedFontAndScale(module, view, config.statusBar)
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodByNameOrR8(viewCls, "updateNetworkSpeed", 0)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_update_view", m) { chain, _ ->
                    val view = chain.thisObject as? View ?: return@hookAfter
                    trackedSpeedViews[System.identityHashCode(view)] = WeakReference(view)
                    captureNativeSpeedMetrics(view, overwrite = false)
                    applySpeedStyling(module, view, config.statusBar)
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(viewCls, "updateVisibility")?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_update_vis", m) { chain, _ ->
                    val view = chain.thisObject as? View ?: return@hookAfter
                    trackedSpeedViews[System.identityHashCode(view)] = WeakReference(view)
                    val sb = config.statusBar
                    if (sb.netSpeedEnabled && sb.netSpeedAutoHide && isBelowAutoHideThreshold(sb)) {
                        if (view.visibility != View.GONE) {
                            view.setTag(TAG_HIDDEN_BY_THRESHOLD, true)
                            view.visibility = View.GONE
                        }
                    }
                }?.let { handles.add(it) }
            }
        }

        // 4. Live config listener: trigger immediate background sample + re-style all NetworkSpeedViews
        var wasOn = config.statusBar.netSpeedEnabled
        config.observeStatusBar(RefreshOn::netSpeed) { sb ->
            StatusBarFontHelper.update(sb)
            val isSwitched = sb.netSpeedEnabled != wasOn
            wasOn = sb.netSpeedEnabled
            mainHandler.post {
                val ctrl = controllerRef?.get()
                if (ctrl != null) {
                    val isHidden = ReflectHelper.getFieldValue<Boolean>(ctrl, "mIsStatusBarHidden") ?: false
                    // Nothing is counted while the speed is not shown; once it is, the system starts by itself.
                    val isShown = ReflectHelper.getFieldValue<Boolean>(
                        ReflectHelper.getFieldValue<Any>(ctrl, "mNetworkSpeedState"), "visible"
                    ) ?: true
                    val bgHandler = ReflectHelper.getFieldValue<Handler>(ctrl, "mBgHandler")
                    if (!isHidden && isShown && bgHandler != null) {
                        bgHandler.removeMessages(MSG_UPDATE_NET_SPEED)
                        bgHandler.sendEmptyMessage(MSG_UPDATE_NET_SPEED)
                    }
                    if (isSwitched) readSystemSwitch(ctrl)
                }
                for ((key, ref) in trackedSpeedViews.entries) {
                    val v = ref.get()
                    if (v == null) {
                        trackedSpeedViews.remove(key)
                        continue
                    }
                    ReflectHelper.invokeMethod(v, "updateResources")
                    ReflectHelper.invokeMethod(v, "updateNetworkSpeed")
                    v.requestLayout()
                }
                if (!sb.netSpeedEnabled) {
                    lastTxBytes = -1L
                    lastRxBytes = -1L
                }
            }
        }

        return handles
    }

    /** As if the switch of the system had been touched: it reads it again and shows or hides the speed. */
    private fun readSystemSwitch(ctrl: Any) {
        ReflectHelper.getFieldValue<ContentObserver>(ctrl, "mShowNetworkSpeedObserver")?.dispatchChange(false, null)
    }

    /** The system counts again after four seconds, and here after as long as the user wants. */
    private fun scheduleNextTick(handler: Any?, sb: StatusBarConfig) {
        val ctrl = ReflectHelper.getFieldValue<Any>(handler, "this\$0") ?: return
        controllerRef = WeakReference(ctrl)
        if (!sb.netSpeedEnabled || ReflectHelper.getFieldValue<Boolean>(ctrl, "mIsStatusBarHidden") == true) return
        val bgHandler = ReflectHelper.getFieldValue<Handler>(ctrl, "mBgHandler") ?: handler as? Handler ?: return
        val customDelay = sb.netSpeedRefreshSec.coerceIn(1, 6) * 1000L
        if (customDelay != 4000L) {
            bgHandler.removeMessages(MSG_UPDATE_NET_SPEED)
            bgHandler.sendEmptyMessageDelayed(MSG_UPDATE_NET_SPEED, customDelay)
        }
    }

    private fun captureNativeSpeedMetrics(view: View, overwrite: Boolean) {
        val numTv = ReflectHelper.getFieldValue<TextView>(view, "mNetworkSpeedNumberText")
        val unitTv = ReflectHelper.getFieldValue<TextView>(view, "mNetworkSpeedUnitText")
        if (numTv != null) {
            if (overwrite || numTv.getTag(TAG_ORIG_TRANS_Y) == null) {
                numTv.setTag(TAG_ORIG_TRANS_Y, numTv.translationY)
            }
            if (numTv.textSize > 0f && (overwrite || numTv.getTag(TAG_ORIG_TEXT_SIZE_PX) == null)) {
                numTv.setTag(TAG_ORIG_TEXT_SIZE_PX, numTv.textSize)
            }
        }
        if (unitTv != null) {
            if (overwrite || unitTv.getTag(TAG_ORIG_TRANS_Y) == null) {
                unitTv.setTag(TAG_ORIG_TRANS_Y, unitTv.translationY)
            }
            if (unitTv.textSize > 0f && (overwrite || unitTv.getTag(TAG_ORIG_TEXT_SIZE_PX) == null)) {
                unitTv.setTag(TAG_ORIG_TEXT_SIZE_PX, unitTv.textSize)
            }
        }
    }

    private fun sampleUpDownRates() {
        val now = System.currentTimeMillis()
        val rawTx = runCatching { TrafficStats.getTotalTxBytes() }.getOrDefault(-1L)
        val rawRx = runCatching { TrafficStats.getTotalRxBytes() }.getOrDefault(-1L)
        if (rawTx < 0L || rawRx < 0L) return

        // Subtract loopback ("lo") bytes just like HyperOS NetworkSpeedController$5
        val loTx = runCatching { TrafficStats.getTxBytes("lo") }.getOrDefault(0L).coerceAtLeast(0L)
        val loRx = runCatching { TrafficStats.getRxBytes("lo") }.getOrDefault(0L).coerceAtLeast(0L)
        val tx = (rawTx - loTx).coerceAtLeast(0L)
        val rx = (rawRx - loRx).coerceAtLeast(0L)

        val dt = now - lastSampleTimeMs
        if (lastTxBytes >= 0L && lastRxBytes >= 0L && dt > 200L) {
            val dTx = (tx - lastTxBytes).coerceAtLeast(0L)
            val dRx = (rx - lastRxBytes).coerceAtLeast(0L)
            currentUpBytesPerSec = (dTx * 1000L) / dt
            currentDownBytesPerSec = (dRx * 1000L) / dt
        }
        lastTxBytes = tx
        lastRxBytes = rx
        lastSampleTimeMs = now
    }

    private fun isBelowAutoHideThreshold(sb: StatusBarConfig): Boolean {
        val totalBps = (currentUpBytesPerSec + currentDownBytesPerSec).coerceAtLeast(0L)
        val thresholdBytes = sb.netSpeedHideThresholdKb.toLong() * 1024L
        return totalBps < thresholdBytes
    }

    private fun canControllerShowView(view: View): Boolean {
        val visByCtrl = ReflectHelper.getFieldValue<Boolean>(view, "mVisibleByController") ?: true
        val blocked = ReflectHelper.getFieldValue<Boolean>(view, "mBlocked") ?: false
        return visByCtrl && !blocked
    }

    private fun applySpeedStyling(module: XposedModule, view: View, sb: StatusBarConfig) {
        val numTv = ReflectHelper.getFieldValue<TextView>(view, "mNetworkSpeedNumberText")
        val unitTv = ReflectHelper.getFieldValue<TextView>(view, "mNetworkSpeedUnitText")
        applySpeedFontAndScale(module, view, sb)

        if (!sb.netSpeedEnabled) {
            if (view.getTag(TAG_HIDDEN_BY_THRESHOLD) == true) {
                view.setTag(TAG_HIDDEN_BY_THRESHOLD, false)
                if (canControllerShowView(view)) {
                    view.visibility = View.VISIBLE
                }
            }
            if (view.getTag(TAG_SPEED_MODIFIED) == true) {
                view.setTag(TAG_SPEED_MODIFIED, false)
                restoreDualRowTranslations(numTv, unitTv)
                restoreContainerEndPadding(view, numTv)
                alignRows(numTv, unitTv, mode = null)
                unitTv?.visibility = View.VISIBLE
            }
            return
        }
        view.setTag(TAG_SPEED_MODIFIED, true)

        if (sb.netSpeedAutoHide && isBelowAutoHideThreshold(sb)) {
            if (view.visibility != View.GONE) {
                view.setTag(TAG_HIDDEN_BY_THRESHOLD, true)
                view.visibility = View.GONE
            }
            return
        } else if (view.getTag(TAG_HIDDEN_BY_THRESHOLD) == true) {
            view.setTag(TAG_HIDDEN_BY_THRESHOLD, false)
            if (canControllerShowView(view) && view.visibility != View.VISIBLE) {
                view.visibility = View.VISIBLE
            }
        }

        val totalBps = (currentUpBytesPerSec + currentDownBytesPerSec).coerceAtLeast(0L)
        val style = NetworkSpeedStyle.fromCode(sb.netSpeedStyle)
        if (style == NetworkSpeedStyle.DEFAULT && sb.netSpeedUnitStyle == 0) {
            restoreDualRowTranslations(numTv, unitTv)
            restoreContainerEndPadding(view, numTv)
            unitTv?.visibility = View.VISIBLE
            alignRows(numTv, unitTv, sb.netSpeedAlignMode)
            return
        }

        when (style) {
            NetworkSpeedStyle.DEFAULT, NetworkSpeedStyle.DUAL_ROW -> {
                restoreDualRowTranslations(numTv, unitTv)
                restoreContainerEndPadding(view, numTv)
                val (numStr, unitStr) = NetSpeedText.of(totalBps, sb.netSpeedUnitStyle)
                numTv?.text = "$numStr "
                unitTv?.text = "$unitStr "
                unitTv?.visibility = if (unitStr.isEmpty()) View.GONE else View.VISIBLE
                if (unitStr.isEmpty()) {
                    numTv?.translationY = 0f
                }
            }

            NetworkSpeedStyle.SINGLE_LINE -> {
                // Clear stock negative dual-row translationY so single-line speed sits vertically centered!
                numTv?.translationY = 0f
                restoreContainerEndPadding(view, numTv)
                val (numStr, unitStr) = NetSpeedText.of(totalBps, sb.netSpeedUnitStyle)
                numTv?.text = if (unitStr.isEmpty()) "$numStr " else "$numStr$unitStr "
                unitTv?.visibility = View.GONE
            }

            NetworkSpeedStyle.SEPARATED -> {
                restoreDualRowTranslations(numTv, unitTv)
                restoreContainerEndPadding(view, numTv)
                val upText = NetSpeedText.compact(currentUpBytesPerSec, sb.netSpeedUnitStyle)
                val downText = NetSpeedText.compact(currentDownBytesPerSec, sb.netSpeedUnitStyle)
                numTv?.text = "$upText "
                unitTv?.text = "$downText "
                unitTv?.visibility = View.VISIBLE
            }

            NetworkSpeedStyle.ARROW -> {
                restoreDualRowTranslations(numTv, unitTv)
                applyDirectionalSpeed(view, numTv, unitTv, "↑", "↓", sb)
            }

            NetworkSpeedStyle.FILLED_TRIANGLE -> {
                restoreDualRowTranslations(numTv, unitTv)
                applyDirectionalSpeed(view, numTv, unitTv, "▲", "▼", sb)
            }

            NetworkSpeedStyle.OUTLINE_TRIANGLE -> {
                restoreDualRowTranslations(numTv, unitTv)
                applyDirectionalSpeed(view, numTv, unitTv, "△", "▽", sb)
            }
        }

        // Align after writing the new text so trailing-space measurement matches the current frame.
        alignRows(numTv, unitTv, sb.netSpeedAlignMode)

        if (view is LinearLayout) {
            view.gravity = Gravity.CENTER_VERTICAL
        }
    }

    /**
     * Lines up the two rows. Each is only as wide as its text, so the gravity of the text does nothing:
     * what counts is where the container puts the row. A null [mode] gives back the stock position.
     */
    private fun alignRows(numTv: TextView?, unitTv: TextView?, mode: Int?) {
        // Only level out trailing space when the current text actually ends with one.
        val numSpace = if (mode == ALIGN_RIGHT && numTv?.text?.endsWith(' ') == true) {
            numTv.paint.measureText(" ")
        } else {
            0f
        }
        val unitSpace = if (mode == ALIGN_RIGHT && unitTv?.text?.endsWith(' ') == true) {
            unitTv.paint.measureText(" ")
        } else {
            0f
        }
        alignRow(numTv, mode, rightMargin = (unitSpace - numSpace).roundToInt().coerceAtLeast(0))
        alignRow(unitTv, mode, rightMargin = (numSpace - unitSpace).roundToInt().coerceAtLeast(0))
    }

    private fun alignRow(row: TextView?, mode: Int?, rightMargin: Int) {
        val params = row?.layoutParams as? FrameLayout.LayoutParams ?: return
        val stockGravity = row.getTag(TAG_ORIG_LAYOUT_GRAVITY) as? Int
            ?: params.gravity.also { row.setTag(TAG_ORIG_LAYOUT_GRAVITY, it) }
        val gravity = when (mode) {
            null -> stockGravity
            ALIGN_LEFT -> Gravity.LEFT or Gravity.CENTER_VERTICAL
            ALIGN_RIGHT -> Gravity.RIGHT or Gravity.CENTER_VERTICAL
            else -> Gravity.CENTER
        }
        if (params.gravity == gravity && params.rightMargin == rightMargin) return
        params.gravity = gravity
        params.rightMargin = rightMargin
        row.layoutParams = params
    }

    private fun restoreDualRowTranslations(numTv: TextView?, unitTv: TextView?) {
        (numTv?.getTag(TAG_ORIG_TRANS_Y) as? Float)?.let { numTv.translationY = it }
        (unitTv?.getTag(TAG_ORIG_TRANS_Y) as? Float)?.let { unitTv.translationY = it }
    }

    private fun applyDirectionalSpeed(
        view: View,
        numTv: TextView?,
        unitTv: TextView?,
        upIcon: String,
        downIcon: String,
        sb: StatusBarConfig
    ) {
        val upVal = NetSpeedText.compact(currentUpBytesPerSec, sb.netSpeedUnitStyle)
        val downVal = NetSpeedText.compact(currentDownBytesPerSec, sb.netSpeedUnitStyle)
        val topLine = if (sb.netSpeedSwapIcon) "$upVal$upIcon" else "$upIcon$upVal"
        val botLine = if (sb.netSpeedSwapIcon) "$downVal$downIcon" else "$downIcon$downVal"
        numTv?.text = topLine
        unitTv?.text = botLine
        unitTv?.visibility = View.VISIBLE
        // Keep a consistent compact trailing gap instead of a full font-width space character.
        val container = numTv?.parent as? View ?: return
        if (container.getTag(TAG_ORIG_CONTAINER_PAD_END) == null) {
            container.setTag(TAG_ORIG_CONTAINER_PAD_END, container.paddingEnd)
        }
        val endPad = ReflectHelper.dpToPx(container.context, 2f)
        if (container.paddingEnd != endPad) {
            container.setPaddingRelative(container.paddingStart, container.paddingTop, endPad, container.paddingBottom)
            ReflectHelper.setFieldValue(view, "mEmptyWidth", -1)
        }
    }

    private fun restoreContainerEndPadding(view: View, numTv: TextView?) {
        val container = numTv?.parent as? View ?: return
        val origEnd = container.getTag(TAG_ORIG_CONTAINER_PAD_END) as? Int ?: return
        if (container.paddingEnd != origEnd) {
            container.setPaddingRelative(container.paddingStart, container.paddingTop, origEnd, container.paddingBottom)
            ReflectHelper.setFieldValue(view, "mEmptyWidth", -1)
        }
    }

    private fun applySpeedFontAndScale(module: XposedModule, view: View, sb: StatusBarConfig) {
        val numTv = ReflectHelper.getFieldValue<TextView>(view, "mNetworkSpeedNumberText")
        val unitTv = ReflectHelper.getFieldValue<TextView>(view, "mNetworkSpeedUnitText")
        var invalidateWidthCache = false

        if (sb.fontEnabled && sb.fontWeightNetSpeed >= 100) {
            StatusBarFontHelper.applyToTextView(module, sb, numTv, sb.fontWeightNetSpeed)
            StatusBarFontHelper.applyToTextView(module, sb, unitTv, sb.fontWeightNetSpeed)
            invalidateWidthCache = true
        }

        if (sb.netSpeedEnabled) {
            numTv?.fontFeatureSettings = "tnum"
            unitTv?.fontFeatureSettings = "tnum"
            val style = NetworkSpeedStyle.fromCode(sb.netSpeedStyle)
            if (sb.netSpeedScale != 1.0f || style != NetworkSpeedStyle.DEFAULT) {
                val baseNumSp = when (style) {
                    NetworkSpeedStyle.SINGLE_LINE -> 11.0f
                    NetworkSpeedStyle.SEPARATED,
                    NetworkSpeedStyle.ARROW,
                    NetworkSpeedStyle.FILLED_TRIANGLE,
                    NetworkSpeedStyle.OUTLINE_TRIANGLE -> 8.2f
                    else -> 8.8f
                }
                val baseUnitSp = when (style) {
                    NetworkSpeedStyle.SEPARATED,
                    NetworkSpeedStyle.ARROW,
                    NetworkSpeedStyle.FILLED_TRIANGLE,
                    NetworkSpeedStyle.OUTLINE_TRIANGLE -> 8.2f
                    else -> 6.8f
                }
                numTv?.setTextSize(TypedValue.COMPLEX_UNIT_SP, baseNumSp * sb.netSpeedScale)
                unitTv?.setTextSize(TypedValue.COMPLEX_UNIT_SP, baseUnitSp * sb.netSpeedScale)
                invalidateWidthCache = true
            } else {
                (numTv?.getTag(TAG_ORIG_TEXT_SIZE_PX) as? Float)?.let {
                    numTv.setTextSize(TypedValue.COMPLEX_UNIT_PX, it)
                }
                (unitTv?.getTag(TAG_ORIG_TEXT_SIZE_PX) as? Float)?.let {
                    unitTv.setTextSize(TypedValue.COMPLEX_UNIT_PX, it)
                }
            }
        } else {
            numTv?.fontFeatureSettings = null
            unitTv?.fontFeatureSettings = null
        }

        if (invalidateWidthCache) {
            // Force NetworkSpeedView.getNetworkSpeedWidth() to re-measure instead of returning stale mEmptyWidth
            ReflectHelper.setFieldValue(view, "mEmptyWidth", -1)
        }
    }

    companion object {
        /** What the system is told of its own switch, which stays as the user left it. */
        internal fun switchFor(system: Any?, isCustom: Boolean): Any? = if (isCustom && system == false) true else system

        private const val MSG_UPDATE_NET_SPEED = 0x30d41 // 200001 verified from HyperOS 4.0.6.0 DEX
        private const val MSG_SYSTEM_SWITCH = 100002 // the same in 4.0.6 and 4.0.10
        private const val TAG_ORIG_TRANS_Y = 0x7A050001
        private const val TAG_ORIG_TEXT_SIZE_PX = 0x7A050002
        private const val TAG_HIDDEN_BY_THRESHOLD = 0x7A050003
        private const val TAG_SPEED_MODIFIED = 0x7A050004
        private const val TAG_ORIG_LAYOUT_GRAVITY = 0x7A050005
        private const val TAG_ORIG_CONTAINER_PAD_END = 0x7A050006

        private const val ALIGN_LEFT = 0
        private const val ALIGN_RIGHT = 2
    }
}
