package com.eggfine.hypergo.hook.rules.island

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.notification.StatusBarNotification
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

internal const val PLUGIN_PKG = "miui.systemui.plugin"

internal object SharedPluginIslandInstaller {
    private const val HOOK_PREFIX = "plugin_island4"
    private const val EXTRA_BRIDGED_PROMOTED = "hypergo.island4.bridged_promoted"
    private const val EXTRA_PROGRESS_SEGMENTS = "android.progressSegments"
    private const val EXTRA_SHORT_CRITICAL_TEXT = "android.shortCriticalText"

    private val hookedClassLoaders: MutableSet<Int> =
        Collections.newSetFromMap(ConcurrentHashMap())

    fun installOnce(
        module: XposedModule,
        pluginCl: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val clIdentity = System.identityHashCode(pluginCl)
        if (!hookedClassLoaders.add(clIdentity)) {
            return emptyList()
        }

        val handles = mutableListOf<XposedInterface.HookHandle>()
        installLiveUpdateBridgeHooks(module, pluginCl, config, handles)
        installIslandGestureAndMiniWindowHooks(module, pluginCl, config, handles)
        installFlashlightAutoOnHooks(module, pluginCl, config, handles)
        return handles
    }

    /**
     * 1. Bridge Android 17 progress / chronometer / ongoing notifications into Super Island 4.0 capsules:
     *    - `miui.systemui.util.liveupdate.PromotedNotificationParamUtils.isNotificationPromotedOngoing(StatusBarNotification): boolean`
     *    - `miui.systemui.util.liveupdate.PromotedNotificationParamUtils.updatePromotedNotificationBundle(Context, Bundle, StatusBarNotification, boolean): void`
     *    - `miui.systemui.notification.NotificationSettingsManager.isDynamicIslandLiveUpdateBlackList(String): boolean`
     *    - `miui.systemui.notification.focus.FocusNotifUtils.canShowFocus(Context, String, StatusBarNotification): boolean`
     */
    private fun installLiveUpdateBridgeHooks(
        module: XposedModule,
        pluginCl: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val promotedCls = ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.util.liveupdate.PromotedNotificationParamUtils"
        )
        if (promotedCls != null) {
            ReflectHelper.findMethodExactOrR8(
                promotedCls,
                "isNotificationPromotedOngoing",
                StatusBarNotification::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${HOOK_PREFIX}_is_promoted_ongoing", m) { chain ->
                    val orig = chain.proceed() as? Boolean ?: false
                    if (orig) return@hookSafe true
                    if (!(config.moduleEnabled && config.system.island4.bridgeProgressToIsland)) {
                        return@hookSafe false
                    }
                    val sbn = chain.getArg(0) as? StatusBarNotification ?: return@hookSafe false
                    if (qualifiesForIslandProgressBridge(sbn)) {
                        runCatching { sbn.notification?.extras?.putBoolean(EXTRA_BRIDGED_PROMOTED, true) }
                        true
                    } else {
                        false
                    }
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(
                promotedCls,
                "updatePromotedNotificationBundle",
                Context::class.java,
                Bundle::class.java,
                StatusBarNotification::class.java,
                Boolean::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${HOOK_PREFIX}_update_promoted_bundle", m) { chain ->
                    if (!(config.moduleEnabled && config.system.island4.bridgeProgressToIsland)) {
                        return@hookSafe chain.proceed()
                    }
                    val bundle = chain.getArg(1) as? Bundle
                    val sbn = chain.getArg(2) as? StatusBarNotification
                    var injectedCriticalText = false
                    if (bundle != null && sbn != null) {
                        val existingCritical = bundle.getCharSequence(EXTRA_SHORT_CRITICAL_TEXT)?.toString()
                        if (existingCritical.isNullOrBlank()) {
                            val synthesized = buildCapsuleRightStatusText(bundle)
                            if (synthesized != null) {
                                bundle.putString(EXTRA_SHORT_CRITICAL_TEXT, synthesized)
                                injectedCriticalText = true
                            }
                        } else {
                            // Sanitize quotes/newlines because getLiveUpdateJsonString concatenates raw JSON
                            val safe = sanitizeJsonInlineText(existingCritical)
                            if (safe != existingCritical) {
                                bundle.putString(EXTRA_SHORT_CRITICAL_TEXT, safe)
                            }
                        }
                    }
                    try {
                        chain.proceed()
                    } catch (_: Throwable) {
                        // Guard against custom notifications where Builder.recoverBuilder().createBigContentView() is null
                        bundle?.remove("miui.focus.param.custom")
                        bundle?.remove("miui.focus.pics")
                        null
                    } finally {
                        if (injectedCriticalText) {
                            bundle?.remove(EXTRA_SHORT_CRITICAL_TEXT)
                        }
                    }
                }?.let { handles.add(it) }
            }
        }

