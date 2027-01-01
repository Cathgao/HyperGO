package com.eggfine.hypergo.hook.rules.gesture

import android.app.ActivityOptions
import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.*
import com.eggfine.hypergo.hook.rules.framework.LIGHT_LAUNCH_ACTION
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.concurrent.Executors

/** One main-display monitor for the corners, launcher index and temporary windows. */
class FlymeGestureStrategy : HookStrategy {
    override val id = "flyme_gestures"
    override val targetPackage = "com.android.systemui"
    override val helpers: List<Class<*>> get() = listOf(FlymeWindows::class.java, FlymeEdgeHandles::class.java, EdgeHandle::class.java, FlymePalette::class.java, FlymeAppList::class.java, FrontTask::class.java, HomeWallpaper::class.java)
    override fun isEnabled(config: HookConfigStore) = config.moduleEnabled

    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "HyperGO-shelf").apply { isDaemon = true } }
    private val edge = FlymeEdge()
    private val cornerClaim = CornerClaim()
    private lateinit var store: HookConfigStore
    private lateinit var loader: ClassLoader
    private lateinit var module: XposedModule
    private lateinit var windows: FlymeWindows
    private var context: Context? = null
    private var registered = false
    private var listening = false
    private var apps = FlymeApps.EMPTY
    @Volatile
    private var generation = 0
    private var configuration: Configuration? = null
    private val reloadLater = Runnable(::reload)

    /** The dark mode and the size of the display take the bar away only to make a new one. Windows at the side outlast that. */
    private val barGone = Runnable {
        if (GestureBars.current == null) {
            shutdown()
            context = null
        }
    }
    private var panel: FlymePalette? = null
    private var list: FlymeAppList? = null
    private val front by lazy { FrontTask(module, loader, main) { hide(false) } }
    private val wallpaper = HomeWallpaper(main, worker) { bright -> panel?.run { if (brightWallpaper != null) brightWallpaper = bright } }
    private var tracking = false
    private var allowSelection = false
    private var displayWidth = 0f
    private var displayHeight = 0f
    private var density = 1f
    private val cfg get() = store.system.flymeForButtons
    private val enabled get() = store.moduleEnabled && (cfg.windowLogic || cfg.panels || cfg.light)

    override fun install(module: XposedModule, classLoader: ClassLoader, config: HookConfigStore): List<XposedInterface.HookHandle> {
        store = config
        loader = classLoader
        this.module = module
        windows = FlymeWindows(module, loader, main, ::backZone, { cornerClaim.mark(SystemClock.uptimeMillis()) }) { cfg }
        val handles = mutableListOf<XposedInterface.HookHandle>()
        windows.install(handles)
        notificationHook(handles)
        GestureBars.openPanel = { kind ->
            val ctx = context
            if (enabled && ctx != null && usable(ctx) && apps.all.isNotEmpty()) {
                hide(true)
                val right = if (kind == FlymeEdge.Kind.CORNER) cfg.cornerSide == 2 else cfg.indexSide != 1
                show(ctx, kind, right, 0f, kind == FlymeEdge.Kind.INDEX && apps.onHome(ctx))
                tracking = false
            }
        }
        val handle = ReflectHelper.loadClassOrNull(loader, GestureBars.VIEW_CLASS, module) ?: return handles
        ReflectHelper.findMethodExactOrR8(handle, "onAttachedToWindow")?.takeIf { it.declaringClass == handle }?.let { method ->
            ReflectHelper.hookAfter(module, "${id}_attach", method) { chain, _ ->
                val bar = chain.thisObject as? View ?: return@hookAfter
                if (bar.display?.displayId != Display.DEFAULT_DISPLAY) return@hookAfter
                GestureBars.views += bar
                main.post {
                    if (bar.isAttachedToWindow) {
                        // The navigation bar may be backed by a 2019-only WindowContext.
                        // Panels have their own window type and must use a matching token.
                        if (context == null) {
                            val display = bar.display ?: return@post
                            context = runCatching {
                                bar.context.applicationContext.createWindowContext(display, PANEL_TYPE, null)
                            }.getOrElse { bar.context }
                        }
                        sync()
                    }
                }
            }?.let(handles::add)
        }
        ReflectHelper.findMethodExactOrR8(handle, "onDetachedFromWindow")?.takeIf { it.declaringClass == handle }?.let { method ->
            ReflectHelper.hookAfter(module, "${id}_detach", method) { _, _ ->
                main.removeCallbacks(barGone)
                main.postDelayed(barGone, NEW_BAR_MS)
            }?.let(handles::add)
        }
        config.observe({ it.flymeForButtons }) { main.post { sync() } }
        return handles
    }

    private val signals = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                LIGHT_LAUNCH_ACTION -> if (enabled && cfg.light) {
                    val task = intent.getIntExtra("task", -1)
                    val app = intent.getStringExtra("app") ?: return
                    if (task >= 0) windows.expect(app, task, intent.getBooleanExtra("free", false))
                }
                Intent.ACTION_SCREEN_OFF, CLOSE_DIALOGS -> {
                    if (intent.action == CLOSE_DIALOGS &&
                        cornerClaim.consumesClose(intent.getStringExtra("reason"), SystemClock.uptimeMillis())) return
                    hide(true)
                    windows.cancelTouch()
                }
                USER_SWITCHED -> { hide(true); windows.clear(); wallpaper.leave(); apps = FlymeApps.EMPTY; sync() }
                Intent.ACTION_CONFIGURATION_CHANGED -> {
                    hide(true)
                    val now = Configuration(context.resources.configuration)
                    val difference = configuration?.diff(now) ?: 0
                    configuration = now
                    // Turning the phone changes no app. A theme of HyperOS may not show up here at all, so nothing counts as one.
                    if (difference != 0 && difference and TURNED.inv() == 0) {
                        this@FlymeGestureStrategy.context?.let(::updateMetrics)
                        followHome(context)
                    } else reload()
                }
                Intent.ACTION_LOCALE_CHANGED -> { hide(true); reload() }
                // An update of an app sends several of them. The list of all apps stays open and is told of the new ones.
                else -> {
                    if (list == null) hide(true)
                    main.removeCallbacks(reloadLater)
                    main.postDelayed(reloadLater, PACKAGE_PAUSE_MS)
                }
            }
        }
    }

    private fun sync() {
        val ctx = context ?: return
        if (!enabled) return shutdown()
        hide(true)
        updateMetrics(ctx)
        if (cfg.panels && apps.all.isEmpty()) reload()
        if (!cfg.panels) { generation++; apps = FlymeApps.EMPTY }
        runCatching {
            if (cfg.index) wallpaper.watch(ctx) else wallpaper.leave()
            if (cfg.windowLogic) windows.attach(ctx)
            val listens = cfg.windowLogic || cfg.panels
            if (listens != listening) {
                GestureTouches.listen(id, loader, if (listens) ::touch else null)
                listening = listens
            }
            if (!registered) {
                val app = ctx.applicationContext
                app.registerReceiver(signals, IntentFilter().apply {
                    addAction(Intent.ACTION_SCREEN_OFF)
                    addAction(CLOSE_DIALOGS)
                    addAction(Intent.ACTION_LOCALE_CHANGED)
                    addAction(Intent.ACTION_CONFIGURATION_CHANGED)
                    addAction(USER_SWITCHED)
                    addAction(LIGHT_LAUNCH_ACTION)
                }, "android.permission.STATUS_BAR_SERVICE", main, Context.RECEIVER_NOT_EXPORTED)
                // LoadedApk requires the exact same scheduler for both filters of one receiver.
                registered = true
                app.registerReceiver(signals, IntentFilter().apply {
                    addAction(Intent.ACTION_PACKAGE_ADDED)
                    addAction(Intent.ACTION_PACKAGE_REMOVED)
                    addAction(Intent.ACTION_PACKAGE_CHANGED)
                    addDataScheme("package")
                }, null, main, Context.RECEIVER_NOT_EXPORTED)
            }
            if (!cfg.windowLogic) windows.clear() else windows.cancelTouch()
        }.onFailure {
            Log.w(TAG, "Gesture initialization failed", it)
            HookLogger.warn(module, "flyme_gestures_unavailable", "id=$id", it)
        }
    }

    private fun updateMetrics(ctx: Context) {
        val metrics = ctx.resources.displayMetrics
        val bounds = runCatching { ctx.getSystemService(WindowManager::class.java)?.maximumWindowMetrics?.bounds }.getOrNull()
        density = metrics.density
        displayWidth = (bounds?.width() ?: metrics.widthPixels) / density
        displayHeight = (bounds?.height() ?: metrics.heightPixels) / density
    }

    /** Nobody says so when another app becomes the home screen. */
    private fun followHome(context: Context) {
        if (!enabled || !cfg.panels || apps.all.isEmpty()) return
        val known = apps.home
        worker.execute {
            if (runCatching { FlymeApps.homeOf(context) }.getOrDefault(known) != known) main.post { reload() }
        }
    }

    private fun reload() {
        val window = context ?: return
        updateMetrics(window)
        val ctx = window.applicationContext ?: window
        if (!enabled || !cfg.panels) return
        val ticket = ++generation
        worker.execute {
            // Meanwhile somebody may have asked again.
            if (ticket != generation) return@execute
            val catalog = runCatching { FlymeApps.load(ctx) }.getOrElse {
                Log.w(TAG, "Launcher catalog load failed", it)
                HookLogger.warn(module, "flyme_apps_unavailable", "id=$id", it)
                return@execute
            }
            main.post {
                if (ticket == generation && enabled) {
                    apps = catalog
                    list?.update(catalog.all)
                }
            }
        }
    }

    private fun shutdown() {
        generation++
        main.removeCallbacks(reloadLater)
        hide(true)
        apps = FlymeApps.EMPTY
        wallpaper.leave()
        windows.clear()
        GestureTouches.listen(id, loader, null)
        listening = false
        if (registered) runCatching { context?.applicationContext?.unregisterReceiver(signals) }
        registered = false
    }

    private fun usable(ctx: Context) =
        ctx.getSystemService(PowerManager::class.java)?.isInteractive == true &&
            ctx.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == false &&
            !GestureBars.oneHanded

    /** The user can make it wider. */
    private fun backZone(): Float = store.system.gestureNav.let {
        FlymeWindows.BACK_ZONE_DP * if (it.customBackGestureZone) it.backGestureWidthScale.coerceIn(1f, 2f) else 1f
    }

    private fun touch(e: MotionEvent) {
        val ctx = context ?: return
        // GestureTouches owns an input channel for the default display only.
        if (!enabled || !e.isFromSource(InputDevice.SOURCE_TOUCHSCREEN)) return
        val type = e.actionMasked
        if (type == MotionEvent.ACTION_DOWN) cornerClaim.clear()
        if (e.pointerCount > 1 || type == MotionEvent.ACTION_CANCEL) {
            if (tracking || edge.pending != null) hide(true)
            windows.cancelTouch()
            return
        }
        if (panel != null) {
            if (tracking) {
                if (type == MotionEvent.ACTION_DOWN) { hide(true); return }
                if (allowSelection) panel?.track(e.rawX, e.rawY, type == MotionEvent.ACTION_UP, opening = true)
                else if (type == MotionEvent.ACTION_UP) hide(false)
                if (type == MotionEvent.ACTION_UP) tracking = false
            }
            return
        }
        if (list != null) return
        if (windows.observe(e)) { edge.cancel(); return }
        val physical = store.system.flyme
        if (!physical.panels || apps.all.isEmpty()) return
        val d = density
        when (type) {
            MotionEvent.ACTION_DOWN -> {
                edge.cancel()
                if (windows.isAtEdge(e.rawX, e.rawY)) return
                val x = e.rawX / d
                if (minOf(x, displayWidth - x) > maxOf(cfg.cornerSize, cfg.edgeWidth)) return
                if (usable(ctx)) edge.begin(x, e.rawY / d, displayWidth, displayHeight, physical) { apps.onHome(ctx) }
            }
            MotionEvent.ACTION_MOVE -> {
                val kind = edge.move(e.rawX / d, e.rawY / d) ?: return
                if (GestureBars.heldSince == e.downTime || !usable(ctx)) return
                if (kind == FlymeEdge.Kind.INDEX && !apps.onHome(ctx)) return
                val claimed = GestureTouches.claim()
                if (claimed && kind == FlymeEdge.Kind.CORNER) cornerClaim.mark(SystemClock.uptimeMillis())
                windows.cancelTouch()
                show(ctx, kind, edge.right, e.rawY, kind == FlymeEdge.Kind.INDEX)
                // Never launch an app from a gesture we don't own.
                allowSelection = claimed
            }
            MotionEvent.ACTION_UP -> edge.cancel()
        }
    }

    private val dismiss = Runnable { hide(false) }

    /** A context for windows between the apps and the status bar. Null where the system does not allow one. */
    private var lowContext: Context? = null

    /**
     * The index of Flyme belongs to its home screen, so its blur ends below the status bar. In front of it, the time
     * and an island that is always there would be blurred like the wallpaper. Only a keyboard would cover the lower one.
     */
    private fun lowContext(ctx: Context): Context? {
        val input = ctx.getSystemService(InputMethodManager::class.java)
        if (windows.typing || (ReflectHelper.invokeMethod(input, "getInputMethodWindowVisibleHeight") as? Int ?: 0) > 0) return null
        lowContext?.let { return it }
        return runCatching { ctx.applicationContext.createWindowContext(ctx.display, LOW_PANEL_TYPE, null) }.getOrNull()?.also { lowContext = it }
    }

    private fun show(ctx: Context, kind: FlymeEdge.Kind, right: Boolean, y: Float, overHome: Boolean) {
        val low = if (kind == FlymeEdge.Kind.INDEX) lowContext(ctx) else null
        if (low != null && attach(low, LOW_PANEL_TYPE, kind, right, y, overHome)) return
        attach(ctx, PANEL_TYPE, kind, right, y, overHome)
    }

    private fun attach(ctx: Context, type: Int, kind: FlymeEdge.Kind, right: Boolean, y: Float, overHome: Boolean): Boolean {
        val view = FlymePalette(ctx)
        if (overHome) view.brightWallpaper = wallpaper.isBright
        val params = WindowManager.LayoutParams(-1, -1, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            title = "HyperGO-Gestures"
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            setFitInsetsTypes(0)
        }
        view.onPick = { app, small, x, top ->
            if (panel === view) {
                hide(false)
                if (enabled && usable(ctx)) openApp(ctx, app, small, x, top)
            }
        }
        view.onDismiss = { if (panel === view) hide(false) }
        view.onMore = {
            if (panel === view) {
                // A quick swipe gets here before the launcher has given up the touch.
                hide(false, keepsClaim = true)
                if (enabled && usable(ctx)) showAll(ctx)
            }
        }
        return runCatching {
            val wm = ctx.getSystemService(WindowManager::class.java)!!
            // Blur the window underneath, never the icons or the alphabet drawn by this view.
            if (wm.isCrossWindowBlurEnabled) {
                val maxRadius = (30f * density).toInt()
                view.onIndexBlur = { progress ->
                    val radius = (maxRadius * progress).toInt()
                    if (view.isAttachedToWindow && params.blurBehindRadius != radius) {
                        params.blurBehindRadius = radius
                        params.flags = if (radius == 0) params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
                            else params.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                        runCatching { wm.updateViewLayout(view, params) }.onFailure { view.onIndexBlur = null }
                    }
                }
            }
            wm.addView(view, params)
            panel = view
            GestureBars.panelVisible = true
            tracking = true
            view.present(apps, cfg, kind, right, y)
            main.postDelayed(dismiss, 12000L)
        }.onFailure {
            hide(true)
            Log.w(TAG, "Cannot attach $kind panel to $type", it)
            HookLogger.warn(module, "flyme_panel_failed", "id=$id type=$type", it)
        }.isSuccess
    }

    private fun showAll(ctx: Context) {
        val low = lowContext(ctx)
        if (low == null || !attachAll(low, LOW_PANEL_TYPE)) attachAll(ctx, PANEL_TYPE)
    }

    /** Unlike the other panels this one takes the keys, so that the way back closes it and not the app. mBack is one of them. */
    private fun attachAll(ctx: Context, type: Int): Boolean {
        val words = runCatching { ctx.createPackageContext("com.eggfine.hypergo", 0) }.getOrNull()
        fun word(id: Int, fallback: String) = runCatching { words?.getString(id) }.getOrNull() ?: fallback
        return runCatching {
            val wm = ctx.getSystemService(WindowManager::class.java)!!
            val bars = wm.maximumWindowMetrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            val view = FlymeAppList(ctx, apps.all, cfg, ctx.resources.configuration.isNightModeActive,
                word(R.string.fly_app_list, "All apps"), word(R.string.back, "Back"), bars.top, bars.bottom)
            view.onDismiss = { if (list === view) hide(false) }
            view.onPick = { app, x, y ->
                if (list === view) {
                    hide(false)
                    if (enabled && usable(ctx)) openApp(ctx, app, true, x, y)
                }
            }
            // It has the keys until the shade, the control centre or a menu of the system takes them.
            view.viewTreeObserver.addOnWindowFocusChangeListener { hasFocus -> if (!hasFocus && list === view) hide(false) }
            wm.addView(view, WindowManager.LayoutParams(-1, -1, type,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT).apply {
                gravity = Gravity.TOP or Gravity.START
                title = "HyperGO-Apps"
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                setFitInsetsTypes(0)
            })
            list = view
            view.requestFocus()
            view.present()
            front.watch(ctx)
        }.onFailure {
            hide(true, keepsClaim = true)
            HookLogger.warn(module, "flyme_app_list_failed", "id=$id type=$type", it)
        }.isSuccess
    }

    private fun hide(now: Boolean, keepsClaim: Boolean = false) {
        if (!keepsClaim) cornerClaim.clear()
        edge.cancel()
        tracking = false
        allowSelection = false
        main.removeCallbacks(dismiss)
        val view = panel ?: list ?: return
        if (list != null) front.leave()
        panel = null
        list = null
        GestureBars.panelVisible = false
        val remove = Runnable { runCatching { view.context.getSystemService(WindowManager::class.java)?.removeViewImmediate(view) } }
        when {
            now -> remove.run()
            view is FlymePalette -> view.dismiss(remove)
            view is FlymeAppList -> view.dismiss(remove)
        }
    }

    private fun openApp(ctx: Context, app: PanelApp, small: Boolean, x: Int, y: Int) {
        val intent = Intent.makeMainActivity(app.component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        val options = if (small) options(ctx, app.pkg) else null
        runCatching {
            val anchor = GestureBars.current
            val animation = anchor?.let {
                val pos = IntArray(2).also(it::getLocationOnScreen)
                val icon = (cfg.iconSize * it.resources.displayMetrics.density).toInt()
                ActivityOptions.makeScaleUpAnimation(it, x - pos[0] - icon / 2, y - pos[1] - icon / 2, icon, icon)
            }
            if (options != null && animation != null) options.update(animation)
            ctx.startActivity(intent, (options ?: animation)?.toBundle())
            if (options != null) windows.expect(app.pkg)
        }.onFailure { HookLogger.warn(module, "flyme_open_failed", "small=$small", it) }
    }

    private fun options(ctx: Context, pkg: String): ActivityOptions? {
        val util = ReflectHelper.loadClassOrNull(loader, "android.util.MiuiMultiWindowUtils") ?: return null
        val options = ReflectHelper.invokeStaticMethod(util, "getActivityOptions", ctx, pkg, true) as? ActivityOptions ?: return null
        if (cfg.openScale > 0) {
            ReflectHelper.invokeMethod(ReflectHelper.invokeMethod(options, "getActivityOptionsInjector"),
                "setFreeformScale", cfg.openScale / 100f)
        }
        return options
    }

    /** Limit the override to the synchronous notification click path. Never resend a PendingIntent. */
    private fun notificationHook(handles: MutableList<XposedInterface.HookHandle>) {
        val cls = ReflectHelper.loadClassOrNull(loader, "com.android.systemui.statusbar.phone.StatusBarNotificationActivityStarter") ?: return
        val starter = ReflectHelper.findMethodByNameOrR8(cls, "startNotificationIntentPublic", 7) ?: return
        val util = ReflectHelper.loadClassOrNull(loader, "android.util.MiuiMultiWindowUtils") ?: return
        val getOptions = ReflectHelper.findMethodExactOrR8(util, "getActivityOptions", Context::class.java, String::class.java) ?: return
        val owner = ThreadLocal<String>()
        ReflectHelper.hookSafe(module, "flyme_notification_start", starter) { chain ->
            val pending = chain.getArg(0) as? PendingIntent
            if (enabled && cfg.light && pending?.isActivity == true) {
                owner.set(pending.creatorPackage)
                try { chain.proceed() } finally { owner.remove() }
            } else chain.proceed()
        }?.let(handles::add)
        ReflectHelper.hookSafe(module, "flyme_notification_options", getOptions) { chain ->
            val pkg = owner.get() ?: return@hookSafe chain.proceed()
            val ctx = context ?: return@hookSafe chain.proceed()
            if (chain.getArg(1) != pkg || !usable(ctx)) return@hookSafe chain.proceed()
            val choice = cfg.choose(targetPackage, pkg, WindowScene.NOTIFICATION)
            if (choice == WindowChoice.SYSTEM) return@hookSafe chain.proceed()
            val opts = options(ctx, pkg) ?: return@hookSafe chain.proceed()
            main.post { windows.expect(pkg, free = choice == WindowChoice.FREE) }
            opts
        }?.let(handles::add)
    }

    internal companion object {
        private const val TAG = "HyperGO-Gesture"
        private const val USER_SWITCHED = "android.intent.action.USER_SWITCHED"
        private const val CLOSE_DIALOGS = "android.intent.action.CLOSE_SYSTEM_DIALOGS"
        // TYPE_NAVIGATION_BAR_PANEL, provided by the system navigation process.
        const val PANEL_TYPE = 2024
        // TYPE_SYSTEM_DIALOG: over the apps, under the status bar, the island and the shade.
        const val LOW_PANEL_TYPE = 2008
        private const val PACKAGE_PAUSE_MS = 1000L
        private const val NEW_BAR_MS = 2000L

        /** What a rotation changes. The last one is ActivityInfo.CONFIG_WINDOW_CONFIGURATION. */
        private const val TURNED = ActivityInfo.CONFIG_ORIENTATION or ActivityInfo.CONFIG_SCREEN_SIZE or
            ActivityInfo.CONFIG_SMALLEST_SCREEN_SIZE or ActivityInfo.CONFIG_SCREEN_LAYOUT or 0x20000000
    }
}
