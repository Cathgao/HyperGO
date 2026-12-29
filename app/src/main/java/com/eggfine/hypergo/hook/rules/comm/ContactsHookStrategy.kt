package com.eggfine.hypergo.hook.rules.comm

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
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
import java.util.ArrayList

/**
 * HyperOS 4 (`OS4.0.6.0.XBLCNXM`, Android 17 / SDK 37) Contacts & Dialer Business Hall ad blocker
 * (`com.android.contacts` -> `contactsBlockAds`):
 * 1. Nullifies `RecommendResponse$Data` ad/recommendation getters (`getPopUpWindowRec`,
 *    `getContactRec`, `getContactDualCard`, `getContactNoCard`, `getContactOneCard`,
 *    `getPayResultRec`, `getContactIndexTrafficQuery`, `getContactIndexVirtualCard`)
 *    and `CommonProduct.getActivityData()`.
 * 2. Strips ad/recommendation RecyclerView view types (`2, 3, 6, 7`) from R8-obfuscated
 *    `ContainerAdapter` (`t4.b#o()` in HyperOS 4.0.6.0) while preserving SIM package usage (`0`),
 *    basic phone recharge (`4`), and bottom actions (`8`).
 * 3. Suppresses `RecommendDialogFragment` (`s4.w`), `RecommendPopupActivity`, and
 *    `TipBusinessPopupWindow` popups.
 * 4. Cleans `SimContainerView` empty-SIM `"0元领卡"` (`bh_receive_zero_card`) promo text and `iv_red_dot`.
 * 5. Forces `OffLineData$BaseData.isOffline() -> false`.
 */
class ContactsHookStrategy : HookStrategy {
    override val id: String = "contacts_ad_blocker"
    override val targetPackage: String = "com.android.contacts"
    override val matchAllSubProcesses: Boolean = true

    @Volatile
    private var simResResolved: Boolean = false

    @Volatile
    private var zeroCardPromoText: String? = null

    @Volatile
    private var redDotViewId: Int = 0

    override fun isEnabled(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.commModem.contactsBlockAds

    private fun isActive(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.commModem.contactsBlockAds

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        installBeanAdHooks(module, classLoader, config, handles)
        installContainerAdapterHooks(module, classLoader, config, handles)
        installPopupBlockerHooks(module, classLoader, config, handles)
        installSimContainerCleanHooks(module, classLoader, config, handles)
        installOfflineDataHooks(module, classLoader, config, handles)

        return handles
    }

    private fun installBeanAdHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val recDataCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.mobile.businesshall.bean.RecommendResponse\$Data"
        )
        if (recDataCls != null) {
            val adGetters = listOf(
                "getPopUpWindowRec",
                "getContactRec",
                "getContactDualCard",
                "getContactNoCard",
                "getContactOneCard",
                "getPayResultRec",
                "getContactIndexTrafficQuery",
                "getContactIndexVirtualCard"
            )
            for (getterName in adGetters) {
                val m = ReflectHelper.findMethodExactOrR8(recDataCls, getterName) ?: continue
                val isListReturn = List::class.java.isAssignableFrom(m.returnType)
                ReflectHelper.hookSafe(module, "contacts_rec_$getterName", m) { chain ->
                    if (!isActive(config)) {
                        chain.proceed()
                    } else if (isListReturn) {
                        emptyList<Any>()
                    } else {
                        null
                    }
                }?.let(handles::add)
            }
        }

