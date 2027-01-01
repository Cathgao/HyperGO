package com.eggfine.hypergo.hook.rules.security

import android.view.View
import com.eggfine.hypergo.hook.compat.SecurityCenterTargets
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.ArrayList

private val BLOCKED_HOME_CARD_MODELS = setOf(
    "com.miui.common.card.models.FuncListBannerCardModel",
    "com.miui.common.card.models.FuncLeftBannerCardModel",
    "com.miui.common.card.models.FuncTopBannerCardModel",
    "com.miui.common.card.models.FuncTopBannerNewCardModel",
    "com.miui.common.card.models.FuncTopBannerNew2CardModel",
    "com.miui.common.card.models.FuncTopBannerScrollCnModel",
    "com.miui.common.card.models.FuncTopBannerScrollGlobalModel",
    "com.miui.common.card.models.FuncListTopScrollCardModel",
    "com.miui.common.card.models.CommonlyUsedFunctionCardModel",
    "com.miui.common.card.models.CommonlyUsedFunctionCardModelNew",
    "com.miui.common.card.models.CommonlyUsedFunctionCardTitleModel",
    "com.miui.common.card.models.PopularActionCardModel",
    "com.miui.common.card.models.AdvCardModel",
    "com.miui.common.card.models.AdvInternationalCardModel",
    "com.miui.common.card.models.AdvListTitleCardModel",
    "com.miui.common.card.models.ActivityCardModel",
    "com.miui.common.card.models.NewsCardModel",
    "com.miui.common.card.models.NewsListBannerCardModel"
)

/**
 * `cleanSecurityHomeCards`:
 * - `CardViewRvAdapter` (`pageIndex` 0 is the homepage): takes out cards with banners, advertising, recommendations and
 *   news, and `TitleCardModel` (`subCardModelTemplate == 1602`) without anything below it.
 * - `FuncGrid6ViewHolder`: `refresh…` gets `true`, and hides `DisplayViewHolder.redPointView`.
 */
internal fun HookStrategy.installCleanHomeCardsHooks(
    module: XposedModule,
    classLoader: ClassLoader,
    config: HookConfigStore,
    handles: MutableList<XposedInterface.HookHandle>
) {
    // 1. Filter homepage recommendation / banner / ad / news / popular action cards in CardViewRvAdapter
    ReflectHelper.loadClassOrNull(
        classLoader,
        "com.miui.common.card.CardViewRvAdapter"
    )?.let { adapterCls ->
        val pageIndexField = ReflectHelper.findFieldOrNull(adapterCls, "pageIndex")

        ReflectHelper.findMethodExactOrR8(adapterCls, "addAll", List::class.java)?.let { addAllMethod ->
            ReflectHelper.hookSafe(module, "${id}_home_cards_add_all", addAllMethod) { chain ->
                if (config.moduleEnabled && config.system.security.cleanSecurityHomeCards) {
                    val adapter = chain.thisObject
                    val pageIdx = (runCatching { pageIndexField?.get(adapter) }.getOrNull() as? Int) ?: 0
                    val rawList = chain.args.getOrNull(0) as? List<*>
                    if (pageIdx == 0 && rawList != null) {
                        val filtered = filterHomepageCardModels(rawList)
                        return@hookSafe chain.proceed(arrayOf(filtered))
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

        ReflectHelper.findMethodExactOrR8(adapterCls, "setModelList", ArrayList::class.java)?.let { setListMethod ->
            ReflectHelper.hookSafe(module, "${id}_home_cards_set_list", setListMethod) { chain ->
                if (config.moduleEnabled && config.system.security.cleanSecurityHomeCards) {
                    val adapter = chain.thisObject
                    val pageIdx = (runCatching { pageIndexField?.get(adapter) }.getOrNull() as? Int) ?: 0
                    val rawList = chain.args.getOrNull(0) as? ArrayList<*>
                    if (pageIdx == 0 && rawList != null) {
                        val filtered = filterHomepageCardModels(rawList)
                        return@hookSafe chain.proceed(arrayOf(filtered))
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }
    }

    // 2. Suppress red dots and warning tint on the 6-grid homepage tool cards
    SecurityCenterTargets.cards.find(classLoader)?.declaredMethods?.forEach { method ->
        val params = method.parameterTypes
        if (method.name.startsWith("refresh") &&
            method.returnType == Void.TYPE &&
            params.isNotEmpty() &&
            params[0] == Boolean::class.javaPrimitiveType
        ) {
            method.isAccessible = true
            ReflectHelper.hookSafe(module, "${id}_grid6_${method.name}", method) { chain ->
                if (!config.moduleEnabled || !config.system.security.cleanSecurityHomeCards) {
                    return@hookSafe chain.proceed()
                }
                val args = Array(chain.args.size) { idx -> chain.args[idx] }
                args[0] = true
                val result = chain.proceed(args)
                val displayHolder = args.lastOrNull()
                if (displayHolder != null) {
                    val redDot = ReflectHelper.getFieldValue(displayHolder, "redPointView") as? View
                    if (redDot != null && redDot.visibility != View.GONE) {
                        redDot.visibility = View.GONE
                    }
                }
                result
            }?.let { handles.add(it) }
        }
    }
}

private fun filterHomepageCardModels(source: List<*>): ArrayList<Any?> {
    val out = ArrayList<Any?>(source.size)
    for (item in source) {
        if (item == null) continue
        val clsName = item.javaClass.name
        if (clsName in BLOCKED_HOME_CARD_MODELS) continue
        if (clsName == "com.miui.common.card.models.TitleCardModel") {
            val subTemplate = ReflectHelper.findMethodExactOrR8(item.javaClass, "getSubCardModelTemplate")
                ?.let { m -> runCatching { m.invoke(item) as? Int }.getOrNull() }
            // Template 1602 is the "常用功能" (Commonly Used Functions) section header
            if (subTemplate == 1602) continue
        }
        out.add(item)
    }
    return out
}
