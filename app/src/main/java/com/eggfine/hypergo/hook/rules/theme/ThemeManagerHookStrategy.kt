package com.eggfine.hypergo.hook.rules.theme

import android.app.Activity
import android.view.View
import android.widget.FrameLayout
import com.eggfine.hypergo.hook.compat.ThemeManagerTargets
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Modifier
import java.util.Collections

/**
 * Ad purification, guest 10-item download limit unlock, local `.mtz` import button restoration,
 * AI wallpaper device-whitelist unlock, and legacy theme compatibility bypass for HyperOS 4
 * ThemeManager (`com.android.thememanager`).
 *
 * What goes by another name in every version stands in [ThemeManagerTargets].
 * 1. `skipSplashAndAds`:
 *    - `ThemeResourceTabActivity.trySplash()` -> no-op.
 *    - `miui.drm.DrmManager`: `isSupportAd(...)Z` -> `false`, `setSupportAd(...)V` -> forces `false`.
 *    - `com.android.thememanager.basemodule.ad.model.AdInfoResponse`:
 *      `isAdValid(...)Z` -> `false`, `getAdInfo` -> `null`, `getAdInfos` -> `emptyList()`.
 *    - `SelfFontItemAdViewHolder` & `SelfRingtoneItemAdViewHolder` constructors: collapses ad `itemView` to `0x0` `GONE`.
 * 2. `unlockFreeAndGuestLimit`:
 *    - `com.android.thememanager.detail.theme.util.AnonymousUseManager` (`"anonymous_use_resources"`):
 *      what it counts, which is checked against `< 10`, -> `0`.
 * 3. `restoreLocalThemeImport`:
 *    - `com.android.thememanager.activity.LocalResourceListFragment`
 *      (classic local theme list): temporarily clears `category_type == 0` / `x == true` gate so native
 *      `theme_import_from_sdcard_btn_layout` (`0x7f0e0475`, `id/import_btn`) inflates with full click & Folme handlers.
 *    - `com.android.thememanager.mine.local.view.fragment.LocalThemeFragment`
 *      (HyperOS 4 Mine-tab local theme grid): attaches and reveals the native HyperMaterial
 *      floating `me_theme_import_btn_layout` (`0x7f0e0230`) whenever not in batch-selection mode (`!f.vq()`).
 *    - `com.android.thememanager.controller.online.DrmService`:
 *      returns `DrmResult.DRM_SUCCESS` when `restoreLocalThemeImport` or `unlockFreeAndGuestLimit` is active so
 *      locally imported `.mtz` packages pass offline DRM verification during apply.
 * 4. `unlockAiWallpaperEntry`:
 *    - `com.android.thememanager.basemodule.utils.MiuiUtils` (`"enable_video_depth"`):
 *      the lists of phones in `AiWallpaperConstants` -> `true`.
 * 5. `bypassOldThemeVersionCheck`:
 *    - `com.android.thememanager.basemodule.resource.ResourceHelper`
 *      (platform version filter used by `OnlineResourceDetail` & `RemoveUnsupportPreviewTask`) -> `true`.
 *    - `com.android.thememanager.miuixcompat.MIUIXCompatUtil`:
 *      components, the least version of Miuix, and the parts for V12 -> `true`.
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
        // 1. ThemeResourceTabActivity
        ThemeManagerTargets.showSplash.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_skip_tab_splash", m) { chain ->
                if (config.moduleEnabled && config.system.themeManager.skipSplashAndAds) {
                    null
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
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
        val anonMgrCls = ThemeManagerTargets.guests.find(classLoader) ?: return

        // Hook non-static () -> int count getters: the total, checked against `< 10` in
        // OnlineResourceDetailFragment, and what is not made up for, checked in AccountFragment.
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
        // 1. Classic LocalResourceListFragment footer import button
        val classicLocalFragName = "com.android.thememanager.activity.LocalResourceListFragment"
        ReflectHelper.loadClassOrNull(classLoader, classicLocalFragName)?.let { classicFragCls ->
            val getActivityMethod = ReflectHelper.findMethodExactOrR8(classicFragCls, "getActivity")
            val preferenceStyleField = classicFragCls.declaredFields.firstOrNull {
                !Modifier.isStatic(it.modifiers) && it.type == Boolean::class.javaPrimitiveType && it.name == "x"
            }?.apply { isAccessible = true }

            ThemeManagerTargets.classicFooter.find(classLoader)?.let { footerMethod ->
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

        // 2. HyperOS 4 Mine-tab LocalThemeFragment floating import button
        val mineLocalFragName = "com.android.thememanager.mine.local.view.fragment.LocalThemeFragment"
        ReflectHelper.loadClassOrNull(classLoader, mineLocalFragName)?.let { mineFragCls ->
            val attachImportBtnMethod = ThemeManagerTargets.addImport.find(classLoader)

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

        // 3. Offline DRM authorization pass for imported local `.mtz` themes
        val drmResultCls = ReflectHelper.loadClassOrNull(classLoader, "miui.drm.DrmManager\$DrmResult")
        val drmSuccessConst = drmResultCls?.let { ReflectHelper.getStaticFieldValue<Any>(it, "DRM_SUCCESS") }

        if (drmSuccessConst != null) {
            ThemeManagerTargets.checkRights.find(classLoader)?.let { checkRightsMethod ->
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
        for (m in ThemeManagerTargets.hasAiWallpaper.find(classLoader).orEmpty()) {
            ReflectHelper.hookSafe(module, "${id}_ai_wallpaper_${m.name}", m) { chain ->
                if (config.moduleEnabled && config.system.themeManager.unlockAiWallpaperEntry) {
                    true
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }
    }

    private fun installBypassOldVersionHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. ResourceHelper: the version of the platform
        ThemeManagerTargets.fitsPlatform.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_res_platform_compat", m) { chain ->
                if (config.moduleEnabled && config.system.themeManager.bypassOldThemeVersionCheck) {
                    true
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        // 2. MIUIXCompatUtil: components and the version of the theme
        ThemeManagerTargets.fitsComponent.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_miuix_comp_compat", m) { chain ->
                if (config.moduleEnabled && config.system.themeManager.bypassOldThemeVersionCheck) {
                    true
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        ThemeManagerTargets.fitsVersion.find(classLoader)?.let { m ->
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

        ThemeManagerTargets.hasV12.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_miuix_v12_subres", m) { chain ->
                if (config.moduleEnabled && config.system.themeManager.bypassOldThemeVersionCheck) {
                    true
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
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
