package com.eggfine.hypergo.hook.rules.ai

import android.os.Bundle
import com.eggfine.hypergo.hook.core.DexKitCacheManager
import com.eggfine.hypergo.hook.core.DexMethodDescriptor
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import org.luckypray.dexkit.query.FindMethod
import org.luckypray.dexkit.query.matchers.MethodMatcher

private const val PKG_AISERVICE = "com.xiaomi.aiservice"

/**
 * HyperOS 4 On-Device AI Service (`com.xiaomi.aiservice`) openness strategy:
 * - `u1.a.a(AIRequest): boolean` (`AuthManager`): bypass proprietary AES `appCode` caller gate so
 *   on-device AI writing/memory APIs stay accessible.
 * - `com.xiaomi.taiyi.sdk.base.data.AIDetail.setAllowInternal(boolean)`: allow shared/internal
 *   on-device AI capability descriptors for client callers.
 * - `com.xiaomi.aiservice.core.AICoreProvider.call("llmSupportForSetting", ...)`: ensure local LLM
 *   setting entry reports supported (`Status = 0`).
 *
 * Bytecode-verified against real Xiaomi 17 Pro (`OS4.0.6.0.XBLCNXM`, 13 MB, 1 DEX).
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

        // 1. u1.a.a(AIRequest): boolean (AuthManager)
        val aiRequestCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.taiyi.sdk.transfer.data.AIRequest"
        )
        val authMethod = if (aiRequestCls != null) {
            ReflectHelper.loadClassOrNull(classLoader, "u1.a")?.let { cls ->
                val hasCacheMap = ReflectHelper.findFieldOrNull(cls, "a")?.type == LinkedHashMap::class.java
                if (hasCacheMap) {
                    ReflectHelper.findMethodExactOrR8(cls, "a", aiRequestCls)
                        ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
                } else {
                    null
                }
            }
        } else {
            null
        } ?: DexKitCacheManager.getOrFindMethod("aiservice_auth_manager_authorize") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(THIRD_PARTY_EXCLUDE_PACKAGES)
                    matcher(
                        MethodMatcher.create()
                            .returnType("boolean")
                            .paramTypes("com.xiaomi.taiyi.sdk.transfer.data.AIRequest")
                            .usingStrings("AuthManager", " skip by auth disable!")
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        authMethod?.let { m ->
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
