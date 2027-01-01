package com.eggfine.hypergo.hook.rules.security

import android.content.Context
import com.eggfine.hypergo.hook.compat.SecurityCenterTargets
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Modifier

/** `skipSecuritySplash`: `ScreenAdUtils` says that advertising is switched off, and leaves it off. */
internal fun HookStrategy.installSkipSplashHooks(
    module: XposedModule,
    classLoader: ClassLoader,
    config: HookConfigStore,
    handles: MutableList<XposedInterface.HookHandle>
) {
    val screenAdCls = SecurityCenterTargets.splash.find(classLoader) ?: return

    for (method in screenAdCls.declaredMethods) {
        if (!Modifier.isStatic(method.modifiers)) continue
        val params = method.parameterTypes
        if (params.size == 2 &&
            params[0] == Context::class.java &&
            params[1] == String::class.java &&
            method.returnType == Boolean::class.javaPrimitiveType
        ) {
            method.isAccessible = true
            ReflectHelper.hookSafe(module, "${id}_splash_ad_switch_get", method) { chain ->
                if (config.moduleEnabled && config.system.security.skipSecuritySplash) {
                    true
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        } else if (params.size == 3 &&
            params[0] == Context::class.java &&
            params[1] == String::class.java &&
            params[2] == Boolean::class.javaPrimitiveType &&
            method.returnType == Void.TYPE
        ) {
            method.isAccessible = true
            ReflectHelper.hookSafe(module, "${id}_splash_ad_switch_set", method) { chain ->
                if (config.moduleEnabled && config.system.security.skipSecuritySplash) {
                    val args = Array(chain.args.size) { idx -> chain.args[idx] }
                    args[2] = true
                    chain.proceed(args)
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }
    }
}
