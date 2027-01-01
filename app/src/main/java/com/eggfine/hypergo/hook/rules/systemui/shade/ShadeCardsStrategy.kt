package com.eggfine.hypergo.hook.rules.systemui.shade

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.PathMeasure
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.rules.systemui.HostIds
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.lang.reflect.Executable
import java.lang.reflect.Method
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.roundToInt

/**
 * The notifications look like those of Flyme: their corners, margins, gaps and ground, and the button that clears all.
 *
 * Verified against HyperOS 4.0.6 and 4.0.10, whose classes are the same here:
 * - `NotificationRow*Effect` and `NotificationDismissView*Effect` paint a card and the button, for a system without blur,
 *   with blur and with glass. Whatever is not hooked here keeps its look: cards on the lock screen, those that drop in from
 *   above, and the ones with a design of their own, like music.
 * - `NotificationStackScrollLayout.initView` reads the sizes, and again after each change of the configuration.
 *
 * Every part is hooked for itself. A part that does not find its place leaves the look of HyperOS. Painted over is only what
 * HyperOS has just painted, so it takes its own look back by painting once more.
 */
class ShadeCardsStrategy : HookStrategy {
    override val id: String = "shade_cards"
    override val targetPackage: String = "com.android.systemui"

    private class Painted(val effect: Any, val apply: Method, val context: Context)

    private val main = Handler(Looper.getMainLooper())
    private lateinit var module: XposedModule
    private lateinit var config: HookConfigStore
    private lateinit var classLoader: ClassLoader

