package com.eggfine.hypergo.hook.rules.security

import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Message
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * Privacy & UI customization strategy for HyperOS 4 Security Center (`com.miui.securitycenter`).
 *
 * Verified against HyperOS 4.0.6.0 `com.miui.securitycenter.apk`:
 * - `com.xiaomi.security.xsof.frauddetection.provider.FraudDetectionProvider.insert(Uri, ContentValues)`
 * - `com.xiaomi.security.xsof.frauddetection.service.MiFraudDetectionService.onCreate()`
 * - `com.xiaomi.security.xsof.MiSafetyDetectService` & `$MiSafetyDetectImpl`
 * - `com.xiaomi.security.xsof.XSOFProvider.call(String, String, Bundle)`
 * - `com.miui.antifraud.AntiFraudReceiver.onReceive(Context, Intent)`
 * - `com.miui.antifraud.PayActivityMonitorService.onStartCommand(Intent, int, int)`
 * - `com.miui.permcenter.privacymanager.{InterceptBaseFragment,InterceptPermissionFragment}.g0()I`
 * - `com.miui.permcenter.install.AdbInputApplyActivity` & `$a`
 * - `com.miui.appmanager.fragment.ApplicationsDetailsFragment.onCreateOptionsMenu(Menu, MenuInflater)`
 * - `privacy_screen_share_*` notification with `miui.focus.*` extras, posted by `rf.h` / `rf.i`
 * - `zi.z.j()Z`, `com.miui.networkassistant.monitor.RiskAppNetworkMonitor`
 */
class SecurityCenterHookStrategy : HookStrategy {
    override val id: String = "security_center_privacy_and_ui"
    override val targetPackage: String = "com.miui.securitycenter"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        val sec = config.system.security
        return config.moduleEnabled && (
            sec.blockXsofFraudDb ||
                sec.blockXsofSensorMonitor ||
                sec.denyXsofExternalQuery ||
                sec.blockPayAndAntiFraudMonitor ||
                sec.skipHighRiskCountdown ||
                sec.blockMalwareAppNotification ||
                sec.removeAppInfoReportButton ||
                sec.hideScreenShareIsland
            )
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        val cfg = config.system.security

