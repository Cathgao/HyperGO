package com.eggfine.hypergo.hook.rules.ai

import android.provider.Settings
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

private const val PKG_CONTENTCATCHER = "com.miui.contentcatcher"

/**
 * HyperOS 4 ContentCatcher (`com.miui.contentcatcher`) recognize-blacklist unlock.
 *
 * Bytecode-verified against real Xiaomi 17 Pro (`OS4.0.6.0.XBLCNXM`, Android 17)
 * `/product/app/ContentCatcherOS4/ContentCatcherOS4.apk`:
 * - `com.miui.contentcatcher.Interceptor.notifyActivityResume()`:
 *   Reads `Settings.Global["taplus_blacklist"]` via `t.b`, blocks `com.miui.personalassistant`
 *   and blacklisted packages, then stores the gate in `this.d.r` (`u.a.r`).
 * - `com.miui.contentcatcher.service.config.a.d(...)`:
 *   Filters `miui.contentcatcher.sdk.data.FeatureInfo` via `FeatureInfo.getBlackList()`.
 */
class ContentCatcherHookStrategy : HookStrategy {
    override val id: String = "hyper_ai_contentcatcher"
    override val targetPackage: String = PKG_CONTENTCATCHER
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled && config.system.hyperAi.unlockRecognizeBlacklist
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        // 1. Interceptor.notifyActivityResume(): bypass taplus_blacklist & personalassistant gate
        ReflectHelper.loadClassOrNull(classLoader, "com.miui.contentcatcher.Interceptor")?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "notifyActivityResume")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_interceptor_resume", m) { chain ->
                    val res = chain.proceed()
                    if (config.moduleEnabled && config.system.hyperAi.unlockRecognizeBlacklist) {
                        val interceptor = chain.thisObject
                        if (interceptor != null) {
                            val longPressOn = ReflectHelper.getFieldValue<Boolean>(interceptor, "l") == true
                            val doubleFingerOn = ReflectHelper.getFieldValue<Boolean>(interceptor, "m") == true
                            if (longPressOn || doubleFingerOn) {
                                val inputListener = ReflectHelper.getFieldValue<Any>(interceptor, "d")
                                if (inputListener != null) {
                                    ReflectHelper.setFieldValue(inputListener, "r", true)
                                }
                            }
                        }
                    }
                    res
                }?.let { handles.add(it) }
            }
        }

        // 2. FeatureInfo.getBlackList(): clear per-activity capture blacklist in ConfigHelper
        ReflectHelper.loadClassOrNull(classLoader, "miui.contentcatcher.sdk.data.FeatureInfo")?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "getBlackList")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_feature_info_blacklist", m) { chain ->
                    if (config.moduleEnabled && config.system.hyperAi.unlockRecognizeBlacklist) {
                        emptySet<String>()
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        return handles
    }
}
