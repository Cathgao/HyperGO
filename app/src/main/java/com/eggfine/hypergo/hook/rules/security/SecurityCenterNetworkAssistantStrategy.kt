package com.eggfine.hypergo.hook.rules.security

import android.view.View
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Field

/**
 * Security Center Network Assistant (`com.miui.networkassistant`) enhancements merged from HyperFlow5G:
 * 1. `networkAssistantBypassOffline`:
 *    Forces `com.miui.networkassistant.ui.bean.OffLineData$BaseData` to report online mode
 *    (constructor post-hook clears `isOffline`, plus `isOffline()` and `component2()` return `false`).
 * 2. `networkAssistantBlockAds`:
 *    Skips promo HTTP requests in `RecommendDataPresenter` / `OverseaAdPresenter`, blocks
 *    `PromotionPopupDialog.show*`, suppresses traffic purchase & promo card updates, and hides
 *    XML-inflated banner views in `NetworkAssistantActivity`.
 */
class SecurityCenterNetworkAssistantStrategy : HookStrategy {
    override val id: String = "security_center_network_assistant"
    override val targetPackage: String = "com.miui.securitycenter"
    // TrafficManageService and NetworkAssistantProvider live in the dot-separated remote process.
    override fun matchesProcess(processName: String?): Boolean =
        processName == null || processName == targetPackage || processName == "$targetPackage.remote"

    override fun isEnabled(config: HookConfigStore): Boolean {
        val sec = config.system.security
        return config.moduleEnabled && (sec.networkAssistantBypassOffline || sec.networkAssistantBlockAds)
    }

    private fun isOfflineBypassActive(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.security.networkAssistantBypassOffline

    private fun isAdBlockActive(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.security.networkAssistantBlockAds

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        val sec = config.system.security

        if (sec.networkAssistantBypassOffline) {
            installOfflineBypassHooks(module, classLoader, config, handles)
        }
        if (sec.networkAssistantBlockAds && HookLogger.process == targetPackage) {
            installAdBlockHooks(module, classLoader, config, handles)
        }

        return handles
    }

    private fun installOfflineBypassHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val baseDataCls = ReflectHelper.loadClassOrNull(
            classLoader,
            CLS_OFFLINE_BASE_DATA,
            module
        ) ?: return

        val isOfflineField = ReflectHelper.findFieldOrNull(baseDataCls, "isOffline")
        if (isOfflineField != null && isOfflineField.type == Boolean::class.javaPrimitiveType) {
            ReflectHelper.findConstructors(baseDataCls).forEachIndexed { idx, ctor ->
                ReflectHelper.hookAfter(module, "${id}_offline_ctor_$idx", ctor) { chain, _ ->
                    if (isOfflineBypassActive(config)) {
                        val self = chain.thisObject ?: return@hookAfter
                        runCatching { isOfflineField.setBoolean(self, false) }
                    }
                }?.let(handles::add)
            }
        }

        ReflectHelper.findMethodExactOrR8(baseDataCls, "isOffline")?.let { m ->
            if (m.returnType == Boolean::class.javaPrimitiveType) {
                ReflectHelper.hookSafe(module, "${id}_offline_is_offline", m) { chain ->
                    if (isOfflineBypassActive(config)) false else chain.proceed()
                }?.let(handles::add)
            }
        }

        ReflectHelper.findMethodExactOrR8(baseDataCls, "component2")?.let { m ->
            if (m.returnType == Boolean::class.javaPrimitiveType) {
                ReflectHelper.hookSafe(module, "${id}_offline_component2", m) { chain ->
                    if (isOfflineBypassActive(config)) false else chain.proceed()
                }?.let(handles::add)
            }
        }
    }

