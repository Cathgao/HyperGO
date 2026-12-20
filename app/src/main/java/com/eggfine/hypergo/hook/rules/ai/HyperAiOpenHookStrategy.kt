package com.eggfine.hypergo.hook.rules.ai

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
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
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicBoolean

private const val PKG_XIAOMI_BROWSER = "com.android.browser"
private const val PKG_AICR = "com.xiaomi.aicr"
private const val PKG_AISERVICE = "com.xiaomi.aiservice"
private const val PKG_CONTENTCATCHER = "com.miui.contentcatcher"
private const val PKG_VOICEASSIST = "com.miui.voiceassist"

private const val GLOBAL_KEY_RECOGNIZE_BLACKLIST = "xiaoai_recognize_appblacklist"
private const val EMPTY_RECOGNIZE_BLACKLIST_JSON = "{\"xiaoai_recognize_appblacklist\":[]}"

private val THIRD_PARTY_EXCLUDE_PACKAGES = listOf(
    "android",
    "androidx",
    "com.airbnb",
    "com.alibaba",
    "com.bumptech",
    "com.bytedance",
    "com.facebook",
    "com.google",
    "com.tencent",
    "io.reactivex",
    "kotlin",
    "kotlinx",
    "miuix",
    "okhttp3",
    "okio",
    "org.apache"
)

/**
 * Shared browser-resolution & URL-unwrapping utilities for HyperOS 4 AI link opening.
 */
private object HyperAiBrowserHelper {
    private const val PROBE_URL = "https://www.mi.com"

