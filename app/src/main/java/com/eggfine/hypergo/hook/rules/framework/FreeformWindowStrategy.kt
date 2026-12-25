package com.eggfine.hypergo.hook.rules.framework

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Handler
import android.os.HandlerThread
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * Floating windows (`system_server`): number of open windows and pausing at the screen edge.
 *
 * Verified against `miui-services.jar` of Xiaomi 17 Pro (`OS4.0.6.0.XBLCNXM`):
 * 1. `unlockFreeformLimit`:
 *    `MiuiFreeFormStackDisplayStrategy.getMaxMiuiFreeFormStackCount(String, MiuiFreeFormActivityStack)I`
 *    returns 2 (1 in some split screen layouts). `onMiuiFreeFormStasckAdded` closes the bottom window
 *    when there are more. Desktop mode has a limit of its own (4) and 0 means "no floating windows";
 *    both stay as they are.
 * 2. `keepPinnedFreeformActive`:
 *    `MiuiFreeFormGestureController.needForegroundPin(MiuiFreeFormActivityStack)Z` decides whether a
 *    window docked at the edge keeps running. Only games, allowlisted apps and some apps that are
 *    playing audio do. `Miui-WindowManager-Shell.jar` asks through `shouldForegroundPin(int)`, so
 *    System UI needs no hook.
 * 3. `forceFreeform`:
 *    Everything that asks whether an app may be in a floating window, in this process and in others
 *    (`MiuiMultiWindowUtils.packageSupportFreeform`), reads the lists of `MiuiMultiWindowAdapter` here.
 *    Apps on `getFreeformResizeableWhiteList` pass even if they are on the block list or declare that they
 *    cannot be resized (`ActivityTaskManagerServiceImpl.getTaskResizeableForFreeform`,
 *    `MiuiMultiTaskManager.isValidWindowingModeForTask`), so include launcher packages regardless of orientation.
 *    The separate landscape-game path is optional on HyperOS. App lock is checked before these lists.
 */
class FreeformWindowStrategy : HookStrategy {
    override val id: String = "system_freeform_window"
    override val targetPackage: String = "system"
    override val isSystemServer: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.framework.isFreeformActive()

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        val fw = config.system.framework

        if (fw.unlockFreeformLimit) {
            ReflectHelper.loadClassOrNull(
                classLoader,
                "com.android.server.wm.MiuiFreeFormStackDisplayStrategy",
                module
            )?.let { cls ->
                val target = ReflectHelper.findMethodByNameOrR8(cls, "getMaxMiuiFreeFormStackCount", 2)
                    ?.takeIf { it.returnType == Int::class.javaPrimitiveType }
                if (target == null) {
                    HookLogger.warn(module, "method_missing", "id=$id method=getMaxMiuiFreeFormStackCount")
                    return@let
                }
                ReflectHelper.hookSafe(module, "${id}_max_count", target) { chain ->
                    val stock = chain.proceed()
                    if (stock is Int && stock in 1 until DESKTOP_MODE_LIMIT &&
                        config.moduleEnabled && config.system.framework.unlockFreeformLimit
                    ) {
                        Int.MAX_VALUE
                    } else {
                        stock
                    }
                }?.let { handles.add(it) }
                // A private method with one caller may have been inlined into it.
                for (caller in ReflectHelper.findAllMethodsByNameOrR8(cls, "onMiuiFreeFormStasckAdded")) {
                    runCatching { module.deoptimize(caller) }
                }
            }
        }

