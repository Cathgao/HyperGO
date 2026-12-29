package com.eggfine.hypergo.hook.rules.security

import android.content.Context
import com.eggfine.hypergo.hook.core.DexKitCacheManager
import com.eggfine.hypergo.hook.core.DexMethodDescriptor
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import org.luckypray.dexkit.query.FindClass
import org.luckypray.dexkit.query.FindMethod
import org.luckypray.dexkit.query.matchers.ClassMatcher
import org.luckypray.dexkit.query.matchers.MethodMatcher
import java.lang.reflect.Modifier

/** PowerCacheService builds the list in .power before the main process ever sees it. */
class PowerRankingStrategy : HookStrategy {
    override val id = "security_center_power_ranking"
    override val targetPackage = "com.miui.securitycenter"
    override fun matchesProcess(processName: String?) = isPowerProcess(processName)

    override fun isEnabled(config: HookConfigStore): Boolean {
        val security = config.system.security
        return config.moduleEnabled && (security.showBatteryScreenUsage || security.showBatteryHiddenAndSystem)
    }

    override fun install(
        module: XposedModule, classLoader: ClassLoader, config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        installPowerRankingHooks(module, classLoader, config, handles)
        if (isPowerUi(HookLogger.process)) {
            ScreenUsageDetails().install(module, classLoader, config, handles)
            installDisplayRows(module, classLoader, config, handles)
        }
        return handles
    }

    private fun installDisplayRows(
        module: XposedModule, loader: ClassLoader, config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val type = ReflectHelper.loadClassOrNull(loader, "com.miui.powercenter.legacypowerrank.BatteryData") ?: return
        val rows = runCatching { ScreenPowerRows(type) }.getOrElse {
            HookLogger.warn(module, "power_row_unsupported", "reason=${it.javaClass.simpleName}")
            return
        }
        val name = DexKitCacheManager.getOrFindClass("sc_power_history_rows") { bridge ->
            bridge.findClass(
                FindClass.create().matcher(ClassMatcher.create().usingStrings("other-displayName empty"))
            ).singleOrNull()?.name
        } ?: "com.miui.powercenter.batteryhistory.u"
        val owner = ReflectHelper.loadClassOrNull(loader, name) ?: return
        val group = owner.declaredMethods.singleOrNull {
            Modifier.isStatic(it.modifiers) && it.returnType == List::class.java &&
                it.parameterTypes.contentEquals(arrayOf(List::class.java, Context::class.java))
        } ?: return
        ReflectHelper.hookSafe(module, "${id}_screen_row", group) { chain ->
            if (!config.moduleEnabled || !config.system.security.showBatteryScreenUsage) return@hookSafe chain.proceed()
            val data = chain.getArg(0) as? List<*> ?: return@hookSafe chain.proceed()
            val displayed = rows.separate(data) ?: return@hookSafe chain.proceed()
            val values = if (displayed === data) chain.proceed() else chain.proceed(arrayOf(displayed, chain.getArg(1)))
            val grouped = values as? List<*> ?: return@hookSafe values
            rows.restoreSmallScreen(displayed, grouped)
        }?.let(handles::add)
    }

    private fun installPowerRankingHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val powerHolderName = DexKitCacheManager.getOrFindClass("sc_power_rank_holder") { bridge ->
            bridge.findClass(
                FindClass.create().matcher(
                    ClassMatcher.create()
                        .usingStrings("not support screenPowerSplit", "PowerRankHelperHolder")
                )
            ).singleOrNull()?.name
        } ?: "com.miui.powercenter.legacypowerrank.f"

        val powerHolderCls = ReflectHelper.loadClassOrNull(classLoader, powerHolderName)
            ?: ReflectHelper.loadClassOrNull(classLoader, "com.miui.powercenter.legacypowerrank.f")
            ?: return

