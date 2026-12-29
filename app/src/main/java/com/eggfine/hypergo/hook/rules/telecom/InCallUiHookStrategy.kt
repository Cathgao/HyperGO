package com.eggfine.hypergo.hook.rules.telecom

import android.app.KeyguardManager
import android.content.Context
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
