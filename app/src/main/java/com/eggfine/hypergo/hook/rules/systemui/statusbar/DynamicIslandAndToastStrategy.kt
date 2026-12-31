package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Point
import android.graphics.RectF
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.Display
import android.view.DisplayCutout
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.RelativeLayout
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.io.PrintWriter
import java.lang.ref.WeakReference
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentLinkedDeque
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.ceil

/**
 * Module 1.4f:
 * - Dynamic Island / Focus Notification whitelist unlock + Media Island mini-window whitelist unlock
 *   via multi-point plugin bridging into `miui.systemui.plugin`.
 * - Hide StrongToast (灵动舞台) via HyperOS 4 `DeviceNotificationListenerImpl.setStatus`.
 * - Native Always-On Dynamic Island (超级岛常驻，模仿 iPhone 灵动岛) hosted directly inside HyperOS 4's
 *   real top-level `DynamicIslandWindow` (`DynamicIslandWindowController` + `DynamicIslandWindowView`),
 *   paired with `IslandCoordinateCalculator` cutout bounds hooks so real HyperOS Dynamic Island cards
 *   spring-morph seamlessly out of / back into the always-on capsule, and stays persistently visible
 *   across Home, Apps, Lockscreen, Notification Center, and Control Center.
 */
class DynamicIslandAndToastStrategy : HookStrategy {
    override val id: String = "statusbar_island_and_strong_toast"
    override val targetPackage: String = "com.android.systemui"
    override val helpers: List<Class<*>> get() = listOf(IslandBounce::class.java)

    private val pluginHooked = AtomicBoolean(false)

    private val phoneStatusBarViews: MutableSet<ViewGroup> =
        Collections.newSetFromMap(WeakHashMap())

    private val keyguardStatusBarViews: MutableSet<ViewGroup> =
        Collections.newSetFromMap(WeakHashMap())

    @Volatile
    private var hostClassLoaderRef: WeakReference<ClassLoader>? = null

    @Volatile
    private var diPluginControllerRef: WeakReference<Any>? = null

    @Volatile
    private var islandWindowViewCreatorRef: WeakReference<Any>? = null

    @Volatile
    private var islandWindowControllerRef: WeakReference<Any>? = null

    @Volatile
    private var islandWindowViewRef: WeakReference<ViewGroup>? = null

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private val eagerCreateScheduled = AtomicBoolean(false)
    private val firstDrawLogged = AtomicBoolean(false)
    private val displayListenerRegistered = AtomicBoolean(false)
    private val layoutListenerAttachedViews: MutableSet<ViewGroup> =
        Collections.newSetFromMap(WeakHashMap())
    private val diagRing = ConcurrentLinkedDeque<String>()

    @Volatile
    private var lastNaturalVisibility: Int = View.INVISIBLE