        val hideAndroidSysDesc = DexKitCacheManager.getOrFindMethod("sc_power_hide_android_sys") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .declaredClass(powerHolderCls.name)
                        .returnType("boolean")
                        .paramCount(0)
                        .usingStrings("ishtar", "nuwa", "fuxi")
                )
            ).singleOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        } ?: DexMethodDescriptor(powerHolderCls.name, "o")

        val hideAndroidSysMethodName = hideAndroidSysDesc.methodName

        // Locate static misc drainType whitelist HashSet<Integer> (`l` on OS4.0.6.0, initialized with `2` = PHONE)
        // and throttle timestamp (`g` on OS4.0.6.0, `private static volatile long`).
        val miscWhitelistSetField = powerHolderCls.declaredFields.singleOrNull { f ->
            Modifier.isStatic(f.modifiers) &&
                Modifier.isFinal(f.modifiers) &&
                HashSet::class.java == f.type
        }?.apply { runCatching { isAccessible = true } }

        val lastRefreshTimeField = powerHolderCls.declaredFields.singleOrNull { f ->
            Modifier.isStatic(f.modifiers) && Modifier.isVolatile(f.modifiers) && f.type == Long::class.javaPrimitiveType
        }?.apply { runCatching { isAccessible = true } }

        // Keep any screen entry the host supplied. Never remove it when our switch turns off.
        var addedScreen = false
        var previous = -1
        fun syncMiscWhitelistAndCacheState() {
            val sec = config.system.security
            val showScreen = config.moduleEnabled && sec.showBatteryScreenUsage
            val showHidden = config.moduleEnabled && sec.showBatteryHiddenAndSystem
            val snapshot = (if (showScreen) 1 else 0) or (if (showHidden) 2 else 0)
            synchronized(powerHolderCls) {
                @Suppress("UNCHECKED_CAST")
                val whitelist = miscWhitelistSetField?.get(null) as? HashSet<Any?>
                if (whitelist != null && whitelist.all { it is Int }) {
                    if (showScreen && whitelist.add(SCREEN)) addedScreen = true
                    if (!showScreen && addedScreen) {
                        whitelist.remove(SCREEN)
                        addedScreen = false
                    }
                }
                if (previous != snapshot) {
                    if (previous != -1) lastRefreshTimeField?.setLong(null, 0L)
                    previous = snapshot
                }
            }
        }

        syncMiscWhitelistAndCacheState()
        config.addOnSystemChangeListener { syncMiscWhitelistAndCacheState() }

        // Hook entry refreshStats() (`s()V` / `t()V`) so `l` and cache TTL stay synced right before computation
        val refreshStatsDesc = DexKitCacheManager.getOrFindMethod("sc_power_refresh_stats") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .declaredClass(powerHolderCls.name)
                        .returnType("void")
                        .paramCount(0)
                        .usingStrings("refreshStats throttled, age=")
                )
            ).singleOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        } ?: DexMethodDescriptor(powerHolderCls.name, "s")

        refreshStatsDesc.resolve(classLoader)?.let { refreshMethod ->
            ReflectHelper.hookSafe(module, "${id}_power_refresh_sync", refreshMethod) { chain ->
                syncMiscWhitelistAndCacheState()
                chain.proceed()
            }?.let { handles.add(it) }
        }

        // n() and p() are one-field readers. ART can inline them in the actual producer.
        val producer = DexKitCacheManager.getOrFindMethod("sc_power_compute_stats") { bridge ->
            val method = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create().declaredClass(powerHolderCls.name).returnType("void")
                        .paramCount(0).usingStrings("refreshStats begin", "getMiscUsageList")
                )
            ).singleOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(method.className, method.methodName, method.paramTypeNames)
        } ?: DexMethodDescriptor(powerHolderCls.name, "t")
        producer.resolve(classLoader)?.takeIf { Modifier.isStatic(it.modifiers) && it.returnType == Void.TYPE }
            ?.let { runCatching { module.deoptimize(it) } }

        // Hook the 3 static () -> boolean gate methods on PowerRankHelperHolder:
        // - `o()` (`hideAndroidSysMethodName`): hides Android System (`uid == 1000`) -> controlled by `showBatteryHiddenAndSystem`
        // - `p()` (`Modifier.isPublic`): hides non-launcher apps & restricts misc list -> controlled by `showBatteryHiddenAndSystem`
        // - `n()` (`!Modifier.isPublic && name != o`): removes `drainType == 5` (Screen & screen-on time) -> controlled by `showBatteryScreenUsage`
        val gates = powerHolderCls.declaredMethods.filter {
            Modifier.isStatic(it.modifiers) && it.parameterCount == 0 && it.returnType == Boolean::class.javaPrimitiveType
        }
        val screen = gates.singleOrNull { !Modifier.isPublic(it.modifiers) && it.name != hideAndroidSysMethodName }
        val launcher = gates.singleOrNull { Modifier.isPublic(it.modifiers) && it.name != hideAndroidSysMethodName }
        for (method in gates) {
            if (method !== screen && method !== launcher && method.name != hideAndroidSysMethodName) continue
            method.isAccessible = true
            val methodName = method.name
            ReflectHelper.hookSafe(module, "${id}_power_gate_$methodName", method) { chain ->
                val sec = config.system.security
                val disableFilter = if (method === screen) sec.showBatteryScreenUsage else sec.showBatteryHiddenAndSystem
                if (config.moduleEnabled && disableFilter) false else chain.proceed()
            }?.let(handles::add)
        }
    }

    private companion object {
        const val SCREEN = 5
    }
}