        // 0. Keep "Screen sharing" off HyperIsland
        if (cfg.hideScreenShareIsland) {
            ReflectHelper.findMethodExactOrR8(
                NotificationManager::class.java,
                "notify",
                String::class.java,
                Int::class.javaPrimitiveType!!,
                Notification::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_screen_share_island", m) { chain ->
                    val notification = chain.getArg(2) as? Notification
                    val plain = if (config.moduleEnabled && config.system.security.hideScreenShareIsland) {
                        notification?.let { plainScreenShareNotification(chain.thisObject, it) }
                    } else {
                        null
                    }
                    if (plain != null) {
                        chain.proceed(arrayOf(chain.getArg(0), chain.getArg(1), plain))
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        // 1. Local XSOF provider insert opt-out
        if (cfg.blockXsofFraudDb) {
            ReflectHelper.loadClassOrNull(
                classLoader,
                "com.xiaomi.security.xsof.frauddetection.provider.FraudDetectionProvider"
            )?.let { cls ->
                ReflectHelper.findMethodExactOrR8(cls, "insert", Uri::class.java, ContentValues::class.java)?.let { m ->
                    if (!m.returnType.isPrimitive) {
                        ReflectHelper.hookSafe(module, "${id}_xsof_db_insert", m) { chain ->
                            if (config.moduleEnabled && config.system.security.blockXsofFraudDb) {
                                null
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
                }
            }
        }

        // 2. Pause background observer service
        if (cfg.blockXsofSensorMonitor) {
            ReflectHelper.loadClassOrNull(
                classLoader,
                "com.xiaomi.security.xsof.frauddetection.service.MiFraudDetectionService"
            )?.let { cls ->
                ReflectHelper.findMethodExactOrR8(cls, "onCreate")?.let { m ->
                    if (m.returnType == Void.TYPE) {
                        ReflectHelper.hookSafe(module, "${id}_xsof_service_create", m) { chain ->
                            if (config.moduleEnabled && config.system.security.blockXsofSensorMonitor) {
                                null
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
                }
            }
        }

        // 3. Return neutral status for external XSOF IPC queries
        if (cfg.denyXsofExternalQuery) {
            ReflectHelper.loadClassOrNull(
                classLoader,
                "com.xiaomi.security.xsof.MiSafetyDetectService\$MiSafetyDetectImpl"
            )?.let { cls ->
                ReflectHelper.findMethodExactOrR8(
                    cls,
                    "p",
                    Int::class.javaPrimitiveType!!,
                    String::class.java
                )?.let { m ->
                    if (m.returnType == Boolean::class.javaPrimitiveType) {
                        ReflectHelper.hookSafe(module, "${id}_xsof_impl_p", m) { chain ->
                            if (config.moduleEnabled && config.system.security.denyXsofExternalQuery) {
                                false
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
                }
            }
            ReflectHelper.loadClassOrNull(classLoader, "com.xiaomi.security.xsof.MiSafetyDetectService")?.let { cls ->
                ReflectHelper.findMethodExactOrR8(
                    cls,
                    "g",
                    String::class.java,
                    String::class.java,
                    String::class.java
                )?.let { m ->
                    if (m.returnType == Int::class.javaPrimitiveType) {
                        ReflectHelper.hookSafe(module, "${id}_xsof_svc_g", m) { chain ->
                            if (config.moduleEnabled && config.system.security.denyXsofExternalQuery) {
                                1001
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
                }
            }
            ReflectHelper.loadClassOrNull(classLoader, "com.xiaomi.security.xsof.XSOFProvider")?.let { cls ->
                ReflectHelper.findMethodExactOrR8(
                    cls,
                    "call",
                    String::class.java,
                    String::class.java,
                    Bundle::class.java
                )?.let { m ->
                    if (m.returnType == Bundle::class.java) {
                        ReflectHelper.hookSafe(module, "${id}_xsof_provider_call", m) { chain ->
                            if (config.moduleEnabled && config.system.security.denyXsofExternalQuery) {
                                Bundle()
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
                }
            }
        }

        // 4. Disable foreground activity listener & receiver
        if (cfg.blockPayAndAntiFraudMonitor) {
            ReflectHelper.loadClassOrNull(classLoader, "com.miui.antifraud.AntiFraudReceiver")?.let { cls ->
                ReflectHelper.findMethodExactOrR8(cls, "onReceive", Context::class.java, Intent::class.java)?.let { m ->
                    if (m.returnType == Void.TYPE) {
                        ReflectHelper.hookSafe(module, "${id}_af_receiver", m) { chain ->
                            if (config.moduleEnabled && config.system.security.blockPayAndAntiFraudMonitor) {
                                null
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
                }
            }
            ReflectHelper.loadClassOrNull(classLoader, "com.miui.antifraud.PayActivityMonitorService")?.let { cls ->
                ReflectHelper.findMethodExactOrR8(
                    cls,
                    "onStartCommand",
                    Intent::class.java,
                    Int::class.javaPrimitiveType!!,
                    Int::class.javaPrimitiveType!!
                )?.let { m ->
                    if (m.returnType == Int::class.javaPrimitiveType) {
                        ReflectHelper.hookSafe(module, "${id}_pay_monitor", m) { chain ->
                            if (config.moduleEnabled && config.system.security.blockPayAndAntiFraudMonitor) {
                                Service.START_NOT_STICKY
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
                }
            }
        }

        // 5. Skip confirmation dialog wait timer (5s/10s)
        if (cfg.skipHighRiskCountdown) {
            for (clsName in listOf(
                "com.miui.permcenter.privacymanager.InterceptBaseFragment",
                "com.miui.permcenter.privacymanager.InterceptPermissionFragment"
            )) {
                ReflectHelper.loadClassOrNull(classLoader, clsName)?.let { cls ->
                    // Returning -1 satisfies both `initData()` (<= 0) and `InterceptBaseFragment$b.c()` (< 0)
                    // so no 1000ms delayed Handler message is posted.
                    ReflectHelper.findMethodExactOrR8(cls, "g0")?.let { m ->
                        if (m.returnType == Int::class.javaPrimitiveType) {
                            ReflectHelper.hookSafe(module, "${id}_countdown_${cls.simpleName}", m) { chain ->
                                if (config.moduleEnabled && config.system.security.skipHighRiskCountdown) {
                                    -1
                                } else {
                                    chain.proceed()
                                }
                            }?.let { handles.add(it) }
                        }
                    }
                }
            }

            ReflectHelper.loadClassOrNull(
                classLoader,
                "com.miui.permcenter.privacymanager.InterceptPermissionFragment"
            )?.let { cls ->
                ReflectHelper.findMethodExactOrR8(cls, "i0", View::class.java)?.let { m ->
                    ReflectHelper.hookAfter(module, "${id}_intercept_perm_view", m) { chain, _ ->
                        if (!config.moduleEnabled || !config.system.security.skipHighRiskCountdown) return@hookAfter
                        enableInterceptFragmentControls(chain.thisObject)
                    }?.let { handles.add(it) }
                }
                ReflectHelper.findMethodExactOrR8(cls, "initData")?.let { m ->
                    ReflectHelper.hookAfter(module, "${id}_intercept_perm_init", m) { chain, _ ->
                        if (!config.moduleEnabled || !config.system.security.skipHighRiskCountdown) return@hookAfter
                        enableInterceptFragmentControls(chain.thisObject)
                    }?.let { handles.add(it) }
                }
            }

            // Multi-step 5s countdowns in AdbInputApplyActivity (button `e`) and RootApplyActivity (button `c`)
            val multiStepTargets = listOf(
                "com.miui.permcenter.install.AdbInputApplyActivity" to "e",
                "com.miui.permcenter.root.RootApplyActivity" to "c"
            )
            for ((actClsName, btnField) in multiStepTargets) {
                val cls = ReflectHelper.loadClassOrNull(classLoader, actClsName) ?: continue
                ReflectHelper.findMethodExactOrR8(cls, "onCreate", Bundle::class.java)?.let { m ->
                    ReflectHelper.hookAfter(module, "${id}_${cls.simpleName}_create", m) { chain, _ ->
                        if (!config.moduleEnabled || !config.system.security.skipHighRiskCountdown) return@hookAfter
                        finishStepCountdownImmediately(chain.thisObject, btnField)
                    }?.let { handles.add(it) }
                }
                ReflectHelper.findMethodExactOrR8(cls, "onClick", View::class.java)?.let { m ->
                    ReflectHelper.hookAfter(module, "${id}_${cls.simpleName}_click", m) { chain, _ ->
                        if (!config.moduleEnabled || !config.system.security.skipHighRiskCountdown) return@hookAfter
                        finishStepCountdownImmediately(chain.thisObject, btnField)
                    }?.let { handles.add(it) }
                }
            }
        }

        // 6. Suppress warning banner notification & network blocklist sync
        if (cfg.blockMalwareAppNotification) {
            ReflectHelper.loadClassOrNull(classLoader, "zi.z")?.let { cls ->
                ReflectHelper.findMethodExactOrR8(cls, "j")?.let { m ->
                    if (m.returnType == Boolean::class.javaPrimitiveType) {
                        ReflectHelper.hookSafe(module, "${id}_risk_warn_pref", m) { chain ->
                            if (config.moduleEnabled && config.system.security.blockMalwareAppNotification) {
                                false
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
                }
            }
            ReflectHelper.loadClassOrNull(
                classLoader,
                "com.miui.networkassistant.monitor.RiskAppNetworkMonitor"
            )?.let { cls ->
                for (name in listOf("handleCommand", "requestBlockList")) {
                    ReflectHelper.findAllMethodsByNameOrR8(cls, name)
                        .filter { it.returnType == Void.TYPE }
                        .forEach { m ->
                            ReflectHelper.hookSafe(module, "${id}_risk_net_$name", m) { chain ->
                                if (config.moduleEnabled && config.system.security.blockMalwareAppNotification) {
                                    null
                                } else {
                                    chain.proceed()
                                }
                            }?.let { handles.add(it) }
                        }
                }
                ReflectHelper.findMethodExactOrR8(cls, "isInBlockList", String::class.java)?.let { m ->
                    if (m.returnType == Boolean::class.javaPrimitiveType) {
                        ReflectHelper.hookSafe(module, "${id}_risk_net_in_block", m) { chain ->
                            if (config.moduleEnabled && config.system.security.blockMalwareAppNotification) {
                                false
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
                }
            }
            ReflectHelper.findAllMethodsByNameOrR8(NotificationManager::class.java, "notify")
                .filter { it.returnType == Void.TYPE }
                .forEach { m ->
                    ReflectHelper.hookSafe(module, "${id}_notif_filter_${m.parameterCount}", m) { chain ->
                        if (config.moduleEnabled && config.system.security.blockMalwareAppNotification) {
                            val notif = chain.args.firstOrNull { it is Notification } as? Notification
                            if (notif != null && isAppWarningNotification(notif)) {
                                return@hookSafe null
                            }
                        }
                        chain.proceed()
                    }?.let { handles.add(it) }
                }
        }

        // 7. Hide report action menu item in App Details screen
        if (cfg.removeAppInfoReportButton) {
            ReflectHelper.loadClassOrNull(
                classLoader,
                "com.miui.appmanager.fragment.ApplicationsDetailsFragment"
            )?.let { cls ->
                ReflectHelper.findMethodExactOrR8(
                    cls,
                    "onCreateOptionsMenu",
                    Menu::class.java,
                    MenuInflater::class.java
                )?.let { m ->
                    ReflectHelper.hookAfter(module, "${id}_hide_report_menu", m) { chain, _ ->
                        if (!config.moduleEnabled || !config.system.security.removeAppInfoReportButton) return@hookAfter
                        val reportField = ReflectHelper.getFieldValue<MenuItem>(chain.thisObject, "d")
                        reportField?.isVisible = false
                        val menu = chain.getArg(0) as? Menu ?: return@hookAfter
                        for (i in 0 until menu.size()) {
                            val item = menu.getItem(i)
                            val title = item.title?.toString().orEmpty()
                            if (item.itemId == 0x7f0b0117 || title.contains("举报") || title.equals("Report", true)) {
                                item.isVisible = false
                            }
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        return handles
    }

    private fun enableInterceptFragmentControls(fragment: Any?) {
        if (fragment == null) return
        ReflectHelper.getFieldValue<CheckBox>(fragment, "k")?.let { checkBox ->
            ReflectHelper.setFieldValue(fragment, "o", true)
            if (!checkBox.isChecked) {
                checkBox.isChecked = true
            }
        }
        ReflectHelper.getFieldValue<Button>(fragment, "c")?.isEnabled = true
    }

    private fun finishStepCountdownImmediately(activity: Any?, buttonField: String) {
        if (activity == null) return
        val handler = ReflectHelper.getFieldValue<Handler>(activity, "h")
        val btn = ReflectHelper.getFieldValue<Button>(activity, buttonField)
        val remaining = ReflectHelper.getFieldValue<Int>(activity, "g") ?: 0
        if (handler != null && (remaining > 0 || handler.hasMessages(100) || btn?.isEnabled == false)) {
            handler.removeMessages(100)
            ReflectHelper.setFieldValue(activity, "g", 1)
            runCatching {
                handler.handleMessage(Message.obtain(handler, 100))
            }.onFailure {
                ReflectHelper.setFieldValue(activity, "g", 0)
                btn?.isEnabled = true
            }
        }
    }

    private fun isAppWarningNotification(notification: Notification): Boolean {
        val extras = notification.extras ?: return false
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val merged = "$title $text"
        return merged.contains("恶意应用") ||
            merged.contains("风险应用") ||
            merged.contains("危险应用") ||
            merged.contains("高危应用")
    }

    /**
     * The screen sharing notification without the data that puts it on HyperIsland, or null for any
     * other notification. It stays in the notification shade with its button to stop sharing.
     */
    private fun plainScreenShareNotification(manager: Any?, source: Notification): Notification? {
        if (!source.extras.containsKey(FOCUS_PARAM)) return null
        val context = ReflectHelper.getFieldValue<Context>(manager, "mContext") ?: return null
        val title = source.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: return null
        val isScreenShare = SCREEN_SHARE_TITLES.any { name ->
            val resId = context.resources.getIdentifier(name, "string", "com.miui.securitycenter")
            resId != 0 && context.getString(resId) == title
        }
        if (!isScreenShare) return null

        val stopAction = source.extras.getBundle("miui.focus.actions")
            ?.getParcelable("miui.focus.action_stop", Notification.Action::class.java)
        val plain = source.clone()
        plain.extras.keySet().filter { it.startsWith("miui.focus.") }.forEach(plain.extras::remove)
        return Notification.Builder.recoverBuilder(context, plain)
            .apply { if (stopAction != null) addAction(stopAction) }
            // The channel is a high priority one: without this it would pop up as a banner instead.
            .setGroup("hypergo_screen_share")
            .setGroupAlertBehavior(Notification.GROUP_ALERT_SUMMARY)
            .setOnlyAlertOnce(true)
            .build()
    }

    private companion object {
        const val FOCUS_PARAM = "miui.focus.param"

        val SCREEN_SHARE_TITLES = listOf(
            "privacy_screen_share_notification_title",
            "privacy_screen_share_notification_protect_title",
            "privacy_screen_share_v2_notification_title",
            "privacy_screen_share_v2_notification_protect_title"
        )
    }
}
