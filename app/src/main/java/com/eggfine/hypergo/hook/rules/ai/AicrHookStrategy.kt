package com.eggfine.hypergo.hook.rules.ai

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Bundle
import com.eggfine.hypergo.hook.compat.AicrTargets
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

private const val PKG_AICR = "com.xiaomi.aicr"

/**
 * AI Engine (`com.xiaomi.aicr`):
 * 1. Lets it read the screen of every app.
 * 2. Global AI writing and the memory of the device: in every app, whatever the model, the language, or the cloud says. The
 *    switch of the user still counts.
 * 3. Links that were copied or came from NFC open in the preferred browser, also without Mi Browser.
 *
 * What goes by another name in every version stands in [AicrTargets].
 */
class AicrHookStrategy : HookStrategy {
    override val id: String = "hyper_ai_aicr"
    override val targetPackage: String = PKG_AICR
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        if (!config.moduleEnabled) return false
        val ai = config.system.hyperAi
        return ai.unlockRecognizeBlacklist || ai.unlockGlobalAiWritingAndMemory || ai.openAiLinksInAnyBrowser
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        val ai = config.system.hyperAi

        if (ai.unlockRecognizeBlacklist) {
            installPerceptionBlacklistHooks(module, classLoader, config, handles)
        }
        if (ai.unlockGlobalAiWritingAndMemory) {
            installGlobalWritingAndMemoryHooks(module, classLoader, config, handles)
        }
        if (ai.openAiLinksInAnyBrowser) {
            installCopyDirectBrowserHooks(module, classLoader, config, handles)
        }

