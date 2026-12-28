package com.eggfine.hypergo.hook.rules.gesture

import android.content.Context
import android.os.Handler
import android.os.PowerManager
import android.os.SystemClock
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.KeyAction
import com.eggfine.hypergo.hook.core.KeyShortcut
import com.eggfine.hypergo.hook.core.KeyTrigger
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.concurrent.atomic.AtomicBoolean

/** Lets SystemUI ask for the actions of [KeyActions]. */
class KeyActionsStrategy : HookStrategy {
    override val id = "key_actions"
    override val targetPackage = "system"
    override val isSystemServer = true
    override val isInternal = true

    override fun install(module: XposedModule, classLoader: ClassLoader, config: HookConfigStore): List<XposedInterface.HookHandle> {
        KeyActions.register(module, classLoader, config)
        return emptyList()
    }
}

/**
 * The AI key on the side of some phones.
 *
 * Verified against HyperOS 4.0.6.0, `miui-services.jar`: phones with the key have a `MiAiKeyRule` for key code 690.
 * It allows a few functions for a press and for holding it, and asks the detector for single presses only
 * (`getMiuiMaxMultiPressCount` returns 1), so the second press of a double press would count as another single one.
 * The reasons not to react, such as the phone being in a pocket, are those of the system
 * (`HandleMiAiKey.needInterceptAiKeyEvent`).
 */
class AiKeyStrategy : HookStrategy {
    override val id = "ai_key"
    override val targetPackage = "system"
    override val isSystemServer = true

    override fun install(module: XposedModule, classLoader: ClassLoader, config: HookConfigStore): List<XposedInterface.HookHandle> {
        val rule = ReflectHelper.loadClassOrNull(classLoader, "com.android.server.input.shortcut.singlekeyrule.MiAiKeyRule", module)
            ?: return emptyList()
        val base = ReflectHelper.loadClassOrNull(classLoader, "com.android.server.policy.MiuiSingleKeyRule", module) ?: return emptyList()
        val handles = mutableListOf<XposedInterface.HookHandle>()

        fun shortcut(trigger: KeyTrigger): KeyShortcut? =
            if (config.moduleEnabled) config.system.gestureNav.shortcut(trigger).takeIf { it.isSet } else null

        fun replace(owner: Class<*>, name: String, count: Int, action: (XposedInterface.Chain) -> Any?) {
            val method = ReflectHelper.findMethodByNameOrR8(owner, name, count)
            if (method == null) {
                HookLogger.warn(module, "method_missing", "id=$id method=$name")
                return
            }
            ReflectHelper.hookSafe(module, "${id}_$name", method, onIntercept = action)?.let(handles::add)
        }

        // The reasons not to react and the hint to unlock the phone stay those of the system.
        fun onPress(name: String, count: Int, trigger: KeyTrigger) = replace(rule, name, count) { chain ->
            val shortcut = shortcut(trigger) ?: return@replace chain.proceed()
            perform(module, chain.thisObject!!, trigger, shortcut)
            null
        }
        onPress("onMiuiPress", 3, KeyTrigger.AI_PRESS)
        onPress("onMiuiLongPress", 2, KeyTrigger.AI_HOLD)

        fun watchDoublePress() {
            replace(base, "getMaxMultiPressCount", 0) { chain ->
                if (rule.isInstance(chain.thisObject) && shortcut(KeyTrigger.AI_DOUBLE_PRESS) != null) 2 else chain.proceed()
            }
            replace(base, "onMiuiMultiPress", 4) { chain ->
                val shortcut = if (rule.isInstance(chain.thisObject)) shortcut(KeyTrigger.AI_DOUBLE_PRESS) else null
                if (shortcut == null) return@replace chain.proceed()
                if (chain.getArg(2) == 2) perform(module, chain.thisObject!!, KeyTrigger.AI_DOUBLE_PRESS, shortcut)
                null
            }
            // It does nothing by itself, so it may have been left out where it is called.
            ReflectHelper.findMethodByNameOrR8(base, "onKeyGesture", 1)?.let { runCatching { module.deoptimize(it) } }
        }
        // The volume and power keys pass through these as well, so only where there is an AI key at all.
        val isWatching = AtomicBoolean(false)
        ReflectHelper.findConstructors(rule).forEachIndexed { index, constructor ->
            ReflectHelper.hookAfter(module, "${id}_rule_$index", constructor) { _, _ ->
                if (isWatching.compareAndSet(false, true)) watchDoublePress()
            }?.let(handles::add)
        }
        return handles
    }

    private fun perform(module: XposedModule, rule: Any, trigger: KeyTrigger, shortcut: KeyShortcut) {
        val context = ReflectHelper.getFieldValue<Context>(rule, "mContext") ?: return
        val state = ReflectHelper.getFieldValue<Any>(rule, "mHandleMiAiKey") ?: return
        val handler = ReflectHelper.getFieldValue<Handler>(rule, "mHandler") ?: return
        handler.post {
            runCatching {
                if (shortcut.action == KeyAction.NONE || ReflectHelper.invokeMethod(state, "needInterceptAiKeyEvent") == true) return@post
                val isLocked = ReflectHelper.getFieldValue<Boolean>(state, "mIsScreenLocked") != false
                val power = context.getSystemService(PowerManager::class.java)
                if (power?.isInteractive == false && shortcut.action !in WITHOUT_SCREEN) {
                    ReflectHelper.invokeMethod(power, "wakeUp", SystemClock.uptimeMillis(), WAKE_REASON_GESTURE, "hypergo:ai_key")
                }
                if (isLocked && !shortcut.action.whenLocked) {
                    // The hint of the system that the phone has to be unlocked first.
                    ReflectHelper.invokeMethod(rule, "triggerFunction", "show_shortcut_toast", "click_mi_ai_key")
                } else {
                    KeyActions.run(context, trigger, shortcut, haptics = true)
                }
            }.onFailure { HookLogger.warn(module, "ai_key_failed", "trigger=$trigger", it) }
        }
    }

    private companion object {
        /** `PowerManager.WAKE_REASON_GESTURE` */
        const val WAKE_REASON_GESTURE = 4
        val WITHOUT_SCREEN = setOf(KeyAction.FLASHLIGHT, KeyAction.LOCK)
    }
}