    private val cards: MutableMap<Any, Painted> = WeakHashMap()
    private val askedButtons: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())
    private var button = WeakReference<Any>(null)
    private var list = WeakReference<View>(null)

    private val blur by lazy { ReflectHelper.loadClassOrNull(classLoader, "com.miui.systemui.util.MiBlurCompat", module) }
    private val glass by lazy { ReflectHelper.loadClassOrNull(classLoader, "com.miui.systemui.util.MiGlassCompat", module) }
    private val screens by lazy { ReflectHelper.loadClassOrNull(classLoader, "com.miui.utils.configs.MiuiConfigs", module) }

    @Volatile
    private var isOn = false

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        this.module = module
        this.classLoader = classLoader
        this.config = config
        val handles = mutableListOf<XposedInterface.HookHandle>()
        config.whenSystemNeeds({ it.notifCc.shadeCards }) {
            isOn = wanted()
            installCards(handles)
            installCorners(handles)
            installSizes(handles)
            installButton(handles)
        }
        config.observe({ it.notifCc.shadeCards }) { main.post(::sync) }
        return handles
    }

    private fun wanted() = config.moduleEnabled && config.system.notifCc.shadeCards

    private fun sync() {
        if (isOn == wanted()) return
        isOn = wanted()
        // No hook catches here what goes wrong.
        for ((card, painted) in cards.toList()) runCatching { painted.apply.invoke(painted.effect, card, painted.context) }
        runCatching { list.get()?.let(::measure) }
        runCatching {
            askedButtons.clear()
            ReflectHelper.invokeMethod(button.get(), "updateLayout")
            ReflectHelper.invokeMethod(button.get(), "updateOrientation")
        }
    }

    private fun follow(handles: MutableList<XposedInterface.HookHandle>, key: String, method: Executable?, run: (Any, XposedInterface.Chain) -> Unit) {
        ReflectHelper.hookAfter(module, "${id}_$key", method ?: return) { chain, _ -> chain.thisObject?.let { run(it, chain) } }?.let(handles::add)
    }

    private fun Resources.px(dp: Float) = (dp * displayMetrics.density).roundToInt()

    private fun Resources.native(name: String): Int =
        HostIds.dimen(this, SYSTEM_UI, name).let { if (it != 0) getDimensionPixelSize(it) else 0 }

    // region Ground

    private fun installCards(handles: MutableList<XposedInterface.HookHandle>) {
        for (name in listOf("$EFFECTS.NotificationRowNormalEffect", "$EFFECTS.NotificationRowBlurEffect", "$EFFECTS.NotificationRowGlassEffect")) {
            val effect = ReflectHelper.loadClassOrNull(classLoader, name, module) ?: continue
            // The effects for the lock screen call the one for the blur as well, but not by way of the interface.
            val apply = ReflectHelper.findMethodExactOrR8(effect, "apply", Any::class.java, Context::class.java) ?: continue
            follow(handles, effect.simpleName, apply) { it, chain ->
                val card = chain.getArg(0) ?: return@follow
                val context = chain.getArg(1) as? Context ?: return@follow
                cards[card] = Painted(it, apply, context)
                if (isOn) paint(card, context, isBlurred = "Normal" !in name)
            }
        }
    }

    private fun paint(card: Any, context: Context, isBlurred: Boolean) {
        val ground = ReflectHelper.invokeMethod(ReflectHelper.invokeMethod(card, "getInjector"), "getBackgroundNormal") as? View ?: return
        // HyperOS may ask for the night on a dark wallpaper, and its text goes by this context too.
        val isDark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val colour = ShadeCards.ground(isDark, isBlurred)
        if (isBlurred) {
            glass?.let { ReflectHelper.invokeStaticMethod(it, "setMiViewMaterialTypeCompat", 0, ground) }
            blur?.let { ReflectHelper.invokeStaticMethod(it, "setMiBackgroundBlendColors", ground, intArrayOf(colour, PLAIN), 1f) }
            return
        }
        ReflectHelper.findMethodExactOrR8(ground.javaClass, "setCustomBackground", Drawable::class.java)?.invoke(ground, GradientDrawable().apply {
            setColor(colour)
            cornerRadius = context.resources.px(ShadeCards.CORNER).toFloat()
        })
    }

    // endregion

    // region Corners

    private fun installCorners(handles: MutableList<XposedInterface.HookHandle>) {
        ReflectHelper.loadClassOrNull(classLoader, "$UTIL\$RoundRectDimensCache", module)?.let { cache ->
            follow(handles, "outline", ReflectHelper.findMethodExactOrR8(cache, "ensureRoundRectDimens", Resources::class.java)) { it, chain ->
                val resources = chain.getArg(0) as? Resources ?: return@follow
                if (isOn) ReflectHelper.setFieldValue(it, "mNotificationItemBgRadius", resources.px(ShadeCards.CORNER).toFloat())
            }
            // Short enough to be a part of its callers in the compiled code.
            for (name in listOf("$ROW.NotificationBackgroundViewInjectorImpl\$outlineProvider\$1", "$UTIL\$1")) {
                val caller = ReflectHelper.loadClassOrNull(classLoader, name) ?: continue
                for (method in ReflectHelper.findAllMethodsByNameOrR8(caller, "getOutline")) runCatching { module.deoptimize(method) }
            }
        }
        val view = ReflectHelper.loadClassOrNull(classLoader, EXPANDABLE, module) ?: return
        fun round(it: Any) {
            if (isOn && it is View) ReflectHelper.setFieldValue(it, "mBgRadius", it.resources.px(ShadeCards.CORNER).toFloat())
        }
        for (made in ReflectHelper.findConstructors(view)) follow(handles, "card_made", made) { it, _ -> round(it) }
        follow(handles, "card_changed", ReflectHelper.findMethodExactOrR8(view, "onConfigurationChanged", Configuration::class.java)) { it, _ -> round(it) }
    }

    /** What was there before the switch was touched. */
    private fun roundAgain(list: View) {
        ReflectHelper.loadClassOrNull(classLoader, UTIL)?.let {
            ReflectHelper.setFieldValue(ReflectHelper.getStaticFieldValue<Any>(it, "sRoundRectCache"), "mInitialized", false)
        }
        val type = ReflectHelper.loadClassOrNull(classLoader, EXPANDABLE) ?: return
        val radius = if (isOn) list.resources.px(ShadeCards.CORNER) else list.resources.native("notification_item_bg_radius")
        fun visit(view: View) {
            if (type.isInstance(view)) ReflectHelper.setFieldValue(view, "mBgRadius", radius.toFloat())
            view.invalidateOutline()
            if (view is ViewGroup) for (i in 0 until view.childCount) visit(view.getChildAt(i))
        }
        if (radius > 0) visit(list)
    }

    // endregion

    // region Margins and gaps

    private fun installSizes(handles: MutableList<XposedInterface.HookHandle>) {
        ReflectHelper.loadClassOrNull(classLoader, "$STACK.NotificationStackScrollLayout", module)?.let { stack ->
            follow(handles, "sizes", ReflectHelper.findMethodByNameOrR8(stack, "initView", 3)) { it, _ ->
                list = WeakReference(it as? View)
                if (isOn) resize(it as View)
            }
        }
        // These two read the gap for themselves.
        ReflectHelper.loadClassOrNull(classLoader, "com.android.systemui.statusbar.NotificationShelf", module)?.let { shelf ->
            follow(handles, "shelf", ReflectHelper.findMethodByNameOrR8(shelf, "updateResources", 0)) { it, _ -> if (isOn && it is View) resizeGap(it, it.resources) }
        }
        ReflectHelper.loadClassOrNull(classLoader, "$STACK.NotificationStackSizeCalculator", module)?.let { calculator ->
            follow(handles, "room", ReflectHelper.findMethodByNameOrR8(calculator, "updateResources", 0)) { it, _ ->
                val resources = ReflectHelper.getFieldValue<Resources>(it, "resources")
                if (isOn && resources != null) ReflectHelper.getFieldValue<Any>(it, "dividerHeight\$delegate")?.let { gap ->
                    ReflectHelper.setFieldValue(gap, "value", resources.px(ShadeCards.GAP).toFloat())
                }
            }
        }
        // A card that is held goes to a window of its own, where it must not change its width.
        ReflectHelper.loadClassOrNull(classLoader, "$NOTIFICATION.modal.ModalWindowView", module)?.let { modal ->
            follow(handles, "held", ReflectHelper.findMethodByNameOrR8(modal, "updateResource", 0)) { it, _ -> if (isOn && it is View) resizeSide(it, "mSidePaddings", it.resources) }
        }
    }

    private fun resize(list: View) {
        val resources = list.resources
        for (name in listOf("mMinimumPaddings", "mSidePaddings")) resizeSide(list, name, resources)
        resizeGap(list, resources)
        val gap = ReflectHelper.getFieldValue<Int>(list, "mPaddingBetweenElements") ?: return
        ReflectHelper.setFieldValue(ReflectHelper.getFieldValue<Any>(list, "mStackScrollAlgorithm"), "mPaddingBetweenElements", gap.toFloat())
    }

    private fun resizeSide(owner: Any, field: String, resources: Resources) =
        resize(owner, field, resources.native("notification_side_paddings"), resources.px(ShadeCards.SIDE))

    private fun resizeGap(owner: Any, resources: Resources) =
        resize(owner, "mPaddingBetweenElements", resources.native("notification_divider_height"), resources.px(ShadeCards.GAP))

    private fun resize(owner: Any, field: String, native: Int, flyme: Int) {
        val now = ReflectHelper.getFieldValue<Int>(owner, field) ?: return
        if (native <= 0) return
        val next = ShadeCards.size(now, native, flyme, isOn)
        if (next != now) ReflectHelper.setFieldValue(owner, field, next)
    }

    private fun measure(list: View) {
        resize(list)
        for (name in listOf("mShelf", "mNotificationStackSizeCalculator")) {
            ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(list, name), "updateResources")
        }
        roundAgain(list)
        list.requestLayout()
    }

    // endregion

    // region Button

    private fun installButton(handles: MutableList<XposedInterface.HookHandle>) {
        for (name in listOf(
            "$EFFECTS.NotificationDismissViewNormalEffect", "$EFFECTS.NotificationDismissViewBlurEffect", "$EFFECTS.NotificationDismissViewGlassEffect"
        )) {
            val effect = ReflectHelper.loadClassOrNull(classLoader, name, module) ?: continue
            follow(handles, effect.simpleName, ReflectHelper.findMethodExactOrR8(effect, "apply", Any::class.java, Context::class.java)) { it, chain ->
                val view = chain.getArg(0) as? View ?: return@follow
                askedButtons += view
                if (isOn) paint(it, view)
            }
        }
        val controller = ReflectHelper.loadClassOrNull(classLoader, "com.android.systemui.shade.NotificationDismissViewController", module) ?: return
        follow(handles, "button_place", ReflectHelper.findMethodByNameOrR8(controller, "updateOrientation", 0)) { owner, _ ->
            button = WeakReference(owner)
            val view = ReflectHelper.getFieldValue<View>(owner, "dismissView") ?: return@follow
            if (!isOn) return@follow
            // The switch came on later than the button and the list were made.
            if (list.get() == null) ReflectHelper.getFieldValue<View>(owner, "nssl")?.let {
                list = WeakReference(it)
                measure(it)
            }
            if (askedButtons.add(view)) ReflectHelper.invokeMethod(owner, "updateLayout")
            // On its side the button stands beside the list in both systems.
            if (!isUpright(view)) return@follow
            val params = view.layoutParams as? ViewGroup.MarginLayoutParams ?: return@follow
            params.bottomMargin = view.resources.px(ShadeCards.CLEAR_BELOW)
            view.layoutParams = params
        }
        val stack = ReflectHelper.loadClassOrNull(classLoader, "$STACK.NotificationStackScrollLayoutControllerInjectorImpl", module) ?: return
        ReflectHelper.findMethodByNameOrR8(stack, "getAdditionalInsetBottom", 0)?.let { method ->
            ReflectHelper.hookSafe(module, "${id}_inset", method) { chain ->
                val native = chain.proceed()
                val view = if (isOn) ReflectHelper.getFieldValue<View>(button.get(), "dismissView") else null
                if (view == null || native !is Int || !isUpright(view)) return@hookSafe native
                ShadeCards.inset(native, (view.layoutParams as? ViewGroup.MarginLayoutParams)?.bottomMargin ?: 0, view.height)
            }?.let(handles::add)
        }
    }

    private fun isUpright(view: View) = view.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT &&
        screens?.let { ReflectHelper.invokeStaticMethod(it, "isTinyScreen", view.context, true) } != true

    private fun paint(effect: Any, view: View) {
        val resources = view.resources
        val side = resources.px(ShadeCards.CLEAR)
        val rim = resources.px(ShadeCards.CLEAR_RIM).toFloat()
        val bounds = ReflectHelper.getFieldValue<Rect>(view, "mViewRect") ?: return
        val tick = ReflectHelper.getFieldValue<PathMeasure>(view, "mTickPathMeasure") ?: return
        if (!ReflectHelper.setFieldValue(view, "mNormalDrawable", ClearGlyph(side, rim))) return
        // Takes the material and the shadow away.
        ReflectHelper.invokeMethod(effect, "clear", view)
        ReflectHelper.setFieldValue(view, "mBackDrawable", null)
        view.background = null
        // By night HyperOS has a white one, which could not be seen on the disc.
        ReflectHelper.invokeMethod(view, "setTickColor", TICK)
        if (ReflectHelper.setFieldValue(view, "mDiameter", side)) {
            bounds.set(0, 0, side, side)
            tick.setPath(ShadeCards.tick(side.toFloat(), rim), false)
            ReflectHelper.setFieldValue(view, "mTickPathLength", tick.length)
            view.requestLayout()
        }
        view.invalidate()
    }

    // endregion

    private companion object {
        const val SYSTEM_UI = "com.android.systemui"
        const val NOTIFICATION = "com.android.systemui.statusbar.notification"
        const val EFFECTS = "$NOTIFICATION.style.vieweffect"
        const val STACK = "$NOTIFICATION.stack"
        const val ROW = "$NOTIFICATION.row"
        const val EXPANDABLE = "$ROW.ExpandableView"
        const val UTIL = "$NOTIFICATION.utils.NotificationUtil"

        /** `blur_mode_pure`: the colour lies over the blur as it is. */
        const val PLAIN = 3

        const val TICK = 0xB3000000.toInt()
    }
}
