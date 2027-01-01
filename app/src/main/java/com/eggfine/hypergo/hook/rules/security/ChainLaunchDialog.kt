package com.eggfine.hypergo.hook.rules.security

import android.app.Activity
import android.content.Intent
import com.eggfine.hypergo.hook.compat.SecurityCenterTargets
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/** `removeChainLaunchDialog`: agrees for the user when an app wants to start another. */
@Suppress("UNCHECKED_CAST")
internal fun HookStrategy.installChainLaunchConfirmHooks(
    module: XposedModule,
    classLoader: ClassLoader,
    config: HookConfigStore,
    handles: MutableList<XposedInterface.HookHandle>
) {
    val confirmCls = ReflectHelper.loadClassOrNull(
        classLoader,
        "com.miui.wakepath.ui.ConfirmStartActivity"
    ) ?: return

    val allowMethod = SecurityCenterTargets.answerStart.find(classLoader) ?: return

    val onActivityCreated = ReflectHelper.findMethodExactOrR8(confirmCls, "onActivityCreated")
        ?: return

    val targetIntentField = confirmCls.declaredFields.firstOrNull { it.type == Intent::class.java }
        ?.apply { isAccessible = true }
    val finishOnCreateField = ReflectHelper.findFieldOrNull(confirmCls, "finishOnCreate")

    ReflectHelper.hookSafe(module, "${id}_wakepath_auto_confirm", onActivityCreated) { chain ->
        if (!config.moduleEnabled || !config.system.security.removeChainLaunchDialog) {
            return@hookSafe chain.proceed()
        }
        val act = chain.thisObject as? Activity ?: return@hookSafe chain.proceed()
        runCatching { act.intent?.putExtra("restrictForChain", false) }
        val res = chain.proceed()
        val alreadyFinished = (runCatching { finishOnCreateField?.getBoolean(act) }.getOrNull() == true) ||
            act.isFinishing
        val pendingIntent = runCatching { targetIntentField?.get(act) as? Intent }.getOrNull()
        if (!alreadyFinished && pendingIntent != null) {
            runCatching { allowMethod.invoke(act, false) }
            runCatching { finishOnCreateField?.setBoolean(act, true) }
            if (!act.isFinishing) {
                act.finish()
            }
        }
        res
    }?.let(handles::add)
}
