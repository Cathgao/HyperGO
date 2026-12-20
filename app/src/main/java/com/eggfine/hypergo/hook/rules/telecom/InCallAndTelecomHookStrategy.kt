package com.eggfine.hypergo.hook.rules.telecom

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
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
 * Call UI purification & floating incoming-call enhancement for HyperOS 4 (`com.android.incallui`).
 *
 * Bytecode-verified against real Xiaomi 17 Pro (`pandora`, `OS4.0.6.0.XBLCNXM`, Android 17 / SDK 37)
 * `/product/priv-app/InCallUI/InCallUI.apk`:
 *
 * 1. Hide Carrier Video Ringback Tone (CRBT) & Video Coloring Ring Service (CRS) (`telecom.hideVideoCrbt`):
 *    - `com.android.incallui.VideoCrsAdapterCompat.hasVideoCrbt(com.android.incallui.Call): boolean`
 *    - `com.android.incallui.VideoCrsAdapterCompat.hasVideoCrs(com.android.incallui.Call): boolean`
 *      (Note: `VideoCrsAdapterCompat.isVideoCall(Call)` and `Call.getVideoCall()` are intentionally
 *      NOT hooked so genuine bidirectional VoLTE/VoNR video calls continue working normally.)
 *    - `com.android.incallui.Call.setPlayingVideoCrbt(int, boolean): void`
 *    - `com.android.incallui.Call.getVideoCrbtMode(): int`
 *    - `com.android.incallui.Call.isPlayingVideoCrbt(): boolean`
 *    - `com.android.incallui.Call.setIsVideoCrs(boolean): void`
 *    - `com.android.incallui.Call.isVideoCrs(): boolean`
 *    - `com.android.incallui.CallCardFragment.showCrbtPrompt(boolean, String): void`
 *    - `com.android.incallui.CallCardFragment.setCrbtTitleViewVisibility(boolean): void`
 *
 * 2. Floating / Dynamic Island Answer Without Full-Screen Jump (`telecom.floatingAnswerNoFullScreen`):
 *    - `NotificationBroadcastReceiver.onReceive` dispatches heads-up / notification / Focus Island
 *      answer actions (`ACTION_HEADS_UP_ANSWER_VOICE_INCOMING_CALL`, `ACTION_ANSWER_VOICE_INCOMING_CALL`,
 *      `ACTION_OFFLINE_ANSWER_INCOMING_CALL`, etc.) to `InCallPresenter.answerIncomingCall(..., showUi = true)`.
 *    - `com.android.incallui.InCallPresenter.answerIncomingCall(Context, String, int, boolean): void`
 *      calls `showInCall(false, false)` only when `showUi == true` (lines 3356-3371).
 *    - When unlocked and interactive (and full-screen `InCallActivity` is not already visible),
 *      rewriting `showUi` (`args[3]`) to `false` keeps the user in their current app/game and
 *      transitions the call cleanly into the status-bar / Super Island ongoing-call capsule,
 *      while preserving full-screen call controls when the screen is off or keyguard-locked.
 */
class InCallUiHookStrategy : HookStrategy {
    override val id: String = "incallui_clean_and_enhance"
    override val targetPackage: String = "com.android.incallui"

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        installHideVideoCrbtHooks(module, classLoader, config, handles)
        installFloatingAnswerHooks(module, classLoader, config, handles)

