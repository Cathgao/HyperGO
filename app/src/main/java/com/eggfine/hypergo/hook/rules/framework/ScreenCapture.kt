package com.eggfine.hypergo.hook.rules.framework

import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * `disableFlagSecure`: screenshots and recordings show windows that an app keeps out of them.
 * - `com.android.server.wm.WindowState.isSecureLocked()Z`
 * - `com.android.server.wm.WindowManagerServiceImpl.notAllowCaptureDisplay(RootWindowContainer, int)Z`: HyperOS looks
 *   at the flags of the windows itself before a screenshot, so that recording worked and screenshots did not
 */
internal fun HookStrategy.installFlagSecureHooks(
    module: XposedModule,
    classLoader: ClassLoader,
    config: HookConfigStore,
    handles: MutableList<XposedInterface.HookHandle>
) {
    ReflectHelper.loadClassOrNull(classLoader, "com.android.server.wm.WindowState", module)?.let { cls ->
        ReflectHelper.findMethodExactOrR8(cls, "isSecureLocked")
            ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
            ?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_flag_secure", m) { chain ->
                    if (config.moduleEnabled && config.system.framework.disableFlagSecure) {
                        false
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
    }
    ReflectHelper.loadClassOrNull(classLoader, "com.android.server.wm.WindowManagerServiceImpl", module)?.let { cls ->
        ReflectHelper.findMethodByNameOrR8(cls, "notAllowCaptureDisplay", 2)
            ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
            ?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_screenshot", m) { chain ->
                    if (config.moduleEnabled && config.system.framework.disableFlagSecure) false else chain.proceed()
                }?.let { handles.add(it) }
            }
    }
}

/**
 * `disableFlagSecure` or `disableTaskSnapshotMask`: recent apps show such windows as well.
 * - `com.android.server.wm.AbsAppSnapshotController.getSnapshotMode(WindowContainer)I`, declared there in Android 17
 */
internal fun HookStrategy.installSnapshotMaskHooks(
    module: XposedModule,
    classLoader: ClassLoader,
    config: HookConfigStore,
    handles: MutableList<XposedInterface.HookHandle>
) {
    val snapshotCls = ReflectHelper.loadClassOrNull(
        classLoader,
        "com.android.server.wm.AbsAppSnapshotController"
    ) ?: ReflectHelper.loadClassOrNull(
        classLoader,
        "com.android.server.wm.TaskSnapshotController",
        module
    )
    snapshotCls?.let { cls ->
        ReflectHelper.findMethodByNameOrR8(cls, "getSnapshotMode", 1)
            ?.takeIf { it.returnType == Int::class.javaPrimitiveType }
            ?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_snapshot_mode", m) { chain ->
                    if (config.moduleEnabled && (
                            config.system.framework.disableFlagSecure ||
                                config.system.gestureNav.disableTaskSnapshotMask
                            )
                    ) {
                        0 // SNAPSHOT_MODE_REAL
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
    }
}
