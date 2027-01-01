package com.eggfine.hypergo.hook.rules.browser

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.view.View
import com.eggfine.hypergo.hook.compat.BrowserTargets
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.Collections
import java.util.HashMap
import java.util.concurrent.ConcurrentHashMap

/**
 * Purification, UA Client-Hints synchronization, blacklist bypass, and debug/pre-release panel unlock
 * for HyperOS 4 Xiaomi Browser (`com.android.browser`).
 *
 * What goes by another name in every version stands in [BrowserTargets].
 * 1. `skipSplashAndAds`:
 *    - `com.android.browser.splash.SplashAdManager`:
 *      `inWhiteList(String)Z` -> `true`, `canShowSplashAd(...)Z` -> `false`,
 *      `requestAd(Context)V` & `onTrackAppOpenThird(Context)V` -> no-op.
 *    - `com.android.browser.splash.SplashActiveAdManager`:
 *      `canShowSplashAd()Z` -> `false`, `requestAd(int)V` -> no-op.
 *    - `com.msa.sdk.core.splash.SystemSplashAd`:
 *      `getIsSupportPassiveSplashAd(Context, String)Z` -> `false`, `requestAd(...)V` -> no-op.
 *    - `com.android.browser.Controller` widget/guide/ad marketing dialogs, `AiSearchScanUtil`,
 *      `FloatingDialogManager.showFloatingDialog(int)V`, `OpenPuhDialogManager.checkShow(...)V` -> no-op.
 *    - `miui.browser.util.prefs.KvPrefs`: the switches for advertising and recommendations -> `false`.
 * 2. `blockUpdateCheck`:
 *    - `com.android.browser.data.pref.KVPrefs.isShowUpdateDialogToday()Z` -> `false`.
 *    - `com.android.browser.data.VersionUpdateInfoManager`:
 *      `isNewVersionInLocal(Context)Z` -> `false`, `showUpdateDialog(...)V` & `beginDownload(...)V` -> no-op.
 *    - `com.market.sdk.XiaomiUpdateAgent$CheckUpdateTask`:
 *      `doInBackground` -> `1` (no update), `showUpdateDialog` / `onPostExecute` -> no-op.
 * 3. `hideSimpleHomeHeader`:
 *    - `com.android.browser.homepage.SimpleVersionHomeLayout`:
 *      `isSimpleSettingsEnable()Z` -> `false`, collapses top header icons while keeping
 *      `mRlSimplePageTopView` `View.INVISIBLE` so search-box top spacing does not collide with status bar.
 * 4. `restoreSearchSelection`:
 *    - `miui.browser.util.prefs.KvPrefs` getter using `"pref_show_sug_switch_view"` -> `true`.
 * 5. `syncClientHintsUa`:
 *    - `org.chromium.android_webview.AwSettings.setUserAgentString(String)V` (both bundled Browser
 *      Chromium `AwSettings` and system WebView provider `AwSettings` if loaded): syncs
 *      `setUserAgentMetadataFromMap({"MOBILE": false})` for desktop UA and `{}` for mobile UA.
 * 6. `fixBackKey`:
 *    - `com.android.browser.menu.PortraitMenuDialog.onViewCreated(View, Bundle)V`: syncs
 *      `onHiddenChanged(isHidden())` so pre-attached hidden menu dialog does not intercept Back gestures.
 * 7. `fixBackKeyAndDisableBlacklist`:
 *    - `BrowserSettings.checkSecurityUrlEnable()Z` & `SearchModuleSettings.checkSecurityUrlEnable()Z` -> `false`,
 *      `CustomTabsIntentData.getIgnoreSecurityUrl()Z` -> `true`, `SecurityUrlManager` (`phish` / `doPhish` /
 *      `loadSecurityWarningUrl` / `showSecurityWarningDialog`) -> no-op, `BlackListUtil` / `OpenAppUtil` /
 *      `OpenAppServiceImpl` blacklist checks -> `false`.
 * 8. `enableDebugAndPreRelease`:
 *    - `BrowserSettings.getDebugMode()Z` (`pref_key_debug_mode_203210200`) -> `true`,
 *      `BrowserSettings.getFormalDebugMode()Z` (`pref_key_debug_mode_formal`, unlocks
 *      `FormalDebugAddressFragment` pre-release switcher UI without forcing staging URLs) -> `true`,
 *      `com.duokan.reader.BaseEnv.isInDeveloperMode()Z` -> `true`.
 */