    fun normalizeWebUrl(raw: String): String {
        val trimmed = raw.trim()
        return if (
            trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    fun extractHttpUrl(rawUri: String?): String? {
        val text = rawUri?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (text.startsWith("http://", ignoreCase = true) || text.startsWith("https://", ignoreCase = true)) {
            return text
        }
        if (text.startsWith("mibrowser://", ignoreCase = true)) {
            val parsed = runCatching { Uri.parse(text) }.getOrNull() ?: return null
            val target = parsed.getQueryParameter("web_url")
                ?: parsed.getQueryParameter("url")
                ?: parsed.getQueryParameter("target_url")
            if (!target.isNullOrBlank()) {
                return normalizeWebUrl(target)
            }
            return null
        }
        if (text.startsWith("intent:", ignoreCase = true)) {
            val parsedIntent = runCatching {
                Intent.parseUri(text, Intent.URI_INTENT_SCHEME)
            }.getOrNull() ?: return null
            val dataStr = parsedIntent.dataString
            if (!dataStr.isNullOrBlank()) {
                return extractHttpUrl(dataStr)
            }
        }
        return null
    }

    fun buildOpenUrlIntent(
        rawUrl: String,
        openSource: String? = null,
        resizeable: Boolean = false
    ): Intent {
        val normalized = normalizeWebUrl(rawUrl)
        return Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (!openSource.isNullOrBlank()) {
                putExtra("open_source", openSource)
            }
            if (resizeable) {
                putExtra("activity_resizeable", true)
            }
        }
    }

    /**
     * Strips hardcoded `com.android.browser` / `mibrowser://` wrapper from an Intent when it carries
     * a web URL, allowing Android's default browser or chooser to open the link.
     */
    fun stripMiBrowserLock(intent: Intent): Boolean {
        val data = intent.data
        val scheme = data?.scheme
        if (scheme != null && scheme.equals("mibrowser", ignoreCase = true)) {
            val target = data.getQueryParameter("web_url")
                ?: data.getQueryParameter("url")
                ?: data.getQueryParameter("target_url")
            if (!target.isNullOrBlank()) {
                intent.action = Intent.ACTION_VIEW
                intent.data = Uri.parse(normalizeWebUrl(target))
                intent.setPackage(null)
                intent.component = null
                return true
            }
        }

        val targetPkg = intent.getPackage() ?: intent.component?.packageName
        if (targetPkg == PKG_XIAOMI_BROWSER) {
            val isWebScheme = scheme != null &&
                (scheme.equals("http", ignoreCase = true) || scheme.equals("https", ignoreCase = true))
            if (isWebScheme || (intent.action == Intent.ACTION_VIEW && data != null)) {
                intent.setPackage(null)
                intent.component = null
                return true
            }
        }
        return false
    }

    /**
     * Rewrites known search engine URLs (Baidu, Sogou, Shenma/Quark, 360, Bing, Google, Xiaomi QSB)
     * into the user's custom search engine template (`%s` placeholder or suffix append).
     */
    fun rewriteSearchUrl(rawUrl: String?, template: String): String? {
        val cleanTemplate = template.trim()
        if (cleanTemplate.isEmpty() || rawUrl.isNullOrBlank()) return null

        val trimmed = rawUrl.trim()
        if (trimmed.startsWith("qsb://", ignoreCase = true)) {
            val parsed = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
            val query = parsed.getQueryParameter("words")
                ?: parsed.getQueryParameter("q")
                ?: parsed.getQueryParameter("word")
            if (!query.isNullOrBlank()) {
                return formatCustomSearchUrl(cleanTemplate, query.trim())
            }
            return null
        }

        val httpUrl = extractHttpUrl(trimmed) ?: return null
        val uri = runCatching { Uri.parse(httpUrl) }.getOrNull() ?: return null
        val host = uri.host?.lowercase() ?: return null
        val path = uri.path?.lowercase() ?: ""

        val query = when {
            host.endsWith("baidu.com") &&
                (path == "/s" || path.startsWith("/s/") || path.startsWith("/from=")) -> {
                uri.getQueryParameter("word")
                    ?: uri.getQueryParameter("wd")
                    ?: uri.getQueryParameter("kw")
            }
            host.endsWith("sogou.com") && (path.contains("web") || path.contains("sogou")) -> {
                uri.getQueryParameter("keyword")
                    ?: uri.getQueryParameter("query")
                    ?: uri.getQueryParameter("q")
            }
            (host == "m.sm.cn" || host.endsWith(".sm.cn")) && path.startsWith("/s") -> {
                uri.getQueryParameter("q") ?: uri.getQueryParameter("word")
            }
            host.endsWith("so.com") && path == "/s" -> {
                uri.getQueryParameter("q")
            }
            host.endsWith("bing.com") && path.startsWith("/search") -> {
                uri.getQueryParameter("q")
            }
            host.endsWith("google.com") && path.startsWith("/search") -> {
                uri.getQueryParameter("q")
            }
            else -> null
        }?.trim()

        if (query.isNullOrEmpty()) return null
        return formatCustomSearchUrl(cleanTemplate, query)
    }

    fun formatCustomSearchUrl(template: String, query: String): String {
        val encoded = runCatching { URLEncoder.encode(query, "UTF-8") }.getOrDefault(Uri.encode(query))
        val formatted = if (template.contains("%s")) {
            template.replace("%s", encoded)
        } else {
            "$template$encoded"
        }
        return normalizeWebUrl(formatted)
    }

    fun rewriteSearchIntent(intent: Intent, template: String, stripBrowserLock: Boolean): Boolean {
        val rewritten = rewriteSearchUrl(intent.dataString, template) ?: return false
        intent.action = Intent.ACTION_VIEW
        intent.data = Uri.parse(rewritten)
        intent.addCategory(Intent.CATEGORY_BROWSABLE)
        if (stripBrowserLock) {
            intent.setPackage(null)
            intent.component = null
        }
        return true
    }

    /**
     * Resolves the user's preferred browser package (default browser first, then first available
     * third-party browser, finally falling back to Xiaomi Browser if it is the only browser).
     */
    fun resolvePreferredBrowserPackage(context: Context): String? {
        val pm = context.packageManager ?: return null
        val probe = Intent(Intent.ACTION_VIEW, Uri.parse(PROBE_URL)).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        val resolvedDefault = runCatching {
            pm.resolveActivity(probe, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        }.getOrNull()
        if (!resolvedDefault.isNullOrBlank() &&
            resolvedDefault != "android" &&
            !resolvedDefault.contains("resolver", ignoreCase = true)
        ) {
            return resolvedDefault
        }

        val candidates = runCatching {
            pm.queryIntentActivities(probe, PackageManager.MATCH_DEFAULT_ONLY)
        }.getOrNull().orEmpty()
        var fallbackMiBrowser: String? = null
        for (info in candidates) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (pkg == "android" || pkg.contains("resolver", ignoreCase = true)) continue
            if (pkg == PKG_XIAOMI_BROWSER) {
                if (fallbackMiBrowser == null) fallbackMiBrowser = pkg
            } else {
                return pkg
            }
        }
        return fallbackMiBrowser
    }
}

/**
 * HyperOS 4 ContentCatcher (`com.miui.contentcatcher`) recognize-blacklist unlock.
 *
 * Bytecode-verified against real Xiaomi 17 Pro (`OS4.0.6.0.XBLCNXM`, Android 17)
 * `/product/app/ContentCatcherOS4/ContentCatcherOS4.apk`:
 * - `com.miui.contentcatcher.Interceptor.notifyActivityResume()`:
 *   Reads `Settings.Global["taplus_blacklist"]` via `t.b`, blocks `com.miui.personalassistant`
 *   and blacklisted packages, then stores the gate in `this.d.r` (`u.a.r`).
 * - `com.miui.contentcatcher.service.config.a.d(...)`:
 *   Filters `miui.contentcatcher.sdk.data.FeatureInfo` via `FeatureInfo.getBlackList()`.
 */
class ContentCatcherHookStrategy : HookStrategy {
    override val id: String = "hyper_ai_contentcatcher"
    override val targetPackage: String = PKG_CONTENTCATCHER
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled && config.system.hyperAi.unlockRecognizeBlacklist
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        // 1. Interceptor.notifyActivityResume(): bypass taplus_blacklist & personalassistant gate
        ReflectHelper.loadClassOrNull(classLoader, "com.miui.contentcatcher.Interceptor")?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "notifyActivityResume")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_interceptor_resume", m) { chain ->
                    val res = chain.proceed()
                    if (config.moduleEnabled && config.system.hyperAi.unlockRecognizeBlacklist) {
                        val interceptor = chain.thisObject
                        if (interceptor != null) {
                            val longPressOn = ReflectHelper.getFieldValue<Boolean>(interceptor, "l") == true
                            val doubleFingerOn = ReflectHelper.getFieldValue<Boolean>(interceptor, "m") == true
                            if (longPressOn || doubleFingerOn) {
                                val inputListener = ReflectHelper.getFieldValue<Any>(interceptor, "d")
                                if (inputListener != null) {
                                    ReflectHelper.setFieldValue(inputListener, "r", true)
                                }
                            }
                        }
                    }
                    res
                }?.let { handles.add(it) }
            }
        }

        // 2. FeatureInfo.getBlackList(): clear per-activity capture blacklist in ConfigHelper
        ReflectHelper.loadClassOrNull(classLoader, "miui.contentcatcher.sdk.data.FeatureInfo")?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "getBlackList")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_feature_info_blacklist", m) { chain ->
                    if (config.moduleEnabled && config.system.hyperAi.unlockRecognizeBlacklist) {
                        emptySet<String>()
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        return handles
    }
}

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

    private val aivsRedirectGuard = object : ThreadLocal<Boolean>() {
        override fun initialValue(): Boolean = false
    }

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
                if (aivsRedirectGuard.get() == true) {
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
                aivsRedirectGuard.set(true)
                try {
                    val redirectBase = resolveAivsRedirectRoot()
                    val redirected = "$redirectBase/AIVS$suffix"
                    runCatching { pathField.set(fileObj, redirected) }
                } finally {
                    aivsRedirectGuard.set(false)
                }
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
        val appCachePath = runCatching {
            val atCls = Class.forName("android.app.ActivityThread")
            val app = ReflectHelper.invokeStaticMethod(atCls, "currentApplication") as? Application
            app?.cacheDir?.absolutePath
        }.getOrNull()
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

    private fun findTaggedClassMethod(
        classLoader: ClassLoader,
        knownClass: String,
        tagField: String,
        expectedTag: String,
        selector: (Class<*>) -> Method?
    ): Method? {
        val cls = ReflectHelper.loadClassOrNull(classLoader, knownClass) ?: return null
        val tagValue = ReflectHelper.getStaticFieldValue<String>(cls, tagField)
        if (tagValue != expectedTag) return null
        return selector(cls)?.apply { isAccessible = true }
    }
}

