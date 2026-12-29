package com.eggfine.hypergo.hook.rules.market

import android.os.Bundle
import android.view.View
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import org.json.JSONArray
import org.json.JSONObject

/**
 * Xiaomi App Store purification & customization for HyperOS 4 (`com.xiaomi.market`).
 *
 * Verified against real HyperOS 4.0.6.0 `com.xiaomi.market.apk`:
 * - `com.xiaomi.market.ui.splash.SplashManager`: `tryAdSplash`, `trySplashWhenApplicationForeground`
 * - `com.xiaomi.market.business_ui.main.MarketTabActivity`: `trySplash`, `preLoadSplashCover`,
 *   `tryShowRecommend`, `tryShowRecallReCommend`, `fetchSearchHotList`
 * - `com.xiaomi.market.ui.update.UpdatePushDialogManager`: `tryShowDialog`, `showDialog`, `notShowDialog`
 * - `com.xiaomi.market.ui.UpdateListRvAdapter`: `shouldAddAutoUpdateItem`, `generateRecommendGroupItems`,
 *   `generateVerticalRecommendItems`, `addRelatedRecommend`, `setRecommendData`
 * - `com.xiaomi.market.ui.UpdateListFragment`: `tryShowNightUpgradeDialogFromMinePage`, `showNightUpgradeDialog`,
 *   `reloadRecommendList`, `loadGridRecommend`, `tryInitGridRecommend`.
 *   `loadRecommendList` is NOT skipped: it is also what stops the update page's loading spinner (directly when the
 *   recommend is unsupported, otherwise through `onLoadFinished`). Skipping it left the page loading forever (#3).
 *   The recommend is turned off through `AdSwitch` instead, so the store takes its own "no recommend" path.
 * - `com.xiaomi.market.model.AdSwitch`: `isUpdateListRecommendSupported`, `isUpdateGridRecommendSupported`,
 *   `isUpdateAppRelatedRecommendSupported`, `isUpdateHistoryListRecommendSupported`,
 *   `isUpdateHistoryGridRecommendSupported`, `isDownloadRecommendSupported`
 * - `com.xiaomi.market.ui.DownloadListFragment`: `parseRecommendGroupResult`, `setRecommendGroup`
 * - `com.xiaomi.market.business_ui.main.mine.app_security.AppSecurityCheckUtils`: `isSupportGeneralGuard()Z`
 * - `com.xiaomi.market.business_ui.main.mine.app_security.MineAppSecurityView`: `checkShown()Z`, `checkSettingSwitch()Z`
 * - `com.xiaomi.market.business_ui.main.mine.NativeMinePagerFragment`: `initView`, `onViewCreated`, `onResume`, `bindAdFragmentView`
 * - `com.xiaomi.market.business_ui.main.mine.ad.MineAdRecommendFragment`: `onViewCreated`, `loadSuccess`, `hideModule`
 * - `com.xiaomi.market.common.component.mine_feedback.MineFeedbackBannerView`: `bindData`, `onBindData`, `showView`, `initViewByCache`
 * - `com.xiaomi.market.ui.PagerWebFragment`: `initPagerTabInfo`
 * - `com.xiaomi.market.common.analytics.onetrack.ExperimentManager` (+ `$Companion`):
 *   `getMineAdRecommendGroup()I`, `disableSearchSugDownloadRecommend()Z`
 * - `com.xiaomi.market.util.SettingsUtils`: `isSupportAppSecurityCheck()Z`
 * - `com.xiaomi.market.customize_icon.CustomizeIconDataEditor` (+ `$Companion`): `isSystemSupportCustomizeIcon()Z`
 * - `com.xiaomi.market.util.Client`: `isSupportBlur()Z`, `getDevice()String`, `getModel()String`
 * - `com.xiaomi.market.receiver.{MyPackageMonitor,PackageMonitor}`: silent background install/uninstall monitor
 * - `com.xiaomi.market.model.PageConfig`: `updateTabs(Z)V`, `getDefaultPageConfig(String)PageConfig`
 * - `com.xiaomi.market.ui.search_v2.SearchPageUtils`: `isUseSearchPageV2()Z`, `isUseSearchPageV3()Z`
 * - `com.xiaomi.market.business_ui.search.{NativeSearchSugFragment,NativeSearchGuideFragment,NativeSearchResultFragment}`
 */
