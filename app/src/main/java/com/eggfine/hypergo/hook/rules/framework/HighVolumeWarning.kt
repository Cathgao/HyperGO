package com.eggfine.hypergo.hook.rules.framework

import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * `disableHighVolumeWarning`: no warning that loud sound harms the ears, and no limit because of it.
 * - `com.android.server.audio.SoundDoseHelper`: `checkSafeMediaVolume`, `checkSafeMediaVolume_l`,
 *   `willDisplayWarningAfterCheckVolume`, `raiseVolumeDisplaySafeMediaVolume`,
 *   `enforceSafeMediaVolumeIfActive`, `enforceSafeMediaVolume`, `isCsdEnabled`
 */
internal fun HookStrategy.installDisableHighVolumeWarningHooks(
    module: XposedModule,
    classLoader: ClassLoader,
    config: HookConfigStore,
    handles: MutableList<XposedInterface.HookHandle>
) {
    val helperCls = ReflectHelper.loadClassOrNull(
        classLoader,
        "com.android.server.audio.SoundDoseHelper",
        module
    ) ?: return

    val falseMethods = listOf(
        "checkSafeMediaVolume",
        "checkSafeMediaVolume_l",
        "willDisplayWarningAfterCheckVolume",
        "raiseVolumeDisplaySafeMediaVolume",
        "isCsdEnabled"
    )
    for (name in falseMethods) {
        ReflectHelper.findAllMethodsByNameOrR8(helperCls, name)
            .filter { it.returnType == Boolean::class.javaPrimitiveType }
            .forEach { m ->
                ReflectHelper.hookSafe(module, "${id}_safe_vol_$name", m) { chain ->
                    if (config.moduleEnabled && config.system.framework.disableHighVolumeWarning) {
                        false
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
    }

    val voidMethods = listOf(
        "enforceSafeMediaVolumeIfActive",
        "enforceSafeMediaVolume"
    )
    for (name in voidMethods) {
        ReflectHelper.findAllMethodsByNameOrR8(helperCls, name)
            .filter { it.returnType == Void.TYPE }
            .forEach { m ->
                ReflectHelper.hookSafe(module, "${id}_safe_vol_$name", m) { chain ->
                    if (config.moduleEnabled && config.system.framework.disableHighVolumeWarning) {
                        null
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
    }
}