/**
 * HyperOS 4 AI Engine (`com.xiaomi.aicr`) openness strategy:
 * 1. Screen perception blacklist unlock (`fk8` `ScreenContentService.k(String)` -> `perceptionDisablePackages`)
 * 2. Global AI Writing & Device Memory unlock:
 *    - `com.hyperos.agent.runtime.AgentProvider.call("allowAiEnhancedDisplay", ...)`
 *    - `com.xiaomi.aicr.decisionframework.settings.SettingsProvider.call("allowAiEnhancedDisplay", ...)`
 *    - `g40.a(GlobalAiWritingActivity, String)` (`support_app_list.json` -> merge all installed user/launchable apps)
 *    - `wt1.e(boolean)` (`CreationAgentPlugin`: lift locale/Note-metadata/screen-ratio gates while respecting user switch)
 *    - `kn.f()` & `kn.l()` (`AicrDeviceMemoryManagerViewModel`: lift device-model whitelist & cloud kill switch)
 *    - `hq0.f(Context)` (`BuildSwitches`: lift `memory_cloud` cloud-control disable gate)
 * 3. Copy-Link / Copy-Website any-browser support:
 *    - `l69.g0(IntentActivity, String)` (`SmartPasswordUtils` `jumpToMiBrowser`)
 *    - `k69.j(String)` (`SmartPasswordUtils` website Intent builder)
 *    - `l69.J(Context, int)` & `l69.K(Context, String)` & `k69.k(Context, String)` (install/version gate when MiBrowser absent)
 *    - `l69.n(Context, int)` (`getStartAppPackage` for website type `11`)
 *
 * Bytecode-verified against real Xiaomi 17 Pro (`OS4.0.6.0.XBLCNXM`, 73 MB, 5 DEXes).
 */
