package com.eggfine.hypergo.hook.rules.search

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.Base64
import com.eggfine.hypergo.hook.core.DexKitCacheManager
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import org.luckypray.dexkit.query.FindClass
import org.luckypray.dexkit.query.matchers.ClassMatcher
import java.io.ByteArrayOutputStream
import java.lang.reflect.Constructor
import java.util.ArrayList
import java.util.LinkedHashMap
import java.util.concurrent.ConcurrentHashMap

/**
 * HyperOS 4 (`OS4.0.6.0.XBLCNXM`, Android 17 / SDK 37) Global Search Engine extender
 * (`com.android.quicksearchbox` -> `ShareSearchNfcConfig`):
 *
 * Bytecode-verified against `com.android.quicksearchbox.apk`:
 * - `SearchEngineItem` (`com.android.quicksearchbox.xiaomi.searchengine.h`, `"SearchEngineItem{searchEngineName='"`):
 *   10-arg constructor `(name, channelNo, showIcon, searchUrl, iconUrl, zhCN, zhTW, enUS, boCN, ugCN)`
 *   using `{searchTerms}` query placeholder and Glide-compatible `data:image/png;base64,...` icon URLs.
 * - `SearchEngineSet` (R8-merged into `E2.a`, `"SearchEngineSet{searchBox="`):
 *   5-arg constructor `(j searchBox, j hotList, LinkedHashMap defaultMap, LinkedHashMap sceneMap, LinkedHashMap extraMap)`
 *   where `j` holds `a: LinkedHashMap<String, h>`, `b: List<h>`, and `c: int` (`homepageSearchEngineCount`).
 */
class QuickSearchEngineStrategy : HookStrategy {
    override val id: String = "quick_search_box_engines"
    override val targetPackage: String = "com.android.quicksearchbox"
    override val matchAllSubProcesses: Boolean = true

    private val iconDataUriCache = ConcurrentHashMap<String, String>()

    override fun isEnabled(config: HookConfigStore): Boolean {
        val s = config.system.shareSearchNfc
        return config.moduleEnabled && (
            s.searchAddBingAndGoogle ||
                s.searchCustomEngineUrl.isNotBlank()
            )
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        val itemClassName = DexKitCacheManager.getOrFindClass("qsb_search_engine_item") { bridge ->
            bridge.findClass(
                FindClass.create().matcher(
                    ClassMatcher.create()
                        .usingStrings("SearchEngineItem{searchEngineName='", "title_zh_CN")
                )
            ).singleOrNull()?.name
        } ?: "com.android.quicksearchbox.xiaomi.searchengine.h"

        val setClassName = DexKitCacheManager.getOrFindClass("qsb_search_engine_set") { bridge ->
            bridge.findClass(
                FindClass.create().matcher(
                    ClassMatcher.create()
                        .usingStrings("SearchEngineSet{searchBox=")
                )
            ).singleOrNull()?.name
        } ?: "E2.a"

        val itemCls = ReflectHelper.loadClassOrNull(classLoader, itemClassName)
            ?: ReflectHelper.loadClassOrNull(
                classLoader,
                "com.android.quicksearchbox.xiaomi.searchengine.h"
            )
            ?: return handles

        val setCls = ReflectHelper.loadClassOrNull(classLoader, setClassName)
            ?: ReflectHelper.loadClassOrNull(classLoader, "E2.a")
            ?: return handles

        val itemCtor: Constructor<*> = itemCls.declaredConstructors.firstOrNull { ctor ->
            ctor.parameterCount == 10 &&
                ctor.parameterTypes[0] == String::class.java &&
                ctor.parameterTypes[2] == Boolean::class.javaPrimitiveType
        }?.apply { isAccessible = true } ?: return handles

        val setCtor: Constructor<*> = setCls.declaredConstructors.firstOrNull { ctor ->
            ctor.parameterCount == 5 &&
                LinkedHashMap::class.java.isAssignableFrom(ctor.parameterTypes[3])
        }?.apply { isAccessible = true } ?: return handles

        ReflectHelper.hookBefore(module, "qsb_inject_search_engines", setCtor) { chain ->
            if (!config.moduleEnabled) return@hookBefore
            val s = config.system.shareSearchNfc
            if (!s.searchAddBingAndGoogle && s.searchCustomEngineUrl.isBlank()) return@hookBefore

            val extras = buildExtraSearchEngineItems(itemCtor, s.searchAddBingAndGoogle, s.searchCustomEngineName, s.searchCustomEngineUrl)
            if (extras.isEmpty()) return@hookBefore

            // 1. Update sceneSearchEngineMap (args[3]) for both SearchBox and HotList scenes
            @Suppress("UNCHECKED_CAST")
            val sceneMap = chain.args.getOrNull(3) as? LinkedHashMap<String, Any?>
            if (sceneMap != null) {
                for (sceneKey in listOf("globalSearchSearchBox", "globalSearchHotList")) {
                    @Suppress("UNCHECKED_CAST")
                    val engineMap = sceneMap[sceneKey] as? LinkedHashMap<String, Any?> ?: continue
                    for ((key, item) in extras) {
                        if (!engineMap.containsKey(key)) {
                            engineMap[key] = item
                        }
                    }
                }
            }

            // 2. Update SearchEngineData (j) in args[0] (searchBox) and args[1] (hotList)
            for (idx in 0..1) {
                val engineDataObj = chain.args.getOrNull(idx) ?: continue
                appendItemsIntoEngineData(engineDataObj, extras)
            }
        }?.let(handles::add)

        return handles
    }

