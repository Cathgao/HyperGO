package com.eggfine.hypergo.hook.rules.ai

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.provider.Settings
import com.eggfine.hypergo.hook.compat.VoiceAssistTargets
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.io.File
import java.lang.reflect.Field
import java.util.concurrent.atomic.AtomicBoolean

private const val PKG_VOICEASSIST = "com.miui.voiceassist"
private const val GLOBAL_KEY_RECOGNIZE_BLACKLIST = "xiaoai_recognize_appblacklist"
private const val EMPTY_RECOGNIZE_BLACKLIST_JSON = "{\"xiaoai_recognize_appblacklist\":[]}"

/**
 * Mi AI (`com.miui.voiceassist`):
 * 1. Reads the screen of every app, whatever `xiaoai_recognize_appblacklist` says.
 * 2. No watermarks on translated and generated pictures.
 * 3. Links open in any browser instead of `com.android.browser` and `mibrowser://`.
 *
 * What goes by another name in every version stands in [VoiceAssistTargets].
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

        // 2. ScreenRecognitionTwoFingersLongPressConfig
        VoiceAssistTargets.isAppUnreadable.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_check_pkg_blacklist", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.unlockRecognizeBlacklist) {
                    false
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        // 3. The file with the list
        VoiceAssistTargets.streamContains.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_stream_contains_pkg", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.unlockRecognizeBlacklist) {
                    false
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        VoiceAssistTargets.streamIntersect.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_stream_intersect", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.unlockRecognizeBlacklist) {
                    ArrayList<String>()
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        // 4. Settings.Global["xiaoai_recognize_appblacklist"] (read by miui-services.jar) receives empty JSON.
        VoiceAssistTargets.writeSetting.find(classLoader)?.let { m ->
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

        // 5. The list from the cloud
        VoiceAssistTargets.writeUnreadable.find(classLoader)?.let { m ->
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
        // 1. Translated pictures: return the original bitmap
        VoiceAssistTargets.drawTranslation.find(classLoader)?.let { m ->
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

        // 3. TranslateWaterMark: return the original bitmap
        VoiceAssistTargets.markTranslation.find(classLoader)?.let { m ->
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

        // 5. AiImageTools: return a fresh clean copy
        // Returning a fresh copy prevents recycled-bitmap crashes in `composeAiImageWatermarkFromUri`
        // (whose finally block recycles `oriBitmap`) and in `ImagePreviewActivity`.
        VoiceAssistTargets.markImage.find(classLoader)?.let { m ->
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

        // 6. WatermarkTransformation of Glide: return toTransform unmodified
        VoiceAssistTargets.markPreview.find(classLoader)?.let { m ->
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

        // 2. ThirdAppUtils
        VoiceAssistTargets.browserIntent.find(classLoader)?.let { m ->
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

        // 3. IntentUtils
        VoiceAssistTargets.openInBrowser.find(classLoader)?.let { m ->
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

        VoiceAssistTargets.sendIntent.find(classLoader)?.let { m ->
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

}
