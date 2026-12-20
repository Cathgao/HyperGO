package com.eggfine.hypergo.hook.rules.theme

import android.app.Activity
import android.view.View
import android.widget.FrameLayout
import com.eggfine.hypergo.hook.core.DexKitCacheManager
import com.eggfine.hypergo.hook.core.DexMethodDescriptor
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import org.luckypray.dexkit.query.FindClass
import org.luckypray.dexkit.query.FindMethod
import org.luckypray.dexkit.query.matchers.ClassMatcher
import org.luckypray.dexkit.query.matchers.MethodMatcher
import java.lang.reflect.Modifier
import java.util.Collections

/**
 * Ad purification, guest 10-item download limit unlock, local `.mtz` import button restoration,
 * AI wallpaper device-whitelist unlock, and legacy theme compatibility bypass for HyperOS 4
 * ThemeManager (`com.android.thememanager`).
 *
 * Bytecode-verified against Xiaomi 17 Pro (`OS4.0.6.0.XBLCNXM`, Android 17 / SDK 37)
 * `com.android.thememanager.apk` (`versionName=11.5.6.0`, `versionCode=11560`):
 * 1. `skipSplashAndAds`:
 *    - `com.android.thememanager.ThemeResourceTabActivity->uj2j()V` (R8-obfuscated `trySplash`,
 *      resolved via `DexKitCacheManager` using `"trySplash: calling package = "`, `"tryAdSplash : start"`) -> no-op.
 *    - `miui.drm.DrmManager`: `isSupportAd(...)Z` -> `false`, `setSupportAd(...)V` -> forces `false`.
 *    - `com.android.thememanager.basemodule.ad.model.AdInfoResponse`:
 *      `isAdValid(...)Z` -> `false`, `getAdInfo` -> `null`, `getAdInfos` -> `emptyList()`.
 *    - `SelfFontItemAdViewHolder` & `SelfRingtoneItemAdViewHolder` constructors: collapses ad `itemView` to `0x0` `GONE`.
 * 2. `unlockFreeAndGuestLimit`:
 *    - `com.android.thememanager.detail.theme.util.AnonymousUseManager` (`"anonymous_use_resources"`):
 *      `x2()I` (checked against `< 10` in `OnlineResourceDetailFragment.brv(Z)V`) and `s()I` -> `0`.
 * 3. `restoreLocalThemeImport`:
 *    - `com.android.thememanager.activity.LocalResourceListFragment->nyj()Landroid/view/View;`
 *      (classic local theme list): temporarily clears `category_type == 0` / `x == true` gate so native
 *      `theme_import_from_sdcard_btn_layout` (`0x7f0e0475`, `id/import_btn`) inflates with full click & Folme handlers.
 *    - `com.android.thememanager.mine.local.view.fragment.LocalThemeFragment->mbx(Ljava/util/List;)V`
 *      (HyperOS 4 Mine-tab local theme grid): ensures `kt06()V` attaches and reveals the native HyperMaterial
 *      floating `me_theme_import_btn_layout` (`0x7f0e0230`) whenever not in batch-selection mode (`!f.vq()`).
 *    - `com.android.thememanager.controller.online.DrmService->q(Resource)Lmiui/drm/DrmManager$DrmResult;`:
 *      returns `DrmResult.DRM_SUCCESS` when `restoreLocalThemeImport` or `unlockFreeAndGuestLimit` is active so
 *      locally imported `.mtz` packages pass offline DRM verification during apply.
 * 4. `unlockAiWallpaperEntry`:
 *    - `com.android.thememanager.basemodule.utils.MiuiUtils` (`"enable_video_depth"`):
 *      `t()Z` & `wvg()Z` (`AiWallpaperConstants` `Set.contains(DeviceUtils.y())` gates) -> `true`.
 * 5. `bypassOldThemeVersionCheck`:
 *    - `com.android.thememanager.basemodule.resource.ResourceHelper->yz(ILjava/lang/String;)Z`
 *      (platform version filter used by `OnlineResourceDetail` & `RemoveUnsupportPreviewTask`) -> `true`.
 *    - `com.android.thememanager.miuixcompat.MIUIXCompatUtil`:
 *      `toq(String, Resource)Z` (`"checkComponentCompatible not compatible for :"`),
 *      `fu4(String, float)Z` (minimum Miuix float version check), and
 *      `i(String, Resource)Z` (`"_v12"` sub-resource check) -> `true`.
 */
