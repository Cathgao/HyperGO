package com.eggfine.hypergo.hook.rules.framework

import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.SystemClock
import android.os.UserManager
import android.provider.Settings
import com.eggfine.hypergo.BuildConfig
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.Collections
import java.util.WeakHashMap

/**
 * Since Android 17 the system tells a wallpaper that the lock screen comes or goes only if its app holds a
 * permission that ordinary apps cannot get. The Alive wallpapers move at exactly that moment.
 */
class AliveKeyguardStrategy : HookStrategy {
    override val id = "alive_wallpaper_keyguard"
    override val targetPackage = "system"
    override val isSystemServer = true

    override fun install(module: XposedModule, classLoader: ClassLoader, config: HookConfigStore): List<XposedInterface.HookHandle> {
        val service = ReflectHelper.loadClassOrNull(classLoader, "com.android.server.wallpaper.WallpaperManagerService", module)
            ?: return emptyList()
        // Earlier systems tell every wallpaper and have no such check.
        val check = service.declaredMethods.singleOrNull { m ->
            m.name == "hasPermission" && m.returnType == Boolean::class.javaPrimitiveType && m.parameterTypes.size == 2 &&
                m.parameterTypes[0].simpleName == "WallpaperData" && m.parameterTypes[1] == String::class.java
        } ?: return emptyList()
        return listOfNotNull(ReflectHelper.hookSafe(module, id, check) { chain ->
            val allowed = chain.proceed()
            if (allowed == true || !config.moduleEnabled || chain.getArg(1) != KEYGUARD_STATE) return@hookSafe allowed
            componentOf(chain.getArg(0))?.packageName == BuildConfig.APPLICATION_ID
        })
    }

    private companion object {
        const val KEYGUARD_STATE = "android.permission.SUBSCRIBE_TO_KEYGUARD_LOCKED_STATE"
    }
}

/**
 * HyperOS freezes apps in the background. It spares the wallpaper only while the screen is on, not at all after a
 * restart, and with the screen off only its own. A frozen wallpaper cannot draw the always-on scene and misses
 * that the phone was unlocked.
 */
class AliveFreezeStrategy : HookStrategy {
    override val id = "alive_wallpaper_freeze"
    override val targetPackage = "system"
    override val isSystemServer = true

    /** The `WallpaperData` that show Alive now. */
    private val shown: MutableSet<Any> = Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))

    override fun install(module: XposedModule, classLoader: ClassLoader, config: HookConfigStore): List<XposedInterface.HookHandle> {
        val wallpapers = ReflectHelper.loadClassOrNull(classLoader, "com.android.server.wallpaper.WallpaperManagerService", module)
        val attach = wallpapers?.let { ReflectHelper.findMethodByNameOrR8(it, "attachServiceLocked", 2) }
        val detach = wallpapers?.let { ReflectHelper.findMethodByNameOrR8(it, "detachWallpaperLocked", 1) }
        val policy = ReflectHelper.loadClassOrNull(classLoader, "com.miui.server.greeze.power.PolicyMaker", module)
        val allow = policy?.let { ReflectHelper.findMethodExactOrR8(it, "isAllowFreeze", Int::class.javaPrimitiveType!!) }
        val mode = ReflectHelper.loadClassOrNull(classLoader, "com.miui.server.greeze.AurogonImmobulusMode", module)
        val known = mode?.let { ReflectHelper.findMethodExactOrR8(it, "isWallPaperApp", String::class.java) }
        if (attach == null || detach == null || allow == null && known == null) return emptyList()

        val handles = mutableListOf<XposedInterface.HookHandle>()
        ReflectHelper.hookAfter(module, "${id}_attach", attach) { chain, _ ->
            val data = chain.getArg(1) ?: return@hookAfter
            if (componentOf(data)?.packageName == BuildConfig.APPLICATION_ID) shown += data else shown -= data
        }?.let(handles::add)
        ReflectHelper.hookBefore(module, "${id}_detach", detach) { chain ->
            chain.getArg(0)?.let { shown -= it }
        }?.let(handles::add)
        allow?.let {
            ReflectHelper.hookSafe(module, "${id}_allow", it) { chain ->
                if (!config.moduleEnabled || shown.isEmpty()) return@hookSafe chain.proceed()
                val service = ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(chain.thisObject, "mMode"), "getService")
                val name = ReflectHelper.invokeMethod(service, "getPackageNameFromUid", chain.getArg(0))
                if (name != BuildConfig.APPLICATION_ID) chain.proceed()
                else ReflectHelper.getStaticFieldValue<Int>(policy, "CANNOT_FREEZE") ?: chain.proceed()
            }?.let(handles::add)
        }
        known?.let {
            ReflectHelper.hookSafe(module, "${id}_known", it) { chain ->
                chain.proceed() == true || config.moduleEnabled && chain.getArg(0) == BuildConfig.APPLICATION_ID && shown.isNotEmpty()
            }?.let(handles::add)
            // So short that it may have been inlined into its callers.
            for (caller in ReflectHelper.findAllMethodsByNameOrR8(mode, "checkCondition")) runCatching { module.deoptimize(caller) }
        }
        return handles
    }
}