    private fun buildExtraSearchEngineItems(
        itemCtor: Constructor<*>,
        addBingAndGoogle: Boolean,
        customNameRaw: String,
        customUrlRaw: String
    ): List<Pair<String, Any>> {
        val items = ArrayList<Pair<String, Any>>(3)

        if (addBingAndGoogle) {
            createSearchEngineItem(
                ctor = itemCtor,
                key = "bing",
                searchUrl = "https://www.bing.com/search?q={searchTerms}",
                iconDataUri = getOrBuildBadgeDataUri("bing", "B", 0xFF0078D4.toInt()),
                zhCn = "必应",
                zhTw = "必應",
                enUs = "Bing"
            )?.let { items.add("bing" to it) }

            createSearchEngineItem(
                ctor = itemCtor,
                key = "google",
                searchUrl = "https://www.google.com/search?q={searchTerms}",
                iconDataUri = getOrBuildBadgeDataUri("google", "G", 0xFF4285F4.toInt()),
                zhCn = "谷歌",
                zhTw = "Google",
                enUs = "Google"
            )?.let { items.add("google" to it) }
        }

        val trimmedUrl = customUrlRaw.trim()
        if (trimmedUrl.isNotEmpty()) {
            val normalizedUrl = when {
                trimmedUrl.contains("{searchTerms}") -> trimmedUrl
                trimmedUrl.contains("%s") -> trimmedUrl.replace("%s", "{searchTerms}")
                else -> trimmedUrl + "{searchTerms}"
            }
            val title = customNameRaw.trim()
            val badgeGlyph = title.firstOrNull()?.uppercaseChar()?.toString() ?: "S"
            createSearchEngineItem(
                ctor = itemCtor,
                key = "custom",
                searchUrl = normalizedUrl,
                iconDataUri = getOrBuildBadgeDataUri("custom_$badgeGlyph", badgeGlyph, 0xFF10B981.toInt()),
                zhCn = title.ifEmpty { "自定义" },
                zhTw = title.ifEmpty { "自訂" },
                enUs = title.ifEmpty { "Custom" }
            )?.let { items.add("custom" to it) }
        }

        return items
    }

    private fun createSearchEngineItem(
        ctor: Constructor<*>,
        key: String,
        searchUrl: String,
        iconDataUri: String,
        zhCn: String,
        zhTw: String,
        enUs: String
    ): Any? = runCatching {
        ctor.newInstance(
            key,
            "",
            true,
            searchUrl,
            iconDataUri,
            zhCn,
            zhTw,
            enUs,
            zhCn,
            zhCn
        )
    }.getOrNull()

    private fun appendItemsIntoEngineData(
        engineDataObj: Any,
        extras: List<Pair<String, Any>>
    ) {
        val cls = engineDataObj.javaClass
        val mapField = cls.declaredFields.firstOrNull { LinkedHashMap::class.java.isAssignableFrom(it.type) }
            ?.apply { isAccessible = true }
        val listField = cls.declaredFields.firstOrNull { List::class.java.isAssignableFrom(it.type) }
            ?.apply { isAccessible = true }

        @Suppress("UNCHECKED_CAST")
        val map = mapField?.get(engineDataObj) as? LinkedHashMap<String, Any?>
        val existingKeys = HashSet<String>()
        if (map != null) {
            existingKeys.addAll(map.keys)
            for ((k, item) in extras) {
                if (!map.containsKey(k)) {
                    map[k] = item
                }
            }
        }

        val currentList = listField?.get(engineDataObj) as? List<*>
        if (listField != null && currentList != null) {
            val mutableCopy = ArrayList<Any?>(currentList)
            var addedCount = 0
            for ((k, item) in extras) {
                if (k !in existingKeys) {
                    mutableCopy.add(item)
                    addedCount++
                }
            }
            if (addedCount > 0) {
                listField.set(engineDataObj, mutableCopy)
                // Ensure homepageSearchEngineCount (first int field) covers the newly appended engines
                val countField = cls.declaredFields.firstOrNull { it.type == Int::class.javaPrimitiveType }
                    ?.apply { isAccessible = true }
                if (countField != null) {
                    val curLimit = countField.getInt(engineDataObj)
                    if (curLimit in 1 until mutableCopy.size) {
                        countField.setInt(engineDataObj, mutableCopy.size)
                    }
                }
            }
        }
    }

    private fun getOrBuildBadgeDataUri(cacheKey: String, glyph: String, bgColor: Int): String {
        iconDataUriCache[cacheKey]?.let { return it }
        val generated = runCatching {
            val size = 72
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = bgColor
                style = Paint.Style.FILL
            }
            val radius = size * 0.28f
            canvas.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), radius, radius, bgPaint)

            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFFFFFF.toInt()
                textSize = size * 0.52f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.DEFAULT_BOLD
            }
            val fm = textPaint.fontMetrics
            val baseline = (size / 2f) - (fm.ascent + fm.descent) / 2f
            canvas.drawText(glyph.take(1), size / 2f, baseline, textPaint)

            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            bmp.recycle()
            "data:image/png;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }.getOrDefault("")

        if (generated.isNotEmpty()) {
            iconDataUriCache[cacheKey] = generated
        }
        return generated
    }
}
