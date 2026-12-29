package com.eggfine.hypergo.hook.rules.ai

import android.os.Bundle
import com.eggfine.hypergo.hook.compat.AiServiceTargets
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

private const val PKG_AISERVICE = "com.xiaomi.aiservice"

/**
 * The AI service on the device (`com.xiaomi.aiservice`):
 * - `AuthManager` lets every caller in, so that writing and memory work.
 * - `AIDetail.setAllowInternal(boolean)`: allow shared/internal on-device AI capability descriptors for client callers.
 * - `AICoreProvider.call("llmSupportForSetting", ...)`: ensure local LLM setting entry reports supported (`Status = 0`).
 *
 * What goes by another name in every version stands in [AiServiceTargets].
 */
class AiServiceHookStrategy : HookStrategy {
    override val id: String = "hyper_ai_aiservice"
    override val targetPackage: String = PKG_AISERVICE
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled && config.system.hyperAi.unlockGlobalAiWritingAndMemory
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        // 1. AuthManager
        AiServiceTargets.isAllowed.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_auth_manager_authorize", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.unlockGlobalAiWritingAndMemory) {
                    true
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        // 2. AIDetail.setAllowInternal(boolean) (unobfuscated SDK class)
        ReflectHelper.loadClassOrNull(classLoader, "com.xiaomi.taiyi.sdk.base.data.AIDetail")?.let { cls ->
            ReflectHelper.findMethodExactOrR8(
                cls,
                "setAllowInternal",
                Boolean::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_aidetail_allow_internal", m) { chain ->
                    if (config.moduleEnabled && config.system.hyperAi.unlockGlobalAiWritingAndMemory) {
                        if ((chain.args.getOrNull(0) as? Boolean) == false) {
                            return@hookSafe chain.proceed(arrayOf(true))
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 3. AICoreProvider.call("llmSupportForSetting", ...) (unobfuscated)
        ReflectHelper.loadClassOrNull(classLoader, "com.xiaomi.aiservice.core.AICoreProvider")?.let { cls ->
            ReflectHelper.findMethodExactOrR8(
                cls,
                "call",
                String::class.java,
                String::class.java,
                Bundle::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_core_provider_llm_support", m) { chain ->
                    val res = chain.proceed()
                    if (config.moduleEnabled && config.system.hyperAi.unlockGlobalAiWritingAndMemory) {
                        val method = chain.args.getOrNull(0) as? String
                        if (method == "llmSupportForSetting" && res is Bundle) {
                            if (res.getInt("Status", -1) != 0) {
                                res.putInt("Status", 0)
                            }
                        }
                    }
                    res
                }?.let { handles.add(it) }
            }
        }

        return handles
    }
}
