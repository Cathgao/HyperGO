package com.eggfine.hypergo.hook.rules.gesture

import android.app.TaskInfo
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Insets
import android.graphics.Paint
import android.graphics.Point
import android.graphics.PointF
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.SurfaceControlViewHost
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.KeyTrigger
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.dpToPx
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Array as ReflectArray
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Gesture indicator pill, navigation bar, edge-back zone/haptics, freeform bottom bar,
 * and recent-tasks privacy filter for HyperOS 4 (`com.android.systemui`).
 *
 * Verified against HyperOS 4.0.6.0.XBLCNXM (`com.android.systemui.apk`, Android 17 / SDK 37):
 * - `NavigationHandle`: `onDraw(Canvas)`, `computePillGeometry(boolean)`, `setDarkIntensity(float)`,
 *   `setAlpha(float)`, `animateLongPress(boolean, boolean, long)`, fields `mLastPillRect`,
 *   `mLastPillRadius`, `mPaint`, `mDarkIntensity`, `mLightColor`, `mDarkColor`
 * - `HomeHandleVisibilityController`: `setViewAlphaImmediate(float)`, `reEvaluate()`, static `instance`
 * - `NavigationBar`: `getBarLayoutParamsForRotation(int)`, `updateViewLayout(int)` (`InsetsFrameProvider`)
 * - `SurfaceControlViewHost.setView(...)` & `WindowManagerImpl.addView(...)`: freeform bottom bar hide
 * - `EdgeBackGestureHandler`: `updateCurrentUserResources()`, `updateBackAnimationThresholds()`,
 *   fields `mEdgeWidthLeft`, `mEdgeWidthRight`, `mMLEnableWidth`, `mBackSwipeLinearThreshold`,
 *   `mNonLinearFactor`, `mBackAnimation`, `mDisplaySize`, `mDownPoint`
 * - `EdgePanelParams`: `update(Resources)` (`staticTriggerThreshold`, `swipeProgressThreshold`)
 * - `BackPanelController`: `onMotionEvent(MotionEvent)`, `updateArrowState(GestureState, boolean)`,
 *   `setDisplaySize(Point)`, `updateConfiguration$3()`
 * - `RecentTasksController` & `RecentTasksController$IRecentTasksImpl`: `getRecentTasks(int, int, int)`
 */