        val pluginNotifSettingsCls = ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.notification.NotificationSettingsManager"
        )
        if (pluginNotifSettingsCls != null) {
            ReflectHelper.findMethodByNameOrR8(
                pluginNotifSettingsCls,
                "isDynamicIslandLiveUpdateBlackList",
                1
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${HOOK_PREFIX}_live_update_bl", m) { chain ->
                    if (config.moduleEnabled &&
                        (config.system.island4.bridgeProgressToIsland ||
                            config.system.island4.unlockAiNotifSummaryAndFocus)
                    ) {
                        false
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodByNameOrR8(pluginNotifSettingsCls, "canShowFocus", 1)?.let { m ->
                ReflectHelper.hookSafe(module, "${HOOK_PREFIX}_plugin_can_show_focus", m) { chain ->
                    val orig = chain.proceed() as? Boolean ?: false
                    if (orig) return@hookSafe true
                    if (config.moduleEnabled && config.system.island4.unlockAiNotifSummaryAndFocus) {
                        true
                    } else {
                        false
                    }
                }?.let { handles.add(it) }
            }
        }

        val focusNotifUtilsCls = ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.notification.focus.FocusNotifUtils"
        )
        if (focusNotifUtilsCls != null) {
            ReflectHelper.findMethodExactOrR8(
                focusNotifUtilsCls,
                "canShowFocus",
                Context::class.java,
                String::class.java,
                StatusBarNotification::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${HOOK_PREFIX}_focus_utils_can_show", m) { chain ->
                    val orig = chain.proceed() as? Boolean ?: false
                    if (orig) return@hookSafe true
                    if (!config.moduleEnabled) return@hookSafe false
                    if (config.system.island4.unlockAiNotifSummaryAndFocus) {
                        return@hookSafe true
                    }
                    if (config.system.island4.bridgeProgressToIsland) {
                        val sbn = chain.getArg(2) as? StatusBarNotification
                        if (sbn != null && qualifiesForIslandProgressBridge(sbn)) {
                            return@hookSafe true
                        }
                    }
                    false
                }?.let { handles.add(it) }
            }
        }
    }

    /**
     * 2. Enhance Super Island 4.0 gestures & pull-down mini-window support:
     *    - `miui.systemui.notification.NotificationSettingsManager`:
     *      `isDynamicIslandMiniWindowBlackList(String) -> false`, `mediaIslandSupportMiniWindow(String) -> true`
     *    - `miui.systemui.dynamicisland.DynamicIslandUtils`:
     *      `activitySupportFreeform(Context, Intent) -> true` (allows pull-down-to-mini-window on non-resizeable activities),
     *      `isInternationalBuild() -> false` (ensures `DynamicIslandTouchInteractor.performLongClick()` is never disabled).
     *    - `miui.systemui.dynamicisland.window.DynamicMiniWindowDataRepo`:
     *      `getSupport() -> true`.
     */
    private fun installIslandGestureAndMiniWindowHooks(
        module: XposedModule,
        pluginCl: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val pluginNotifSettingsCls = ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.notification.NotificationSettingsManager"
        )
        if (pluginNotifSettingsCls != null) {
            ReflectHelper.findMethodByNameOrR8(
                pluginNotifSettingsCls,
                "isDynamicIslandMiniWindowBlackList",
                1
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${HOOK_PREFIX}_gesture_mw_bl", m) { chain ->
                    if (config.moduleEnabled && config.system.island4.enhanceIslandGestures) {
                        false
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodByNameOrR8(
                pluginNotifSettingsCls,
                "mediaIslandSupportMiniWindow",
                1
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${HOOK_PREFIX}_gesture_media_mw", m) { chain ->
                    if (config.moduleEnabled && config.system.island4.enhanceIslandGestures) {
                        true
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        val islandUtilsCls = ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.dynamicisland.DynamicIslandUtils"
        )
        if (islandUtilsCls != null) {
            ReflectHelper.findMethodExactOrR8(
                islandUtilsCls,
                "activitySupportFreeform",
                Context::class.java,
                Intent::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${HOOK_PREFIX}_activity_support_freeform", m) { chain ->
                    if (config.moduleEnabled && config.system.island4.enhanceIslandGestures) {
                        true
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(islandUtilsCls, "isInternationalBuild")?.let { m ->
                ReflectHelper.hookSafe(module, "${HOOK_PREFIX}_island_not_intl", m) { chain ->
                    if (config.moduleEnabled && config.system.island4.enhanceIslandGestures) {
                        false
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        val mwRepoCls = ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.dynamicisland.window.DynamicMiniWindowDataRepo"
        )
        if (mwRepoCls != null) {
            ReflectHelper.findMethodExactOrR8(mwRepoCls, "getSupport")?.let { m ->
                ReflectHelper.hookSafe(module, "${HOOK_PREFIX}_mw_repo_support", m) { chain ->
                    if (config.moduleEnabled && config.system.island4.enhanceIslandGestures) {
                        true
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }
    }

    /**
     * 3. Lockscreen / Brightness UI Flashlight Auto-On (`island4.lockscreenFlashlightAutoOn`):
     *    - `miui.systemui.flashlight.MiFlashlightController.onStart()`:
     *      when the 3D flashlight brightness UI opens while the torch is currently OFF
     *      (`ToggleChangeReceiver.Companion.isTorchOn(context) == false`), automatically lights up
     *      the torch via `miFlashlightManager.asyncOperate(true, null)` while respecting Xiaomi 17 Pro's
     *      SuperFlash 50% initial safety cap (`isSupportSuperFlash()` -> `saveLogicStrength(0.5f)`).
     */
    private fun installFlashlightAutoOnHooks(
        module: XposedModule,
        pluginCl: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val flashlightCtrlCls = ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.flashlight.MiFlashlightController"
        ) ?: return
        val toggleReceiverCls = ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.flashlight.ToggleChangeReceiver"
        )

        ReflectHelper.findMethodExactOrR8(flashlightCtrlCls, "onStart")?.let { m ->
            ReflectHelper.hookAfter(module, "${HOOK_PREFIX}_flashlight_auto_on", m) { chain, _ ->
                if (!(config.moduleEnabled && config.system.island4.lockscreenFlashlightAutoOn)) {
                    return@hookAfter
                }
                val ctrl = chain.thisObject ?: return@hookAfter
                val ctx = ReflectHelper.getFieldValue<Context>(ctrl, "context") ?: return@hookAfter
                val mgr = ReflectHelper.getFieldValue<Any>(ctrl, "miFlashlightManager") ?: return@hookAfter
                val handler = ReflectHelper.getFieldValue<Handler>(ctrl, "mainHandler")
                    ?: Handler(Looper.getMainLooper())

                // Delay 90ms so MiFlashlightController.onStart()'s coroutine registers its torch callback first,
                // ensuring the 3D flashlight beam and seekbar animate smoothly into the ON state.
                handler.postDelayed({
                    runCatching {
                        if (!(config.moduleEnabled && config.system.island4.lockscreenFlashlightAutoOn)) {
                            return@runCatching
                        }
                        val switchStatus = ReflectHelper.invokeMethod(ctrl, "getSwitchStatus") as? Boolean
                        if (switchStatus == true) return@runCatching

                        if (toggleReceiverCls != null) {
                            val companion = ReflectHelper.getStaticFieldValue<Any>(toggleReceiverCls, "Companion")
                            val torchOn = ReflectHelper.invokeMethod(companion, "isTorchOn", ctx) as? Boolean
                            if (torchOn == true) return@runCatching
                        }

                        val supportSuperFlash =
                            ReflectHelper.invokeMethod(ctrl, "isSupportSuperFlash") as? Boolean ?: false
                        if (supportSuperFlash) {
                            val strength = ReflectHelper.invokeMethod(mgr, "getLogicStrength") as? Float ?: 0.5f
                            if (strength > 0.5f || strength <= 0.0f) {
                                ReflectHelper.invokeMethod(mgr, "saveLogicStrength", 0.5f)
                            }
                        }

                        ReflectHelper.invokeMethod(mgr, "asyncOperate", true, null)
                    }
                }, 90L)
            }?.let { handles.add(it) }
        }
    }

    private fun qualifiesForIslandProgressBridge(sbn: StatusBarNotification): Boolean {
        val notif = runCatching { sbn.notification }.getOrNull() ?: return false
        if ((notif.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return false
        // Skip legacy custom-RemoteViews notifications where Builder.recoverBuilder().createBigContentView() may be null
        @Suppress("DEPRECATION")
        if (notif.contentView != null && notif.bigContentView != null) return false

        val extras = notif.extras ?: return false
        if (extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return false

        // Keep previously bridged notifications promoted across progress updates (e.g. 68% -> 69%)
        if (extras.getBoolean(EXTRA_BRIDGED_PROMOTED, false) ||
            extras.getBoolean("miui.focus.isPromoted", false)
        ) {
            return true
        }

        // Do not overwrite notifications that already carry native Xiaomi Focus parameters
        if (extras.containsKey("miui.focus.param") || extras.containsKey("miui.focus.rv")) {
            return false
        }

        val hasSmallIcon = notif.smallIcon != null || @Suppress("DEPRECATION") (notif.icon != 0)
        if (!hasSmallIcon) return false
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        if (title.isNullOrBlank()) return false

        val maxProgress = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        val indeterminate = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)
        val hasSegments = extras.containsKey(EXTRA_PROGRESS_SEGMENTS)
        val hasShortCritical = !extras.getCharSequence(EXTRA_SHORT_CRITICAL_TEXT).isNullOrBlank()
        if (maxProgress > 0 || indeterminate || hasSegments || hasShortCritical) {
            return true
        }

        val isOngoing = (notif.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE)) != 0
        if (!isOngoing) return false

        val hasChronometer = extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false)
        if (hasChronometer) return true

        return when (notif.category) {
            Notification.CATEGORY_PROGRESS,
            Notification.CATEGORY_TRANSPORT,
            Notification.CATEGORY_NAVIGATION,
            Notification.CATEGORY_STOPWATCH,
            Notification.CATEGORY_ALARM,
            Notification.CATEGORY_CALL -> true
            else -> false
        }
    }

    private fun buildCapsuleRightStatusText(extras: Bundle): String? {
        val max = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        val indeterminate = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)
        if (max > 0 && !indeterminate) {
            val cur = extras.getInt(Notification.EXTRA_PROGRESS, 0).coerceAtLeast(0)
            val pct = ((cur.toLong() * 100L) / max.toLong()).coerceIn(0L, 100L)
            return "${pct}%"
        }
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim()
        if (!subText.isNullOrEmpty() && subText.length <= 8) {
            return sanitizeJsonInlineText(subText)
        }
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()
        if (!title.isNullOrEmpty()) {
            val clipped = if (title.length > 8) title.substring(0, 8) else title
            return sanitizeJsonInlineText(clipped)
        }
        return null
    }

    private fun sanitizeJsonInlineText(raw: String): String {
        return buildString(raw.length) {
            for (ch in raw) {
                when (ch) {
                    '"', '\\', '\n', '\r', '\t' -> append(' ')
                    else -> append(ch)
                }
            }
        }.trim()
    }
}
