package com.eggfine.hypergo.hook.rules.connect

import android.content.Context
import android.database.MatrixCursor
import android.net.Uri
import android.view.View
import android.widget.TextView
import com.eggfine.hypergo.hook.compat.PhoneRelayTargets
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * Summaries of calls by AI in HyperPhone (`com.xiaomi.phone`):
 * - `AiCallStatusProvider` and `AiCallSetting` say that all conditions are met, and that the terms were agreed to.
 * - `AiCallDetailFragment` keeps the card with the summary visible when there is one.
 *
 * What goes by another name in every version stands in [PhoneRelayTargets].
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

        // 2. AiCallSetting: all conditions are met
        PhoneRelayTargets.isAiCallReady.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_aicall_check_condition", m) { chain ->
                if (!config.moduleEnabled || !config.system.connectAudio.hcEnhanceAppleRelayAndAiSummary) {
                    return@hookSafe chain.proceed()
                }
                true
            }?.let { handles.add(it) }
        }

        PhoneRelayTargets.checkAiCall.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_aicall_check_prereq", m) { chain ->
                if (!config.moduleEnabled || !config.system.connectAudio.hcEnhanceAppleRelayAndAiSummary) {
                    return@hookSafe chain.proceed()
                }
                true
            }?.let { handles.add(it) }
        }

        // 3. The terms of Mi AI
        PhoneRelayTargets.hasAgreed.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_aicall_cta_agreed", m) { chain ->
                if (!config.moduleEnabled || !config.system.connectAudio.hcEnhanceAppleRelayAndAiSummary) {
                    return@hookSafe chain.proceed()
                }
                true
            }?.let { handles.add(it) }
        }

        // 4. AiCallDetailFragment: keep the header of the summary visible
        PhoneRelayTargets.bindDetails.find(classLoader)?.let { m ->
            val summary = PhoneRelayTargets.summary.find(classLoader)?.singleOrNull()
            ReflectHelper.hookAfter(module, "${id}_aicall_detail_header", m) { chain, _ ->
                if (!config.moduleEnabled || !config.system.connectAudio.hcEnhanceAppleRelayAndAiSummary) {
                    return@hookAfter
                }
                val rootView = chain.args.getOrNull(0) as? View ?: return@hookAfter
                val summaryText = summary?.let { ReflectHelper.getFieldValue<String>(chain.thisObject, it) }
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

        return handles
    }

}