class GestureAndNavHookStrategy(
    private val perform: PerformAction
) : HookStrategy {
    override val id: String = "systemui_gesture_and_nav"
    override val targetPackage: String = "com.android.systemui"
    override val helpers: List<Class<*>> get() = listOf(BarShortcuts::class.java)

    private val navHandles: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())
    private val navBars: MutableSet<Any> = Collections.newSetFromMap(WeakHashMap())
    private val edgeBackHandlers: MutableSet<Any> = Collections.newSetFromMap(WeakHashMap())
    private val backPanelControllers: MutableSet<Any> = Collections.newSetFromMap(WeakHashMap())
    private val rejectedBackControllers: MutableSet<Any> = Collections.newSetFromMap(WeakHashMap())
    private val freeformBottomBarViews: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    @Volatile
    private var cachedHiddenRaw: String = ""

    @Volatile
    private var cachedHiddenPackages: Set<String> = emptySet()

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        val homeHandleVisCtrlCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.navigationbar.HomeHandleVisibilityController"
        )

        val mBack = MBackController(module, config, perform)
        val shortcuts = BarShortcuts(module, config, perform)
        shortcuts.install(classLoader)
        mBack.install(classLoader, handles)
        installNavigationHandleHooks(module, classLoader, config, handles, mBack)
        installHomeHandleVisibilityHooks(module, homeHandleVisCtrlCls, config, handles)
        installCustomNavBarHeightHooks(module, classLoader, config, handles)
        installFreeformBottomBarHooks(module, classLoader, config, handles)
        installEdgeBackAndPredictiveHooks(module, classLoader, config, handles)
        installHiddenRecentsHooks(module, classLoader, config, handles)

        fun refresh() {
            mainHandler.post {
                mBack.sync()
                shortcuts.sync()
                applyLiveGestureNavChanges(homeHandleVisCtrlCls, config)
            }
        }
        config.observe({ Triple(it.gestureNav, it.oneHanded, it.flyme) }) { refresh() }

        return handles
    }

    private fun installNavigationHandleHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>,
        mBack: MBackController
    ) {
        val cls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.navigationbar.gestural.NavigationHandle",
            module
        ) ?: return

        ReflectHelper.findMethodExactOrR8(cls, "onDetachedFromWindow")?.takeIf { it.declaringClass == cls }?.let { m ->
            ReflectHelper.hookAfter(module, "${id}_mback_detach", m) { chain, _ ->
                (chain.thisObject as? View)?.let(mBack::onDetached)
            }?.let { handles.add(it) }
        }
        ReflectHelper.findMethodExactOrR8(cls, "onDraw", Canvas::class.java)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_pill_draw", m) { chain ->
                val nav = config.system.gestureNav
                val view = chain.thisObject as? View
                if (view != null) {
                    synchronized(navHandles) { navHandles.add(view) }
                }
                if (config.moduleEnabled && nav.gestureBarHidden) {
                    return@hookSafe null
                }
                val useCustomColor = nav.customGestureBarColorEnabled
                val useCustomAlpha = nav.customGestureBarSize && nav.gestureBarAlpha < 0.995f
                val isOurs = config.moduleEnabled && (nav.mBackEnabled || useCustomColor || useCustomAlpha)
                val paint = if (isOurs) ReflectHelper.getFieldValue<Paint>(view, "mPaint") else null
                if (view != null && paint != null) {
                    if (nav.mBackEnabled && mBack.draw(view, chain.getArg(0) as Canvas, paint)) return@hookSafe null
                    if (useCustomColor || useCustomAlpha) {
                        val origColor = paint.color
                        if (useCustomColor) {
                            val stockLight = ReflectHelper.getFieldValue<Int>(view, "mLightColor") ?: Color.WHITE
                            val stockDark = ReflectHelper.getFieldValue<Int>(view, "mDarkColor") ?: Color.BLACK
                            val lightColor = parseColorSafe(nav.gestureBarLightColorHex, stockLight)
                            val darkColor = parseColorSafe(nav.gestureBarDarkColorHex, stockDark)
                            val intensity = (ReflectHelper.getFieldValue<Float>(view, "mDarkIntensity") ?: 0f)
                                .coerceIn(0f, 1f)
                            paint.color = blendArgb(lightColor, darkColor, intensity)
                        }
                        if (useCustomAlpha) {
                            paint.alpha = (paint.alpha * nav.gestureBarAlpha.coerceIn(0f, 1f))
                                .roundToInt()
                                .coerceIn(0, 255)
                        }
                        return@hookSafe try {
                            chain.proceed()
                        } finally {
                            paint.color = origColor
                        }
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

        ReflectHelper.findMethodExactOrR8(
            cls,
            "setDarkIntensity",
            Float::class.javaPrimitiveType!!
        )?.let { m ->
            ReflectHelper.hookAfter(module, "${id}_pill_dark_intensity", m) { chain, _ ->
                val view = chain.thisObject as? View ?: return@hookAfter
                synchronized(navHandles) { navHandles.add(view) }
                if (config.moduleEnabled && config.system.gestureNav.customGestureBarColorEnabled) {
                    view.invalidate()
                }
            }?.let { handles.add(it) }
        }

        ReflectHelper.findMethodExactOrR8(
            cls,
            "computePillGeometry",
            Boolean::class.javaPrimitiveType!!
        )?.let { m ->
            ReflectHelper.hookAfter(module, "${id}_pill_geom", m) { chain, _ ->
                val nav = config.system.gestureNav
                if (!config.moduleEnabled || nav.mBackEnabled || !nav.customGestureBarSize || nav.hideGestureBar) return@hookAfter
                val handle = chain.thisObject ?: return@hookAfter
                val rect = ReflectHelper.getFieldValue<RectF>(handle, "mLastPillRect") ?: return@hookAfter
                if (rect.isEmpty) return@hookAfter
                val cx = rect.centerX()
                val cy = rect.centerY()
                val halfW = (rect.width() * 0.5f * nav.gestureBarWidthScale).coerceAtLeast(8f)
                val halfH = (rect.height() * 0.5f * nav.gestureBarHeightScale).coerceAtLeast(1.5f)
                rect.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
                ReflectHelper.setFieldValue(handle, "mLastPillRadius", halfH)
            }?.let { handles.add(it) }
        }

        ReflectHelper.findMethodExactOrR8(
            cls,
            "setAlpha",
            Float::class.javaPrimitiveType!!
        )?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_pill_set_alpha", m) { chain ->
                val view = chain.thisObject as? View
                if (view != null) {
                    synchronized(navHandles) { navHandles.add(view) }
                }
                val isHidden = config.moduleEnabled && config.system.gestureNav.gestureBarHidden
                if (view != null) GestureBars.alphas.set(view, chain.getArg(0) as? Float ?: 1f, isHidden)
                if (isHidden) {
                    chain.proceed(arrayOf(0f))
                } else {
                    if (view != null && config.system.gestureNav.mBackEnabled && (chain.getArg(0) as? Float ?: 1f) <= .1f)
                        mBack.onDetached(view)
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        ReflectHelper.findMethodExactOrR8(
            cls,
            "animateLongPress",
            Boolean::class.javaPrimitiveType!!,
            Boolean::class.javaPrimitiveType!!,
            Long::class.javaPrimitiveType!!
        )?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_pill_long_press", m) { chain ->
                val nav = config.system.gestureNav
                if (config.moduleEnabled && (nav.hideGestureBar || nav.mBackEnabled || nav.shortcut(KeyTrigger.BAR_HOLD).isSet)) {
                    null
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }
    }

    private fun installHomeHandleVisibilityHooks(
        module: XposedModule,
        homeHandleVisCtrlCls: Class<*>?,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        homeHandleVisCtrlCls?.let { cls ->
            ReflectHelper.findMethodExactOrR8(
                cls,
                "setViewAlphaImmediate",
                Float::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_handle_alpha", m) { chain ->
                    if (config.moduleEnabled && config.system.gestureNav.gestureBarHidden) {
                        val result = chain.proceed(arrayOf(0f))
                        // The bars have only been told the 0 from here.
                        val wanted = chain.getArg(0) as? Float ?: 1f
                        synchronized(navHandles) { navHandles.toList() }.forEach { GestureBars.alphas.set(it, wanted, isHidden = true) }
                        result
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }
    }

    private fun installCustomNavBarHeightHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val navBarCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.navigationbar.views.NavigationBar"
        ) ?: return

        ReflectHelper.findMethodExactOrR8(
            navBarCls,
            "getBarLayoutParamsForRotation",
            Int::class.javaPrimitiveType!!
        )?.let { m ->
            ReflectHelper.hookAfter(module, "${id}_navbar_lp_rot", m) { chain, result ->
                val navBar = chain.thisObject ?: return@hookAfter
                synchronized(navBars) { navBars.add(navBar) }
                val lp = result as? WindowManager.LayoutParams ?: return@hookAfter
                if (!config.moduleEnabled) return@hookAfter
                val nav = config.system.gestureNav
                val heightDp = if (nav.mBackEnabled && nav.customNavBarHeightDp == 0 &&
                    ReflectHelper.getFieldValue<Int>(navBar, "mNavBarMode") == 2 && chain.getArg(0) in listOf(0, 2)
                ) MBACK_BAR_DP else nav.customNavBarHeightDp
                if (heightDp !in 8..48) return@hookAfter
                if (lp.gravity != Gravity.BOTTOM || lp.width != ViewGroup.LayoutParams.MATCH_PARENT || lp.height <= 0) {
                    return@hookAfter
                }
                val ctx = ReflectHelper.getFieldValue<Context>(navBar, "mContext") ?: return@hookAfter
                val targetPx = dpToPx(ctx, heightDp.toFloat())
                lp.height = targetPx

                val provided = ReflectHelper.getFieldValue<Array<*>>(lp, "providedInsets")
                if (provided != null) {
                    val navBarInsetType = WindowInsets.Type.navigationBars()
                    val customInsets = Insets.of(0, 0, 0, targetPx)
                    for (provider in provided) {
                        if (provider == null) continue
                        val type = ReflectHelper.invokeMethod(provider, "getType") as? Int ?: continue
                        if (type == navBarInsetType) {
                            ReflectHelper.invokeMethod(provider, "setInsetsSize", customInsets)
                        }
                    }
                }
            }?.let { handles.add(it) }
        }
    }

    private fun installFreeformBottomBarHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val inspectDecorRoot: (View?, CharSequence?) -> Unit = { rootView, windowTitle ->
            if (rootView != null) {
                val titleLower = windowTitle?.toString()?.lowercase().orEmpty()
                if (titleLower.contains("freeform_bottom") ||
                    titleLower.contains("freeformbottom") ||
                    (titleLower.contains("bottom") && (titleLower.contains("caption") || titleLower.contains("mulwin")))
                ) {
                    registerFreeformBottomBarView(rootView, config)
                } else if (titleLower.contains("freeform") ||
                    titleLower.contains("mulwin") ||
                    titleLower.contains("caption") ||
                    titleLower.contains("decor") ||
                    titleLower.isEmpty()
                ) {
                    scanForFreeformBottomBarChildren(rootView, 0, config)
                }
            }
        }

        for ((idx, method) in SurfaceControlViewHost::class.java.declaredMethods
            .filter { it.name == "setView" && it.parameterCount >= 2 }
            .withIndex()
        ) {
            ReflectHelper.hookAfter(module, "${id}_scvh_set_view_$idx", method) { chain, _ ->
                val root = chain.getArg(0) as? View ?: return@hookAfter
                val lp = chain.getArg(1) as? WindowManager.LayoutParams
                inspectDecorRoot(root, lp?.title)
            }?.let { handles.add(it) }
        }

        ReflectHelper.loadClassOrNull(classLoader, "android.view.WindowManagerImpl")?.let { wmCls ->
            ReflectHelper.findMethodExactOrR8(
                wmCls,
                "addView",
                View::class.java,
                ViewGroup.LayoutParams::class.java
            )?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_wm_add_freeform_view", m) { chain, _ ->
                    val root = chain.getArg(0) as? View ?: return@hookAfter
                    val lp = chain.getArg(1) as? WindowManager.LayoutParams
                    val title = lp?.title
                    if (!title.isNullOrEmpty()) {
                        val lower = title.toString().lowercase()
                        if (lower.contains("freeform") || lower.contains("mulwin") || lower.contains("caption")) {
                            inspectDecorRoot(root, title)
                        }
                    }
                }?.let { handles.add(it) }
            }
        }
    }

    private fun scanForFreeformBottomBarChildren(view: View, depth: Int, config: HookConfigStore) {
        if (depth > 5) return
        val clsLower = view.javaClass.simpleName.lowercase()
        val idNameLower = resolveViewIdNameLower(view)
        if (isFreeformBottomBarIdentifier(clsLower) || isFreeformBottomBarIdentifier(idNameLower)) {
            registerFreeformBottomBarView(view, config)
            return
        }
        if (view is ViewGroup && view.childCount <= 16) {
            for (i in 0 until view.childCount) {
                val child = view.getChildAt(i) ?: continue
                scanForFreeformBottomBarChildren(child, depth + 1, config)
            }
        }
    }

    private fun isFreeformBottomBarIdentifier(nameLower: String): Boolean {
        if (nameLower.isEmpty()) return false
        return nameLower.contains("freeform_bottom") ||
            nameLower.contains("freeform_drag_bottom") ||
            nameLower.contains("bottom_caption") ||
            nameLower.contains("mulwin_bottom") ||
            (nameLower.contains("bottom_bar") && (nameLower.contains("freeform") || nameLower.contains("caption") || nameLower.contains("decor")))
    }

    private fun resolveViewIdNameLower(view: View): String {
        val id = view.id
        if (id == View.NO_ID || (id ushr 24) == 0) return ""
        return try {
            view.resources.getResourceEntryName(id).lowercase()
        } catch (_: Throwable) {
            ""
        }
    }

    private fun registerFreeformBottomBarView(view: View, config: HookConfigStore) {
        synchronized(freeformBottomBarViews) { freeformBottomBarViews.add(view) }
        applyFreeformBottomBarVisibility(view, config)
    }

    private fun applyFreeformBottomBarVisibility(view: View, config: HookConfigStore) {
        val hide = config.moduleEnabled && config.system.gestureNav.hideFreeformGestureBar
        view.alpha = if (hide) 0f else 1f
        view.invalidate()
    }

    private fun installEdgeBackAndPredictiveHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.navigationbar.gestural.EdgeBackGestureHandler"
        )?.let { handlerCls ->
            ReflectHelper.findMethodExactOrR8(handlerCls, "updateCurrentUserResources")?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_edge_user_res", m) { chain, _ ->
                    val handler = chain.thisObject ?: return@hookAfter
                    synchronized(edgeBackHandlers) { edgeBackHandlers.add(handler) }
                    val nav = config.system.gestureNav
                    if (!config.moduleEnabled) return@hookAfter

                    if (nav.customBackGestureZone) {
                        val scale = nav.backGestureWidthScale.coerceIn(0.5f, 2.0f)
                        val left = ReflectHelper.getFieldValue<Int>(handler, "mEdgeWidthLeft") ?: 0
                        val right = ReflectHelper.getFieldValue<Int>(handler, "mEdgeWidthRight") ?: 0
                        if (left > 0 && right > 0) {
                            val newLeft = (left * scale).roundToInt().coerceIn(4, 360)
                            val newRight = (right * scale).roundToInt().coerceIn(4, 360)
                            ReflectHelper.setFieldValue(handler, "mEdgeWidthLeft", newLeft)
                            ReflectHelper.setFieldValue(handler, "mEdgeWidthRight", newRight)
                            val mlWidth = ReflectHelper.getFieldValue<Int>(handler, "mMLEnableWidth") ?: 0
                            if (mlWidth > 0) {
                                ReflectHelper.setFieldValue(
                                    handler,
                                    "mMLEnableWidth",
                                    minOf(mlWidth, newLeft, newRight)
                                )
                            }
                        }
                    }

                    if (nav.fixPredictiveBackTravel) {
                        val linear = ReflectHelper.getFieldValue<Float>(handler, "mBackSwipeLinearThreshold") ?: 0f
                        if (linear > 0f) {
                            ReflectHelper.setFieldValue(
                                handler,
                                "mBackSwipeLinearThreshold",
                                (linear * 0.65f).coerceAtLeast(48f)
                            )
                            ReflectHelper.invokeMethod(handler, "updateBackAnimationThresholds")
                        }
                    }
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(handlerCls, "updateBackAnimationThresholds")?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_edge_anim_thresh", m) { chain, _ ->
                    if (!config.moduleEnabled || !config.system.gestureNav.fixPredictiveBackTravel) {
                        return@hookAfter
                    }
                    val handler = chain.thisObject ?: return@hookAfter
                    val backAnim = ReflectHelper.getFieldValue<Any>(handler, "mBackAnimation")
                        ?: return@hookAfter
                    val displaySize = ReflectHelper.getFieldValue<Point>(handler, "mDisplaySize")
                        ?: return@hookAfter
                    if (displaySize.x <= 0) return@hookAfter
                    val linear = ReflectHelper.getFieldValue<Float>(handler, "mBackSwipeLinearThreshold")
                        ?: return@hookAfter
                    val nonLinear = ReflectHelper.getFieldValue<Float>(handler, "mNonLinearFactor") ?: 0.2f
                    val screenW = displaySize.x.toFloat()
                    val clampedLinear = min(screenW, linear)
                    val maxThreshold = min(screenW, (clampedLinear * 1.65f).coerceAtLeast(clampedLinear))
                    ReflectHelper.invokeMethod(
                        backAnim,
                        "setSwipeThresholds",
                        clampedLinear,
                        maxThreshold,
                        nonLinear
                    )
                }?.let { handles.add(it) }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.navigationbar.gestural.EdgePanelParams"
        )?.let { paramsCls ->
            ReflectHelper.findMethodExactOrR8(paramsCls, "update", Resources::class.java)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_edge_panel_params", m) { chain, _ ->
                    if (!config.moduleEnabled || !config.system.gestureNav.fixPredictiveBackTravel) {
                        return@hookAfter
                    }
                    val params = chain.thisObject ?: return@hookAfter
                    val staticThresh = ReflectHelper.getFieldValue<Float>(params, "staticTriggerThreshold") ?: 0f
                    if (staticThresh > 0f) {
                        ReflectHelper.setFieldValue(
                            params,
                            "staticTriggerThreshold",
                            (staticThresh * 0.75f).coerceAtLeast(16f)
                        )
                    }
                    val progressThresh = ReflectHelper.getFieldValue<Float>(params, "swipeProgressThreshold") ?: 0f
                    if (progressThresh > 0f) {
                        ReflectHelper.setFieldValue(
                            params,
                            "swipeProgressThreshold",
                            (progressThresh * 0.65f).coerceAtLeast(48f)
                        )
                    }
                }?.let { handles.add(it) }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.navigationbar.gestural.BackPanelController"
        )?.let { panelCtrlCls ->
            ReflectHelper.findMethodExactOrR8(panelCtrlCls, "setDisplaySize", Point::class.java)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_back_panel_disp_size", m) { chain, _ ->
                    val ctrl = chain.thisObject ?: return@hookAfter
                    synchronized(backPanelControllers) { backPanelControllers.add(ctrl) }
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(panelCtrlCls, "onMotionEvent", MotionEvent::class.java)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_edge_back_motion", m) { chain ->
                    val ctrl = chain.thisObject ?: return@hookSafe chain.proceed()
                    synchronized(backPanelControllers) { backPanelControllers.add(ctrl) }
                    val ev = chain.getArg(0) as? MotionEvent ?: return@hookSafe chain.proceed()
                    val action = ev.actionMasked

                    if (action == MotionEvent.ACTION_DOWN) {
                        val reject = shouldRejectEdgeBackDown(ctrl, ev, config)
                        synchronized(rejectedBackControllers) {
                            if (reject) {
                                rejectedBackControllers.add(ctrl)
                            } else {
                                rejectedBackControllers.remove(ctrl)
                            }
                        }
                        if (reject) return@hookSafe null
                    } else {
                        val wasRejected = synchronized(rejectedBackControllers) {
                            val present = rejectedBackControllers.contains(ctrl)
                            if (present && (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL)) {
                                rejectedBackControllers.remove(ctrl)
                            }
                            present
                        }
                        if (wasRejected) return@hookSafe null
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }

            panelCtrlCls.declaredMethods.firstOrNull {
                it.name == "updateArrowState" && it.parameterCount == 2
            }?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_back_panel_haptic", m) { chain ->
                    val mode = if (config.moduleEnabled) config.system.gestureNav.backGestureHapticMode else 0
                    if (mode == 0) {
                        return@hookSafe chain.proceed()
                    }
                    val ctrl = chain.thisObject ?: return@hookSafe chain.proceed()
                    val panelView = ReflectHelper.getFieldValue<View>(ctrl, "mView")
                        ?: return@hookSafe chain.proceed()
                    val prevState = ReflectHelper.getFieldValue<Any>(ctrl, "currentState")
                    val targetState = chain.getArg(0)
                    val force = chain.getArg(1) as? Boolean ?: false
                    val stateChanging = force || prevState != targetState

                    val origHapticEnabled = panelView.isHapticFeedbackEnabled
                    panelView.isHapticFeedbackEnabled = false
                    val res = try {
                        chain.proceed()
                    } finally {
                        panelView.isHapticFeedbackEnabled = origHapticEnabled
                    }

                    if (mode == 1 && stateChanging && targetState != null) {
                        val targetName = (targetState as? Enum<*>)?.name ?: targetState.toString()
                        val prevName = (prevState as? Enum<*>)?.name ?: prevState?.toString()
                        if (targetName == "ACTIVE" || (targetName == "FLUNG" && prevName != "ACTIVE")) {
                            panelView.performHapticFeedback(
                                HapticFeedbackConstants.CONFIRM,
                                HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
                            )
                        } else if (targetName == "INACTIVE") {
                            panelView.performHapticFeedback(
                                HapticFeedbackConstants.CLOCK_TICK,
                                HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
                            )
                        }
                    }
                    res
                }?.let { handles.add(it) }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.navigationbar.gestural.EdgeBackGestureHandler\$5"
        )?.let { backCallbackCls ->
            ReflectHelper.findMethodExactOrR8(backCallbackCls, "triggerBack")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_edge_back_trigger", m) { chain ->
                    if (config.moduleEnabled) {
                        val nav = config.system.gestureNav
                        val outer = ReflectHelper.getFieldValue<Any>(chain.thisObject, "this\$0")
                        val ctx = ReflectHelper.getFieldValue<Context>(outer, "mContext")
                        if (nav.disableEdgeBackInLandscape &&
                            ctx?.resources?.configuration?.orientation == Configuration.ORIENTATION_LANDSCAPE
                        ) {
                            ReflectHelper.invokeMethod(chain.thisObject, "cancelBack")
                            return@hookSafe null
                        }
                        if (nav.customBackGestureZone && nav.backGestureTopLimitRatio > 0.001f) {
                            val downPt = ReflectHelper.getFieldValue<PointF>(outer, "mDownPoint")
                            val dispSize = ReflectHelper.getFieldValue<Point>(outer, "mDisplaySize")
                            val screenH = dispSize?.y?.takeIf { it > 0 }
                                ?: ctx?.resources?.displayMetrics?.heightPixels
                                ?: 0
                            val ratio = nav.backGestureTopLimitRatio.coerceIn(0f, 0.6f)
                            if (downPt != null && screenH > 0 && downPt.y < screenH * ratio) {
                                ReflectHelper.invokeMethod(chain.thisObject, "cancelBack")
                                return@hookSafe null
                            }
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }
    }

    private fun shouldRejectEdgeBackDown(
        panelCtrl: Any,
        ev: MotionEvent,
        config: HookConfigStore
    ): Boolean {
        if (!config.moduleEnabled) return false
        val nav = config.system.gestureNav
        val panelView = ReflectHelper.getFieldValue<View>(panelCtrl, "mView")
        if (nav.disableEdgeBackInLandscape &&
            panelView?.context?.resources?.configuration?.orientation == Configuration.ORIENTATION_LANDSCAPE
        ) {
            return true
        }
        if (nav.customBackGestureZone && nav.backGestureTopLimitRatio > 0.001f) {
            val dispSize = ReflectHelper.getFieldValue<Point>(panelCtrl, "displaySize")
            val screenH = dispSize?.y?.takeIf { it > 0 }
                ?: panelView?.resources?.displayMetrics?.heightPixels
                ?: 0
            val ratio = nav.backGestureTopLimitRatio.coerceIn(0f, 0.6f)
            if (screenH > 0 && ev.rawY < screenH * ratio) {
                return true
            }
        }
        return false
    }

    private fun installHiddenRecentsHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        for (clsName in listOf(
            "com.android.wm.shell.recents.RecentTasksController",
            "com.android.wm.shell.recents.RecentTasksController\$IRecentTasksImpl"
        )) {
            val cls = ReflectHelper.loadClassOrNull(classLoader, clsName) ?: continue
            val targetMethods = cls.declaredMethods.filter { m ->
                m.name == "getRecentTasks" && m.parameterCount == 3
            }
            for ((idx, method) in targetMethods.withIndex()) {
                ReflectHelper.hookSafe(
                    module,
                    "${id}_recent_tasks_${cls.simpleName}_$idx",
                    method
                ) { chain ->
                    val rawResult = chain.proceed() ?: return@hookSafe null
                    if (!config.moduleEnabled) return@hookSafe rawResult
                    val hiddenPkgs = resolveHiddenPackages(config.system.gestureNav.hiddenRecentsPackages)
                    if (hiddenPkgs.isEmpty()) return@hookSafe rawResult

                    when (rawResult) {
                        is List<*> -> {
                            val filtered = ArrayList<Any?>(rawResult.size)
                            for (item in rawResult) {
                                if (item == null || !shouldHideRecentTaskEntry(item, hiddenPkgs)) {
                                    filtered.add(item)
                                }
                            }
                            filtered
                        }
                        is Array<*> -> {
                            val compType = rawResult.javaClass.componentType ?: return@hookSafe rawResult
                            val kept = ArrayList<Any?>(rawResult.size)
                            for (item in rawResult) {
                                if (item == null || !shouldHideRecentTaskEntry(item, hiddenPkgs)) {
                                    kept.add(item)
                                }
                            }
                            if (kept.size == rawResult.size) {
                                rawResult
                            } else {
                                val outArr = ReflectArray.newInstance(compType, kept.size)
                                for (i in kept.indices) {
                                    ReflectArray.set(outArr, i, kept[i])
                                }
                                outArr
                            }
                        }
                        else -> rawResult
                    }
                }?.let { handles.add(it) }
            }
        }
    }

    private fun resolveHiddenPackages(raw: String): Set<String> {
        if (raw == cachedHiddenRaw) return cachedHiddenPackages
        if (raw.isBlank()) {
            cachedHiddenRaw = raw
            cachedHiddenPackages = emptySet()
            return emptySet()
        }
        val parsed = raw.split(',', ';', '\n', '\r', ' ', '\t')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()
        cachedHiddenRaw = raw
        cachedHiddenPackages = parsed
        return parsed
    }

    private fun shouldHideRecentTaskEntry(entry: Any, hiddenPkgs: Set<String>): Boolean {
        if (entry is TaskInfo) {
            return taskInfoMatchesPackage(entry, hiddenPkgs)
        }
        val taskList = ReflectHelper.invokeMethod(entry, "getTaskInfoList") as? Iterable<*>
        if (taskList != null) {
            for (ti in taskList) {
                if (ti is TaskInfo && taskInfoMatchesPackage(ti, hiddenPkgs)) {
                    return true
                }
            }
        }
        val t1 = ReflectHelper.invokeMethod(entry, "getTaskInfo1") as? TaskInfo
        if (t1 != null && taskInfoMatchesPackage(t1, hiddenPkgs)) return true
        val t2 = ReflectHelper.invokeMethod(entry, "getTaskInfo2") as? TaskInfo
        if (t2 != null && taskInfoMatchesPackage(t2, hiddenPkgs)) return true
        return false
    }

    private fun taskInfoMatchesPackage(ti: TaskInfo, hiddenPkgs: Set<String>): Boolean {
        val basePkg = (ReflectHelper.getFieldValue<Intent>(ti, "baseIntent"))?.component?.packageName
        if (basePkg != null && basePkg in hiddenPkgs) return true
        if (ti.baseActivity?.packageName in hiddenPkgs) return true
        if (ti.topActivity?.packageName in hiddenPkgs) return true
        if (ti.origActivity?.packageName in hiddenPkgs) return true
        val realAct = ReflectHelper.getFieldValue<android.content.ComponentName>(ti, "realActivity")
        if (realAct?.packageName in hiddenPkgs) return true
        return false
    }

    private fun applyLiveGestureNavChanges(
        homeHandleVisCtrlCls: Class<*>?,
        config: HookConfigStore
    ) {
        if (homeHandleVisCtrlCls != null) {
            val visCtrl = ReflectHelper.getStaticFieldValue<Any>(homeHandleVisCtrlCls, "instance")
            ReflectHelper.invokeMethod(visCtrl, "reEvaluate")
        }

        val handlesList = synchronized(navHandles) { navHandles.toList() }
        for (view in handlesList) {
            // The hook of setAlpha makes it 0 while the bar is hidden. Shown again, the bar gets what the system wants.
            val isHidden = config.moduleEnabled && config.system.gestureNav.gestureBarHidden
            if (isHidden || GestureBars.alphas.wanted(view) != null) view.alpha = GestureBars.wantedAlpha(view)
            ReflectHelper.invokeMethod(view, "computePillGeometry", true)
            view.invalidate()
        }

        val bars = synchronized(navBars) { navBars.toList() }
        for (navBar in bars) {
            val ctx = ReflectHelper.getFieldValue<Context>(navBar, "mContext")
            val rot = ctx?.display?.rotation ?: 0
            ReflectHelper.invokeMethod(navBar, "updateViewLayout", rot)
        }

        val edgeHandlers = synchronized(edgeBackHandlers) { edgeBackHandlers.toList() }
        for (handler in edgeHandlers) {
            ReflectHelper.invokeMethod(handler, "updateCurrentUserResources")
        }

        val panelCtrls = synchronized(backPanelControllers) { backPanelControllers.toList() }
        for (ctrl in panelCtrls) {
            ReflectHelper.invokeMethod(ctrl, "updateConfiguration\$3")
            val dispSize = ReflectHelper.getFieldValue<Point>(ctrl, "displaySize")
            if (dispSize != null && dispSize.x > 0) {
                ReflectHelper.invokeMethod(ctrl, "setDisplaySize", dispSize)
            }
        }

        val ffViews = synchronized(freeformBottomBarViews) { freeformBottomBarViews.toList() }
        for (v in ffViews) {
            applyFreeformBottomBarVisibility(v, config)
        }
    }

    private fun parseColorSafe(hex: String, fallback: Int): Int {
        val trimmed = hex.trim()
        if (trimmed.isEmpty()) return fallback
        val normalized = if (trimmed.startsWith("#")) trimmed else "#$trimmed"
        return try {
            Color.parseColor(normalized)
        } catch (_: IllegalArgumentException) {
            fallback
        }
    }

    private fun blendArgb(c1: Int, c2: Int, ratio: Float): Int {
        val t = ratio.coerceIn(0f, 1f)
        val inv = 1f - t
        val a = (Color.alpha(c1) * inv + Color.alpha(c2) * t).roundToInt().coerceIn(0, 255)
        val r = (Color.red(c1) * inv + Color.red(c2) * t).roundToInt().coerceIn(0, 255)
        val g = (Color.green(c1) * inv + Color.green(c2) * t).roundToInt().coerceIn(0, 255)
        val b = (Color.blue(c1) * inv + Color.blue(c2) * t).roundToInt().coerceIn(0, 255)
        return Color.argb(a, r, g, b)
    }

    companion object {
        /** The height of the navigation bar with mBack, unless the user has set one. */
        const val MBACK_BAR_DP = 25
    }
}
