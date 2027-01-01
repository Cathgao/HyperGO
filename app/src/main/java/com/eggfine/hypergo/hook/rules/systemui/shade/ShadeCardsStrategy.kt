package com.eggfine.hypergo.hook.rules.systemui.shade

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Outline
import android.graphics.PathMeasure
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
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
 *   with blur and with glass. Other effects paint the cards on the lock screen, those that drop in from above, and the ones
 *   with a design of their own, like music. They keep their look. Without blur the lock screen has no effect of its own.
 * - `NotificationStackScrollLayout.initView` reads the sizes, and again after each change of the configuration.
 *
 * Every part is hooked for itself. A part that does not find its place leaves the look of HyperOS. Painted over is only what
 * HyperOS has just painted, so it takes its own look back by painting once more.
 */
class ShadeCardsStrategy : HookStrategy {
    override val id: String = "shade_cards"
    override val targetPackage: String = "com.android.systemui"

    private val main = Handler(Looper.getMainLooper())
    private lateinit var module: XposedModule
    private lateinit var config: HookConfigStore
    private lateinit var classLoader: ClassLoader

    /** What lies behind the cards whose corners [paint] has changed from those of glass to those of blur. */
    private val blurred = weakSet()

    /** The cards that drop in from above. HyperOS draws some of them with its own corners, so they keep those altogether. */
    private val headsUp = weakSet()
    private val askedButtons = weakSet()
    private var button = WeakReference<Any>(null)

