package com.eggfine.hypergo.hook.rules.gesture

import android.animation.ValueAnimator
import android.app.WallpaperManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.MotionEvent
import android.view.SurfaceControl
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.PathInterpolator
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.OneHandedConfig
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.replaceMethod
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Method
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * One-handed mode as a small screen in a lower corner or a full-width reachability surface.
 *
 * It builds on the one-handed mode of the system, which already moves everything but the navigation bar as
 * one surface. Touches follow that surface, whether it is moved or made smaller. The state, the animation and the
 * conditions (portrait, unlocked) stay those of the system; only what a step of the animation does to the surface
 * changes. Its switch in the settings is not touched: SystemUI is told that it is on.
 *
 * Verified against HyperOS 4.0.6.0, `Miui-WindowManager-Shell.jar`, package `com.android.wm.shell.onehanded`:
 * - `OneHandedController.startOneHanded` calls `OneHandedDisplayAreaOrganizer.scheduleOffset(0, y)`, whose
 *   animator calls `OneHandedSurfaceTransactionHelper.translate(Transaction, SurfaceControl, float)` for every
 *   step; at the end `resetWindowsOffset` removes everything again.
 * - `OneHandedTouchHandler.onMotionEvent` ends it for a touch above the screen.
 * - `OneHandedTutorialHandler.createViewAndAttachToWindow` adds a hint and the background, for which
 *   `BackgroundWindowManager` has a view behind everything else.
 */
class SmallScreenStrategy : HookStrategy {
    override val id: String = "small_screen"
    override val targetPackage: String = "com.android.systemui"

    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var module: XposedModule
    private lateinit var classLoader: ClassLoader
    private lateinit var store: HookConfigStore

    private var controller: Any? = null
    private var appliedEnabled = false
    @Volatile private var appliedKeep = false

    // The small screen, written before it starts to move.
    @Volatile
    private var screen = Rect()

    @Volatile
    private var target = 0f

    /** 0 at the left, 1 at the right, in between while it changes sides. */
    @Volatile
    private var side = 1f

    @Volatile
    private var progress = 0f
    private var cornerRadius = 0f

    private val config: OneHandedConfig get() = store.system.oneHanded
    private val fly get() = store.system.flymeForButtons
    private val isOn: Boolean get() = store.moduleEnabled && (config.enabled || fly.hover)
    private val modes get() = OneHandedModes(swipeHovers = store.system.flyme.hover, keyHovers = fly.hover, smallScreen = config.enabled)

    /** How the mode that is on now was started; it stays that way until it ends. */
    @Volatile private var hovering = false

    /** While a key starts the mode, on the thread of the shell. */
    private var isKey = false

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        this.module = module
        this.classLoader = classLoader
        store = config
        val handles = mutableListOf<XposedInterface.HookHandle>()
        fun cls(name: String) = ReflectHelper.loadClassOrNull(classLoader, "$PACKAGE.$name", module)

        val controllerCls = cls("OneHandedController") ?: return handles
        val helperCls = cls("OneHandedSurfaceTransactionHelper") ?: return handles
        val organizerCls = cls("OneHandedDisplayAreaOrganizer") ?: return handles
        GestureBars.toggleHover = {
            val orientation = controller?.let(::contextOf)?.resources?.configuration?.orientation
            if (isOn && fly.hover && orientation == Configuration.ORIENTATION_PORTRAIT) toggle(isRight = false, isKey = true)
        }

        fun replace(owner: Class<*>, name: String, count: Int, action: (XposedInterface.Chain) -> Any?) {
            replaceMethod(module, owner, name, count, action)?.let(handles::add)
        }

        ReflectHelper.findConstructors(controllerCls).forEachIndexed { index, constructor ->
            ReflectHelper.hookAfter(module, "${id}_controller_$index", constructor) { chain, _ ->
                controller = chain.thisObject
                mainHandler.post { sync() }
            }?.let { handles.add(it) }
        }

