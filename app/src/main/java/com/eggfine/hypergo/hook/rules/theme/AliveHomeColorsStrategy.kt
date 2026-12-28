package com.eggfine.hypergo.hook.rules.theme

import android.annotation.SuppressLint
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Binder
import android.os.Handler
import android.os.Looper
import com.eggfine.hypergo.BuildConfig
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * The home screen picks black or white status bar icons by the colours of the wallpaper. It asks the wallpaper
 * service of HyperOS for them, but for a wallpaper of another app it asks Android, and on Android 17 that call of the
 * home screen fails. It then keeps what it had, which is black icons after a restart. So the wallpaper service here
 * answers for the Alive wallpapers as it does for its own, with their colours.
 */
class AliveHomeColorsStrategy : HookStrategy {
    override val id = "alive_wallpaper_home_colors"
    override val targetPackage = "com.miui.miwallpaper"

    /** The listeners of the home screen. */
    private val homes = LinkedHashSet<Any>()
    private var lastPalettes: Map<*, *> = emptyMap<String, Any>()
    private var lastDepths: Map<*, *> = emptyMap<String, Any>()
    private var following = false
    private val handler by lazy { Handler(Looper.getMainLooper()) }

    override fun install(module: XposedModule, classLoader: ClassLoader, config: HookConfigStore): List<XposedInterface.HookHandle> {
        val listener = ReflectHelper.loadClassOrNull(classLoader, "com.miui.miwallpaper.server.WallpaperRemoteCallback", module)
        val proxy = ReflectHelper.loadClassOrNull(classLoader, "com.miui.miwallpaper.IMiuiWallpaperManagerCallback\$Stub\$Proxy", module)
        val send = proxy?.let { ReflectHelper.findMethodByNameOrR8(it, SEND, 3) }
        // Process, which wallpapers, package, callback.
        val constructor = listener?.let { ReflectHelper.findConstructors(it, 4) }?.firstOrNull {
            it.parameterTypes[1] == Int::class.javaPrimitiveType && it.parameterTypes[2] == String::class.java
        }
        val service = ReflectHelper.loadClassOrNull(classLoader, "com.miui.miwallpaper.server.MiuiWallPaperControllerService\$MiuiWallpaperRemoteService", module)
        val isOwn = service?.let { ReflectHelper.findMethodExactOrR8(it, "isMiuiWallpaperComponentUsing", Int::class.javaPrimitiveType!!) }
        val colors = service?.let { ReflectHelper.findMethodExactOrR8(it, "getMiuiWallpaperColors", Int::class.javaPrimitiveType!!) }
        if (send == null || constructor == null || isOwn == null || colors == null) return emptyList()

        val handles = mutableListOf<XposedInterface.HookHandle>()
        ReflectHelper.hookSafe(module, "${id}_own", isOwn) { chain ->
            chain.proceed() == true || homeAsksForAlive(chain, config) != null
        }?.let(handles::add)
        ReflectHelper.hookSafe(module, "${id}_colors", colors) { chain ->
            homeAsksForAlive(chain, config)?.let(::colorsOf) ?: chain.proceed()
        }?.let(handles::add)
        ReflectHelper.hookAfter(module, "${id}_listener", constructor) { chain, _ ->
            val which = chain.getArg(1) as? Int ?: 0
            val callback = chain.getArg(3)
            if (chain.getArg(2) == HOME && which and WallpaperManager.FLAG_SYSTEM != 0 && callback != null) {
                handler.post {
                    homes += callback
                    follow(config)
                    refresh(config)
                }
            }
        }?.let(handles::add)
        ReflectHelper.hookSafe(module, "${id}_send", send) { chain ->
            val context = if (config.moduleEnabled && chain.getArg(2) == WallpaperManager.FLAG_SYSTEM) application() else null
            val depths = chain.getArg(1) as? Map<*, *>
            if (context == null || depths == null || !isAliveAtHome(context)) return@hookSafe chain.proceed()
            val palettes = chain.getArg(0) as? Map<*, *> ?: emptyMap<String, Any>()
            handler.post {
                lastPalettes = palettes
                lastDepths = depths
            }
            chain.proceed(arrayOf(chain.getArg(0), withStatusBar(depths, isLight(context)), chain.getArg(2)))
        }?.let(handles::add)
        return handles
    }

