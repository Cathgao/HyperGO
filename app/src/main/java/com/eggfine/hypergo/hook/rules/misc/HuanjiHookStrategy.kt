package com.eggfine.hypergo.hook.rules.misc

import com.eggfine.hypergo.hook.compat.HuanjiTargets
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * 4. Mi Mover (`com.miui.huanji` 4.6.2.4) restricted app & directory skip filter unlock.
 */
class HuanjiHookStrategy : HookStrategy {
    override val id: String = "util_miui_huanji_unlock"
    override val targetPackage: String = "com.miui.huanji"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled && config.system.utilitiesIme.backupAndHuanjiUnlockAll
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        HuanjiTargets.skipsFile.find(classLoader)?.let { pathSkipMethod ->
            ReflectHelper.hookSafe(module, "${id}_skip_path", pathSkipMethod) { chain ->
                if (!config.moduleEnabled || !config.system.utilitiesIme.backupAndHuanjiUnlockAll) {
                    return@hookSafe chain.proceed()
                }
                val path = (chain.getArg(0) as? String)?.trim()
                if (path.isNullOrEmpty()) true else false
            }?.let { handles.add(it) }
        }

        for (m in HuanjiTargets.skipsApp.find(classLoader).orEmpty()) {
            ReflectHelper.hookSafe(module, "${id}_app_filter_${m.name}", m) { chain ->
                if (!config.moduleEnabled || !config.system.utilitiesIme.backupAndHuanjiUnlockAll) {
                    return@hookSafe chain.proceed()
                }
                val pkg = (chain.getArg(0) as? String)?.trim()
                if (pkg == "com.miui.huanji" || pkg == "com.miui.backup") {
                    chain.proceed()
                } else {
                    false
                }
            }?.let { handles.add(it) }
        }

        return handles
    }
}
