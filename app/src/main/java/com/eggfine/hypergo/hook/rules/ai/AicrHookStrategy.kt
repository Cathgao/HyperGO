package com.eggfine.hypergo.hook.rules.ai

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Bundle
import com.eggfine.hypergo.hook.core.DexKitCacheManager
import com.eggfine.hypergo.hook.core.DexMethodDescriptor
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import org.luckypray.dexkit.query.FindMethod
import org.luckypray.dexkit.query.matchers.MethodMatcher
import java.lang.reflect.Method

private const val PKG_AICR = "com.xiaomi.aicr"

/**
 * HyperOS 4 AI Engine (`com.xiaomi.aicr`) openness strategy:
 * 1. Screen perception blacklist unlock (`fk8` `ScreenContentService.k(String)` -> `perceptionDisablePackages`)
 * 2. Global AI Writing & Device Memory unlock:
 *    - `com.hyperos.agent.runtime.AgentProvider.call("allowAiEnhancedDisplay", ...)`
 *    - `com.xiaomi.aicr.decisionframework.settings.SettingsProvider.call("allowAiEnhancedDisplay", ...)`
 *    - `g40.a(GlobalAiWritingActivity, String)` (`support_app_list.json` -> merge all installed user/launchable apps)
 *    - `wt1.e(boolean)` (`CreationAgentPlugin`: lift locale/Note-metadata/screen-ratio gates while respecting user switch)
 *    - `kn.f()` & `kn.l()` (`AicrDeviceMemoryManagerViewModel`: lift device-model whitelist & cloud kill switch)
 *    - `hq0.f(Context)` (`BuildSwitches`: lift `memory_cloud` cloud-control disable gate)
 * 3. Copy-Link / Copy-Website any-browser support:
 *    - `l69.g0(IntentActivity, String)` (`SmartPasswordUtils` `jumpToMiBrowser`)
 *    - `k69.j(String)` (`SmartPasswordUtils` website Intent builder)
 *    - `l69.J(Context, int)` & `l69.K(Context, String)` & `k69.k(Context, String)` (install/version gate when MiBrowser absent)
 *    - `l69.n(Context, int)` (`getStartAppPackage` for website type `11`)
 *
 * Bytecode-verified against real Xiaomi 17 Pro (`OS4.0.6.0.XBLCNXM`, 73 MB, 5 DEXes).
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
        // fk8 (ScreenContentService).k(String packageName): boolean (event_watcher_config perception_disable blacklist)
        val disableCheckMethod = findTaggedClassMethod(
            classLoader = classLoader,
            knownClass = "fk8",
            expectedTag = "ScreenContentService"
        ) { cls ->
            cls.declaredMethods.firstOrNull { m ->
                m.parameterCount == 1 &&
                    m.parameterTypes[0] == String::class.java &&
                    m.returnType == Boolean::class.javaPrimitiveType
            }
        } ?: DexKitCacheManager.getOrFindMethod("aicr_screen_perception_disable_pkg") { bridge ->
            val screenCls = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(THIRD_PARTY_EXCLUDE_PACKAGES)
                    matcher(
                        MethodMatcher.create()
                            .usingStrings("ScreenContentService", "[CatchWay] captureScreenContent pkg=")
                    )
                }
            ).firstOrNull()?.className ?: return@getOrFindMethod null
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    matcher(
                        MethodMatcher.create()
                            .declaredClass(screenCls)
                            .returnType("boolean")
                            .paramTypes("java.lang.String")
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        disableCheckMethod?.let { m ->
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

        // 3. g40.a(GlobalAiWritingActivity, String): ArrayList<String> -> expand support_app_list.json to all installed user/launchable apps
        val writingActivityCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.hyperos.agent.creation.activity.GlobalAiWritingActivity"
        )
        val loadSupportAppsMethod = if (writingActivityCls != null) {
            ReflectHelper.loadClassOrNull(classLoader, "g40")?.let { cls ->
                ReflectHelper.findMethodExactOrR8(cls, "a", writingActivityCls, String::class.java)
                    ?.takeIf { it.returnType == ArrayList::class.java }
            }
        } else {
            null
        } ?: DexKitCacheManager.getOrFindMethod("aicr_writing_load_support_apps") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(THIRD_PARTY_EXCLUDE_PACKAGES)
                    matcher(
                        MethodMatcher.create()
                            .returnType("java.util.ArrayList")
                            .paramTypes(
                                "com.hyperos.agent.creation.activity.GlobalAiWritingActivity",
                                "java.lang.String"
                            )
                            .usingStrings("fail to load json ")
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        loadSupportAppsMethod?.let { m ->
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

        // 4. wt1 (CreationAgentPlugin).e(boolean): boolean
        // Lifts zh-CN locale, Notes metadata, and compact/aspect-ratio screen gates while still honoring
        // the user's own global writing switch (`B`) and avoiding overlap when Note is already open (`w`).
        val creationCanShowMethod = ReflectHelper.loadClassOrNull(classLoader, "wt1")?.let { cls ->
            val hasBField = ReflectHelper.findFieldOrNull(cls, "B")?.type == Boolean::class.javaPrimitiveType
            val hasWField = ReflectHelper.findFieldOrNull(cls, "w")?.type == Boolean::class.javaPrimitiveType
            if (hasBField && hasWField) {
                ReflectHelper.findMethodExactOrR8(cls, "e", Boolean::class.javaPrimitiveType!!)
                    ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
            } else {
                null
            }
        } ?: DexKitCacheManager.getOrFindMethod("aicr_creation_plugin_can_show") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(THIRD_PARTY_EXCLUDE_PACKAGES)
                    matcher(
                        MethodMatcher.create()
                            .returnType("boolean")
                            .paramTypes("boolean")
                            .usingStrings(
                                "CreationAgentPlugin",
                                "Cannot show creation button: Note not support"
                            )
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        creationCanShowMethod?.let { m ->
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

        // 5. kn (AicrDeviceMemoryManagerViewModel): f() (checkSupportDeviceModel) & l() (cloud switch)
        val memoryDeviceSupportMethod = findTaggedClassMethod(
            classLoader = classLoader,
            knownClass = "kn",
            expectedTag = "AicrDeviceMemoryManagerViewModel"
        ) { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "f")
                ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
        } ?: DexKitCacheManager.getOrFindMethod("aicr_memory_check_device_model") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(THIRD_PARTY_EXCLUDE_PACKAGES)
                    matcher(
                        MethodMatcher.create()
                            .returnType("boolean")
                            .paramCount(0)
                            .usingStrings("AicrDeviceMemoryManagerViewModel", "checkSupportDeviceModel :")
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        memoryDeviceSupportMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_memory_support_device", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.unlockGlobalAiWritingAndMemory) {
                    true
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        val memoryCloudSwitchVmMethod = findTaggedClassMethod(
            classLoader = classLoader,
            knownClass = "kn",
            expectedTag = "AicrDeviceMemoryManagerViewModel"
        ) { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "l")
                ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
        } ?: DexKitCacheManager.getOrFindMethod("aicr_memory_vm_cloud_switch") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(THIRD_PARTY_EXCLUDE_PACKAGES)
                    matcher(
                        MethodMatcher.create()
                            .returnType("boolean")
                            .paramCount(0)
                            .usingStrings(
                                "AicrDeviceMemoryManagerViewModel",
                                "read memory cloud switch enabled="
                            )
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        memoryCloudSwitchVmMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_memory_vm_cloud_switch", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.unlockGlobalAiWritingAndMemory) {
                    true
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        // 6. hq0 (BuildSwitches).f(Context): boolean -> bypass memory_cloud cloud-control kill switch
        val buildSwitchesCloudMethod = findTaggedClassMethod(
            classLoader = classLoader,
            knownClass = "hq0",
            expectedTag = "BuildSwitches"
        ) { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "f", Context::class.java)
                ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
        } ?: DexKitCacheManager.getOrFindMethod("aicr_build_switches_memory_cloud") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(THIRD_PARTY_EXCLUDE_PACKAGES)
                    matcher(
                        MethodMatcher.create()
                            .returnType("boolean")
                            .paramTypes("android.content.Context")
                            .usingStrings("memory_cloud", "memory_cloud_last_fetched_at")
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        buildSwitchesCloudMethod?.let { m ->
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
        val intentActivityCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.aicr.copydirect.IntentActivity"
        )

        // 1. l69 (SmartPasswordUtils).g0(IntentActivity, String) ("jumpToMiBrowser: ///////////////////")
        val jumpToMiBrowserMethod = if (intentActivityCls != null) {
            findTaggedClassMethod(
                classLoader = classLoader,
                knownClass = "l69",
                expectedTag = "SmartPasswordUtils"
            ) { cls ->
                ReflectHelper.findMethodExactOrR8(cls, "g0", intentActivityCls, String::class.java)
            }
        } else {
            null
        } ?: DexKitCacheManager.getOrFindMethod("aicr_copy_jump_mi_browser") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(THIRD_PARTY_EXCLUDE_PACKAGES)
                    matcher(
                        MethodMatcher.create()
                            .returnType("void")
                            .paramTypes("com.xiaomi.aicr.copydirect.IntentActivity", "java.lang.String")
                            .usingStrings("jumpToMiBrowser: ///////////////////", "clipboard_open")
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        jumpToMiBrowserMethod?.let { m ->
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

        // 2. k69 (SmartPasswordUtils HCE).j(String): Intent -> clear hardcoded com.android.browser package
        val buildWebsiteIntentMethod = findTaggedClassMethod(
            classLoader = classLoader,
            knownClass = "k69",
            expectedTag = "SmartPasswordUtils"
        ) { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "j", String::class.java)
                ?.takeIf { it.returnType == Intent::class.java }
        } ?: DexKitCacheManager.getOrFindMethod("aicr_hce_build_browser_intent") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(THIRD_PARTY_EXCLUDE_PACKAGES)
                    matcher(
                        MethodMatcher.create()
                            .returnType("android.content.Intent")
                            .paramTypes("java.lang.String")
                            .usingStrings("open_source", "clipboard_open", PKG_XIAOMI_BROWSER)
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        buildWebsiteIntentMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_hce_build_browser_intent", m) { chain ->
                val res = chain.proceed()
                if (config.moduleEnabled && config.system.hyperAi.openAiLinksInAnyBrowser && res is Intent) {
                    HyperAiBrowserHelper.stripMiBrowserLock(res)
                }
                res
            }?.let { handles.add(it) }
        }

        val smartPwCls = jumpToMiBrowserMethod?.declaringClass
            ?: ReflectHelper.loadClassOrNull(classLoader, "l69")

        // 3. l69.J(Context, int): boolean -> website type 11 succeeds whenever ANY browser is installed
        val verifiedL69Cls = smartPwCls?.takeIf {
            it.name == "l69" && ReflectHelper.getStaticFieldValue<String>(it, "TAG") == "SmartPasswordUtils"
        }

        val isTypeReadyMethod = verifiedL69Cls?.let { cls ->
            ReflectHelper.findMethodExactOrR8(
                cls,
                "J",
                Context::class.java,
                Int::class.javaPrimitiveType!!
            )?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
        } ?: DexKitCacheManager.getOrFindMethod("aicr_copy_type_ready") { bridge ->
            val targetCls = smartPwCls?.name ?: return@getOrFindMethod null
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    matcher(
                        MethodMatcher.create()
                            .declaredClass(targetCls)
                            .returnType("boolean")
                            .paramTypes("android.content.Context", "int")
                            .usingStrings(PKG_XIAOMI_BROWSER, "com.taobao.taobao", "com.dragon.read")
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        isTypeReadyMethod?.let { m ->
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

        // 4. l69.n(Context, int): String (getStartAppPackage) -> return preferred browser pkg for type 11
        val getStartPkgMethod = verifiedL69Cls?.let { cls ->
            ReflectHelper.findMethodExactOrR8(
                cls,
                "n",
                Context::class.java,
                Int::class.javaPrimitiveType!!
            )?.takeIf { it.returnType == String::class.java }
        } ?: DexKitCacheManager.getOrFindMethod("aicr_copy_start_app_pkg") { bridge ->
            val targetCls = smartPwCls?.name ?: return@getOrFindMethod null
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    matcher(
                        MethodMatcher.create()
                            .declaredClass(targetCls)
                            .returnType("java.lang.String")
                            .paramTypes("android.content.Context", "int")
                            .usingStrings(PKG_XIAOMI_BROWSER, "com.taobao.taobao", "com.dragon.read")
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        getStartPkgMethod?.let { m ->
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

        // 5. l69.K(Context, String) & k69.k(Context, String) ("isInstallForApp: ///////////////////")
        val installCheckCandidates = linkedSetOf<Method>()
        verifiedL69Cls?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "K", Context::class.java, String::class.java)
                ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
                ?.let { installCheckCandidates.add(it) }
        }
        val hceCls = buildWebsiteIntentMethod?.declaringClass
        if (hceCls?.name == "k69" &&
            ReflectHelper.getStaticFieldValue<String>(hceCls, "TAG") == "SmartPasswordUtils"
        ) {
            ReflectHelper.findMethodExactOrR8(hceCls, "k", Context::class.java, String::class.java)
                ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
                ?.let { installCheckCandidates.add(it) }
        }
        if (installCheckCandidates.isEmpty()) {
            DexKitCacheManager.getOrFindMethod("aicr_copy_is_install_app") { bridge ->
                val found = bridge.findMethod(
                    FindMethod.create().apply {
                        findFirst = true
                        excludePackages(THIRD_PARTY_EXCLUDE_PACKAGES)
                        matcher(
                            MethodMatcher.create()
                                .returnType("boolean")
                                .paramTypes("android.content.Context", "java.lang.String")
                                .usingStrings("isInstallForApp: ///////////////////")
                        )
                    }
                ).firstOrNull() ?: return@getOrFindMethod null
                DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
            }?.resolve(classLoader)?.let { installCheckCandidates.add(it) }
        }

        installCheckCandidates.forEachIndexed { index, m ->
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
