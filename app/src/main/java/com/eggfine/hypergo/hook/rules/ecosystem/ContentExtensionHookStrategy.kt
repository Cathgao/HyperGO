package com.eggfine.hypergo.hook.rules.ecosystem

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.net.URLEncoder

private const val PKG_CONTENTEXTENSION = "com.miui.contentextension"
private const val PKG_MI_BROWSER = "com.android.browser"

/**
 * Xiaomi Portal / Content Extension (`com.miui.contentextension`) any-browser strategy
 * (`hyperAi.portalOpenInAnyBrowser`):
 * Bytecode-verified against real HyperOS 4 `MIUIContentExtension.apk` (unobfuscated):
 * 1. `com.miui.contentextension.utils.AppsUtils.getIntentWithBrowser(String)Intent`:
 *    replaces hardcoded `mibrowser://home?origin=contentextension&web_url=...` with a standard
 *    `ACTION_VIEW` + `CATEGORY_BROWSABLE` intent for any installed browser.
 * 2. `com.miui.contentextension.utils.AppsUtils.openGlobalSearch(Context, String, String)V`:
 *    redirects Portal text search away from Xiaomi QuickSearchBox (`qsb://query?...`) to a clean
 *    browser search URL (honoring custom search engine URL if configured, defaulting to Bing).
 * 3. `com.miui.contentextension.utils.AppsUtils.startActivity(Context, Intent)V`:
 *    unwraps any residual `mibrowser://` wrapper or `com.android.browser` package lock.
 */
class ContentExtensionHookStrategy : HookStrategy {
    override val id: String = "ecosystem_contentextension"
    override val targetPackage: String = PKG_CONTENTEXTENSION
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.hyperAi.portalOpenInAnyBrowser

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        if (!config.system.hyperAi.portalOpenInAnyBrowser) {
            return handles
        }

        val appsUtilsCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.contentextension.utils.AppsUtils",
            module
        ) ?: return handles

        // 1. AppsUtils.getIntentWithBrowser(String): Intent
        ReflectHelper.findMethodExactOrR8(appsUtilsCls, "getIntentWithBrowser", String::class.java)
            ?.takeIf { it.returnType == Intent::class.java }
            ?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_get_intent_with_browser", m) { chain ->
                    if (config.moduleEnabled && config.system.hyperAi.portalOpenInAnyBrowser) {
                        val rawUrl = chain.getArg(0) as? String
                        val normalized = normalizeHttpUrl(rawUrl)
                        if (normalized != null) {
                            return@hookSafe buildStandardBrowserIntent(normalized)
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }

        // 2. AppsUtils.openGlobalSearch(Context, String words, String injectorPkg): void
        ReflectHelper.findMethodExactOrR8(
            appsUtilsCls,
            "openGlobalSearch",
            Context::class.java,
            String::class.java,
            String::class.java
        )?.takeIf { it.returnType == Void.TYPE }?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_open_global_search", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.portalOpenInAnyBrowser) {
                    val ctx = chain.getArg(0) as? Context
                    val words = (chain.getArg(1) as? String)?.trim()
                    if (ctx != null && !words.isNullOrEmpty()) {
                        val template = config.system.hyperAi.xiaoaiCustomSearchEngineUrl.trim()
                            .ifEmpty { config.system.shareSearchNfc.searchCustomEngineUrl.trim() }
                            .ifEmpty { DEFAULT_PORTAL_SEARCH_TEMPLATE }
                        val searchUrl = formatSearchUrl(template, words)
                        val openIntent = buildStandardBrowserIntent(searchUrl)
                        val launched = runCatching {
                            ctx.startActivity(openIntent)
                            true
                        }.getOrDefault(false)
                        if (launched) {
                            return@hookSafe null
                        }
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

        // 3. AppsUtils.startActivity(Context, Intent): unwrap any mibrowser:// or com.android.browser lock
        ReflectHelper.findMethodExactOrR8(
            appsUtilsCls,
            "startActivity",
            Context::class.java,
            Intent::class.java
        )?.takeIf { it.returnType == Void.TYPE }?.let { m ->
            ReflectHelper.hookBefore(module, "${id}_start_activity_unwrap", m) { chain ->
                if (!config.moduleEnabled || !config.system.hyperAi.portalOpenInAnyBrowser) {
                    return@hookBefore
                }
                val intent = chain.getArg(1) as? Intent ?: return@hookBefore
                unwrapMiBrowserIntent(intent)
            }?.let { handles.add(it) }
        }

        return handles
    }

    private fun unwrapMiBrowserIntent(intent: Intent) {
        val dataStr = intent.dataString
        if (!dataStr.isNullOrEmpty() && dataStr.startsWith("mibrowser://", ignoreCase = true)) {
            val webUrl = runCatching { Uri.parse(dataStr).getQueryParameter("web_url") }.getOrNull()
            val normalized = normalizeHttpUrl(webUrl)
            if (normalized != null) {
                intent.action = Intent.ACTION_VIEW
                intent.data = Uri.parse(normalized)
                intent.setPackage(null)
                intent.component = null
                intent.addCategory(Intent.CATEGORY_BROWSABLE)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                return
            }
        }
        val scheme = intent.scheme?.lowercase()
        if ((scheme == "http" || scheme == "https") &&
            (intent.getPackage() == PKG_MI_BROWSER || intent.component?.packageName == PKG_MI_BROWSER)
        ) {
            intent.setPackage(null)
            intent.component = null
            intent.addCategory(Intent.CATEGORY_BROWSABLE)
        }
    }

    private fun normalizeHttpUrl(rawUrl: String?): String? {
        val trimmed = rawUrl?.trim() ?: return null
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("mibrowser://", ignoreCase = true)) {
            val inner = runCatching { Uri.parse(trimmed).getQueryParameter("web_url") }.getOrNull()
            return normalizeHttpUrl(inner)
        }
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return trimmed
        }
        if (!trimmed.contains("://") && trimmed.contains('.')) {
            return "https://$trimmed"
        }
        return null
    }

    private fun buildStandardBrowserIntent(url: String): Intent {
        return Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra("activity_resizeable", true)
        }
    }

    private fun formatSearchUrl(template: String, query: String): String {
        val encoded = runCatching { URLEncoder.encode(query, "UTF-8") }.getOrDefault(Uri.encode(query))
        return if (template.contains("%s")) {
            template.replace("%s", encoded)
        } else {
            "$template$encoded"
        }
    }

    private companion object {
        const val DEFAULT_PORTAL_SEARCH_TEMPLATE = "https://www.bing.com/search?q=%s"
    }
}