        return handles
    }

    private fun installPerceptionBlacklistHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        AicrTargets.isAppUnreadable.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_perception_disable_pkg", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.unlockRecognizeBlacklist) {
                    false
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }
    }

    private fun installGlobalWritingAndMemoryHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. AgentProvider.call("allowAiEnhancedDisplay", ...) (unobfuscated)
        ReflectHelper.loadClassOrNull(classLoader, "com.hyperos.agent.runtime.AgentProvider")?.let { cls ->
            ReflectHelper.findMethodExactOrR8(
                cls,
                "call",
                String::class.java,
                String::class.java,
                Bundle::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_agent_provider_allow_display", m) { chain ->
                    if (config.moduleEnabled && config.system.hyperAi.unlockGlobalAiWritingAndMemory) {
                        val method = chain.args.getOrNull(0) as? String
                        if (method == "allowAiEnhancedDisplay") {
                            return@hookSafe Bundle().apply {
                                putBoolean("allowAiEnhancedDisplay", true)
                            }
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 2. SettingsProvider.call("allowAiEnhancedDisplay", ...) (unobfuscated)
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.aicr.decisionframework.settings.SettingsProvider"
        )?.let { cls ->
            ReflectHelper.findMethodExactOrR8(
                cls,
                "call",
                String::class.java,
                String::class.java,
                Bundle::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_settings_provider_allow_display", m) { chain ->
                    if (config.moduleEnabled && config.system.hyperAi.unlockGlobalAiWritingAndMemory) {
                        val method = chain.args.getOrNull(0) as? String
                        if (method == "allowAiEnhancedDisplay") {
                            return@hookSafe Bundle().apply {
                                putBoolean("allowAiEnhancedDisplay", true)
                            }
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 3. Add all installed user and launchable apps to support_app_list.json
        AicrTargets.writingApps.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_writing_expand_app_list", m) { chain ->
                val orig = chain.proceed()
                if (!config.moduleEnabled || !config.system.hyperAi.unlockGlobalAiWritingAndMemory) {
                    return@hookSafe orig
                }
                val ctx = chain.args.getOrNull(0) as? Context ?: return@hookSafe orig
                val filePath = chain.args.getOrNull(1) as? String ?: ""
                if (!filePath.contains("support_app_list")) {
                    return@hookSafe orig
                }
                val merged = LinkedHashSet<String>()
                if (orig is Collection<*>) {
                    for (item in orig) {
                        if (item is String && item.isNotBlank()) merged.add(item)
                    }
                }
                runCatching {
                    val pm = ctx.packageManager
                    val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    for (ri in pm.queryIntentActivities(launchIntent, 0)) {
                        val pkg = ri.activityInfo?.packageName
                        if (!pkg.isNullOrBlank() && pkg != PKG_AICR) {
                            merged.add(pkg)
                        }
                    }
                    for (appInfo in pm.getInstalledApplications(0)) {
                        val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                        if (!isSystem && appInfo.packageName != PKG_AICR) {
                            merged.add(appInfo.packageName)
                        }
                    }
                }
                ArrayList(merged)
            }?.let { handles.add(it) }
        }

        // 4. Lifts zh-CN locale, Notes metadata, and compact/aspect-ratio screen gates while still honoring
        // the user's own global writing switch (`B`) and avoiding overlap when Note is already open (`w`).
        AicrTargets.canShowWriting.find(classLoader)?.let { m ->
            val pluginCls = m.declaringClass
            ReflectHelper.hookSafe(module, "${id}_creation_plugin_can_show", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.unlockGlobalAiWritingAndMemory) {
                    val self = chain.thisObject
                    val masterOn = ReflectHelper.getStaticFieldValue<Boolean>(pluginCls, "B") ?: true
                    val alreadyShowing = ReflectHelper.getFieldValue<Boolean>(self, "w") ?: false
                    if (masterOn && !alreadyShowing) {
                        return@hookSafe true
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

        // 5. Memory: the model of the phone and the switch in the cloud
        AicrTargets.hasMemoryDevice.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_memory_support_device", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.unlockGlobalAiWritingAndMemory) {
                    true
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        AicrTargets.isMemoryAllowed.find(classLoader)?.let { m ->

            ReflectHelper.hookSafe(module, "${id}_memory_vm_cloud_switch", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.unlockGlobalAiWritingAndMemory) {
                    true
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        // 6. The switch the build comes with
        AicrTargets.isMemoryBuiltIn.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_build_switches_memory_cloud", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.unlockGlobalAiWritingAndMemory) {
                    true
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }
    }

    private fun installCopyDirectBrowserHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. A copied link
        AicrTargets.openCopiedLink.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_copy_jump_mi_browser", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.openAiLinksInAnyBrowser) {
                    val activity = chain.args.getOrNull(0) as? Activity
                    val rawUrl = chain.args.getOrNull(1) as? String
                    if (activity != null && !rawUrl.isNullOrBlank()) {
                        val openIntent = HyperAiBrowserHelper.buildOpenUrlIntent(
                            rawUrl = rawUrl,
                            openSource = "clipboard_open"
                        )
                        activity.startActivity(openIntent)
                        return@hookSafe null
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

        // 2. A link from NFC: clear the hardcoded com.android.browser package
        AicrTargets.linkIntent.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_hce_build_browser_intent", m) { chain ->
                val res = chain.proceed()
                if (config.moduleEnabled && config.system.hyperAi.openAiLinksInAnyBrowser && res is Intent) {
                    HyperAiBrowserHelper.stripMiBrowserLock(res)
                }
                res
            }?.let { handles.add(it) }
        }

        // 3. Type 11 are websites, which any browser can open
        AicrTargets.hasAppForKind.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_copy_type_ready", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.openAiLinksInAnyBrowser) {
                    val ctx = chain.args.getOrNull(0) as? Context
                    val type = chain.args.getOrNull(1) as? Int
                    if (ctx != null && type == 11) {
                        return@hookSafe HyperAiBrowserHelper.resolvePreferredBrowserPackage(ctx) != null
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

        // 4. The preferred browser for type 11
        AicrTargets.appForKind.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_copy_start_app_pkg", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.openAiLinksInAnyBrowser) {
                    val ctx = chain.args.getOrNull(0) as? Context
                    val type = chain.args.getOrNull(1) as? Int
                    if (ctx != null && type == 11) {
                        HyperAiBrowserHelper.resolvePreferredBrowserPackage(ctx)?.let { preferred ->
                            return@hookSafe preferred
                        }
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

        // 5. Whether it is installed
        val installChecks = listOf(AicrTargets.isInstalledForCopied, AicrTargets.isInstalledForLink).mapNotNull { it.find(classLoader) }
        installChecks.forEachIndexed { index, m ->
            ReflectHelper.hookSafe(module, "${id}_copy_is_install_$index", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.openAiLinksInAnyBrowser) {
                    val ctx = chain.args.getOrNull(0) as? Context
                    val pkg = chain.args.getOrNull(1) as? String
                    if (ctx != null && pkg == PKG_XIAOMI_BROWSER) {
                        return@hookSafe HyperAiBrowserHelper.resolvePreferredBrowserPackage(ctx) != null
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }
    }

}
