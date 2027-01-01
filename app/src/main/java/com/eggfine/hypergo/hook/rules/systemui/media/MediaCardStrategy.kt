package com.eggfine.hypergo.hook.rules.systemui.media

import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.widget.ProgressBar
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.NotifAndControlCenterConfig
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * The look of the media card among the notifications, which the lock screen shows as well, and of the one in the island: the
 * cover as its background, another progress line, and no button for the output device.
 *
 * Verified against HyperOS 4.0.6 and 4.0.10, whose classes are the same here. SystemUI makes both cards, the plugin only
 * places the one of the island:
 * - `MiuiMediaViewControllerImpl` fills the views of a `MiuiMediaViewHolder`, `MiuiIslandMediaViewBinderImpl` those of a
 *   `MiuiIslandMediaViewHolder`. The holders, methods and fields used here have the same names in both.
 * - `MiuiMediaNotificationControllerImpl.updateLayout` lays the first one out anew and shows every view of it again.
 *   `PlayerIslandConstraintLayout`, the root of both views of the island, does so whenever it comes into a window.
 * - `HyperProgressSeekBar` draws the progress. Only the bars of the two cards are drawn by HyperGO.
 */
class MediaCardStrategy : HookStrategy {
    override val id: String = "media_card"
    override val targetPackage: String = "com.android.systemui"
    override val helpers: List<Class<*>> get() = listOf(MediaCard::class.java)

    private val main = Handler(Looper.getMainLooper())
    private val covers = CoverMaker(main)
    private val lines = ProgressLines()

    /** By the class that fills them. Main thread only. */
    private val cards = HashMap<Any, MediaCard>()

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        val settings: () -> NotifAndControlCenterConfig? = { config.system.notifCc.takeIf { config.moduleEnabled } }
        val owners = listOf(NOTIFICATION, ISLAND).mapNotNull { ReflectHelper.loadClassOrNull(classLoader, it, module) }

        fun after(owner: Class<*>, name: String, action: (Any) -> Unit) {
            val method = ReflectHelper.findMethodByNameOrR8(owner, name) ?: return
            ReflectHelper.hookAfter(module, "${id}_${owner.simpleName}_$name", method) { chain, _ -> chain.thisObject?.let(action) }?.let(handles::add)
        }

        // Runs when a card is made. Later there would be no way to find it, so this does not wait for a switch.
        for (owner in owners) {
            after(owner, "attach") { host ->
                cards.remove(host)?.detach()
                cards[host] = MediaCard(host, owner.name == ISLAND, covers, lines, main, settings).also { it.attach() }
            }
            ReflectHelper.findMethodByNameOrR8(owner, "detach", 0)?.let { method ->
                ReflectHelper.hookBefore(module, "${id}_${owner.simpleName}_detach", method) { chain -> cards.remove(chain.thisObject)?.detach() }
                    ?.let(handles::add)
            }
        }
        config.whenSystemNeeds({ it.notifCc.changesMediaCard }) {
            for (owner in owners) {
                after(owner, "bindMediaData") { cards[it]?.refresh() }
                after(owner, "updateForegroundColors") { cards[it]?.recolour() }
                after(owner, "setSeamless") { cards[it]?.refreshOutput() }
            }
            owners.firstOrNull { it.name == NOTIFICATION }?.let { owner -> after(owner, "onFullAodStateChanged") { cards[it]?.refresh() } }
            ReflectHelper.loadClassOrNull(classLoader, LAYOUT, module)?.let { owner ->
                after(owner, "updateLayout") { cards.values.forEach { it.refresh() } }
            }
            ReflectHelper.loadClassOrNull(classLoader, ISLAND_LAYOUT, module)?.let { owner ->
                // Without its own there would only be the one of every view.
                ReflectHelper.findMethodByNameOrR8(owner, "onAttachedToWindow", 0)?.takeIf { it.declaringClass == owner }?.let { method ->
                    ReflectHelper.hookAfter(module, "${id}_island_layout", method) { _, _ -> cards.values.forEach { it.refreshOutput() } }
                        ?.let(handles::add)
                }
            }
            ReflectHelper.loadClassOrNull(classLoader, BAR, module)?.let { bar ->
                ReflectHelper.findMethodExactOrR8(bar, "onDraw", Canvas::class.java)?.let { method ->
                    ReflectHelper.hookSafe(module, "${id}_progress", method) { chain ->
                        val view = chain.thisObject as? ProgressBar
                        val line = if (lines.isEmpty()) null else lines[view]
                        if (view == null || line == null) return@hookSafe chain.proceed()
                        line.draw(view, chain.getArg(0) as Canvas)
                        null
                    }?.let(handles::add)
                }
            }
        }
        config.observe({ it.notifCc.run { Triple(mediaCover, mediaProgress, mediaHideOutput) } }) {
            main.post { cards.values.forEach { it.refresh() } }
        }
        return handles
    }

    private companion object {
        const val PACKAGE = "com.android.systemui.statusbar.notification"
        const val NOTIFICATION = "$PACKAGE.mediacontrol.MiuiMediaViewControllerImpl"
        const val ISLAND = "$PACKAGE.mediaisland.MiuiIslandMediaViewBinderImpl"
        const val LAYOUT = "$PACKAGE.mediacontrol.MiuiMediaNotificationControllerImpl"
        const val ISLAND_LAYOUT = "$PACKAGE.mediaisland.PlayerIslandConstraintLayout"
        const val BAR = "miuix.miuixbasewidget.widget.HyperProgressSeekBar"
    }
}
