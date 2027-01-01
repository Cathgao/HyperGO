package com.eggfine.hypergo.hook.rules.framework

import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * `rotationSuggestionMode`: the button that offers to turn the screen, forced on (1) or off (2).
 * - `com.android.server.wm.DisplayRotation`: `updateSettings()Z`, `needSensorRunning()Z`, `isRotationChoiceAllowed(I)Z`,
 *   `sendProposedRotationChangeToStatusBarInternal(IZ)V`
 */
internal fun HookStrategy.installRotationSuggestionHooks(
    module: XposedModule,
    classLoader: ClassLoader,
    config: HookConfigStore,
    handles: MutableList<XposedInterface.HookHandle>
) {
    val drCls = ReflectHelper.loadClassOrNull(
        classLoader,
        "com.android.server.wm.DisplayRotation",
        module
    ) ?: return

    // 11a. updateSettings(): enforce mShowRotationSuggestions (1=force enable, 0=force disable)
    ReflectHelper.findMethodExactOrR8(drCls, "updateSettings")
        ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
        ?.let { m ->
            ReflectHelper.hookAfter(module, "${id}_rot_sugg_update_settings", m) { chain, _ ->
                if (!config.moduleEnabled) return@hookAfter
                val mode = config.system.framework.rotationSuggestionMode
                val self = chain.thisObject ?: return@hookAfter
                when (mode) {
                    1 -> ReflectHelper.setFieldValue(self, "mShowRotationSuggestions", 1)
                    2 -> ReflectHelper.setFieldValue(self, "mShowRotationSuggestions", 0)
                }
            }?.let { handles.add(it) }
        }

    // 11b. needSensorRunning(): keep orientation sensor active for mode 1 and off for mode 2 when rotation-locked
    ReflectHelper.findMethodExactOrR8(drCls, "needSensorRunning")
        ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
        ?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_rot_sugg_need_sensor", m) { chain ->
                if (config.moduleEnabled) {
                    val mode = config.system.framework.rotationSuggestionMode
                    val self = chain.thisObject
                    if (self != null && (mode == 1 || mode == 2)) {
                        ReflectHelper.setFieldValue(self, "mShowRotationSuggestions", if (mode == 1) 1 else 0)
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

    // 11c. isRotationChoiceAllowed(int proposedRotation)
    ReflectHelper.findMethodExactOrR8(drCls, "isRotationChoiceAllowed", Int::class.javaPrimitiveType!!)
        ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
        ?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_rot_sugg_allowed", m) { chain ->
                if (!config.moduleEnabled) return@hookSafe chain.proceed()
                val mode = config.system.framework.rotationSuggestionMode
                if (mode == 2) {
                    return@hookSafe false
                }
                if (mode == 1) {
                    val self = chain.thisObject
                    if (self != null) {
                        ReflectHelper.setFieldValue(self, "mShowRotationSuggestions", 1)
                        val orig = chain.proceed() as? Boolean ?: false
                        if (orig) return@hookSafe true
                        val userRotMode = ReflectHelper.getFieldValue<Int>(self, "mUserRotationMode") ?: 0
                        val supportAuto = ReflectHelper.getFieldValue<Boolean>(self, "mSupportAutoRotation") ?: false
                        val isDefault = ReflectHelper.getFieldValue<Boolean>(self, "isDefaultDisplay") ?: true
                        val isFixed = (ReflectHelper.invokeMethod(self, "isFixedToUserRotation") as? Boolean) ?: false
                        if (userRotMode == 1 && supportAuto && isDefault && !isFixed) {
                            return@hookSafe true
                        }
                        return@hookSafe false
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

    // 11d. sendProposedRotationChangeToStatusBarInternal(int rotation, boolean isValid)
    ReflectHelper.findMethodExactOrR8(
        drCls,
        "sendProposedRotationChangeToStatusBarInternal",
        Int::class.javaPrimitiveType!!,
        Boolean::class.javaPrimitiveType!!
    )?.takeIf { it.returnType == Void.TYPE }?.let { m ->
        ReflectHelper.hookSafe(module, "${id}_rot_sugg_send_bar", m) { chain ->
            if (!config.moduleEnabled) return@hookSafe chain.proceed()
            when (config.system.framework.rotationSuggestionMode) {
                2 -> null // Suppress rotation suggestion button in StatusBar/NavigationBar
                1 -> {
                    val rotation = chain.getArg(0) as? Int ?: -1
                    val isValid = chain.getArg(1) as? Boolean ?: false
                    if (rotation >= 0 && !isValid) {
                        chain.proceed(arrayOf<Any?>(rotation, true))
                    } else {
                        chain.proceed()
                    }
                }
                else -> chain.proceed()
            }
        }?.let { handles.add(it) }
    }
}