        return handles
    }

    private fun installHideVideoCrbtHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val callCls = ReflectHelper.loadClassOrNull(classLoader, "com.android.incallui.Call")

        // 1. VideoCrsAdapterCompat.hasVideoCrbt(Call) & hasVideoCrs(Call)
        val crsCompatCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.incallui.VideoCrsAdapterCompat"
        )
        if (crsCompatCls != null && callCls != null) {
            ReflectHelper.findMethodExactOrR8(crsCompatCls, "hasVideoCrbt", callCls)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_crs_compat_has_crbt", m) { chain ->
                    if (config.moduleEnabled && config.system.telecom.hideVideoCrbt) {
                        false
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(crsCompatCls, "hasVideoCrs", callCls)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_crs_compat_has_crs", m) { chain ->
                    if (config.moduleEnabled && config.system.telecom.hideVideoCrbt) {
                        false
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        // 2. Call CRBT & CRS state methods (+ DexKit fallback if obfuscated in future builds)
        val setCrbtMethod = if (callCls != null) {
            ReflectHelper.findMethodExactOrR8(
                callCls,
                "setPlayingVideoCrbt",
                Int::class.javaPrimitiveType!!,
                Boolean::class.javaPrimitiveType!!
            )
        } else {
            null
        } ?: DexKitCacheManager.getOrFindMethod("incallui_set_playing_video_crbt") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .returnType("void")
                        .paramTypes("int", "boolean")
                        .usingStrings("setPlayingVideoCrbt, mVideoCrbtMode:")
                )
            ).singleOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        setCrbtMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_call_set_playing_crbt", m) { chain ->
                if (config.moduleEnabled && config.system.telecom.hideVideoCrbt) {
                    val mode = chain.args.getOrNull(0) as? Int ?: 0
                    val notify = chain.args.getOrNull(1) as? Boolean ?: false
                    if (mode != 0 || notify) {
                        chain.proceed(arrayOf<Any?>(0, false))
                    } else {
                        chain.proceed()
                    }
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        if (callCls != null) {
            ReflectHelper.findMethodExactOrR8(callCls, "getVideoCrbtMode")?.let { m ->
                if (m.returnType == Int::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_call_get_crbt_mode", m) { chain ->
                        if (config.moduleEnabled && config.system.telecom.hideVideoCrbt) {
                            0
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }

            ReflectHelper.findMethodExactOrR8(callCls, "isPlayingVideoCrbt")?.let { m ->
                if (m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_call_is_playing_crbt", m) { chain ->
                        if (config.moduleEnabled && config.system.telecom.hideVideoCrbt) {
                            false
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }

            ReflectHelper.findMethodExactOrR8(
                callCls,
                "setIsVideoCrs",
                Boolean::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_call_set_is_crs", m) { chain ->
                    if (config.moduleEnabled && config.system.telecom.hideVideoCrbt) {
                        if ((chain.args.getOrNull(0) as? Boolean) == true) {
                            chain.proceed(arrayOf(false))
                        } else {
                            chain.proceed()
                        }
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(callCls, "isVideoCrs")?.let { m ->
                if (m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_call_is_crs", m) { chain ->
                        if (config.moduleEnabled && config.system.telecom.hideVideoCrbt) {
                            false
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        // 3. CallCardFragment CRBT prompt & title view suppression
        ReflectHelper.loadClassOrNull(classLoader, "com.android.incallui.CallCardFragment")?.let { fragCls ->
            ReflectHelper.findMethodExactOrR8(
                fragCls,
                "showCrbtPrompt",
                Boolean::class.javaPrimitiveType!!,
                String::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_card_show_crbt_prompt", m) { chain ->
                    if (config.moduleEnabled && config.system.telecom.hideVideoCrbt) {
                        if ((chain.args.getOrNull(0) as? Boolean) == true) {
                            chain.proceed(arrayOf<Any?>(false, ""))
                        } else {
                            chain.proceed()
                        }
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(
                fragCls,
                "setCrbtTitleViewVisibility",
                Boolean::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_card_crbt_title_vis", m) { chain ->
                    if (config.moduleEnabled && config.system.telecom.hideVideoCrbt) {
                        if ((chain.args.getOrNull(0) as? Boolean) == true) {
                            chain.proceed(arrayOf(false))
                        } else {
                            chain.proceed()
                        }
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }
    }

    private fun installFloatingAnswerHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val presenterCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.incallui.InCallPresenter"
        )

        val answer4ArgMethod = if (presenterCls != null) {
            ReflectHelper.findMethodExactOrR8(
                presenterCls,
                "answerIncomingCall",
                Context::class.java,
                String::class.java,
                Int::class.javaPrimitiveType!!,
                Boolean::class.javaPrimitiveType!!
            )
        } else {
            null
        } ?: DexKitCacheManager.getOrFindMethod("incallui_answer_incoming_call_4") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .returnType("void")
                        .paramTypes(
                            "android.content.Context",
                            "java.lang.String",
                            "int",
                            "boolean"
                        )
                        .usingStrings("Skip start activity in game mode.")
                )
            ).singleOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        answer4ArgMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_floating_answer_no_fullscreen", m) { chain ->
                if (config.moduleEnabled && config.system.telecom.floatingAnswerNoFullScreen) {
                    val showUi = chain.args.getOrNull(3) as? Boolean ?: false
                    if (showUi) {
                        val presenter = chain.thisObject
                        val ctx = (chain.args.getOrNull(0) as? Context)
                            ?: ReflectHelper.getFieldValue<Context>(presenter, "mContext")
                        val km = ctx?.getSystemService(KeyguardManager::class.java)
                        val pm = ctx?.getSystemService(PowerManager::class.java)
                        val lockedOrNonInteractive =
                            (km?.isKeyguardLocked == true) || (pm?.isInteractive == false)
                        val alreadyShowingFullUi =
                            (ReflectHelper.invokeMethod(presenter, "isShowingInCallUi") as? Boolean) == true

                        if (!lockedOrNonInteractive && !alreadyShowingFullUi) {
                            return@hookSafe chain.proceed(
                                arrayOf(
                                    chain.args.getOrNull(0),
                                    chain.args.getOrNull(1),
                                    chain.args.getOrNull(2),
                                    false
                                )
                            )
                        }
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }
    }
}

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