        ReflectHelper.loadClassOrNull(classLoader, "com.mobile.businesshall.bean.CommonProduct")
            ?.let { productCls ->
                ReflectHelper.findMethodExactOrR8(productCls, "getActivityData")?.let { m ->
                    val isListReturn = List::class.java.isAssignableFrom(m.returnType)
                    ReflectHelper.hookSafe(module, "contacts_common_product_activity_data", m) { chain ->
                        if (!isActive(config)) {
                            chain.proceed()
                        } else if (isListReturn) {
                            emptyList<Any>()
                        } else {
                            null
                        }
                    }?.let(handles::add)
                }
            }
    }

    private fun installContainerAdapterHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val adapterName = DexKitCacheManager.getOrFindClass("contacts_bh_container_adapter") { bridge ->
            bridge.findClass(
                FindClass.create().matcher(
                    ClassMatcher.create()
                        .usingStrings("_siminfo", "onPackageWidgetClickListener")
                )
            ).singleOrNull()?.name
        } ?: "t4.b"

        val adapterCls = ReflectHelper.loadClassOrNull(classLoader, adapterName)
            ?: ReflectHelper.loadClassOrNull(classLoader, "t4.b")
            ?: ReflectHelper.loadClassOrNull(
                classLoader,
                "com.mobile.businesshall.ui.main.home.homeDecompose.ContainerAdapter"
            )
            ?: return

        val itemCountDesc = DexKitCacheManager.getOrFindMethod("contacts_bh_adapter_item_count") { bridge ->
            bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .declaredClass(adapterCls.name)
                        .returnType(Int::class.javaPrimitiveType!!)
                        .paramCount(0)
                        .usingNumbers(10, 8)
                )
            ).singleOrNull()?.let { md ->
                DexMethodDescriptor(md.className, md.methodName, md.paramTypeNames)
            }
        }

        val itemCountMethod = itemCountDesc?.resolve(classLoader)
            ?: ReflectHelper.findMethodExactOrR8(adapterCls, "o")
                ?.takeIf { it.returnType == Int::class.javaPrimitiveType }
            ?: ReflectHelper.findMethodExactOrR8(adapterCls, "getItemCount")
                ?.takeIf { it.returnType == Int::class.javaPrimitiveType }

        val typeListFields = adapterCls.declaredFields
            .filter { ArrayList::class.java.isAssignableFrom(it.type) }
            .onEach { it.isAccessible = true }

        if (itemCountMethod != null && typeListFields.isNotEmpty()) {
            ReflectHelper.hookSafe(module, "contacts_bh_adapter_item_count", itemCountMethod) { chain ->
                val count = chain.proceed()
                if (!isActive(config)) return@hookSafe count
                val instance = chain.thisObject ?: return@hookSafe count
                for (field in typeListFields) {
                    val list = runCatching { field.get(instance) as? ArrayList<*> }.getOrNull() ?: continue
                    if (list.isNotEmpty() && list.all { it is Int }) {
                        @Suppress("UNCHECKED_CAST")
                        val intList = list as ArrayList<Int>
                        val changed = intList.removeAll(BLOCKED_BH_VIEW_TYPES)
                        if (changed) {
                            return@hookSafe intList.size
                        }
                        return@hookSafe count
                    }
                }
                count
            }?.let(handles::add)
        }
    }

    private fun installPopupBlockerHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. RecommendDialogFragment (R8: s4.w in HyperOS 4.0.6.0)
        // Clearing "redirectURL" in arguments causes s4.w.onCreateView() to invoke its own
        // obfuscated dismissAllowingStateLoss() (W1()) immediately without displaying the dialog.
        val dialogName = DexKitCacheManager.getOrFindClass("contacts_bh_recommend_dialog") { bridge ->
            bridge.findClass(
                FindClass.create().matcher(
                    ClassMatcher.create()
                        .usingStrings("RecommendDialogFragment", "Failed to parse BusinessChannelContext")
                )
            ).singleOrNull()?.name
        } ?: "s4.w"

        val dialogCls = ReflectHelper.loadClassOrNull(classLoader, dialogName)
            ?: ReflectHelper.loadClassOrNull(classLoader, "s4.w")
            ?: ReflectHelper.loadClassOrNull(
                classLoader,
                "com.mobile.businesshall.ui.main.home.RecommendDialogFragment"
            )

        if (dialogCls != null) {
            ReflectHelper.findMethodExactOrR8(dialogCls, "onCreate", Bundle::class.java)?.let { m ->
                ReflectHelper.hookBefore(module, "contacts_bh_dialog_on_create", m) { chain ->
                    if (!isActive(config)) return@hookBefore
                    val fragment = chain.thisObject ?: return@hookBefore
                    val args = ReflectHelper.invokeMethod(fragment, "getArguments") as? Bundle
                    args?.putString("redirectURL", "")
                    args?.putString("pictureURL", "")
                }?.let(handles::add)
            }
            ReflectHelper.findMethodExactOrR8(dialogCls, "onStart")?.let { m ->
                ReflectHelper.hookAfter(module, "contacts_bh_dialog_on_start", m) { chain, _ ->
                    if (!isActive(config)) return@hookAfter
                    val fragment = chain.thisObject ?: return@hookAfter
                    ReflectHelper.invokeMethod(fragment, "W1")
                        ?: ReflectHelper.invokeMethod(fragment, "dismissAllowingStateLoss")
                }?.let(handles::add)
            }
        }

        // 2. RecommendPopupActivity
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.mobile.businesshall.ui.common.RecommendPopupActivity"
        )?.let { popupActCls ->
            ReflectHelper.findMethodExactOrR8(popupActCls, "onCreate", Bundle::class.java)?.let { m ->
                ReflectHelper.hookAfter(module, "contacts_bh_popup_activity_create", m) { chain, _ ->
                    if (!isActive(config)) return@hookAfter
                    val activity = chain.thisObject as? Activity ?: return@hookAfter
                    activity.finish()
                    @Suppress("DEPRECATION")
                    activity.overridePendingTransition(0, 0)
                }?.let(handles::add)
            }
        }

        // 3. TipBusinessPopupWindow
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.contacts.businesshall.widget.pop.TipBusinessPopupWindow"
        )?.let { tipPopCls ->
            ReflectHelper.findMethodExactOrR8(tipPopCls, "showAsDropDown", View::class.java)?.let { m ->
                ReflectHelper.hookSafe(module, "contacts_tip_popup_dropdown", m) { chain ->
                    if (isActive(config)) null else chain.proceed()
                }?.let(handles::add)
            }
            ReflectHelper.findMethodExactOrR8(
                tipPopCls,
                "showAtLocation",
                View::class.java,
                Int::class.javaPrimitiveType!!,
                Int::class.javaPrimitiveType!!,
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "contacts_tip_popup_location", m) { chain ->
                    if (isActive(config)) null else chain.proceed()
                }?.let(handles::add)
            }
        }
    }

    private fun installSimContainerCleanHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val simContainerCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.mobile.businesshall.widget.SimContainerView"
        ) ?: return

        val refreshTargets = buildList {
            ReflectHelper.findMethodExactOrR8(simContainerCls, "O0")
                ?.takeIf { it.returnType == Void.TYPE }
                ?.let(::add)
            ReflectHelper.findMethodExactOrR8(simContainerCls, "setItems", ArrayList::class.java)
                ?.takeIf { it.returnType == Void.TYPE }
                ?.let(::add)
        }.distinct()

        for (m in refreshTargets) {
            ReflectHelper.hookAfter(module, "contacts_sim_container_${m.name}", m) { chain, _ ->
                if (!isActive(config)) return@hookAfter
                val container = chain.thisObject as? ViewGroup ?: return@hookAfter
                sanitizeSimContainerTabs(container)
            }?.let(handles::add)
        }
    }

    private fun sanitizeSimContainerTabs(container: ViewGroup) {
        val ctx = container.context ?: return
        if (!simResResolved) {
            val res = ctx.resources
            val pkg = ctx.packageName
            val strId = res.getIdentifier("bh_receive_zero_card", "string", pkg)
            if (strId != 0) {
                zeroCardPromoText = runCatching { res.getString(strId) }.getOrNull()
            }
            redDotViewId = res.getIdentifier("iv_red_dot", "id", pkg)
            simResResolved = true
        }

        val promoText = zeroCardPromoText
        val dotId = redDotViewId
        var tabSlotIndex = 0
        sanitizeViewTree(container, promoText, dotId) {
            tabSlotIndex++
            "SIM $tabSlotIndex"
        }
    }

    private fun sanitizeViewTree(
        parent: ViewGroup,
        promoText: String?,
        dotId: Int,
        nextSimLabel: () -> String
    ) {
        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i) ?: continue
            if (dotId != 0 && child.id == dotId) {
                child.visibility = View.INVISIBLE
            }
            if (child is TextView) {
                val cur = child.text?.toString().orEmpty()
                if ((!promoText.isNullOrEmpty() && cur == promoText) || cur.contains("0元领卡")) {
                    val cleanLabel = nextSimLabel()
                    child.text = cleanLabel
                    child.contentDescription = cleanLabel
                }
            } else if (child is ViewGroup) {
                sanitizeViewTree(child, promoText, dotId, nextSimLabel)
            }
        }
    }

    private fun installOfflineDataHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val baseDataCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.mobile.businesshall.bean.OffLineData\$BaseData"
        ) ?: return

        ReflectHelper.findMethodExactOrR8(baseDataCls, "isOffline")?.let { m ->
            if (m.returnType == Boolean::class.javaPrimitiveType) {
                ReflectHelper.hookSafe(module, "contacts_offline_data_is_offline", m) { chain ->
                    if (isActive(config)) false else chain.proceed()
                }?.let(handles::add)
            }
        }
    }

    companion object {
        // 2 = bh_home_part2_sim_recommend, 3 = bh_home_part3_has_card_recommend,
        // 6 = bh_home_part6_traffic_service, 7 = bh_home_part7_no_card_recommend
        private val BLOCKED_BH_VIEW_TYPES = setOf(2, 3, 6, 7)
    }
}