    @Volatile
    private var lastNaturalHeight: Int = 0

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.FILL
    }

    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(38, 255, 255, 255)
        style = Paint.Style.STROKE
    }

    private val drawRect = RectF()

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled
    }

    /** Whether the last refresh forced the always-on island visible; a later refresh must undo it. */
    @Volatile
    private var alwaysOnApplied = false

    /** Last refresh diagnostic, so an unchanged refresh doesn't log again. Main thread only. */
    private var lastRefreshDiag: String? = null

    private fun recordDiag(msg: String) {
        val ts = SystemClock.uptimeMillis()
        val entry = "[+$ts] $msg"
        diagRing.addLast(entry)
        while (diagRing.size > 40) {
            diagRing.pollFirst()
        }
        Log.i(DIAG_TAG, msg)
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        hostClassLoaderRef = WeakReference(classLoader)
        recordDiag(
            "install remoteBound=${config.isRemoteBound} enabled=${config.moduleEnabled} " +
                "alwaysOn=${config.statusBar.islandAlwaysOn} w=${config.statusBar.islandAlwaysOnWidthDp} " +
                "h=${config.statusBar.islandAlwaysOnHeightDp}"
        )

        handles += installTapHooks(module, classLoader, config)

        val tryBridgeFromPluginInstance: (Any?, String) -> Unit = { pluginInstance, source ->
            if (pluginInstance != null && !pluginHooked.get()) {
                val factory = ReflectHelper.getFieldValue<Any>(pluginInstance, "pluginFactory")
                val pkg = ReflectHelper.getFieldValue<String>(pluginInstance, "packageName")
                    ?: ReflectHelper.getFieldValue<ApplicationInfo>(factory, "pluginAppInfo")?.packageName
                    ?: ReflectHelper.getFieldValue<ComponentName>(factory, "componentName")?.packageName
                if (pkg == "miui.systemui.plugin" && factory != null) {
                    val pluginCl = ReflectHelper.invokeMethod(factory, "createClassLoader") as? ClassLoader
                    if (pluginCl != null && pluginHooked.compareAndSet(false, true)) {
                        recordDiag("bridged via $source pkg=$pkg cl=${pluginCl.javaClass.simpleName}")
                        installPluginIslandHooks(module, pluginCl, config)
                    }
                }
            }
        }

        // 1a. Bridge via PluginActionManager.access$onPluginConnected (non-inlined caller of loadPlugin)
        val pluginActionMgrCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.shared.plugins.PluginActionManager"
        )
        if (pluginActionMgrCls != null) {
            ReflectHelper.findMethodByNameOrR8(pluginActionMgrCls, "access\$onPluginConnected", 2)?.let { m ->
                ReflectHelper.hookBefore(module, "${id}_pam_connected", m) { chain ->
                    tryBridgeFromPluginInstance(chain.getArg(1), "PluginActionManager.onPluginConnected")
                }?.let { handles.add(it) }
            }
        }

        // 1b. Bridge via PluginInstance.loadPlugin & PluginInstance$Factory.create
        val pluginInstanceCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.shared.plugins.PluginInstance"
        )
        if (pluginInstanceCls != null) {
            ReflectHelper.findMethodExactOrR8(pluginInstanceCls, "loadPlugin")?.let { m ->
                ReflectHelper.hookBefore(module, "${id}_plugin_instance_load", m) { chain ->
                    tryBridgeFromPluginInstance(chain.thisObject, "PluginInstance.loadPlugin")
                }?.let { handles.add(it) }
            }
        }

        val pluginInstanceFactoryCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.shared.plugins.PluginInstance\$Factory"
        )
        if (pluginInstanceFactoryCls != null) {
            ReflectHelper.findMethodByNameOrR8(pluginInstanceFactoryCls, "create", 5)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_pi_factory_create", m) { _, result ->
                    tryBridgeFromPluginInstance(result, "PluginInstance\$Factory.create")
                }?.let { handles.add(it) }
            }
        }

        // 1c. Bridge via PluginInstance$PluginFactory
        val pluginFactoryCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.shared.plugins.PluginInstance\$PluginFactory"
        )
        if (pluginFactoryCls != null) {
            val resolvePluginPackage: (Any?, Context?) -> String? = { factory, ctx ->
                val appInfo = ReflectHelper.getFieldValue<ApplicationInfo>(factory, "pluginAppInfo")
                val comp = ReflectHelper.getFieldValue<ComponentName>(factory, "componentName")
                    ?: ReflectHelper.getFieldValue<ComponentName>(factory, "mComponentName")
                appInfo?.packageName ?: comp?.packageName ?: ctx?.packageName
            }

            ReflectHelper.findMethodExactOrR8(pluginFactoryCls, "createClassLoader")?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_plugin_cl_bridge", m) { chain, result ->
                    val pluginCl = result as? ClassLoader ?: return@hookAfter
                    val pkg = resolvePluginPackage(chain.thisObject, null)
                    if (pkg == "miui.systemui.plugin" && pluginHooked.compareAndSet(false, true)) {
                        recordDiag("bridged via createClassLoader pkg=$pkg")
                        installPluginIslandHooks(module, pluginCl, config)
                    }
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(pluginFactoryCls, "createPluginContext")?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_plugin_bridge", m) { chain, result ->
                    val ctx = result as? Context ?: return@hookAfter
                    val pkg = resolvePluginPackage(chain.thisObject, ctx)
                    if (pkg == "miui.systemui.plugin") {
                        val pluginCl = ctx.classLoader ?: return@hookAfter
                        if (pluginHooked.compareAndSet(false, true)) {
                            recordDiag("bridged via createPluginContext pkg=$pkg")
                            installPluginIslandHooks(module, pluginCl, config)
                        }
                    }
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodByNameOrR8(pluginFactoryCls, "createPlugin", 1)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_plugin_create_plugin", m) { chain, result ->
                    val pkg = resolvePluginPackage(chain.thisObject, null)
                    if (pkg == "miui.systemui.plugin") {
                        val raw = ReflectHelper.getFieldValue<Any>(result, "mInstance") ?: result
                        val pluginCl = raw?.javaClass?.classLoader
                        if (pluginCl != null && pluginHooked.compareAndSet(false, true)) {
                            recordDiag("bridged via createPlugin pkg=$pkg")
                            installPluginIslandHooks(module, pluginCl, config)
                        }
                    }
                }?.let { handles.add(it) }
            }
        }

        // 1d. Guaranteed constructor + callback bridge via DynamicIslandPluginController
        val diPluginCtrlCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.notification.DynamicIslandPluginController",
            module
        )
        if (diPluginCtrlCls != null) {
            for (ctor in ReflectHelper.findConstructors(diPluginCtrlCls)) {
                ReflectHelper.hookAfter(module, "${id}_di_plugin_ctrl_ctor_${ctor.parameterCount}", ctor) { chain, _ ->
                    val ctrl = chain.thisObject ?: return@hookAfter
                    diPluginControllerRef = WeakReference(ctrl)
                    recordDiag("DynamicIslandPluginController.<init> captured")
                    for (delay in listOf(350L, 1200L, 2800L, 6000L)) {
                        mainHandler.postDelayed({ probeFromPluginController(module, config) }, delay)
                    }
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodByNameOrR8(diPluginCtrlCls, "onPluginLoaded", 3)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_di_plugin_loaded", m) { chain ->
                    diPluginControllerRef = WeakReference(chain.thisObject)
                    val plugin = chain.getArg(0)
                    val pluginCtx = chain.getArg(1) as? Context
                    val rawPlugin = ReflectHelper.getFieldValue<Any>(plugin, "mInstance") ?: plugin
                    val pluginCl = pluginCtx?.classLoader ?: rawPlugin?.javaClass?.classLoader
                    if (pluginCl != null && pluginHooked.compareAndSet(false, true)) {
                        recordDiag("bridged via onPluginLoaded cl=${pluginCl.javaClass.simpleName}")
                        installPluginIslandHooks(module, pluginCl, config)
                    }
                    val res = chain.proceed()
                    captureCreatorFromPlugin(rawPlugin, module, config, delayMs = 150L)
                    mainHandler.postDelayed({ probeFromPluginController(module, config) }, 500L)
                    res
                }?.let { handles.add(it) }
            }
        }

        // 2. Hide StrongToast (灵动舞台) on HyperOS 4 DeviceNotificationListenerImpl.setStatus
        val deviceNotifCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.devicenotification.listener.DeviceNotificationListenerImpl",
            module
        )
        if (deviceNotifCls != null) {
            ReflectHelper.findMethodExactOrR8(
                deviceNotifCls,
                "setStatus",
                Int::class.javaPrimitiveType!!,
                String::class.java,
                Bundle::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_hide_strong_toast", m) { chain ->
                    if (config.moduleEnabled && config.statusBar.hideStrongToast) {
                        val action = chain.getArg(1) as? String
                        if (action == "strong_toast_action") {
                            return@hookSafe null
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 3a. Reserve matching width in MiuiPhoneStatusBarView.mCutoutSpace so Home/App status bar
        // icons & left clock/icons never collide with our native DynamicIslandWindow capsule
        val miuiStatusBarViewCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.phone.MiuiPhoneStatusBarView",
            module
        )
        if (miuiStatusBarViewCls != null) {
            val syncPhoneSpace: (Any?) -> Unit = { host ->
                val vg = host as? ViewGroup
                if (vg != null) {
                    synchronized(phoneStatusBarViews) { phoneStatusBarViews.add(vg) }
                    runOnUiImmediate(vg) { updatePhoneStatusBarCutoutSpace(vg, config) }
                }
            }
            for (methodName in listOf("onFinishInflate", "onAttachedToWindow", "updateCutoutLocation", "updatePaddings", "updateSafeInsets")) {
                ReflectHelper.findMethodExactOrR8(miuiStatusBarViewCls, methodName)?.let { m ->
                    ReflectHelper.hookAfter(module, "${id}_cutout_space_$methodName", m) { chain, _ ->
                        syncPhoneSpace(chain.thisObject)
                    }?.let { handles.add(it) }
                }
            }
            ReflectHelper.findMethodExactOrR8(
                miuiStatusBarViewCls,
                "onConfigurationChanged",
                Configuration::class.java
            )?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_cutout_space_config", m) { chain, _ ->
                    syncPhoneSpace(chain.thisObject)
                }?.let { handles.add(it) }
            }
        }

        // 3b. Reserve matching width in MiuiKeyguardStatusBarView.mCutoutSpace so Lockscreen
        // dual-SIM carrier text (`MiuiCarrierTextLayout`), clock, alarm & right status icons
        // never collide with or clip underneath the Always-On Dynamic Island capsule
        val miuiKeyguardSbCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.phone.MiuiKeyguardStatusBarView",
            module
        )
        if (miuiKeyguardSbCls != null) {
            val syncKeyguardSpace: (Any?) -> Unit = { host ->
                val vg = host as? ViewGroup
                if (vg != null) {
                    synchronized(keyguardStatusBarViews) { keyguardStatusBarViews.add(vg) }
                    runOnUiImmediate(vg) { updateKeyguardStatusBarCutoutSpace(vg, config) }
                }
            }
            for (methodName in listOf(
                "onFinishInflate",
                "onAttachedToWindow",
                "onDensityOrFontScaleChanged",
                "updateLayoutParamsForCutout",
                "updateLayoutParamsNoCutout"
            )) {
                ReflectHelper.findMethodExactOrR8(miuiKeyguardSbCls, methodName)?.let { m ->
                    ReflectHelper.hookAfter(module, "${id}_kg_cutout_$methodName", m) { chain, _ ->
                        syncKeyguardSpace(chain.thisObject)
                    }?.let { handles.add(it) }
                }
            }
            ReflectHelper.findMethodByNameOrR8(miuiKeyguardSbCls, "setDisplayCutout", 2)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_kg_cutout_set_dc", m) { chain, _ ->
                    syncKeyguardSpace(chain.thisObject)
                }?.let { handles.add(it) }
            }
            ReflectHelper.findMethodByNameOrR8(miuiKeyguardSbCls, "updatePadding", 1)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_kg_cutout_padding", m) { chain, _ ->
                    syncKeyguardSpace(chain.thisObject)
                }?.let { handles.add(it) }
            }
            ReflectHelper.findMethodExactOrR8(
                miuiKeyguardSbCls,
                "onConfigurationChanged",
                Configuration::class.java
            )?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_kg_cutout_config", m) { chain, _ ->
                    syncKeyguardSpace(chain.thisObject)
                }?.let { handles.add(it) }
            }
            ReflectHelper.findMethodExactOrR8(
                miuiKeyguardSbCls,
                "setVisibility",
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_kg_cutout_vis", m) { chain, _ ->
                    if ((chain.getArg(0) as? Int) == View.VISIBLE) {
                        syncKeyguardSpace(chain.thisObject)
                    }
                }?.let { handles.add(it) }
            }
        }

        // 4. Live diagnostic dump inside StatusBarIslandControllerImpl.dump (adb dumpsys without root!)
        val sbIslandCtrlCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.StatusBarIslandControllerImpl"
        )
        if (sbIslandCtrlCls != null) {
            ReflectHelper.findMethodExactOrR8(
                sbIslandCtrlCls,
                "dump",
                PrintWriter::class.java,
                Array<String>::class.java
            )?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_sb_island_dump", m) { chain, _ ->
                    val pw = chain.getArg(0) as? PrintWriter ?: return@hookAfter
                    dumpDiagnostics(pw, module, config)
                }?.let { handles.add(it) }
            }
        }

        // Live updates when user toggles Always-On Island or drags width/height/top-offset sliders
        config.addOnChangeListener {
            recordDiag(
                "configChanged enabled=${config.moduleEnabled} alwaysOn=${config.statusBar.islandAlwaysOn} " +
                    "w=${config.statusBar.islandAlwaysOnWidthDp} h=${config.statusBar.islandAlwaysOnHeightDp}"
            )
            syncAllStatusBarCutoutSpaces(config)
            probeFromPluginController(module, config)
            ensureNativeIslandViewCreated(module, config)
            refreshNativeIslandWindow(config)
        }

        return handles
    }

    private fun captureCreatorFromPlugin(
        rawPlugin: Any?,
        module: XposedModule,
        config: HookConfigStore,
        delayMs: Long = 0L
    ) {
        if (rawPlugin == null) return
        val creator = ReflectHelper.invokeMethod(rawPlugin, "getWindowViewCreator")
            ?: ReflectHelper.getFieldValue<Any>(
                ReflectHelper.invokeMethod(rawPlugin, "getDynamicIslandContent"),
                "this\$0"
            )
        if (creator != null) {
            islandWindowViewCreatorRef = WeakReference(creator)
            ensureNativeIslandViewCreated(module, config, delayMs = delayMs)
        }
    }

    private fun tryBridgeFromInjectorCache(module: XposedModule, config: HookConfigStore) {
        if (pluginHooked.get()) return
        val hostCl = hostClassLoaderRef?.get() ?: return
        val injectorCls = ReflectHelper.loadClassOrNull(
            hostCl,
            "com.miui.systemui.plugin.PluginInstanceInjector"
        ) ?: return
        val map = ReflectHelper.getStaticFieldValue<Map<*, *>>(injectorCls, "sClassLoaders") ?: return
        val pluginCl = map["miui.systemui.plugin"] as? ClassLoader ?: return
        if (pluginHooked.compareAndSet(false, true)) {
            recordDiag("bridged via PluginInstanceInjector.sClassLoaders cl=${pluginCl.javaClass.simpleName}")
            installPluginIslandHooks(module, pluginCl, config)
        }
    }

    private fun attachWindowViewInvalidator(wv: ViewGroup, config: HookConfigStore? = null) {
        wv.setWillNotDraw(false)
        if (config != null && displayListenerRegistered.compareAndSet(false, true)) {
            runCatching {
                val dm = wv.context?.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
                dm?.registerDisplayListener(
                    object : DisplayManager.DisplayListener {
                        private var last: List<Any?>? = null

                        override fun onDisplayAdded(displayId: Int) = Unit
                        override fun onDisplayRemoved(displayId: Int) = Unit
                        override fun onDisplayChanged(displayId: Int) {
                            // Refresh rate and brightness changes land here too; only act while the
                            // always-on island is on, or still needs to be undone.
                            if (displayId != Display.DEFAULT_DISPLAY) return
                            val isWanted = config.moduleEnabled && config.statusBar.islandAlwaysOn
                            if (!isWanted && !alwaysOnApplied) return
                            val display = dm.getDisplay(displayId) ?: return
                            // Only these decide where the island is and whether it can be seen.
                            val now = listOf(display.rotation, display.state, Point().also(display::getRealSize), isWanted)
                            if (now == last && isWanted == alwaysOnApplied) return
                            last = now
                            refreshNativeIslandWindow(config)
                        }
                    },
                    mainHandler
                )
            }
        }
        synchronized(layoutListenerAttachedViews) {
            if (!layoutListenerAttachedViews.add(wv)) return
        }
        wv.addOnLayoutChangeListener { v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            if ((right - left) != (oldRight - oldLeft) || (bottom - top) != (oldBottom - oldTop)) {
                v.setWillNotDraw(false)
                v.invalidate()
            }
        }
    }

    private fun probeFromPluginController(module: XposedModule, config: HookConfigStore) {
        tryBridgeFromInjectorCache(module, config)
        val pluginCtrl = diPluginControllerRef?.get() ?: return
        runCatching {
            val stateFlow = ReflectHelper.getFieldValue<Any>(pluginCtrl, "_currentPlugin")
                ?: ReflectHelper.getFieldValue<Any>(pluginCtrl, "currentPlugin")
            val holder = ReflectHelper.readStateFlowValue(stateFlow) ?: return
            val plugin = ReflectHelper.getFieldValue<Any>(holder, "plugin")
            val rawPlugin = ReflectHelper.getFieldValue<Any>(plugin, "mInstance") ?: plugin
            val pluginCl = rawPlugin?.javaClass?.classLoader
            if (pluginCl != null && pluginHooked.compareAndSet(false, true)) {
                recordDiag("probeFromPluginController bridged cl=${pluginCl.javaClass.simpleName}")
                installPluginIslandHooks(module, pluginCl, config)
            }
            captureCreatorFromPlugin(rawPlugin, module, config, delayMs = 0L)
            val creator = islandWindowViewCreatorRef?.get()
            val wv = (ReflectHelper.invokeMethod(creator, "getWindowView") as? ViewGroup)
            if (wv != null) {
                islandWindowViewRef = WeakReference(wv)
                attachWindowViewInvalidator(wv)
                if (islandWindowControllerRef?.get() == null) {
                    resolveControllerFromWindowView(wv)?.let {
                        islandWindowControllerRef = WeakReference(it)
                    }
                }
                refreshNativeIslandWindow(config)
            }
        }.onFailure { t ->
            recordDiag("probeFromPluginController err=${t.javaClass.simpleName}:${t.message}")
        }
    }

    /** Bounces the idle island while it is touched. Main thread only. */
    private val islandBounce = IslandBounce { islandWindowViewRef?.get() }

    /**
     * The idle island lets touches through, so that the status bar below still opens the notification
     * shade and scrolls to the top. This only watches them go by, in the status bar and on the lock screen.
     */
    private fun installTapHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> = listOf(
        "com.android.systemui.statusbar.phone.PhoneStatusBarView",
        "com.android.systemui.shade.NotificationShadeWindowView"
    ).mapNotNull { name ->
        val cls = ReflectHelper.loadClassOrNull(classLoader, name) ?: return@mapNotNull null
        val method = ReflectHelper.findMethodExactOrR8(cls, "dispatchTouchEvent", MotionEvent::class.java) ?: return@mapNotNull null
        ReflectHelper.hookBefore(module, "${id}_tap_${cls.simpleName}", method) { chain ->
            val sb = config.statusBar
            if (!sb.islandAlwaysOn || !sb.islandTapFeedback) return@hookBefore
            val event = chain.getArg(0) as? MotionEvent ?: return@hookBefore
            islandBounce.onTouch(event) {
                islandWindowViewRef?.get()
                    // Behind a real island the idle one cannot be seen.
                    ?.takeIf { lastNaturalHeight == 0 && it.isAttachedToWindow && shouldShowAlwaysOnForView(it, config) }
                    ?.let { computePillRect(it, config) }
            }
        }
    }

    private fun installPluginIslandHooks(
        module: XposedModule,
        pluginCl: ClassLoader,
        config: HookConfigStore
    ) {
        var count = 0

        // --- A. Whitelist & Media Mini-Window Unlocks ---
        val sigCheckerCls = ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.notification.focus.SignatureChecker",
            module
        )
        if (sigCheckerCls != null) {
            ReflectHelper.findMethodExactOrR8(sigCheckerCls, "checkSignatures", String::class.java)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_sig_checker", m) { chain ->
                    if (config.moduleEnabled && config.statusBar.islandUnlockWhitelist) true else chain.proceed()
                }?.let { count++ }
            }
        }

        val settingsMgrCls = ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.notification.NotificationSettingsManager",
            module
        )
        if (settingsMgrCls != null) {
            for (name in listOf("canShowFocus", "canCustomFocus", "canPassXMSPermission")) {
                ReflectHelper.findMethodByNameOrR8(settingsMgrCls, name)?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_$name", m) { chain ->
                        if (config.moduleEnabled && config.statusBar.islandUnlockWhitelist) true else chain.proceed()
                    }?.let { count++ }
                }
            }
            ReflectHelper.findMethodByNameOrR8(settingsMgrCls, "isDynamicIslandLiveUpdateBlackList")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_live_update_bl", m) { chain ->
                    if (config.moduleEnabled && config.statusBar.islandUnlockWhitelist) false else chain.proceed()
                }?.let { count++ }
            }
            ReflectHelper.findMethodByNameOrR8(settingsMgrCls, "mediaIslandSupportMiniWindow")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_media_miniwindow", m) { chain ->
                    if (config.moduleEnabled && config.statusBar.islandUnlockMediaMiniWindow) true else chain.proceed()
                }?.let { count++ }
            }
            ReflectHelper.findMethodByNameOrR8(settingsMgrCls, "isDynamicIslandMiniWindowBlackList")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_miniwindow_bl", m) { chain ->
                    if (config.moduleEnabled && config.statusBar.islandUnlockMediaMiniWindow) false else chain.proceed()
                }?.let { count++ }
            }
        }

        // --- B. Native Always-On Dynamic Island inside HyperOS's real DynamicIslandWindow ---
        val viewCreatorCls = ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.dynamicisland.window.DynamicIslandWindowViewCreator",
            module
        )
        if (viewCreatorCls != null) {
            ReflectHelper.findMethodExactOrR8(viewCreatorCls, "getDynamicIslandContent")?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_creator_get_content", m) { chain, _ ->
                    val creator = chain.thisObject ?: return@hookAfter
                    islandWindowViewCreatorRef = WeakReference(creator)
                    ensureNativeIslandViewCreated(module, config, delayMs = 350L)
                }?.let { count++ }
            }
        }

        val proxyCls = ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.dynamicisland.window.DynamicIslandWindowViewCreator\$dynamicIslandContentProxy\$2\$1"
        )
        if (proxyCls != null) {
            ReflectHelper.findMethodByNameOrR8(proxyCls, "addOnDynamicIslandViewChangedListener", 1)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_proxy_add_listener", m) { chain, _ ->
                    val creator = ReflectHelper.getFieldValue<Any>(chain.thisObject, "this\$0") ?: return@hookAfter
                    islandWindowViewCreatorRef = WeakReference(creator)
                    ensureNativeIslandViewCreated(module, config, delayMs = 100L)
                }?.let { count++ }
            }
        }

        val windowCtrlCls = ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.dynamicisland.window.DynamicIslandWindowController",
            module
        )
        if (windowCtrlCls != null) {
            for (ctor in ReflectHelper.findConstructors(windowCtrlCls)) {
                ReflectHelper.hookAfter(module, "${id}_win_ctrl_ctor_${ctor.parameterCount}", ctor) { chain, _ ->
                    val ctrl = chain.thisObject ?: return@hookAfter
                    islandWindowControllerRef = WeakReference(ctrl)
                    ReflectHelper.getFieldValue<ViewGroup>(ctrl, "windowView")?.let { wv ->
                        islandWindowViewRef = WeakReference(wv)
                        attachWindowViewInvalidator(wv)
                    }
                    recordDiag("winCtrl.<init> captured alwaysOn=${config.statusBar.islandAlwaysOn}")
                }?.let { count++ }
            }

            ReflectHelper.findMethodExactOrR8(windowCtrlCls, "start")?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_win_ctrl_start", m) { chain, _ ->
                    val ctrl = chain.thisObject ?: return@hookAfter
                    islandWindowControllerRef = WeakReference(ctrl)
                    val wv = ReflectHelper.getFieldValue<ViewGroup>(ctrl, "windowView")
                    recordDiag("winCtrl.start wv=${wv != null} alwaysOn=${config.statusBar.islandAlwaysOn}")
                    if (wv != null) {
                        islandWindowViewRef = WeakReference(wv)
                        attachWindowViewInvalidator(wv)
                        mainHandler.postDelayed({ refreshNativeIslandWindow(config) }, 120L)
                        mainHandler.postDelayed({ refreshNativeIslandWindow(config) }, 500L)
                    }
                }?.let { count++ }
            }

            // IMPORTANT: In apply(), DynamicIslandWindowController executes `diff = lp.copyFrom(lpChanged)`
            // and only schedules `windowManager.updateViewLayout(windowView, lp)` when `diff != 0`!
            // Therefore, BEFORE apply() we MUST ONLY clamp `lpChanged.height` (never `lp.height`),
            // so `lp.copyFrom(lpChanged)` detects HEIGHT_CHANGED and updates WindowManager!
            ReflectHelper.findMethodExactOrR8(windowCtrlCls, "apply")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_win_ctrl_apply", m) { chain ->
                    val ctrl = chain.thisObject
                    if (ctrl != null) {
                        islandWindowControllerRef = WeakReference(ctrl)
                        val wv = ReflectHelper.getFieldValue<ViewGroup>(ctrl, "windowView")
                        if (wv != null) {
                            islandWindowViewRef = WeakReference(wv)
                            attachWindowViewInvalidator(wv)
                            val lp = ReflectHelper.getFieldValue<WindowManager.LayoutParams>(ctrl, "lp")
                            val lpChanged = ReflectHelper.getFieldValue<WindowManager.LayoutParams>(ctrl, "lpChanged")
                            if (shouldShowAlwaysOn(ctrl, config)) {
                                val minH = computeMinIdleWindowHeightPx(ctrl, config)
                                if (lpChanged != null && (lp == null || lpChanged.type == lp.type) && lpChanged.height < minH) {
                                    lpChanged.height = minH
                                }
                                if (wv.visibility != View.VISIBLE) {
                                    wv.visibility = View.VISIBLE
                                }
                            }
                        }
                    }
                    val res = chain.proceed()
                    if (ctrl != null && shouldShowAlwaysOn(ctrl, config)) {
                        mainHandler.post {
                            val wv = ReflectHelper.getFieldValue<ViewGroup>(ctrl, "windowView") ?: return@post
                            val lp = ReflectHelper.getFieldValue<WindowManager.LayoutParams>(ctrl, "lp") ?: return@post
                            val wm = ReflectHelper.getFieldValue<WindowManager>(ctrl, "windowManager") ?: return@post
                            val minH = computeMinIdleWindowHeightPx(ctrl, config)
                            if (lp.height < minH) {
                                lp.height = minH
                            }
                            if (wv.visibility != View.VISIBLE) {
                                wv.visibility = View.VISIBLE
                            }
                            if (wv.isAttachedToWindow && wv.height < minH) {
                                runCatching { wm.updateViewLayout(wv, lp) }
                            }
                        }
                    }
                    res
                }?.let { count++ }
            }

            val clampBeforeUpdateViewLayout: (Any?) -> Unit = { ctrl ->
                if (ctrl != null) {
                    islandWindowControllerRef = WeakReference(ctrl)
                    val wv = ReflectHelper.getFieldValue<ViewGroup>(ctrl, "windowView")
                    if (wv != null) {
                        islandWindowViewRef = WeakReference(wv)
                        attachWindowViewInvalidator(wv)
                        val lp = ReflectHelper.getFieldValue<WindowManager.LayoutParams>(ctrl, "lp")
                        val lpChanged = ReflectHelper.getFieldValue<WindowManager.LayoutParams>(ctrl, "lpChanged")
                        if (shouldShowAlwaysOn(ctrl, config)) {
                            val minH = computeMinIdleWindowHeightPx(ctrl, config)
                            if (lpChanged != null && (lp == null || lpChanged.type == lp.type) && lpChanged.height < minH) {
                                lpChanged.height = minH
                            }
                            if (lp != null && lp.height < minH) {
                                lp.height = minH
                            }
                            if (wv.visibility != View.VISIBLE) {
                                wv.visibility = View.VISIBLE
                            }
                        }
                    }
                }
            }

            for (helperName in listOf("a", "apply\$lambda\$1")) {
                ReflectHelper.findMethodExactOrR8(windowCtrlCls, helperName, windowCtrlCls)?.let { m ->
                    ReflectHelper.hookBefore(module, "${id}_win_ctrl_$helperName", m) { chain ->
                        clampBeforeUpdateViewLayout(chain.getArg(0))
                    }?.let { count++ }
                }
            }
        }

        // Pre-size lp.height BEFORE attach$1 calls windowManager.addView(windowView, lp),
        // then immediately refresh after addView + lpChanged.copyFrom(lp).
        val attachJobCls = ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.dynamicisland.window.DynamicIslandWindowController\$attach\$1"
        )
        if (attachJobCls != null) {
            ReflectHelper.findMethodExactOrR8(attachJobCls, "invokeSuspend", Any::class.java)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_win_ctrl_attach_done", m) { chain ->
                    val ctrl = ReflectHelper.getFieldValue<Any>(chain.thisObject, "this\$0")
                    if (ctrl != null) {
                        islandWindowControllerRef = WeakReference(ctrl)
                        val wv = ReflectHelper.getFieldValue<ViewGroup>(ctrl, "windowView")
                        if (wv != null) {
                            islandWindowViewRef = WeakReference(wv)
                            wv.setWillNotDraw(false)
                        }
                        val label = ReflectHelper.getFieldValue<Int>(chain.thisObject, "label") ?: 0
                        if (label == 0 && shouldShowAlwaysOn(ctrl, config)) {
                            val lp = ReflectHelper.getFieldValue<WindowManager.LayoutParams>(ctrl, "lp")
                            val minH = computeMinIdleWindowHeightPx(ctrl, config)
                            if (lp != null && lp.height < minH) {
                                lp.height = minH
                            }
                            if (wv != null && wv.visibility != View.VISIBLE) {
                                wv.visibility = View.VISIBLE
                            }
                        }
                    }
                    val res = chain.proceed()
                    if (ctrl != null) {
                        recordDiag("attach\$1 done -> refresh")
                        refreshNativeIslandWindow(config)
                        mainHandler.postDelayed({ refreshNativeIslandWindow(config) }, 250L)
                    }
                    res
                }?.let { count++ }
            }
        }

        // --- Non-inlinable BaseContinuationImpl.invokeSuspend hooks on HyperOS 4's reactive Flow lambdas ---
        // 1. DynamicIslandWindowStateInteractor$visible$1.invokeSuspend(Object): drives StateFlow<Boolean> visible
        val visibleLambdaCls = ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.dynamicisland.window.domain.interactor.DynamicIslandWindowStateInteractor\$visible\$1"
        )
        if (visibleLambdaCls != null) {
            ReflectHelper.findMethodExactOrR8(visibleLambdaCls, "invokeSuspend", Any::class.java)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_interactor_visible_lambda", m) { chain ->
                    val natural = chain.proceed()
                    val naturalBool = natural as? Boolean ?: false
                    if (!naturalBool && shouldShowAlwaysOn(islandWindowControllerRef?.get(), config)) {
                        return@hookSafe java.lang.Boolean.TRUE
                    }
                    natural
                }?.let { count++ }
            }
        }

        // 2. DynamicIslandWindowController$listenForVisibility$1$1.invokeSuspend(Object): combine transform -> Int
        val visTransformCls = ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.dynamicisland.window.DynamicIslandWindowController\$listenForVisibility\$1\$1"
        )
        if (visTransformCls != null) {
            ReflectHelper.findMethodExactOrR8(visTransformCls, "invokeSuspend", Any::class.java)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_win_vis_transform", m) { chain ->
                    val res = chain.proceed()
                    val naturalVis = (res as? Number)?.toInt() ?: View.INVISIBLE
                    lastNaturalVisibility = naturalVis
                    val ctrl = islandWindowControllerRef?.get()
                    if (naturalVis != View.VISIBLE && shouldShowAlwaysOn(ctrl, config)) {
                        if (naturalVis == View.INVISIBLE && ctrl != null) {
                            val wv = ReflectHelper.getFieldValue<Any>(ctrl, "windowView")
                            val coord = ReflectHelper.invokeMethod(wv, "getEventCoordinator")
                            ReflectHelper.invokeMethod(coord, "stopSwipe")
                        }
                        return@hookSafe Integer.valueOf(View.VISIBLE)
                    }
                    res
                }?.let { count++ }
            }
        }

        // 3. DynamicIslandWindowController$listenForWindowHeight$1$1.invokeSuspend(Object): combine transform -> Int
        val heightTransformCls = ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.dynamicisland.window.DynamicIslandWindowController\$listenForWindowHeight\$1\$1"
        )
        if (heightTransformCls != null) {
            ReflectHelper.findMethodExactOrR8(heightTransformCls, "invokeSuspend", Any::class.java)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_win_height_transform", m) { chain ->
                    val res = chain.proceed()
                    val naturalHeight = (res as? Number)?.toInt() ?: 0
                    lastNaturalHeight = naturalHeight
                    val ctrl = islandWindowControllerRef?.get()
                    if (shouldShowAlwaysOn(ctrl, config)) {
                        val minH = computeMinIdleWindowHeightPx(ctrl, config)
                        if (naturalHeight < minH) {
                            return@hookSafe Integer.valueOf(minH)
                        }
                    }
                    res
                }?.let { count++ }
            }
        }

        // 4. FlowCollector.emit(int/Object, Continuation) hooks on $1$2 (hook BOTH primitive & bridge overloads)
        val visEmitterCls = ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.dynamicisland.window.DynamicIslandWindowController\$listenForVisibility\$1\$2"
        )
        if (visEmitterCls != null) {
            val emitMethods = visEmitterCls.declaredMethods.filter {
                it.name == "emit" && it.parameterCount == 2
            }
            for ((idx, emitMethod) in emitMethods.withIndex()) {
                ReflectHelper.hookSafe(module, "${id}_win_vis_emit_$idx", emitMethod) { chain ->
                    val naturalVis = (chain.getArg(0) as? Number)?.toInt() ?: View.INVISIBLE
                    val ctrl = ReflectHelper.getFieldValue<Any>(chain.thisObject, "this\$0")
                    if (ctrl != null) {
                        islandWindowControllerRef = WeakReference(ctrl)
                    }
                    if (naturalVis != View.VISIBLE && shouldShowAlwaysOn(ctrl, config)) {
                        lastNaturalVisibility = naturalVis
                        val args = chain.args.toTypedArray()
                        args[0] = View.VISIBLE
                        return@hookSafe chain.proceed(args)
                    }
                    chain.proceed()
                }?.let { count++ }
            }
        }

        val heightEmitterCls = ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.dynamicisland.window.DynamicIslandWindowController\$listenForWindowHeight\$1\$2"
        )
        if (heightEmitterCls != null) {
            val emitMethods = heightEmitterCls.declaredMethods.filter {
                it.name == "emit" && it.parameterCount == 2
            }
            for ((idx, emitMethod) in emitMethods.withIndex()) {
                ReflectHelper.hookSafe(module, "${id}_win_height_emit_$idx", emitMethod) { chain ->
                    val naturalHeight = (chain.getArg(0) as? Number)?.toInt() ?: 0
                    val ctrl = ReflectHelper.getFieldValue<Any>(chain.thisObject, "this\$0")
                    if (ctrl != null) {
                        islandWindowControllerRef = WeakReference(ctrl)
                    }
                    if (shouldShowAlwaysOn(ctrl, config)) {
                        val minH = computeMinIdleWindowHeightPx(ctrl, config)
                        if (naturalHeight < minH) {
                            lastNaturalHeight = naturalHeight
                            val args = chain.args.toTypedArray()
                            args[0] = minH
                            return@hookSafe chain.proceed(args)
                        }
                    }
                    chain.proceed()
                }?.let { count++ }
            }
        }

        // Draw idle always-on capsule on DynamicIslandWindowView BEFORE real child island views draw
        val windowViewCls = ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.dynamicisland.window.DynamicIslandWindowView",
            module
        )
        if (windowViewCls != null) {
            ReflectHelper.findMethodExactOrR8(windowViewCls, "onAttachedToWindow")?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_win_view_attach", m) { chain, _ ->
                    val wv = chain.thisObject as? ViewGroup ?: return@hookAfter
                    islandWindowViewRef = WeakReference(wv)
                    attachWindowViewInvalidator(wv)
                    recordDiag("winView.onAttachedToWindow")
                    mainHandler.post { refreshNativeIslandWindow(config) }
                    mainHandler.postDelayed({ refreshNativeIslandWindow(config) }, 300L)
                }?.let { count++ }
            }

            ReflectHelper.findMethodExactOrR8(windowViewCls, "onConfigChanged", Configuration::class.java)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_win_view_config", m) { chain, _ ->
                    val wv = chain.thisObject as? ViewGroup ?: return@hookAfter
                    islandWindowViewRef = WeakReference(wv)
                    mainHandler.post { refreshNativeIslandWindow(config) }
                }?.let { count++ }
            }

            ReflectHelper.findMethodExactOrR8(windowViewCls, "dispatchDraw", Canvas::class.java)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_win_view_draw", m) { chain ->
                    val wv = chain.thisObject as? ViewGroup
                    val canvas = chain.getArg(0) as? Canvas
                    if (wv != null && canvas != null && shouldShowAlwaysOnForView(wv, config)) {
                        val rect = computePillRect(wv, config)
                        if (rect != null) {
                            if (firstDrawLogged.compareAndSet(false, true)) {
                                recordDiag("dispatchDraw pill rect=$rect view=${wv.width}x${wv.height}")
                            }
                            islandBounce.applyTo(rect)
                            val radius = rect.height() * 0.5f
                            canvas.drawRoundRect(rect, radius, radius, fillPaint)
                            val strokeW = (wv.resources.displayMetrics.density * 0.5f).coerceAtLeast(1f)
                            rimPaint.strokeWidth = strokeW
                            val half = strokeW * 0.5f
                            drawRect.set(rect.left + half, rect.top + half, rect.right - half, rect.bottom - half)
                            val innerRadius = (drawRect.height() * 0.5f).coerceAtLeast(0f)
                            canvas.drawRoundRect(drawRect, innerRadius, innerRadius, rimPaint)
                        }
                    }
                    chain.proceed()
                }?.let { count++ }
            }
        }

        // React immediately to Screen On/Off and AOD transitions to protect OLED screens
        val windowStateCls = ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.dynamicisland.window.DynamicIslandWindowState"
        )
        if (windowStateCls != null) {
            for (setter in listOf("setDeviceInteractive", "setAodOn", "setFullAodOn")) {
                ReflectHelper.findMethodExactOrR8(
                    windowStateCls,
                    setter,
                    Boolean::class.javaPrimitiveType!!
                )?.let { m ->
                    ReflectHelper.hookAfter(module, "${id}_state_$setter", m) { _, _ ->
                        refreshNativeIslandWindow(config)
                    }?.let { count++ }
                }
            }
        }

        // Align HyperOS 4's native spring-morph start/end cutout bounds with our exact always-on pill!
        val coordCalcCls = ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.dynamicisland.anim.ui.animator.IslandCoordinateCalculator"
        )
        if (coordCalcCls != null) {
            val hookCoord: (String, (RectF) -> Float) -> Unit = { methodName, selector ->
                ReflectHelper.findMethodExactOrR8(coordCalcCls, methodName)?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_coord_$methodName", m) { chain ->
                        if (config.moduleEnabled && config.statusBar.islandAlwaysOn) {
                            val wv = ReflectHelper.getFieldValue<ViewGroup>(chain.thisObject, "windowView")
                            if (wv != null && isMainPortraitDisplay(wv)) {
                                computePillRect(wv, config)?.let { rect ->
                                    return@hookSafe selector(rect)
                                }
                            }
                        }
                        chain.proceed()
                    }?.let { count++ }
                }
            }
            hookCoord("getCutoutStart") { it.left }
            hookCoord("getCutoutEnd") { it.right }
            hookCoord("getCutoutTop") { it.top }
            hookCoord("getCutoutBottom") { it.bottom }
        }

        HookLogger.info(
            module,
            "plugin_hooks_installed",
            "plugin=miui.systemui.plugin hooks=$count"
        )
        recordDiag("plugin_hooks_installed hooks=$count alwaysOn=${config.statusBar.islandAlwaysOn}")
    }

    private fun ensureNativeIslandViewCreated(
        module: XposedModule,
        config: HookConfigStore,
        delayMs: Long = 0L
    ) {
        if (!config.moduleEnabled || !config.statusBar.islandAlwaysOn) return
        val creator = islandWindowViewCreatorRef?.get() ?: return
        val existing = ReflectHelper.invokeMethod(creator, "getWindowView") as? ViewGroup
        if (existing != null) {
            islandWindowViewRef = WeakReference(existing)
            if (islandWindowControllerRef?.get() == null) {
                resolveControllerFromWindowView(existing)?.let {
                    islandWindowControllerRef = WeakReference(it)
                }
            }
            refreshNativeIslandWindow(config)
            return
        }
        if (!eagerCreateScheduled.compareAndSet(false, true)) return
        val task = Runnable {
            eagerCreateScheduled.set(false)
            if (!config.moduleEnabled || !config.statusBar.islandAlwaysOn) return@Runnable
            val curCreator = islandWindowViewCreatorRef?.get() ?: return@Runnable
            val curView = ReflectHelper.invokeMethod(curCreator, "getWindowView") as? ViewGroup
            if (curView == null) {
                runCatching {
                    ReflectHelper.invokeMethod(curCreator, "createView")
                    recordDiag("eager createView() executed")
                    HookLogger.info(module, "island_eager_create_view", "trigger=always_on")
                }.onFailure { t ->
                    recordDiag("eager createView() err=${t.javaClass.simpleName}:${t.message}")
                }
            }
            (ReflectHelper.invokeMethod(curCreator, "getWindowView") as? ViewGroup)?.let { wv ->
                islandWindowViewRef = WeakReference(wv)
                resolveControllerFromWindowView(wv)?.let {
                    islandWindowControllerRef = WeakReference(it)
                }
                refreshNativeIslandWindow(config)
            }
        }
        if (delayMs > 0L) {
            mainHandler.postDelayed(task, delayMs)
        } else {
            mainHandler.post(task)
        }
    }

    private fun refreshNativeIslandWindow(config: HookConfigStore) {
        mainHandler.post {
            val wv = islandWindowViewRef?.get()
                ?: ReflectHelper.getFieldValue<ViewGroup>(islandWindowControllerRef?.get(), "windowView")
                ?: (ReflectHelper.invokeMethod(islandWindowViewCreatorRef?.get(), "getWindowView") as? ViewGroup)?.also {
                    islandWindowViewRef = WeakReference(it)
                }
                ?: return@post
            val ctrl = islandWindowControllerRef?.get()
                ?: resolveControllerFromWindowView(wv)?.also {
                    islandWindowControllerRef = WeakReference(it)
                }

            runCatching {
                attachWindowViewInvalidator(wv, config)
                val show = shouldShowAlwaysOn(ctrl, config)
                val wasApplied = alwaysOnApplied
                alwaysOnApplied = show
                val fallbackVis = if (lastNaturalHeight > 0) View.VISIBLE else View.INVISIBLE
                val targetVis = if (show) View.VISIBLE else fallbackVis
                var changed = show || wasApplied
                if (wv.visibility != targetVis) {
                    wv.visibility = targetVis
                    changed = true
                }
                if (ctrl != null) {
                    val lp = ReflectHelper.getFieldValue<WindowManager.LayoutParams>(ctrl, "lp")
                    val lpChanged = ReflectHelper.getFieldValue<WindowManager.LayoutParams>(ctrl, "lpChanged")
                    val wm = ReflectHelper.getFieldValue<WindowManager>(ctrl, "windowManager")
                    val targetHeight = if (show) {
                        maxOf(lastNaturalHeight, computeMinIdleWindowHeightPx(ctrl, config))
                    } else {
                        lastNaturalHeight
                    }
                    if (lpChanged != null && (lp == null || lpChanged.type == lp.type)) {
                        lpChanged.height = targetHeight
                    }
                    if (lp != null && lp.height != targetHeight) {
                        lp.height = targetHeight
                        changed = true
                        if (wv.isAttachedToWindow && wm != null) {
                            wm.updateViewLayout(wv, lp)
                        }
                    } else if (wv.isAttachedToWindow && lp != null && wm != null && show && wv.height < targetHeight) {
                        wm.updateViewLayout(wv, lp)
                    }
                }
                // Nothing to show and nothing changed: skip the relayout and the log line.
                if (!changed) return@runCatching
                wv.requestLayout()
                wv.invalidate()
                val diag = "refresh show=$show attached=${wv.isAttachedToWindow} vis=${wv.visibility} " +
                    "size=${wv.width}x${wv.height} lpH=${
                        ReflectHelper.getFieldValue<WindowManager.LayoutParams>(ctrl, "lp")?.height
                    }"
                if (diag != lastRefreshDiag) {
                    lastRefreshDiag = diag
                    recordDiag(diag)
                }
            }.onFailure { t ->
                recordDiag("refresh err=${t.javaClass.simpleName}:${t.message}")
            }
        }
    }

    private fun dumpDiagnostics(pw: PrintWriter, module: XposedModule, config: HookConfigStore) {
        if (config.moduleEnabled && config.statusBar.islandAlwaysOn && islandWindowViewRef?.get() == null) {
            mainHandler.post { probeFromPluginController(module, config) }
        }
        val sb = config.statusBar
        val ctrl = islandWindowControllerRef?.get()
        val wv = islandWindowViewRef?.get()
            ?: ReflectHelper.getFieldValue<ViewGroup>(ctrl, "windowView")
        val lp = ReflectHelper.getFieldValue<WindowManager.LayoutParams>(ctrl, "lp")
        val lpChanged = ReflectHelper.getFieldValue<WindowManager.LayoutParams>(ctrl, "lpChanged")
        val state = ReflectHelper.getFieldValue<Any>(ctrl, "dynamicIslandWindowState")
            ?: wv?.let(::resolveWindowStateFromView)
        pw.println("  --- [HyperGO_DI] ---")
        pw.println(
            "  config: remoteBound=${config.isRemoteBound} moduleEnabled=${config.moduleEnabled} alwaysOn=${sb.islandAlwaysOn} " +
                "w=${sb.islandAlwaysOnWidthDp}dp h=${sb.islandAlwaysOnHeightDp}dp top=${sb.islandAlwaysOnTopMarginDp}dp"
        )
        pw.println(
            "  refs: pluginHooked=${pluginHooked.get()} diPluginCtrl=${diPluginControllerRef?.get() != null} " +
                "creator=${islandWindowViewCreatorRef?.get() != null} winCtrl=${ctrl != null} winView=${wv != null}"
        )
        if (wv != null) {
            val rect = runCatching { computePillRect(wv, config) }.getOrNull()
            pw.println(
                "  winView: attached=${wv.isAttachedToWindow} vis=${wv.visibility} size=${wv.width}x${wv.height} " +
                    "willNotDraw=${wv.willNotDraw()} display=${wv.display?.displayId} dispState=${wv.display?.state} " +
                    "orient=${wv.context?.resources?.configuration?.orientation} pillRect=$rect"
            )
        }
        pw.println(
            "  layout: lpH=${lp?.height} lpChangedH=${lpChanged?.height} " +
                "naturalVis=$lastNaturalVisibility naturalH=$lastNaturalHeight firstDraw=${firstDrawLogged.get()}"
        )
        val phoneSnapshot = synchronized(phoneStatusBarViews) { phoneStatusBarViews.toList() }
        val kgSnapshot = synchronized(keyguardStatusBarViews) { keyguardStatusBarViews.toList() }
        for (psb in phoneSnapshot) {
            val cs = ReflectHelper.getFieldValue<View>(psb, "mCutoutSpace")
            pw.println(
                "  phoneSb: attached=${psb.isAttachedToWindow} vis=${psb.visibility} " +
                    "cutoutVis=${cs?.visibility} cutoutW=${cs?.layoutParams?.width}"
            )
        }
        for (kgsb in kgSnapshot) {
            val cs = ReflectHelper.getFieldValue<View>(kgsb, "mCutoutSpace")
            val ls = ReflectHelper.getFieldValue<View>(kgsb, "mKeyguardLeftSide")
            val cl = ReflectHelper.getFieldValue<View>(kgsb, "mCarrierTextLayout")
            pw.println(
                "  keyguardSb: attached=${kgsb.isAttachedToWindow} vis=${kgsb.visibility} " +
                    "cutoutVis=${cs?.visibility} cutoutW=${cs?.layoutParams?.width} " +
                    "leftSideW=${ls?.width} carrierW=${cl?.width}"
            )
        }
        val pmInteractive = (wv?.context?.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive
        if (state != null) {
            val inter = ReflectHelper.invokeMethod(state, "isDeviceInteractive")
            val aodSetting = ReflectHelper.invokeMethod(state, "isAodOn")
            val fullAodSetting = ReflectHelper.invokeMethod(state, "isFullAodOn")
            val tiny = ReflectHelper.invokeMethod(state, "isTinyScreen")
            pw.println(
                "  state: pmInteractive=$pmInteractive stateInteractive=$inter aodSetting=$aodSetting " +
                    "fullAodSetting=$fullAodSetting tiny=$tiny shouldShow=${shouldShowAlwaysOn(ctrl, config)}"
            )
        } else {
            pw.println("  state: pmInteractive=$pmInteractive state=null shouldShow=${shouldShowAlwaysOn(ctrl, config)}")
        }
        pw.println("  events (${diagRing.size}):")
        for (line in diagRing) {
            pw.println("    $line")
        }
    }

    private fun shouldShowAlwaysOn(controller: Any?, config: HookConfigStore): Boolean {
        if (!config.moduleEnabled || !config.statusBar.islandAlwaysOn) return false
        val wv = islandWindowViewRef?.get()
            ?: ReflectHelper.getFieldValue<ViewGroup>(controller, "windowView")
        if (wv != null && !isMainPortraitDisplay(wv)) return false
        val state = ReflectHelper.getFieldValue<Any>(controller, "dynamicIslandWindowState")
            ?: wv?.let(::resolveWindowStateFromView)
        return isWindowStateVisibleForIdlePill(wv, state)
    }

    private fun shouldShowAlwaysOnForView(windowView: ViewGroup, config: HookConfigStore): Boolean {
        if (!config.moduleEnabled || !config.statusBar.islandAlwaysOn) return false
        if (!isMainPortraitDisplay(windowView)) return false
        val ctrl = islandWindowControllerRef?.get()
        val state = ReflectHelper.getFieldValue<Any>(ctrl, "dynamicIslandWindowState")
            ?: resolveWindowStateFromView(windowView)
        return isWindowStateVisibleForIdlePill(windowView, state)
    }

    private fun resolveControllerFromWindowView(windowView: ViewGroup): Any? {
        val comp = ReflectHelper.invokeMethod(windowView, "getViewComponent") ?: return null
        val startables = ReflectHelper.invokeMethod(comp, "getStartables") as? Map<*, *> ?: return null
        return startables.values.firstOrNull {
            it?.javaClass?.name == "miui.systemui.dynamicisland.window.DynamicIslandWindowController"
        }
    }

    private fun resolveWindowStateFromView(windowView: ViewGroup): Any? {
        val viewCtrl = ReflectHelper.invokeMethod(windowView, "getWindowViewController") ?: return null
        return ReflectHelper.invokeMethod(viewCtrl, "getWindowState")
    }

    /**
     * NOTE: On HyperOS 4, `DynamicIslandWindowState.isAodOn()` and `isFullAodOn()` reflect whether the user
     * enabled the AOD / Full-Screen AOD toggles in System Settings (staying `true` even while the screen is awake!).
     * Actual screen-awake vs Doze/AOD/Off state is governed by `PowerManager.isInteractive` and `Display.state == STATE_ON`.
     */
    private fun isWindowStateVisibleForIdlePill(windowView: ViewGroup?, state: Any?): Boolean {
        val tinyScreen = (ReflectHelper.invokeMethod(state, "isTinyScreen") as? Boolean) ?: false
        if (tinyScreen) return false
        val pm = windowView?.context?.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm != null && !pm.isInteractive) return false
        val displayState = windowView?.display?.state
        if (displayState != null && displayState != Display.STATE_ON) return false
        if (pm == null && state != null) {
            val interactive = ReflectHelper.invokeMethod(state, "isDeviceInteractive") as? Boolean ?: true
            if (!interactive) return false
        }
        return true
    }

    private fun isMainPortraitDisplay(view: View): Boolean {
        val ctx = view.context ?: return false
        if (ctx.resources.configuration.orientation != Configuration.ORIENTATION_PORTRAIT) return false
        val displayId = view.display?.displayId ?: Display.DEFAULT_DISPLAY
        if (displayId != Display.DEFAULT_DISPLAY) return false
        if (isFlipTinyScreen(ctx)) return false
        return true
    }

    private fun isFlipTinyScreen(ctx: Context): Boolean {
        val cl = hostClassLoaderRef?.get() ?: ctx.classLoader ?: return false
        val miuiConfigsCls = ReflectHelper.loadClassOrNull(cl, "com.miui.utils.configs.MiuiConfigs") ?: return false
        return (ReflectHelper.invokeStaticMethod(miuiConfigsCls, "isFlipTinyScreen", ctx) as? Boolean) ?: false
    }

    private fun computePillRect(windowView: ViewGroup, config: HookConfigStore): RectF? {
        val ctx = windowView.context ?: return null
        val sb = config.statusBar
        val viewWidth = windowView.width.takeIf { it > 0 } ?: ctx.resources.displayMetrics.widthPixels
        if (viewWidth <= 0) return null

        val pillW = ReflectHelper.dpToPx(ctx, sb.islandAlwaysOnWidthDp.toFloat()).toFloat()
        val pillH = ReflectHelper.dpToPx(ctx, sb.islandAlwaysOnHeightDp.toFloat()).toFloat()
        val extraTop = ReflectHelper.dpToPx(ctx, sb.islandAlwaysOnTopMarginDp.toFloat()).toFloat()

        val centerY = resolveNativeCutoutCenterY(windowView, pillH)
        val top = (centerY - pillH * 0.5f + extraTop).coerceAtLeast(0f)
        val left = (viewWidth - pillW) * 0.5f
        return RectF(left, top, left + pillW, top + pillH)
    }

    private fun resolveNativeCutoutCenterY(windowView: ViewGroup, pillH: Float): Float {
        // 1. Prefer HyperOS 4's exact native DynamicIsland cutoutY
        val viewCtrl = ReflectHelper.invokeMethod(windowView, "getWindowViewController")
        val nativeY = (ReflectHelper.invokeMethod(viewCtrl, "getCutoutY") as? Number)?.toFloat() ?: 0f
        if (nativeY > 4f) return nativeY

        // 2. Fallback to physical DisplayCutout top bounding rect center
        val topRect = runCatching { windowView.rootWindowInsets?.displayCutout?.boundingRectTop }.getOrNull()
        if (topRect != null && !topRect.isEmpty) {
            return topRect.exactCenterY()
        }

        // 3. Final fallback: status bar vertical center
        val ctx = windowView.context
        val resId = ctx.resources.getIdentifier("status_bar_height", "dimen", "android")
        val sbH = if (resId > 0) ctx.resources.getDimensionPixelSize(resId).toFloat() else pillH + 16f
        return sbH * 0.5f
    }

    private fun computeMinIdleWindowHeightPx(controller: Any?, config: HookConfigStore): Int {
        val wv = islandWindowViewRef?.get()
            ?: ReflectHelper.getFieldValue<ViewGroup>(controller, "windowView")
            ?: return 180
        val ctx = wv.context ?: return 180
        val rect = computePillRect(wv, config)
        return if (rect != null) {
            ceil(rect.bottom + ReflectHelper.dpToPx(ctx, 12f)).toInt()
        } else {
            ReflectHelper.dpToPx(ctx, 64f)
        }
    }

    private inline fun runOnUiImmediate(view: View, crossinline block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runCatching { block() }
        } else {
            view.post { runCatching { block() } }
        }
    }

    private fun syncAllStatusBarCutoutSpaces(config: HookConfigStore) {
        mainHandler.post {
            val phoneViews = synchronized(phoneStatusBarViews) { phoneStatusBarViews.toList() }
            for (vg in phoneViews) {
                runCatching { updatePhoneStatusBarCutoutSpace(vg, config) }
            }
            val kgViews = synchronized(keyguardStatusBarViews) { keyguardStatusBarViews.toList() }
            for (vg in kgViews) {
                runCatching { updateKeyguardStatusBarCutoutSpace(vg, config) }
            }
        }
    }

    /**
     * Computes the exact width `mCutoutSpace` must reserve so that a child centered in `cutoutSpace.parent`
     * (via `RelativeLayout.CENTER_IN_PARENT` on Lockscreen or equal `weight = 1f` containers on Home status bar)
     * clears `[pillLeft - sideGap, pillRight + sideGap]` in screen coordinates even when privacy-dot padding
     * makes `parent.paddingLeft != parent.paddingRight`.
     */
    private fun computeReservedCutoutWidthPx(
        statusBarView: ViewGroup,
        cutoutSpace: View,
        naturalWidthPx: Int,
        config: HookConfigStore
    ): Int {
        val ctx = statusBarView.context
        val sb = config.statusBar
        val pillWidthPx = ReflectHelper.dpToPx(ctx, sb.islandAlwaysOnWidthDp.toFloat())
        val sideGapPx = ReflectHelper.dpToPx(ctx, 6f)
        val parent = cutoutSpace.parent as? View
        val asymmetryPx = if (parent != null) abs(parent.paddingLeft - parent.paddingRight) else 0
        return maxOf(naturalWidthPx.coerceAtLeast(0), pillWidthPx + sideGapPx * 2 + asymmetryPx)
    }

    private fun computeNaturalTopCutoutWidthPx(statusBarView: ViewGroup): Pair<Boolean, Int> {
        val displayCutout = ReflectHelper.getFieldValue<DisplayCutout>(statusBarView, "mDisplayCutout")
            ?: runCatching { statusBarView.rootWindowInsets?.displayCutout }.getOrNull()
            ?: return false to 0
        val topRect = runCatching { displayCutout.boundingRectTop }.getOrNull()
        if (topRect == null || topRect.isEmpty) {
            return false to 0
        }
        val nudge = ReflectHelper.getFieldValue<Int>(statusBarView, "mCutoutSideNudge") ?: 0
        val naturalWidth = (topRect.width() - nudge * 2).coerceAtLeast(0)
        return (naturalWidth > 0) to naturalWidth
    }

    private fun updatePhoneStatusBarCutoutSpace(statusBarView: ViewGroup, config: HookConfigStore) {
        statusBarView.context ?: return
        statusBarView.findViewWithTag<View>(LEGACY_PILL_TAG)?.let { old ->
            statusBarView.removeView(old)
        }
        val cutoutSpace = ReflectHelper.getFieldValue<View>(statusBarView, "mCutoutSpace") ?: return
        if (cutoutSpace.visibility != View.VISIBLE) return
        val lp = cutoutSpace.layoutParams ?: return

        val (_, naturalWidth) = computeNaturalTopCutoutWidthPx(statusBarView)
        val shouldReserve = config.moduleEnabled &&
            config.statusBar.islandAlwaysOn &&
            isMainPortraitDisplay(statusBarView)

        val targetWidth = if (shouldReserve) {
            computeReservedCutoutWidthPx(statusBarView, cutoutSpace, naturalWidth, config)
        } else {
            naturalWidth.takeIf { it > 0 } ?: return
        }
        if (lp.width != targetWidth) {
            lp.width = targetWidth
            cutoutSpace.layoutParams = lp
            (cutoutSpace.parent as? View)?.requestLayout()
        }
    }

    /**
     * Reserves matching center cutout width on `MiuiKeyguardStatusBarView` (`keyguard_status_bar.xml`),
     * where `mKeyguardLeftSide` (`R.id.keyguard_status_bar_left_side`, hosting `MiuiCarrierTextLayout`,
     * `MiuiClock`, and `mAlarmLayout`) is anchored `START_OF R.id.cutout_space_view` and
     * `mStatusIconArea` (`R.id.status_icon_area`) is anchored `END_OF R.id.cutout_space_view`.
     */
    private fun updateKeyguardStatusBarCutoutSpace(keyguardStatusBarView: ViewGroup, config: HookConfigStore) {
        keyguardStatusBarView.context ?: return
        val cutoutSpace = ReflectHelper.getFieldValue<View>(keyguardStatusBarView, "mCutoutSpace") ?: return
        val lp = cutoutSpace.layoutParams as? RelativeLayout.LayoutParams ?: return
        val keyguardLeftSide = ReflectHelper.getFieldValue<View>(keyguardStatusBarView, "mKeyguardLeftSide")
        val statusIconArea = ReflectHelper.getFieldValue<View>(keyguardStatusBarView, "mStatusIconArea")

        val insetsProvider = ReflectHelper.getFieldValue<Any>(keyguardStatusBarView, "mInsetsProvider")
        val hasCornerCutout = (ReflectHelper.invokeMethod(insetsProvider, "currentRotationHasCornerCutout") as? Boolean)
            ?: false
        val (rawHasTop, rawNaturalWidth) = computeNaturalTopCutoutWidthPx(keyguardStatusBarView)
        val hasNaturalTopCutout = rawHasTop && !hasCornerCutout
        val naturalWidth = if (hasNaturalTopCutout) rawNaturalWidth else 0

        val shouldReserve = config.moduleEnabled &&
            config.statusBar.islandAlwaysOn &&
            isMainPortraitDisplay(keyguardStatusBarView)

        var layoutChanged = false

        if (shouldReserve) {
            val targetWidth = computeReservedCutoutWidthPx(keyguardStatusBarView, cutoutSpace, naturalWidth, config)
            if (cutoutSpace.visibility != View.VISIBLE) {
                cutoutSpace.visibility = View.VISIBLE
                layoutChanged = true
            }
            if (lp.getRule(RelativeLayout.CENTER_IN_PARENT) == 0) {
                lp.addRule(RelativeLayout.CENTER_IN_PARENT)
                layoutChanged = true
            }
            if (lp.height == 0) {
                lp.height = ViewGroup.LayoutParams.MATCH_PARENT
                layoutChanged = true
            }
            if (lp.width != targetWidth) {
                lp.width = targetWidth
                layoutChanged = true
            }
            if (cutoutSpace.id != View.NO_ID) {
                (keyguardLeftSide?.layoutParams as? RelativeLayout.LayoutParams)?.let { leftLp ->
                    if (leftLp.getRule(RelativeLayout.START_OF) != cutoutSpace.id) {
                        leftLp.addRule(RelativeLayout.START_OF, cutoutSpace.id)
                        keyguardLeftSide.layoutParams = leftLp
                        layoutChanged = true
                    }
                }
                (statusIconArea?.layoutParams as? RelativeLayout.LayoutParams)?.let { rightLp ->
                    if (rightLp.getRule(RelativeLayout.END_OF) != cutoutSpace.id) {
                        rightLp.addRule(RelativeLayout.END_OF, cutoutSpace.id)
                        rightLp.width = ViewGroup.LayoutParams.MATCH_PARENT
                        rightLp.marginStart = 0
                        statusIconArea.layoutParams = rightLp
                        layoutChanged = true
                    }
                }
            }
            if (layoutChanged) {
                cutoutSpace.layoutParams = lp
                invalidateKeyguardCarrierMeasureCache(keyguardStatusBarView)
            }
        } else if (hasNaturalTopCutout) {
            if (cutoutSpace.visibility != View.VISIBLE) {
                cutoutSpace.visibility = View.VISIBLE
                layoutChanged = true
            }
            if (naturalWidth > 0 && lp.width != naturalWidth) {
                lp.width = naturalWidth
                layoutChanged = true
            }
            if (layoutChanged) {
                cutoutSpace.layoutParams = lp
                invalidateKeyguardCarrierMeasureCache(keyguardStatusBarView)
            }
        } else {
            if (cutoutSpace.visibility != View.GONE || lp.width != 0) {
                cutoutSpace.visibility = View.GONE
                lp.width = 0
                cutoutSpace.layoutParams = lp
                layoutChanged = true
            }
            (keyguardLeftSide?.layoutParams as? RelativeLayout.LayoutParams)?.let { leftLp ->
                if (leftLp.getRule(RelativeLayout.START_OF) != 0) {
                    leftLp.removeRule(RelativeLayout.START_OF)
                    keyguardLeftSide.layoutParams = leftLp
                    layoutChanged = true
                }
            }
            if (keyguardLeftSide != null && keyguardLeftSide.id != View.NO_ID) {
                (statusIconArea?.layoutParams as? RelativeLayout.LayoutParams)?.let { rightLp ->
                    if (rightLp.getRule(RelativeLayout.END_OF) != keyguardLeftSide.id) {
                        rightLp.addRule(RelativeLayout.END_OF, keyguardLeftSide.id)
                        statusIconArea.layoutParams = rightLp
                        layoutChanged = true
                    }
                }
            }
            if (layoutChanged) {
                invalidateKeyguardCarrierMeasureCache(keyguardStatusBarView)
            }
        }
    }

    /**
     * Clears `MiuiCarrierTextLayout.lastMaxWidth` (`int[2]`) and requests re-measurement of the
     * Lockscreen left carrier/clock hierarchy so dual-SIM `ControlCenterCarrierText` children
     * immediately recalculate their per-slot `maxWidth` and marquee cleanly within the new bounds.
     */
    private fun invalidateKeyguardCarrierMeasureCache(keyguardStatusBarView: ViewGroup) {
        val carrierLayout = ReflectHelper.getFieldValue<View>(keyguardStatusBarView, "mCarrierTextLayout")
        if (carrierLayout != null) {
            ReflectHelper.getFieldValue<IntArray>(carrierLayout, "lastMaxWidth")?.fill(0)
            carrierLayout.requestLayout()
        }
        ReflectHelper.getFieldValue<View>(keyguardStatusBarView, "mLeftFrame")?.requestLayout()
        ReflectHelper.getFieldValue<View>(keyguardStatusBarView, "mKeyguardLeftSide")?.requestLayout()
        (ReflectHelper.getFieldValue<View>(keyguardStatusBarView, "mKeyguardStatusBarContent") ?: keyguardStatusBarView)
            .requestLayout()
    }

    companion object {
        private const val DIAG_TAG = "HyperGO_DI"
        private const val LEGACY_PILL_TAG = "hypergo_always_on_island"
    }
}
