package com.eggfine.hypergo.hook.rules.security

import android.app.Activity
import android.app.job.JobParameters
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.util.ArrayMap
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.DexKitCacheManager
import com.eggfine.hypergo.hook.core.DexMethodDescriptor
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.HookStrings
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import org.luckypray.dexkit.query.FindClass
import org.luckypray.dexkit.query.FindMethod
import org.luckypray.dexkit.query.matchers.ClassMatcher
import org.luckypray.dexkit.query.matchers.MethodMatcher
import java.lang.reflect.Constructor
import java.lang.reflect.Modifier
import java.security.SecureRandom
import java.util.ArrayList
import java.util.Collections
import java.util.HashSet

/**
 * Homepage purification, 100-point score lock, splash skip, and Power Ranking enhancement strategy
 * for HyperOS 4 Security Center (`com.miui.securitycenter`).
 *
 * Strictly independent from [SecurityCenterHookStrategy] (anti-fraud / countdown / privacy hooks).
 *
 * Bytecode-verified against HyperOS 4.0.6.0 (`OS4.0.6.0.XBLCNXM`, SDK 37) `com.miui.securitycenter.apk`:
 * 1. `skipSecuritySplash`:
 *    - `gk.u` (`"ScreenAdUtils"`, `"adSwitchOff"`):
 *      - `public static boolean a(Context, String)` -> returns `true` (`adSwitchOff = true`).
 *      - `public static synchronized void b(Context, String, boolean)` -> forces `args[2] = true`.
 * 2. `cleanSecurityHomeCards`:
 *    - `com.miui.common.card.CardViewRvAdapter` (`private int pageIndex`, `0` = homepage):
 *      - `addAll(List)` & `setModelList(ArrayList)` -> strips banner/ad/recommendation/popular/news cards
 *        and orphaned `TitleCardModel` (`subCardModelTemplate == 1602`).
 *    - `com.miui.common.card.models.FuncGrid6CardModel$FuncGrid6ViewHolder` (`"FuncGrid6ViewHolder"`, `"appmanager_red"`):
 *      - `refreshAntiSpam`, `refreshAppManager`, `refreshCleanMaster`, `refreshDeepClean`,
 *        `refreshNetworkAssist`, `refreshOptimizemanage`, `refreshPowerCenter`, `refreshSecurityScan` ->
 *        forces `args[0] = true` and hides `DisplayViewHolder.redPointView`.
 * 3. `lockSecurityScore100`:
 *    - `com.miui.securityscan.job.ScanJobService.onStartJob(JobParameters)` -> `false`.
 *    - `com.miui.securityscan.scanner.ScoreManager`:
 *      - `j()I` (`usingNumbers(41, 100, 0)`) -> `100`
 *      - `q()I` (`usingStrings("getMinusPredictScore")`) -> `0` (so `s()I = 100 - q() = 100`)
 *      - `f()I` (`usingNumbers(259200000L, 172800000L, 86400000L, 43200000L, 21600000L)`) -> `0`
 *    - `zi.z` (`usingStrings("key_score_in_security")`):
 *      - `s(Context)I` -> `100`, `p0(Context, int)V` -> writes `100`.
 *    - `com.miui.securityscan.MainFragment`:
 *      - `f3()V` (`usingStrings("incremental_scan_fg", "scan")`) -> skips auto-scan animation
 *      - `A(Message)V` (`usingStrings("update score after incremental scan: ")`) -> blocks `what == 801`
 *      - `A2(int)V` (`usingStrings("optimize", "optimize_content")`) & `MainVideoView.onClick(View)` -> disables optimize trigger
 *      - `b2(boolean)V` -> finishes cleanly without exit nag dialogs.
 * 4. `showBatteryScreenUsage` & `showBatteryHiddenAndSystem`:
 *    - `com.miui.powercenter.legacypowerrank.f` (`"not support screenPowerSplit"`, `"PowerRankHelperHolder"`):
 *      - `private static boolean n()` -> `false` when `showBatteryScreenUsage` is enabled (prevents removing `drainType == 5` Screen & screen-on usage time)
 *      - `private static final HashSet l` -> dynamically adds `5` (`BatteryData.SCREEN`) when `showBatteryScreenUsage` is enabled so `c(miscList)` retains Screen even when `showBatteryHiddenAndSystem` is off
 *      - `public static boolean p()` -> `false` when `showBatteryHiddenAndSystem` is enabled (exposes non-launcher apps & system UIDs `1000..9999`)
 *      - `private static boolean o()` (`usingStrings("ishtar", "nuwa", "fuxi")`) -> `false` when `showBatteryHiddenAndSystem` is enabled (exposes `Android System` item)
 *      - Resets throttle timestamp `g` when toggles change so refreshing Battery / Power Ranking takes effect immediately.
 */
class SecurityCenterCleanAndPowerStrategy : HookStrategy {
    override val id: String = "security_center_clean_and_power"
    override val targetPackage: String = "com.miui.securitycenter"
    override val matchAllSubProcesses: Boolean = true

    @Volatile
    private var lastPowerToggleSnapshot: Int = -1

    @Volatile
    private var lastBubbleUnlockState: Int = -1

    override fun isEnabled(config: HookConfigStore): Boolean {
        val sec = config.system.security
        return config.moduleEnabled && (
            sec.lockSecurityScore100 ||
                sec.cleanSecurityHomeCards ||
                sec.skipSecuritySplash ||
                sec.showBatteryScreenUsage ||
                sec.showBatteryHiddenAndSystem ||
                sec.removeChainLaunchDialog ||
                sec.unlockBubbleWhitelist ||
                sec.unlockSystemAppNetworkAndBattery ||
                sec.enhanceAppInfoGeekDetails ||
                sec.hideLowBattery20Dialog ||
                sec.cleanSidebarGameVideoToolbox ||
                sec.appLockShufflePin ||
                sec.bypassUsbInstallAndA11yGuard
            )
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        installSkipSplashHooks(module, classLoader, config, handles)
        installCleanHomeCardsHooks(module, classLoader, config, handles)
        installLockScore100Hooks(module, classLoader, config, handles)
        installPowerRankingHooks(module, classLoader, config, handles)
        ScreenUsageDetails().install(module, classLoader, config, handles)
        installChainLaunchConfirmHooks(module, classLoader, config, handles)
        installBubbleAppListHooks(module, classLoader, config, handles)
        installSystemAppNetAndPowerHooks(module, classLoader, config, handles)
        installAppInfoDetailsHooks(module, classLoader, config, handles)
        installLowBatteryDialogHooks(module, classLoader, config, handles)
        installToolboxAndSidebarHooks(module, classLoader, config, handles)
        installNumericKeypadOrderHooks(module, classLoader, config, handles)
        installUsbDialogAndA11yKeepHooks(module, classLoader, config, handles)

        return handles
    }

    private fun installSkipSplashHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val screenAdUtilsName = DexKitCacheManager.getOrFindClass("sc_screen_ad_utils") { bridge ->
            bridge.findClass(
                FindClass.create().matcher(
                    ClassMatcher.create()
                        .usingStrings("ScreenAdUtils", "adSwitchOff")
                )
            ).singleOrNull()?.name
        } ?: "gk.u"

        val screenAdCls = ReflectHelper.loadClassOrNull(classLoader, screenAdUtilsName)
            ?: ReflectHelper.loadClassOrNull(classLoader, "gk.u")
            ?: return