        cls("OneHandedSettingsUtil")?.let { settings ->
            replace(settings, "getSettingsOneHandedModeEnabled", 2) { chain -> if (isOn) true else chain.proceed() }
            replace(settings, "getSettingsTapsAppToExit", 2) { chain -> if (isOn) !keepsOnSwitch() else chain.proceed() }
        }

        replace(controllerCls, "startOneHanded", 0) { chain ->
            if (isOn && progress == 0f) chooseSide()
            chain.proceed()
        }
        cls("OneHandedAnimationController")?.let { animations ->
            ReflectHelper.findMethodByNameOrR8(animations, "getAnimator", 5)?.let { method ->
                ReflectHelper.hookAfter(module, "${id}_spring", method) { _, result ->
                    if (hovering && target > 0f) (result as? ValueAnimator)?.setInterpolator(::hoverFraction)
                }?.let(handles::add)
            }
        }
        replace(organizerCls, "scheduleOffset", 2) { chain ->
            val y = chain.getArg(1) as? Int ?: 0
            val organizer = chain.thisObject
            if (y > 0) prepare(organizer, y)
            if (!hovering || target <= 0f) return@replace chain.proceed()
            val duration = ReflectHelper.getFieldValue<Int>(organizer, "mEnterExitAnimationDurationMs")
            if (duration != null) ReflectHelper.setFieldValue(organizer, "mEnterExitAnimationDurationMs", fly.duration)
            try {
                if (y > 0) chain.proceed(arrayOf(chain.getArg(0), target.roundToInt())) else chain.proceed()
            } finally {
                if (duration != null) ReflectHelper.setFieldValue(organizer, "mEnterExitAnimationDurationMs", duration)
            }
        }
        replace(organizerCls, "resetWindowsOffset", 0) { chain ->
            if (target > 0f) restore(chain.thisObject)
            chain.proceed()
        }
        replace(helperCls, "translate", 3) { chain ->
            val transaction = chain.getArg(0) as? SurfaceControl.Transaction
            val surface = chain.getArg(1) as? SurfaceControl
            if (target <= 0f || transaction == null || surface == null) return@replace chain.proceed()
            place(transaction, surface, ((chain.getArg(2) as Float) / target).coerceIn(0f, MOST_PROGRESS))
            chain.thisObject
        }
        // A method this short may have been inlined into the animator.
        cls("OneHandedAnimationController\$OneHandedTransitionAnimator\$1")?.declaredMethods?.forEach { runCatching { module.deoptimize(it) } }

        cls("OneHandedTouchHandler")?.let { touch ->
            replace(touch, "onMotionEvent", 1) { chain ->
                if (target <= 0f || progress == 0f) return@replace chain.proceed()
                onTouchWhileSmall(chain.thisObject, chain.getArg(0) as MotionEvent)
                true
            }
        }
        cls("OneHandedTutorialHandler")?.let { tutorial ->
            replace(tutorial, "createViewAndAttachToWindow", 1) { chain ->
                // The hint would cover the small screen.
                if (target <= 0f && !isOn) return@replace chain.proceed()
                showBackground(ReflectHelper.getFieldValue<Any>(chain.thisObject, "mBackgroundWindowManager"))
                null
            }
        }
        cls("BackgroundWindowManager")?.let { background ->
            replace(background, "getThemeColorForBackground", 0) { chain ->
                if (isOn) plainColor() else chain.proceed()
            }
        }