    /** The context if the home screen asks about its own wallpaper and that is Alive. System UI has to get the truth. */
    private fun homeAsksForAlive(chain: XposedInterface.Chain, config: HookConfigStore): Context? {
        if (!config.moduleEnabled || chain.getArg(0) != WallpaperManager.FLAG_SYSTEM) return null
        val uid = Binder.getCallingUid()
        val context = application() ?: return null
        val identity = Binder.clearCallingIdentity()
        try {
            return context.takeIf { HOME in it.packageManager.getPackagesForUid(uid).orEmpty() && isAliveAtHome(it) }
        } finally {
            Binder.restoreCallingIdentity(identity)
        }
    }

    /** As HyperOS builds them for its own wallpapers: one colour and what text fits. */
    private fun colorsOf(context: Context): WallpaperColors? =
        WallpaperManager.getInstance(context).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
            ?.let { WallpaperColors(it.primaryColor, null, null, it.colorHints) }

    @SuppressLint("MissingPermission")
    private fun follow(config: HookConfigStore) {
        if (following) return
        val context = application() ?: return
        following = true
        WallpaperManager.getInstance(context).addOnColorsChangedListener({ _, which ->
            if (which and WallpaperManager.FLAG_SYSTEM != 0) refresh(config)
        }, handler)
        context.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = refresh(config)
        }, IntentFilter(Intent.ACTION_USER_UNLOCKED), null, handler, Context.RECEIVER_NOT_EXPORTED)
    }

    /** More than once, as the home screen may still be starting and drops what comes too early. */
    private fun refresh(config: HookConfigStore) {
        handler.removeCallbacksAndMessages(REFRESH)
        for (delay in longArrayOf(500L, 3_000L, 10_000L)) handler.postDelayed({ sendAll(config) }, REFRESH, delay)
    }

    private fun sendAll(config: HookConfigStore) {
        val context = application() ?: return
        if (!config.moduleEnabled || !isAliveAtHome(context)) return
        homes.removeAll { (ReflectHelper.invokeMethod(it, "asBinder") as? android.os.IBinder)?.isBinderAlive == false }
        // The hook above fits the values to the wallpaper.
        for (home in homes) ReflectHelper.invokeMethod(home, SEND, lastPalettes, lastDepths, WallpaperManager.FLAG_SYSTEM)
    }

    private fun isAliveAtHome(context: Context) =
        WallpaperManager.getInstance(context).getWallpaperInfo(WallpaperManager.FLAG_SYSTEM)?.packageName == BuildConfig.APPLICATION_ID

    private fun isLight(context: Context): Boolean {
        val hints = WallpaperManager.getInstance(context).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)?.colorHints ?: 0
        return hints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT != 0
    }

    private fun application(): Context? = runCatching {
        Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null) as? Context
    }.getOrNull()

    internal companion object {
        private const val HOME = "com.miui.home"
        private const val SEND = "onPartColorComputeComplete"
        private const val STATUS_BAR = "status_bar_rect"
        private val REFRESH = Any()

        /** The table says for each area of the screen whether the wallpaper is dark there: 1, light: 0, or nothing is known: -1. */
        fun withStatusBar(depths: Map<*, *>, isLight: Boolean): Map<Any?, Any?> {
            val dark = if (isLight) 0 else 1
            val result = HashMap<Any?, Any?>(depths)
            for (key in depths.keys) if ((key as? String)?.startsWith(STATUS_BAR) == true) result[key] = dark
            result[STATUS_BAR] = dark
            return result
        }
    }
}
