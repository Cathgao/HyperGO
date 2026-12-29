package com.eggfine.hypergo.hook.rules.subscreen

import com.eggfine.hypergo.hook.core.DexKitCacheManager
import com.eggfine.hypergo.hook.core.DexMethodDescriptor
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import org.luckypray.dexkit.query.FindClass
import org.luckypray.dexkit.query.matchers.ClassMatcher
import java.lang.reflect.Modifier
import java.util.ArrayList

/**
 * Rear SubScreen MAML lyric & card store unlock for Personal Assistant (`com.miui.personalassistant`)
 * on pure HyperOS 4 (`OS4.0.6.0.XBLCNXM`, Android 17 / SDK 37).
 *
 * Bytecode-verified against `_refs/com.miui.personalassistant.apk`:
 * 1. `com.miui.maml.elements.MusicController.getMusicPackageList(): List<String>` &
 *    `addMusicPackageList(List)`: returning `emptyList()` causes
 *    `com.miui.maml.music.ActiveAudioSessionManager.handleOnActiveSessionsChanged`
 *    (`musicPackageList.isEmpty() || musicPackageList.contains(pkg)`) to accept all audio/music apps
 *    and stream live `MediaMetadata` (`android.media.metadata.LYRIC`) to MAML rear-screen widgets.
 * 2. `com.miui.personalassistant.backscreen.store.viewmodel.BackScreenStoreViewModel`:
 *    keeps partner BackScreen card categories visible in the BackScreen Card Store even when optional
 *    companion apps are not installed.
 */
class PersonalAssistantSubScreenStrategy : HookStrategy {
    override val id: String = "personalassistant_subscreen_lyric"
    override val targetPackage: String = "com.miui.personalassistant"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        // 1. Unlock MAML MusicController media session & lyric package whitelist
        installMamlMusicUnlockHooks(module, classLoader, config, id, handles)

