package com.eggfine.hypergo.hook.rules.comm

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.os.SystemClock
import com.eggfine.hypergo.hook.core.DexKitCacheManager
import com.eggfine.hypergo.hook.core.DexMethodDescriptor
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import org.luckypray.dexkit.query.FindMethod
import org.luckypray.dexkit.query.matchers.ClassMatcher
import org.luckypray.dexkit.query.matchers.MethodMatcher
import java.lang.reflect.Modifier

/**
 * HyperOS 4 (`OS4.0.6.0.XBLCNXM`, Android 17 / SDK 37) Messaging (`com.android.mms`) optimization:
 * 1. `mmsBlockAdsAndButtons`:
 *    - Blocks service-account `BottomMenu` (`allowMenuMode` & `getBottomMenu`).
 *    - Blocks B2C promotional message items (`com.android.mms.ui.j1#s()`, `f8365c0 == 11`).
 *    - Suppresses commercial action buttons and ad fetches (`MessageItemExtra.shouldHideButton`,
 *      `MessageItemExtra.needRequestAD`, `UnderstandButton.requestADInAdvance`, `UnderstandButton.needRequestAD`)
 *      while keeping OTP copy buttons (`isVerificationCodeCard`) and express delivery cards (`handleExpressType`) intact.
 * 2. `mmsAutoCopyOtp`:
 *    - Hooks `com.android.mms.transaction.VerificationCodeCopyReceiver.a(int, Context, Uri, String, String)`
 *      (`is_verification_code = true`, `function_type = "function_copy"`) and safely copies verified OTP codes
 *      to `ClipboardManager` on the main looper with sensitive clip extras and URI-level deduplication.
 * 3. `mmsDisableFraudTips`:
 *    - Suppresses overseas (`mRiskType == "11"`) and fraud (`mRiskType == "12"`) banners in
 *      `SmartContact`, `YellowPagePhone`, `YellowpageContactFetcher.fillYellowPageContact`,
 *      `x3.a.b(SmartContact, SmartContact)`, and `MessageItemExtra.getRiskType`.
 *    - Suppresses old-device prompt via `com.android.mms.storage.DevicesUtil.isOldDevice() -> false`.
 */
class MmsHookStrategy : HookStrategy {
    override val id: String = "mms_optimization"
    override val targetPackage: String = "com.android.mms"
    override val matchAllSubProcesses: Boolean = true

    private val mainHandler = Handler(Looper.getMainLooper())
    private val otpLock = Any()

    @Volatile
    private var lastCopiedSignature: String = ""

    @Volatile
    private var lastCopiedUptimeMs: Long = 0L

    override fun isEnabled(config: HookConfigStore): Boolean {
        val cm = config.system.commModem
        return config.moduleEnabled && (
            cm.mmsBlockAdsAndButtons ||
                cm.mmsAutoCopyOtp ||
                cm.mmsDisableFraudTips
            )
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        installBlockAdsAndButtonsHooks(module, classLoader, config, handles)
        installAutoCopyOtpHooks(module, classLoader, config, handles)
        installDisableFraudTipsHooks(module, classLoader, config, handles)

        return handles
    }

