package com.eggfine.hypergo.hook.rules.ai

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.provider.Settings
import com.eggfine.hypergo.hook.core.DexKitCacheManager
import com.eggfine.hypergo.hook.core.DexMethodDescriptor
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import org.luckypray.dexkit.query.FindMethod
import org.luckypray.dexkit.query.matchers.MethodMatcher
import java.io.File
import java.io.InputStream
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.concurrent.atomic.AtomicBoolean

private const val PKG_VOICEASSIST = "com.miui.voiceassist"
private const val GLOBAL_KEY_RECOGNIZE_BLACKLIST = "xiaoai_recognize_appblacklist"
private const val EMPTY_RECOGNIZE_BLACKLIST_JSON = "{\"xiaoai_recognize_appblacklist\":[]}"

/**
 * HyperOS 4 Super XiaoAi (`com.miui.voiceassist`) openness strategy:
 * 1. Recognize blacklist unlock (`xiaoai_recognize_appblacklist`, 24 blocked apps on device)
 * 2. AI watermark removal (screen translation, photo translation, AI image preview/save, Glide transform)
 * 3. Any-browser link opening (removes `com.android.browser` & `mibrowser://` hardcoding)
 *
 * Bytecode-verified against real Xiaomi 17 Pro (`OS4.0.6.0.XBLCNXM`, 254 MB, 32 DEXes).
 * Uses Tier-1 verified plaintext/marker reflection first (<1 ms, 0 native RAM) and falls back
 * to scoped/excluded-package `DexKitCacheManager` queries only if a future OTA shifts R8 names.
 */
class VoiceAssistHookStrategy : HookStrategy {
    override val id: String = "hyper_ai_voiceassist"
    override val targetPackage: String = PKG_VOICEASSIST
    override val matchAllSubProcesses: Boolean = true

    private val blacklistSyncedOnce = AtomicBoolean(false)

    @Volatile
    private var cachedAivsRedirectRoot: String? = null

    override fun isEnabled(config: HookConfigStore): Boolean {
        if (!config.moduleEnabled) return false
        val ai = config.system.hyperAi
        return ai.unlockRecognizeBlacklist ||
            ai.removeAllAiWatermarks ||
            ai.openAiLinksInAnyBrowser ||
            ai.xiaoaiCustomSearchEngineUrl.isNotBlank() ||
            ai.redirectAivsFolder
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        val ai = config.system.hyperAi

        if (ai.unlockRecognizeBlacklist) {
            installRecognizeBlacklistHooks(module, classLoader, config, handles)
        }
        if (ai.removeAllAiWatermarks) {
            installWatermarkHooks(module, classLoader, config, handles)
        }
        if (ai.openAiLinksInAnyBrowser || ai.xiaoaiCustomSearchEngineUrl.isNotBlank()) {
            installAnyBrowserHooks(module, classLoader, config, handles)
        }
        if (ai.redirectAivsFolder) {
            installAivsRedirectHooks(module, config, handles)
        }

        return handles
    }

