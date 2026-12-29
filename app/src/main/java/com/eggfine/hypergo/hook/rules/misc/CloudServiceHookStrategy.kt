package com.eggfine.hypergo.hook.rules.misc

import android.content.Context
import com.eggfine.hypergo.hook.core.DexKitCacheManager
import com.eggfine.hypergo.hook.core.DexMethodDescriptor
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * 5. Xiaomi Cloud Service (`com.miui.cloudservice` 1.12.0.10.25) hidden sync item list restore.
 */
class CloudServiceHookStrategy : HookStrategy {
    override val id: String = "util_cloudservice_unlock_sync"
    override val targetPackage: String = "com.miui.cloudservice"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled && config.system.utilitiesIme.cloudAndPasswordsUnlockSync
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        val filterMethod = DexKitCacheManager.getOrFindMethod("cloudservice_sync_filter") { bridge ->
            val match = bridge.findMethod {
                matcher {
                    usingStrings("support_google_csp_sync")
                    returnType = "void"
                }
            }.firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(
                className = match.className,
                methodName = match.methodName,
                paramTypeNames = match.paramTypeNames
            )
        }?.resolve(classLoader) ?: ReflectHelper.loadClassOrNull(classLoader, "Y4.a\$c")?.let {
            ReflectHelper.findMethodExactOrR8(it, "a", Context::class.java, List::class.java)
        }

        if (filterMethod != null) {
            ReflectHelper.hookSafe(module, "${id}_sync_list_keep_all", filterMethod) { chain ->
                if (config.moduleEnabled && config.system.utilitiesIme.cloudAndPasswordsUnlockSync) {
                    null
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        return handles
    }
}