    private fun isBlockAdsActive(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.commModem.mmsBlockAdsAndButtons

    private fun isAutoCopyOtpActive(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.commModem.mmsAutoCopyOtp

    private fun isDisableFraudTipsActive(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.commModem.mmsDisableFraudTips

    private fun installBlockAdsAndButtonsHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. Service-account BottomMenu
        val bottomMenuCls = ReflectHelper.loadClassOrNull(classLoader, "com.miui.smsextra.ui.BottomMenu")
        if (bottomMenuCls != null) {
            ReflectHelper.findMethodExactOrR8(bottomMenuCls, "allowMenuMode", Context::class.java)?.let { m ->
                ReflectHelper.hookSafe(module, "mms_bottom_menu_allow", m) { chain ->
                    if (isBlockAdsActive(config)) false else chain.proceed()
                }?.let(handles::add)
            }
            for (m in bottomMenuCls.declaredMethods) {
                if (Modifier.isStatic(m.modifiers) &&
                    m.name == "getBottomMenu" &&
                    m.returnType == bottomMenuCls
                ) {
                    ReflectHelper.hookSafe(module, "mms_bottom_menu_get_${m.parameterCount}", m) { chain ->
                        if (isBlockAdsActive(config)) null else chain.proceed()
                    }?.let(handles::add)
                }
            }
        }

        // 2. MessageItemExtra & UnderstandButton commercial buttons / AD fetches
        // In UnderstandButton.bindUnderstandButton, handleExpressType() and isVerificationCodeCard()
        // execute BEFORE shouldHideButton() and needRequestAD(), so OTP copy and express tracking stay intact.
        val msgExtraCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.smsextra.internal.sdk.MessageItemExtra"
        )
        if (msgExtraCls != null) {
            ReflectHelper.findMethodExactOrR8(msgExtraCls, "shouldHideButton")?.let { m ->
                if (m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "mms_item_extra_should_hide_btn", m) { chain ->
                        if (isBlockAdsActive(config)) true else chain.proceed()
                    }?.let(handles::add)
                }
            }
            ReflectHelper.findMethodExactOrR8(
                msgExtraCls,
                "setHideButton",
                Boolean::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "mms_item_extra_set_hide_btn", m) { chain ->
                    if (isBlockAdsActive(config)) chain.proceed(arrayOf(true)) else chain.proceed()
                }?.let(handles::add)
            }
            ReflectHelper.findMethodExactOrR8(msgExtraCls, "needRequestAD")?.let { m ->
                if (m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "mms_item_extra_need_req_ad", m) { chain ->
                        if (isBlockAdsActive(config)) false else chain.proceed()
                    }?.let(handles::add)
                }
            }
            ReflectHelper.findMethodExactOrR8(msgExtraCls, "getADActions")?.let { m ->
                ReflectHelper.hookSafe(module, "mms_item_extra_get_ad_actions", m) { chain ->
                    if (isBlockAdsActive(config)) null else chain.proceed()
                }?.let(handles::add)
            }
        }

        val understandBtnCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.smsextra.ui.UnderstandButton"
        )
        if (understandBtnCls != null) {
            for (m in understandBtnCls.declaredMethods) {
                when (m.name) {
                    "requestADInAdvance" -> if (m.returnType == Void.TYPE) {
                        ReflectHelper.hookSafe(module, "mms_understand_req_ad_advance", m) { chain ->
                            if (isBlockAdsActive(config)) null else chain.proceed()
                        }?.let(handles::add)
                    }
                    "needRequestAD" -> if (m.returnType == Boolean::class.javaPrimitiveType) {
                        ReflectHelper.hookSafe(module, "mms_understand_need_req_ad", m) { chain ->
                            if (isBlockAdsActive(config)) false else chain.proceed()
                        }?.let(handles::add)
                    }
                }
            }
        }

        // 3. MessageItem (com.android.mms.ui.j1) B2C promo card type == 11 check
        val isAdTypeDesc = DexKitCacheManager.getOrFindMethod("mms_msg_item_is_ad_type11") { bridge ->
            bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .declaredClass(
                            ClassMatcher.create()
                                .usingStrings("understandMessageSync find cache success", "copyFileForCopy: copyToFile failed")
                        )
                        .returnType(Boolean::class.javaPrimitiveType!!)
                        .paramCount(0)
                        .usingNumbers(11)
                )
            ).singleOrNull()?.let { md ->
                DexMethodDescriptor(md.className, md.methodName, md.paramTypeNames)
            }
        }
        val isAdTypeMethod = isAdTypeDesc?.resolve(classLoader)
            ?: ReflectHelper.loadClassOrNull(classLoader, "com.android.mms.ui.j1")
                ?.let { ReflectHelper.findMethodExactOrR8(it, "s") }
                ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }

        if (isAdTypeMethod != null) {
            ReflectHelper.hookSafe(module, "mms_msg_item_is_ad_type11", isAdTypeMethod) { chain ->
                if (isBlockAdsActive(config)) false else chain.proceed()
            }?.let(handles::add)
        }
    }

    private fun installAutoCopyOtpHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val buildCopyIntentDesc = DexKitCacheManager.getOrFindMethod("mms_vc_copy_build_intent") { bridge ->
            bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .modifiers(Modifier.STATIC)
                        .returnType(Intent::class.java)
                        .usingStrings("extra_text", "is_verification_code", "function_copy")
                )
            ).singleOrNull()?.let { md ->
                DexMethodDescriptor(md.className, md.methodName, md.paramTypeNames)
            }
        }

        val buildCopyIntentMethod = buildCopyIntentDesc?.resolve(classLoader)
            ?: ReflectHelper.loadClassOrNull(
                classLoader,
                "com.android.mms.transaction.VerificationCodeCopyReceiver"
            )?.declaredMethods?.firstOrNull { m ->
                Modifier.isStatic(m.modifiers) &&
                    m.returnType == Intent::class.java &&
                    m.parameterTypes.any { it == Context::class.java } &&
                    m.parameterTypes.any { it == String::class.java }
            }

        if (buildCopyIntentMethod != null) {
            ReflectHelper.hookAfter(module, "mms_auto_copy_otp_intent", buildCopyIntentMethod) { chain, result ->
                if (!isAutoCopyOtpActive(config)) return@hookAfter
                val context = chain.args.firstOrNull { it is Context } as? Context ?: return@hookAfter
                val intent = result as? Intent
                if (intent != null && !intent.getBooleanExtra("is_verification_code", false)) {
                    return@hookAfter
                }
                val rawOtp = intent?.getStringExtra("extra_text")
                    ?: (chain.args.getOrNull(3) as? String)
                    ?: return@hookAfter
                val uriStr = (intent?.data ?: (chain.args.firstOrNull { it is Uri } as? Uri))?.toString().orEmpty()
                copyVerifiedOtpSafely(module, context, rawOtp, uriStr)
            }?.let(handles::add)
        }
    }

    private fun copyVerifiedOtpSafely(
        module: XposedModule,
        context: Context,
        rawOtp: String,
        uriStr: String
    ) {
        val otp = rawOtp.trim()
        if (!isLikelyOtpToken(otp)) return

        val now = SystemClock.uptimeMillis()
        val signature = if (uriStr.isNotEmpty()) "$uriStr|$otp" else otp
        synchronized(otpLock) {
            if (uriStr.isNotEmpty()) {
                if (signature == lastCopiedSignature && (now - lastCopiedUptimeMs) < 120_000L) {
                    return
                }
            } else if (signature == lastCopiedSignature && (now - lastCopiedUptimeMs) < 15_000L) {
                return
            }
            lastCopiedSignature = signature
            lastCopiedUptimeMs = now
        }

        val appCtx = context.applicationContext ?: context
        val task = Runnable {
            runCatching {
                val cm = appCtx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return@runCatching
                val clip = ClipData.newPlainText("verification_code", otp)
                val extras = PersistableBundle().apply {
                    putBoolean("mms_is_ververification_code", true)
                    putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                }
                clip.description.extras = extras
                cm.setPrimaryClip(clip)
            }.onFailure { t ->
                HookLogger.codedWarn(
                    module = module,
                    code = "LSM-MMS-001",
                    event = "auto_copy_otp_failed",
                    target = "ClipboardManager",
                    reason = t.javaClass.simpleName,
                    recover = "ignore"
                )
            }
        }

        if (Looper.myLooper() == Looper.getMainLooper()) {
            task.run()
        } else {
            mainHandler.post(task)
        }
    }

    private fun isLikelyOtpToken(token: String): Boolean {
        if (token.length !in 4..12) return false
        var hasDigit = false
        for (ch in token) {
            if (ch.isDigit()) {
                hasDigit = true
            } else if (!ch.isLetter() && ch != '-') {
                return false
            }
        }
        return hasDigit
    }

    private fun installDisableFraudTipsHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. SmartContact & YellowPagePhone boolean risk checks
        val riskFlagTargets = listOf(
            "com.miui.smsextra.sdk.SmartContact",
            "com.miui.smsextra.internal.sdk.xiaomi.YellowPagePhone"
        )
        for (clsName in riskFlagTargets) {
            val cls = ReflectHelper.loadClassOrNull(classLoader, clsName) ?: continue
            for (methodName in listOf("isRiskyNumber", "isDefraudNumber")) {
                ReflectHelper.findMethodExactOrR8(cls, methodName)?.let { m ->
                    if (m.returnType == Boolean::class.javaPrimitiveType) {
                        ReflectHelper.hookSafe(
                            module,
                            "mms_risk_${cls.simpleName}_$methodName",
                            m
                        ) { chain ->
                            if (isDisableFraudTipsActive(config)) false else chain.proceed()
                        }?.let(handles::add)
                    }
                }
            }
        }

        // 2. Clear mRiskType ("11" overseas / "12" fraud) and mRiskText on SmartContact
        val smartContactCls = ReflectHelper.loadClassOrNull(classLoader, "com.miui.smsextra.sdk.SmartContact")
        val ypPhoneCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.smsextra.internal.sdk.xiaomi.YellowPagePhone"
        )
        val ypFetcherCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.smsextra.internal.sdk.xiaomi.YellowpageContactFetcher"
        )
        if (ypFetcherCls != null && smartContactCls != null && ypPhoneCls != null) {
            ReflectHelper.findMethodExactOrR8(
                ypFetcherCls,
                "fillYellowPageContact",
                smartContactCls,
                ypPhoneCls
            )?.let { m ->
                ReflectHelper.hookAfter(module, "mms_yp_fill_contact_risk", m) { chain, _ ->
                    if (isDisableFraudTipsActive(config)) {
                        clearSmartContactRiskFields(chain.args.getOrNull(0))
                    }
                }?.let(handles::add)
            }
        }

        val fillB2cDesc = DexKitCacheManager.getOrFindMethod("mms_fill_smart_contact_b2c") { bridge ->
            bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .modifiers(Modifier.STATIC)
                        .returnType(Void.TYPE)
                        .usingStrings("fillSmartContactByB2c: old smart contact is not null")
                )
            ).singleOrNull()?.let { md ->
                DexMethodDescriptor(md.className, md.methodName, md.paramTypeNames)
            }
        }
        val fillB2cMethod = fillB2cDesc?.resolve(classLoader)
            ?: if (smartContactCls != null) {
                ReflectHelper.loadClassOrNull(classLoader, "x3.a")?.let { cls ->
                    ReflectHelper.findMethodExactOrR8(cls, "b", smartContactCls, smartContactCls)
                }
            } else {
                null
            }

        if (fillB2cMethod != null) {
            ReflectHelper.hookAfter(module, "mms_b2c_fill_contact_risk", fillB2cMethod) { chain, _ ->
                if (isDisableFraudTipsActive(config)) {
                    for (arg in chain.args) {
                        clearSmartContactRiskFields(arg)
                    }
                }
            }?.let(handles::add)
        }

        // MessageItemExtra.getRiskType() dynamic override
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.smsextra.internal.sdk.MessageItemExtra"
        )?.let { extraCls ->
            ReflectHelper.findMethodExactOrR8(extraCls, "getRiskType")?.let { m ->
                if (m.returnType == String::class.java) {
                    ReflectHelper.hookSafe(module, "mms_item_extra_get_risk_type", m) { chain ->
                        if (isDisableFraudTipsActive(config)) "" else chain.proceed()
                    }?.let(handles::add)
                }
            }
        }

        // 3. DevicesUtil.isOldDevice() -> false
        val isOldDeviceDesc = DexKitCacheManager.getOrFindMethod("mms_devices_util_is_old") { bridge ->
            bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .modifiers(Modifier.STATIC)
                        .returnType(Boolean::class.javaPrimitiveType!!)
                        .paramCount(0)
                        .usingStrings("current device is old device:", "isOld")
                )
            ).singleOrNull()?.let { md ->
                DexMethodDescriptor(md.className, md.methodName, md.paramTypeNames)
            }
        }
        val isOldMethod = isOldDeviceDesc?.resolve(classLoader)
            ?: ReflectHelper.loadClassOrNull(classLoader, "com.android.mms.storage.DevicesUtil")
                ?.let { ReflectHelper.findMethodExactOrR8(it, "isOldDevice") }

        if (isOldMethod != null && isOldMethod.returnType == Boolean::class.javaPrimitiveType) {
            ReflectHelper.hookSafe(module, "mms_devices_util_is_old", isOldMethod) { chain ->
                if (isDisableFraudTipsActive(config)) false else chain.proceed()
            }?.let(handles::add)
        }
    }

    private fun clearSmartContactRiskFields(contact: Any?) {
        if (contact == null) return
        val riskType = ReflectHelper.getFieldValue<String>(contact, "mRiskType")
        if (!riskType.isNullOrEmpty()) {
            ReflectHelper.setFieldValue(contact, "mRiskType", "")
            ReflectHelper.setFieldValue(contact, "mRiskText", "")
        }
    }
}