    private fun installRecognizeBlacklistHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. ScreenRecognitionPackageBlackConfig.getXiaoai_recognize_appblacklist() (unobfuscated)
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.xiaoaiupdate.cloudconfig.ScreenRecognitionPackageBlackConfig"
        )?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "getXiaoai_recognize_appblacklist")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_black_config_get", m) { chain ->
                    if (config.moduleEnabled && config.system.hyperAi.unlockRecognizeBlacklist) {
                        emptyList<String>()
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        // 2. g02.d0 (ScreenRecognitionTwoFingersLongPressConfig).checkPackageNameInAppBlackList()
        val checkInBlackMethod = resolveVoiceAssistMethod(
            classLoader = classLoader,
            knownClass = "g02.d0",
            knownMethod = "checkPackageNameInAppBlackList",
            paramTypes = emptyArray(),
            expectedReturn = Boolean::class.javaPrimitiveType,
            cacheKey = "va_recognize_check_pkg_blacklist"
        ) { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(THIRD_PARTY_EXCLUDE_PACKAGES)
                    matcher(
                        MethodMatcher.create()
                            .name("checkPackageNameInAppBlackList")
                            .returnType("boolean")
                            .paramCount(0)
                            .usingStrings("checkPackageNameInAppBlackList start")
                    )
                }
            ).firstOrNull() ?: return@resolveVoiceAssistMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }

        checkInBlackMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_check_pkg_blacklist", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.unlockRecognizeBlacklist) {
                    false
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        // 3. g02.y (RecognizeAppBlackListStreamReader): containsPackage & intersectInstalled
        val streamContainsMethod = resolveVoiceAssistMethod(
            classLoader = classLoader,
            knownClass = "g02.y",
            knownMethod = "containsPackage",
            paramTypes = arrayOf(InputStream::class.java, String::class.java),
            expectedReturn = Boolean::class.javaPrimitiveType,
            cacheKey = "va_blacklist_stream_contains"
        ) { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(THIRD_PARTY_EXCLUDE_PACKAGES)
                    matcher(
                        MethodMatcher.create()
                            .name("containsPackage")
                            .returnType("boolean")
                            .paramTypes("java.io.InputStream", "java.lang.String")
                            .usingStrings("containsPackage io error")
                    )
                }
            ).firstOrNull() ?: return@resolveVoiceAssistMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }

        streamContainsMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_stream_contains_pkg", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.unlockRecognizeBlacklist) {
                    false
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        val streamIntersectMethod = resolveVoiceAssistMethod(
            classLoader = classLoader,
            knownClass = "g02.y",
            knownMethod = "intersectInstalled",
            paramTypes = arrayOf(InputStream::class.java, Set::class.java),
            expectedReturn = List::class.java,
            cacheKey = "va_blacklist_stream_intersect"
        ) { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(THIRD_PARTY_EXCLUDE_PACKAGES)
                    matcher(
                        MethodMatcher.create()
                            .name("intersectInstalled")
                            .returnType("java.util.List")
                            .paramTypes("java.io.InputStream", "java.util.Set")
                            .usingStrings("intersectInstalled io error")
                    )
                }
            ).firstOrNull() ?: return@resolveVoiceAssistMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }

        streamIntersectMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_stream_intersect", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.unlockRecognizeBlacklist) {
                    ArrayList<String>()
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        // 4. g02.e$a (BlackListWriter settings writer).putGlobal(String, String)
        // Ensures Settings.Global["xiaoai_recognize_appblacklist"] (read by miui-services.jar) receives empty JSON.
        val putGlobalMethod = resolveVoiceAssistMethod(
            classLoader = classLoader,
            knownClass = "g02.e\$a",
            knownMethod = "putGlobal",
            paramTypes = arrayOf(String::class.java, String::class.java),
            expectedReturn = Void.TYPE,
            cacheKey = "va_blacklist_writer_put_global"
        ) { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(THIRD_PARTY_EXCLUDE_PACKAGES)
                    matcher(
                        MethodMatcher.create()
                            .name("putGlobal")
                            .returnType("void")
                            .paramTypes("java.lang.String", "java.lang.String")
                            .usingStrings("putGlobal skipped: BaseLibrary not initialized")
                    )
                }
            ).firstOrNull() ?: return@resolveVoiceAssistMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }

        putGlobalMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_writer_put_global", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.unlockRecognizeBlacklist) {
                    val key = chain.args.getOrNull(0) as? String
                    if (key == GLOBAL_KEY_RECOGNIZE_BLACKLIST) {
                        return@hookSafe chain.proceed(
                            arrayOf<Any?>(key, EMPTY_RECOGNIZE_BLACKLIST_JSON)
                        )
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

        // 5. g02.e (BlackListWriter).writePreComputedToSettings(List, b)
        val writePreComputedMethod = ReflectHelper.loadClassOrNull(classLoader, "g02.e")?.let { cls ->
            cls.declaredMethods.firstOrNull {
                it.name == "writePreComputedToSettings" && it.parameterCount == 2
            }?.apply { isAccessible = true }
        } ?: DexKitCacheManager.getOrFindMethod("va_blacklist_write_precomputed") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(THIRD_PARTY_EXCLUDE_PACKAGES)
                    matcher(
                        MethodMatcher.create()
                            .name("writePreComputedToSettings")
                            .paramCount(2)
                            .usingStrings(GLOBAL_KEY_RECOGNIZE_BLACKLIST)
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        writePreComputedMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_write_precomputed", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.unlockRecognizeBlacklist) {
                    val writer = chain.args.getOrNull(1)
                    return@hookSafe chain.proceed(arrayOf<Any?>(emptyList<String>(), writer))
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

        // 6. Sync stale Settings.Global["xiaoai_recognize_appblacklist"] once on Application.onCreate
        // so miui-services.jar immediately observes an empty blacklist without waiting for a cloud push.
        ReflectHelper.findMethodExactOrR8(Application::class.java, "onCreate")?.let { onCreateMethod ->
            ReflectHelper.hookSafe(module, "${id}_app_oncreate_sync_blacklist", onCreateMethod) { chain ->
                val res = chain.proceed()
                if (blacklistSyncedOnce.compareAndSet(false, true)) {
                    val app = chain.thisObject as? Application
                    if (app != null && config.moduleEnabled && config.system.hyperAi.unlockRecognizeBlacklist) {
                        Thread({
                            runCatching {
                                val cr = app.contentResolver ?: return@runCatching
                                val current = Settings.Global.getString(cr, GLOBAL_KEY_RECOGNIZE_BLACKLIST)
                                if (current != null && current != EMPTY_RECOGNIZE_BLACKLIST_JSON) {
                                    Settings.Global.putString(
                                        cr,
                                        GLOBAL_KEY_RECOGNIZE_BLACKLIST,
                                        EMPTY_RECOGNIZE_BLACKLIST_JSON
                                    )
                                    HookLogger.info(
                                        module,
                                        "va_recognize_blacklist_cleared",
                                        "prevLen=${current.length}"
                                    )
                                }
                            }
                        }, "HyperGO-VA-BlacklistSync").apply {
                            isDaemon = true
                            start()
                        }
                    }
                }
                res
            }?.let { handles.add(it) }
        }
    }

    private fun installWatermarkHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. b61.e (TranslationBitmapUtil).drawTextOnBitmap(Bitmap, b61.e$a) -> return original Bitmap
        val drawTextOnBitmapMethod = findTaggedClassMethod(
            classLoader = classLoader,
            knownClass = "b61.e",
            tagField = "b",
            expectedTag = "TranslationBitmapUtil"
        ) { cls ->
            cls.declaredMethods.firstOrNull { m ->
                m.name == "drawTextOnBitmap" &&
                    m.parameterCount == 2 &&
                    m.parameterTypes[0] == Bitmap::class.java &&
                    m.returnType == Bitmap::class.java
            }
        } ?: DexKitCacheManager.getOrFindMethod("va_wm_translation_draw_text") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(THIRD_PARTY_EXCLUDE_PACKAGES)
                    matcher(
                        MethodMatcher.create()
                            .name("drawTextOnBitmap")
                            .returnType("android.graphics.Bitmap")
                            .paramCount(2)
                            .usingStrings("drawTextOnBitmap, width = ")
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        drawTextOnBitmapMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_wm_translation_draw_text", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.removeAllAiWatermarks) {
                    val original = chain.args.getOrNull(0) as? Bitmap
                    if (original != null) return@hookSafe original
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

        // 2. com.xiaomi.voiceassist.view.TranslationRootView (unobfuscated): (Bitmap) -> Bitmap (`r`)
        ReflectHelper.loadClassOrNull(classLoader, "com.xiaomi.voiceassist.view.TranslationRootView")
            ?.let { cls ->
                val wmMethod = cls.declaredMethods.firstOrNull { m ->
                    m.parameterCount == 1 &&
                        m.parameterTypes[0] == Bitmap::class.java &&
                        m.returnType == Bitmap::class.java
                }
                wmMethod?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_wm_translation_root_view", m) { chain ->
                        if (config.moduleEnabled && config.system.hyperAi.removeAllAiWatermarks) {
                            val original = chain.args.getOrNull(0) as? Bitmap
                            if (original != null) return@hookSafe original
                        }
                        chain.proceed()
                    }?.let { handles.add(it) }
                }
            }

        // 3. gs1.c0 (TranslateWaterMark).addTextWatermark(Bitmap, Context, String) -> return original Bitmap
        val translateAddTextWmMethod = findTaggedClassMethod(
            classLoader = classLoader,
            knownClass = "gs1.c0",
            tagField = "a",
            expectedTag = "TranslateWaterMark"
        ) { cls ->
            ReflectHelper.findMethodExactOrR8(
                cls,
                "addTextWatermark",
                Bitmap::class.java,
                Context::class.java,
                String::class.java
            )
        } ?: DexKitCacheManager.getOrFindMethod("va_wm_translate_add_text") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(THIRD_PARTY_EXCLUDE_PACKAGES)
                    matcher(
                        MethodMatcher.create()
                            .name("addTextWatermark")
                            .returnType("android.graphics.Bitmap")
                            .paramTypes("android.graphics.Bitmap", "android.content.Context", "java.lang.String")
                            .usingStrings("MiSans-medium")
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        translateAddTextWmMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_wm_translate_add_text", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.removeAllAiWatermarks) {
                    val original = chain.args.getOrNull(0) as? Bitmap
                    if (original != null) return@hookSafe original
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

        // 4. ImagePreviewActivity.composeWatermarkIfNeeded$business_release(Bitmap, int) (unobfuscated)
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.voiceassistant.markdown.spans.image.ImagePreviewActivity"
        )?.let { cls ->
            val composeMethod = cls.declaredMethods.firstOrNull { m ->
                m.name.startsWith("composeWatermarkIfNeeded") &&
                    m.parameterCount == 2 &&
                    m.parameterTypes[0] == Bitmap::class.java &&
                    m.parameterTypes[1] == Int::class.javaPrimitiveType &&
                    m.returnType == Bitmap::class.java
            }
            composeMethod?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_wm_image_preview", m) { chain ->
                    if (config.moduleEnabled && config.system.hyperAi.removeAllAiWatermarks) {
                        val original = chain.args.getOrNull(0) as? Bitmap
                        if (original != null) return@hookSafe original
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 5. kf1.z (AiImageTools).composeAiImageWatermark(Context, Bitmap) -> return fresh clean Bitmap copy
        // Returning a fresh copy prevents recycled-bitmap crashes in `composeAiImageWatermarkFromUri`
        // (whose finally block recycles `oriBitmap`) and in `ImagePreviewActivity`.
        val composeAiImgWmMethod = resolveVoiceAssistMethod(
            classLoader = classLoader,
            knownClass = "kf1.z",
            knownMethod = "composeAiImageWatermark",
            paramTypes = arrayOf(Context::class.java, Bitmap::class.java),
            expectedReturn = Bitmap::class.java,
            cacheKey = "va_wm_ai_image_compose"
        ) { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(THIRD_PARTY_EXCLUDE_PACKAGES)
                    matcher(
                        MethodMatcher.create()
                            .name("composeAiImageWatermark")
                            .returnType("android.graphics.Bitmap")
                            .paramTypes("android.content.Context", "android.graphics.Bitmap")
                            .usingStrings("composeAiImageWatermark watermark size")
                    )
                }
            ).firstOrNull() ?: return@resolveVoiceAssistMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }

        composeAiImgWmMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_wm_ai_image_compose", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.removeAllAiWatermarks) {
                    val ori = chain.args.getOrNull(1) as? Bitmap
                    if (ori != null && !ori.isRecycled) {
                        val rawCfg = ori.config ?: Bitmap.Config.ARGB_8888
                        val copyCfg = if (rawCfg == Bitmap.Config.HARDWARE) {
                            Bitmap.Config.ARGB_8888
                        } else {
                            rawCfg
                        }
                        val copy = runCatching { ori.copy(copyCfg, true) }.getOrNull()
                        if (copy != null) {
                            if (ori.density > 0) {
                                copy.density = ori.density
                            }
                            return@hookSafe copy
                        }
                        return@hookSafe ori
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

        // 6. bw1.b (WatermarkTransformation) Glide BitmapTransformation -> return toTransform unmodified
        val glideWmTransformMethod = findTaggedClassMethod(
            classLoader = classLoader,
            knownClass = "bw1.b",
            tagField = "g",
            expectedTag = "WatermarkTransformation"
        ) { cls ->
            cls.declaredMethods.firstOrNull { m ->
                m.parameterCount == 4 &&
                    m.parameterTypes[1] == Bitmap::class.java &&
                    m.parameterTypes[2] == Int::class.javaPrimitiveType &&
                    m.parameterTypes[3] == Int::class.javaPrimitiveType &&
                    m.returnType == Bitmap::class.java
            }
        } ?: DexKitCacheManager.getOrFindMethod("va_wm_glide_transform") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(THIRD_PARTY_EXCLUDE_PACKAGES)
                    matcher(
                        MethodMatcher.create()
                            .returnType("android.graphics.Bitmap")
                            .paramCount(4)
                            .usingStrings("WatermarkTransformation", "transform distRect = ")
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        glideWmTransformMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_wm_glide_transform", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.removeAllAiWatermarks) {
                    val toTransform = chain.args.getOrNull(1) as? Bitmap
                    if (toTransform != null) return@hookSafe toTransform
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }
    }

    private fun installAnyBrowserHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. IntentUtilsWrapper.startBrowserNotHandleBoard(String website, boolean noNeedUnlock) (unobfuscated)
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.voiceassistant.instruction.utils.IntentUtilsWrapper"
        )?.let { wrapperCls ->
            val startBrowserMethod = ReflectHelper.findMethodExactOrR8(
                wrapperCls,
                "startBrowserNotHandleBoard",
                String::class.java,
                Boolean::class.javaPrimitiveType!!
            )
            val startNotHandleBoard = ReflectHelper.findMethodExactOrR8(
                wrapperCls,
                "startActivityNotHandleBoard",
                Intent::class.java,
                Boolean::class.javaPrimitiveType!!
            )
            if (startBrowserMethod != null && startNotHandleBoard != null) {
                ReflectHelper.hookSafe(module, "${id}_browser_wrapper_start", startBrowserMethod) { chain ->
                    if (config.moduleEnabled) {
                        val ai = config.system.hyperAi
                        val website = chain.args.getOrNull(0) as? String
                        val noNeedUnlock = chain.args.getOrNull(1) as? Boolean ?: false
                        val rewrittenSearch = HyperAiBrowserHelper.rewriteSearchUrl(
                            website,
                            ai.xiaoaiCustomSearchEngineUrl
                        )
                        val effectiveUrl = rewrittenSearch ?: website
                        if (ai.openAiLinksInAnyBrowser && !effectiveUrl.isNullOrBlank()) {
                            val cleanIntent = HyperAiBrowserHelper.buildOpenUrlIntent(
                                rawUrl = effectiveUrl,
                                resizeable = true
                            )
                            startNotHandleBoard.invoke(null, cleanIntent, noNeedUnlock)
                            return@hookSafe null
                        }
                        if (rewrittenSearch != null) {
                            return@hookSafe chain.proceed(arrayOf<Any?>(rewrittenSearch, noNeedUnlock))
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 2. com.xiaomi.voiceassistant.utils.o8 (ThirdAppUtils).getBrowserIntent(String)
        val thirdAppBrowserMethod = findTaggedClassMethod(
            classLoader = classLoader,
            knownClass = "com.xiaomi.voiceassistant.utils.o8",
            tagField = "b",
            expectedTag = "ThirdAppUtils"
        ) { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "getBrowserIntent", String::class.java)
        } ?: DexKitCacheManager.getOrFindMethod("va_browser_third_app_intent") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    searchPackages("com.xiaomi.voiceassistant.utils")
                    matcher(
                        MethodMatcher.create()
                            .name("getBrowserIntent")
                            .returnType("android.content.Intent")
                            .paramTypes("java.lang.String")
                            .usingStrings("mibrowser://home?origin=contentextension&web_url=")
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        thirdAppBrowserMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_browser_third_app_intent", m) { chain ->
                if (config.moduleEnabled) {
                    val ai = config.system.hyperAi
                    val url = chain.args.getOrNull(0) as? String
                    val rewrittenSearch = HyperAiBrowserHelper.rewriteSearchUrl(
                        url,
                        ai.xiaoaiCustomSearchEngineUrl
                    )
                    val effectiveUrl = rewrittenSearch ?: url
                    if (ai.openAiLinksInAnyBrowser && !effectiveUrl.isNullOrBlank()) {
                        return@hookSafe HyperAiBrowserHelper.buildOpenUrlIntent(
                            rawUrl = effectiveUrl,
                            resizeable = true
                        )
                    }
                    if (rewrittenSearch != null) {
                        return@hookSafe chain.proceed(arrayOf(rewrittenSearch))
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

        // 3. com.xiaomi.voiceassistant.utils.t2 (IntentUtils): openInBrowser(String) & sendIntentInner(h)
        val intentUtilsOpenInBrowser = findTaggedClassMethod(
            classLoader = classLoader,
            knownClass = "com.xiaomi.voiceassistant.utils.t2",
            tagField = "a",
            expectedTag = "IntentUtils"
        ) { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "openInBrowser", String::class.java)
        } ?: DexKitCacheManager.getOrFindMethod("va_browser_intent_utils_open") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    searchPackages("com.xiaomi.voiceassistant.utils")
                    matcher(
                        MethodMatcher.create()
                            .name("openInBrowser")
                            .returnType("android.content.Intent")
                            .paramTypes("java.lang.String")
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        intentUtilsOpenInBrowser?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_browser_open_in_browser", m) { chain ->
                if (config.moduleEnabled) {
                    val ai = config.system.hyperAi
                    val url = chain.args.getOrNull(0) as? String
                    val rewrittenSearch = HyperAiBrowserHelper.rewriteSearchUrl(
                        url,
                        ai.xiaoaiCustomSearchEngineUrl
                    )
                    val effectiveUrl = rewrittenSearch ?: url
                    if (ai.openAiLinksInAnyBrowser && !effectiveUrl.isNullOrBlank()) {
                        return@hookSafe HyperAiBrowserHelper.buildOpenUrlIntent(rawUrl = effectiveUrl)
                    }
                    if (rewrittenSearch != null) {
                        return@hookSafe chain.proceed(arrayOf(rewrittenSearch))
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

        val intentUtilsCls = intentUtilsOpenInBrowser?.declaringClass
            ?: ReflectHelper.loadClassOrNull(classLoader, "com.xiaomi.voiceassistant.utils.t2")

        val sendIntentInnerMethod = intentUtilsCls?.let { cls ->
            cls.declaredMethods.firstOrNull { m ->
                m.returnType == Int::class.javaPrimitiveType &&
                    m.parameterCount == 6 &&
                    m.parameterTypes[0] == Intent::class.java &&
                    m.parameterTypes[1] == String::class.java &&
                    m.parameterTypes[2] == String::class.java &&
                    m.parameterTypes[3] == String::class.java &&
                    m.parameterTypes[4] == Int::class.javaPrimitiveType &&
                    m.parameterTypes[5] == String::class.java
            }
        } ?: DexKitCacheManager.getOrFindMethod("va_browser_send_intent_inner") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    searchPackages("com.xiaomi.voiceassistant.utils")
                    matcher(
                        MethodMatcher.create()
                            .returnType("int")
                            .paramTypes(
                                "android.content.Intent",
                                "java.lang.String",
                                "java.lang.String",
                                "java.lang.String",
                                "int",
                                "java.lang.String"
                            )
                            .usingStrings("sendIntentInner fail because empty type")
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        sendIntentInnerMethod?.let { m ->
            val startActivitySafelyMethod = ReflectHelper.findMethodExactOrR8(
                m.declaringClass,
                "startActivitySafely",
                Intent::class.java
            )
            ReflectHelper.hookSafe(module, "${id}_browser_send_intent_inner", m) { chain ->
                if (config.moduleEnabled) {
                    val ai = config.system.hyperAi
                    val intent = chain.args.getOrNull(0) as? Intent
                    val type = chain.args.getOrNull(1) as? String
                    val uri = chain.args.getOrNull(2) as? String
                    val pkg = chain.args.getOrNull(3) as? String
                    val customTemplate = ai.xiaoaiCustomSearchEngineUrl
                    val rewrittenSearch = HyperAiBrowserHelper.rewriteSearchUrl(uri, customTemplate)
                        ?: HyperAiBrowserHelper.rewriteSearchUrl(intent?.dataString, customTemplate)

                    val isActivityType = "activity".equals(type, ignoreCase = true)
                    if (isActivityType && rewrittenSearch != null && startActivitySafelyMethod != null) {
                        val searchIntent = HyperAiBrowserHelper.buildOpenUrlIntent(rawUrl = rewrittenSearch).apply {
                            addCategory(Intent.CATEGORY_BROWSABLE)
                            if (!ai.openAiLinksInAnyBrowser && !pkg.isNullOrBlank()) {
                                setPackage(pkg)
                            }
                        }
                        val launchResult = startActivitySafelyMethod.invoke(null, searchIntent)
                        if (launchResult is Int) {
                            return@hookSafe launchResult
                        }
                    }

                    if (ai.openAiLinksInAnyBrowser && isActivityType) {
                        val isMiBrowserTarget = pkg == PKG_XIAOMI_BROWSER ||
                            (uri?.startsWith("mibrowser://", ignoreCase = true) == true) ||
                            intent?.getPackage() == PKG_XIAOMI_BROWSER
                        if (isMiBrowserTarget) {
                            val targetUrl = HyperAiBrowserHelper.extractHttpUrl(uri)
                                ?: HyperAiBrowserHelper.extractHttpUrl(intent?.dataString)
                            if (!targetUrl.isNullOrBlank() && startActivitySafelyMethod != null) {
                                val cleanIntent = HyperAiBrowserHelper.buildOpenUrlIntent(rawUrl = targetUrl)
                                val launchResult = startActivitySafelyMethod.invoke(null, cleanIntent)
                                if (launchResult is Int) {
                                    return@hookSafe launchResult
                                }
                            }
                        }
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

        // 4. OpenAppAction.parseUri(String): strip mibrowser:// & rewrite search URLs on screen-recognition bubbles
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.voiceassistant.screenrecognition.bubble.OpenAppAction"
        )?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "parseUri", String::class.java)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_browser_open_app_parse_uri", m) { chain ->
                    val res = chain.proceed()
                    if (config.moduleEnabled && res is Intent) {
                        val ai = config.system.hyperAi
                        if (ai.xiaoaiCustomSearchEngineUrl.isNotBlank()) {
                            HyperAiBrowserHelper.rewriteSearchIntent(
                                intent = res,
                                template = ai.xiaoaiCustomSearchEngineUrl,
                                stripBrowserLock = ai.openAiLinksInAnyBrowser
                            )
                        }
                        if (ai.openAiLinksInAnyBrowser) {
                            HyperAiBrowserHelper.stripMiBrowserLock(res)
                        }
                    }
                    res
                }?.let { handles.add(it) }
            }
        }
    }

    /**
     * Redirects any external-storage root `/AIVS` directory created or accessed by XiaoAi
     * (`/storage/emulated/<user>/AIVS`, `/sdcard/AIVS`, `/mnt/sdcard/AIVS`) into XiaoAi's own
     * private app cache directory so root storage stays clean while XiaoAi reads/writes continue working.
     */
    private fun installAivsRedirectHooks(
        module: XposedModule,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val pathField: Field = runCatching {
            File::class.java.getDeclaredField("path").apply { isAccessible = true }
        }.getOrNull() ?: return

        val ctors = listOfNotNull(
            runCatching { File::class.java.getDeclaredConstructor(String::class.java) }.getOrNull(),
            runCatching { File::class.java.getDeclaredConstructor(String::class.java, String::class.java) }.getOrNull(),
            runCatching { File::class.java.getDeclaredConstructor(File::class.java, String::class.java) }.getOrNull()
        )

        ctors.forEachIndexed { idx, ctor ->
            ReflectHelper.hookAfter(module, "${id}_aivs_file_ctor_$idx", ctor) { chain, _ ->
                if (!config.moduleEnabled || !config.system.hyperAi.redirectAivsFolder) {
                    return@hookAfter
                }
                val fileObj = chain.thisObject ?: return@hookAfter
                val currentPath = runCatching { pathField.get(fileObj) as? String }.getOrNull()
                    ?: return@hookAfter
                // Fast zero-allocation prefilter before matching external-storage root `/AIVS`
                if (currentPath.length < 12 ||
                    (!currentPath.contains("/AIVS") && !currentPath.contains("/aivs"))
                ) {
                    return@hookAfter
                }
                val suffix = extractExternalAivsSuffix(currentPath) ?: return@hookAfter
                // Files made on the way there lie in the cache of the app, so they never come this far.
                val redirected = "${resolveAivsRedirectRoot()}/AIVS$suffix"
                runCatching { pathField.set(fileObj, redirected) }
            }?.let { handles.add(it) }
        }
    }

    private fun extractExternalAivsSuffix(path: String): String? {
        val prefixes = arrayOf("/storage/emulated/0/", "/sdcard/", "/mnt/sdcard/")
        for (prefix in prefixes) {
            if (path.startsWith(prefix, ignoreCase = true)) {
                val rest = path.substring(prefix.length)
                if (rest.equals("AIVS", ignoreCase = true)) {
                    return ""
                }
                if (rest.startsWith("AIVS/", ignoreCase = true)) {
                    return rest.substring(4)
                }
                return null
            }
        }
        // Also cover multi-user `/storage/emulated/<userId>/AIVS`
        if (path.startsWith("/storage/emulated/", ignoreCase = true)) {
            val userEnd = path.indexOf('/', "/storage/emulated/".length)
            if (userEnd > 0) {
                val rest = path.substring(userEnd + 1)
                if (rest.equals("AIVS", ignoreCase = true)) {
                    return ""
                }
                if (rest.startsWith("AIVS/", ignoreCase = true)) {
                    return rest.substring(4)
                }
            }
        }
        return null
    }

    private fun resolveAivsRedirectRoot(): String {
        cachedAivsRedirectRoot?.let { return it }
        val appCachePath = runCatching { ReflectHelper.currentApplication()?.cacheDir?.absolutePath }.getOrNull()
        val resolved = if (!appCachePath.isNullOrBlank()) {
            "$appCachePath/hypergo_aivs_redirect"
        } else {
            "/data/user/0/$PKG_VOICEASSIST/cache/hypergo_aivs_redirect"
        }
        if (!appCachePath.isNullOrBlank()) {
            cachedAivsRedirectRoot = resolved
        }
        return resolved
    }

    private fun resolveVoiceAssistMethod(
        classLoader: ClassLoader,
        knownClass: String,
        knownMethod: String,
        paramTypes: Array<Class<*>>,
        expectedReturn: Class<*>?,
        cacheKey: String,
        dexKitFinder: (org.luckypray.dexkit.DexKitBridge) -> DexMethodDescriptor?
    ): Method? {
        ReflectHelper.loadClassOrNull(classLoader, knownClass)?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, knownMethod, *paramTypes)?.let { m ->
                if (expectedReturn == null || m.returnType == expectedReturn) {
                    return m
                }
            }
        }
        return DexKitCacheManager.getOrFindMethod(cacheKey, dexKitFinder)?.resolve(classLoader)
    }
}
