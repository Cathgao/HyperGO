package com.eggfine.hypergo.hook.rules.systemui.notifcc

import android.content.Context
import android.content.SharedPreferences
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.content.edit
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrings
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/** Only normal, added QS records participate. Never write SystemUI's tile order or replace its listeners. */
internal object TileWidthEditor {
    private const val RECORD = "miui.systemui.controlcenter.panel.main.qs.QSRecord"
    private const val TILE = 8453
    private const val TAG_DECORATION = 0x7A050041
    private const val TAG_HANDLE = 0x7A050042
    private const val PREFS = "hypergo_cc_tile_widths"

    @Volatile private var store: SharedPreferences? = null

    private fun key(item: Any): String? {
        if (ReflectHelper.invokeMethod(item, "getAdded") != true) return null
        return (ReflectHelper.invokeMethod(item, "getSpec") as? String)?.takeIf { it.isNotBlank() }
    }

    private fun preferences(item: Any): SharedPreferences? {
        store?.let { return it }
        val context = ReflectHelper.getFieldValue<Context>(item, "context")?.applicationContext ?: return null
        return context.createDeviceProtectedStorageContext()
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .also { store = it }
    }

    fun width(item: Any, columns: Int): Int {
        val spec = key(item) ?: return 1
        return (preferences(item)?.getInt(spec, 1) ?: 1).coerceIn(1, columns)
    }

    fun install(
        module: XposedModule,
        loader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>,
        refresh: () -> Unit
    ) {
        val record = ReflectHelper.loadClassOrNull(loader, RECORD, module) ?: return
        fun enabled() = config.moduleEnabled && config.system.notifCc.ccEditTileWidths && !config.system.notifCc.ccArranged
        for ((name, args) in listOf("onBindViewHolder" to 0, "updateMode" to 2, "setAdded" to 1)) {
            val target = ReflectHelper.findMethodByNameOrR8(record, name, args) ?: continue
            ReflectHelper.hookAfter(module, "cc_tile_width_$name", target) { chain, _ ->
                val item = chain.thisObject ?: return@hookAfter
                val tile = ReflectHelper.invokeMethod(item, "getTileView") as? FrameLayout ?: return@hookAfter
                clear(tile)
                if (!enabled() || ReflectHelper.invokeMethod(item, "getType") != TILE) return@hookAfter
                val style = ReflectHelper.getFieldValue<Enum<*>>(tile, "style")?.name
                if (style == "COMPACT") return@hookAfter
                if (style == "WIDE_FOLD_COMPACT") {
                    val layout = ReflectHelper.invokeMethod(tile.parent, "getLayoutManager")
                    if (ReflectHelper.invokeMethod(layout, "getSpanCount") == 2) return@hookAfter
                }
                val spec = key(item) ?: return@hookAfter
                val prefs = preferences(item) ?: return@hookAfter
                val cols = config.system.notifCc.ccCustomTileColumns.takeIf { it in 3..6 } ?: 4
                val width = prefs.getInt(spec, 1).coerceIn(1, cols)
                val editing = ReflectHelper.getFieldValue<Enum<*>>(item, "mode")?.name == "EDIT"
                val description = if (editing) HookStrings.get(module, tile.context, R.string.cc_tile_width_handle, width) else ""
                decorate(tile, cols, width, editing, description) { next ->
                    runCatching {
                        if (!enabled() || key(item) != spec || ReflectHelper.invokeMethod(item, "getTileView") !== tile ||
                            ReflectHelper.getFieldValue<Enum<*>>(item, "mode")?.name != "EDIT") return@runCatching
                        prefs.edit {
                            if (next == 1) remove(spec) else putInt(spec, next)
                        }
                        tile.post { refresh() }
                    }.onFailure { HookLogger.warn(module, "cc_tile_resize_failed", "width=$next", it) }
                }
            }?.let(handles::add)
        }
        ReflectHelper.findMethodByNameOrR8(record, "onUnbindViewHolder", 0)?.let { unbind ->
            ReflectHelper.hookBefore(module, "cc_tile_width_unbind", unbind) { chain ->
                val tile = ReflectHelper.invokeMethod(chain.thisObject, "getTileView") as? FrameLayout
                if (tile != null) clear(tile)
            }?.let(handles::add)
        }
    }

    internal fun clear(tile: FrameLayout) {
        fun remove(tag: Int) {
            val child = tile.getTag(tag) as? View ?: return
            if (child.parent === tile) tile.removeView(child)
            tile.setTag(tag, null)
        }
        remove(TAG_HANDLE)
        remove(TAG_DECORATION)
    }

    internal fun decorate(
        tile: FrameLayout,
        cols: Int,
        width: Int,
        editing: Boolean,
        description: String,
        commit: (Int) -> Unit
    ) {
        val context = tile.context
        fun dp(value: Int) = (context.resources.displayMetrics.density * value + 0.5f).toInt()
        if (width > 1) {
            val backing = View(context).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                background = GradientDrawable().apply {
                    cornerRadius = dp(24).toFloat()
                    setColor(0x227889a8)
                    setStroke(dp(1), 0x40ffffff)
                }
            }
            val match = ViewGroup.LayoutParams.MATCH_PARENT
            tile.addView(backing, 0, FrameLayout.LayoutParams(match, match).apply {
                setMargins(dp(3), dp(3), dp(3), dp(3))
            })
            tile.setTag(TAG_DECORATION, backing)
        }
        if (editing) {
            val handle = TileResizeHandle(context, cols, width, description, commit)
            tile.addView(handle, FrameLayout.LayoutParams(dp(32), dp(32), Gravity.BOTTOM or Gravity.END))
            tile.setTag(TAG_HANDLE, handle)
        }
    }
}