        ReflectHelper.loadClassOrNull(classLoader, GestureBars.VIEW_CLASS, module)?.let { barCls ->
            ReflectHelper.findMethodExactOrR8(barCls, "onAttachedToWindow")?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_bar", m) { chain, _ ->
                    val bar = chain.thisObject as? View ?: return@hookAfter
                    if (bar.display?.displayId != Display.DEFAULT_DISPLAY) return@hookAfter
                    GestureBars.views += bar
                    moveBars()
                    sync()
                }?.let { handles.add(it) }
            }
        }
        config.observe({ Triple(it.oneHanded, it.flyme, it.flymeForButtons) }) { mainHandler.post { sync() } }
        return handles
    }

    // region Settings

    /** Tells the controller about changes; it has read its settings when SystemUI started. */
    private fun sync() {
        val controller = controller ?: return
        val enabled = isOn
        if (!enabled) stopTracking()
        runCatching { GestureTouches.listen(id, classLoader, if (enabled) ::onTouch else null) }
            .onFailure { HookLogger.error(module, "gesture_monitor_failed", "id=$id", it) }
        if (progress > 0 && (!enabled || !modes.allows(hovering))) {
            onShellThread { ReflectHelper.invokeMethod(controller, "stopOneHanded", EVENT_GESTURE_OUT) }
        }
        if (enabled != appliedEnabled) {
            appliedEnabled = enabled
            onShellThread {
                val context = contextOf(controller) ?: return@onShellThread
                val util = ReflectHelper.getFieldValue<Any>(controller, "mOneHandedSettingsUtil")
                val user = ReflectHelper.getFieldValue<Int>(controller, "mUserId") ?: 0
                val wanted = ReflectHelper.invokeMethod(util, "getSettingsOneHandedModeEnabled", context.contentResolver, user) == true
                if (ReflectHelper.invokeMethod(controller, "isOneHandedEnabled") != wanted) {
                    ReflectHelper.invokeMethod(controller, "setOneHandedEnabled", wanted)
                }
            }
        }
        onShellThread(::applyKeep)
        if (enabled && config.background == OneHandedConfig.BACKGROUND_WALLPAPER) contextOf(controller)?.let(::loadWallpaper)
    }

    /** Hovering always ends with another app, the small screen only if it is set so. */
    private fun keepsOnSwitch(): Boolean {
        val hovers = if (target > 0f) hovering else modes.hovers(isKey = false)
        return isOn && !hovers && config.keepOnSwitch
    }

    private fun applyKeep() {
        val keep = keepsOnSwitch()
        if (keep == appliedKeep) return
        appliedKeep = keep
        ReflectHelper.invokeMethod(controller, "setTaskChangeToExit", !keep)
    }

    private fun contextOf(controller: Any): Context? = ReflectHelper.getFieldValue(controller, "mContext")

    private fun onShellThread(action: () -> Unit) {
        val handler = ReflectHelper.getFieldValue<Handler>(controller, "mMainHandler") ?: mainHandler
        handler.post { runCatching(action).onFailure { HookLogger.error(module, "small_screen_failed", "id=$id", it) } }
    }

    // endregion

    // region Surface

    private fun chooseSide() {
        side = when (config.side) {
            OneHandedConfig.SIDE_LEFT -> 0f
            OneHandedConfig.SIDE_RIGHT -> 1f
            // Started some other way, for instance with a tile, it stays on the side of last time.
            else -> chosenSide ?: side
        }
    }

    private var chosenSide: Float? = null

    private fun prepare(organizer: Any?, offset: Int) {
        if (!isOn) {
            target = 0f
            return
        }
        ReflectHelper.getFieldValue<Rect>(organizer, "mDefaultDisplayBounds")?.let { screen = Rect(it) }
        val context = ReflectHelper.getFieldValue<Context>(organizer, "mContext")
        cornerRadius = context?.display?.getRoundedCorner(0)?.radius?.toFloat() ?: 0f
        if (progress == 0f) hovering = modes.hovers(isKey) && !screen.isEmpty
        target = if (hovering) (screen.height() * fly.drop / 100f).roundToInt().toFloat() else offset.toFloat()
        GestureBars.oneHanded = true
        applyKeep()
    }

    private fun place(transaction: SurfaceControl.Transaction, surface: SurfaceControl, at: Float) {
        val scale = scaleAt(at)
        val place = placeAt(at)
        setMatrix.invoke(transaction, surface, scale, 0f, 0f, scale)
        transaction.setPosition(surface, place.left, place.top)
        // Belongs to the surface, so it gets smaller together with it.
        setCornerRadius?.invoke(transaction, surface, cornerRadius)
        if (progress != at) {
            progress = at
            if (Looper.myLooper() == Looper.getMainLooper()) moveBars() else mainHandler.post(::moveBars)
        }
    }

    private fun scaleAt(at: Float): Float = if (hovering) 1f else 1f - (1f - config.scale / 100f) * at

    /** Where the small screen is; it always touches its corner, apart from the margin. */
    private fun placeAt(at: Float): RectF {
        if (hovering) return RectF(0f, target * at, screen.width().toFloat(), screen.height() + target * at)
        val scale = scaleAt(at)
        val width = screen.width() * scale
        val height = screen.height() * scale
        val margin = config.marginDp * (contextOf(controller ?: return RectF())?.resources?.displayMetrics?.density ?: 1f) * at
        val left = margin + (screen.width() - width - margin * 2f) * side
        val top = screen.height() - height - margin
        return RectF(left, top, left + width, top + height)
    }

    private fun restore(organizer: Any?) {
        val surfaces = ReflectHelper.getFieldValue<Map<*, *>>(organizer, "mDisplayAreaTokenMap")?.values.orEmpty().filterIsInstance<SurfaceControl>()
        val transaction = SurfaceControl.Transaction()
        for (surface in surfaces) if (surface.isValid) setMatrix.invoke(transaction, surface, 1f, 0f, 0f, 1f)
        transaction.apply()
        target = 0f
        progress = 0f
        hovering = false
        GestureBars.oneHanded = false
        outsideX = Float.NaN
        mainHandler.post(::moveBars)
    }

    /** The bar is not part of the surface, but it belongs to the screen that is used. */
    private fun moveBars() {
        val at = if (hovering) 0f else progress
        for (bar in GestureBars.views) {
            if (at == 0f || screen.isEmpty) {
                if (bar.scaleX != 1f || bar.translationX != 0f) {
                    bar.scaleX = 1f
                    bar.scaleY = 1f
                    bar.translationX = 0f
                    bar.translationY = 0f
                }
                continue
            }
            val scale = scaleAt(at)
            val place = placeAt(at)
            bar.pivotX = bar.width / 2f
            bar.pivotY = bar.height.toFloat()
            bar.scaleX = scale
            bar.scaleY = scale
            bar.translationX = place.centerX() - screen.width() / 2f
            bar.translationY = place.bottom - screen.height()
        }
    }

    // endregion

    // region Touches

    private var startX = 0f
    private var startY = Float.NaN
    private var velocity: VelocityTracker? = null
    private var reachedBar = false

    private fun stopTracking() {
        velocity?.recycle()
        velocity = null
        reachedBar = false
        startY = Float.NaN
    }

    /** Swiping down on the gesture bar: the half of the screen decides about the corner. */
    private fun onTouch(event: MotionEvent) {
        val modes = modes
        if (!modes.swipes) return
        val bar = GestureBars.current ?: return
        val context = bar.context
        val density = context.resources.displayMetrics.density
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                stopTracking()
                val isPortrait = context.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
                startX = event.rawX
                val bottom = event.fromBottom(context)
                val bounds = context.getSystemService(android.view.WindowManager::class.java)?.maximumWindowMetrics?.bounds ?: return
                val width = bounds.width()
                val outsideCorner = !fly.corners || minOf(startX, width - startX) > fly.cornerSize * density
                if (!isPortrait || !bar.isShown || GestureBars.wantedAlpha(bar) <= .1f || !outsideCorner) return
                if (modes.swipeHovers) {
                    val height = bounds.height()
                    val barHeight = bar.height / density
                    if (hoverStart(startX / density, event.rawY / density, width / density, height / density, barHeight)) {
                        startY = event.rawY
                        velocity = VelocityTracker.obtain().apply { addMovement(event) }
                    }
                } else if (bottom in 0f..START_DP * density) startY = event.rawY
            }

            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> if (!startY.isNaN()) {
                val down = event.rawY - startY
                val across = abs(event.rawX - startX)
                val slop = ViewConfiguration.get(context).scaledTouchSlop
                if (modes.swipeHovers) {
                    val tracker = velocity ?: return
                    tracker.addMovement(event)
                    if (event.downTime == GestureBars.heldSince || down < -slop || across > maxOf(slop * 2f, down * 1.732051f)) {
                        stopTracking()
                        return
                    }
                    if (down > slop && event.fromBottom(context) <= bar.height) reachedBar = true
                    if (event.actionMasked == MotionEvent.ACTION_UP) {
                        tracker.computeCurrentVelocity(1000)
                        if (hoverEnd(across, down, event.eventTime - event.downTime, tracker.yVelocity / 1000f, reachedBar)) {
                            if (fly.haptics) bar.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
                            toggle(isRight = false)
                        }
                        stopTracking()
                    }
                    return
                }
                if (event.downTime == GestureBars.heldSince || across > 18f * density || -down > slop) {
                    startY = Float.NaN
                } else if (down > maxOf(SWIPE_DP * density, slop.toFloat()) && down > across &&
                    event.fromBottom(context) <= END_DP * density) {
                    startY = Float.NaN
                    toggle(isRight = startX > bar.rootView.width / 2f)
                } else if (down < -SWIPE_DP * density || event.actionMasked == MotionEvent.ACTION_UP) {
                    startY = Float.NaN
                }
            }

            MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> stopTracking()
        }
    }

    /** Starts the mode or ends it, whichever of the two it is. */
    private fun toggle(isRight: Boolean, isKey: Boolean = false) {
        val controller = controller ?: return
        val wanted = if (isRight) 1f else 0f
        onShellThread {
            when {
                progress == 0f -> {
                    if (!modes.hovers(isKey)) chosenSide = wanted
                    this.isKey = isKey
                    try {
                        ReflectHelper.invokeMethod(controller, "startOneHanded")
                    } finally {
                        this.isKey = false
                    }
                }

                !isKey && !hovering && config.side == OneHandedConfig.SIDE_FOLLOW && side != wanted -> changeSide(wanted)
                else -> ReflectHelper.invokeMethod(controller, "stopOneHanded", EVENT_GESTURE_OUT)
            }
        }
    }

    private fun changeSide(wanted: Float) {
        if (stateOf() != STATE_ACTIVE) return
        chosenSide = wanted
        val organizer = ReflectHelper.getFieldValue<Any>(controller, "mDisplayAreaOrganizer")
        ValueAnimator.ofFloat(side, wanted).apply {
            duration = 380L
            interpolator = PathInterpolator(0.2f, 0.8f, 0.2f, 1f)
            addUpdateListener {
                if (stateOf() != STATE_ACTIVE) {
                    cancel()
                    return@addUpdateListener
                }
                side = it.animatedValue as Float
                val transaction = SurfaceControl.Transaction()
                val surfaces = ReflectHelper.getFieldValue<Map<*, *>>(organizer, "mDisplayAreaTokenMap")?.values.orEmpty()
                for (surface in surfaces) if (surface is SurfaceControl && surface.isValid) place(transaction, surface, 1f)
                transaction.apply()
                mainHandler.post(::moveBars)
            }
            start()
        }
    }

    private fun stateOf(): Int? =
        ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(controller, "mState"), "getState") as? Int

    private var outsideX = Float.NaN
    private var outsideY = Float.NaN

    /** A tap next to the small screen ends the mode; a swipe that leaves the screen does not. */
    private fun onTouchWhileSmall(handler: Any?, event: MotionEvent) {
        val timeout = ReflectHelper.getFieldValue<Any>(handler, "mTimeoutHandler")
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val density = contextOf(controller ?: return)?.resources?.displayMetrics?.density ?: 1f
                val isOutside = !placeAt(progress).contains(event.x, event.y) && event.y < screen.height() - START_DP * density
                val tapToReturn = hovering && fly.returnOnTap && event.y < screen.height() - START_DP * density
                outsideX = if (isOutside || tapToReturn) event.x else Float.NaN
                outsideY = event.y
                if (!isOutside) ReflectHelper.invokeMethod(timeout, "resetTimer")
            }

            MotionEvent.ACTION_MOVE -> if (!outsideX.isNaN()) {
                val ctx = contextOf(controller ?: return) ?: return
                if (hypot(event.x - outsideX, event.y - outsideY) > ViewConfiguration.get(ctx).scaledTouchSlop) outsideX = Float.NaN
            }
            MotionEvent.ACTION_UP -> {
                val density = contextOf(controller ?: return)?.resources?.displayMetrics?.density ?: 1f
                val isTap = !outsideX.isNaN() && hypot(event.x - outsideX, event.y - outsideY) < TAP_DP * density
                outsideX = Float.NaN
                if (isTap && stateOf() == STATE_ACTIVE) ReflectHelper.invokeMethod(controller, "stopOneHanded", EVENT_TAP_OUTSIDE)
                else ReflectHelper.invokeMethod(timeout, "resetTimer")
            }

            MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> outsideX = Float.NaN
        }
    }

    // endregion

    // region Background

    private fun showBackground(manager: Any?) {
        if (manager == null) return
        if (ReflectHelper.getFieldValue<Any>(manager, "mViewHost") == null) ReflectHelper.invokeMethod(manager, "showBackgroundLayer")
        val view = ReflectHelper.getFieldValue<View>(manager, "mBackgroundView") ?: return
        view.background = background() ?: ColorDrawable(plainColor())
        if (config.background == OneHandedConfig.BACKGROUND_WALLPAPER) loadWallpaper(view.context)
    }

    private fun plainColor(): Int =
        if (config.background == OneHandedConfig.BACKGROUND_COLOR) config.backgroundColor or OPAQUE else fallbackColors?.first() ?: Color.BLACK

    private fun background(): Drawable? {
        if (config.background != OneHandedConfig.BACKGROUND_WALLPAPER) return null
        wallpaper?.let { return BlurredWallpaper(it) }
        return fallbackColors?.let { GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, it) }
    }

    @Volatile
    private var wallpaper: Bitmap? = null

    /** For wallpapers without a picture, such as videos. */
    @Volatile
    private var fallbackColors: IntArray? = null
    private var wallpaperId = -1
    private val loader = Executors.newSingleThreadExecutor { Thread(it, "HyperGO-wallpaper").apply { isDaemon = true } }

    private fun loadWallpaper(context: Context) = loader.execute {
        runCatching {
            val manager = WallpaperManager.getInstance(context)
            val current = manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM)
            if (current == wallpaperId && (wallpaper != null || fallbackColors != null)) return@runCatching
            wallpaper = manager.getWallpaperFile(WallpaperManager.FLAG_SYSTEM)?.use { file ->
                val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFileDescriptor(file.fileDescriptor, null, size)
                android.system.Os.lseek(file.fileDescriptor, 0, android.system.OsConstants.SEEK_SET)
                val options = BitmapFactory.Options().apply { inSampleSize = Integer.highestOneBit((size.outWidth / BLUR_WIDTH).coerceAtLeast(1)) }
                BitmapFactory.decodeFileDescriptor(file.fileDescriptor, null, options)?.let(::blurred)
            }
            fallbackColors = manager.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)?.let { colors ->
                val first = colors.primaryColor.toArgb()
                intArrayOf(darker(first), darker(colors.secondaryColor?.toArgb() ?: first))
            }
            wallpaperId = current
        }.onFailure { HookLogger.error(module, "wallpaper_failed", "id=$id", it) }
    }

    private fun darker(color: Int): Int =
        Color.rgb((Color.red(color) * 0.7f).toInt(), (Color.green(color) * 0.7f).toInt(), (Color.blue(color) * 0.7f).toInt())

    /** Tiny, and blurred by averaging each row and column three times. */
    private fun blurred(source: Bitmap): Bitmap {
        val width = BLUR_WIDTH
        val height = (source.height * width / source.width.toFloat()).roundToInt().coerceAtLeast(1)
        val small = Bitmap.createScaledBitmap(source, width, height, true)
        var pixels = IntArray(width * height).also { small.getPixels(it, 0, width, 0, 0, width, height) }
        repeat(3) {
            pixels = averaged(pixels, width, height)
            pixels = averaged(pixels, height, width)
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    /** Averages along the rows and turns rows into columns, so that doing it twice covers both. */
    private fun averaged(pixels: IntArray, width: Int, height: Int): IntArray {
        val out = IntArray(pixels.size)
        for (y in 0 until height) {
            var red = 0
            var green = 0
            var blue = 0
            fun add(x: Int, sign: Int) {
                val color = pixels[y * width + x.coerceIn(0, width - 1)]
                red += Color.red(color) * sign
                green += Color.green(color) * sign
                blue += Color.blue(color) * sign
            }
            for (x in -BLUR_RADIUS..BLUR_RADIUS) add(x, 1)
            val count = BLUR_RADIUS * 2 + 1
            for (x in 0 until width) {
                out[x * height + y] = Color.rgb(red / count, green / count, blue / count)
                add(x + BLUR_RADIUS + 1, 1)
                add(x - BLUR_RADIUS, -1)
            }
        }
        return out
    }

    /** Fills the screen with the small picture, a little darker, so that the small screen stands out. */
    private class BlurredWallpaper(private val picture: Bitmap) : Drawable() {
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

        override fun draw(canvas: Canvas) {
            val scale = maxOf(bounds.width() / picture.width.toFloat(), bounds.height() / picture.height.toFloat())
            val width = picture.width * scale
            val height = picture.height * scale
            val left = bounds.exactCenterX() - width / 2f
            val top = bounds.exactCenterY() - height / 2f
            canvas.drawBitmap(picture, null, RectF(left, top, left + width, top + height), paint)
            canvas.drawColor(0x40000000)
        }

        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(colorFilter: ColorFilter?) = Unit

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.OPAQUE
    }

    // endregion

    private companion object {
        const val PACKAGE = "com.android.wm.shell.onehanded"
        const val OPAQUE = 0xFF000000.toInt()

        /** The animation of the system goes a little too far and comes back. */
        const val MOST_PROGRESS = 1.06f

        /** `OneHandedState.STATE_ACTIVE` and events of `OneHandedUiEventLogger`. */
        const val STATE_ACTIVE = 2
        const val EVENT_GESTURE_OUT = 1
        const val EVENT_TAP_OUTSIDE = 2

        const val START_DP = 26f
        const val SWIPE_DP = 7f
        const val END_DP = 11f
        const val TAP_DP = 16f
        const val BLUR_WIDTH = 96
        const val BLUR_RADIUS = 5

        val setMatrix: Method by lazy {
            val float = Float::class.javaPrimitiveType
            SurfaceControl.Transaction::class.java
                .getMethod("setMatrix", SurfaceControl::class.java, float, float, float, float).apply { isAccessible = true }
        }
        val setCornerRadius: Method? by lazy {
            runCatching {
                SurfaceControl.Transaction::class.java
                    .getMethod("setCornerRadius", SurfaceControl::class.java, Float::class.javaPrimitiveType).apply { isAccessible = true }
            }.getOrNull()
        }
    }
}

/**
 * What a swipe down on the gesture bar and a key of mBack start. Both use the one-handed mode of the system, so only one of
 * them can be on at a time, but each may start its own.
 *
 * @param swipeHovers a swipe down hovers, which leaves none for the small screen
 * @param keyHovers something may hover, be it the swipe or a key
 */
internal data class OneHandedModes(val swipeHovers: Boolean, val keyHovers: Boolean, val smallScreen: Boolean) {
    /** Whether a swipe down does anything. */
    val swipes: Boolean get() = swipeHovers || smallScreen

    /** Whether the mode hovers when it starts. Without a key it is the swipe, or a tile of the system. */
    fun hovers(isKey: Boolean): Boolean = swipeHovers || keyHovers && (isKey || !smallScreen)

    /** Whether a mode that is on may stay after the settings have changed. */
    fun allows(hovering: Boolean): Boolean = if (hovering) swipeHovers || keyHovers else smallScreen && !swipeHovers
}
