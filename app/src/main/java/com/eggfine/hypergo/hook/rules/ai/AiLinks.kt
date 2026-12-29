package com.eggfine.hypergo.hook.rules.ai

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.eggfine.hypergo.hook.core.ReflectHelper
import java.lang.reflect.Method
import java.net.URLEncoder

internal const val PKG_XIAOMI_BROWSER = "com.android.browser"

internal val THIRD_PARTY_EXCLUDE_PACKAGES = listOf(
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

/** The method of a class known by name, provided that its tag says that it still is the same class. */
internal fun findTaggedClassMethod(
    classLoader: ClassLoader,
    knownClass: String,
    expectedTag: String,
    tagField: String = "TAG",
    selector: (Class<*>) -> Method?
): Method? {
    val cls = ReflectHelper.loadClassOrNull(classLoader, knownClass) ?: return null
    val tagValue = ReflectHelper.getStaticFieldValue<String>(cls, tagField)
    if (tagValue != expectedTag) return null
    return selector(cls)?.apply { isAccessible = true }
}

/**
 * Shared browser-resolution & URL-unwrapping utilities for HyperOS 4 AI link opening.
 */
internal object HyperAiBrowserHelper {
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