        if (fw.keepPinnedFreeformActive) {
            ReflectHelper.loadClassOrNull(
                classLoader,
                "com.android.server.wm.MiuiFreeFormGestureController",
                module
            )?.let { cls ->
                val target = ReflectHelper.findMethodByNameOrR8(cls, "needForegroundPin", 1)
                    ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
                if (target == null) {
                    HookLogger.warn(module, "method_missing", "id=$id method=needForegroundPin")
                    return@let
                }
                ReflectHelper.hookSafe(module, "${id}_foreground_pin", target) { chain ->
                    if (config.moduleEnabled && config.system.framework.keepPinnedFreeformActive) {
                        true
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        if (fw.forceFreeform) {
            fun isOn() = config.moduleEnabled && config.system.framework.forceFreeform
            ReflectHelper.loadClassOrNull(classLoader, "android.util.MiuiMultiWindowAdapter", module)?.let { cls ->
                val apps = LaunchableApps(module, classLoader)
                ReflectHelper.findMethodByNameOrR8(cls, "getFreeformResizeableWhiteList", 0)?.let { target ->
                    ReflectHelper.hookSafe(module, "${id}_allowed", target) { chain ->
                        val stock = chain.proceed()
                        if (!isOn() || stock !is List<*>) return@hookSafe stock
                        mergeFreeformPackages(stock, apps.packages)
                    }?.let { handles.add(it) }
                } ?: HookLogger.warn(module, "method_missing", "id=$id method=getFreeformResizeableWhiteList")
                listOfNotNull(
                    ReflectHelper.findMethodByNameOrR8(cls, "getFreeformBlackList", 0),
                    ReflectHelper.findMethodByNameOrR8(cls, "getAbnormalFreeformBlackList", 1)
                ).forEach { target ->
                    ReflectHelper.hookSafe(module, "${id}_blocked_${target.name}", target) { chain ->
                        val stock = chain.proceed()
                        if (!isOn() || stock !is List<*>) return@hookSafe stock
                        val allowed = apps.packages
                        if (allowed.isEmpty()) stock else stock.filterNotTo(ArrayList()) { it in allowed }
                    }?.let { handles.add(it) }
                }
                // Short methods may have been inlined into those that call them.
                ReflectHelper.findMethodByNameOrR8(cls, "inFreeformWhiteList", 1)?.let { runCatching { module.deoptimize(it) } }
                ReflectHelper.loadClassOrNull(classLoader, "com.android.server.wm.MiuiFreeformServiceImpl")?.let { service ->
                    for (name in listOf("getFreeformResizeableWhiteList", "getFreeformBlackList", "getAbnormalFreeformBlackList", "inFreeformWhiteList")) {
                        for (caller in ReflectHelper.findAllMethodsByNameOrR8(service, name)) runCatching { module.deoptimize(caller) }
                    }
                }
            }
        }

        return handles
    }

    /** Warm up outside the window manager lock, before the first launcher query can cache an empty list. */
    private class LaunchableApps(private val module: XposedModule, private val classLoader: ClassLoader) {
        @Volatile
        var packages: Set<String> = emptySet()
            private set
        private val handler = Handler(HandlerThread("HyperGO-freeform").apply { start() }.looper)

        private fun prepare() {
            val context = systemContext()
            if (context == null || !isReady(context)) {
                handler.postDelayed(::prepare, RETRY_MS)
                return
            }
            runCatching {
                val filter = IntentFilter().apply {
                    addAction(Intent.ACTION_PACKAGE_ADDED)
                    addAction(Intent.ACTION_PACKAGE_REMOVED)
                    addAction(Intent.ACTION_PACKAGE_CHANGED)
                    addDataScheme("package")
                }
                context.registerReceiver(object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) {
                        handler.removeCallbacks(update)
                        handler.postDelayed(update, SETTLE_MS)
                    }
                }, filter, null, handler)
            }.onFailure { HookLogger.error(module, "freeform_receiver_failed", "reason=register", it) }
            update.run()
        }

        private var attempts = 0
        private val update = Runnable { reload() }

        private fun retryLoad() {
            if (++attempts <= MAX_RETRIES) handler.postDelayed(update, RETRY_MS)
        }

        private fun reload() {
            runCatching {
                val context = checkNotNull(systemContext())
                val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val next = context.packageManager.queryIntentActivities(
                    launcher, PackageManager.MATCH_DIRECT_BOOT_AWARE or PackageManager.MATCH_DIRECT_BOOT_UNAWARE
                ).mapNotNullTo(LinkedHashSet()) { it.activityInfo?.packageName?.takeIf(String::isNotBlank) }
                if (next.isEmpty()) {
                    // During early boot the package manager can be reachable before it has indexed launchers.
                    retryLoad()
                } else {
                    attempts = 0
                    packages = next
                    HookLogger.debug { "freeform launcher packages=${packages.size}" }
                }
            }.onFailure {
                HookLogger.error(module, "freeform_apps_failed", "reason=query", it)
                if (packages.isEmpty()) retryLoad()
            }
        }

        init {
            handler.post(::prepare)
        }

        private fun isReady(context: Context): Boolean = runCatching { context.packageManager.isSafeMode; true }.getOrDefault(false)

        private fun systemContext(): Context? = runCatching {
            val thread = classLoader.loadClass("android.app.ActivityThread")
            val current = ReflectHelper.invokeStaticMethod(thread, "currentActivityThread")
            ReflectHelper.invokeMethod(current, "getSystemContext") as? Context
        }.getOrNull()

        private companion object {
            const val MAX_RETRIES = 20
            const val RETRY_MS = 3000L
            const val SETTLE_MS = 1500L
        }
    }

    private companion object {
        const val DESKTOP_MODE_LIMIT = 4
    }
}

/** Keep the vendor entries in order and never mutate the list owned by the framework. */
internal fun mergeFreeformPackages(stock: List<*>, launchers: Set<String>): List<*> =
    if (launchers.isEmpty()) stock else ArrayList(LinkedHashSet(stock).apply { addAll(launchers) })
