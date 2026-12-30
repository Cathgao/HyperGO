package com.eggfine.hypergo.hook.rules.systemui.notifcc

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.content.res.loader.ResourcesLoader
import android.content.res.loader.ResourcesProvider
import android.os.ParcelFileDescriptor
import android.system.Os
import android.view.View
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.ResTable
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.Collections
import java.util.WeakHashMap

/**
 * How round the cards of the control centre are, and whether its tiles are circles.
 *
 * HyperOS has one length for the corners of all cards and sliders. It stands in its code and in the shapes of its
 * backgrounds, from which the blur and the edge of the glass take their outline as well. So the length itself is changed, for
 * the control centre of this process only, see [ResTable].
 */
internal class PanelShape(private val module: XposedModule, private val loader: ClassLoader, private val config: HookConfigStore) {
    private val known: MutableSet<Resources> = Collections.newSetFromMap(WeakHashMap())
    private val icons: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())
    private var table: ResourcesLoader? = null
    private var corner = STOCK
    private var isBroken = false

    private val cc get() = config.system.notifCc
    private fun applies() = config.moduleEnabled && cc.ccLayoutOn && !cc.ccFlyme
    private fun wanted() = if (applies()) cc.ccCorner else STOCK
    private fun square() = applies() && cc.ccTileSquare

    fun install(handles: MutableList<XposedInterface.HookHandle>) {
        val icon = ReflectHelper.loadClassOrNull(loader, ICON, module) ?: return
        // The glass has no background and takes its outline from this number. It is asked for within short methods, too.
        ReflectHelper.findMethodExactOrR8(icon, "getCornerRadius")?.let { method ->
            ReflectHelper.hookSafe(module, "cc_shape_radius", method) { chain ->
                (chain.thisObject as? View)?.takeIf(::isSquare)?.let(::radius) ?: chain.proceed()
            }?.let(handles::add)
        }
        val outline = ReflectHelper.loadClassOrNull(loader, "$ICON\$icon\$1\$1", module)
        for (method in ReflectHelper.findAllMethodsByNameOrR8(icon, "updateSize") + outline?.declaredMethods.orEmpty().filter { it.name == "getOutline" }) {
            runCatching { module.deoptimize(method) }
        }
        // Without the glass HyperOS gives the tile a new round background with each of these.
        for ((name, count) in listOf("updateIconInternal" to 5, "updateResources" to 0)) {
            val method = ReflectHelper.findMethodByNameOrR8(icon, name, count) ?: continue
            ReflectHelper.hookAfter(module, "cc_shape_$name", method) { chain, _ -> (chain.thisObject as? View)?.let(::shape) }?.let(handles::add)
        }
    }

    /** Before anything is made with the resources of [context]. */
    fun attach(context: Context) {
        val resources = context.resources ?: return
        if (known.add(resources) && table != null) add(resources)
        apply()
    }

    /** True when the panel has to be laid out anew. */
    fun apply(): Boolean {
        val next = wanted()
        if (next == corner || isBroken) return false
        try {
            val first = known.firstOrNull() ?: return false
            val table = table ?: ResourcesLoader().also { made -> table = made; known.forEach(::add) }
            table.setProviders(if (next == STOCK) emptyList() else listOf(provider(first, next)))
            corner = next
            return true
        } catch (error: Throwable) {
            isBroken = true
            HookLogger.warn(module, "cc_shape", "corner=$next", error)
            return false
        }
    }

    private fun add(resources: Resources) {
        runCatching { resources.addLoaders(table ?: return) }.onFailure { HookLogger.warn(module, "cc_shape", "add", it) }
    }

    @android.annotation.SuppressLint("DiscouragedApi")
    private fun provider(resources: Resources, dp: Int): ResourcesProvider {
        val id = resources.getIdentifier(NAME, "dimen", CcGrid.PLUGIN)
        check(id != 0) { "no $NAME" }
        val data = ResTable.length(id, CcGrid.PLUGIN, NAME, dp)
        val file = Os.memfd_create("hypergo", 0)
        try {
            var at = 0
            while (at < data.size) at += Os.write(file, data, at, data.size - at)
            Os.lseek(file, 0, android.system.OsConstants.SEEK_SET)
            return ParcelFileDescriptor.dup(file).use { ResourcesProvider.loadFromTable(it, null) }
        } finally {
            Os.close(file)
        }
    }

    /** Lets [panel], the controller of the main panel, ask for all of its lengths again, as after a change of the display size. */
    fun renew(panel: Any?) {
        runCatching {
            val window = ReflectHelper.invokeMethod(ReflectHelper.invokeMethod(panel, "getWindowViewController"), "get") ?: return
            val resources = known.firstOrNull() ?: return
            // It compares with the configuration that it saw last.
            ReflectHelper.getFieldValue<Configuration>(window, "configuration")?.densityDpi = 1
            ReflectHelper.invokeMethod(window, "onConfigurationChanged", resources.configuration)
        }.onFailure { HookLogger.warn(module, "cc_shape", "renew", it) }
    }

    /** After the shape of the tiles was changed. */
    fun refresh() {
        for (icon in icons.toList()) ReflectHelper.invokeMethod(icon, "updateResources")
    }

    /** Neither the ones in our cards nor those of HyperOS's cards and panels. */
    private fun isTile(icon: View) = !TileIcon.isOurs(icon) && ReflectHelper.getFieldValue<Boolean>(icon, "card") != true &&
        ReflectHelper.getFieldValue<Boolean>(icon, "isDetailTile") != true

    private fun isSquare(icon: View) = square() && isTile(icon)

    private fun radius(icon: View): Float = PanelLook(icon.context).let { minOf(it.dp(cc.ccCorner.toFloat()), TileIcon.side(it) / 2) }

    private fun shape(icon: View) {
        if (!isTile(icon)) return
        icons += icon
        if (square()) ReflectHelper.invokeMethod(icon, "setCornerRadius", radius(icon))
        (ReflectHelper.invokeMethod(icon, "getIcon") as? View)?.invalidateOutline()
    }

    private companion object {
        const val ICON = "miui.systemui.controlcenter.qs.tileview.QSTileItemIconView"
        const val STOCK = 24
        const val NAME = "control_center_universal_corner_radius"
    }
}
