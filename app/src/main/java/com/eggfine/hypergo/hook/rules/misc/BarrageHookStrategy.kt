package com.eggfine.hypergo.hook.rules.misc

import android.content.ContentResolver
import android.content.Context
import android.provider.Settings
import android.service.notification.StatusBarNotification
import android.view.View
import android.view.WindowManager
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Method

/**
 * 2. Mi Barrage (`com.xiaomi.barrage` 3.0.0.260609) global scene unlock, touch pass-through & custom text length.
 */
class BarrageHookStrategy : HookStrategy {
    override val id: String = "util_barrage_enhance"
    override val targetPackage: String = "com.xiaomi.barrage"
    override val matchAllSubProcesses: Boolean = true

    private val pendingNotifFullText = ThreadLocal<String>()
    private val pendingSendFullText = ThreadLocal<String>()
    private val recentNotifCache = object : LinkedHashMap<String, Long>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean = size > 128
    }

    override fun isEnabled(config: HookConfigStore): Boolean {
        val u = config.system.utilitiesIme
        return config.moduleEnabled && (u.barrageUnlockAllApps || u.barrageNonClickable || u.barrageMaxLength > 0)
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        // 1. Spoof gb_boosting & gb_bullet_chat inside com.xiaomi.barrage so global barrage works outside Game Turbo
        ReflectHelper.loadClassOrNull(classLoader, "android.provider.Settings\$Secure")?.let { secCls ->
            ReflectHelper.findAllMethodsByNameOrR8(secCls, "getInt")
                .filter {
                    it.parameterCount in 2..3 &&
                        it.parameterTypes[0] == ContentResolver::class.java &&
                        it.parameterTypes[1] == String::class.java &&
                        it.returnType == Int::class.javaPrimitiveType
                }
                .forEachIndexed { idx, m ->
                    ReflectHelper.hookSafe(module, "${id}_sec_getint_$idx", m) { chain ->
                        if (config.moduleEnabled && config.system.utilitiesIme.barrageUnlockAllApps) {
                            val key = chain.getArg(1) as? String
                            if (key == "gb_boosting" || key == "gb_bullet_chat") {
                                return@hookSafe 1
                            }
                        }
                        chain.proceed()
                    }?.let { handles.add(it) }
                }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.barrage.settings.BarrageSettingsPreferences"
        )?.let { prefCls ->
            ReflectHelper.findMethodExactOrR8(prefCls, "isSupportPackageOpened", Context::class.java, String::class.java)
                ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
                ?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_pkg_opened", m) { chain ->
                        if (config.moduleEnabled && config.system.utilitiesIme.barrageUnlockAllApps) {
                            true
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            ReflectHelper.findMethodExactOrR8(prefCls, "getGameSceneSwitchOpened", Context::class.java)
                ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
                ?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_game_switch_opened", m) { chain ->
                        if (config.moduleEnabled && config.system.utilitiesIme.barrageUnlockAllApps) {
                            true
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
        }

        // 2. NotificationMonitorService: unlock all app packages & activate overlay scene on demand
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.barrage.service.NotificationMonitorService",
            module
        )?.let { svcCls ->
            for (lifecycle in listOf("onCreate", "onListenerConnected")) {
                ReflectHelper.findMethodExactOrR8(svcCls, lifecycle)?.let { m ->
                    ReflectHelper.hookAfter(module, "${id}_svc_$lifecycle", m) { chain, _ ->
                        if (config.moduleEnabled && config.system.utilitiesIme.barrageUnlockAllApps) {
                            ensureBarrageSceneActive(chain.thisObject)
                        }
                    }?.let { handles.add(it) }
                }
            }

            ReflectHelper.findMethodExactOrR8(
                svcCls,
                "filterNotification",
                StatusBarNotification::class.java
            )?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_filter_notif", m) { chain ->
                    if (!config.moduleEnabled || !config.system.utilitiesIme.barrageUnlockAllApps) {
                        return@hookSafe chain.proceed()
                    }
                    val svc = chain.thisObject
                    val sbn = chain.getArg(0) as? StatusBarNotification ?: return@hookSafe chain.proceed()
                    val pkg = sbn.packageName?.trim().orEmpty()
                    if (pkg.isEmpty() || pkg == "android" || pkg == "com.android.systemui") {
                        return@hookSafe chain.proceed()
                    }

                    ensureBarrageSceneActive(svc)
                    @Suppress("UNCHECKED_CAST")
                    val pkgList = ReflectHelper.getStaticFieldValue<MutableList<String>>(svcCls, "mBarragePackageList")
                    if (pkgList != null && !pkgList.contains(pkg)) {
                        runCatching { pkgList.add(pkg) }
                    }

                    val filteredOut = chain.proceed() as? Boolean ?: true
                    if (!filteredOut && isDuplicateBarrageNotification(sbn)) {
                        return@hookSafe true
                    }
                    filteredOut
                }?.let { handles.add(it) }
            }
        }

        // 3. Non-clickable barrage overlay (FLAG_NOT_TOUCHABLE + ComputeInternalInsetsHandler short-circuit)
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.barrage.utils.BarrageWindowUtils\$ComputeInternalInsetsHandler"
        )?.let { handlerCls ->
            ReflectHelper.findMethodByNameOrR8(handlerCls, "invoke", 3)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_insets_non_clickable", m) { chain ->
                    if (!config.moduleEnabled || !config.system.utilitiesIme.barrageNonClickable) {
                        return@hookSafe chain.proceed()
                    }
                    val invokedMethod = chain.getArg(1) as? Method
                    if (invokedMethod?.name == "onComputeInternalInsets") {
                        val outer = ReflectHelper.getFieldValue<Any>(chain.thisObject, "this\$0")
                        applyNonTouchableFlags(outer)
                        return@hookSafe null
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 4. Custom barrage text truncation length (16..120 chars; 0 = system default 11/31)
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.barrage.utils.BarrageWindowUtils",
            module
        )?.let { winCls ->
            ReflectHelper.findMethodExactOrR8(
                winCls,
                "addBarrageNotification",
                StatusBarNotification::class.java,
                Boolean::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_add_notif_len", m) { chain ->
                    val maxLen = config.system.utilitiesIme.barrageMaxLength
                    if (!config.moduleEnabled || maxLen <= 0) {
                        return@hookSafe chain.proceed()
                    }
                    val sbn = chain.getArg(0) as? StatusBarNotification
                    val custom = buildCustomNotificationText(chain.thisObject, sbn, maxLen.coerceIn(16, 120))
                    if (custom != null) {
                        pendingNotifFullText.set(custom)
                    }
                    try {
                        chain.proceed()
                    } finally {
                        pendingNotifFullText.remove()
                    }
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodByNameOrR8(winCls, "createSpannable", 2)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_create_spannable_len", m) { chain ->
                    val overrideText = pendingNotifFullText.get()
                    if (config.moduleEnabled && config.system.utilitiesIme.barrageMaxLength > 0 && overrideText != null) {
                        chain.proceed(arrayOf(chain.getArg(0), overrideText))
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(
                winCls,
                "sendBarrage",
                String::class.java,
                Boolean::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_send_barrage_len", m) { chain ->
                    val maxLen = config.system.utilitiesIme.barrageMaxLength
                    val raw = chain.getArg(0) as? String
                    if (!config.moduleEnabled || maxLen <= 0 || raw == null) {
                        return@hookSafe chain.proceed()
                    }
                    pendingSendFullText.set(truncateBarrageLine(raw, maxLen.coerceIn(16, 120)))
                    try {
                        chain.proceed()
                    } finally {
                        pendingSendFullText.remove()
                    }
                }?.let { handles.add(it) }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.barrage.manager.BarrageShowManager"
        )?.let { mgrCls ->
            ReflectHelper.findMethodByNameOrR8(mgrCls, "addDanmu", 1)?.let { m ->
                ReflectHelper.hookBefore(module, "${id}_add_danmu_len", m) { chain ->
                    if (!config.moduleEnabled || config.system.utilitiesIme.barrageMaxLength <= 0) return@hookBefore
                    val danmu = chain.getArg(0) ?: return@hookBefore
                    pendingNotifFullText.get()?.let { notifText ->
                        ReflectHelper.setFieldValue(danmu, "barrageMsg", notifText)
                    }
                    pendingSendFullText.get()?.let { sendText ->
                        if (ReflectHelper.getFieldValue<Any>(danmu, "barrageDrawable") == null) {
                            ReflectHelper.setFieldValue(danmu, "text", sendText)
                        }
                    }
                }?.let { handles.add(it) }
            }
        }

        return handles
    }

    private fun ensureBarrageSceneActive(svc: Any?) {
        if (svc == null) return
        val inGame = ReflectHelper.getFieldValue<Boolean>(svc, "isInGame") == true
        val inVideo = ReflectHelper.getFieldValue<Boolean>(svc, "isInVideo") == true
        val winUtils = ReflectHelper.getFieldValue<Any>(svc, "mBarrageWindowUtils")
        val hasAddView = ReflectHelper.getFieldValue<Boolean>(winUtils, "hasAddView") == true
        if (!inGame && !inVideo) {
            ReflectHelper.invokeMethod(svc, "enterGameScene")
        } else if (!hasAddView) {
            ReflectHelper.invokeMethod(svc, "addBarrageView")
        }
    }

    private fun isDuplicateBarrageNotification(sbn: StatusBarNotification): Boolean {
        val extras = sbn.notification?.extras ?: return false
        val title = extras.getCharSequence("android.title")?.toString().orEmpty()
        val text = extras.getCharSequence("android.text")?.toString().orEmpty()
        val sig = "${sbn.packageName}|${sbn.id}|$title|$text"
        val now = System.currentTimeMillis()
        synchronized(recentNotifCache) {
            val prev = recentNotifCache[sig]
            recentNotifCache[sig] = now
            return prev != null && (now - prev) < 1500L
        }
    }

    private fun applyNonTouchableFlags(winUtils: Any?) {
        if (winUtils == null) return
        ReflectHelper.setFieldValue(winUtils, "mWindowTouchable", false)
        val lp = ReflectHelper.getFieldValue<WindowManager.LayoutParams>(winUtils, "mWindowParams") ?: return
        if ((lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) == 0) {
            lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            val view = ReflectHelper.getFieldValue<View>(winUtils, "mView")
            val wm = ReflectHelper.getFieldValue<WindowManager>(winUtils, "mWindowManager")
            if (view != null && wm != null) {
                runCatching { wm.updateViewLayout(view, lp) }
            }
        }
    }

    private fun buildCustomNotificationText(
        winUtils: Any?,
        sbn: StatusBarNotification?,
        maxLen: Int
    ): String? {
        val extras = sbn?.notification?.extras ?: return null
        val title = extras.getCharSequence("android.title")?.toString().orEmpty()
        var content = extras.getCharSequence("android.text")?.toString().orEmpty()
        if (title.isEmpty() || content.isEmpty()) return null
        if (sbn.packageName == "com.tencent.mm" && winUtils != null) {
            (ReflectHelper.invokeMethod(winUtils, "cutWeChatMsg", content) as? String)?.let { content = it }
        }
        return truncateBarrageLine("$title: $content", maxLen)
    }

    private fun truncateBarrageLine(raw: String, maxLen: Int): String {
        val singleLine = raw.replace(Regex("(\\r\\n|\\r|\\n|\\n\\r)"), "")
        return if (singleLine.length > maxLen) {
            singleLine.substring(0, maxLen) + "..."
        } else {
            singleLine
        }
    }
}