private fun componentOf(wallpaperData: Any?): ComponentName? =
    ReflectHelper.invokeMethod(wallpaperData, "getComponent") as? ComponentName
        ?: ReflectHelper.getFieldValue<ComponentName>(wallpaperData, "wallpaperComponent")

/**
 * HyperOS shows the wallpaper in the always-on display only for wallpapers of its own. With any other one it takes
 * the choice away from the settings and switches it off. The Alive wallpapers bring a scene made for it.
 */
class AliveAodStrategy : HookStrategy {
    override val id = "alive_wallpaper_aod"
    override val targetPackage = "com.android.systemui"

    /** Until then the system may still show a stand-in, as it cannot start the wallpaper before the first unlock. */
    @Volatile
    private var settlesAt = 0L

    override fun install(module: XposedModule, classLoader: ClassLoader, config: HookConfigStore): List<XposedInterface.HookHandle> {
        val wallpapers = ReflectHelper.loadClassOrNull(classLoader, "com.android.keyguard.wallpaper.MiuiKeyguardWallPaperManager", module)
        val manager = ReflectHelper.loadClassOrNull(classLoader, "com.android.keyguard.fullaod.MiuiFullAodManager", module)
        val check = wallpapers?.let { ReflectHelper.findMethodExactOrR8(it, "isMiuiWallpaperComponentUsing") }
        if (check == null || manager == null) return emptyList()

        val handles = mutableListOf<XposedInterface.HookHandle>()
        ReflectHelper.hookSafe(module, id, check) { chain ->
            val own = chain.proceed()
            if (own != false || !config.moduleEnabled) return@hookSafe own
            val context = ReflectHelper.getFieldValue<Context>(chain.thisObject, "mContext") ?: return@hookSafe own
            allows(
                packageName = livePackage(context),
                settled = SystemClock.elapsedRealtime() >= settlesAt,
                before = Settings.Secure.getInt(context.contentResolver, SUPPORT, 0) == 1
            )
        }?.let(handles::add)
        // The check is short enough to have been inlined into its callers.
        for (name in REFRESH) for (caller in ReflectHelper.findAllMethodsByNameOrR8(manager, name)) runCatching { module.deoptimize(caller) }

        for (constructor in ReflectHelper.findConstructors(manager)) {
            ReflectHelper.hookSafe(module, "${id}_manager", constructor) { chain ->
                val context = chain.args.firstNotNullOfOrNull { it as? Context }
                if (context != null && context.getSystemService(UserManager::class.java)?.isUserUnlocked == false) settlesAt = Long.MAX_VALUE
                val result = chain.proceed()
                if (context != null) follow(context, chain.thisObject, config)
                result
            }?.let(handles::add)
        }
        return handles
    }

    /** The system asks only when it changes the wallpaper itself, not when the first unlock brings Alive back. */
    private fun follow(context: Context, manager: Any?, config: HookConfigStore) {
        val handler = ReflectHelper.getFieldValue<Handler>(manager, "mHandler") ?: return
        val refresh = Runnable { if (config.moduleEnabled) for (name in REFRESH) ReflectHelper.invokeMethod(manager, name) }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_USER_UNLOCKED) settlesAt = SystemClock.elapsedRealtime() + SETTLE_MS
                handler.removeCallbacks(refresh)
                for (delay in longArrayOf(500L, 4_000L, SETTLE_MS + 500L)) handler.postDelayed(refresh, delay)
            }
        }
        @Suppress("DEPRECATION")
        val changes = IntentFilter(Intent.ACTION_USER_UNLOCKED).apply { addAction(Intent.ACTION_WALLPAPER_CHANGED) }
        context.registerReceiver(receiver, changes, null, handler, Context.RECEIVER_NOT_EXPORTED)
    }

    private fun livePackage(context: Context): String? {
        val manager = WallpaperManager.getInstance(context)
        // Without a wallpaper of its own the lock screen shows the one of the home screen.
        return (manager.getWallpaperInfo(WallpaperManager.FLAG_LOCK) ?: manager.getWallpaperInfo(WallpaperManager.FLAG_SYSTEM))?.packageName
    }

    internal companion object {
        private const val SUPPORT = "full_screen_aod_support"
        private const val SETTLE_MS = 12_000L
        private val REFRESH = arrayOf("onWallpaperChanged", "updateSettings")

        /**
         * Whether the lock screen's wallpaper, one that is not from HyperOS, may stay in the always-on display.
         * A wrong "no" also switches the user's choice off, so until the wallpaper has [settled] the answer from [before] stays.
         */
        fun allows(packageName: String?, settled: Boolean, before: Boolean): Boolean =
            packageName == BuildConfig.APPLICATION_ID || !settled && before
    }
}