class MarketHookStrategy : HookStrategy {
    override val id: String = "xiaomi_market_purify"
    override val targetPackage: String = "com.xiaomi.market"

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        // 1. Skip splash ads
        ReflectHelper.loadClassOrNull(classLoader, "com.xiaomi.market.ui.splash.SplashManager", module)?.let { cls ->
            for (name in listOf("tryAdSplash", "trySplashWhenApplicationForeground")) {
                ReflectHelper.findAllMethodsByNameOrR8(cls, name).forEachIndexed { idx, m ->
                    ReflectHelper.hookSafe(module, "${id}_splash_${name}_$idx", m) { chain ->
                        if (config.moduleEnabled && config.system.market.skipSplashAd) {
                            defaultBypassResult(m.returnType)
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }
        ReflectHelper.loadClassOrNull(classLoader, "com.xiaomi.market.business_ui.main.MarketTabActivity", module)?.let { cls ->
            for (name in listOf("trySplash", "preLoadSplashCover")) {
                ReflectHelper.findAllMethodsByNameOrR8(cls, name).forEachIndexed { idx, m ->
                    ReflectHelper.hookSafe(module, "${id}_tab_${name}_$idx", m) { chain ->
                        if (config.moduleEnabled && config.system.market.skipSplashAd) {
                            defaultBypassResult(m.returnType)
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }

            // Home recommend popups & hot search word list fetch
            for (name in listOf("tryShowRecommend", "tryShowRecallReCommend", "fetchSearchHotList")) {
                ReflectHelper.findAllMethodsByNameOrR8(cls, name).forEachIndexed { idx, m ->
                    ReflectHelper.hookSafe(module, "${id}_home_rec_${name}_$idx", m) { chain ->
                        if (config.moduleEnabled && config.system.market.blockPageAndSearchAds) {
                            defaultBypassResult(m.returnType)
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        // 2. Block update push dialog, night upgrade prompt & auto-update card
        ReflectHelper.loadClassOrNull(classLoader, "com.xiaomi.market.ui.update.UpdatePushDialogManager")?.let { cls ->
            for (name in listOf("tryShowDialog", "showDialog")) {
                ReflectHelper.findAllMethodsByNameOrR8(cls, name).forEachIndexed { idx, m ->
                    ReflectHelper.hookSafe(module, "${id}_upd_dlg_${name}_$idx", m) { chain ->
                        if (config.moduleEnabled && config.system.market.blockUpdateDialog) null else chain.proceed()
                    }?.let { handles.add(it) }
                }
            }
            ReflectHelper.findMethodByNameOrR8(cls, "notShowDialog", 0)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_upd_dlg_not_show", m) { chain ->
                    if (config.moduleEnabled && config.system.market.blockUpdateDialog) true else chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        ReflectHelper.loadClassOrNull(classLoader, "com.xiaomi.market.ui.UpdateListRvAdapter")?.let { cls ->
            ReflectHelper.findMethodByNameOrR8(cls, "shouldAddAutoUpdateItem", 0)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_auto_upd_item", m) { chain ->
                    if (config.moduleEnabled && config.system.market.blockUpdateDialog) false else chain.proceed()
                }?.let { handles.add(it) }
            }
            for (name in listOf(
                "generateRecommendGroupItems",
                "generateVerticalRecommendItems",
                "addRelatedRecommend",
                "setRecommendData"
            )) {
                ReflectHelper.findAllMethodsByNameOrR8(cls, name).forEachIndexed { idx, m ->
                    ReflectHelper.hookSafe(module, "${id}_upd_rv_rec_${name}_$idx", m) { chain ->
                        if (config.moduleEnabled && config.system.market.blockPageAndSearchAds) null else chain.proceed()
                    }?.let { handles.add(it) }
                }
            }
        }

        ReflectHelper.loadClassOrNull(classLoader, "com.xiaomi.market.ui.UpdateListFragment")?.let { cls ->
            ReflectHelper.findMethodByNameOrR8(cls, "tryShowNightUpgradeDialogFromMinePage", 0)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_night_upd_mine", m) { chain ->
                    if (config.moduleEnabled && config.system.market.blockUpdateDialog) false else chain.proceed()
                }?.let { handles.add(it) }
            }
            ReflectHelper.findAllMethodsByNameOrR8(cls, "showNightUpgradeDialog").forEachIndexed { idx, m ->
                ReflectHelper.hookSafe(module, "${id}_night_upd_dlg_$idx", m) { chain ->
                    if (config.moduleEnabled && config.system.market.blockUpdateDialog) null else chain.proceed()
                }?.let { handles.add(it) }
            }
            // loadRecommendData / loadRecommendList must run: they stop the loading spinner (see class doc).
            for (name in listOf(
                "reloadRecommendList",
                "loadGridRecommend",
                "tryInitGridRecommend"
            )) {
                ReflectHelper.findAllMethodsByNameOrR8(cls, name).forEachIndexed { idx, m ->
                    ReflectHelper.hookSafe(module, "${id}_upd_frag_rec_${name}_$idx", m) { chain ->
                        if (config.moduleEnabled && config.system.market.blockPageAndSearchAds) null else chain.proceed()
                    }?.let { handles.add(it) }
                }
            }
        }

        // Turn the update / download page recommends off at their switch, so the store skips them itself.
        ReflectHelper.loadClassOrNull(classLoader, "com.xiaomi.market.model.AdSwitch")?.let { cls ->
            for (name in listOf(
                "isUpdateListRecommendSupported",
                "isUpdateGridRecommendSupported",
                "isUpdateAppRelatedRecommendSupported",
                "isUpdateHistoryListRecommendSupported",
                "isUpdateHistoryGridRecommendSupported",
                "isDownloadRecommendSupported"
            )) {
                ReflectHelper.findMethodByNameOrR8(cls, name, 0)
                    ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
                    ?.let { m ->
                        ReflectHelper.hookSafe(module, "${id}_ad_switch_$name", m) { chain ->
                            if (config.moduleEnabled && config.system.market.blockPageAndSearchAds) false else chain.proceed()
                        }?.let { handles.add(it) }
                    }
            }
        }

        ReflectHelper.loadClassOrNull(classLoader, "com.xiaomi.market.ui.DownloadListFragment")?.let { cls ->
            for (name in listOf("parseRecommendGroupResult", "setRecommendGroup")) {
                ReflectHelper.findAllMethodsByNameOrR8(cls, name).forEachIndexed { idx, m ->
                    ReflectHelper.hookSafe(module, "${id}_dl_frag_rec_${name}_$idx", m) { chain ->
                        if (config.moduleEnabled && config.system.market.blockPageAndSearchAds) null else chain.proceed()
                    }?.let { handles.add(it) }
                }
            }
        }

        installBrowserDownloadAds(module, classLoader, config, handles)

        // 3. Hide App Security Check in Mine tab & Settings (eliminating empty % / ! skeleton card)
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.market.business_ui.main.mine.app_security.AppSecurityCheckUtils"
        )?.let { cls ->
            ReflectHelper.findMethodByNameOrR8(cls, "isSupportGeneralGuard", 0)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_app_sec_general_guard", m) { chain ->
                    if (config.moduleEnabled && config.system.market.hideAppSecurityCheck) false else chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.market.business_ui.main.mine.app_security.MineAppSecurityView"
        )?.let { cls ->
            ReflectHelper.findMethodByNameOrR8(cls, "checkShown", 0)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_app_sec_checkShown", m) { chain ->
                    if (config.moduleEnabled && config.system.market.hideAppSecurityCheck) {
                        (chain.thisObject as? View)?.visibility = View.GONE
                        false
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
            ReflectHelper.findMethodByNameOrR8(cls, "checkSettingSwitch", 0)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_app_sec_checkSettingSwitch", m) { chain ->
                    if (config.moduleEnabled && config.system.market.hideAppSecurityCheck) false else chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        ReflectHelper.loadClassOrNull(classLoader, "com.xiaomi.market.util.SettingsUtils")?.let { cls ->
            ReflectHelper.findMethodByNameOrR8(cls, "isSupportAppSecurityCheck", 0)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_settings_app_sec", m) { chain ->
                    if (config.moduleEnabled && config.system.market.hideAppSecurityCheck) false else chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 4. Disable promotional customized icons
        for (clsName in listOf(
            "com.xiaomi.market.customize_icon.CustomizeIconDataEditor",
            "com.xiaomi.market.customize_icon.CustomizeIconDataEditor\$Companion"
        )) {
            ReflectHelper.loadClassOrNull(classLoader, clsName)?.let { cls ->
                ReflectHelper.findMethodByNameOrR8(cls, "isSystemSupportCustomizeIcon", 0)?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_custom_icon_${cls.simpleName}", m) { chain ->
                        if (config.moduleEnabled && config.system.market.disableCustomizeIcon) false else chain.proceed()
                    }?.let { handles.add(it) }
                }
            }
        }

        // 5. Force bottom navigation bar blur & optional device/model spoofing
        ReflectHelper.loadClassOrNull(classLoader, "com.xiaomi.market.util.Client", module)?.let { cls ->
            ReflectHelper.findMethodByNameOrR8(cls, "isSupportBlur", 0)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_blur", m) { chain ->
                    if (config.moduleEnabled && config.system.market.forceBottomBarBlur) true else chain.proceed()
                }?.let { handles.add(it) }
            }
            ReflectHelper.findMethodExactOrR8(cls, "getDevice")?.takeIf { it.returnType == String::class.java }?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_spoof_client_device", m) { chain ->
                    if (!config.moduleEnabled) return@hookSafe chain.proceed()
                    val (devPart, _) = parseMarketDeviceSpoof(config.system.market.spoofMarketDevice)
                    if (!devPart.isNullOrBlank()) devPart else chain.proceed()
                }?.let { handles.add(it) }
            }
            ReflectHelper.findMethodExactOrR8(cls, "getModel")?.takeIf { it.returnType == String::class.java }?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_spoof_client_model", m) { chain ->
                    if (!config.moduleEnabled) return@hookSafe chain.proceed()
                    val (_, modelPart) = parseMarketDeviceSpoof(config.system.market.spoofMarketDevice)
                    if (!modelPart.isNullOrBlank()) modelPart else chain.proceed()
                }?.let { handles.add(it) }
            }
        }
        // The whole app reads properties through these.
        config.whenSystemNeeds({ it.market.spoofMarketDevice.isNotBlank() }) {
            for (propClsName in listOf("android.os.SystemProperties", "miuix.core.util.SystemProperties")) ReflectHelper.loadClassOrNull(classLoader, propClsName)?.let { spCls ->
                ReflectHelper.findAllMethodsByNameOrR8(spCls, "get")
                    .filter { it.parameterCount in 1..2 && it.parameterTypes[0] == String::class.java }
                    .forEachIndexed { idx, m ->
                        ReflectHelper.hookSafe(
                            module,
                            "${id}_sysprop_${spCls.name.replace('.', '_')}_${m.parameterCount}_$idx",
                            m
                        ) { chain ->
                            if (!config.moduleEnabled) return@hookSafe chain.proceed()
                            val rawSpoof = config.system.market.spoofMarketDevice
                            if (rawSpoof.isBlank()) return@hookSafe chain.proceed()
                            val (devPart, modelPart) = parseMarketDeviceSpoof(rawSpoof)
                            when (chain.getArg(0) as? String) {
                                "ro.product.device", "ro.product.system.device", "ro.product.vendor.device" ->
                                    if (!devPart.isNullOrBlank()) devPart else chain.proceed()
                                "ro.product.model", "ro.product.system.model", "ro.product.marketname" ->
                                    if (!modelPart.isNullOrBlank()) modelPart else chain.proceed()
                                else -> chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
            }
        }

        // 6. Hide selected bottom tabs cleanly in PageConfig (after ShortPlay/Agent/Normal layout resolution)
        ReflectHelper.loadClassOrNull(classLoader, "com.xiaomi.market.model.PageConfig", module)?.let { pageConfigCls ->
            ReflectHelper.findMethodExactOrR8(pageConfigCls, "updateTabs", Boolean::class.javaPrimitiveType!!)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_page_cfg_update_tabs", m) { chain ->
                    val res = chain.proceed()
                    val hidden = config.system.market.hiddenTabs
                    if (config.moduleEnabled && hidden.isNotEmpty()) {
                        applyPageConfigTabFilter(pageConfigCls, chain.thisObject, hidden)
                    }
                    res
                }?.let { handles.add(it) }
            }
            ReflectHelper.findMethodExactOrR8(pageConfigCls, "getDefaultPageConfig", String::class.java)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_page_cfg_default_tabs", m) { chain ->
                    val pageConfig = chain.proceed()
                    val hidden = config.system.market.hiddenTabs
                    if (config.moduleEnabled && hidden.isNotEmpty() && pageConfig != null) {
                        applyPageConfigTabFilter(pageConfigCls, pageConfig, hidden)
                    }
                    pageConfig
                }?.let { handles.add(it) }
            }
        }

        // 7. Mine-page & Search/Feed ad purification
        for (clsName in listOf(
            "com.xiaomi.market.common.analytics.onetrack.ExperimentManager",
            "com.xiaomi.market.common.analytics.onetrack.ExperimentManager\$Companion"
        )) {
            ReflectHelper.loadClassOrNull(classLoader, clsName)?.let { cls ->
                ReflectHelper.findMethodByNameOrR8(cls, "getMineAdRecommendGroup", 0)?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_exp_mine_ad_${cls.simpleName}", m) { chain ->
                        if (config.moduleEnabled && config.system.market.blockPageAndSearchAds) 0 else chain.proceed()
                    }?.let { handles.add(it) }
                }
                ReflectHelper.findMethodByNameOrR8(cls, "disableSearchSugDownloadRecommend", 0)?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_exp_sug_rec_${cls.simpleName}", m) { chain ->
                        if (config.moduleEnabled && config.system.market.blockPageAndSearchAds) true else chain.proceed()
                    }?.let { handles.add(it) }
                }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.market.business_ui.main.mine.NativeMinePagerFragment",
            module
        )?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "bindAdFragmentView", Int::class.javaPrimitiveType!!)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_mine_bind_ad_frag", m) { chain ->
                    if (config.moduleEnabled && config.system.market.blockPageAndSearchAds) {
                        ReflectHelper.invokeMethod(chain.thisObject, "onAdModuleHidden")
                        null
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
            for (lifecycleName in listOf("initView", "onResume")) {
                ReflectHelper.findMethodByNameOrR8(cls, lifecycleName, 0)?.let { m ->
                    ReflectHelper.hookAfter(module, "${id}_mine_${lifecycleName}", m) { chain, _ ->
                        if (!config.moduleEnabled) return@hookAfter
                        val frag = chain.thisObject ?: return@hookAfter
                        if (config.system.market.hideAppSecurityCheck) {
                            ReflectHelper.getFieldValue<View>(frag, "mineSecurityView")?.visibility = View.GONE
                        }
                        if (config.system.market.blockPageAndSearchAds) {
                            ReflectHelper.getFieldValue<View>(frag, "mineFeedbackBannerLayout")?.visibility = View.GONE
                        }
                    }?.let { handles.add(it) }
                }
            }
            ReflectHelper.findMethodExactOrR8(cls, "onViewCreated", View::class.java, Bundle::class.java)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_mine_view_created", m) { chain, _ ->
                    if (!config.moduleEnabled) return@hookAfter
                    val frag = chain.thisObject ?: return@hookAfter
                    if (config.system.market.hideAppSecurityCheck) {
                        ReflectHelper.getFieldValue<View>(frag, "mineSecurityView")?.visibility = View.GONE
                    }
                    if (config.system.market.blockPageAndSearchAds) {
                        ReflectHelper.getFieldValue<View>(frag, "mineFeedbackBannerLayout")?.visibility = View.GONE
                        ReflectHelper.getFieldValue<View>(frag, "basePagerTabContainer")?.visibility = View.GONE
                        ReflectHelper.getFieldValue<View>(frag, "pager")?.visibility = View.GONE
                    }
                }?.let { handles.add(it) }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.market.business_ui.main.mine.ad.MineAdRecommendFragment"
        )?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "onViewCreated", View::class.java, Bundle::class.java)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_mine_ad_frag_view", m) { chain, _ ->
                    if (config.moduleEnabled && config.system.market.blockPageAndSearchAds) {
                        (chain.getArg(0) as? View)?.visibility = View.GONE
                        ReflectHelper.invokeMethod(chain.thisObject, "hideModule")
                    }
                }?.let { handles.add(it) }
            }
            ReflectHelper.findAllMethodsByNameOrR8(cls, "loadSuccess").forEachIndexed { idx, m ->
                ReflectHelper.hookSafe(module, "${id}_mine_ad_frag_load_$idx", m) { chain ->
                    if (config.moduleEnabled && config.system.market.blockPageAndSearchAds) {
                        ReflectHelper.invokeMethod(chain.thisObject, "hideModule")
                        null
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        ReflectHelper.loadClassOrNull(classLoader, "com.xiaomi.market.ui.PagerWebFragment")?.let { cls ->
            ReflectHelper.findMethodByNameOrR8(cls, "initPagerTabInfo", 1)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_mine_pager_tabs", m) { chain ->
                    if (config.moduleEnabled &&
                        config.system.market.blockPageAndSearchAds &&
                        chain.thisObject?.javaClass?.name?.contains("MinePager") == true
                    ) {
                        null
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.market.common.component.mine_feedback.MineFeedbackBannerView"
        )?.let { cls ->
            for (name in listOf("bindData", "onBindData", "showView", "initViewByCache")) {
                ReflectHelper.findAllMethodsByNameOrR8(cls, name).forEachIndexed { idx, m ->
                    ReflectHelper.hookSafe(module, "${id}_mine_banner_${name}_$idx", m) { chain ->
                        if (config.moduleEnabled && config.system.market.blockPageAndSearchAds) {
                            (chain.thisObject as? View)?.visibility = View.GONE
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        // Search V2/V3 switch, suggest adFlag, guide history-only & result ad component filtering
        ReflectHelper.loadClassOrNull(classLoader, "com.xiaomi.market.ui.search_v2.SearchPageUtils")?.let { cls ->
            for (name in listOf("isUseSearchPageV2", "isUseSearchPageV3")) {
                ReflectHelper.findMethodByNameOrR8(cls, name, 0)?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_search_$name", m) { chain ->
                        if (config.moduleEnabled && config.system.market.blockPageAndSearchAds) false else chain.proceed()
                    }?.let { handles.add(it) }
                }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.market.business_ui.search.NativeSearchSugFragment"
        )?.let { cls ->
            ReflectHelper.findMethodByNameOrR8(cls, "getRequestParams", 0)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_search_sug_params", m) { chain ->
                    val res = chain.proceed()
                    if (config.moduleEnabled && config.system.market.blockPageAndSearchAds && res is MutableMap<*, *>) {
                        @Suppress("UNCHECKED_CAST")
                        runCatching { (res as MutableMap<String, Any?>)["adFlag"] = 0 }
                    }
                    res
                }?.let { handles.add(it) }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.market.business_ui.search.NativeSearchGuideFragment"
        )?.let { cls ->
            ReflectHelper.findMethodByNameOrR8(cls, "isLoadMoreEndGone", 0)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_guide_end", m) { chain ->
                    if (config.moduleEnabled && config.system.market.blockPageAndSearchAds) true else chain.proceed()
                }?.let { handles.add(it) }
            }
            // Since 4.133 this page leaves it to what it extends, which others extend, too.
            ReflectHelper.findMethodExactOrR8(
                cls,
                "parseResponseData",
                JSONObject::class.java,
                Boolean::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_guide_resp", m) { chain ->
                    if (!cls.isInstance(chain.thisObject) || !config.moduleEnabled || !config.system.market.blockPageAndSearchAds) {
                        return@hookSafe chain.proceed()
                    }
                    scrubAdKeys(chain.getArg(0) as? JSONObject)
                    val parsed = chain.proceed()
                    if (parsed is List<*>) {
                        ArrayList(parsed.filter { item ->
                            item != null && item.javaClass.name.endsWith("SearchHistoryComponent")
                        })
                    } else {
                        parsed
                    }
                }?.let { handles.add(it) }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.market.business_ui.search.NativeSearchResultFragment"
        )?.let { cls ->
            ReflectHelper.findAllMethodsByNameOrR8(cls, "parseResponseData").forEachIndexed { idx, m ->
                ReflectHelper.hookSafe(module, "${id}_result_resp_${m.parameterCount}_$idx", m) { chain ->
                    if (!config.moduleEnabled || !config.system.market.blockPageAndSearchAds) {
                        return@hookSafe chain.proceed()
                    }
                    scrubAdKeys(chain.getArg(0) as? JSONObject)
                    val parsed = chain.proceed()
                    if (parsed is List<*>) {
                        ArrayList(parsed.filter { item -> shouldKeepSearchResultComponent(item) })
                    } else {
                        parsed
                    }
                }?.let { handles.add(it) }
            }
        }

        // 8. Block silent background app install/uninstall monitoring & reporting
        ReflectHelper.loadClassOrNull(classLoader, "com.xiaomi.market.receiver.MyPackageMonitor")?.let { cls ->
            for (name in listOf(
                "init",
                "onPackageAdded",
                "onPackageRemoved",
                "onPackageUpdateFinished",
                "onPackageChanged",
                "onPackageModified"
            )) {
                ReflectHelper.findAllMethodsByNameOrR8(cls, name).forEachIndexed { idx, m ->
                    ReflectHelper.hookSafe(module, "${id}_bg_pkg_mon_${name}_$idx", m) { chain ->
                        if (config.moduleEnabled && config.system.market.blockBgAppMonitor) {
                            defaultBypassResult(m.returnType)
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }
        ReflectHelper.loadClassOrNull(classLoader, "com.xiaomi.market.receiver.PackageMonitor")?.let { cls ->
            for (name in listOf("onReceive", "onReceiveSync")) {
                ReflectHelper.findAllMethodsByNameOrR8(cls, name).forEachIndexed { idx, m ->
                    ReflectHelper.hookSafe(module, "${id}_bg_pkg_rcv_${name}_$idx", m) { chain ->
                        if (config.moduleEnabled && config.system.market.blockBgAppMonitor) {
                            defaultBypassResult(m.returnType)
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        return handles
    }

    /** Browser hand-offs use the mini download sheet, separate from DownloadListFragment. */
    private fun installBrowserDownloadAds(
        module: XposedModule, loader: ClassLoader, config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        fun active() = config.moduleEnabled && config.system.market.blockPageAndSearchAds
        val bool = Boolean::class.javaPrimitiveType!!
        val detail = ReflectHelper.loadClassOrNull(
            loader, "com.xiaomi.market.common.network.retrofit.response.bean.AppDetailV3"
        )
        // Use the store's own no-ad path. Download callbacks and loading-state cleanup still run.
        for (method in detail?.declaredMethods.orEmpty()) {
            val value = browserAdFlag(method) ?: continue
            ReflectHelper.hookSafe(module, "${id}_browser_${method.name}", method) { chain ->
                if (active()) value else chain.proceed()
            }?.let(handles::add)
        }
        val root = "com.xiaomi.market.business_ui.directmail"
        val source = ReflectHelper.loadClassOrNull(loader, "$root.BottomMiniSourceFileFragment")
        val banner = ReflectHelper.loadClassOrNull(loader, "$root.BottomMiniWithBannerAdsFragment")
        val sheets = listOfNotNull(source, banner)
        // The feed gate may be inherited by other pages. Hook its declaration once, scoped to the sheets.
        sheets.mapNotNull { ReflectHelper.findMethodExactOrR8(it, "isFeedGateOpen") }
            .filter { it.returnType == bool }.distinct().forEachIndexed { index, gate ->
                ReflectHelper.hookSafe(module, "${id}_browser_feed_$index", gate) { chain ->
                    if (active() && sheets.any { it.isInstance(chain.thisObject) }) false else chain.proceed()
                }?.let(handles::add)
            }
        source?.let { ReflectHelper.findMethodExactOrR8(it, "needShowAdList") }
            ?.takeIf { it.returnType == bool }?.let { gate ->
                ReflectHelper.hookSafe(module, "${id}_browser_source_list", gate) { chain ->
                    if (active()) false else chain.proceed()
                }?.let(handles::add)
            }
        banner?.let { ReflectHelper.findMethodExactOrR8(it, "showAdAppsView", bool, bool) }
            ?.takeIf { it.returnType == Void.TYPE }?.let { show ->
                ReflectHelper.hookSafe(module, "${id}_browser_recommendations", show) { chain ->
                    if (active() && chain.getArg(0) == true) chain.proceed(arrayOf(false, chain.getArg(1)))
                    else chain.proceed()
                }?.let(handles::add)
            }
    }

    /**
     * Parses `spoofMarketDevice` into `(deviceCodename, modelName)`:
     * - `"device|model"` or `"device:model"` or `"device/model"` -> explicit `(device, model)`.
     * - Marketing/model string containing spaces (e.g. `"Xiaomi 17 Pro"`) -> `(null, model)`.
     * - Single token without spaces (e.g. `"pandora"`, `"xuanyuan"`, `"25098PN5AC"`) -> `(token, token)`.
     */
    private fun parseMarketDeviceSpoof(raw: String): Pair<String?, String?> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null to null
        val sepIdx = trimmed.indexOfFirst { it == '|' || it == ':' || it == '/' }
        if (sepIdx >= 0) {
            val left = trimmed.substring(0, sepIdx).trim().takeIf { it.isNotEmpty() }
            val right = trimmed.substring(sepIdx + 1).trim().takeIf { it.isNotEmpty() }
            return left to right
        }
        return if (trimmed.contains(' ')) {
            null to trimmed
        } else {
            trimmed to trimmed
        }
    }

    private fun defaultBypassResult(returnType: Class<*>): Any? = when (returnType) {
        Boolean::class.javaPrimitiveType, Boolean::class.javaObjectType -> false
        Int::class.javaPrimitiveType, Int::class.javaObjectType -> 0
        else -> null
    }

    private fun applyPageConfigTabFilter(pageConfigCls: Class<*>, pageConfig: Any?, hiddenKeys: Set<String>) {
        if (pageConfig == null || hiddenKeys.isEmpty()) return
        val rawTabs = ReflectHelper.getFieldValue<List<*>>(pageConfig, "tabs")
        if (!rawTabs.isNullOrEmpty()) {
            val curDefaultIdx = ReflectHelper.getStaticFieldValue<Int>(pageConfigCls, "defaultSelectedBottomTabIndex") ?: 0
            val curSelectedTag = rawTabs.getOrNull(curDefaultIdx)?.let { ReflectHelper.getFieldValue<String>(it, "tag") }

            val filtered = rawTabs.filter { !shouldHideMarketTab(it, hiddenKeys) }
                .let { if (it.isEmpty()) listOf(rawTabs.first()) else it }
            ReflectHelper.setFieldValue(pageConfig, "tabs", ArrayList(filtered))

            val nextIdx = if (!curSelectedTag.isNullOrBlank()) {
                val mapped = filtered.indexOfFirst { ReflectHelper.getFieldValue<String>(it, "tag") == curSelectedTag }
                if (mapped >= 0) mapped else 0
            } else {
                curDefaultIdx.coerceIn(0, filtered.size - 1)
            }
            ReflectHelper.setStaticFieldValue(pageConfigCls, "defaultSelectedBottomTabIndex", nextIdx)
        }

        val rawBackup = ReflectHelper.getFieldValue<List<*>>(pageConfig, "backupTabs")
        if (!rawBackup.isNullOrEmpty()) {
            val filteredBackup = rawBackup.filter { !shouldHideMarketTab(it, hiddenKeys) }
                .let { if (it.isEmpty()) listOf(rawBackup.first()) else it }
            ReflectHelper.setFieldValue(pageConfig, "backupTabs", ArrayList(filteredBackup))
        }
    }

    private fun shouldHideMarketTab(tabItem: Any?, hiddenKeys: Set<String>): Boolean {
        if (tabItem == null || hiddenKeys.isEmpty()) return false
        val tag = ReflectHelper.getFieldValue<String>(tabItem, "tag")?.lowercase()?.trim().orEmpty()
        if (tag == "native_market_home" || tag == "index") return false

        val titleSet = mutableSetOf<String>()
        ReflectHelper.getFieldValue<Map<*, *>>(tabItem, "titles")?.values?.forEach { v ->
            val s = v?.toString()?.lowercase()?.trim()
            if (!s.isNullOrEmpty()) titleSet.add(s)
        }
        (ReflectHelper.invokeMethod(tabItem, "getTitle") as? String)?.lowercase()?.trim()?.let {
            if (it.isNotEmpty()) titleSet.add(it)
        }

        for (rawKey in hiddenKeys) {
            when (rawKey.lowercase().trim()) {
                "shortplay" -> if (
                    tag == "native_market_shortplay" ||
                    tag == "native_market_video" ||
                    tag.contains("shortplay") ||
                    tag.contains("short_play") ||
                    titleSet.any { it.contains("短剧") }
                ) return true

                "game" -> if (
                    tag == "native_market_game" ||
                    tag == "native_market_quick_game" ||
                    tag == "game" ||
                    tag.contains("game") ||
                    titleSet.any { it.contains("游戏") }
                ) return true

                "rank" -> if (
                    tag == "native_market_rank" ||
                    tag == "rank" ||
                    tag.contains("rank") ||
                    titleSet.any { it.contains("榜单") || it.contains("排行") }
                ) return true

                "agent" -> if (
                    tag == "native_market_agent" ||
                    tag == "agent" ||
                    tag.contains("agent") ||
                    titleSet.any { it.contains("智能体") || it == "ai" }
                ) return true

                "welfare" -> if (
                    tag == "incentive_membership" ||
                    tag == "native_market_home_incentive" ||
                    tag.contains("welfare") ||
                    tag.contains("incentive") ||
                    tag.contains("benefit") ||
                    titleSet.any { it.contains("福利") || it.contains("会员") }
                ) return true

                "discover" -> if (
                    tag == "native_app_assemble" ||
                    tag == "planet" ||
                    tag == "category" ||
                    tag == "discover" ||
                    tag.contains("assemble") ||
                    tag.contains("planet") ||
                    tag.contains("category") ||
                    titleSet.any { it.contains("发现") || it.contains("应用号") || it.contains("分类") }
                ) return true

                "mine" -> if (
                    tag == "native_market_mine" ||
                    tag == "mine" ||
                    titleSet.any { it == "我的" }
                ) return true

                else -> {
                    val needle = rawKey.lowercase().trim()
                    if (needle.isNotEmpty() && tag.contains(needle)) return true
                }
            }
        }
        return false
    }

    private fun shouldKeepSearchResultComponent(item: Any?): Boolean {
        if (item == null) return false
        val simpleName = item.javaClass.simpleName
        if (simpleName.contains("TopAd") ||
            simpleName.contains("FillAd") ||
            simpleName.contains("Banner") ||
            simpleName.contains("Recommend")
        ) {
            return false
        }
        val isAdFlag = ReflectHelper.getFieldValue<Boolean>(item, "isAd") == true ||
            ReflectHelper.getFieldValue<Boolean>(item, "ads") == true
        if (isAdFlag) return false
        val adInfo = ReflectHelper.getFieldValue<Any>(item, "adInfo")
        if (adInfo != null) return false
        return true
    }

    private fun scrubAdKeys(json: JSONObject?) {
        if (json == null) return
        val adKeyHints = listOf(
            "adInfo",
            "ads",
            "adList",
            "recommendApps",
            "bannerList",
            "hotWords",
            "promote",
            "topAd"
        )
        for (key in adKeyHints) {
            if (json.has(key)) {
                runCatching { json.remove(key) }
            }
        }
        val list = json.optJSONArray("listApp") ?: json.optJSONArray("list") ?: return
        val cleaned = JSONArray()
        for (i in 0 until list.length()) {
            val item = list.optJSONObject(i) ?: continue
            val isAd = item.optBoolean("ads", false) ||
                item.optInt("ad", 0) == 1 ||
                item.optString("adType").isNotBlank() ||
                item.optString("type").contains("ad", ignoreCase = true)
            if (!isAd) cleaned.put(item)
        }
        if (json.has("listApp")) json.put("listApp", cleaned)
        if (json.has("list")) json.put("list", cleaned)
    }
}

internal fun browserAdFlag(method: java.lang.reflect.Method): Boolean? {
    if (method.parameterCount != 0 || method.returnType != Boolean::class.javaPrimitiveType) return null
    return when (method.name) {
        "isBrowserMarketAdOff", "isBrowserSourceFileAdOff" -> true
        "isSourceFileShowAdStyle", "needShowAdsWithSourceFile" -> false
        else -> null
    }
}
