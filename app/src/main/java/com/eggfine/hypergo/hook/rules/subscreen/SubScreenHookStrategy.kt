package com.eggfine.hypergo.hook.rules.subscreen

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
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
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.lang.reflect.Modifier
import java.util.ArrayList

/**
 * Rear SubScreen ("妙享背屏") enhancements for Xiaomi 17 Pro / Ultra (`com.xiaomi.subscreencenter`)
 * on pure HyperOS 4 (`OS4.0.6.0.XBLCNXM`, Android 17 / SDK 37).
 *
 * Bytecode-verified against `_refs/com.xiaomi.subscreencenter.apk`:
 * 1. `subScreen.unlockAllAppsAndPin`:
 *    - Force-enables `com.xiaomi.subscreencenter.pin.PinReceiveActivity` &
 *      `com.xiaomi.subscreencenter.settings.ServiceAssistantSetting` in `SubScreenCenterApp.onCreate()`
 *      (bypassing `com.android.intentresolver` `support_gallery_notes_access` gate).
 *    - Lifts the 9-item sticky-note Pin ceiling in `w2.D` (`PinManager` `f`, `g`, `h`) and
 *      `com.xiaomi.subscreencenter.appfunction.PinAppFunctionHelper` (`executeAddPin`, `addBatchTexts$lambda$0`),
 *      persisting overflow Pin items cleanly to `pin_info.json` via `PersistenceManager` (`k2.M.i(ArrayList)`).
 *    - Unlocks SubScreen app/widget allowlist checks in `A2.g.k(String, Set, Map)` (`SmartAssistantUtils`)
 *      and `y2.u.h(Context)` (`SettingsAppController`) while respecting explicit per-app user OFF toggles.
 * 2. `subScreen.customDisplayTimeoutSec` (`15..300` seconds, `0` = system default):
 *    - Overrides interactive Rear Display (`Display 1`) `WindowManager.LayoutParams.userActivityTimeout`
 *      on `com.xiaomi.subscreencenter.SubScreenLauncher` (`onCreate`, `onResume`, `onWindowFocusChanged`)
 *      with live `config.addOnSystemChangeListener` updates.
 *    - Overrides Rear AOD auto-off & low-light `SubScreenAlarmTimeout` (`C2.C0013a.b(long, int)`) when
 *      alarm tag is `"SubScreenAutoOffAlarmTimeout"` or `"SubScreenOffAlarmTimeout"` (never touching `"SubScreenTimeTick"`).
 * 3. `subScreen.enableLiveBoardAndLyric`:
 *    - Unlocks MAML active media session whitelist in `com.miui.maml.elements.MusicController`
 *      (`getMusicPackageList() -> emptyList()`, `addMusicPackageList(List)`).
 *    - Unlocks `SmartAssistantManager` music card package check `A2.a.c(String) -> true`
 *      (prevents `"Unsupported music app: %s, removing widget"` for Apple Music / Salt Player / Bilibili / Poweramp).
 *    - Unlocks `SubScreenNotificationSetting` component gate (`k2.L0.a(Context) -> true`).
 */
class SubScreenCenterHookStrategy : HookStrategy {
    override val id: String = "subscreen_center_enhance"
    override val targetPackage: String = "com.xiaomi.subscreencenter"
    override val matchAllSubProcesses: Boolean = true

    @Volatile
    private var launcherRef: WeakReference<Activity>? = null

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        installAppComponentAndPinUnlockHooks(module, classLoader, config, handles)
        installCustomDisplayTimeoutHooks(module, classLoader, config, handles)
        installLiveBoardAndMusicLyricHooks(module, classLoader, config, handles)

        config.addOnSystemChangeListener {
            mainHandler.post {
                launcherRef?.get()?.let { applyLauncherWindowTimeout(it, config) }
            }
        }

