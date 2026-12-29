package com.eggfine.hypergo.hook.rules.connect

import android.content.Context
import android.database.MatrixCursor
import android.net.Uri
import android.view.View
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
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/**
 * Pure HyperOS 4 (OS4.0.6.0.XBLCNXM, Android 17 / SDK 37) HyperPhone AI call summary & prerequisite
 * unlock for `com.xiaomi.phone`.
 *
 * Bytecode-verified against `_refs/com.xiaomi.phone.apk` (HyperPhone):
 * - `com.xiaomi.phone.settings.AiCallStatusProvider.query(...)`: returns `condition_met = "true"`
 *   so AI Call, Quick Reply, and AI Call Summary gates are always satisfied.
 * - `com.xiaomi.phone.settings.AiCallSetting`: `l(AiCallSetting)` (`checkCondition`) and
 *   `m(AiCallSetting, Runnable)` (`checkPrerequisites`, DexKit fallback) return `true`.
 * - `k3.a` (CTA verifier, DexKit fallback): `a(Context) -> true`.
 * - `com.xiaomi.phone.settings.AiCallDetailActivity$AiCallDetailFragment`: `w(View)` (`setupHeader`,
 *   DexKit fallback) keeps the AI Call Summary card visible when summary text is present.
 */
class HyperPhoneRelayHookStrategy : HookStrategy {
    override val id: String = "hyperphone_apple_relay_ai_summary"
    override val targetPackage: String = "com.xiaomi.phone"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.connectAudio.hcEnhanceAppleRelayAndAiSummary

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        // 1. AiCallStatusProvider.query -> condition_met = "true"
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.phone.settings.AiCallStatusProvider"
        )?.let { providerCls ->
            ReflectHelper.findMethodExactOrR8(
                providerCls,
                "query",
                Uri::class.java,
                Array<String>::class.java,
                String::class.java,
                Array<String>::class.java,
                String::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_aicall_status_query", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.hcEnhanceAppleRelayAndAiSummary) {
                        return@hookSafe chain.proceed()
                    }
                    val uri = chain.args.getOrNull(0) as? Uri
                    if (uri?.authority == "com.xiaomi.phone.ai_call_status" && uri.lastPathSegment == "check") {
                        return@hookSafe MatrixCursor(arrayOf("condition_met")).apply {
                            addRow(arrayOf("true"))
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 2. AiCallSetting.l(AiCallSetting) & m(AiCallSetting, Runnable) -> true
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.phone.settings.AiCallSetting"
        )?.let { settingCls ->
            resolvePhoneMethod(
                classLoader,
                settingCls,
                tier1Name = "l",
                cacheKey = "phone_aicall_check_cond_m",
                paramTypes = arrayOf(settingCls),
                paramNames = listOf(settingCls.name),
                returnType = "boolean",
                anchorString = "checkCondition failed"
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_aicall_check_condition", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.hcEnhanceAppleRelayAndAiSummary) {
                        return@hookSafe chain.proceed()
                    }
                    true
                }?.let { handles.add(it) }
            }

            resolvePhoneMethod(
                classLoader,
                settingCls,
                tier1Name = "m",
                cacheKey = "phone_aicall_check_prereq_m",
                paramTypes = arrayOf(settingCls, Runnable::class.java),
                paramNames = listOf(settingCls.name, "java.lang.Runnable"),
                returnType = "boolean",
                anchorString = "checkPrerequisites: all conditions met"
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_aicall_check_prereq", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.hcEnhanceAppleRelayAndAiSummary) {
                        return@hookSafe chain.proceed()
                    }
                    true
                }?.let { handles.add(it) }
            }
        }

        // 3. CTA check helper (Tier-1: k3.a, DexKit fallback)
        resolveCtaHelperClass(classLoader)?.let { ctaCls ->
            ReflectHelper.findMethodExactOrR8(ctaCls, "a", Context::class.java)?.let { m ->
                if (Modifier.isStatic(m.modifiers) && m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_aicall_cta_agreed", m) { chain ->
                        if (!config.moduleEnabled || !config.system.connectAudio.hcEnhanceAppleRelayAndAiSummary) {
                            return@hookSafe chain.proceed()
                        }
                        true
                    }?.let { handles.add(it) }
                }
            }
        }

        // 4. AiCallDetailActivity$AiCallDetailFragment.w(View) -> keep summary header visible
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.phone.settings.AiCallDetailActivity\$AiCallDetailFragment"
        )?.let { fragCls ->
            resolvePhoneMethod(
                classLoader,
                fragCls,
                tier1Name = "w",
                cacheKey = "phone_aicall_detail_setup_header_m",
                paramTypes = arrayOf(View::class.java),
                paramNames = listOf("android.view.View"),
                returnType = "void",
                anchorString = "setupSummary: mSummary="
            )?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_aicall_detail_header", m) { chain, _ ->
                    if (!config.moduleEnabled || !config.system.connectAudio.hcEnhanceAppleRelayAndAiSummary) {
                        return@hookAfter
                    }
                    val rootView = chain.args.getOrNull(0) as? View ?: return@hookAfter
                    val summaryText = ReflectHelper.getFieldValue<String>(chain.thisObject, "f2098x")
                    if (!summaryText.isNullOrBlank()) {
                        val res = rootView.resources
                        val pkg = rootView.context.packageName
                        val headerId = res.getIdentifier("header_summary", "id", pkg)
                        val tvId = res.getIdentifier("tv_summary", "id", pkg)
                        if (headerId != 0) {
                            rootView.findViewById<View>(headerId)?.visibility = View.VISIBLE
                        }
                        if (tvId != 0) {
                            rootView.findViewById<TextView>(tvId)?.apply {
                                text = summaryText
                                visibility = View.VISIBLE
                            }
                        }
                    }
                }?.let { handles.add(it) }
            }
        }

        return handles
    }

    private fun resolveCtaHelperClass(classLoader: ClassLoader): Class<*>? {
        ReflectHelper.loadClassOrNull(classLoader, "k3.a")?.let { cls ->
            if (ReflectHelper.findMethodExactOrR8(cls, "a", Context::class.java)
                    ?.returnType == Boolean::class.javaPrimitiveType
            ) {
                return cls
            }
        }
        val clsName = DexKitCacheManager.getOrFindClass("phone_aicall_cta_cls") { bridge ->
            bridge.findClass(
                FindClass.create()
                    .excludePackages(CONNECT_DEXKIT_EXCLUDE_PACKAGES)
                    .matcher(
                        ClassMatcher.create().usingStrings(
                            "content://com.miui.voiceassist.cta/check",
                            "check_cta"
                        )
                    )
            ).firstOrNull()?.name
        } ?: return null
        return ReflectHelper.loadClassOrNull(classLoader, clsName)
    }

    private fun resolvePhoneMethod(
        classLoader: ClassLoader,
        targetCls: Class<*>,
        tier1Name: String,
        cacheKey: String,
        paramTypes: Array<Class<*>>,
        paramNames: List<String>,
        returnType: String,
        anchorString: String
    ): Method? {
        ReflectHelper.findMethodExactOrR8(targetCls, tier1Name, *paramTypes)?.let { return it }
        return DexKitCacheManager.getOrFindMethod(cacheKey) { bridge ->
            val md = bridge.findMethod(
                FindMethod.create()
                    .matcher(
                        MethodMatcher.create()
                            .declaredClass(targetCls.name)
                            .paramTypes(paramNames)
                            .returnType(returnType)
                            .usingStrings(anchorString)
                    )
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(md.className, md.methodName, md.paramTypeNames)
        }?.resolve(classLoader)
    }
}