        for (method in screenAdCls.declaredMethods) {
            if (!Modifier.isStatic(method.modifiers)) continue
            val params = method.parameterTypes
            if (params.size == 2 &&
                params[0] == Context::class.java &&
                params[1] == String::class.java &&
                method.returnType == Boolean::class.javaPrimitiveType
            ) {
                method.isAccessible = true
                ReflectHelper.hookSafe(module, "${id}_splash_ad_switch_get", method) { chain ->
                    if (config.moduleEnabled && config.system.security.skipSecuritySplash) {
                        true
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            } else if (params.size == 3 &&
                params[0] == Context::class.java &&
                params[1] == String::class.java &&
                params[2] == Boolean::class.javaPrimitiveType &&
                method.returnType == Void.TYPE
            ) {
                method.isAccessible = true
                ReflectHelper.hookSafe(module, "${id}_splash_ad_switch_set", method) { chain ->
                    if (config.moduleEnabled && config.system.security.skipSecuritySplash) {
                        val args = Array(chain.args.size) { idx -> chain.args[idx] }
                        args[2] = true
                        chain.proceed(args)
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }
    }

    private fun installCleanHomeCardsHooks(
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
        val grid6VhName = DexKitCacheManager.getOrFindClass("sc_func_grid6_vh") { bridge ->
            bridge.findClass(
                FindClass.create().matcher(
                    ClassMatcher.create()
                        .usingStrings("FuncGrid6ViewHolder", "appmanager_red")
                )
            ).singleOrNull()?.name
        } ?: "com.miui.common.card.models.FuncGrid6CardModel\$FuncGrid6ViewHolder"

        val grid6VhCls = ReflectHelper.loadClassOrNull(classLoader, grid6VhName)
            ?: ReflectHelper.loadClassOrNull(
                classLoader,
                "com.miui.common.card.models.FuncGrid6CardModel\$FuncGrid6ViewHolder"
            )

        grid6VhCls?.declaredMethods?.forEach { method ->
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

    private fun installLockScore100Hooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. Block background ScanJobService periodic minus-score scans
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.securityscan.job.ScanJobService"
        )?.let { jobCls ->
            ReflectHelper.findMethodExactOrR8(jobCls, "onStartJob", JobParameters::class.java)?.let { method ->
                if (method.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_scan_job_start", method) { chain ->
                        if (config.moduleEnabled && config.system.security.lockSecurityScore100) {
                            false
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        // 2. Lock ScoreManager current score -> 100 and minus/predict/cache scores -> 0
        val scoreMgrName = "com.miui.securityscan.scanner.ScoreManager"
        val scoreCurrentDesc = DexKitCacheManager.getOrFindMethod("sc_score_get_current") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .declaredClass(scoreMgrName)
                        .returnType("int")
                        .paramCount(0)
                        .usingNumbers(41, 100, 0)
                )
            ).singleOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        } ?: DexMethodDescriptor(scoreMgrName, "j")

        scoreCurrentDesc.resolve(classLoader)?.let { method ->
            if (method.returnType == Int::class.javaPrimitiveType) {
                ReflectHelper.hookSafe(module, "${id}_score_mgr_current", method) { chain ->
                    if (config.moduleEnabled && config.system.security.lockSecurityScore100) {
                        100
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        val scoreMinusDesc = DexKitCacheManager.getOrFindMethod("sc_score_minus_predict") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .declaredClass(scoreMgrName)
                        .returnType("int")
                        .paramCount(0)
                        .usingStrings("getMinusPredictScore")
                )
            ).singleOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        } ?: DexMethodDescriptor(scoreMgrName, "q")

        scoreMinusDesc.resolve(classLoader)?.let { method ->
            if (method.returnType == Int::class.javaPrimitiveType) {
                ReflectHelper.hookSafe(module, "${id}_score_mgr_minus", method) { chain ->
                    if (config.moduleEnabled && config.system.security.lockSecurityScore100) {
                        0
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        val scoreCacheMinusDesc = DexKitCacheManager.getOrFindMethod("sc_score_cache_minus") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .declaredClass(scoreMgrName)
                        .returnType("int")
                        .paramCount(0)
                        .usingNumbers(259200000L, 172800000L, 86400000L, 43200000L, 21600000L)
                )
            ).singleOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        } ?: DexMethodDescriptor(scoreMgrName, "f")

        scoreCacheMinusDesc.resolve(classLoader)?.let { method ->
            if (method.returnType == Int::class.javaPrimitiveType) {
                ReflectHelper.hookSafe(module, "${id}_score_mgr_cache_minus", method) { chain ->
                    if (config.moduleEnabled && config.system.security.lockSecurityScore100) {
                        0
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        // 3. Lock persisted security score preference (zi.z on OS4.0.6.0)
        val prefGetScoreDesc = DexKitCacheManager.getOrFindMethod("sc_pref_score_get") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .returnType("int")
                        .usingStrings("key_score_in_security")
                )
            ).singleOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        } ?: DexMethodDescriptor("zi.z", "s", listOf("android.content.Context"))

        prefGetScoreDesc.resolve(classLoader)?.let { method ->
            if (method.returnType == Int::class.javaPrimitiveType) {
                ReflectHelper.hookSafe(module, "${id}_pref_score_get", method) { chain ->
                    if (config.moduleEnabled && config.system.security.lockSecurityScore100) {
                        100
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        val prefSetScoreDesc = DexKitCacheManager.getOrFindMethod("sc_pref_score_set") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .returnType("void")
                        .usingStrings("key_score_in_security")
                )
            ).singleOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        } ?: DexMethodDescriptor("zi.z", "p0", listOf("android.content.Context", "int"))

        prefSetScoreDesc.resolve(classLoader)?.let { method ->
            if (method.returnType == Void.TYPE && method.parameterCount == 2) {
                ReflectHelper.hookSafe(module, "${id}_pref_score_set", method) { chain ->
                    if (config.moduleEnabled && config.system.security.lockSecurityScore100) {
                        val args = Array(chain.args.size) { idx -> chain.args[idx] }
                        args[1] = 100
                        chain.proceed(args)
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        // 4. Suppress MainFragment auto-scan, incremental score drop (what=801), optimize button, and exit nag dialog
        val mainFragName = "com.miui.securityscan.MainFragment"

        val startScanDesc = DexKitCacheManager.getOrFindMethod("sc_main_start_scan") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .declaredClass(mainFragName)
                        .returnType("void")
                        .paramCount(0)
                        .usingStrings("incremental_scan_fg", "scan")
                )
            ).singleOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        } ?: DexMethodDescriptor(mainFragName, "f3")

        startScanDesc.resolve(classLoader)?.let { method ->
            if (method.returnType == Void.TYPE) {
                ReflectHelper.hookSafe(module, "${id}_main_skip_autoscan", method) { chain ->
                    if (config.moduleEnabled && config.system.security.lockSecurityScore100) {
                        null
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        val handleMsgDesc = DexKitCacheManager.getOrFindMethod("sc_main_handle_msg") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .declaredClass(mainFragName)
                        .returnType("void")
                        .paramTypes("android.os.Message")
                        .usingStrings("update score after incremental scan: ")
                )
            ).singleOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        } ?: DexMethodDescriptor(mainFragName, "A", listOf("android.os.Message"))

        handleMsgDesc.resolve(classLoader)?.let { method ->
            if (method.returnType == Void.TYPE) {
                ReflectHelper.hookSafe(module, "${id}_main_block_msg_801", method) { chain ->
                    val msg = chain.args.getOrNull(0) as? Message
                    if (config.moduleEnabled && config.system.security.lockSecurityScore100 && msg?.what == 801) {
                        null
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        val optimizeClickDesc = DexKitCacheManager.getOrFindMethod("sc_main_optimize_click") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .declaredClass(mainFragName)
                        .returnType("void")
                        .paramTypes("int")
                        .usingStrings("optimize", "optimize_content")
                )
            ).singleOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        } ?: DexMethodDescriptor(mainFragName, "A2", listOf("int"))

        optimizeClickDesc.resolve(classLoader)?.let { method ->
            if (method.returnType == Void.TYPE) {
                ReflectHelper.hookSafe(module, "${id}_main_disable_optimize_click", method) { chain ->
                    if (config.moduleEnabled && config.system.security.lockSecurityScore100) {
                        null
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.securityscan.ui.main.MainVideoView"
        )?.let { videoViewCls ->
            ReflectHelper.findMethodExactOrR8(videoViewCls, "onClick", View::class.java)?.let { onClick ->
                if (onClick.returnType == Void.TYPE) {
                    ReflectHelper.hookSafe(module, "${id}_video_view_disable_click", onClick) { chain ->
                        if (config.moduleEnabled && config.system.security.lockSecurityScore100) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        val exitDialogDesc = DexKitCacheManager.getOrFindMethod("sc_main_exit_dialog") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .declaredClass(mainFragName)
                        .returnType("void")
                        .paramTypes("boolean")
                        .usingNumbers(3, 6, 9)
                )
            ).singleOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        } ?: DexMethodDescriptor(mainFragName, "b2", listOf("boolean"))

        exitDialogDesc.resolve(classLoader)?.let { method ->
            val getActivityMethod = ReflectHelper.findMethodExactOrR8(method.declaringClass, "getActivity")
            ReflectHelper.hookSafe(module, "${id}_main_skip_exit_nag", method) { chain ->
                if (config.moduleEnabled && config.system.security.lockSecurityScore100) {
                    val frag = chain.thisObject
                    val act = if (frag != null && getActivityMethod != null) {
                        runCatching { getActivityMethod.invoke(frag) as? Activity }.getOrNull()
                    } else {
                        null
                    }
                    if (act != null && !act.isFinishing) {
                        act.finish()
                        return@hookSafe null
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun installPowerRankingHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val powerHolderName = DexKitCacheManager.getOrFindClass("sc_power_rank_holder") { bridge ->
            bridge.findClass(
                FindClass.create().matcher(
                    ClassMatcher.create()
                        .usingStrings("not support screenPowerSplit", "PowerRankHelperHolder")
                )
            ).singleOrNull()?.name
        } ?: "com.miui.powercenter.legacypowerrank.f"

        val powerHolderCls = ReflectHelper.loadClassOrNull(classLoader, powerHolderName)
            ?: ReflectHelper.loadClassOrNull(classLoader, "com.miui.powercenter.legacypowerrank.f")
            ?: return

        val hideAndroidSysDesc = DexKitCacheManager.getOrFindMethod("sc_power_hide_android_sys") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .declaredClass(powerHolderCls.name)
                        .returnType("boolean")
                        .paramCount(0)
                        .usingStrings("ishtar", "nuwa", "fuxi")
                )
            ).singleOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        } ?: DexMethodDescriptor(powerHolderCls.name, "o")

        val hideAndroidSysMethodName = hideAndroidSysDesc.methodName

        // Locate static misc drainType whitelist HashSet<Integer> (`l` on OS4.0.6.0, initialized with `2` = PHONE)
        // and throttle timestamp (`g` on OS4.0.6.0, `private static volatile long`).
        val miscWhitelistSetField = powerHolderCls.declaredFields.firstOrNull { f ->
            Modifier.isStatic(f.modifiers) &&
                Modifier.isFinal(f.modifiers) &&
                HashSet::class.java == f.type
        }?.apply { runCatching { isAccessible = true } }

        val lastRefreshTimeField = powerHolderCls.declaredFields.firstOrNull { f ->
            Modifier.isStatic(f.modifiers) && f.type == Long::class.javaPrimitiveType
        }?.apply { runCatching { isAccessible = true } }

        fun syncMiscWhitelistAndCacheState() {
            val sec = config.system.security
            val showScreen = config.moduleEnabled && sec.showBatteryScreenUsage
            val showHidden = config.moduleEnabled && sec.showBatteryHiddenAndSystem
            val snapshot = (if (showScreen) 1 else 0) or (if (showHidden) 2 else 0)

            val whitelist = runCatching { miscWhitelistSetField?.get(null) as? HashSet<Any?> }.getOrNull()
            if (whitelist != null) {
                synchronized(powerHolderCls) {
                    if (showScreen) {
                        whitelist.add(DRAIN_TYPE_SCREEN)
                    } else {
                        whitelist.remove(DRAIN_TYPE_SCREEN)
                    }
                }
            }

            val prev = lastPowerToggleSnapshot
            if (prev != snapshot) {
                lastPowerToggleSnapshot = snapshot
                if (prev != -1 && lastRefreshTimeField != null) {
                    runCatching { lastRefreshTimeField.setLong(null, 0L) }
                }
            }
        }

        syncMiscWhitelistAndCacheState()
        config.addOnSystemChangeListener {
            syncMiscWhitelistAndCacheState()
        }
        config.addOnChangeListener {
            syncMiscWhitelistAndCacheState()
        }

        // Hook entry refreshStats() (`s()V` / `t()V`) so `l` and cache TTL stay synced right before computation
        val refreshStatsDesc = DexKitCacheManager.getOrFindMethod("sc_power_refresh_stats") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .declaredClass(powerHolderCls.name)
                        .returnType("void")
                        .paramCount(0)
                        .usingStrings("refreshStats throttled, age=")
                )
            ).singleOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        } ?: DexMethodDescriptor(powerHolderCls.name, "s")

        refreshStatsDesc.resolve(classLoader)?.let { refreshMethod ->
            ReflectHelper.hookSafe(module, "${id}_power_refresh_sync", refreshMethod) { chain ->
                syncMiscWhitelistAndCacheState()
                chain.proceed()
            }?.let { handles.add(it) }
        }

        // Hook the 3 static () -> boolean gate methods on PowerRankHelperHolder:
        // - `o()` (`hideAndroidSysMethodName`): hides Android System (`uid == 1000`) -> controlled by `showBatteryHiddenAndSystem`
        // - `p()` (`Modifier.isPublic`): hides non-launcher apps & restricts misc list -> controlled by `showBatteryHiddenAndSystem`
        // - `n()` (`!Modifier.isPublic && name != o`): removes `drainType == 5` (Screen & screen-on time) -> controlled by `showBatteryScreenUsage`
        for (method in powerHolderCls.declaredMethods) {
            if (!Modifier.isStatic(method.modifiers) ||
                method.parameterCount != 0 ||
                method.returnType != Boolean::class.javaPrimitiveType
            ) {
                continue
            }
            method.isAccessible = true
            val methodName = method.name
            val isPublicLauncherFilter = Modifier.isPublic(method.modifiers)
            val isAndroidSystemFilter = methodName == hideAndroidSysMethodName

            ReflectHelper.hookSafe(module, "${id}_power_gate_$methodName", method) { chain ->
                if (!config.moduleEnabled) return@hookSafe chain.proceed()
                val sec = config.system.security
                when {
                    isAndroidSystemFilter -> {
                        if (sec.showBatteryHiddenAndSystem) false else chain.proceed()
                    }
                    isPublicLauncherFilter -> {
                        if (sec.showBatteryHiddenAndSystem) false else chain.proceed()
                    }
                    else -> {
                        if (sec.showBatteryScreenUsage) false else chain.proceed()
                    }
                }
            }?.let { handles.add(it) }
        }
    }

    private fun installChainLaunchConfirmHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val confirmCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.wakepath.ui.ConfirmStartActivity"
        ) ?: return

        val allowMethodDesc = DexKitCacheManager.getOrFindMethod("sc_wakepath_confirm_allow") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .declaredClass(confirmCls.name)
                        .returnType("void")
                        .paramTypes("boolean")
                        .usingStrings("remountFileException!")
                )
            ).singleOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        } ?: DexMethodDescriptor(confirmCls.name, "J0", listOf("boolean"))

        val allowMethod = allowMethodDesc.resolve(classLoader)
            ?: ReflectHelper.findMethodExactOrR8(confirmCls, "J0", Boolean::class.javaPrimitiveType!!)
            ?: return

        val onActivityCreated = ReflectHelper.findMethodExactOrR8(confirmCls, "onActivityCreated")
            ?: return

        val targetIntentField = confirmCls.declaredFields.firstOrNull { it.type == Intent::class.java }
            ?.apply { isAccessible = true }
        val finishOnCreateField = ReflectHelper.findFieldOrNull(confirmCls, "finishOnCreate")

        ReflectHelper.hookSafe(module, "${id}_wakepath_auto_confirm", onActivityCreated) { chain ->
            if (!config.moduleEnabled || !config.system.security.removeChainLaunchDialog) {
                return@hookSafe chain.proceed()
            }
            val act = chain.thisObject as? Activity ?: return@hookSafe chain.proceed()
            runCatching { act.intent?.putExtra("restrictForChain", false) }
            val res = chain.proceed()
            val alreadyFinished = (runCatching { finishOnCreateField?.getBoolean(act) }.getOrNull() == true) ||
                act.isFinishing
            val pendingIntent = runCatching { targetIntentField?.get(act) as? Intent }.getOrNull()
            if (!alreadyFinished && pendingIntent != null) {
                runCatching { allowMethod.invoke(act, false) }
                runCatching { finishOnCreateField?.setBoolean(act, true) }
                if (!act.isFinishing) {
                    act.finish()
                }
            }
            res
        }?.let(handles::add)
    }

    @Suppress("UNCHECKED_CAST")
    private fun installBubbleAppListHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val settingsCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.bubbles.settings.BubblesSettings"
        ) ?: return
        val bubbleAppCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.bubbles.settings.BubbleApp"
        ) ?: return

        val bubbleAppCtor: Constructor<*> = runCatching {
            bubbleAppCls.getDeclaredConstructor(String::class.java, Int::class.javaPrimitiveType).apply {
                isAccessible = true
            }
        }.getOrNull() ?: return

        val setCheckedMethod = ReflectHelper.findMethodExactOrR8(
            bubbleAppCls,
            "setChecked",
            Boolean::class.javaPrimitiveType!!
        )
        val contextField = ReflectHelper.findFieldOrNull(settingsCls, "mContext")
        val userIdField = ReflectHelper.findFieldOrNull(settingsCls, "mCurrentUserId")
        val mapField = ReflectHelper.findFieldOrNull(settingsCls, "mBubbleAppMaps")
        val initAppsMethod = ReflectHelper.findMethodExactOrR8(settingsCls, "initBubbleApps")

        ReflectHelper.findMethodExactOrR8(settingsCls, "getDefaultBubbles")?.let { getDefaultMethod ->
            ReflectHelper.hookSafe(module, "${id}_bubble_default_apps", getDefaultMethod) { chain ->
                val map = chain.proceed() as? ArrayMap<String, Any> ?: return@hookSafe null
                val unlocked = config.moduleEnabled && config.system.security.unlockBubbleWhitelist
                lastBubbleUnlockState = if (unlocked) 1 else 0
                if (!unlocked) return@hookSafe map

                val instance = chain.thisObject ?: return@hookSafe map
                val ctx = (runCatching { contextField?.get(instance) as? Context }.getOrNull())
                    ?: return@hookSafe map
                val userId = (runCatching { userIdField?.getInt(instance) }.getOrNull()) ?: 0

                val extraPkgs = LinkedHashSet<String>()
                runCatching {
                    val multiWinCls = ReflectHelper.loadClassOrNull(classLoader, "android.util.MiuiMultiWindowUtils")
                    if (multiWinCls != null) {
                        val freeformList = ReflectHelper.invokeStaticMethod(
                            multiWinCls,
                            "getFreeformSuggestionList",
                            ctx
                        ) as? List<*>
                        freeformList?.forEach { p -> (p as? String)?.takeIf { it.isNotBlank() }?.let(extraPkgs::add) }
                    }
                }
                runCatching {
                    val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    ctx.packageManager.queryIntentActivities(launcherIntent, 0).forEach { ri ->
                        ri.activityInfo?.packageName?.takeIf { it.isNotBlank() }?.let(extraPkgs::add)
                    }
                }

                for (pkg in extraPkgs) {
                    if (!map.containsKey(pkg)) {
                        val appObj = runCatching { bubbleAppCtor.newInstance(pkg, userId) }.getOrNull() ?: continue
                        runCatching { setCheckedMethod?.invoke(appObj, false) }
                        map[pkg] = appObj
                    }
                }
                map
            }?.let(handles::add)
        }

        ReflectHelper.findMethodExactOrR8(settingsCls, "getSupportBubbleApps")?.let { supportMethod ->
            ReflectHelper.hookBefore(module, "${id}_bubble_sync_toggle", supportMethod) { chain ->
                val instance = chain.thisObject ?: return@hookBefore
                val desired = if (config.moduleEnabled && config.system.security.unlockBubbleWhitelist) 1 else 0
                if (lastBubbleUnlockState != -1 && lastBubbleUnlockState != desired) {
                    lastBubbleUnlockState = desired
                    val appMap = runCatching { mapField?.get(instance) as? ArrayMap<*, *> }.getOrNull()
                    if (appMap != null && initAppsMethod != null) {
                        runCatching {
                            appMap.clear()
                            initAppsMethod.invoke(instance)
                        }
                    }
                }
            }?.let(handles::add)
        }
    }

    private fun installSystemAppNetAndPowerHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. Network Assistant ShowAppDetailFragment: allow Wi-Fi & background network toggles on system apps
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.networkassistant.ui.fragment.ShowAppDetailFragment"
        )?.let { fragCls ->
            val appInfoField = ReflectHelper.findFieldOrNull(fragCls, "mAppInfo")
            ReflectHelper.findMethodExactOrR8(fragCls, "initFirewallData")?.let { initMethod ->
                ReflectHelper.hookSafe(module, "${id}_net_sysapp_firewall_ui", initMethod) { chain ->
                    if (!config.moduleEnabled || !config.system.security.unlockSystemAppNetworkAndBattery) {
                        return@hookSafe chain.proceed()
                    }
                    val frag = chain.thisObject
                    val appInfo = runCatching { appInfoField?.get(frag) }.getOrNull()
                    val origSys = ReflectHelper.getFieldValue<Boolean>(appInfo, "isSystemApp")
                    if (appInfo != null && origSys == true) {
                        ReflectHelper.setFieldValue(appInfo, "isSystemApp", false)
                        try {
                            return@hookSafe chain.proceed()
                        } finally {
                            ReflectHelper.setFieldValue(appInfo, "isSystemApp", true)
                        }
                    }
                    chain.proceed()
                }?.let(handles::add)
            }
        }

        // 2. FirewallService: preserve user-configured Wi-Fi rules for system apps across reloads
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.networkassistant.service.FirewallService"
        )?.let { fwCls ->
            for (m in ReflectHelper.findAllMethodsByNameOrR8(fwCls, "setSystemAppWifiRuleAllow")) {
                if (m.returnType == Void.TYPE) {
                    ReflectHelper.hookSafe(module, "${id}_net_keep_sysapp_wifi_rule", m) { chain ->
                        if (config.moduleEnabled && config.system.security.unlockSystemAppNetworkAndBattery) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let(handles::add)
                }
            }
        }

        // 3. ApplicationsDetailsFragment: expose per-app Battery Saver strategy row (X2(boolean)) for system apps
        val detailsFragName = "com.miui.appmanager.fragment.ApplicationsDetailsFragment"
        val batteryRowDesc = DexKitCacheManager.getOrFindMethod("sc_app_detail_battery_row") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .declaredClass(detailsFragName)
                        .returnType("void")
                        .paramTypes("boolean")
                        .usingStrings("app_management_pref")
                )
            ).singleOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        } ?: DexMethodDescriptor(detailsFragName, "X2", listOf("boolean"))

        batteryRowDesc.resolve(classLoader)?.let { rowMethod ->
            ReflectHelper.hookSafe(module, "${id}_sysapp_battery_pref_row", rowMethod) { chain ->
                if (config.moduleEnabled && config.system.security.unlockSystemAppNetworkAndBattery) {
                    chain.proceed(arrayOf(true))
                } else {
                    chain.proceed()
                }
            }?.let(handles::add)
        }

        // 4. AppManageUtils: provide non-system ApplicationInfo copy only to battery-saver management UI
        ReflectHelper.loadClassOrNull(classLoader, "com.miui.appmanager.AppManageUtils")?.let { utilsCls ->
            utilsCls.declaredMethods.firstOrNull { m ->
                Modifier.isStatic(m.modifiers) &&
                    m.returnType == ApplicationInfo::class.java &&
                    m.parameterCount == 5 &&
                    m.parameterTypes[1] == PackageManager::class.java &&
                    m.parameterTypes[2] == String::class.java &&
                    m.parameterTypes[3] == Int::class.javaPrimitiveType &&
                    m.parameterTypes[4] == Int::class.javaPrimitiveType
            }?.apply { isAccessible = true }?.let { getAppInfoMethod ->
                ReflectHelper.hookSafe(module, "${id}_sysapp_power_mgmt_info", getAppInfoMethod) { chain ->
                    val orig = chain.proceed() as? ApplicationInfo ?: return@hookSafe null
                    if (!config.moduleEnabled || !config.system.security.unlockSystemAppNetworkAndBattery) {
                        return@hookSafe orig
                    }
                    if ((orig.flags and ApplicationInfo.FLAG_SYSTEM) == 0) {
                        return@hookSafe orig
                    }
                    val calledFromPowerMgmt = Thread.currentThread().stackTrace.any { frame ->
                        val cn = frame.className
                        cn.startsWith("com.miui.applicationmanagement.") ||
                            cn.startsWith("com.miui.powercenter.")
                    }
                    if (calledFromPowerMgmt) {
                        ApplicationInfo(orig).apply {
                            flags = flags and ApplicationInfo.FLAG_SYSTEM.inv()
                        }
                    } else {
                        orig
                    }
                }?.let(handles::add)
            }
        }
    }

    private fun installAppInfoDetailsHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val fragCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.appmanager.fragment.ApplicationsDetailsFragment"
        ) ?: return
        val titlePrefCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.appmanager.widget.AppDetailTitlePreference"
        )
        val prefCls = ReflectHelper.loadClassOrNull(classLoader, "androidx.preference.Preference")
        val prefGroupCls = ReflectHelper.loadClassOrNull(classLoader, "androidx.preference.PreferenceGroup")
        val prefCatCls = ReflectHelper.loadClassOrNull(classLoader, "androidx.preference.PreferenceCategory")
        val textPrefCls = ReflectHelper.loadClassOrNull(classLoader, "miuix.preference.TextPreference")

        val pkgInfoField = fragCls.declaredFields.firstOrNull { it.type == PackageInfo::class.java }
            ?.apply { isAccessible = true }
        val appInfoField = fragCls.declaredFields.firstOrNull { it.type == ApplicationInfo::class.java }
            ?.apply { isAccessible = true }
        val titlePrefField = if (titlePrefCls != null) {
            fragCls.declaredFields.firstOrNull { it.type == titlePrefCls }?.apply { isAccessible = true }
        } else {
            null
        }

        // 1. Tag AppDetailTitlePreference with package metadata in initView()
        ReflectHelper.findMethodExactOrR8(fragCls, "initView")?.let { initViewMethod ->
            ReflectHelper.hookAfter(module, "${id}_app_detail_tag_title", initViewMethod) { chain, _ ->
                val frag = chain.thisObject ?: return@hookAfter
                val pkgInfo = runCatching { pkgInfoField?.get(frag) as? PackageInfo }.getOrNull() ?: return@hookAfter
                val titlePref = runCatching { titlePrefField?.get(frag) }.getOrNull() ?: return@hookAfter
                val extras = ReflectHelper.invokeMethod(titlePref, "getExtras") as? Bundle ?: return@hookAfter
                extras.putString(EXTRA_GEEK_PKG, pkgInfo.packageName)
                extras.putLong(EXTRA_GEEK_VCODE, pkgInfo.longVersionCode)
                pkgInfo.applicationInfo?.let { ai ->
                    extras.putInt(EXTRA_GEEK_UID, ai.uid)
                    extras.putInt(EXTRA_GEEK_MIN_SDK, ai.minSdkVersion)
                    extras.putInt(EXTRA_GEEK_TARGET_SDK, ai.targetSdkVersion)
                }
            }?.let(handles::add)
        }

        // 2. AppDetailTitlePreference: tap icon to launch app, long-press label to copy package name, enrich version line
        if (titlePrefCls != null) {
            titlePrefCls.declaredMethods.firstOrNull {
                it.name == "onBindViewHolder" && it.parameterCount == 1
            }?.apply { isAccessible = true }?.let { bindMethod ->
                val iconField = titlePrefCls.declaredFields.firstOrNull { it.type == ImageView::class.java }
                    ?.apply { isAccessible = true }
                val iconUriField = ReflectHelper.findFieldOrNull(titlePrefCls, "b")

                ReflectHelper.hookAfter(module, "${id}_app_detail_title_bind", bindMethod) { chain, _ ->
                    if (!config.moduleEnabled || !config.system.security.enhanceAppInfoGeekDetails) return@hookAfter
                    val pref = chain.thisObject ?: return@hookAfter
                    val extras = ReflectHelper.invokeMethod(pref, "getExtras") as? Bundle
                    val pkg = extras?.getString(EXTRA_GEEK_PKG)?.takeIf { it.isNotBlank() }
                        ?: (runCatching { iconUriField?.get(pref) as? String }.getOrNull())
                            ?.substringAfter("://", "")
                            ?.takeIf { it.isNotBlank() }
                        ?: return@hookAfter

                    val iconView = runCatching { iconField?.get(pref) as? ImageView }.getOrNull()
                    if (iconView != null) {
                        iconView.isClickable = true
                        iconView.setOnClickListener { v ->
                            if (!config.moduleEnabled || !config.system.security.enhanceAppInfoGeekDetails) return@setOnClickListener
                            val ctx = v.context ?: return@setOnClickListener
                            val launchIntent = ctx.packageManager.getLaunchIntentForPackage(pkg)
                            if (launchIntent != null) {
                                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                runCatching { ctx.startActivity(launchIntent) }
                            } else {
                                Toast.makeText(ctx, pkg, Toast.LENGTH_SHORT).show()
                            }
                        }
                        iconView.setOnLongClickListener { v ->
                            copyTextWithToast(module, v.context, pkg)
                            true
                        }
                    }

                    val holder = chain.args.getOrNull(0)
                    val itemView = ReflectHelper.getFieldValue<View>(holder, "itemView")
                    if (itemView != null && extras != null && extras.containsKey(EXTRA_GEEK_VCODE)) {
                        val verId = itemView.resources.getIdentifier(
                            "app_manager_details_appversion",
                            "id",
                            itemView.context.packageName
                        )
                        val verTv = if (verId != 0) itemView.findViewById<TextView>(verId) else null
                        if (verTv != null) {
                            val curText = verTv.text?.toString().orEmpty()
                            val vCode = extras.getLong(EXTRA_GEEK_VCODE)
                            val suffix = " ($vCode)"
                            if (!curText.contains(suffix)) {
                                verTv.text = curText + suffix
                            }
                        }
                    }
                }?.let(handles::add)
            }
        }

        // 3. Append copyable geek metadata rows (Package, UID, SDKs, APK Path, Data Path) in onLoadFinished
        if (prefCls != null && prefGroupCls != null && prefCatCls != null && textPrefCls != null) {
            val catCtor = runCatching { prefCatCls.getDeclaredConstructor(Context::class.java) }.getOrNull()
            val textPrefCtor = runCatching { textPrefCls.getDeclaredConstructor(Context::class.java) }.getOrNull()
            val addPrefMethod = ReflectHelper.findMethodExactOrR8(prefGroupCls, "addPreference", prefCls)
            val removePrefMethod = ReflectHelper.findMethodExactOrR8(prefGroupCls, "removePreference", prefCls)
            val findPrefMethod = ReflectHelper.findMethodExactOrR8(
                fragCls,
                "findPreference",
                CharSequence::class.java
            )
            val getScreenMethod = ReflectHelper.findMethodExactOrR8(fragCls, "getPreferenceScreen")
            val getContextMethod = ReflectHelper.findMethodExactOrR8(fragCls, "getContext")

            fragCls.declaredMethods.filter {
                (it.name == "onLoadFinished" || it.name == "z3") && it.parameterCount == 2
            }.forEach { loadMethod ->
                loadMethod.isAccessible = true
                ReflectHelper.hookAfter(module, "${id}_app_detail_geek_${loadMethod.name}", loadMethod) { chain, _ ->
                    val frag = chain.thisObject ?: return@hookAfter
                    val screen = runCatching { getScreenMethod?.invoke(frag) }.getOrNull() ?: return@hookAfter
                    val existingCat = runCatching { findPrefMethod?.invoke(frag, GEEK_CATEGORY_KEY) }.getOrNull()

                    if (!config.moduleEnabled || !config.system.security.enhanceAppInfoGeekDetails) {
                        if (existingCat != null) {
                            runCatching { removePrefMethod?.invoke(screen, existingCat) }
                        }
                        return@hookAfter
                    }
                    if (existingCat != null || catCtor == null || textPrefCtor == null || addPrefMethod == null) {
                        return@hookAfter
                    }

                    val ctx = runCatching { getContextMethod?.invoke(frag) as? Context }.getOrNull() ?: return@hookAfter
                    val pkgInfo = runCatching { pkgInfoField?.get(frag) as? PackageInfo }.getOrNull() ?: return@hookAfter
                    val appInfo = (runCatching { appInfoField?.get(frag) as? ApplicationInfo }.getOrNull())
                        ?: pkgInfo.applicationInfo
                        ?: return@hookAfter

                    val category = runCatching { catCtor.newInstance(ctx) }.getOrNull() ?: return@hookAfter
                    ReflectHelper.invokeMethod(category, "setKey", GEEK_CATEGORY_KEY)
                    ReflectHelper.invokeMethod(
                        category,
                        "setTitle",
                        HookStrings.get(module, ctx, R.string.hook_app_info_title)
                    )
                    runCatching { addPrefMethod.invoke(screen, category) }

                    val rows = listOf(
                        Triple("hypergo_geek_pkg", R.string.hook_app_info_package, pkgInfo.packageName),
                        Triple(
                            "hypergo_geek_sdk",
                            R.string.hook_app_info_sdk_uid,
                            "minSdk ${appInfo.minSdkVersion} / targetSdk ${appInfo.targetSdkVersion} / UID ${appInfo.uid}"
                        ),
                        Triple("hypergo_geek_apk", R.string.hook_app_info_apk_path, appInfo.sourceDir.orEmpty()),
                        Triple("hypergo_geek_data", R.string.hook_app_info_data_dir, appInfo.dataDir.orEmpty())
                    )
                    for ((key, titleRes, value) in rows) {
                        if (value.isBlank()) continue
                        val item = runCatching { textPrefCtor.newInstance(ctx) }.getOrNull() ?: continue
                        ReflectHelper.invokeMethod(item, "setKey", key)
                        ReflectHelper.invokeMethod(item, "setTitle", HookStrings.get(module, ctx, titleRes))
                        ReflectHelper.invokeMethod(item, "setSummary", value)
                        ReflectHelper.invokeMethod(item, "setOnPreferenceClickListener", frag)
                        runCatching { addPrefMethod.invoke(category, item) }
                    }
                }?.let(handles::add)
            }

            fragCls.declaredMethods.firstOrNull {
                it.name == "onPreferenceClick" && it.parameterCount == 1
            }?.apply { isAccessible = true }?.let { clickMethod ->
                ReflectHelper.hookSafe(module, "${id}_app_detail_geek_copy", clickMethod) { chain ->
                    val pref = chain.args.getOrNull(0)
                    val key = ReflectHelper.invokeMethod(pref, "getKey") as? String
                    if (key != null && key.startsWith("hypergo_geek_")) {
                        val summary = (ReflectHelper.invokeMethod(pref, "getSummary") as? CharSequence)?.toString()
                        val ctx = ReflectHelper.invokeMethod(pref, "getContext") as? Context
                        if (!summary.isNullOrBlank() && ctx != null) {
                            copyTextWithToast(module, ctx, summary)
                            return@hookSafe true
                        }
                    }
                    chain.proceed()
                }?.let(handles::add)
            }
        }
    }

    private fun copyTextWithToast(module: XposedModule, context: Context?, text: String) {
        if (context == null || text.isBlank()) return
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("HyperGO", text))
            val message = HookStrings.get(module, context, R.string.hook_copied, text)
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    private fun installLowBatteryDialogHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // PowerNoticeUI (oh.v on OS4.0.6.0): R0() shows low battery dialog, D0() plays low battery sound
        val showLowDialogDesc = DexKitCacheManager.getOrFindMethod("sc_power_low_battery_dialog") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .returnType("void")
                        .paramCount(0)
                        .usingStrings("low_battery_dialog_disabled", "PowerNoticeUI")
                )
            ).singleOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        } ?: DexMethodDescriptor("oh.v", "R0")

        showLowDialogDesc.resolve(classLoader)?.let { method ->
            if (method.returnType == Void.TYPE) {
                ReflectHelper.hookSafe(module, "${id}_low_bat_dialog", method) { chain ->
                    if (config.moduleEnabled && config.system.security.hideLowBattery20Dialog) {
                        null
                    } else {
                        chain.proceed()
                    }
                }?.let(handles::add)
            }
        }

        val lowSoundDesc = DexKitCacheManager.getOrFindMethod("sc_power_low_battery_sound") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .returnType("void")
                        .paramCount(0)
                        .usingStrings("low_battery_sound", "playLowBatterySound")
                )
            ).singleOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        } ?: DexMethodDescriptor("oh.v", "D0")

        lowSoundDesc.resolve(classLoader)?.let { method ->
            if (method.returnType == Void.TYPE) {
                ReflectHelper.hookSafe(module, "${id}_low_bat_sound", method) { chain ->
                    if (config.moduleEnabled && config.system.security.hideLowBattery20Dialog) {
                        null
                    } else {
                        chain.proceed()
                    }
                }?.let(handles::add)
            }
        }
    }

    private fun installToolboxAndSidebarHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. Sidebar recommended apps loader (f4.l0.b() -> ArrayList on OS4.0.6.0)
        val sidebarRecDesc = DexKitCacheManager.getOrFindMethod("sc_sidebar_recommend_loader") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .paramCount(0)
                        .usingStrings("ANTI.V2RecommendLoader", " recommend apps (social=")
                )
            ).singleOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        } ?: DexMethodDescriptor("f4.l0", "b")

        sidebarRecDesc.resolve(classLoader)?.let { method ->
            if (ArrayList::class.java.isAssignableFrom(method.returnType)) {
                ReflectHelper.hookSafe(module, "${id}_sidebar_no_recommend", method) { chain ->
                    if (config.moduleEnabled && config.system.security.cleanSidebarGameVideoToolbox) {
                        ArrayList<Any>()
                    } else {
                        chain.proceed()
                    }
                }?.let(handles::add)
            }
        }

        // 2. Game Turbo floating startup & wild-mode toast suppression (ub.a1 on OS4.0.6.0)
        val gameToastClsName = DexKitCacheManager.getOrFindClass("sc_game_toast_wm") { bridge ->
            bridge.findClass(
                FindClass.create().matcher(
                    ClassMatcher.create()
                        .usingStrings("GameToastWindowManager", "showWildModeToastView: ")
                )
            ).singleOrNull()?.name
        } ?: "ub.a1"

        val gameToastCls = ReflectHelper.loadClassOrNull(classLoader, gameToastClsName)
            ?: ReflectHelper.loadClassOrNull(classLoader, "ub.a1")

        if (gameToastCls != null) {
            val wildToastDesc = DexKitCacheManager.getOrFindMethod("sc_game_wild_toast") { bridge ->
                val found = bridge.findMethod(
                    FindMethod.create().matcher(
                        MethodMatcher.create()
                            .declaredClass(gameToastCls.name)
                            .returnType("void")
                            .usingStrings("showWildModeToastView: ")
                    )
                ).singleOrNull() ?: return@getOrFindMethod null
                DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
            } ?: DexMethodDescriptor(gameToastCls.name, "X")

            val newWildDesc = DexKitCacheManager.getOrFindMethod("sc_game_new_wild_toast") { bridge ->
                val found = bridge.findMethod(
                    FindMethod.create().matcher(
                        MethodMatcher.create()
                            .declaredClass(gameToastCls.name)
                            .returnType("void")
                            .usingStrings("showNewWildModeToastView: ")
                    )
                ).singleOrNull() ?: return@getOrFindMethod null
                DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
            } ?: DexMethodDescriptor(gameToastCls.name, "V", listOf("android.view.View"))

            val winToastDesc = DexKitCacheManager.getOrFindMethod("sc_game_window_toast") { bridge ->
                val found = bridge.findMethod(
                    FindMethod.create().matcher(
                        MethodMatcher.create()
                            .declaredClass(gameToastCls.name)
                            .returnType("void")
                            .usingStrings("showWindowToastView: mHandler is null")
                    )
                ).singleOrNull() ?: return@getOrFindMethod null
                DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
            }

            val newWinToastDesc = DexKitCacheManager.getOrFindMethod("sc_game_new_win_toast") { bridge ->
                val found = bridge.findMethod(
                    FindMethod.create().matcher(
                        MethodMatcher.create()
                            .declaredClass(gameToastCls.name)
                            .returnType("void")
                            .usingStrings("showNewWindowToastView: ")
                    )
                ).singleOrNull() ?: return@getOrFindMethod null
                DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
            } ?: DexMethodDescriptor(gameToastCls.name, "W", listOf("boolean"))

            val candidates = listOfNotNull(
                wildToastDesc.resolve(classLoader),
                newWildDesc.resolve(classLoader),
                winToastDesc?.resolve(classLoader),
                newWinToastDesc.resolve(classLoader),
                gameToastCls.declaredMethods.firstOrNull {
                    it.name == "Z" && it.parameterCount == 4 && it.returnType == Void.TYPE
                }?.apply { isAccessible = true }
            ).distinct()

            for (m in candidates) {
                if (m.returnType == Void.TYPE) {
                    ReflectHelper.hookSafe(module, "${id}_game_toast_${m.name}", m) { chain ->
                        if (config.moduleEnabled && config.system.security.cleanSidebarGameVideoToolbox) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let(handles::add)
                }
            }
        }

        // 3. Video Toolbox thermal threshold override (hb.m.q() -> float on OS4.0.6.0)
        val videoTempDesc = DexKitCacheManager.getOrFindMethod("sc_video_toolbox_board_temp") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .returnType("float")
                        .paramCount(0)
                        .usingStrings("VideoToolboxTempMonitor", "read board temp fail, node=")
                )
            ).singleOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        } ?: DexMethodDescriptor("hb.m", "q")

        videoTempDesc.resolve(classLoader)?.let { tempMethod ->
            if (tempMethod.returnType == Float::class.javaPrimitiveType) {
                ReflectHelper.hookSafe(module, "${id}_video_temp_normal", tempMethod) { chain ->
                    if (config.moduleEnabled && config.system.security.cleanSidebarGameVideoToolbox) {
                        25.0f
                    } else {
                        chain.proceed()
                    }
                }?.let(handles::add)
            }
        }
    }

    private fun installNumericKeypadOrderHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val keypadCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.applicationlock.widget.MiuiNumericInputView"
        ) ?: return

        val rng = SecureRandom()
        for (ctor in keypadCls.declaredConstructors) {
            ctor.isAccessible = true
            ReflectHelper.hookAfter(module, "${id}_applock_shuffle_ctor_${ctor.parameterCount}", ctor) { chain, _ ->
                if (!config.moduleEnabled || !config.system.security.appLockShufflePin) return@hookAfter
                val root = chain.thisObject as? LinearLayout ?: return@hookAfter
                if (root.childCount != 4) return@hookAfter

                val row0 = root.getChildAt(0) as? ViewGroup ?: return@hookAfter
                val row1 = root.getChildAt(1) as? ViewGroup ?: return@hookAfter
                val row2 = root.getChildAt(2) as? ViewGroup ?: return@hookAfter
                val row3 = root.getChildAt(3) as? ViewGroup ?: return@hookAfter
                if (row0.childCount != 3 || row1.childCount != 3 || row2.childCount != 3 || row3.childCount != 3) {
                    return@hookAfter
                }

                val leftSpacer = row3.getChildAt(0)
                val rightSpacer = row3.getChildAt(2)
                val digits = ArrayList<View>(10).apply {
                    for (i in 0..2) add(row0.getChildAt(i))
                    for (i in 0..2) add(row1.getChildAt(i))
                    for (i in 0..2) add(row2.getChildAt(i))
                    add(row3.getChildAt(1))
                }
                Collections.shuffle(digits, rng)

                row0.removeAllViews()
                row1.removeAllViews()
                row2.removeAllViews()
                row3.removeAllViews()

                for (i in 0..2) row0.addView(digits[i])
                for (i in 3..5) row1.addView(digits[i])
                for (i in 6..8) row2.addView(digits[i])
                row3.addView(leftSpacer)
                row3.addView(digits[9])
                row3.addView(rightSpacer)
            }?.let(handles::add)
        }
    }

    private fun installUsbDialogAndA11yKeepHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. Auto-confirm USB install toggle page (AdbInstallVerifyActivity) without account/network prompt
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.permcenter.install.AdbInstallVerifyActivity"
        )?.let { verifyCls ->
            val applyMethod = ReflectHelper.findMethodExactOrR8(verifyCls, "z0")
            val isInputField = ReflectHelper.findFieldOrNull(verifyCls, "b")
            ReflectHelper.findMethodExactOrR8(verifyCls, "onCreate", Bundle::class.java)?.let { onCreate ->
                ReflectHelper.hookSafe(module, "${id}_usb_verify_autoconfirm", onCreate) { chain ->
                    if (!config.moduleEnabled || !config.system.security.bypassUsbInstallAndA11yGuard) {
                        return@hookSafe chain.proceed()
                    }
                    val act = chain.thisObject as? Activity ?: return@hookSafe chain.proceed()
                    if (applyMethod != null) {
                        val isInput = act.intent?.getBooleanExtra("is_input", false) ?: false
                        runCatching { isInputField?.setBoolean(act, isInput) }
                        val res = chain.proceed()
                        if (!act.isFinishing) {
                            runCatching { applyMethod.invoke(act) }
                            act.finish()
                        }
                        res
                    } else {
                        chain.proceed()
                    }
                }?.let(handles::add)
            }

            // Suppress network dialog (C0) and account prompt (y0) when auto-confirm is active
            ReflectHelper.findMethodExactOrR8(verifyCls, "C0")?.let { c0 ->
                if (c0.returnType == Void.TYPE) {
                    ReflectHelper.hookSafe(module, "${id}_usb_verify_skip_net_dlg", c0) { chain ->
                        if (config.moduleEnabled && config.system.security.bypassUsbInstallAndA11yGuard) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let(handles::add)
                }
            }
            ReflectHelper.findMethodExactOrR8(verifyCls, "y0", Bundle::class.java)?.let { y0 ->
                if (y0.returnType == Void.TYPE) {
                    ReflectHelper.hookSafe(module, "${id}_usb_verify_skip_login", y0) { chain ->
                        if (config.moduleEnabled && config.system.security.bypassUsbInstallAndA11yGuard) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let(handles::add)
                }
            }
        }

        // 2. Auto-allow per-install ADB confirmation prompt (AdbInstallActivity)
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.permcenter.install.AdbInstallActivity"
        )?.let { installCls ->
            val resultCodeField = ReflectHelper.findFieldOrNull(installCls, "a")
            val messengerField = ReflectHelper.findFieldOrNull(installCls, "c")
            val handlerField = ReflectHelper.findFieldOrNull(installCls, "m")
            val finishOnCreateField = ReflectHelper.findFieldOrNull(installCls, "finishOnCreate")
            val iMessengerStub = ReflectHelper.loadClassOrNull(classLoader, "android.os.IMessenger\$Stub")

            ReflectHelper.findMethodExactOrR8(installCls, "onActivityCreated")?.let { onActCreated ->
                ReflectHelper.hookSafe(module, "${id}_usb_install_auto_allow", onActCreated) { chain ->
                    if (!config.moduleEnabled || !config.system.security.bypassUsbInstallAndA11yGuard) {
                        return@hookSafe chain.proceed()
                    }
                    val act = chain.thisObject as? Activity ?: return@hookSafe chain.proceed()
                    val binder: IBinder? = act.intent?.extras?.getBinder("observer")
                    val messenger = if (binder != null && iMessengerStub != null) {
                        ReflectHelper.invokeStaticMethod(iMessengerStub, "asInterface", binder)
                    } else {
                        null
                    }
                    runCatching { handlerField?.set(act, Handler(Looper.getMainLooper())) }
                    if (messenger != null) {
                        runCatching { messengerField?.set(act, messenger) }
                    }
                    runCatching { resultCodeField?.setInt(act, -1) }
                    runCatching { finishOnCreateField?.setBoolean(act, true) }
                    act.finish()
                    null
                }?.let(handles::add)
            }
        }

        // 3. Preserve user-enabled Accessibility services against background auto-removal (v4.c.i(List) & n6.a.b)
        val a11yBatchRemoveDesc = DexKitCacheManager.getOrFindMethod("sc_a11y_batch_remove") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .returnType("java.util.List")
                        .paramTypes("java.util.List")
                        .usingStrings("enabled_accessibility_services")
                )
            ).singleOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        } ?: DexMethodDescriptor("v4.c", "i", listOf("java.util.List"))

        a11yBatchRemoveDesc.resolve(classLoader)?.let { removeMethod ->
            if (List::class.java.isAssignableFrom(removeMethod.returnType)) {
                ReflectHelper.hookSafe(module, "${id}_keep_a11y_batch", removeMethod) { chain ->
                    if (config.moduleEnabled && config.system.security.bypassUsbInstallAndA11yGuard) {
                        ArrayList<Any>()
                    } else {
                        chain.proceed()
                    }
                }?.let(handles::add)
            }
        }

        val a11ySingleCloseDesc = DexKitCacheManager.getOrFindMethod("sc_a11y_single_close") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .returnType("void")
                        .paramTypes("android.content.Context", "java.lang.String", "java.lang.String")
                        .usingStrings("AccessibilityUtils", "failed to close accessibility")
                )
            ).singleOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        } ?: DexMethodDescriptor(
            "n6.a",
            "b",
            listOf("android.content.Context", "java.lang.String", "java.lang.String")
        )

        a11ySingleCloseDesc.resolve(classLoader)?.let { closeMethod ->
            if (closeMethod.returnType == Void.TYPE) {
                ReflectHelper.hookSafe(module, "${id}_keep_a11y_single", closeMethod) { chain ->
                    if (config.moduleEnabled && config.system.security.bypassUsbInstallAndA11yGuard) {
                        null
                    } else {
                        chain.proceed()
                    }
                }?.let(handles::add)
            }
        }
    }

    companion object {
        private const val DRAIN_TYPE_SCREEN = 5
        private const val GEEK_CATEGORY_KEY = "hypergo_geek_category"
        private const val EXTRA_GEEK_PKG = "hypergo_pkg"
        private const val EXTRA_GEEK_VCODE = "hypergo_vcode"
        private const val EXTRA_GEEK_UID = "hypergo_uid"
        private const val EXTRA_GEEK_MIN_SDK = "hypergo_min_sdk"
        private const val EXTRA_GEEK_TARGET_SDK = "hypergo_target_sdk"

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
    }
}
