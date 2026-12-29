package com.eggfine.hypergo.hook.rules.telecom

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.eggfine.hypergo.hook.core.DexKitCacheManager
import com.eggfine.hypergo.hook.core.DexMethodDescriptor
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import org.luckypray.dexkit.query.FindMethod
import org.luckypray.dexkit.query.matchers.MethodMatcher

/**
 * Telecom service MMI enhancement for HyperOS 4 (`com.android.server.telecom`).
 *
 * Bytecode-verified against real Xiaomi 17 Pro (`pandora`, `OS4.0.6.0.XBLCNXM`, Android 17 / SDK 37)
 * `/system/priv-app/Telecom/Telecom.apk`:
 *
 * 1. Allow Direct Call-Forwarding MMI Codes (`telecom.allowCallForwardMmi`):
 *    - Primary HyperOS 4 hard-block: `CallIntentProcessor.processOutgoingCallIntent` invokes
 *      `MiTelecommImpl.ignoreOutgoingCallIntent` -> `SimpleFeatures.shouldShowscamReminderDialog` ->
 *      `MiuiScamReminder.scamReminder(Intent, String, Context)` -> `MiuiScamReminder.isPotentialInCfummi(String)`.
 *      On MIUI 14+ / HyperOS 4 (`ro.miui.ui.version.code >= 14`), matching `*21*`, `**21*`, `*67*`, `*62*`, `*61*`
 *      posts `R.layout.frag_scam_reminder_toast` and returns `true`, silently dropping the outgoing MMI call.
 *    - Secondary Telecom `ACTION_CALL` block: `NewOutgoingCallIntentBroadcaster.evaluateCall()` calls
 *      `MmiUtils.isDangerousMmiOrVerticalCode(Uri)` -> `MmiUtils.isCallForwardingMmiCode(Uri)` (`21`, `67`, `61`,
 *      `62`, `002`, `004`), rejecting non-default dialer `ACTION_CALL` MMI intents with `DisconnectCause = 44`.
 *    - Hooking `MiuiScamReminder.isPotentialInCfummi`, `MiuiScamReminder.scamReminder`,
 *      `SimpleFeatures.shouldShowscamReminderDialog`, and `MmiUtils.isCallForwardingMmiCode` cleanly
 *      restores standard GSM/IMS call-forwarding MMI dialing while keeping carrier vertical service
 *      code checks (`*09`..`*78`) intact.
 */
class TelecomHookStrategy : HookStrategy {
    override val id: String = "telecom_mmi_and_clean"
    override val targetPackage: String = "com.android.server.telecom"

    override fun matchesProcess(processName: String?): Boolean = matchesSystemOr(processName)

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        // 1. Bypass Xiaomi anti-fraud call-forwarding MMI hard-block in MiuiScamReminder
        val scamReminderCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.server.telecom.MiuiScamReminder"
        )

        val cfummiMethod = if (scamReminderCls != null) {
            ReflectHelper.findMethodExactOrR8(scamReminderCls, "isPotentialInCfummi", String::class.java)
        } else {
            null
        } ?: DexKitCacheManager.getOrFindMethod("telecom_is_potential_cfummi") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .returnType("java.lang.String")
                        .paramTypes("java.lang.String")
                        .usingStrings("(21|67|62|61)")
                )
            ).singleOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        cfummiMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_cfummi_extract", m) { chain ->
                if (config.moduleEnabled && config.system.telecom.allowCallForwardMmi) {
                    ""
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        if (scamReminderCls != null) {
            ReflectHelper.findMethodExactOrR8(
                scamReminderCls,
                "scamReminder",
                Intent::class.java,
                String::class.java,
                Context::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_scam_reminder_entry", m) { chain ->
                    if (config.moduleEnabled && config.system.telecom.allowCallForwardMmi) {
                        false
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        // 2. Bypass SimpleFeatures.shouldShowscamReminderDialog(Intent, String, Context)
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.server.telecom.SimpleFeatures"
        )?.let { simpleFeaturesCls ->
            ReflectHelper.findMethodExactOrR8(
                simpleFeaturesCls,
                "shouldShowscamReminderDialog",
                Intent::class.java,
                String::class.java,
                Context::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_should_show_scam_dialog", m) { chain ->
                    if (config.moduleEnabled && config.system.telecom.allowCallForwardMmi) {
                        false
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        // 3. Allow ACTION_CALL call-forwarding MMI codes (21/67/61/62/002/004) in MmiUtils
        val mmiUtilsCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.server.telecom.MmiUtils"
        )
        val cfMmiMethod = if (mmiUtilsCls != null) {
            ReflectHelper.findMethodExactOrR8(mmiUtilsCls, "isCallForwardingMmiCode", Uri::class.java)
        } else {
            null
        } ?: DexKitCacheManager.getOrFindMethod("telecom_is_call_forwarding_mmi") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .returnType("boolean")
                        .paramTypes("android.net.Uri")
                        .usingStrings("21", "67", "61", "62", "002", "004")
                )
            ).singleOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        cfMmiMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_mmi_call_forwarding_uri", m) { chain ->
                if (config.moduleEnabled && config.system.telecom.allowCallForwardMmi) {
                    false
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        return handles
    }
}