    private fun installAdBlockHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. Skip promo HTTP requests at presenter layer
        ReflectHelper.loadClassOrNull(classLoader, CLS_REC_PRESENTER)?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "fetchRecommend")?.takeIf { it.returnType == Void.TYPE }?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_fetch_recommend", m) { chain ->
                    if (isAdBlockActive(config)) null else chain.proceed()
                }?.let(handles::add)
            }
        }

        ReflectHelper.loadClassOrNull(classLoader, CLS_OVERSEA_PRESENTER)?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "queryOverseasAds")?.takeIf { it.returnType == Void.TYPE }?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_query_overseas_ads", m) { chain ->
                    if (isAdBlockActive(config)) null else chain.proceed()
                }?.let(handles::add)
            }
        }

        // 2. Block promo popup dialog
        ReflectHelper.loadClassOrNull(classLoader, CLS_PROMO_DIALOG)?.let { cls ->
            cls.declaredMethods.filter { it.name == "show" && it.returnType == Void.TYPE }.forEachIndexed { idx, m ->
                ReflectHelper.hookSafe(module, "${id}_promo_dialog_show_$idx", m) { chain ->
                    if (isAdBlockActive(config)) null else chain.proceed()
                }?.let(handles::add)
            }
        }

        // 3. Block promo cards, banners, and recharge buttons in NetworkAssistantActivity
        val activityCls = ReflectHelper.loadClassOrNull(classLoader, CLS_NA_ACTIVITY, module) ?: return
        val viewFields = HIDDEN_VIEW_FIELDS.mapNotNull { ReflectHelper.findFieldOrNull(activityCls, it) }

        ReflectHelper.findMethodExactOrR8(activityCls, "shouldShowTrafficPurchase")?.let { m ->
            if (m.returnType == Boolean::class.javaPrimitiveType) {
                ReflectHelper.hookSafe(module, "${id}_should_show_purchase", m) { chain ->
                    if (isAdBlockActive(config)) false else chain.proceed()
                }?.let(handles::add)
            }
        }

        ReflectHelper.findMethodExactOrR8(activityCls, "tryFetchPromotionPopupOnEntry")?.takeIf { it.returnType == Void.TYPE }?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_try_fetch_popup", m) { chain ->
                if (isAdBlockActive(config)) null else chain.proceed()
            }?.let(handles::add)
        }

        activityCls.declaredMethods
            .filter { isPromotionUpdate(it.name, it.returnType) }
            .forEachIndexed { idx, m ->
                ReflectHelper.hookSafe(module, "${id}_na_${m.name}_$idx", m) { chain ->
                    if (isAdBlockActive(config)) {
                        hideBannerViews(chain.thisObject, viewFields)
                        null
                    } else {
                        chain.proceed()
                    }
                }?.let(handles::add)
            }

        ReflectHelper.findMethodByNameOrR8(activityCls, "onResume", 0)?.let { m ->
            ReflectHelper.hookAfter(module, "${id}_na_on_resume", m) { chain, _ ->
                if (isAdBlockActive(config)) {
                    hideBannerViews(chain.thisObject, viewFields)
                }
            }?.let(handles::add)
        }
    }

    private fun hideBannerViews(activity: Any?, fields: List<Field>) {
        if (activity == null) return
        for (f in fields) {
            runCatching {
                val view = f.get(activity) as? View ?: return@runCatching
                if (view.visibility != View.GONE) {
                    view.visibility = View.GONE
                }
            }
        }
    }

    private companion object {
        const val CLS_OFFLINE_BASE_DATA = "com.miui.networkassistant.ui.bean.OffLineData\$BaseData"
        const val CLS_NA_ACTIVITY = "com.miui.networkassistant.ui.NetworkAssistantActivity"
        const val CLS_REC_PRESENTER = "com.miui.networkassistant.ui.presenter.RecommendDataPresenter"
        const val CLS_OVERSEA_PRESENTER = "com.miui.networkassistant.ui.presenter.OverseaAdPresenter"
        const val CLS_PROMO_DIALOG = "com.miui.networkassistant.ui.dialog.PromotionPopupDialog"

        val HIDDEN_VIEW_FIELDS = listOf(
            "mLeftBannerList",
            "mRightBannerContainer",
            "mRightBanner",
            "mOverseaAdList",
            "mToolBanner"
        )
    }
}

// updateOverseaTraffic refreshes plan totals and today's real usage. Only the list item is an ad.
private val promotionUpdates = setOf(
    "updateRecommend", "updateProductList", "updateOverseaListItem",
    "showMediaAndFixedCards", "updataFixedCardsAndMediaCardView", "updateToolItem", "updateNetWorkSimCard"
)

internal fun isPromotionUpdate(name: String, result: Class<*>): Boolean =
    result == Void.TYPE && name in promotionUpdates