class ThemeManagerHookStrategy : HookStrategy {
    override val id: String = "theme_manager_enhance"
    override val targetPackage: String = "com.android.thememanager"

    override fun matchesProcess(processName: String?): Boolean {
        if (processName == null) return true
        // Cover main UI process and Lockscreen/AI Wallpaper editor process (:keyguardeditor),
        // skipping background :videowallpaper, :mamldataprovider, and :pushservice processes.
        return processName == targetPackage ||
            processName == "$targetPackage:keyguardeditor"
    }

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled && config.system.themeManager.isAnyActive()
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        installSkipSplashAndAdsHooks(module, classLoader, config, handles)
        installUnlockGuestLimitHooks(module, classLoader, config, handles)
        installRestoreLocalImportHooks(module, classLoader, config, handles)
        installUnlockAiWallpaperHooks(module, classLoader, config, handles)
        installBypassOldVersionHooks(module, classLoader, config, handles)

        return handles
    }

    private fun installSkipSplashAndAdsHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. ThemeResourceTabActivity R8-obfuscated trySplash() (`uj2j()V` on v11.5.6.0)
        val tabActivityName = "com.android.thememanager.ThemeResourceTabActivity"
        if (ReflectHelper.loadClassOrNull(classLoader, tabActivityName) != null) {
            val trySplashDesc = DexKitCacheManager.getOrFindMethod("thm_tab_try_splash") { bridge ->
                val found = bridge.findMethod(
                    FindMethod.create().matcher(
                        MethodMatcher.create()
                            .declaredClass(tabActivityName)
                            .returnType("void")
                            .paramCount(0)
                            .usingStrings("trySplash: calling package = ", "tryAdSplash : start")
                    )
                ).firstOrNull() ?: return@getOrFindMethod null
                DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
            } ?: DexMethodDescriptor(tabActivityName, "uj2j")

            trySplashDesc.resolve(classLoader)?.let { m ->
                if (m.returnType == Void.TYPE) {
                    ReflectHelper.hookSafe(module, "${id}_skip_tab_splash", m) { chain ->
                        if (config.moduleEnabled && config.system.themeManager.skipSplashAndAds) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        // 2. miui.drm.DrmManager ad support flags
        ReflectHelper.loadClassOrNull(classLoader, "miui.drm.DrmManager")?.let { drmMgrCls ->
            for (m in ReflectHelper.findAllMethodsByNameOrR8(drmMgrCls, "isSupportAd")) {
                if (m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_drm_support_ad_${m.parameterCount}", m) { chain ->
                        if (config.moduleEnabled && config.system.themeManager.skipSplashAndAds) {
                            false
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }

            for (m in ReflectHelper.findAllMethodsByNameOrR8(drmMgrCls, "setSupportAd")) {
                if (m.returnType == Void.TYPE) {
                    val boolIdx = m.parameterTypes.indexOfFirst { it == Boolean::class.javaPrimitiveType }
                    ReflectHelper.hookSafe(module, "${id}_drm_set_support_ad_${m.parameterCount}", m) { chain ->
                        if (config.moduleEnabled && config.system.themeManager.skipSplashAndAds) {
                            if (boolIdx >= 0 && boolIdx < chain.args.size) {
                                val args = Array(chain.args.size) { i -> chain.args[i] }
                                args[boolIdx] = false
                                chain.proceed(args)
                            } else {
                                null
                            }
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        // 3. AdInfoResponse validity & list getters
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.thememanager.basemodule.ad.model.AdInfoResponse"
        )?.let { adRespCls ->
            for (m in ReflectHelper.findAllMethodsByNameOrR8(adRespCls, "isAdValid")) {
                if (m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_ad_is_valid_${m.parameterCount}", m) { chain ->
                        if (config.moduleEnabled && config.system.themeManager.skipSplashAndAds) {
                            false
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }

            ReflectHelper.findMethodExactOrR8(adRespCls, "getAdInfo")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_ad_get_info", m) { chain ->
                    if (config.moduleEnabled && config.system.themeManager.skipSplashAndAds) {
                        null
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(adRespCls, "getAdInfos")?.let { m ->
                if (List::class.java.isAssignableFrom(m.returnType)) {
                    ReflectHelper.hookSafe(module, "${id}_ad_get_infos", m) { chain ->
                        if (config.moduleEnabled && config.system.themeManager.skipSplashAndAds) {
                            Collections.emptyList<Any>()
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        // 4. Collapse inline ad ViewHolders in Font & Ringtone recommendation lists
        for (vhClsName in AD_VIEW_HOLDER_CLASSES) {
            val vhCls = ReflectHelper.loadClassOrNull(classLoader, vhClsName) ?: continue
            for (ctor in ReflectHelper.findConstructors(vhCls)) {
                if (ctor.parameterTypes.firstOrNull() == View::class.java) {
                    ReflectHelper.hookAfter(
                        module,
                        "${id}_collapse_${vhCls.simpleName}_${ctor.parameterCount}",
                        ctor
                    ) { chain, _ ->
                        if (!config.moduleEnabled || !config.system.themeManager.skipSplashAndAds) {
                            return@hookAfter
                        }
                        val itemView = chain.args.getOrNull(0) as? View ?: return@hookAfter
                        itemView.layoutParams = FrameLayout.LayoutParams(0, 0)
                        itemView.visibility = View.GONE
                    }?.let { handles.add(it) }
                }
            }
        }
    }

    private fun installUnlockGuestLimitHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val anonMgrCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.thememanager.detail.theme.util.AnonymousUseManager"
        ) ?: DexKitCacheManager.getOrFindClass("thm_anon_use_mgr") { bridge ->
            bridge.findClass(
                FindClass.create().matcher(
                    ClassMatcher.create().usingStrings("anonymous_use_resources")
                )
            ).firstOrNull()?.name
        }?.let { ReflectHelper.loadClassOrNull(classLoader, it) } ?: return

        // Hook non-static () -> int count getters (`x2()I` total count checked against `< 10` in
        // OnlineResourceDetailFragment, and `s()I` unreplenished count checked in AccountFragment).
        for (m in anonMgrCls.declaredMethods) {
            if (!Modifier.isStatic(m.modifiers) &&
                m.parameterCount == 0 &&
                m.returnType == Int::class.javaPrimitiveType
            ) {
                m.isAccessible = true
                ReflectHelper.hookSafe(module, "${id}_anon_count_${m.name}", m) { chain ->
                    if (config.moduleEnabled && config.system.themeManager.unlockFreeAndGuestLimit) {
                        0
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }
    }

    private fun installRestoreLocalImportHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. Classic LocalResourceListFragment footer import button (`nyj()Landroid/view/View;` on v11.5.6.0)
        val classicLocalFragName = "com.android.thememanager.activity.LocalResourceListFragment"
        ReflectHelper.loadClassOrNull(classLoader, classicLocalFragName)?.let { classicFragCls ->
            val getActivityMethod = ReflectHelper.findMethodExactOrR8(classicFragCls, "getActivity")
            val preferenceStyleField = classicFragCls.declaredFields.firstOrNull {
                !Modifier.isStatic(it.modifiers) && it.type == Boolean::class.javaPrimitiveType && it.name == "x"
            }?.apply { isAccessible = true }

            val getFooterDesc = DexKitCacheManager.getOrFindMethod("thm_classic_local_footer") { bridge ->
                val found = bridge.findMethod(
                    FindMethod.create().matcher(
                        MethodMatcher.create()
                            .declaredClass(classicFragCls.name)
                            .returnType("android.view.View")
                            .paramCount(0)
                            .usingStrings("getFooterView mActivityRef.get() is recycle", "category_type")
                    )
                ).firstOrNull() ?: return@getOrFindMethod null
                DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
            } ?: DexMethodDescriptor(classicFragCls.name, "nyj")

            getFooterDesc.resolve(classLoader)?.let { footerMethod ->
                ReflectHelper.hookSafe(module, "${id}_classic_local_import_footer", footerMethod) { chain ->
                    if (!config.moduleEnabled || !config.system.themeManager.restoreLocalThemeImport) {
                        return@hookSafe chain.proceed()
                    }
                    val frag = chain.thisObject ?: return@hookSafe chain.proceed()
                    val activity = runCatching { getActivityMethod?.invoke(frag) as? Activity }.getOrNull()
                    val intent = activity?.intent

                    var restoredCategory = false
                    var prevCategory = -1
                    if (intent != null && intent.hasExtra(EXTRA_CATEGORY_TYPE)) {
                        prevCategory = intent.getIntExtra(EXTRA_CATEGORY_TYPE, -1)
                        if (prevCategory == 0) {
                            intent.putExtra(EXTRA_CATEGORY_TYPE, -1)
                            restoredCategory = true
                        }
                    }

                    var restoredPrefStyle = false
                    if (preferenceStyleField != null) {
                        val curX = runCatching { preferenceStyleField.getBoolean(frag) }.getOrDefault(false)
                        if (curX) {
                            runCatching { preferenceStyleField.setBoolean(frag, false) }
                            restoredPrefStyle = true
                        }
                    }

                    try {
                        chain.proceed()
                    } finally {
                        if (restoredCategory && intent != null) {
                            intent.putExtra(EXTRA_CATEGORY_TYPE, prevCategory)
                        }
                        if (restoredPrefStyle && preferenceStyleField != null) {
                            runCatching { preferenceStyleField.setBoolean(frag, true) }
                        }
                    }
                }?.let { handles.add(it) }
            }
        }

        // 2. HyperOS 4 Mine-tab LocalThemeFragment floating import button (`mbx(List)V` -> `kt06()V`)
        val mineLocalFragName = "com.android.thememanager.mine.local.view.fragment.LocalThemeFragment"
        ReflectHelper.loadClassOrNull(classLoader, mineLocalFragName)?.let { mineFragCls ->
            val attachImportBtnMethod = DexKitCacheManager.getOrFindMethod("thm_mine_local_attach_import") { bridge ->
                val found = bridge.findMethod(
                    FindMethod.create().matcher(
                        MethodMatcher.create()
                            .declaredClass(mineFragCls.name)
                            .modifiers(Modifier.PRIVATE)
                            .returnType("void")
                            .paramCount(0)
                            .addInvoke("Landroidx/fragment/app/Fragment;->getView()Landroid/view/View;")
                    )
                ).firstOrNull() ?: return@getOrFindMethod null
                DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
            }?.resolve(classLoader) ?: ReflectHelper.findMethodExactOrR8(mineFragCls, "kt06")

            val updateListMethod = mineFragCls.declaredMethods.firstOrNull { m ->
                Modifier.isPublic(m.modifiers) &&
                    m.returnType == Void.TYPE &&
                    m.parameterTypes.size == 1 &&
                    m.parameterTypes[0] == List::class.java
            }?.apply { isAccessible = true }

            if (updateListMethod != null && attachImportBtnMethod != null) {
                ReflectHelper.hookAfter(module, "${id}_mine_local_import_btn", updateListMethod) { chain, _ ->
                    if (!config.moduleEnabled || !config.system.themeManager.restoreLocalThemeImport) {
                        return@hookAfter
                    }
                    val frag = chain.thisObject ?: return@hookAfter
                    val localAdapter = ReflectHelper.getFieldValue<Any>(frag, "f")
                    val inBatchEdit = if (localAdapter != null) {
                        val isEditMethod = ReflectHelper.findMethodExactOrR8(localAdapter.javaClass, "vq")
                        (runCatching { isEditMethod?.invoke(localAdapter) }.getOrNull() as? Boolean) ?: false
                    } else {
                        false
                    }
                    if (!inBatchEdit) {
                        runCatching { attachImportBtnMethod.invoke(frag) }
                        (ReflectHelper.getFieldValue<View>(frag, "w"))?.let { container ->
                            if (container.visibility != View.VISIBLE) {
                                container.visibility = View.VISIBLE
                            }
                        }
                    }
                }?.let { handles.add(it) }
            }
        }

        // 3. Offline DRM authorization pass for imported local `.mtz` themes (`DrmService.q(Resource)DrmResult`)
        val drmServiceName = "com.android.thememanager.controller.online.DrmService"
        val drmResultCls = ReflectHelper.loadClassOrNull(classLoader, "miui.drm.DrmManager\$DrmResult")
        val drmSuccessConst = drmResultCls?.let { ReflectHelper.getStaticFieldValue<Any>(it, "DRM_SUCCESS") }

        if (drmResultCls != null && drmSuccessConst != null &&
            ReflectHelper.loadClassOrNull(classLoader, drmServiceName) != null
        ) {
            val checkRightsDesc = DexKitCacheManager.getOrFindMethod("thm_drm_service_check_rights") { bridge ->
                val found = bridge.findMethod(
                    FindMethod.create().matcher(
                        MethodMatcher.create()
                            .declaredClass(drmServiceName)
                            .returnType("miui.drm.DrmManager\$DrmResult")
                            .paramCount(1)
                    )
                ).firstOrNull() ?: return@getOrFindMethod null
                DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
            } ?: DexMethodDescriptor(
                drmServiceName,
                "q",
                listOf("com.android.thememanager.basemodule.resource.model.Resource")
            )

            checkRightsDesc.resolve(classLoader)?.let { checkRightsMethod ->
                ReflectHelper.hookSafe(module, "${id}_drm_service_rights", checkRightsMethod) { chain ->
                    val thm = config.system.themeManager
                    if (config.moduleEnabled && (thm.restoreLocalThemeImport || thm.unlockFreeAndGuestLimit)) {
                        drmSuccessConst
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }
    }

    private fun installUnlockAiWallpaperHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val miuiUtilsName = DexKitCacheManager.getOrFindClass("thm_miui_utils_cls") { bridge ->
            bridge.findClass(
                FindClass.create().matcher(
                    ClassMatcher.create().usingStrings(
                        "product/media/wallpaper/sysui_editor_wallpaper_group/enable_video_depth"
                    )
                )
            ).firstOrNull()?.name
        } ?: "com.android.thememanager.basemodule.utils.MiuiUtils"

        val miuiUtilsCls = ReflectHelper.loadClassOrNull(classLoader, miuiUtilsName)
            ?: ReflectHelper.loadClassOrNull(classLoader, "com.android.thememanager.basemodule.utils.MiuiUtils")
            ?: return

        val aiGateMethodNames = DexKitCacheManager.getOrFindStrings("thm_ai_wallpaper_gates") { bridge ->
            bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .declaredClass(miuiUtilsCls.name)
                        .modifiers(Modifier.STATIC)
                        .returnType("boolean")
                        .paramCount(0)
                        .addInvoke("Ljava/util/Set;->contains(Ljava/lang/Object;)Z")
                )
            ).map { it.methodName }.distinct()
        }.ifEmpty { listOf("t", "wvg") }

        for (methodName in aiGateMethodNames) {
            val m = ReflectHelper.findMethodExactOrR8(miuiUtilsCls, methodName) ?: continue
            if (Modifier.isStatic(m.modifiers) &&
                m.parameterCount == 0 &&
                m.returnType == Boolean::class.javaPrimitiveType
            ) {
                ReflectHelper.hookSafe(module, "${id}_ai_wallpaper_$methodName", m) { chain ->
                    if (config.moduleEnabled && config.system.themeManager.unlockAiWallpaperEntry) {
                        true
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }
    }

    private fun installBypassOldVersionHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. ResourceHelper.yz(int platformVersion, String resourceCode) -> boolean
        val resHelperName = "com.android.thememanager.basemodule.resource.ResourceHelper"
        if (ReflectHelper.loadClassOrNull(classLoader, resHelperName) != null) {
            val platformCheckDesc = DexKitCacheManager.getOrFindMethod("thm_res_helper_platform_ver") { bridge ->
                val found = bridge.findMethod(
                    FindMethod.create().matcher(
                        MethodMatcher.create()
                            .declaredClass(resHelperName)
                            .modifiers(Modifier.STATIC)
                            .returnType("boolean")
                            .paramTypes("int", "java.lang.String")
                    )
                ).firstOrNull() ?: return@getOrFindMethod null
                DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
            } ?: DexMethodDescriptor(resHelperName, "yz", listOf("int", "java.lang.String"))

            platformCheckDesc.resolve(classLoader)?.let { m ->
                if (m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_res_platform_compat", m) { chain ->
                        if (config.moduleEnabled && config.system.themeManager.bypassOldThemeVersionCheck) {
                            true
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        // 2. MIUIXCompatUtil component & themeVersion compatibility checks (`toq`, `fu4`, `i`)
        val miuixCompatName = "com.android.thememanager.miuixcompat.MIUIXCompatUtil"
        val miuixCompatCls = ReflectHelper.loadClassOrNull(classLoader, miuixCompatName) ?: return

        val compCompatDesc = DexKitCacheManager.getOrFindMethod("thm_miuix_comp_compat") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .declaredClass(miuixCompatName)
                        .modifiers(Modifier.STATIC)
                        .returnType("boolean")
                        .usingStrings("checkComponentCompatible not compatible for :")
                )
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        } ?: DexMethodDescriptor(
            miuixCompatName,
            "toq",
            listOf("java.lang.String", "com.android.thememanager.basemodule.resource.model.Resource")
        )

        compCompatDesc.resolve(classLoader)?.let { m ->
            if (m.returnType == Boolean::class.javaPrimitiveType) {
                ReflectHelper.hookSafe(module, "${id}_miuix_comp_compat", m) { chain ->
                    if (config.moduleEnabled && config.system.themeManager.bypassOldThemeVersionCheck) {
                        true
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        val floatVerMethod = miuixCompatCls.declaredMethods.firstOrNull { m ->
            Modifier.isStatic(m.modifiers) &&
                m.returnType == Boolean::class.javaPrimitiveType &&
                m.parameterTypes.size == 2 &&
                m.parameterTypes[0] == String::class.java &&
                m.parameterTypes[1] == Float::class.javaPrimitiveType
        }?.apply { isAccessible = true }

        floatVerMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_miuix_float_ver", m) { chain ->
                if (config.moduleEnabled &&
                    config.system.themeManager.bypassOldThemeVersionCheck &&
                    chain.args.getOrNull(0) != null
                ) {
                    true
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        val v12SubResDesc = DexKitCacheManager.getOrFindMethod("thm_miuix_v12_subres") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .declaredClass(miuixCompatName)
                        .modifiers(Modifier.STATIC)
                        .returnType("boolean")
                        .usingStrings("_v12")
                )
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        } ?: DexMethodDescriptor(
            miuixCompatName,
            "i",
            listOf("java.lang.String", "com.android.thememanager.basemodule.resource.model.Resource")
        )

        v12SubResDesc.resolve(classLoader)?.let { m ->
            if (m.returnType == Boolean::class.javaPrimitiveType) {
                ReflectHelper.hookSafe(module, "${id}_miuix_v12_subres", m) { chain ->
                    if (config.moduleEnabled && config.system.themeManager.bypassOldThemeVersionCheck) {
                        true
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }
    }

    companion object {
        private const val EXTRA_CATEGORY_TYPE = "category_type"

        private val AD_VIEW_HOLDER_CLASSES = listOf(
            "com.android.thememanager.recommend.view.listview.viewholder.SelfFontItemAdViewHolder",
            "com.android.thememanager.recommend.view.listview.viewholder.SelfRingtoneItemAdViewHolder"
        )
    }
}
