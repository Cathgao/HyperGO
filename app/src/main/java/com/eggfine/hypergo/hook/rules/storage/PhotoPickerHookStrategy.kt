package com.eggfine.hypergo.hook.rules.storage

import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * Reroutes `ACTION_GET_CONTENT` away from Android PhotoPicker back to DocumentsUI / File Manager
 * on HyperOS 4 (`com.android.photopicker`).
 *
 * Verified against real HyperOS 4.0.6.0 `com.android.photopicker.apk`:
 * - `com.android.photopicker.MainActivity.shouldRerouteGetContentRequest()Z`
 * - `com.android.photopicker.hyper.HyperMainActivity` (fallback check)
 */
class PhotoPickerHookStrategy : HookStrategy {
    override val id: String = "photopicker_reroute"
    override val targetPackage: String = "com.android.photopicker"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled && config.system.settingsStorage.bypassPhotoPicker
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        for (clsName in listOf(
            "com.android.photopicker.MainActivity",
            "com.android.photopicker.hyper.HyperMainActivity"
        )) {
            ReflectHelper.loadClassOrNull(classLoader, clsName)?.let { cls ->
                ReflectHelper.findMethodExactOrR8(cls, "shouldRerouteGetContentRequest")?.let { m ->
                    if (m.returnType == Boolean::class.javaPrimitiveType) {
                        ReflectHelper.hookSafe(module, "${id}_${cls.simpleName}", m) { chain ->
                            if (config.moduleEnabled && config.system.settingsStorage.bypassPhotoPicker) {
                                true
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