        // 2. Unlock BackScreenStoreViewModel installed-package filter so all rear-screen cards appear
        val storeVmCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.personalassistant.backscreen.store.viewmodel.BackScreenStoreViewModel"
        )
        if (storeVmCls != null) {
            storeVmCls.declaredMethods.firstOrNull { m ->
                Modifier.isStatic(m.modifiers) &&
                    m.parameterCount == 2 &&
                    m.parameterTypes[0] == storeVmCls &&
                    List::class.java.isAssignableFrom(m.parameterTypes[1]) &&
                    List::class.java.isAssignableFrom(m.returnType)
            }?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_backscreen_store_all_cards", m) { chain ->
                    if (config.moduleEnabled &&
                        (config.system.subScreen.enableLiveBoardAndLyric || config.system.subScreen.unlockAllAppsAndPin)
                    ) {
                        val rawCategories = chain.getArg(1) as? List<*>
                        if (rawCategories != null) {
                            return@hookSafe ArrayList(rawCategories)
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 3. Unlock PersonalAssistant widget count limits & optimize widget background blur
        if (config.system.subScreen.paUnlockUnlimitedWidgets) {
            installPaUnlimitedWidgetsAndBlurHooks(module, classLoader, config, handles)
        }

        return handles
    }

    private fun installPaUnlimitedWidgetsAndBlurHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 3a. CountLimitResponse$CountLimitInfo: raise all 4 widget count ceilings to 999
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.personalassistant.picker.repository.response.CountLimitResponse\$CountLimitInfo",
            module
        )?.let { infoCls ->
            val getters = listOf(
                "getTotalNum",
                "getMamlNum",
                "getIndependentWidgetNum",
                "getNonIndependentWidgetNum"
            )
            for (name in getters) {
                ReflectHelper.findMethodExactOrR8(infoCls, name)
                    ?.takeIf { it.returnType == Int::class.javaPrimitiveType }
                    ?.let { m ->
                        ReflectHelper.hookSafe(module, "${id}_pa_limit_$name", m) { chain ->
                            if (config.moduleEnabled && config.system.subScreen.paUnlockUnlimitedWidgets) {
                                UNLIMITED_WIDGET_COUNT
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
            }
        }

        // 3b. RecommendViewModel: disable limit & warn toast checks
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.personalassistant.picker.business.recommend.RecommendViewModel"
        )?.let { vmCls ->
            for (name in listOf("isAddToLimit", "shouldShowWarnLimitToast")) {
                ReflectHelper.findAllMethodsByNameOrR8(vmCls, name)
                    .filter { it.returnType == Boolean::class.javaPrimitiveType }
                    .forEach { m ->
                        ReflectHelper.hookSafe(module, "${id}_pa_vm_$name", m) { chain ->
                            if (config.moduleEnabled && config.system.subScreen.paUnlockUnlimitedWidgets) {
                                false
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
            }
        }

        // 3c. RecommendEntrance: lift hardcoded TOTAL_COUNT_LIMIT (15 -> 999)
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.personalassistant.picker.business.recommend.RecommendEntrance"
        )?.let { entCls ->
            ReflectHelper.findAllMethodsByNameOrR8(entCls, "onCountLimitComplete")
                .forEach { m ->
                    ReflectHelper.hookBefore(module, "${id}_pa_entrance_limit", m) { chain ->
                        if (config.moduleEnabled && config.system.subScreen.paUnlockUnlimitedWidgets) {
                            ReflectHelper.setFieldValue(
                                chain.thisObject,
                                "TOTAL_COUNT_LIMIT",
                                UNLIMITED_WIDGET_COUNT
                            )
                        }
                    }?.let { handles.add(it) }
                }
        }

        // 3d. MaterialTierProvider: elevate widget blur/glass tier to T4_FLAGSHIP
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.personalassistant.core.blur.MaterialTierProvider"
        )?.let { tierProviderCls ->
            val tierMethod = tierProviderCls.declaredMethods.firstOrNull { m ->
                Modifier.isStatic(m.modifiers) &&
                    m.parameterCount == 0 &&
                    m.returnType.isEnum &&
                    m.returnType.name.endsWith("\$Tier")
            }
            if (tierMethod != null) {
                val flagshipTier = tierMethod.returnType.enumConstants?.firstOrNull {
                    (it as? Enum<*>)?.name == "T4_FLAGSHIP"
                }
                if (flagshipTier != null) {
                    ReflectHelper.hookSafe(module, "${id}_pa_blur_tier", tierMethod) { chain ->
                        if (config.moduleEnabled && config.system.subScreen.paUnlockUnlimitedWidgets) {
                            flagshipTier
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        // 3e. WidgetBackgroundBlurManager (`com.miui.personalassistant.core.blur.b`).e(): boolean -> true
        val blurEnableMethod = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.personalassistant.core.blur.b"
        )?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "e")
                ?.takeIf { Modifier.isStatic(it.modifiers) && it.returnType == Boolean::class.javaPrimitiveType }
        } ?: DexKitCacheManager.getOrFindMethod("pa_widget_blur_enabled") { bridge ->
            val clsData = bridge.findClass(
                FindClass.create().matcher(
                    ClassMatcher.create().usingStrings(
                        "WidgetBackgroundBlurManager",
                        "clearContainerBlur: blur switch off"
                    )
                )
            ).firstOrNull() ?: return@getOrFindMethod null
            val md = clsData.methods.firstOrNull {
                Modifier.isStatic(it.modifiers) &&
                    it.returnTypeName == "boolean" &&
                    it.paramTypeNames.isEmpty()
            } ?: return@getOrFindMethod null
            DexMethodDescriptor(md.className, md.methodName, md.paramTypeNames)
        }?.resolve(classLoader)

        blurEnableMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_pa_widget_blur_enable", m) { chain ->
                if (config.moduleEnabled && config.system.subScreen.paUnlockUnlimitedWidgets) {
                    true
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }
    }

    private companion object {
        const val UNLIMITED_WIDGET_COUNT = 999
    }
}
