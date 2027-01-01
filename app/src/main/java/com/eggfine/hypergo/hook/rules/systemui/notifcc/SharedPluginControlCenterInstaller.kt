package com.eggfine.hypergo.hook.rules.systemui.notifcc

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.SeekBar
import android.widget.TextView
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.dpToPx
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.roundToInt

internal object SharedPluginControlCenterInstaller {
    private const val TAG_CC_SLIDER_PCT = "hypergo_cc_slider_pct"
    private const val TAG_VOL_COL_PCT = "hypergo_vol_col_pct"
    private const val TAG_ICON_SCALED = 0x7A080004
    private const val ITEM_TYPE_QS_TILE = 8453

    private val installedLoaders: MutableSet<ClassLoader> = Collections.newSetFromMap(WeakHashMap())
    private val mainPanelAdapters: MutableSet<Any> = Collections.newSetFromMap(WeakHashMap())
    private val toggleSliderHolders: MutableSet<Any> = Collections.newSetFromMap(WeakHashMap())
    private val volumeColumns: MutableSet<Any> = Collections.newSetFromMap(WeakHashMap())
    private val qsTileViews: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())
    private val grids: MutableMap<ClassLoader, CcGrid> = WeakHashMap()
    private val brightnessIcons: MutableMap<ClassLoader, BrightnessIcon> = WeakHashMap()

    fun installIfNeeded(
        module: XposedModule,
        pluginCl: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val shouldInstall = synchronized(installedLoaders) {
            installedLoaders.add(pluginCl)
        }
        if (!shouldInstall) return emptyList()

        val handles = mutableListOf<XposedInterface.HookHandle>()
        val grid = CcGrid(module, pluginCl, config)
        synchronized(grids) { grids[pluginCl] = grid }
        grid.install(handles)
        TileWidthEditor.install(module, pluginCl, config, handles) { refreshTileSpans() }
        installHideEditButtonHooks(module, pluginCl, config, handles)
        installCustomTileColumnsHooks(module, pluginCl, config, handles)
        installCcSliderPercentageHooks(module, pluginCl, config, handles)
        val brightnessIcon = BrightnessIcon(module, pluginCl, config)
        synchronized(brightnessIcons) { brightnessIcons[pluginCl] = brightnessIcon }
        brightnessIcon.install(handles)
        installVolumeDialogPercentageHooks(module, pluginCl, config, handles)

        HookLogger.info(
            module,
            "HyperGO-NotifCC: installed ${handles.size} plugin hooks on cl=${pluginCl.javaClass.simpleName}"
        )
        return handles
    }

    private fun resolveCustomCols(config: HookConfigStore): Int {
        // A layout of the user has four columns.
        if (!config.moduleEnabled || config.system.notifCc.ccArranged) return 0
        val cols = config.system.notifCc.ccCustomTileColumns
        return if (cols in 3..6) cols else 0
    }

    private fun lcmWithFour(cols: Int): Int = when (cols) {
        3 -> 12
        4 -> 4
        5 -> 20
        6 -> 12
        else -> 4
    }

    private fun isStandardFourColPanel(adapter: Any): Boolean {
        val mainCtrlLazy = ReflectHelper.getFieldValue<Any>(adapter, "mainPanelController")
        val mainCtrl = ReflectHelper.invokeMethod(mainCtrlLazy, "get")
        val styleObj = ReflectHelper.invokeMethod(mainCtrl, "getStyle")
            ?: ReflectHelper.getFieldValue<Any>(adapter, "style")
        val styleName = (styleObj as? Enum<*>)?.name ?: styleObj?.toString()
        if (styleName == "COMPACT") return false
        if (styleName == "WIDE_FOLD_COMPACT") {
            val isRight = ReflectHelper.getFieldValue<Boolean>(adapter, "isRightPanel") ?: false
            if (isRight) return false
        }
        return true
    }

    private fun installHideEditButtonHooks(
        module: XposedModule,
        pluginCl: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val editBtnCls = ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.controlcenter.panel.main.qs.EditButtonController"
        ) ?: return

        ReflectHelper.findMethodExactOrR8(
            editBtnCls,
            "available",
            Boolean::class.javaPrimitiveType!!
        )?.let { m ->
            ReflectHelper.hookSafe(module, "plugin_cc_hide_edit_avail", m) { chain ->
                if (config.moduleEnabled && config.system.notifCc.ccHideEditButton && !config.system.notifCc.ccTileWidthsEditable) {
                    false
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        ReflectHelper.findMethodExactOrR8(editBtnCls, "getListItems")?.let { m ->
            ReflectHelper.hookSafe(module, "plugin_cc_hide_edit_items", m) { chain ->
                if (config.moduleEnabled && config.system.notifCc.ccHideEditButton && !config.system.notifCc.ccTileWidthsEditable) {
                    ArrayList<Any>(0)
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }
    }

    private fun installCustomTileColumnsHooks(
        module: XposedModule,
        pluginCl: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val adapterCls = ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.controlcenter.panel.main.recyclerview.MainPanelAdapter"
        )
        if (adapterCls != null) {
            for ((idx, ctor) in adapterCls.declaredConstructors.withIndex()) {
                if (ctor.parameterCount >= 10) {
                    ReflectHelper.hookAfter(module, "plugin_cc_adapter_init_$idx", ctor) { chain, _ ->
                        // Only remembered: the adapter is made while its controller is being made. Asking for the
                        // controller here makes a second one, and System UI crashes over that at every start.
                        // The panel sets the columns before it is shown, and that goes through "setSpan" below.
                        val adapter = chain.thisObject ?: return@hookAfter
                        synchronized(mainPanelAdapters) { mainPanelAdapters.add(adapter) }
                        synchronized(grids) { grids[pluginCl] }?.attach(adapter)
                    }?.let { handles.add(it) }
                }
            }

            ReflectHelper.findMethodExactOrR8(
                adapterCls,
                "setSpan",
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "plugin_cc_adapter_set_span", m) { chain ->
                    val adapter = chain.thisObject
                    val requested = chain.getArg(0) as? Int ?: 4
                    val cols = resolveCustomCols(config)
                    val effective = if (adapter != null &&
                        requested == 4 &&
                        cols != 0 &&
                        cols != 4 &&
                        isStandardFourColPanel(adapter)
                    ) {
                        lcmWithFour(cols)
                    } else {
                        requested
                    }
                    chain.proceed(arrayOf(effective))
                }?.let { handles.add(it) }
            }

            val holderBaseCls = ReflectHelper.loadClassOrNull(
                pluginCl,
                "miui.systemui.controlcenter.panel.main.recyclerview.MainPanelItemViewHolder"
            )
            if (holderBaseCls != null) {
                ReflectHelper.findMethodExactOrR8(
                    adapterCls,
                    "handleChangeSpreadRow",
                    holderBaseCls
                )?.let { m ->
                    ReflectHelper.hookSafe(module, "plugin_cc_spread_row", m) { chain ->
                        val adapter = chain.thisObject ?: return@hookSafe chain.proceed()
                        val holder = chain.getArg(0) ?: return@hookSafe chain.proceed()
                        val currentSpan = ReflectHelper.getFieldValue<Int>(adapter, "span") ?: 4
                        // Without columns from here, any other number is that of a changed plugin, which knows its own rows.
                        if (currentSpan == 4 || resolveCustomCols(config).let { it == 0 || it == 4 }) {
                            return@hookSafe chain.proceed()
                        }
                        val lm = ReflectHelper.getFieldValue<Any>(adapter, "layoutManager")
                            ?: return@hookSafe chain.proceed()
                        val lookup = ReflectHelper.invokeMethod(lm, "getSpanSizeLookup")
                            ?: return@hookSafe chain.proceed()
                        val pos = ReflectHelper.invokeMethod(holder, "getAbsoluteAdapterPosition") as? Int
                            ?: return@hookSafe null
                        if (pos < 0) return@hookSafe null
                        val groupIdx = (ReflectHelper.invokeMethod(
                            lookup,
                            "getSpanGroupIndex",
                            pos,
                            currentSpan
                        ) as? Int ?: 0).coerceIn(0, 9)
                        val oldRow = ReflectHelper.invokeMethod(
                            holder,
                            "getSpreadRow\$miui_controlcenter_release"
                        ) as? Int ?: return@hookSafe chain.proceed()
                        if (groupIdx != oldRow) {
                            val attachedArr = ReflectHelper.getFieldValue<Array<*>>(adapter, "attachedHolders")
                            @Suppress("UNCHECKED_CAST")
                            val oldList = attachedArr?.getOrNull(oldRow) as? MutableCollection<Any>
                            @Suppress("UNCHECKED_CAST")
                            val newList = attachedArr?.getOrNull(groupIdx) as? MutableCollection<Any>
                            if (oldList != null && newList != null && oldList.remove(holder)) {
                                newList.add(holder)
                            }
                            ReflectHelper.invokeMethod(
                                holder,
                                "setSpreadRow\$miui_controlcenter_release",
                                groupIdx
                            )
                            ReflectHelper.invokeMethod(adapter, "updateSpread", holder)
                        }
                        null
                    }?.let { handles.add(it) }
                }
            }
        }

        ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.controlcenter.panel.main.recyclerview.MainPanelAdapter\$layoutManager\$1\$1"
        )?.let { lookupCls ->
            ReflectHelper.findMethodExactOrR8(
                lookupCls,
                "getSpanSize",
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "plugin_cc_span_lookup", m) { chain ->
                    val cols = resolveCustomCols(config)
                    val editable = config.moduleEnabled && config.system.notifCc.ccTileWidthsEditable
                    if (!editable && (cols == 0 || cols == 4)) {
                        return@hookSafe chain.proceed()
                    }
                    val lookup = chain.thisObject ?: return@hookSafe chain.proceed()
                    val adapter = ReflectHelper.getFieldValue<Any>(lookup, "this\$0")
                        ?: return@hookSafe chain.proceed()
                    val gridSpan = ReflectHelper.getFieldValue<Int>(adapter, "span") ?: 4
                    val expectedGridSpan = lcmWithFour(cols)
                    if (gridSpan != expectedGridSpan) {
                        return@hookSafe chain.proceed()
                    }
                    val pos = chain.getArg(0) as? Int ?: return@hookSafe gridSpan
                    val contentMap = ReflectHelper.getFieldValue<Map<*, *>>(adapter, "contentMap")
                        ?: return@hookSafe gridSpan
                    val item = findAdapterItemAt(contentMap, pos) ?: return@hookSafe gridSpan
                    val itemType = ReflectHelper.invokeMethod(item, "getType") as? Int ?: 0
                    if (itemType == ITEM_TYPE_QS_TILE) {
                        val columns = if (cols == 0) 4 else cols
                        val width = if (editable) TileWidthEditor.width(item, columns) else 1
                        return@hookSafe TileWidths.span(gridSpan, columns, width)
                    }
                    if (cols == 0 || cols == 4) return@hookSafe chain.proceed()
                    val rawSpan = (ReflectHelper.invokeMethod(item, "getSpanSize") as? Int ?: 4)
                        .coerceIn(1, 4)
                    val scaleUnit = gridSpan / 4
                    (rawSpan * scaleUnit).coerceIn(1, gridSpan)
                }?.let { handles.add(it) }
            }
        }

        ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.controlcenter.qs.tileview.QSTileItemView",
            module
        )?.let { tileViewCls ->
            ReflectHelper.findMethodExactOrR8(tileViewCls, "onFinishInflate")?.let { m ->
                ReflectHelper.hookAfter(module, "plugin_cc_tile_inflate", m) { chain, _ ->
                    val tileView = chain.thisObject as? View ?: return@hookAfter
                    synchronized(qsTileViews) { qsTileViews.add(tileView) }
                    tileView.addOnLayoutChangeListener { v, left, _, right, _, _, _, _, _ ->
                        applyTileIconColumnScale(v, right - left, config)
                    }
                }?.let { handles.add(it) }
            }
        }
    }

    private fun applyTileIconColumnScale(tileView: View, cellWidthPx: Int, config: HookConfigStore) {
        val iconView = ReflectHelper.invokeMethod(tileView, "getIcon") as? View ?: return
        val cols = resolveCustomCols(config)
        if (cols < 5 || cellWidthPx <= 0 || iconView.width <= 0) {
            // Another size than the one from here belongs to a changed plugin.
            (iconView.getTag(TAG_ICON_SCALED) as? Pair<*, *>)?.let { (x, y) ->
                iconView.setTag(TAG_ICON_SCALED, null)
                iconView.scaleX = x as Float
                iconView.scaleY = y as Float
            }
            return
        }
        val padPx = dpToPx(tileView.context, 6f)
        val availablePx = (cellWidthPx - padPx).coerceAtLeast(1)
        val scale = (availablePx.toFloat() / iconView.width.toFloat()).coerceIn(0.68f, 1f)
        if (iconView.getTag(TAG_ICON_SCALED) == null) iconView.setTag(TAG_ICON_SCALED, iconView.scaleX to iconView.scaleY)
        if (kotlin.math.abs(iconView.scaleX - scale) > 0.005f) {
            iconView.pivotX = iconView.width * 0.5f
            iconView.pivotY = iconView.height * 0.5f
            iconView.scaleX = scale
            iconView.scaleY = scale
        }
    }

    private fun findAdapterItemAt(contentMap: Map<*, *>, index: Int): Any? {
        var remaining = index
        for (entry in contentMap.entries) {
            if (remaining < 0) return null
            val list = entry.value as? List<*> ?: continue
            if (list.size > remaining) {
                return list[remaining]
            }
            remaining -= list.size
        }
        return null
    }

    private fun installCcSliderPercentageHooks(
        module: XposedModule,
        pluginCl: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val holderCls = ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.controlcenter.panel.main.recyclerview.ToggleSliderViewHolder"
        )
        if (holderCls != null) {
            for ((idx, ctor) in holderCls.declaredConstructors.withIndex()) {
                ReflectHelper.hookAfter(module, "plugin_cc_slider_holder_init_$idx", ctor) { chain, _ ->
                    val holder = chain.thisObject ?: return@hookAfter
                    synchronized(toggleSliderHolders) { toggleSliderHolders.add(holder) }
                    updateCcSliderPercentage(holder, config)
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(
                holderCls,
                "setTopTextVisible",
                Boolean::class.javaPrimitiveType!!,
                String::class.java
            )?.let { m ->
                ReflectHelper.hookAfter(module, "plugin_cc_slider_top_text", m) { chain, _ ->
                    val holder = chain.thisObject ?: return@hookAfter
                    updateCcSliderPercentage(holder, config)
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(
                holderCls,
                "setDisableState",
                Boolean::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookAfter(module, "plugin_cc_slider_disable_state", m) { chain, _ ->
                    val holder = chain.thisObject ?: return@hookAfter
                    updateCcSliderPercentage(holder, config)
                }?.let { handles.add(it) }
            }
        }

        ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.controlcenter.panel.main.recyclerview.ToggleSliderViewHolder\$1\$1"
        )?.let { cbCls ->
            ReflectHelper.findMethodExactOrR8(
                cbCls,
                "onProgressChanged",
                Int::class.javaPrimitiveType!!,
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookAfter(module, "plugin_cc_slider_progress", m) { chain, _ ->
                    val holder = ReflectHelper.getFieldValue<Any>(chain.thisObject, "this\$0")
                        ?: return@hookAfter
                    updateCcSliderPercentage(holder, config)
                }?.let { handles.add(it) }
            }
        }

        for (ctrlName in listOf(
            "miui.systemui.controlcenter.panel.main.brightness.BrightnessSliderController",
            "miui.systemui.controlcenter.panel.main.volume.VolumeSliderController"
        )) {
            ReflectHelper.loadClassOrNull(pluginCl, ctrlName)?.let { ctrlCls ->
                ReflectHelper.findMethodExactOrR8(ctrlCls, "onBindViewHolder")?.let { m ->
                    ReflectHelper.hookAfter(
                        module,
                        "plugin_cc_slider_bind_${ctrlCls.simpleName}",
                        m
                    ) { chain, _ ->
                        val holder = ReflectHelper.invokeMethod(chain.thisObject, "getSliderHolder")
                            ?: return@hookAfter
                        synchronized(toggleSliderHolders) { toggleSliderHolders.add(holder) }
                        updateCcSliderPercentage(holder, config)
                    }?.let { handles.add(it) }
                }
            }
        }
    }

    private fun ensureOverlayBadge(container: ViewGroup, tag: String, topMarginDp: Float): TextView {
        (container.findViewWithTag<View>(tag) as? TextView)?.let { return it }
        val ctx = container.context
        val tv = TextView(ctx).apply {
            this.tag = tag
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            includeFontPadding = false
            isSingleLine = true
            gravity = Gravity.CENTER
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val lp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.CENTER_HORIZONTAL
        ).apply {
            topMargin = dpToPx(ctx, topMarginDp)
        }
        container.addView(tv, lp)
        return tv
    }

    private fun resolveSliderBadgeColor(ctx: Context, visualFillRatio: Float, muted: Boolean): Int {
        if (!muted && visualFillRatio >= 0.84f) {
            return Color.argb(215, 22, 24, 28)
        }
        val isNight = (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        return if (isNight) {
            Color.argb(235, 255, 255, 255)
        } else {
            Color.argb(225, 255, 255, 255)
        }
    }

    private fun updateCcSliderPercentage(holder: Any, config: HookConfigStore) {
        val binding = ReflectHelper.invokeMethod(holder, "getBinding")
            ?: ReflectHelper.getFieldValue<Any>(holder, "binding")
            ?: return
        val inner = ReflectHelper.getFieldValue<ViewGroup>(binding, "toggleSliderInner")
            ?: (ReflectHelper.invokeMethod(holder, "getContent") as? ViewGroup)
            ?: return

        val show = config.moduleEnabled && config.system.notifCc.ccShowBrightnessAndVolumePct
        if (!show) {
            inner.findViewWithTag<View>(TAG_CC_SLIDER_PCT)?.visibility = View.GONE
            return
        }

        val topText = ReflectHelper.getFieldValue<View>(binding, "topText")
        if (topText?.visibility == View.VISIBLE) {
            inner.findViewWithTag<View>(TAG_CC_SLIDER_PCT)?.visibility = View.GONE
            return
        }

        val slider = ReflectHelper.invokeMethod(holder, "getSlider") as? SeekBar ?: return
        val min = slider.min
        val max = slider.max
        if (max <= min) return
        val cur = slider.progress
        val visualRatio = ((cur - min).toFloat() / (max - min).toFloat()).coerceIn(0f, 1f)

        var effectiveMax = max
        val owner = ReflectHelper.invokeMethod(holder, "getOwner")
        if (owner != null && owner.javaClass.simpleName == "VolumeSliderController") {
            val streamMax = ReflectHelper.getFieldValue<Int>(owner, "streamMaxVolume") ?: 0
            val superThreshold = ReflectHelper.getFieldValue<Int>(owner, "superVolumeToastThreshold") ?: 0
            if (superThreshold in 1 until streamMax) {
                effectiveMax = superThreshold * 1000
            }
        }

        val pct = (((cur - min) * 100f) / (effectiveMax - min).coerceAtLeast(1))
            .roundToInt()
            .coerceIn(0, 100)
        val disabled = ReflectHelper.getFieldValue<Boolean>(holder, "disableState") ?: false

        val badge = ensureOverlayBadge(inner, TAG_CC_SLIDER_PCT, 13f)
        val label = "$pct%"
        if (badge.text.toString() != label) {
            badge.text = label
        }
        badge.setTextColor(resolveSliderBadgeColor(inner.context, visualRatio, disabled))
        badge.visibility = View.VISIBLE
    }

    private fun installVolumeDialogPercentageHooks(
        module: XposedModule,
        pluginCl: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val volColCls = ReflectHelper.loadClassOrNull(
            pluginCl,
            "com.android.systemui.miui.volume.VolumeColumn"
        ) ?: return

        ReflectHelper.findMethodByNameOrR8(volColCls, "initColumn", 6)?.let { m ->
            ReflectHelper.hookAfter(module, "plugin_vol_col_init", m) { chain, _ ->
                val col = chain.thisObject ?: return@hookAfter
                synchronized(volumeColumns) { volumeColumns.add(col) }
                updateVolumeColumnPercentage(col, config)
            }?.let { handles.add(it) }
        }

        ReflectHelper.findMethodExactOrR8(
            volColCls,
            "setSliderRatio",
            Float::class.javaPrimitiveType!!
        )?.let { m ->
            ReflectHelper.hookAfter(module, "plugin_vol_col_ratio", m) { chain, _ ->
                val col = chain.thisObject ?: return@hookAfter
                updateVolumeColumnPercentage(col, config)
            }?.let { handles.add(it) }
        }

        ReflectHelper.findMethodByNameOrR8(volColCls, "setSs", 1)?.let { m ->
            ReflectHelper.hookAfter(module, "plugin_vol_col_ss", m) { chain, _ ->
                val col = chain.thisObject ?: return@hookAfter
                updateVolumeColumnPercentage(col, config)
            }?.let { handles.add(it) }
        }

        ReflectHelper.findMethodExactOrR8(
            volColCls,
            "setSize",
            Boolean::class.javaPrimitiveType!!,
            Boolean::class.javaPrimitiveType!!
        )?.let { m ->
            ReflectHelper.hookAfter(module, "plugin_vol_col_size", m) { chain, _ ->
                val col = chain.thisObject ?: return@hookAfter
                updateVolumeColumnPercentage(col, config)
            }?.let { handles.add(it) }
        }
    }

    private fun updateVolumeColumnPercentage(col: Any, config: HookConfigStore) {
        val superVolTv = ReflectHelper.invokeMethod(col, "getSuperVolume") as? TextView ?: return
        val container = superVolTv.parent as? ViewGroup ?: return

        val show = config.moduleEnabled && config.system.notifCc.ccShowBrightnessAndVolumePct
        if (!show) {
            (container.findViewWithTag<View>(TAG_VOL_COL_PCT) as? VolumeBadge)?.disable()
            return
        }

        val slider = ReflectHelper.invokeMethod(col, "getSlider") as? SeekBar ?: return
        val min = slider.min
        val max = slider.max
        if (max <= min) return
        val cur = slider.progress
        val visualRatio = ((cur - min).toFloat() / (max - min).toFloat()).coerceIn(0f, 1f)

        val ss = ReflectHelper.invokeMethod(col, "getSs")
        val muted = ReflectHelper.getFieldValue<Boolean>(ss, "muted") ?: false
        val pct = if (muted) {
            0
        } else {
            val superAdd = ReflectHelper.invokeMethod(col, "getSuperAddIndex") as? Int ?: 0
            val levelMax = ReflectHelper.getFieldValue<Int>(ss, "levelMax") ?: 0
            val effectiveMax = if (superAdd > 0 && levelMax > superAdd) {
                (max.toLong() * (levelMax - superAdd) / levelMax).toInt().coerceAtLeast(min + 1)
            } else {
                max
            }
            (((cur - min) * 100f) / (effectiveMax - min).coerceAtLeast(1))
                .roundToInt()
                .coerceIn(0, 100)
        }

        val badge = container.findViewWithTag<VolumeBadge>(TAG_VOL_COL_PCT)
            ?: VolumeBadge(container.context, superVolTv).also {
                it.tag = TAG_VOL_COL_PCT
                container.addView(it, FrameLayout.LayoutParams(0, 0))
            }
        badge.bind("$pct%", visualRatio, muted, ReflectHelper.invokeMethod(col, "getIcon") as? View,
            ReflectHelper.invokeMethod(col, "isExpanded") == true)
    }

    private fun refreshTileSpans(configChanged: Boolean = false) {
        val adapters = synchronized(mainPanelAdapters) { mainPanelAdapters.toList() }
        for (adapter in adapters) {
            if (configChanged) ReflectHelper.invokeMethod(adapter, "updateSpanCount")
            val lm = ReflectHelper.getFieldValue<Any>(adapter, "layoutManager")
            val lookup = ReflectHelper.invokeMethod(lm, "getSpanSizeLookup")
            ReflectHelper.invokeMethod(lookup, "invalidateSpanIndexCache")
            ReflectHelper.invokeMethod(lookup, "invalidateSpanGroupIndexCache")
            if (configChanged) ReflectHelper.invokeMethod(adapter, "notifyChanged", false, false)
            ReflectHelper.invokeMethod(adapter, "notifyDataSetChanged")
        }
    }

    fun applyLivePluginConfigChanges(config: HookConfigStore) {
        synchronized(grids) { grids.values.toList() }.forEach { it.refresh() }
        refreshTileSpans(configChanged = true)
        val tileViews = synchronized(qsTileViews) { qsTileViews.toList() }
        for (tv in tileViews) {
            applyTileIconColumnScale(tv, tv.width, config)
        }

        val holders = synchronized(toggleSliderHolders) { toggleSliderHolders.toList() }
        for (holder in holders) {
            updateCcSliderPercentage(holder, config)
        }
        synchronized(brightnessIcons) { brightnessIcons.values.toList() }.forEach { it.refresh() }

        val cols = synchronized(volumeColumns) { volumeColumns.toList() }
        for (col in cols) {
            updateVolumeColumnPercentage(col, config)
        }
    }
}