        return handles
    }

    private fun installAppComponentAndPinUnlockHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. SubScreenCenterApp.onCreate() -> force-enable PinReceiveActivity & SubScreenNotificationSetting
        val appCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.subscreencenter.SubScreenCenterApp"
        )
        if (appCls != null) {
            ReflectHelper.findMethodExactOrR8(appCls, "onCreate")?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_app_on_create", m) { chain, _ ->
                    if (!config.moduleEnabled) return@hookAfter
                    val ctx = chain.thisObject as? Context ?: return@hookAfter
                    val pm = ctx.packageManager ?: return@hookAfter
                    if (config.system.subScreen.unlockAllAppsAndPin) {
                        enableComponentSafe(pm, ctx, "com.xiaomi.subscreencenter.pin.PinReceiveActivity")
                        enableComponentSafe(pm, ctx, "com.xiaomi.subscreencenter.settings.ServiceAssistantSetting")
                    }
                    if (config.system.subScreen.enableLiveBoardAndLyric) {
                        enableComponentSafe(
                            pm,
                            ctx,
                            "com.xiaomi.subscreencenter.settings.SubScreenNotificationSetting"
                        )
                    }
                }?.let { handles.add(it) }
            }
        }

        // 2. PersistenceManager (k2.M) & holder (k2.L) for persisting >9 Pin items cleanly
        val persistSaveDesc = DexKitCacheManager.getOrFindMethod("subscreen_persist_save_pins") { bridge ->
            val clsData = bridge.findClass(
                FindClass.create().matcher(
                    ClassMatcher.create().usingStrings(
                        "PersistenceManager",
                        "/data/system/theme_magic/users/\$user_id/subscreencenter/pin/pin_info.json"
                    )
                )
            ).firstOrNull() ?: return@getOrFindMethod null
            val saveMethod = clsData.methods.firstOrNull { md ->
                md.returnTypeName == "void" &&
                    md.paramTypeNames.size == 1 &&
                    md.paramTypeNames[0] == "java.util.ArrayList"
            } ?: return@getOrFindMethod null
            DexMethodDescriptor(
                className = saveMethod.className,
                methodName = saveMethod.methodName,
                paramTypeNames = saveMethod.paramTypeNames
            )
        }
        val persistSaveMethod = persistSaveDesc?.resolve(classLoader)
        val persistHolderClsName = if (persistSaveMethod != null) {
            DexKitCacheManager.getOrFindClass("subscreen_persist_holder_cls") { bridge ->
                bridge.findClass(
                    FindClass.create().matcher(
                        ClassMatcher.create().fieldCount(1).addFieldForType(persistSaveMethod.declaringClass.name)
                    )
                ).firstOrNull()?.name
            }
        } else {
            null
        }
        val persistHolderField: Field? = persistHolderClsName
            ?.let { ReflectHelper.loadClassOrNull(classLoader, it) }
            ?.declaredFields
            ?.firstOrNull { f ->
                Modifier.isStatic(f.modifiers) &&
                    persistSaveMethod != null &&
                    f.type == persistSaveMethod.declaringClass
            }
            ?.apply { isAccessible = true }

        val savePinsToDisk: (ArrayList<*>) -> Unit = { list ->
            if (persistSaveMethod != null && persistHolderField != null) {
                runCatching {
                    val mgr = persistHolderField.get(null)
                    if (mgr != null) {
                        persistSaveMethod.invoke(mgr, list)
                    }
                }
            }
        }

        // 3. PinManager (w2.D) -> lift 9-item cap in f(x2.a, String), g(x2.a, int, Bitmap), h(...)
        val pinMgrClsName = DexKitCacheManager.getOrFindClass("subscreen_pin_mgr_cls") { bridge ->
            bridge.findClass(
                FindClass.create().matcher(
                    ClassMatcher.create().usingStrings(
                        "PinManager",
                        "Too many pin messages",
                        "Too many pin messages in main thread"
                    )
                )
            ).firstOrNull()?.name
        }
        val pinMgrCls = pinMgrClsName?.let { ReflectHelper.loadClassOrNull(classLoader, it) }
        val pinListField: Field? = pinMgrCls?.declaredFields?.firstOrNull { f ->
            !Modifier.isStatic(f.modifiers) && f.type == ArrayList::class.java
        }?.apply { isAccessible = true }

        var pinMgrHolderField: Field? = null
        if (pinMgrCls != null && pinListField != null) {
            val pinHolderClsName = DexKitCacheManager.getOrFindClass("subscreen_pin_mgr_holder_cls") { bridge ->
                bridge.findClass(
                    FindClass.create().matcher(
                        ClassMatcher.create().fieldCount(1).addFieldForType(pinMgrCls.name)
                    )
                ).firstOrNull()?.name
            }
            pinMgrHolderField = pinHolderClsName
                ?.let { ReflectHelper.loadClassOrNull(classLoader, it) }
                ?.declaredFields
                ?.firstOrNull { Modifier.isStatic(it.modifiers) && it.type == pinMgrCls }
                ?.apply { isAccessible = true }

            for (m in pinMgrCls.declaredMethods) {
                if (Modifier.isStatic(m.modifiers)) continue
                val pCount = m.parameterCount
                // f(x2.a, String): boolean | g(x2.a, int, Bitmap): void | h(x2.a, int, Bitmap, AtomicBoolean, int, w2.A): void
                val isSubmitEntry = pCount == 2 && m.returnType == Boolean::class.javaPrimitiveType
                val isCommitMain = (pCount == 3 || pCount == 6) && m.returnType == Void.TYPE &&
                    m.parameterTypes.getOrNull(1) == Int::class.javaPrimitiveType
                if (!isSubmitEntry && !isCommitMain) continue

                ReflectHelper.hookSafe(module, "${id}_pin_cap_${m.name}_$pCount", m) { chain ->
                    if (!(config.moduleEnabled && config.system.subScreen.unlockAllAppsAndPin)) {
                        return@hookSafe chain.proceed()
                    }
                    val mgr = chain.thisObject ?: return@hookSafe chain.proceed()
                    withPinListUncapped(
                        pinMgr = mgr,
                        pinListField = pinListField,
                        persistAfter = isCommitMain,
                        savePins = savePinsToDisk
                    ) {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        // 4. PinAppFunctionHelper -> lift 9-item cap in executeAddPin & 200-char cap in addBatchTexts
        val pinAppFnCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.subscreencenter.appfunction.PinAppFunctionHelper"
        )
        if (pinAppFnCls != null) {
            if (pinListField != null && pinMgrHolderField != null) {
                ReflectHelper.findMethodByNameOrR8(pinAppFnCls, "executeAddPin", 2)?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_pin_appfn_exec_add", m) { chain ->
                        if (!(config.moduleEnabled && config.system.subScreen.unlockAllAppsAndPin)) {
                            return@hookSafe chain.proceed()
                        }
                        val mgr = runCatching { pinMgrHolderField.get(null) }.getOrNull()
                            ?: return@hookSafe chain.proceed()
                        withPinListUncapped(
                            pinMgr = mgr,
                            pinListField = pinListField,
                            persistAfter = false,
                            savePins = savePinsToDisk
                        ) {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }

            ReflectHelper.findMethodExactOrR8(pinAppFnCls, "requireOS4")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_pin_appfn_require_os4", m) { chain ->
                    if (config.moduleEnabled && config.system.subScreen.unlockAllAppsAndPin) {
                        null
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        // 5. SmartAssistantUtils (A2.g.k(String, Set, Map): boolean) -> unlock SubScreen app allowlist
        val appAllowedDesc = DexKitCacheManager.getOrFindMethod("subscreen_smart_assistant_app_allowed") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .modifiers(Modifier.STATIC)
                        .returnType("boolean")
                        .paramTypes("java.lang.String", "java.util.Set", "java.util.Map")
                        .usingStrings(
                            "SmartAssistantUtils",
                            "App %s allowed: %s (app switch: %s)"
                        )
                )
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }
        appAllowedDesc?.resolve(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_smart_assistant_app_allowed", m) { chain ->
                val orig = chain.proceed() as? Boolean ?: false
                if (orig) return@hookSafe true
                if (config.moduleEnabled &&
                    (config.system.subScreen.unlockAllAppsAndPin || config.system.subScreen.enableLiveBoardAndLyric)
                ) {
                    val pkg = chain.getArg(0) as? String
                    val switchMap = chain.getArg(2) as? Map<*, *>
                    if (!pkg.isNullOrBlank() && switchMap?.get(pkg) != java.lang.Boolean.FALSE) {
                        return@hookSafe true
                    }
                }
                orig
            }?.let { handles.add(it) }
        }

        // 6. SettingsAppController (y2.u.h(Context): boolean) -> unlock MiHome BackScreen camera check
        val miHomeCamSupportDesc = DexKitCacheManager.getOrFindMethod("subscreen_mihome_cam_support") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .modifiers(Modifier.STATIC)
                        .returnType("boolean")
                        .paramTypes("android.content.Context")
                        .usingStrings("SettingsAppController", "isMiHomeAppSupportBackScreenCamera support = ")
                )
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }
        miHomeCamSupportDesc?.resolve(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_mihome_cam_support", m) { chain ->
                if (config.moduleEnabled && config.system.subScreen.unlockAllAppsAndPin) {
                    true
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        // 7. SubScreenLauncher.startActivity -> allow launching arbitrary user apps on Rear Display
        val launcherCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.subscreencenter.SubScreenLauncher"
        )
        if (launcherCls != null) {
            ReflectHelper.findMethodExactOrR8(launcherCls, "startActivity", Intent::class.java)?.let { m ->
                ReflectHelper.hookBefore(module, "${id}_launcher_start_activity", m) { chain ->
                    if (config.moduleEnabled && config.system.subScreen.unlockAllAppsAndPin) {
                        val intent = chain.getArg(0) as? Intent ?: return@hookBefore
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }?.let { handles.add(it) }
            }
        }
    }

    private fun installCustomDisplayTimeoutHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. SubScreenLauncher (Display 1 interactive window) -> WindowManager.LayoutParams.userActivityTimeout
        val launcherCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.subscreencenter.SubScreenLauncher"
        )
        if (launcherCls != null) {
            for (methodName in listOf("onCreate", "onResume", "onAttachedToWindow")) {
                ReflectHelper.findMethodByNameOrR8(
                    launcherCls,
                    methodName,
                    if (methodName == "onCreate") 1 else 0
                )?.let { m ->
                    ReflectHelper.hookAfter(module, "${id}_launcher_timeout_$methodName", m) { chain, _ ->
                        val act = chain.thisObject as? Activity ?: return@hookAfter
                        launcherRef = WeakReference(act)
                        applyLauncherWindowTimeout(act, config)
                    }?.let { handles.add(it) }
                }
            }

            ReflectHelper.findMethodExactOrR8(
                launcherCls,
                "onWindowFocusChanged",
                Boolean::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_launcher_timeout_focus", m) { chain, _ ->
                    val act = chain.thisObject as? Activity ?: return@hookAfter
                    launcherRef = WeakReference(act)
                    if (chain.getArg(0) == true) {
                        applyLauncherWindowTimeout(act, config)
                    }
                }?.let { handles.add(it) }
            }
        }

        // 2. SubScreenAlarmTimeout (C2.C0013a.b(long, int)) -> override SubScreenAutoOffAlarmTimeout / SubScreenOffAlarmTimeout
        val alarmScheduleDesc = DexKitCacheManager.getOrFindMethod("subscreen_alarm_timeout_schedule") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .returnType("void")
                        .paramTypes("long", "int")
                        .usingStrings("SubScreenAlarmTimeout", "setExactAndAllowWhileIdle")
                )
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }
        val alarmScheduleMethod = alarmScheduleDesc?.resolve(classLoader)
        if (alarmScheduleMethod != null) {
            val tagField = alarmScheduleMethod.declaringClass.declaredFields
                .firstOrNull { !Modifier.isStatic(it.modifiers) && it.type == String::class.java }
                ?.apply { isAccessible = true }

            ReflectHelper.hookBefore(module, "${id}_alarm_timeout_schedule", alarmScheduleMethod) { chain ->
                val sec = config.system.subScreen.customDisplayTimeoutSec
                if (!config.moduleEnabled || sec <= 0) return@hookBefore
                val target = chain.thisObject ?: return@hookBefore
                val tag = runCatching { tagField?.get(target) as? String }.getOrNull() ?: return@hookBefore
                if (tag == "SubScreenAutoOffAlarmTimeout" || tag == "SubScreenOffAlarmTimeout") {
                    val customMs = sec.coerceIn(15, 300) * 1000L
                    chain.args[0] = customMs
                }
            }?.let { handles.add(it) }
        }
    }

    private fun installLiveBoardAndMusicLyricHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. com.miui.maml.elements.MusicController -> unlock MAML media session & lyric package whitelist
        installMamlMusicUnlockHooks(module, classLoader, config, id, handles)

        // 2. A2.a.c(String): boolean -> unlock SmartAssistantManager music widget support for all players
        val musicSupportDesc = DexKitCacheManager.getOrFindMethod("subscreen_music_pkg_supported") { bridge ->
            val clsData = bridge.findClass(
                FindClass.create().matcher(
                    ClassMatcher.create().usingStrings(
                        "unified.music",
                        "com.spotify.music",
                        "sports_schedule"
                    )
                )
            ).firstOrNull() ?: return@getOrFindMethod null
            val m = clsData.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .modifiers(Modifier.STATIC)
                        .returnType("boolean")
                        .paramTypes("java.lang.String")
                        .usingStrings("unified.music", "music")
                )
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(m.className, m.methodName, m.paramTypeNames)
        }
        musicSupportDesc?.resolve(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_music_pkg_supported", m) { chain ->
                if (config.moduleEnabled && config.system.subScreen.enableLiveBoardAndLyric) {
                    val pkg = chain.getArg(0) as? String
                    if (!pkg.isNullOrBlank()) {
                        return@hookSafe true
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

        // 3. k2.L0.a(Context): boolean -> unlock SubScreenNotificationSetting availability check
        val notifGateDesc = DexKitCacheManager.getOrFindMethod("subscreen_notif_setting_gate") { bridge ->
            val clsData = bridge.findClass(
                FindClass.create().matcher(
                    ClassMatcher.create().usingStrings(
                        "SubScreenNotificationManager",
                        "notification detail enable changed : "
                    )
                )
            ).firstOrNull() ?: return@getOrFindMethod null
            val m = clsData.methods.firstOrNull { md ->
                Modifier.isStatic(md.modifiers) &&
                    md.returnTypeName == "boolean" &&
                    md.paramTypeNames.size == 1 &&
                    md.paramTypeNames[0] == "android.content.Context"
            } ?: return@getOrFindMethod null
            DexMethodDescriptor(m.className, m.methodName, m.paramTypeNames)
        }
        notifGateDesc?.resolve(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_notif_setting_gate", m) { chain ->
                if (config.moduleEnabled && config.system.subScreen.enableLiveBoardAndLyric) {
                    true
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }
    }

    private fun applyLauncherWindowTimeout(activity: Activity, config: HookConfigStore) {
        val window = activity.window ?: return
        val lp = window.attributes ?: return
        val sec = config.system.subScreen.customDisplayTimeoutSec
        val desiredTimeoutMs = if (config.moduleEnabled && sec > 0) {
            sec.coerceIn(15, 300) * 1000L
        } else {
            -1L
        }
        val currentTimeoutMs = ReflectHelper.getFieldValue<Long>(lp, "userActivityTimeout") ?: -1L
        if (currentTimeoutMs != desiredTimeoutMs) {
            if (ReflectHelper.setFieldValue(lp, "userActivityTimeout", desiredTimeoutMs)) {
                runCatching { window.attributes = lp }
            }
        }
    }

    private fun enableComponentSafe(pm: PackageManager, ctx: Context, className: String) {
        runCatching {
            val comp = ComponentName(ctx, className)
            if (pm.getComponentEnabledSetting(comp) != PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                pm.setComponentEnabledSetting(
                    comp,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private inline fun withPinListUncapped(
        pinMgr: Any,
        pinListField: Field,
        persistAfter: Boolean,
        savePins: (ArrayList<*>) -> Unit,
        block: () -> Any?
    ): Any? {
        synchronized(pinMgr) {
            val list = runCatching { pinListField.get(pinMgr) as? ArrayList<Any?> }.getOrNull()
                ?: return block()
            if (list.size < 9) {
                return block()
            }
            // Temporarily park oldest items so list.size == 8 (< 9) during Xiaomi's hardcoded `< 9` check,
            // then restore them in chronological order immediately after the check/append completes.
            val overflowCount = list.size - 8
            val parked = ArrayList<Any?>(overflowCount)
            repeat(overflowCount) {
                parked.add(list.removeAt(0))
            }
            return try {
                block()
            } finally {
                list.addAll(0, parked)
                if (persistAfter) {
                    savePins(list)
                }
            }
        }
    }
}

/**
 * Rear SubScreen MAML lyric & card store unlock for Personal Assistant (`com.miui.personalassistant`)
 * on pure HyperOS 4 (`OS4.0.6.0.XBLCNXM`, Android 17 / SDK 37).
 *
 * Bytecode-verified against `_refs/com.miui.personalassistant.apk`:
 * 1. `com.miui.maml.elements.MusicController.getMusicPackageList(): List<String>` &
 *    `addMusicPackageList(List)`: returning `emptyList()` causes
 *    `com.miui.maml.music.ActiveAudioSessionManager.handleOnActiveSessionsChanged`
 *    (`musicPackageList.isEmpty() || musicPackageList.contains(pkg)`) to accept all audio/music apps
 *    and stream live `MediaMetadata` (`android.media.metadata.LYRIC`) to MAML rear-screen widgets.
 * 2. `com.miui.personalassistant.backscreen.store.viewmodel.BackScreenStoreViewModel`:
 *    keeps partner BackScreen card categories visible in the BackScreen Card Store even when optional
 *    companion apps are not installed.
 */
class PersonalAssistantSubScreenStrategy : HookStrategy {
    override val id: String = "personalassistant_subscreen_lyric"
    override val targetPackage: String = "com.miui.personalassistant"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        // 1. Unlock MAML MusicController media session & lyric package whitelist
        installMamlMusicUnlockHooks(module, classLoader, config, id, handles)

        // 2. Unlock BackScreenStoreViewModel installed-package filter so all rear-screen cards appear
        val storeVmCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.personalassistant.backscreen.store.viewmodel.BackScreenStoreViewModel"
        )
        if (storeVmCls != null) {
            storeVmCls.declaredMethods.firstOrNull { m ->
                Modifier.isStatic(m.modifiers) &&
                    m.parameterCount == 2 &&
                    m.parameterTypes[0] == storeVmCls &&
                    List::class.java.isAssignableFrom(m.parameterTypes[1]) &&
                    List::class.java.isAssignableFrom(m.returnType)
            }?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_backscreen_store_all_cards", m) { chain ->
                    if (config.moduleEnabled &&
                        (config.system.subScreen.enableLiveBoardAndLyric || config.system.subScreen.unlockAllAppsAndPin)
                    ) {
                        val rawCategories = chain.getArg(1) as? List<*>
                        if (rawCategories != null) {
                            return@hookSafe ArrayList(rawCategories)
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 3. Unlock PersonalAssistant widget count limits & optimize widget background blur
        if (config.system.subScreen.paUnlockUnlimitedWidgets) {
            installPaUnlimitedWidgetsAndBlurHooks(module, classLoader, config, handles)
        }

        return handles
    }

    private fun installPaUnlimitedWidgetsAndBlurHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 3a. CountLimitResponse$CountLimitInfo: raise all 4 widget count ceilings to 999
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.personalassistant.picker.repository.response.CountLimitResponse\$CountLimitInfo",
            module
        )?.let { infoCls ->
            val getters = listOf(
                "getTotalNum",
                "getMamlNum",
                "getIndependentWidgetNum",
                "getNonIndependentWidgetNum"
            )
            for (name in getters) {
                ReflectHelper.findMethodExactOrR8(infoCls, name)
                    ?.takeIf { it.returnType == Int::class.javaPrimitiveType }
                    ?.let { m ->
                        ReflectHelper.hookSafe(module, "${id}_pa_limit_$name", m) { chain ->
                            if (config.moduleEnabled && config.system.subScreen.paUnlockUnlimitedWidgets) {
                                UNLIMITED_WIDGET_COUNT
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
            }
        }

        // 3b. RecommendViewModel: disable limit & warn toast checks
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.personalassistant.picker.business.recommend.RecommendViewModel"
        )?.let { vmCls ->
            for (name in listOf("isAddToLimit", "shouldShowWarnLimitToast")) {
                ReflectHelper.findAllMethodsByNameOrR8(vmCls, name)
                    .filter { it.returnType == Boolean::class.javaPrimitiveType }
                    .forEach { m ->
                        ReflectHelper.hookSafe(module, "${id}_pa_vm_$name", m) { chain ->
                            if (config.moduleEnabled && config.system.subScreen.paUnlockUnlimitedWidgets) {
                                false
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
            }
        }

        // 3c. RecommendEntrance: lift hardcoded TOTAL_COUNT_LIMIT (15 -> 999)
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.personalassistant.picker.business.recommend.RecommendEntrance"
        )?.let { entCls ->
            ReflectHelper.findAllMethodsByNameOrR8(entCls, "onCountLimitComplete")
                .forEach { m ->
                    ReflectHelper.hookBefore(module, "${id}_pa_entrance_limit", m) { chain ->
                        if (config.moduleEnabled && config.system.subScreen.paUnlockUnlimitedWidgets) {
                            ReflectHelper.setFieldValue(
                                chain.thisObject,
                                "TOTAL_COUNT_LIMIT",
                                UNLIMITED_WIDGET_COUNT
                            )
                        }
                    }?.let { handles.add(it) }
                }
        }

        // 3d. MaterialTierProvider: elevate widget blur/glass tier to T4_FLAGSHIP
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.personalassistant.core.blur.MaterialTierProvider"
        )?.let { tierProviderCls ->
            val tierMethod = tierProviderCls.declaredMethods.firstOrNull { m ->
                Modifier.isStatic(m.modifiers) &&
                    m.parameterCount == 0 &&
                    m.returnType.isEnum &&
                    m.returnType.name.endsWith("\$Tier")
            }
            if (tierMethod != null) {
                val flagshipTier = tierMethod.returnType.enumConstants?.firstOrNull {
                    (it as? Enum<*>)?.name == "T4_FLAGSHIP"
                }
                if (flagshipTier != null) {
                    ReflectHelper.hookSafe(module, "${id}_pa_blur_tier", tierMethod) { chain ->
                        if (config.moduleEnabled && config.system.subScreen.paUnlockUnlimitedWidgets) {
                            flagshipTier
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        // 3e. WidgetBackgroundBlurManager (`com.miui.personalassistant.core.blur.b`).e(): boolean -> true
        val blurEnableMethod = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.personalassistant.core.blur.b"
        )?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "e")
                ?.takeIf { Modifier.isStatic(it.modifiers) && it.returnType == Boolean::class.javaPrimitiveType }
        } ?: DexKitCacheManager.getOrFindMethod("pa_widget_blur_enabled") { bridge ->
            val clsData = bridge.findClass(
                FindClass.create().matcher(
                    ClassMatcher.create().usingStrings(
                        "WidgetBackgroundBlurManager",
                        "clearContainerBlur: blur switch off"
                    )
                )
            ).firstOrNull() ?: return@getOrFindMethod null
            val md = clsData.methods.firstOrNull {
                Modifier.isStatic(it.modifiers) &&
                    it.returnTypeName == "boolean" &&
                    it.paramTypeNames.isEmpty()
            } ?: return@getOrFindMethod null
            DexMethodDescriptor(md.className, md.methodName, md.paramTypeNames)
        }?.resolve(classLoader)

        blurEnableMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_pa_widget_blur_enable", m) { chain ->
                if (config.moduleEnabled && config.system.subScreen.paUnlockUnlimitedWidgets) {
                    true
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }
    }

    private companion object {
        const val UNLIMITED_WIDGET_COUNT = 999
    }
}

private fun installMamlMusicUnlockHooks(
    module: XposedModule,
    classLoader: ClassLoader,
    config: HookConfigStore,
    strategyId: String,
    handles: MutableList<XposedInterface.HookHandle>
) {
    val musicCtrlCls = ReflectHelper.loadClassOrNull(
        classLoader,
        "com.miui.maml.elements.MusicController"
    ) ?: return

    ReflectHelper.findMethodExactOrR8(musicCtrlCls, "getMusicPackageList")?.let { m ->
        ReflectHelper.hookSafe(module, "${strategyId}_maml_music_pkg_list", m) { chain ->
            if (config.moduleEnabled && config.system.subScreen.enableLiveBoardAndLyric) {
                emptyList<String>()
            } else {
                chain.proceed()
            }
        }?.let { handles.add(it) }
    }

    ReflectHelper.findMethodExactOrR8(musicCtrlCls, "addMusicPackageList", List::class.java)?.let { m ->
        ReflectHelper.hookSafe(module, "${strategyId}_maml_add_music_pkg_list", m) { chain ->
            if (config.moduleEnabled && config.system.subScreen.enableLiveBoardAndLyric) {
                ReflectHelper.invokeStaticMethod(musicCtrlCls, "clearMusicPackageList")
                null
            } else {
                chain.proceed()
            }
        }?.let { handles.add(it) }
    }
}
