package com.eggfine.hypergo.hook.rules.systemui.shade

import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import android.view.SurfaceControl
import com.eggfine.hypergo.BuildConfig
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.rules.framework.LockWallpaperStrategy
import io.github.libxposed.api.XposedModule
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method

/**
 * Knows which wallpaper the lock screen shows and gets hold of it. Pictures and calls to other processes stay on [worker];
 * what comes of them is handed over on [main].
 *
 * Of a picture only a small blurred copy is always there. The curve of Flyme shows nothing else for the first two thirds of
 * the way, which leaves the time to load the real one.
 */
internal class ShadeWallpapers(
    private val module: XposedModule,
    private val classLoader: ClassLoader,
    private val worker: Handler,
    private val main: Handler
) {
    /** Replaced as a whole, so that it can be read anywhere. [live] is the package of a live wallpaper. White is hard to read on a bright one. */
    class Known(val source: ShadeSource, val live: String?, val soft: Bitmap?, val isBright: Boolean = false)

    @Volatile
    var known = Known(ShadeSource.NONE, null, null)
        private set

    val isOurs: Boolean get() = known.live == BuildConfig.APPLICATION_ID

    /** The picture in its full size, for as long as it may be needed again soon. */
    @Volatile
    var sharp: Bitmap? = null
        private set

    /** Told on the main thread that [known] is another one. */
    var onChange: () -> Unit = {}

    private var watched: Context? = null

    // region Changes

    /** Finds out now, and again whenever the wallpaper may have changed. */
    fun watch(context: Context) {
        if (watched != null) return refresh()
        watched = context
        val changes = IntentFilter(Intent.ACTION_USER_UNLOCKED).apply {
            @Suppress("DEPRECATION")
            addAction(Intent.ACTION_WALLPAPER_CHANGED)
            addAction(USER_SWITCHED)
        }
        runCatching { context.registerReceiver(receiver, changes, null, worker, Context.RECEIVER_NOT_EXPORTED) }
            .onFailure { HookLogger.warn(module, "shade_wallpaper", "watch reason=${it.javaClass.simpleName}", it) }
        // A live wallpaper changes its look by itself.
        runCatching { WallpaperManager.getInstance(context).addOnColorsChangedListener(colours, worker) }
        context.registerComponentCallbacks(callbacks)
        lastConfiguration.setTo(context.resources.configuration)
        refresh()
    }

    fun stop() {
        val context = watched ?: return
        watched = null
        runCatching { context.unregisterReceiver(receiver) }
        runCatching { WallpaperManager.getInstance(context).removeOnColorsChangedListener(colours) }
        runCatching { context.unregisterComponentCallbacks(callbacks) }
        worker.removeCallbacks(look)
        worker.post { known = Known(ShadeSource.NONE, null, null) }
        sharp = null
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = refresh(SETTLE_MS)
    }

    private val colours = WallpaperManager.OnColorsChangedListener { _, _ -> if (known.source.isMirror) refresh(SETTLE_MS) }

    private val lastConfiguration = Configuration()

    private val callbacks = object : ComponentCallbacks2 {
        override fun onConfigurationChanged(newConfig: Configuration) {
            // The night has a picture of its own, and another size needs another cut.
            val changed = lastConfiguration.updateFrom(newConfig)
            if (changed and PICTURE_CHANGES != 0) refresh(SETTLE_MS)
        }

        @Deprecated("Deprecated in Java")
        override fun onLowMemory() = forgetSharp()

        override fun onTrimMemory(level: Int) = Unit
    }

    fun refresh(delay: Long = 0L) {
        worker.removeCallbacks(look)
        worker.postDelayed(look, delay)
    }

    private val look = Runnable {
        try {
            val context = watched ?: return@Runnable
            val next = find(context)
            if (watched == null) return@Runnable
            known = next
            // Whoever needs the large one now asks for it again.
            main.post {
                sharp = null
                onChange()
            }
        } catch (t: Throwable) {
            known = Known(ShadeSource.NONE, null, null)
            HookLogger.warn(module, "shade_wallpaper", "look reason=${t.javaClass.simpleName}", t)
        }
    }

    private fun find(context: Context): Known {
        val manager = WallpaperManager.getInstance(context)
        val lock = manager.getWallpaperInfo(WallpaperManager.FLAG_LOCK)?.component
        val home = manager.getWallpaperInfo(WallpaperManager.FLAG_SYSTEM)?.component
        val hasOwnLock = manager.getWallpaperId(WallpaperManager.FLAG_LOCK) >= 0
        val source = ShadeSource.of(hasOwnLock, lock?.flattenToString(), home?.flattenToString())
        val shown = if (hasOwnLock) lock else home
        if (source != ShadeSource.PICTURE) {
            val colours = manager.getWallpaperColors(if (hasOwnLock) WallpaperManager.FLAG_LOCK else WallpaperManager.FLAG_SYSTEM)
            isSeen = false
            return Known(source, shown?.packageName, null, ShadeInk.isBright(colours))
        }
        return picture(context, manager)?.let(::softened) ?: Known(source, null, known.soft, known.isBright)
    }

    // endregion

    /** Whether somebody looked at the live wallpaper as it is now. */
    @Volatile
    private var isSeen = false

    /**
     * Looks at the upper part of a live wallpaper, which may be quite another picture behind the notifications than on the
     * home screen. This takes a while and holds up the window manager, so it is done once, when nothing moves.
     */
    fun look(done: () -> Unit) {
        // The one of the lock screen is not on top, and nobody but the system could look at it.
        if (isSeen || known.source != ShadeSource.MIRROR) return
        isSeen = true
        worker.post {
            runCatching {
                val picture = Windows.screenshot() ?: return@runCatching
                val plain = picture.copy(Bitmap.Config.ARGB_8888, false)
                picture.recycle()
                val rows = plain.height / ShadeInk.PART / GRID
                val columns = plain.width / GRID
                val pixels = IntArray(rows * columns) { plain.getPixel(it % columns * GRID, it / columns * GRID) }
                plain.recycle()
                val now = known
                val isBright = ShadeInk.isBright(pixels)
                HookLogger.info(module, "shade_wallpaper", "looked bright=$isBright")
                if (now.source != ShadeSource.MIRROR || now.isBright == isBright) return@runCatching
                known = Known(now.source, now.live, now.soft, isBright)
                main.post(done)
            }.onFailure { HookLogger.warn(module, "shade_wallpaper", "looked reason=${it.javaClass.simpleName}", it) }
        }
    }

    // region Picture

    private val forget = Runnable { sharp = null }

    /** Fetches the picture as it is now, since HyperOS does not tell about every change of it. */
    fun loadSharp(done: (Bitmap?) -> Unit) {
        main.removeCallbacks(forget)
        worker.post {
            val picture = try {
                val found = watched?.let { picture(it, WallpaperManager.getInstance(it)) }
                if (found != null && known.source == ShadeSource.PICTURE) known = softened(found)
                found?.let(::hardware)
            } catch (t: Throwable) {
                HookLogger.warn(module, "shade_wallpaper", "picture reason=${t.javaClass.simpleName}", t)
                null
            }
            main.post {
                sharp = picture
                done(picture)
            }
        }
    }

    /** It takes more than ten megabytes, so it goes a while after the shade was closed. */
    fun forgetSharp(delay: Long = 0L) {
        main.removeCallbacks(forget)
        main.postDelayed(forget, delay)
    }

    /** What HyperOS itself shows behind the PIN: it knows the variant for the night, stills of videos and the default picture. */
    private fun picture(context: Context, manager: WallpaperManager): Bitmap? {
        val service = ReflectHelper.loadClassOrNull(classLoader, "com.miui.miwallpaper.MiuiWallpaperManager")
            ?.let { ReflectHelper.getStaticFieldValue<Any>(it, "sInstance") }
        (ReflectHelper.invokeMethod(service, "getFitScreenWallpaperPreview", WallpaperManager.FLAG_LOCK, context) as? Bitmap)
            ?.takeUnless { it.isRecycled }?.let { return it }
        return stored(context, manager, WallpaperManager.FLAG_LOCK) ?: stored(context, manager, WallpaperManager.FLAG_SYSTEM)
    }

    private fun stored(context: Context, manager: WallpaperManager, which: Int): Bitmap? = manager.getWallpaperFile(which)?.use { file ->
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFileDescriptor(file.fileDescriptor, null, bounds)
        Os.lseek(file.fileDescriptor, 0, OsConstants.SEEK_SET)
        val screen = context.resources.displayMetrics
        val spare = minOf(
            bounds.outWidth / minOf(screen.widthPixels, screen.heightPixels).coerceAtLeast(1),
            bounds.outHeight / maxOf(screen.widthPixels, screen.heightPixels).coerceAtLeast(1)
        )
        val options = BitmapFactory.Options().apply { inSampleSize = Integer.highestOneBit(spare.coerceAtLeast(1)) }
        BitmapFactory.decodeFileDescriptor(file.fileDescriptor, null, options)
    }

    private fun softened(picture: Bitmap): Known {
        val plain = if (picture.config == Bitmap.Config.HARDWARE) picture.copy(Bitmap.Config.ARGB_8888, false) else picture
        val width = (plain.width / SoftPicture.PART).coerceIn(48, 240)
        val height = (plain.height * width / plain.width.coerceAtLeast(1)).coerceIn(48, 600)
        val small = Bitmap.createScaledBitmap(plain, width, height, true)
        val pixels = IntArray(width * height)
        small.getPixels(pixels, 0, width, 0, 0, width, height)
        val soft = hardware(Bitmap.createBitmap(SoftPicture.blur(pixels, width, height), width, height, Bitmap.Config.ARGB_8888))
        return Known(ShadeSource.PICTURE, null, soft, ShadeInk.isBright(pixels, width * (height / ShadeInk.PART)))
    }

    /** Only such ones have a buffer that a surface can show. */
    private fun hardware(picture: Bitmap): Bitmap =
        if (picture.config == Bitmap.Config.HARDWARE) picture
        else checkNotNull(picture.copy(Bitmap.Config.HARDWARE, false)) { "no memory for the picture" }

    // endregion

    // region Mirror

    /**
     * Asks for a mirror of the wallpaper until there is one. Over an app the wallpaper sleeps and only wakes up because the
     * shade window asks for it, which takes a moment.
     */
    inner class Hunt(private val display: Int, private val done: (surface: SurfaceControl?, tries: Int, error: Throwable?) -> Unit) : Runnable {
        @Volatile
        private var isOver = false
        private var tries = 0
        private val until = SystemClock.uptimeMillis() + PATIENCE_MS

        fun start() {
            worker.post(this)
        }

        /** What still comes afterwards is thrown away. */
        fun cancel() {
            isOver = true
            worker.removeCallbacks(this)
        }

        override fun run() {
            if (isOver) return
            tries++
            val surface = try {
                Windows.mirror(display)
            } catch (t: Throwable) {
                // Without the hook in the window manager there is no such display, which is no reason to give up everything.
                if (display == LockWallpaperStrategy.LOCK_WALLPAPER) return hand(null, null)
                return hand(null, (t as? InvocationTargetException)?.targetException ?: t)
            }
            if (surface != null && surface.isValid) return hand(surface, null)
            if (SystemClock.uptimeMillis() >= until) hand(null, null) else worker.postDelayed(this, PAUSE_MS)
        }

        private fun hand(surface: SurfaceControl?, error: Throwable?) {
            val count = tries
            main.post { if (isOver) surface?.release() else { isOver = true; done(surface, count, error) } }
        }
    }

    /** `android.view.WindowManagerGlobal`, which the SDK does not show. */
    private object Windows {
        private val global: Class<*> by lazy { Class.forName("android.view.WindowManagerGlobal") }
        private val instance: Any? by lazy { global.getMethod("getInstance").invoke(null) }
        private val method: Method by lazy { global.getMethod("mirrorWallpaperSurface", Int::class.javaPrimitiveType) }

        fun mirror(display: Int): SurfaceControl? = method.invoke(instance, display) as? SurfaceControl

        /** Needs `READ_FRAME_BUFFER`, which System UI has. */
        fun screenshot(): Bitmap? {
            val service = global.getMethod("getWindowManagerService").invoke(null) ?: return null
            return Class.forName("android.view.IWindowManager").getMethod("screenshotWallpaper").invoke(service) as? Bitmap
        }
    }

    // endregion

    private companion object {
        /** `Intent.ACTION_USER_SWITCHED`. */
        const val USER_SWITCHED = "android.intent.action.USER_SWITCHED"

        /** The wallpaper service of HyperOS learns of a change at the same time and first has to load the picture. */
        const val SETTLE_MS = 600L

        const val PAUSE_MS = 5L

        /** Every so many pixels one is looked at. */
        const val GRID = 12
        const val PATIENCE_MS = 1000L

        const val PICTURE_CHANGES = ActivityInfo.CONFIG_UI_MODE or ActivityInfo.CONFIG_DENSITY or
            ActivityInfo.CONFIG_SMALLEST_SCREEN_SIZE
    }
}
