package com.eggfine.hypergo.hook.rules.misc

import android.os.Bundle
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Modifier

/**
 * 3. Mi Backup (`com.miui.backup` 7.2.1.2-OS4) full app/data backup & broken-screen backup entry unlock.
 */
class BackupHookStrategy : HookStrategy {
    override val id: String = "util_miui_backup_unlock"
    override val targetPackage: String = "com.miui.backup"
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

        // 1. Unlock R8-renamed skip/restriction predicates in com.miui.backup.Customization (q/t/u/v/w(String)Z)
        ReflectHelper.loadClassOrNull(classLoader, "com.miui.backup.Customization", module)?.let { cls ->
            cls.declaredMethods
                .filter {
                    Modifier.isStatic(it.modifiers) &&
                        it.parameterCount == 1 &&
                        it.parameterTypes[0] == String::class.java &&
                        it.returnType == Boolean::class.javaPrimitiveType
                }
                .forEachIndexed { idx, m ->
                    ReflectHelper.hookSafe(module, "${id}_custom_${m.name}_$idx", m) { chain ->
                        if (!config.moduleEnabled || !config.system.utilitiesIme.backupAndHuanjiUnlockAll) {
                            return@hookSafe chain.proceed()
                        }
                        val pkg = (chain.getArg(0) as? String)?.trim()
                        if (pkg.isNullOrEmpty() || pkg == "com.miui.backup") {
                            chain.proceed()
                        } else {
                            false
                        }
                    }?.let { handles.add(it) }
                }
        }

        // 2. Reveal broken-screen backup preference ("key_broken_screen") in MoreSettingsFragment
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.backup.settings.MoreSettingsFragment"
        )?.let { fragCls ->
            ReflectHelper.findMethodExactOrR8(
                fragCls,
                "onCreatePreferences",
                Bundle::class.java,
                String::class.java
            )?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_broken_screen_pref", m) { chain, _ ->
                    if (!config.moduleEnabled || !config.system.utilitiesIme.backupAndHuanjiUnlockAll) return@hookAfter
                    val frag = chain.thisObject ?: return@hookAfter
                    val pref = ReflectHelper.invokeMethod(frag, "findPreference", "key_broken_screen")
                    if (pref != null) {
                        ReflectHelper.invokeMethod(pref, "setVisible", true)
                    }
                }?.let { handles.add(it) }
            }
        }

        return handles
    }
}
