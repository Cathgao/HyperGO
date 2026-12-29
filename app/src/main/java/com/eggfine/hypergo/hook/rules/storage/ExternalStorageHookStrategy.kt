package com.eggfine.hypergo.hook.rules.storage

import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * Unlocks SAF directory tree restrictions (`Android/data`, `Android/obb`, `Download`)
 * in HyperOS 4 ExternalStorage (`com.android.externalstorage`).
 *
 * Verified against real HyperOS 4.0.6.0 `com.android.externalstorage.apk`:
 * - `com.android.externalstorage.ExternalStorageProvider`:
 *   `shouldBlockDirectoryFromTree(String)Z`, `isRestrictedPath(String, String)Z`, `shouldHideDocument(String)Z`
 */
class ExternalStorageHookStrategy : HookStrategy {
    override val id: String = "external_storage_unlock"
    override val targetPackage: String = "com.android.externalstorage"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled && config.system.settingsStorage.unlockAndroidDataStorage
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.externalstorage.ExternalStorageProvider",
            module
        )?.let { cls ->
            for (name in listOf("shouldBlockDirectoryFromTree", "isRestrictedPath", "shouldHideDocument")) {
                ReflectHelper.findAllMethodsByNameOrR8(cls, name).forEach { m ->
                    if (m.returnType == Boolean::class.javaPrimitiveType) {
                        ReflectHelper.hookSafe(module, "${id}_$name", m) { chain ->
                            if (config.moduleEnabled && config.system.settingsStorage.unlockAndroidDataStorage) {
                                false
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
                }
            }
        }

        return handles
    }
}
