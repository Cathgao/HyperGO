package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.ImageView
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.rules.systemui.HostIds
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * Signal, network type and Wi-Fi strength as the icons of the system show them, also while those are hidden.
 *
 * Verified against HyperOS 4.0.6.0: `MiuiMobileIconBinder` and `MiuiWifiViewBinder` keep updating their
 * images whether or not the container shows them; the level is in the name of the image, and its original
 * ID is the tag of the view. Main thread only, apart from [install].
 */
internal object StatusSignals {
    /** From 0 to 4; `null` without a SIM in that slot, or with a hidden one, or without Wi-Fi. */
    data class Signals(
        val sim1: Int? = null,
        val sim2: Int? = null,
        val data: Int? = null,
        val wifi: Int? = null,
        val networkType: String = ""
    )

    var current = Signals()
        private set
    var onChanged: (() -> Unit)? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private var subIds: Set<Int> = emptySet()
    private val levels = HashMap<Int, Int>()
    private val types = HashMap<Int, String>()
    private var wifiLevel = 4
    private var signalViewId = 0

    private var shownOf: (Collection<Int>) -> List<Int> = { it.toList() }

    /** [icons] are the views of the system for signal and Wi-Fi that are in use. */
    fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        id: String,
        config: HookConfigStore,
        icons: Set<View>
    ): List<XposedInterface.HookHandle> {
        shownOf = { sims -> if (config.moduleEnabled) MobileSignalRule.shownNow(config.statusBar, sims) else sims.toList() }
        CellularTypeAndVisibilityStrategy.onDataSimChanged += ::update
        val handles = mutableListOf<XposedInterface.HookHandle>()
        StatusBarWifiStateTracker.addListener { update() }

        ReflectHelper.loadClassOrNull(classLoader, "com.android.systemui.statusbar.phone.ui.StatusBarIconControllerImpl")?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "setNewMobileIconSubIds", List::class.java)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_sims", m) { chain, _ ->
                    val ids = (chain.getArg(0) as? Iterable<*>)?.mapNotNull { (it as? Number)?.toInt() }?.filter { it >= 0 } ?: return@hookAfter
                    mainHandler.post {
                        subIds = ids.toSet()
                        update()
                    }
                }?.let { handles.add(it) }
            }
        }

        // Outside of the strategies that replace the images and then do not call the original.
        ReflectHelper.findMethodExactOrR8(ImageView::class.java, "setImageResource", Int::class.javaPrimitiveType!!)?.let { m ->
            // Every image of the process passes through this hook.
            config.whenNeeded({ it.fusedIconEnabled }) {
                ReflectHelper.hookAfter(module, "${id}_signal", m, XposedInterface.PRIORITY_HIGHEST) { chain, _ ->
                    val image = chain.thisObject as? ImageView ?: return@hookAfter
                    if (image.id == View.NO_ID || image.id != signalViewIdOf(image.context)) return@hookAfter
                    noteLevel(image, (image.tag as? Int)?.takeIf { it != 0 } ?: chain.getArg(0) as? Int ?: return@hookAfter)
                }?.let { handles.add(it) }
                // What came before it: the views have the latest pictures of the system in their tags.
                for (icon in icons) {
                    if (!icon.isAttachedToWindow) continue
                    val image = icon.findViewById<View>(signalViewIdOf(icon.context)) as? ImageView ?: continue
                    noteLevel(image, image.tag as? Int ?: continue)
                }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.mobile.ui.binder.MiuiMobileIconBinder\$bind\$1\$1\$22\$1"
        )?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "invokeSuspend", Any::class.java)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_type", m) { chain, _ ->
                    val label = ReflectHelper.getFieldValue<View>(chain.thisObject, "\$mobileTypeSingle") ?: return@hookAfter
                    val subId = subIdOf(label) ?: return@hookAfter
                    val name = ReflectHelper.getFieldValue<String>(chain.thisObject, "L\$0").orEmpty()
                    if (types.put(subId, name) != name) update()
                }?.let { handles.add(it) }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.wifi.ui.binder.MiuiWifiViewBinder"
        )?.let { cls ->
            ReflectHelper.findMethodByNameOrR8(cls, "setImageViewResId", 3)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_wifi", m, XposedInterface.PRIORITY_HIGHEST) { chain, _ ->
                    val image = chain.getArg(0) as? ImageView ?: return@hookAfter
                    StatusBarWifiStateTracker.ensureRegistered(image.context)
                    val name = nameOf(image.context, chain.getArg(1) as? Int ?: 0)
                    if ("wifi" !in name || "inout" in name) return@hookAfter
                    val level = LEVEL.findAll(name).lastOrNull()?.groupValues?.get(1)?.toIntOrNull()?.coerceAtMost(4) ?: return@hookAfter
                    if (wifiLevel != level) {
                        wifiLevel = level
                        update()
                    }
                }?.let { handles.add(it) }
            }
        }
        return handles
    }

    private fun noteLevel(image: ImageView, resource: Int) {
        val subId = subIdOf(image) ?: return
        val level = signalLevel(image.context, resource) ?: return
        if (levels.put(subId, level) != level) update()
    }

    /** Several images change at once, for instance when airplane mode is switched on. */
    fun update() {
        mainHandler.removeCallbacks(publish)
        mainHandler.post(publish)
    }

    private val publish = Runnable {
        val sims = subIds.ifEmpty { levels.keys }.sorted()
        val next = signalsOf(
            sims = sims,
            shown = shownOf(sims),
            dataId = MobileSignalRule.dataSubId(),
            slotOf = MobileSignalRule::slotOf,
            levels = levels,
            types = types,
            wifi = if (StatusBarWifiStateTracker.isWifiConnected()) wifiLevel else null
        )
        if (next != current) {
            current = next
            onChanged?.invoke()
        }
    }

    /** A card that is not in [shown] is treated like an empty slot, but the other one stays in its own. */
    internal fun signalsOf(
        sims: List<Int>,
        shown: List<Int>,
        dataId: Int,
        slotOf: (Int) -> Int,
        levels: Map<Int, Int>,
        types: Map<Int, String>,
        wifi: Int?
    ): Signals {
        val slots = sims.map(slotOf)
        val isPlaced = slots.isNotEmpty() && slots.all { it in 0..1 } && slots.distinct().size == slots.size
        fun levelIn(slot: Int): Int? {
            val subId = if (isPlaced) sims.getOrNull(slots.indexOf(slot)) else sims.getOrNull(slot)
            return subId?.takeIf { it in shown }?.let { levels[it] ?: 0 }
        }
        return Signals(
            sim1 = levelIn(0),
            sim2 = levelIn(1),
            data = if (dataId in shown) levels[dataId] else null,
            wifi = wifi,
            networkType = types[dataId]?.takeIf { dataId in shown && it.isNotBlank() }
                ?: shown.firstNotNullOfOrNull { id -> types[id]?.takeIf { it.isNotBlank() } }.orEmpty()
        )
    }

    private fun signalViewIdOf(context: Context): Int {
        if (signalViewId == 0) {
            signalViewId = HostIds.id(context.resources, "com.android.systemui", "mobile_signal").takeIf { it != 0 } ?: -2
        }
        return signalViewId
    }

    private fun subIdOf(view: View): Int? {
        var parent: Any? = view.parent
        while (parent is View) {
            if ("ModernStatusBarMobileView" in parent.javaClass.simpleName) {
                return (ReflectHelper.invokeMethod(parent, "getSubId") as? Int)?.takeIf { it >= 0 }
            }
            parent = parent.parent
        }
        return null
    }

    private fun signalLevel(context: Context, resource: Int): Int? {
        val name = nameOf(context, resource)
        if (listOf("null", "no_sim", "error", "empty").any { it in name }) return 0
        return LEVEL.findAll(name).lastOrNull()?.groupValues?.get(1)?.toIntOrNull()?.coerceAtMost(4)
    }

    private fun nameOf(context: Context, resource: Int): String =
        if (resource == 0) "" else runCatching { context.resources.getResourceEntryName(resource) }.getOrDefault("").lowercase()

    private val LEVEL = Regex("""([0-5])(?:_|$)""")
}