class BrowserHookStrategy : HookStrategy {
    override val id: String = "mi_browser_purify"
    override val targetPackage: String = "com.android.browser"

    private val hookedAwSettingsClasses = ConcurrentHashMap.newKeySet<Class<*>>()

    override fun matchesProcess(processName: String?): Boolean {
        if (processName == null) return true
        // Exclude isolated Chromium renderer/GPU processes (:sandboxed_process0, :privileged_process0)
        // and background push/widget processes while covering main UI, WebApps, and FullSearch.
        return processName == targetPackage ||
            processName == "$targetPackage:webapps" ||
            processName == "$targetPackage:fullsearch"
    }

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled && config.system.browser.isAnyActive()
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        hookedAwSettingsClasses.clear()

        installSkipSplashAndAdsHooks(module, classLoader, config, handles)
        installBlockUpdateHooks(module, classLoader, config, handles)
        installHideSimpleHomeHeaderHooks(module, classLoader, config, handles)
        installRestoreSearchSelectionHooks(module, classLoader, config, handles)
        installSyncClientHintsUaHooks(module, classLoader, config, handles)
        installFixBackAndBlacklistHooks(module, classLoader, config, handles)
        installDebugAndPreReleaseHooks(module, classLoader, config, handles)

        return handles
    }

    private fun installSkipSplashAndAdsHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. SplashAdManager
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.browser.splash.SplashAdManager"
        )?.let { splashCls ->
            ReflectHelper.findMethodExactOrR8(splashCls, "inWhiteList", String::class.java)?.let { m ->
                if (m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_splash_whitelist", m) { chain ->
                        if (config.moduleEnabled && config.system.browser.skipSplashAndAds) {
                            true
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }

            for (m in ReflectHelper.findAllMethodsByNameOrR8(splashCls, "canShowSplashAd")) {
                if (m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_splash_can_show_${m.parameterCount}", m) { chain ->
                        if (config.moduleEnabled && config.system.browser.skipSplashAndAds) {
                            false
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }

            for (m in ReflectHelper.findAllMethodsByNameOrR8(splashCls, "requestAd")) {
                if (m.returnType == Void.TYPE) {
                    ReflectHelper.hookSafe(module, "${id}_splash_req_ad_${m.parameterCount}", m) { chain ->
                        if (config.moduleEnabled && config.system.browser.skipSplashAndAds) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }

            BrowserTargets.openThirdApp.find(classLoader)?.let { thirdOpenMethod ->
                ReflectHelper.hookSafe(module, "${id}_splash_third_open", thirdOpenMethod) { chain ->
                    if (config.moduleEnabled && config.system.browser.skipSplashAndAds) {
                        null
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        // 2. SplashActiveAdManager
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.browser.splash.SplashActiveAdManager"
        )?.let { activeSplashCls ->
            for (m in ReflectHelper.findAllMethodsByNameOrR8(activeSplashCls, "canShowSplashAd")) {
                if (m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_active_splash_can_show_${m.parameterCount}", m) { chain ->
                        if (config.moduleEnabled && config.system.browser.skipSplashAndAds) {
                            false
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }

            for (m in ReflectHelper.findAllMethodsByNameOrR8(activeSplashCls, "requestAd")) {
                if (m.returnType == Void.TYPE) {
                    ReflectHelper.hookSafe(module, "${id}_active_splash_req_${m.parameterCount}", m) { chain ->
                        if (config.moduleEnabled && config.system.browser.skipSplashAndAds) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        // 3. MSA SystemSplashAd
        BrowserTargets.hasSystemSplash.find(classLoader)?.let { passiveSupport ->
            ReflectHelper.hookSafe(module, "${id}_msa_passive_splash", passiveSupport) { chain ->
                if (config.moduleEnabled && config.system.browser.skipSplashAndAds) {
                    false
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        val systemSplash = ReflectHelper.loadClassOrNull(classLoader, "com.msa.sdk.core.splash.SystemSplashAd")
        for (m in systemSplash?.let { ReflectHelper.findAllMethodsByNameOrR8(it, "requestAd") }.orEmpty()) {
            if (m.returnType == Void.TYPE) {
                ReflectHelper.hookSafe(module, "${id}_msa_req_ad_${m.parameterCount}", m) { chain ->
                    if (config.moduleEnabled && config.system.browser.skipSplashAndAds) {
                        null
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        // 4. Controller widget/shortcut/guide marketing dialogs
        ReflectHelper.loadClassOrNull(classLoader, "com.android.browser.Controller")?.let { controllerCls ->
            for (methodName in CONTROLLER_PROMO_DIALOG_METHODS) {
                for (m in ReflectHelper.findAllMethodsByNameOrR8(controllerCls, methodName)) {
                    if (m.returnType == Void.TYPE) {
                        ReflectHelper.hookSafe(module, "${id}_ctrl_${m.name}_${m.parameterCount}", m) { chain ->
                            if (config.moduleEnabled && config.system.browser.skipSplashAndAds) {
                                null
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
                }
            }
        }

        // 5. AI Search Scan guide, Floating marketing dialog & Push notification nag dialog
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.browser.util.AiSearchScanUtil"
        )?.let { aiScanCls ->
            ReflectHelper.findMethodExactOrR8(aiScanCls, "showScanScanGuideDialog", Activity::class.java)?.let { m ->
                if (m.returnType == Void.TYPE) {
                    ReflectHelper.hookSafe(module, "${id}_ai_scan_guide_show", m) { chain ->
                        if (config.moduleEnabled && config.system.browser.skipSplashAndAds) null else chain.proceed()
                    }?.let { handles.add(it) }
                }
            }
            ReflectHelper.findMethodExactOrR8(aiScanCls, "isCanShowAiScanGuideDialog")?.let { m ->
                if (m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_ai_scan_guide_can_show", m) { chain ->
                        if (config.moduleEnabled && config.system.browser.skipSplashAndAds) false else chain.proceed()
                    }?.let { handles.add(it) }
                }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.browser.operation.floatingdialog.FloatingDialogManager"
        )?.let { floatDlgCls ->
            for (m in ReflectHelper.findAllMethodsByNameOrR8(floatDlgCls, "showFloatingDialog")) {
                if (m.returnType == Void.TYPE) {
                    ReflectHelper.hookSafe(module, "${id}_floating_dlg_${m.parameterCount}", m) { chain ->
                        if (config.moduleEnabled && config.system.browser.skipSplashAndAds) null else chain.proceed()
                    }?.let { handles.add(it) }
                }
            }
        }

        BrowserTargets.askForPush.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_open_push_dlg_${m.parameterCount}", m) { chain ->
                if (config.moduleEnabled && config.system.browser.skipSplashAndAds) null else chain.proceed()
            }?.let { handles.add(it) }
        }

        // 6. KvPrefs R8-obfuscated ad & recommendation feed switches -> false
        for (switch in BrowserTargets.adSwitches) {
            switch.find(classLoader)?.let { getter ->
                ReflectHelper.hookSafe(module, "${id}_${switch.key}", getter) { chain ->
                    if (config.moduleEnabled && config.system.browser.skipSplashAndAds) {
                        false
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }
    }

    private fun installBlockUpdateHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. Browser internal update checker (KVPrefs + VersionUpdateInfoManager)
        ReflectHelper.loadClassOrNull(classLoader, "com.android.browser.data.pref.KVPrefs")?.let { dataKvCls ->
            ReflectHelper.findMethodExactOrR8(dataKvCls, "isShowUpdateDialogToday")?.let { m ->
                if (m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_upd_dialog_today", m) { chain ->
                        if (config.moduleEnabled && config.system.browser.blockUpdateCheck) false else chain.proceed()
                    }?.let { handles.add(it) }
                }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.browser.data.VersionUpdateInfoManager"
        )?.let { updMgrCls ->
            ReflectHelper.findMethodExactOrR8(updMgrCls, "isNewVersionInLocal", Context::class.java)?.let { m ->
                if (m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_upd_new_in_local", m) { chain ->
                        if (config.moduleEnabled && config.system.browser.blockUpdateCheck) false else chain.proceed()
                    }?.let { handles.add(it) }
                }
            }

            for (name in listOf("showUpdateDialog", "beginDownload", "checkUpdate")) {
                for (m in ReflectHelper.findAllMethodsByNameOrR8(updMgrCls, name)) {
                    if (m.returnType == Void.TYPE) {
                        ReflectHelper.hookSafe(module, "${id}_upd_mgr_${m.name}_${m.parameterCount}", m) { chain ->
                            if (config.moduleEnabled && config.system.browser.blockUpdateCheck) null else chain.proceed()
                        }?.let { handles.add(it) }
                    }
                }
            }
        }

        // 2. Xiaomi Market SDK CheckUpdateTask
        BrowserTargets.checkUpdate.find(classLoader)?.declaredMethods?.forEach { m ->
            if (m.isBridge || m.isSynthetic) return@forEach
            when (m.name) {
                "doInBackground" -> {
                    if (m.returnType == Int::class.javaObjectType || m.returnType == Any::class.java) {
                        m.isAccessible = true
                        ReflectHelper.hookSafe(module, "${id}_market_upd_do_in_bg", m) { chain ->
                            if (config.moduleEnabled && config.system.browser.blockUpdateCheck) {
                                1 // STATUS_NO_UPDATE
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
                }
                "onPostExecute", "showUpdateDialog" -> {
                    if (m.returnType == Void.TYPE) {
                        m.isAccessible = true
                        ReflectHelper.hookSafe(module, "${id}_market_upd_${m.name}", m) { chain ->
                            if (config.moduleEnabled && config.system.browser.blockUpdateCheck) {
                                null
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
                }
            }
        }
    }

    private fun installHideSimpleHomeHeaderHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val simpleHomeCls = BrowserTargets.simpleHome.find(classLoader) ?: return

        ReflectHelper.findMethodExactOrR8(simpleHomeCls, "isSimpleSettingsEnable")?.let { m ->
            if (m.returnType == Boolean::class.javaPrimitiveType) {
                ReflectHelper.hookSafe(module, "${id}_simple_home_settings_enable", m) { chain ->
                    if (config.moduleEnabled && config.system.browser.hideSimpleHomeHeader) {
                        false
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        fun syncHeaderVisibility(instance: Any?) {
            if (instance == null) return
            val hide = config.moduleEnabled && config.system.browser.hideSimpleHomeHeader
            // Keep mRlSimplePageTopView INVISIBLE (not GONE or null) so search input stays properly spaced below status bar
            (ReflectHelper.getFieldValue<View>(instance, "mRlSimplePageTopView"))?.let { topBar ->
                val desired = if (hide) View.INVISIBLE else View.VISIBLE
                if (topBar.visibility != desired) {
                    topBar.visibility = desired
                }
            }
            if (hide) {
                (ReflectHelper.getFieldValue<View>(instance, "mSimpleSettingsIcon"))?.visibility = View.GONE
                (ReflectHelper.getFieldValue<View>(instance, "mIvChangeProUiIcon"))?.visibility = View.GONE
            }
        }

        for (ctor in ReflectHelper.findConstructors(simpleHomeCls)) {
            ReflectHelper.hookAfter(module, "${id}_simple_home_init_${ctor.parameterCount}", ctor) { chain, _ ->
                if (config.moduleEnabled && config.system.browser.hideSimpleHomeHeader) {
                    syncHeaderVisibility(chain.thisObject)
                }
            }?.let { handles.add(it) }
        }

        ReflectHelper.findMethodExactOrR8(
            simpleHomeCls,
            "updateNightMode",
            Boolean::class.javaPrimitiveType!!
        )?.let { updateNight ->
            ReflectHelper.hookAfter(module, "${id}_simple_home_night_sync", updateNight) { chain, _ ->
                if (config.moduleEnabled && config.system.browser.hideSimpleHomeHeader) {
                    syncHeaderVisibility(chain.thisObject)
                }
            }?.let { handles.add(it) }
        }
    }

    private fun installRestoreSearchSelectionHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        BrowserTargets.canChooseEngine.find(classLoader)?.let { getter ->
            ReflectHelper.hookSafe(module, "${id}_restore_search_selection", getter) { chain ->
                if (config.moduleEnabled && config.system.browser.restoreSearchSelection) {
                    true
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }
    }

    private fun installSyncClientHintsUaHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        fun hookAwSettingsClass(awSettingsCls: Class<*>?) {
            if (awSettingsCls == null || !hookedAwSettingsClasses.add(awSettingsCls)) return
            val setUaMethod = ReflectHelper.findMethodExactOrR8(
                awSettingsCls,
                "setUserAgentString",
                String::class.java
            ) ?: return
            val setMetaMethod = ReflectHelper.findMethodExactOrR8(
                awSettingsCls,
                "setUserAgentMetadataFromMap",
                Map::class.java
            ) ?: return

            ReflectHelper.hookAfter(
                module,
                "${id}_aw_ua_ch_${System.identityHashCode(awSettingsCls)}",
                setUaMethod
            ) { chain, _ ->
                if (!config.moduleEnabled || !config.system.browser.syncClientHintsUa) return@hookAfter
                val target = chain.thisObject ?: return@hookAfter
                val ua = chain.args.getOrNull(0) as? String ?: return@hookAfter

                val isDesktopUa = ua.contains("Linux x86_64") ||
                    ua.contains("Windows NT") ||
                    ua.contains("Macintosh") ||
                    (ua.contains("X11;") && !ua.contains("Android"))

                val isMobileUa = ua.contains("Android") && ua.contains("Mobile")

                if (isDesktopUa) {
                    val desktopMeta = HashMap<String, Any>(2).apply {
                        put("MOBILE", false)
                    }
                    runCatching { setMetaMethod.invoke(target, desktopMeta) }
                } else if (isMobileUa) {
                    runCatching { setMetaMethod.invoke(target, Collections.emptyMap<String, Any>()) }
                }
            }?.let { handles.add(it) }
        }

        // 1. Browser's bundled Chromium AwSettings
        hookAwSettingsClass(ReflectHelper.loadClassOrNull(classLoader, AW_SETTINGS_CLASS))

        // 2. Fallback if system WebViewFactory provider is initialized later in a sub-activity
        ReflectHelper.loadClassOrNull(classLoader, "android.webkit.WebViewFactory")?.let { factoryCls ->
            ReflectHelper.findMethodByNameOrR8(factoryCls, "getProvider", 0)?.let { getProviderMethod ->
                ReflectHelper.hookAfter(module, "${id}_webview_factory_provider", getProviderMethod) { _, provider ->
                    val providerLoader = provider?.javaClass?.classLoader ?: return@hookAfter
                    if (providerLoader !== classLoader) {
                        hookAwSettingsClass(ReflectHelper.loadClassOrNull(providerLoader, AW_SETTINGS_CLASS))
                    }
                }?.let { handles.add(it) }
            }
        }
    }

    private fun installFixBackAndBlacklistHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. Fix PortraitMenuDialog swallowing first Back press when hidden
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.browser.menu.PortraitMenuDialog"
        )?.let { menuDlgCls ->
            val onViewCreated = ReflectHelper.findMethodExactOrR8(
                menuDlgCls,
                "onViewCreated",
                View::class.java,
                Bundle::class.java
            )
            val isHiddenMethod = ReflectHelper.findMethodExactOrR8(menuDlgCls, "isHidden")
            val onHiddenChangedMethod = ReflectHelper.findMethodExactOrR8(
                menuDlgCls,
                "onHiddenChanged",
                Boolean::class.javaPrimitiveType!!
            )
            if (onViewCreated != null && isHiddenMethod != null && onHiddenChangedMethod != null) {
                ReflectHelper.hookAfter(module, "${id}_portrait_menu_back_fix", onViewCreated) { chain, _ ->
                    if (!config.moduleEnabled || !config.system.browser.fixBackKey) {
                        return@hookAfter
                    }
                    val dlg = chain.thisObject ?: return@hookAfter
                    val hidden = (runCatching { isHiddenMethod.invoke(dlg) }.getOrNull() as? Boolean) ?: return@hookAfter
                    runCatching { onHiddenChangedMethod.invoke(dlg, hidden) }
                }?.let { handles.add(it) }
            }
        }

        // 2. Disable security URL / phishing / host & app-jump blacklists
        for (settingsClsName in listOf(
            "com.android.browser.BrowserSettings",
            "com.android.browser.search.interaction.settings.SearchModuleSettings"
        )) {
            ReflectHelper.loadClassOrNull(classLoader, settingsClsName)?.let { cls ->
                ReflectHelper.findMethodExactOrR8(cls, "checkSecurityUrlEnable")?.let { m ->
                    if (m.returnType == Boolean::class.javaPrimitiveType) {
                        ReflectHelper.hookSafe(
                            module,
                            "${id}_sec_url_${cls.simpleName}",
                            m
                        ) { chain ->
                            if (config.moduleEnabled && config.system.browser.fixBackKeyAndDisableBlacklist) {
                                false
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
                }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.browser.customtabs.CustomTabsIntentData"
        )?.let { customTabsCls ->
            ReflectHelper.findMethodExactOrR8(customTabsCls, "getIgnoreSecurityUrl")?.let { m ->
                if (m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_customtabs_ignore_sec_url", m) { chain ->
                        if (config.moduleEnabled && config.system.browser.fixBackKeyAndDisableBlacklist) {
                            true
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.browser.customtabs.phish.SecurityUrlManager"
        )?.let { phishMgrCls ->
            for (methodName in listOf("phish", "doPhish", "loadSecurityWarningUrl", "showSecurityWarningDialog")) {
                for (m in ReflectHelper.findAllMethodsByNameOrR8(phishMgrCls, methodName)) {
                    if (m.returnType == Void.TYPE) {
                        ReflectHelper.hookSafe(module, "${id}_phish_${m.name}_${m.parameterCount}", m) { chain ->
                            if (config.moduleEnabled && config.system.browser.fixBackKeyAndDisableBlacklist) {
                                null
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
                }
            }
        }

        for ((clsName, methodNames) in BLACKLIST_CHECK_TARGETS) {
            val cls = ReflectHelper.loadClassOrNull(classLoader, clsName) ?: continue
            for (methodName in methodNames) {
                for (m in ReflectHelper.findAllMethodsByNameOrR8(cls, methodName)) {
                    if (m.returnType == Boolean::class.javaPrimitiveType) {
                        ReflectHelper.hookSafe(
                            module,
                            "${id}_bl_${cls.simpleName}_${m.name}_${m.parameterCount}",
                            m
                        ) { chain ->
                            if (config.moduleEnabled && config.system.browser.fixBackKeyAndDisableBlacklist) {
                                false
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
                }
            }
        }
    }

    private fun installDebugAndPreReleaseHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        BrowserTargets.isDebug.find(classLoader)?.let { getDebugMethod ->
            ReflectHelper.hookSafe(module, "${id}_debug_mode", getDebugMethod) { chain ->
                if (config.moduleEnabled && config.system.browser.enableDebugAndPreRelease) {
                    true
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        val settings = ReflectHelper.loadClassOrNull(classLoader, "com.android.browser.BrowserSettings")
        settings?.let { ReflectHelper.findMethodExactOrR8(it, "getFormalDebugMode") }?.let { formalMethod ->
            if (formalMethod.returnType == Boolean::class.javaPrimitiveType) {
                ReflectHelper.hookSafe(module, "${id}_formal_debug_mode", formalMethod) { chain ->
                    if (config.moduleEnabled && config.system.browser.enableDebugAndPreRelease) {
                        true
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        ReflectHelper.loadClassOrNull(classLoader, "com.duokan.reader.BaseEnv")?.let { baseEnvCls ->
            ReflectHelper.findMethodExactOrR8(baseEnvCls, "isInDeveloperMode")?.let { devModeMethod ->
                if (devModeMethod.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_duokan_dev_mode", devModeMethod) { chain ->
                        if (config.moduleEnabled && config.system.browser.enableDebugAndPreRelease) {
                            true
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }
    }

    companion object {
        private const val AW_SETTINGS_CLASS = "org.chromium.android_webview.AwSettings"

        private val CONTROLLER_PROMO_DIALOG_METHODS = listOf(
            "showHotListWidgetAddDialog",
            "showChildProtectDialog",
            "showShortcutDialog",
            "showCommonWidgetAddDialog",
            "showContinuationReadWidgetAddDialog",
            "showHotSearchWidgetAddDialog",
            "showAdMarkGuideDialog"
        )

        private val BLACKLIST_CHECK_TARGETS = listOf(
            "com.android.browser.util.BlackListUtil" to listOf("isHostInBlacklist"),
            "com.android.browser.util.OpenAppUtil" to listOf(
                "isInBlackList",
                "isInHostBlackList",
                "isInPackageNameBlackList"
            ),
            "com.android.browser.serviceImpl.OpenAppServiceImpl" to listOf("isInBlackList")
        )
    }
}