class AicrHookStrategy : HookStrategy {
    override val id: String = "hyper_ai_aicr"
    override val targetPackage: String = PKG_AICR
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        if (!config.moduleEnabled) return false
        val ai = config.system.hyperAi
        return ai.unlockRecognizeBlacklist || ai.unlockGlobalAiWritingAndMemory || ai.openAiLinksInAnyBrowser
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        val ai = config.system.hyperAi

        if (ai.unlockRecognizeBlacklist) {
            installPerceptionBlacklistHooks(module, classLoader, config, handles)
        }
        if (ai.unlockGlobalAiWritingAndMemory) {
            installGlobalWritingAndMemoryHooks(module, classLoader, config, handles)
        }
        if (ai.openAiLinksInAnyBrowser) {
            installCopyDirectBrowserHooks(module, classLoader, config, handles)
        }

        return handles
    }

    private fun installPerceptionBlacklistHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // fk8 (ScreenContentService).k(String packageName): boolean (event_watcher_config perception_disable blacklist)
        val disableCheckMethod = findAicrTaggedClassMethod(
            classLoader = classLoader,
            knownClass = "fk8",
            tagField = "TAG",
            expectedTag = "ScreenContentService"
        ) { cls ->
            cls.declaredMethods.firstOrNull { m ->
                m.parameterCount == 1 &&
                    m.parameterTypes[0] == String::class.java &&
                    m.returnType == Boolean::class.javaPrimitiveType
            }
        } ?: DexKitCacheManager.getOrFindMethod("aicr_screen_perception_disable_pkg") { bridge ->
            val screenCls = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(THIRD_PARTY_EXCLUDE_PACKAGES)
                    matcher(
                        MethodMatcher.create()
                            .usingStrings("ScreenContentService", "[CatchWay] captureScreenContent pkg=")
                    )
                }
            ).firstOrNull()?.className ?: return@getOrFindMethod null
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    matcher(
                        MethodMatcher.create()
                            .declaredClass(screenCls)
                            .returnType("boolean")
                            .paramTypes("java.lang.String")
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        disableCheckMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_perception_disable_pkg", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.unlockRecognizeBlacklist) {
                    false
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }
    }

    private fun installGlobalWritingAndMemoryHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. AgentProvider.call("allowAiEnhancedDisplay", ...) (unobfuscated)
        ReflectHelper.loadClassOrNull(classLoader, "com.hyperos.agent.runtime.AgentProvider")?.let { cls ->
            ReflectHelper.findMethodExactOrR8(
                cls,
                "call",
                String::class.java,
                String::class.java,
                Bundle::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_agent_provider_allow_display", m) { chain ->
                    if (config.moduleEnabled && config.system.hyperAi.unlockGlobalAiWritingAndMemory) {
                        val method = chain.args.getOrNull(0) as? String
                        if (method == "allowAiEnhancedDisplay") {
                            return@hookSafe Bundle().apply {
                                putBoolean("allowAiEnhancedDisplay", true)
                            }
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 2. SettingsProvider.call("allowAiEnhancedDisplay", ...) (unobfuscated)
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.aicr.decisionframework.settings.SettingsProvider"
        )?.let { cls ->
            ReflectHelper.findMethodExactOrR8(
                cls,
                "call",
                String::class.java,
                String::class.java,
                Bundle::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_settings_provider_allow_display", m) { chain ->
                    if (config.moduleEnabled && config.system.hyperAi.unlockGlobalAiWritingAndMemory) {
                        val method = chain.args.getOrNull(0) as? String
                        if (method == "allowAiEnhancedDisplay") {
                            return@hookSafe Bundle().apply {
                                putBoolean("allowAiEnhancedDisplay", true)
                            }
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 3. g40.a(GlobalAiWritingActivity, String): ArrayList<String> -> expand support_app_list.json to all installed user/launchable apps
        val writingActivityCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.hyperos.agent.creation.activity.GlobalAiWritingActivity"
        )
        val loadSupportAppsMethod = if (writingActivityCls != null) {
            ReflectHelper.loadClassOrNull(classLoader, "g40")?.let { cls ->
                ReflectHelper.findMethodExactOrR8(cls, "a", writingActivityCls, String::class.java)
                    ?.takeIf { it.returnType == ArrayList::class.java }
            }
        } else {
            null
        } ?: DexKitCacheManager.getOrFindMethod("aicr_writing_load_support_apps") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(THIRD_PARTY_EXCLUDE_PACKAGES)
                    matcher(
                        MethodMatcher.create()
                            .returnType("java.util.ArrayList")
                            .paramTypes(
                                "com.hyperos.agent.creation.activity.GlobalAiWritingActivity",
                                "java.lang.String"
                            )
                            .usingStrings("fail to load json ")
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        loadSupportAppsMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_writing_expand_app_list", m) { chain ->
                val orig = chain.proceed()
                if (!config.moduleEnabled || !config.system.hyperAi.unlockGlobalAiWritingAndMemory) {
                    return@hookSafe orig
                }
                val ctx = chain.args.getOrNull(0) as? Context ?: return@hookSafe orig
                val filePath = chain.args.getOrNull(1) as? String ?: ""
                if (!filePath.contains("support_app_list")) {
                    return@hookSafe orig
                }
                val merged = LinkedHashSet<String>()
                if (orig is Collection<*>) {
                    for (item in orig) {
                        if (item is String && item.isNotBlank()) merged.add(item)
                    }
                }
                runCatching {
                    val pm = ctx.packageManager
                    val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    for (ri in pm.queryIntentActivities(launchIntent, 0)) {
                        val pkg = ri.activityInfo?.packageName
                        if (!pkg.isNullOrBlank() && pkg != PKG_AICR) {
                            merged.add(pkg)
                        }
                    }
                    for (appInfo in pm.getInstalledApplications(0)) {
                        val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                        if (!isSystem && appInfo.packageName != PKG_AICR) {
                            merged.add(appInfo.packageName)
                        }
                    }
                }
                ArrayList(merged)
            }?.let { handles.add(it) }
        }

        // 4. wt1 (CreationAgentPlugin).e(boolean): boolean
        // Lifts zh-CN locale, Notes metadata, and compact/aspect-ratio screen gates while still honoring
        // the user's own global writing switch (`B`) and avoiding overlap when Note is already open (`w`).
        val creationCanShowMethod = ReflectHelper.loadClassOrNull(classLoader, "wt1")?.let { cls ->
            val hasBField = ReflectHelper.findFieldOrNull(cls, "B")?.type == Boolean::class.javaPrimitiveType
            val hasWField = ReflectHelper.findFieldOrNull(cls, "w")?.type == Boolean::class.javaPrimitiveType
            if (hasBField && hasWField) {
                ReflectHelper.findMethodExactOrR8(cls, "e", Boolean::class.javaPrimitiveType!!)
                    ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
            } else {
                null
            }
        } ?: DexKitCacheManager.getOrFindMethod("aicr_creation_plugin_can_show") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(THIRD_PARTY_EXCLUDE_PACKAGES)
                    matcher(
                        MethodMatcher.create()
                            .returnType("boolean")
                            .paramTypes("boolean")
                            .usingStrings(
                                "CreationAgentPlugin",
                                "Cannot show creation button: Note not support"
                            )
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        creationCanShowMethod?.let { m ->
            val pluginCls = m.declaringClass
            ReflectHelper.hookSafe(module, "${id}_creation_plugin_can_show", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.unlockGlobalAiWritingAndMemory) {
                    val self = chain.thisObject
                    val masterOn = ReflectHelper.getStaticFieldValue<Boolean>(pluginCls, "B") ?: true
                    val alreadyShowing = ReflectHelper.getFieldValue<Boolean>(self, "w") ?: false
                    if (masterOn && !alreadyShowing) {
                        return@hookSafe true
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

        // 5. kn (AicrDeviceMemoryManagerViewModel): f() (checkSupportDeviceModel) & l() (cloud switch)
        val memoryDeviceSupportMethod = findAicrTaggedClassMethod(
            classLoader = classLoader,
            knownClass = "kn",
            tagField = "TAG",
            expectedTag = "AicrDeviceMemoryManagerViewModel"
        ) { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "f")
                ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
        } ?: DexKitCacheManager.getOrFindMethod("aicr_memory_check_device_model") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(THIRD_PARTY_EXCLUDE_PACKAGES)
                    matcher(
                        MethodMatcher.create()
                            .returnType("boolean")
                            .paramCount(0)
                            .usingStrings("AicrDeviceMemoryManagerViewModel", "checkSupportDeviceModel :")
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        memoryDeviceSupportMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_memory_support_device", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.unlockGlobalAiWritingAndMemory) {
                    true
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        val memoryCloudSwitchVmMethod = findAicrTaggedClassMethod(
            classLoader = classLoader,
            knownClass = "kn",
            tagField = "TAG",
            expectedTag = "AicrDeviceMemoryManagerViewModel"
        ) { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "l")
                ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
        } ?: DexKitCacheManager.getOrFindMethod("aicr_memory_vm_cloud_switch") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(THIRD_PARTY_EXCLUDE_PACKAGES)
                    matcher(
                        MethodMatcher.create()
                            .returnType("boolean")
                            .paramCount(0)
                            .usingStrings(
                                "AicrDeviceMemoryManagerViewModel",
                                "read memory cloud switch enabled="
                            )
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        memoryCloudSwitchVmMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_memory_vm_cloud_switch", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.unlockGlobalAiWritingAndMemory) {
                    true
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        // 6. hq0 (BuildSwitches).f(Context): boolean -> bypass memory_cloud cloud-control kill switch
        val buildSwitchesCloudMethod = findAicrTaggedClassMethod(
            classLoader = classLoader,
            knownClass = "hq0",
            tagField = "TAG",
            expectedTag = "BuildSwitches"
        ) { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "f", Context::class.java)
                ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
        } ?: DexKitCacheManager.getOrFindMethod("aicr_build_switches_memory_cloud") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(THIRD_PARTY_EXCLUDE_PACKAGES)
                    matcher(
                        MethodMatcher.create()
                            .returnType("boolean")
                            .paramTypes("android.content.Context")
                            .usingStrings("memory_cloud", "memory_cloud_last_fetched_at")
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        buildSwitchesCloudMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_build_switches_memory_cloud", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.unlockGlobalAiWritingAndMemory) {
                    true
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }
    }

    private fun installCopyDirectBrowserHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val intentActivityCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.aicr.copydirect.IntentActivity"
        )

        // 1. l69 (SmartPasswordUtils).g0(IntentActivity, String) ("jumpToMiBrowser: ///////////////////")
        val jumpToMiBrowserMethod = if (intentActivityCls != null) {
            findAicrTaggedClassMethod(
                classLoader = classLoader,
                knownClass = "l69",
                tagField = "TAG",
                expectedTag = "SmartPasswordUtils"
            ) { cls ->
                ReflectHelper.findMethodExactOrR8(cls, "g0", intentActivityCls, String::class.java)
            }
        } else {
            null
        } ?: DexKitCacheManager.getOrFindMethod("aicr_copy_jump_mi_browser") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(THIRD_PARTY_EXCLUDE_PACKAGES)
                    matcher(
                        MethodMatcher.create()
                            .returnType("void")
                            .paramTypes("com.xiaomi.aicr.copydirect.IntentActivity", "java.lang.String")
                            .usingStrings("jumpToMiBrowser: ///////////////////", "clipboard_open")
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        jumpToMiBrowserMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_copy_jump_mi_browser", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.openAiLinksInAnyBrowser) {
                    val activity = chain.args.getOrNull(0) as? Activity
                    val rawUrl = chain.args.getOrNull(1) as? String
                    if (activity != null && !rawUrl.isNullOrBlank()) {
                        val openIntent = HyperAiBrowserHelper.buildOpenUrlIntent(
                            rawUrl = rawUrl,
                            openSource = "clipboard_open"
                        )
                        activity.startActivity(openIntent)
                        return@hookSafe null
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

        // 2. k69 (SmartPasswordUtils HCE).j(String): Intent -> clear hardcoded com.android.browser package
        val buildWebsiteIntentMethod = findAicrTaggedClassMethod(
            classLoader = classLoader,
            knownClass = "k69",
            tagField = "TAG",
            expectedTag = "SmartPasswordUtils"
        ) { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "j", String::class.java)
                ?.takeIf { it.returnType == Intent::class.java }
        } ?: DexKitCacheManager.getOrFindMethod("aicr_hce_build_browser_intent") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(THIRD_PARTY_EXCLUDE_PACKAGES)
                    matcher(
                        MethodMatcher.create()
                            .returnType("android.content.Intent")
                            .paramTypes("java.lang.String")
                            .usingStrings("open_source", "clipboard_open", PKG_XIAOMI_BROWSER)
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        buildWebsiteIntentMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_hce_build_browser_intent", m) { chain ->
                val res = chain.proceed()
                if (config.moduleEnabled && config.system.hyperAi.openAiLinksInAnyBrowser && res is Intent) {
                    HyperAiBrowserHelper.stripMiBrowserLock(res)
                }
                res
            }?.let { handles.add(it) }
        }

        val smartPwCls = jumpToMiBrowserMethod?.declaringClass
            ?: ReflectHelper.loadClassOrNull(classLoader, "l69")

        // 3. l69.J(Context, int): boolean -> website type 11 succeeds whenever ANY browser is installed
        val verifiedL69Cls = smartPwCls?.takeIf {
            it.name == "l69" && ReflectHelper.getStaticFieldValue<String>(it, "TAG") == "SmartPasswordUtils"
        }

        val isTypeReadyMethod = verifiedL69Cls?.let { cls ->
            ReflectHelper.findMethodExactOrR8(
                cls,
                "J",
                Context::class.java,
                Int::class.javaPrimitiveType!!
            )?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
        } ?: DexKitCacheManager.getOrFindMethod("aicr_copy_type_ready") { bridge ->
            val targetCls = smartPwCls?.name ?: return@getOrFindMethod null
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    matcher(
                        MethodMatcher.create()
                            .declaredClass(targetCls)
                            .returnType("boolean")
                            .paramTypes("android.content.Context", "int")
                            .usingStrings(PKG_XIAOMI_BROWSER, "com.taobao.taobao", "com.dragon.read")
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        isTypeReadyMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_copy_type_ready", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.openAiLinksInAnyBrowser) {
                    val ctx = chain.args.getOrNull(0) as? Context
                    val type = chain.args.getOrNull(1) as? Int
                    if (ctx != null && type == 11) {
                        return@hookSafe HyperAiBrowserHelper.resolvePreferredBrowserPackage(ctx) != null
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

        // 4. l69.n(Context, int): String (getStartAppPackage) -> return preferred browser pkg for type 11
        val getStartPkgMethod = verifiedL69Cls?.let { cls ->
            ReflectHelper.findMethodExactOrR8(
                cls,
                "n",
                Context::class.java,
                Int::class.javaPrimitiveType!!
            )?.takeIf { it.returnType == String::class.java }
        } ?: DexKitCacheManager.getOrFindMethod("aicr_copy_start_app_pkg") { bridge ->
            val targetCls = smartPwCls?.name ?: return@getOrFindMethod null
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    matcher(
                        MethodMatcher.create()
                            .declaredClass(targetCls)
                            .returnType("java.lang.String")
                            .paramTypes("android.content.Context", "int")
                            .usingStrings(PKG_XIAOMI_BROWSER, "com.taobao.taobao", "com.dragon.read")
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        getStartPkgMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_copy_start_app_pkg", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.openAiLinksInAnyBrowser) {
                    val ctx = chain.args.getOrNull(0) as? Context
                    val type = chain.args.getOrNull(1) as? Int
                    if (ctx != null && type == 11) {
                        HyperAiBrowserHelper.resolvePreferredBrowserPackage(ctx)?.let { preferred ->
                            return@hookSafe preferred
                        }
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

        // 5. l69.K(Context, String) & k69.k(Context, String) ("isInstallForApp: ///////////////////")
        val installCheckCandidates = linkedSetOf<Method>()
        verifiedL69Cls?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "K", Context::class.java, String::class.java)
                ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
                ?.let { installCheckCandidates.add(it) }
        }
        val hceCls = buildWebsiteIntentMethod?.declaringClass
        if (hceCls?.name == "k69" &&
            ReflectHelper.getStaticFieldValue<String>(hceCls, "TAG") == "SmartPasswordUtils"
        ) {
            ReflectHelper.findMethodExactOrR8(hceCls, "k", Context::class.java, String::class.java)
                ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
                ?.let { installCheckCandidates.add(it) }
        }
        if (installCheckCandidates.isEmpty()) {
            DexKitCacheManager.getOrFindMethod("aicr_copy_is_install_app") { bridge ->
                val found = bridge.findMethod(
                    FindMethod.create().apply {
                        findFirst = true
                        excludePackages(THIRD_PARTY_EXCLUDE_PACKAGES)
                        matcher(
                            MethodMatcher.create()
                                .returnType("boolean")
                                .paramTypes("android.content.Context", "java.lang.String")
                                .usingStrings("isInstallForApp: ///////////////////")
                        )
                    }
                ).firstOrNull() ?: return@getOrFindMethod null
                DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
            }?.resolve(classLoader)?.let { installCheckCandidates.add(it) }
        }

        installCheckCandidates.forEachIndexed { index, m ->
            ReflectHelper.hookSafe(module, "${id}_copy_is_install_$index", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.openAiLinksInAnyBrowser) {
                    val ctx = chain.args.getOrNull(0) as? Context
                    val pkg = chain.args.getOrNull(1) as? String
                    if (ctx != null && pkg == PKG_XIAOMI_BROWSER) {
                        return@hookSafe HyperAiBrowserHelper.resolvePreferredBrowserPackage(ctx) != null
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }
    }

    private fun findAicrTaggedClassMethod(
        classLoader: ClassLoader,
        knownClass: String,
        tagField: String,
        expectedTag: String,
        selector: (Class<*>) -> Method?
    ): Method? {
        val cls = ReflectHelper.loadClassOrNull(classLoader, knownClass) ?: return null
        val tagValue = ReflectHelper.getStaticFieldValue<String>(cls, tagField)
        if (tagValue != expectedTag) return null
        return selector(cls)?.apply { isAccessible = true }
    }
}

/**
 * HyperOS 4 On-Device AI Service (`com.xiaomi.aiservice`) openness strategy:
 * - `u1.a.a(AIRequest): boolean` (`AuthManager`): bypass proprietary AES `appCode` caller gate so
 *   on-device AI writing/memory APIs stay accessible.
 * - `com.xiaomi.taiyi.sdk.base.data.AIDetail.setAllowInternal(boolean)`: allow shared/internal
 *   on-device AI capability descriptors for client callers.
 * - `com.xiaomi.aiservice.core.AICoreProvider.call("llmSupportForSetting", ...)`: ensure local LLM
 *   setting entry reports supported (`Status = 0`).
 *
 * Bytecode-verified against real Xiaomi 17 Pro (`OS4.0.6.0.XBLCNXM`, 13 MB, 1 DEX).
 */
class AiServiceHookStrategy : HookStrategy {
    override val id: String = "hyper_ai_aiservice"
    override val targetPackage: String = PKG_AISERVICE
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled && config.system.hyperAi.unlockGlobalAiWritingAndMemory
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        // 1. u1.a.a(AIRequest): boolean (AuthManager)
        val aiRequestCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.taiyi.sdk.transfer.data.AIRequest"
        )
        val authMethod = if (aiRequestCls != null) {
            ReflectHelper.loadClassOrNull(classLoader, "u1.a")?.let { cls ->
                val hasCacheMap = ReflectHelper.findFieldOrNull(cls, "a")?.type == LinkedHashMap::class.java
                if (hasCacheMap) {
                    ReflectHelper.findMethodExactOrR8(cls, "a", aiRequestCls)
                        ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
                } else {
                    null
                }
            }
        } else {
            null
        } ?: DexKitCacheManager.getOrFindMethod("aiservice_auth_manager_authorize") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(THIRD_PARTY_EXCLUDE_PACKAGES)
                    matcher(
                        MethodMatcher.create()
                            .returnType("boolean")
                            .paramTypes("com.xiaomi.taiyi.sdk.transfer.data.AIRequest")
                            .usingStrings("AuthManager", " skip by auth disable!")
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        authMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_auth_manager_authorize", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.unlockGlobalAiWritingAndMemory) {
                    true
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        // 2. AIDetail.setAllowInternal(boolean) (unobfuscated SDK class)
        ReflectHelper.loadClassOrNull(classLoader, "com.xiaomi.taiyi.sdk.base.data.AIDetail")?.let { cls ->
            ReflectHelper.findMethodExactOrR8(
                cls,
                "setAllowInternal",
                Boolean::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_aidetail_allow_internal", m) { chain ->
                    if (config.moduleEnabled && config.system.hyperAi.unlockGlobalAiWritingAndMemory) {
                        if ((chain.args.getOrNull(0) as? Boolean) == false) {
                            return@hookSafe chain.proceed(arrayOf(true))
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 3. AICoreProvider.call("llmSupportForSetting", ...) (unobfuscated)
        ReflectHelper.loadClassOrNull(classLoader, "com.xiaomi.aiservice.core.AICoreProvider")?.let { cls ->
            ReflectHelper.findMethodExactOrR8(
                cls,
                "call",
                String::class.java,
                String::class.java,
                Bundle::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_core_provider_llm_support", m) { chain ->
                    val res = chain.proceed()
                    if (config.moduleEnabled && config.system.hyperAi.unlockGlobalAiWritingAndMemory) {
                        val method = chain.args.getOrNull(0) as? String
                        if (method == "llmSupportForSetting" && res is Bundle) {
                            if (res.getInt("Status", -1) != 0) {
                                res.putInt("Status", 0)
                            }
                        }
                    }
                    res
                }?.let { handles.add(it) }
            }
        }

        return handles
    }
}