    private val blur by lazy { ReflectHelper.loadClassOrNull(classLoader, "com.miui.systemui.util.MiBlurCompat", module) }
    private val glass by lazy { ReflectHelper.loadClassOrNull(classLoader, "com.miui.systemui.util.MiGlassCompat", module) }
    private val screens by lazy { ReflectHelper.loadClassOrNull(classLoader, "com.miui.utils.configs.MiuiConfigs", module) }
    private val effects by lazy { ReflectHelper.loadClassOrNull(classLoader, "$EFFECTS.NotificationViewEffectHelper", module) }
    private val rows by lazy { ReflectHelper.loadClassOrNull(classLoader, "$ROW.ExpandableNotificationRow", module) }
    private val expandables by lazy { ReflectHelper.loadClassOrNull(classLoader, EXPANDABLE, module) }
    private val lists by lazy { ReflectHelper.loadClassOrNull(classLoader, "$STACK.NotificationStackScrollLayout", module) }
    private val groups by lazy { ReflectHelper.loadClassOrNull(classLoader, "$STACK.NotificationChildrenContainer", module) }
    private val held by lazy { ReflectHelper.loadClassOrNull(classLoader, "$NOTIFICATION.modal.ModalWindowView", module) }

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
            // The switch may have come on later than the cards were made.
            main.post(::refresh)
        }
        config.observe({ it.notifCc.shadeCards }) { main.post(::sync) }
        return handles
    }

    private fun wanted() = config.moduleEnabled && config.system.notifCc.shadeCards

    private fun sync() {
        if (isOn == wanted()) return
        isOn = wanted()
        refresh()
    }

    /** Brings what is there already in line with the switch. No hook catches here what goes wrong. */
    private fun refresh() {
        runCatching {
            val cache = ReflectHelper.loadClassOrNull(classLoader, UTIL)?.let { ReflectHelper.getStaticFieldValue<Any>(it, "sRoundRectCache") }
            ReflectHelper.setFieldValue(cache, "mInitialized", false)
        }
        runCatching { for (window in WindowInspector.getGlobalWindowViews()) search(window) }
        runCatching {
            askedButtons.clear()
            ReflectHelper.invokeMethod(button.get(), "updateLayout")
            ReflectHelper.invokeMethod(button.get(), "updateOrientation")
        }
    }

    private fun search(view: View) {
        if (lists?.isInstance(view) == true) {
            runCatching { measure(view) }
            change(view)
        } else if (held?.isInstance(view) == true) {
            runCatching { resizeSide(view, "mSidePaddings", view.resources) }
            view.requestApplyInsets()
            change(view)
        } else if (view is ViewGroup) for (i in 0 until view.childCount) search(view.getChildAt(i))
    }

    private fun change(view: View) {
        runCatching {
            if (expandables?.isInstance(view) == true) round(view)
            if (rows?.isInstance(view) == true) paintAgain(view)
            if (groups?.isInstance(view) == true) resizeGap(view, "mDividerHeight", view.resources)
            view.invalidateOutline()
        }
        if (view is ViewGroup) for (i in 0 until view.childCount) change(view.getChildAt(i))
    }

    private fun weakSet(): MutableSet<View> = Collections.newSetFromMap(WeakHashMap())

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
            follow(handles, effect.simpleName, painter(effect)) { _, chain ->
                val card = chain.getArg(0) as? View ?: return@follow
                val context = chain.getArg(1) as? Context ?: return@follow
                val isBlurred = "Normal" !in name
                dropsIn(card, false)
                if (isOn && ShadeCards.isPainted(isBlurred, isLocked(card), isFocus(card))) paint(card, context, isBlurred) else giveBack(card)
            }
        }
        for (name in listOf(
            "$EFFECTS.NotificationRowBlurOnKeyguardEffect", "$EFFECTS.NotificationRowGlassOnKeyguardEffect",
            "$EFFECTS.NotificationRowGlassOnKeyguardLightWallPaperEffect", "$EFFECTS.NotificationRowGlassFullAodEffect",
            "$EFFECTS.HeadsUpNotificationNormalEffect", "$EFFECTS.HeadsUpNotificationNormalTransparentEffect",
            "$EFFECTS.HeadsUpNotificationBlurEffect", "$EFFECTS.HeadsUpNotificationGlassEffect", "$EFFECTS.HeadsUpNotificationGlassDarkEffect",
            "$EFFECTS.FocusNotificationNormalEffect", "$EFFECTS.FocusNotificationNormalCustomBgEffect",
            "$EFFECTS.FocusNotificationBlurEffect", "$EFFECTS.FocusNotificationBlurOnKeyguardEffect",
            "$EFFECTS.FocusNotificationGlassEffect", "$EFFECTS.FocusNotificationGlassCustomBgEffect",
            "$EFFECTS.FocusNotificationGlassOnKeyguardEffect", "$EFFECTS.FocusNotificationGlassOnKeyguardLightWallPaperEffect",
            "$EFFECTS.FocusNotificationGlassFullAodEffect"
        )) {
            val effect = ReflectHelper.loadClassOrNull(classLoader, name, module) ?: continue
            follow(handles, effect.simpleName, painter(effect)) { _, chain ->
                val card = chain.getArg(0) as? View ?: return@follow
                dropsIn(card, "HeadsUp" in name)
                giveBack(card)
            }
        }
        // On the way to the always-on display HyperOS brings the glass back by itself, without any of these effects.
        ReflectHelper.loadClassOrNull(classLoader, "$ROW.ExpandableNotificationRowInjector\$MiuiRowFullAodListener", module)?.let { listener ->
            ReflectHelper.findMethodByNameOrR8(listener, "updateFullAodAnimState", 14)?.let { method ->
                ReflectHelper.hookBefore(module, "${id}_always_on", method) { chain ->
                    if (blurred.isNotEmpty()) ReflectHelper.getFieldValue<View>(ReflectHelper.getFieldValue<Any>(chain.thisObject, "this\$0"), "view")?.let(::giveBack)
                }?.let(handles::add)
            }
        }
        // Without blur the effect stays the same when the lock screen comes and goes.
        val row = rows ?: return
        ReflectHelper.findMethodExactOrR8(row, "setOnKeyguard", Boolean::class.javaPrimitiveType!!)?.let { method ->
            ReflectHelper.hookSafe(module, "${id}_locked", method) { chain ->
                val card = chain.thisObject as? View
                val wasLocked = isLocked(card)
                chain.proceed().also { if (isOn && card != null && isLocked(card) != wasLocked) paintAgain(card, isPlainOnly = true) }
            }?.let(handles::add)
        }
    }

    private fun painter(effect: Class<*>) = ReflectHelper.findMethodExactOrR8(effect, "apply", Any::class.java, Context::class.java)

    private fun isLocked(card: View?) = ReflectHelper.getFieldValue<Boolean>(card, "mOnKeyguard") == true

    private fun isFocus(card: View) =
        ReflectHelper.getFieldValue<Boolean>(ReflectHelper.getFieldValue<Any>(ReflectHelper.invokeMethod(card, "getEntry"), "mSbn"), "mIsFocusNotification") == true

    private fun groundOf(card: View) = ReflectHelper.invokeMethod(ReflectHelper.invokeMethod(card, "getInjector"), "getBackgroundNormal") as? View

    /** Lets HyperOS paint [card] once more, and [paint] after it, unless the card has one of the looks that stay. */
    private fun paintAgain(card: View, isPlainOnly: Boolean = false) {
        if (card in headsUp || ReflectHelper.invokeMethod(card, "isHeadsUpState") == true) return
        if (isFocus(card)) return
        val state = ReflectHelper.getFieldValue<Any>(ReflectHelper.invokeMethod(card, "getInjector"), "notificationMaterialStateInteractor") ?: return
        val material = ReflectHelper.getFieldValue<Enum<*>>(state, "materialType") ?: return
        val isBlurred = material.ordinal != 0
        if (isBlurred && (isPlainOnly || isLocked(card))) return
        val all = effects ?: return
        val kind = ReflectHelper.getStaticFieldValue<Map<*, *>>(all, "mapMaterialTypeToNotifEffectType")?.get(material) ?: return
        val effect = ReflectHelper.getStaticFieldValue<Map<*, *>>(all, "notificationRowEffectsMap")?.get(kind) ?: return
        val style = ReflectHelper.readStateFlowValue(ReflectHelper.getFieldValue<Any>(state, "notifStyle")) ?: return
        val context = ReflectHelper.invokeMethod(state, "getFixUiModeContext", style, false) as? Context ?: return
        painter(effect.javaClass)?.invoke(effect, card, context)
    }

    private fun paint(card: View, context: Context, isBlurred: Boolean) {
        val ground = groundOf(card) ?: return
        // HyperOS may ask for the night on a dark wallpaper, and its text goes by this context too.
        val isDark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val colour = ShadeCards.ground(isDark, isBlurred)
        if (isBlurred) {
            val blur = blur ?: return
            val glass = glass ?: return
            // Each material has corners of its own, which HyperOS sets when it finds another one than it remembers. It has to
            // remember the one of now, or else it would do that later.
            ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(ground, "mNotificationBackgroundViewInjector"), "ensureOutlineProvider")
            blurred += ground
            ReflectHelper.invokeStaticMethod(glass, "setMiViewMaterialTypeCompat", 0, ground)
            ReflectHelper.invokeStaticMethod(blur, "setGlassOutlineEnable", ground, false)
            ReflectHelper.invokeStaticMethod(blur, "setBlurOutlineEnable", ground, true)
            ReflectHelper.invokeStaticMethod(blur, "setMiBackgroundBlendColors", ground, intArrayOf(colour, PLAIN), 1f)
            ground.invalidateOutline()
            return
        }
        ReflectHelper.findMethodExactOrR8(ground.javaClass, "setCustomBackground", Drawable::class.java)?.invoke(ground, GradientDrawable().apply {
            setColor(colour)
            cornerRadius = context.resources.px(ShadeCards.CORNER).toFloat()
        })
    }

    /** HyperOS has painted [card] in another way. What it remembers would keep it from setting its own corners again. */
    private fun giveBack(card: View) {
        val ground = groundOf(card) ?: return
        if (!blurred.remove(ground)) return
        val injector = ReflectHelper.getFieldValue<Any>(ground, "mNotificationBackgroundViewInjector") ?: return
        ReflectHelper.setFieldValue(injector, "lastMaterialType", null)
        ReflectHelper.invokeMethod(injector, "ensureOutlineProvider")
        ground.invalidateOutline()
    }

    // endregion

    // region Corners

    private fun installCorners(handles: MutableList<XposedInterface.HookHandle>) {
        ReflectHelper.loadClassOrNull(classLoader, "$UTIL\$RoundRectDimensCache", module)?.let { cache ->
            follow(handles, "outline", ReflectHelper.findMethodExactOrR8(cache, "ensureRoundRectDimens", Resources::class.java)) { it, chain ->
                val resources = chain.getArg(0) as? Resources ?: return@follow
                if (isOn) ReflectHelper.setFieldValue(it, "mNotificationItemBgRadius", resources.px(ShadeCards.CORNER).toFloat())
            }
            for (name in listOf("$ROW.NotificationBackgroundViewInjectorImpl\$outlineProvider\$1", "$UTIL\$1", "$UTIL\$2")) {
                val caller = ReflectHelper.loadClassOrNull(classLoader, name) ?: continue
                for (method in ReflectHelper.findAllMethodsByNameOrR8(caller, "getOutline")) {
                    // What is hooked above is short enough to be a part of its callers in the compiled code.
                    runCatching { module.deoptimize(method) }
                    follow(handles, "outline_${name.substringAfterLast('.')}", method) { _, chain ->
                        keepHeadsUp(chain.getArg(0) as? View ?: return@follow, chain.getArg(1) as? Outline ?: return@follow)
                    }
                }
            }
        }
        val view = expandables ?: return
        // Cards are made on other threads too, where the one that is made cannot have dropped in yet.
        for (made in ReflectHelper.findConstructors(view)) follow(handles, "card_made", made) { it, _ ->
            if (isOn && it is View) ReflectHelper.setFieldValue(it, "mBgRadius", it.resources.px(ShadeCards.CORNER).toFloat())
        }
        follow(handles, "card_changed", ReflectHelper.findMethodExactOrR8(view, "onConfigurationChanged", Configuration::class.java)) { it, _ -> if (isOn && it is View) round(it) }
    }

    private fun round(card: View) {
        val native = card.resources.native("notification_item_bg_radius")
        if (native <= 0) return
        ReflectHelper.setFieldValue(card, "mBgRadius", ShadeCards.corner(native, card.resources.px(ShadeCards.CORNER), isOn, card in headsUp).toFloat())
    }

    private fun dropsIn(card: View, doesNow: Boolean) {
        if (!(if (doesNow) headsUp.add(card) else headsUp.remove(card))) return
        round(card)
        card.invalidateOutline()
        groundOf(card)?.invalidateOutline()
    }

    /** All views share one radius, so the outline of a card that drops in has to be drawn again. */
    private fun keepHeadsUp(view: View, outline: Outline) {
        if (!isOn || headsUp.isEmpty() || outline.radius != view.resources.px(ShadeCards.CORNER).toFloat()) return
        // The view is the card, or what lies behind it.
        if (view !in headsUp && (view.parent as? View)?.let { it in headsUp } != true) return
        val native = view.resources.native("notification_item_bg_radius")
        val bounds = Rect()
        if (native > 0 && outline.getRect(bounds)) outline.setRoundRect(bounds, native.toFloat())
    }

    // endregion

    // region Margins and gaps

    private fun installSizes(handles: MutableList<XposedInterface.HookHandle>) {
        lists?.let { stack ->
            follow(handles, "sizes", ReflectHelper.findMethodByNameOrR8(stack, "initView", 3)) { it, _ -> if (isOn && it is View) resize(it) }
        }
        // These two read the gap for themselves.
        ReflectHelper.loadClassOrNull(classLoader, "com.android.systemui.statusbar.NotificationShelf", module)?.let { shelf ->
            follow(handles, "shelf", ReflectHelper.findMethodByNameOrR8(shelf, "updateResources", 0)) { it, _ -> if (isOn && it is View) resizeGap(it, "mPaddingBetweenElements", it.resources) }
        }
        ReflectHelper.loadClassOrNull(classLoader, "$STACK.NotificationStackSizeCalculator", module)?.let { calculator ->
            follow(handles, "room", ReflectHelper.findMethodByNameOrR8(calculator, "updateResources", 0)) { it, _ ->
                val resources = ReflectHelper.getFieldValue<Resources>(it, "resources")
                if (isOn && resources != null) ReflectHelper.getFieldValue<Any>(it, "dividerHeight\$delegate")?.let { gap ->
                    ReflectHelper.setFieldValue(gap, "value", resources.px(ShadeCards.GAP).toFloat())
                }
            }
        }
        // The notifications of a group that is open.
        groups?.let { group ->
            follow(handles, "group", ReflectHelper.findMethodByNameOrR8(group, "initDimens", 0)) { it, _ -> if (isOn && it is View) resizeGap(it, "mDividerHeight", it.resources) }
        }
        // Its title goes under the first of them, for which HyperOS reads the gap once more.
        ReflectHelper.loadClassOrNull(classLoader, "com.miui.systemui.notification.domain.interactor.NotificationStackingInteractor", module)?.let { stacking ->
            ReflectHelper.findMethodByNameOrR8(stacking, "handleHeader", 4)?.let { method ->
                ReflectHelper.hookSafe(module, "${id}_group_title", method) { chain ->
                    val resources = ReflectHelper.currentApplication()?.resources
                    val gap = chain.getArg(3) as? Float
                    if (!isOn || resources == null || gap == null || gap.roundToInt() != resources.native("notification_divider_height")) return@hookSafe chain.proceed()
                    chain.proceed(arrayOf(chain.getArg(0), chain.getArg(1), chain.getArg(2), resources.px(ShadeCards.GAP).toFloat()))
                }?.let(handles::add)
            }
        }
        // A card that is held goes to a window of its own, where it must not change its width.
        held?.let { window ->
            follow(handles, "held", ReflectHelper.findMethodByNameOrR8(window, "updateResource", 0)) { it, _ -> if (isOn && it is View) resizeSide(it, "mSidePaddings", it.resources) }
        }
    }

    private fun resize(list: View) {
        val resources = list.resources
        for (name in listOf("mMinimumPaddings", "mSidePaddings")) resizeSide(list, name, resources)
        resizeGap(list, "mPaddingBetweenElements", resources)
        val gap = ReflectHelper.getFieldValue<Int>(list, "mPaddingBetweenElements") ?: return
        ReflectHelper.setFieldValue(ReflectHelper.getFieldValue<Any>(list, "mStackScrollAlgorithm"), "mPaddingBetweenElements", gap.toFloat())
    }

    private fun resizeSide(owner: Any, field: String, resources: Resources) =
        resize(owner, field, resources.native("notification_side_paddings"), resources.px(ShadeCards.SIDE))

    private fun resizeGap(owner: Any, field: String, resources: Resources) =
        resize(owner, field, resources.native("notification_divider_height"), resources.px(ShadeCards.GAP))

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
            // The switch came on later than the button was made.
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
