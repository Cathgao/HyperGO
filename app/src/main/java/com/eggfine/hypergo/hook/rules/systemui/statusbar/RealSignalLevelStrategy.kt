package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.os.Handler
import android.os.Looper
import android.telephony.SignalStrength
import android.telephony.TelephonyManager
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Replaces HyperOS's inflated `miuiLevel` signal bar mapping with Android's standard
 * `SignalStrength.getLevel()` (computed from CarrierConfig/AOSP thresholds) in SystemUI.
 *
 * Verified against HyperOS 4 (`OS4.0.5.0.XOBCNXM`), and the classes and fields against 4.0.6 and 4.0.10:
 * - Modern pipeline (`MobileConnectionRepoImplInject$special$$inlined$map$1$2`) feeds
 *   `MobileConnectionRepoImplInject.primaryLevel` from `SignalStrength.getMiuiLevel()`.
 * - Legacy `MobileSignalController` also reads `SignalStrength.getMiuiLevel()`.
 */
class RealSignalLevelStrategy : HookStrategy {
    override val id: String = "statusbar_real_signal_level"
    override val targetPackage: String = "com.android.systemui"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val repoInjectRefs = CopyOnWriteArrayList<WeakReference<Any>>()

    @Volatile
    private var lastActive: Boolean = false

    // Always install when the module is active so toggling takes effect live without restarting SystemUI.
    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        ReflectHelper.findMethodExactOrR8(SignalStrength::class.java, "getMiuiLevel")?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_get_miui_level", m) { chain ->
                if (config.moduleEnabled && config.statusBar.mobileRealSignalLevel) {
                    val ss = chain.thisObject as? SignalStrength
                    if (ss != null) return@hookSafe ss.level
                }
                chain.proceed()
            }?.let(handles::add)
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.mobile.data.repository.MobileConnectionRepoImplInject"
        )?.let { injectCls ->
            ReflectHelper.findConstructors(injectCls).forEachIndexed { idx, ctor ->
                ReflectHelper.hookAfter(module, "${id}_repo_inject_$idx", ctor) { chain, _ ->
                    val instance = chain.thisObject ?: return@hookAfter
                    repoInjectRefs.add(WeakReference(instance))
                }?.let(handles::add)
            }
        }

        lastActive = config.moduleEnabled && config.statusBar.mobileRealSignalLevel
        config.addOnChangeListener { sb ->
            val nowActive = config.moduleEnabled && sb.mobileRealSignalLevel
            if (nowActive != lastActive) {
                lastActive = nowActive
                refreshPrimaryLevels()
            }
        }

        return handles
    }

    private fun refreshPrimaryLevels() {
        mainHandler.post {
            val tm = ReflectHelper.currentApplication()?.getSystemService(TelephonyManager::class.java) ?: return@post
            val dead = mutableListOf<WeakReference<Any>>()
            for (ref in repoInjectRefs) {
                val inject = ref.get()
                if (inject == null) {
                    dead.add(ref)
                    continue
                }
                runCatching {
                    val subId = ReflectHelper.getFieldValue<Int>(inject, "subId") ?: return@runCatching
                    val readonlyFlow = ReflectHelper.getFieldValue<Any>(inject, "primaryLevel") ?: return@runCatching
                    val stateFlow = ReflectHelper.getFieldValue<Any>(readonlyFlow, "\$\$delegate_0") ?: return@runCatching
                    val ss = tm.createForSubscriptionId(subId).signalStrength ?: return@runCatching
                    // Goes through our SignalStrength.getMiuiLevel() hook, so it matches the current toggle state.
                    val level = (ReflectHelper.invokeMethod(ss, "getMiuiLevel") as? Int) ?: return@runCatching
                    ReflectHelper.findMethodExactOrR8(stateFlow.javaClass, "setValue", Any::class.java)
                        ?.invoke(stateFlow, level)
                }
            }
            if (dead.isNotEmpty()) {
                repoInjectRefs.removeAll(dead.toSet())
            }
        }
    }
}
