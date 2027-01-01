package com.eggfine.hypergo.hook.rules.framework

import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * `forceAdvancedTextureBlur`: says that the phone can blur what is behind a window.
 * - `com.android.server.wm.DisplayContentStubImpl`: `computeBlurConfiguration(Context)V`,
 *   `lambda$computeBlurConfiguration$0(Z)V`, `BACKGROUND_BLUR_SUPPORTED`
 * - `android.os.SystemProperties.getBoolean(String, boolean)Z`, for two properties, in all of `system_server`
 */
internal fun HookStrategy.installAdvancedTextureBlurHooks(
    module: XposedModule,
    classLoader: ClassLoader,
    config: HookConfigStore,
    handles: MutableList<XposedInterface.HookHandle>
) {
    ReflectHelper.loadClassOrNull(classLoader, "com.android.server.wm.DisplayContentStubImpl")?.let { cls ->
        ReflectHelper.setStaticFieldValue(cls, "BACKGROUND_BLUR_SUPPORTED", true)
        ReflectHelper.findAllMethodsByNameOrR8(cls, "computeBlurConfiguration")
            .filter { it.returnType == Void.TYPE }
            .forEach { m ->
                ReflectHelper.hookAfter(module, "${id}_compute_blur_cfg", m) { chain, _ ->
                    if (config.moduleEnabled && config.system.framework.forceAdvancedTextureBlur) {
                        ReflectHelper.setFieldValue(chain.thisObject, "mBlur", 1)
                    }
                }?.let { handles.add(it) }
            }
        ReflectHelper.findAllMethodsByNameOrR8(cls, "lambda\$computeBlurConfiguration\$0")
            .filter {
                it.parameterCount == 1 &&
                    it.parameterTypes[0] == Boolean::class.javaPrimitiveType &&
                    it.returnType == Void.TYPE
            }
            .forEach { m ->
                ReflectHelper.hookSafe(module, "${id}_force_blur", m) { chain ->
                    if (config.moduleEnabled && config.system.framework.forceAdvancedTextureBlur &&
                        chain.args.size == 1
                    ) {
                        chain.proceed(arrayOf(true))
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
    }
    ReflectHelper.loadClassOrNull(classLoader, "android.os.SystemProperties")?.let { spCls ->
        ReflectHelper.findMethodExactOrR8(
            spCls,
            "getBoolean",
            String::class.java,
            Boolean::class.javaPrimitiveType!!
        )?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_blur_sysprop", m) { chain ->
                if (config.moduleEnabled && config.system.framework.forceAdvancedTextureBlur) {
                    val key = chain.getArg(0) as? String
                    if (key == "persist.sys.background_blur_supported" ||
                        key == "persist.sys.advanced_visual_release"
                    ) {
                        return@hookSafe true
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }
    }
}
