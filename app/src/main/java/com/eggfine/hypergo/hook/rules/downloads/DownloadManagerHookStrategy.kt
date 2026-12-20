package com.eggfine.hypergo.hook.rules.downloads

import android.content.Context
import android.os.Bundle
import android.text.TextUtils
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import com.eggfine.hypergo.hook.core.DexKitCacheManager
import com.eggfine.hypergo.hook.core.DexMethodDescriptor
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import org.luckypray.dexkit.query.FindClass
import org.luckypray.dexkit.query.FindField
import org.luckypray.dexkit.query.FindMethod
import org.luckypray.dexkit.query.matchers.ClassMatcher
import org.luckypray.dexkit.query.matchers.FieldMatcher
import org.luckypray.dexkit.query.matchers.MethodMatcher
import java.io.File
import java.lang.reflect.Field

/**
 * Purifies HyperOS 4 Download Provider (`com.android.providers.downloads`) by preventing
 * Xunlei SDK (`XLConfig` / `XLDownloadCfg`) from creating `.xlDownload` directories and debug logs
 * in external storage root (`/storage/emulated/0/.xlDownload`).
 *
 * Bytecode-verified against HyperOS 4.0.6.0 (`OS4.0.6.0.XBLCNXM`, SDK 37) `com.android.providers.downloads.apk`:
 * - `com.android.providers.downloads.config.XLConfig`:
 *   - `private static String logDir` (`<sdcard>/.xlDownload/dp.log`)
 *   - `public static String logSoDir` (`<sdcard>/.xlDownload/dp_so.log`)
 *   - `public static boolean isDebug()`
 *   - `public static void setDebug(Context, boolean, String)`
 *   - `public static void setSoDebug(boolean, String)`
 *   - `public static String getLogPath()` / `getLogSoPath()`
 * - `com.android.providers.downloads.config.DownloadSettings$XLSecureConfigSettings`:
 *   - `public static String getDpDebugLogPath(String)`
 * - Defense-in-depth `java.io.File.mkdir()` / `mkdirs()` guard scoped to `com.android.providers.downloads`.
 */
class DownloadProviderHookStrategy : HookStrategy {
    override val id: String = "download_provider_purify"
    override val targetPackage: String = "com.android.providers.downloads"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled && config.system.downloads.blockXlDownloadDir
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        val safeLogDir = "/data/user/0/com.android.providers.downloads/cache/xl_logs"
        val safeDpLogPath = "$safeLogDir/dp.log"
        val safeDpSoLogPath = "$safeLogDir/dp_so.log"

        // 1. Redirect XLConfig static log paths and suppress debug log initialization
        val xlConfigCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.providers.downloads.config.XLConfig"
        )
        if (xlConfigCls != null) {
            val origLogDir = ReflectHelper.getStaticFieldValue(xlConfigCls, "logDir") as? String
            val origLogSoDir = ReflectHelper.getStaticFieldValue(xlConfigCls, "logSoDir") as? String

            fun syncStaticLogPaths(blockXl: Boolean) {
                if (blockXl) {
                    ReflectHelper.setStaticFieldValue(xlConfigCls, "logDir", safeDpLogPath)
                    ReflectHelper.setStaticFieldValue(xlConfigCls, "logSoDir", safeDpSoLogPath)
                } else {
                    if (origLogDir != null) {
                        ReflectHelper.setStaticFieldValue(xlConfigCls, "logDir", origLogDir)
                    }
                    if (origLogSoDir != null) {
                        ReflectHelper.setStaticFieldValue(xlConfigCls, "logSoDir", origLogSoDir)
                    }
                }
            }

            syncStaticLogPaths(config.moduleEnabled && config.system.downloads.blockXlDownloadDir)
            config.addOnSystemChangeListener { sys ->
                syncStaticLogPaths(config.moduleEnabled && sys.downloads.blockXlDownloadDir)
            }
            config.addOnChangeListener {
                syncStaticLogPaths(config.moduleEnabled && config.system.downloads.blockXlDownloadDir)
            }

            ReflectHelper.findMethodExactOrR8(xlConfigCls, "isDebug")?.let { method ->
                if (method.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_xl_is_debug", method) { chain ->
                        if (config.moduleEnabled && config.system.downloads.blockXlDownloadDir) {
                            false
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }

            ReflectHelper.findMethodExactOrR8(
                xlConfigCls,
                "setDebug",
                Context::class.java,
                Boolean::class.javaPrimitiveType!!,
                String::class.java
            )?.let { method ->
                if (method.returnType == Void.TYPE) {
                    ReflectHelper.hookSafe(module, "${id}_xl_set_debug", method) { chain ->
                        if (config.moduleEnabled && config.system.downloads.blockXlDownloadDir) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }

            ReflectHelper.findMethodExactOrR8(
                xlConfigCls,
                "setSoDebug",
                Boolean::class.javaPrimitiveType!!,
                String::class.java
            )?.let { method ->
                if (method.returnType == Void.TYPE) {
                    ReflectHelper.hookSafe(module, "${id}_xl_set_so_debug", method) { chain ->
                        if (config.moduleEnabled && config.system.downloads.blockXlDownloadDir) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }

            ReflectHelper.findMethodExactOrR8(xlConfigCls, "getLogPath")?.let { method ->
                if (method.returnType == String::class.java) {
                    ReflectHelper.hookSafe(module, "${id}_xl_get_log_path", method) { chain ->
                        if (config.moduleEnabled && config.system.downloads.blockXlDownloadDir) {
                            safeDpLogPath
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }

            ReflectHelper.findMethodExactOrR8(xlConfigCls, "getLogSoPath")?.let { method ->
                if (method.returnType == String::class.java) {
                    ReflectHelper.hookSafe(module, "${id}_xl_get_log_so_path", method) { chain ->
                        if (config.moduleEnabled && config.system.downloads.blockXlDownloadDir) {
                            safeDpSoLogPath
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        // 2. Sanitize persisted XLSecureConfigSettings debug_dp_path
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.providers.downloads.config.DownloadSettings\$XLSecureConfigSettings"
        )?.let { secureCfgCls ->
            ReflectHelper.findMethodExactOrR8(
                secureCfgCls,
                "getDpDebugLogPath",
                String::class.java
            )?.let { method ->
                if (method.returnType == String::class.java) {
                    ReflectHelper.hookSafe(module, "${id}_xl_secure_log_path", method) { chain ->
                        if (config.moduleEnabled && config.system.downloads.blockXlDownloadDir) {
                            val fallback = chain.args.getOrNull(0) as? String
                            if (fallback != null && !isXlExternalPath(fallback)) {
                                fallback
                            } else {
                                safeDpLogPath
                            }
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        // 3. Process-local File.mkdir / File.mkdirs guard blocking any /.xlDownload creation on external storage
        for (methodName in listOf("mkdir", "mkdirs")) {
            ReflectHelper.findMethodExactOrR8(File::class.java, methodName)?.let { method ->
                ReflectHelper.hookSafe(module, "${id}_file_$methodName", method) { chain ->
                    if (config.moduleEnabled && config.system.downloads.blockXlDownloadDir) {
                        val file = chain.thisObject as? File
                        if (file != null && isXlExternalPath(file.path)) {
                            return@hookSafe false
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        return handles
    }

    private fun isXlExternalPath(path: String): Boolean {
        if (path.isEmpty()) return false
        val normalized = path.replace('\\', '/')
        return normalized.contains("/.xlDownload", ignoreCase = true) &&
            !normalized.startsWith("/data/")
    }
}

/**
 * Purifies & enhances HyperOS 4 Download Manager UI (`com.android.providers.downloads.ui`):
 * 1. `hideXunleiBrand`: Hides the top ActionBar Xunlei icon (`@id/icon_xl` in `J0.h.e0(ActionBar)`),
 *    legacy ActionBar movable container icon, and task detail Xunlei engine/VIP promotion banners
 *    (`@id/llDownloadEngine`, `@id/speedup_layout` in `J0.k.o0(K0.b)`).
 * 2. `showFullDownloadUrl`: Unmasks source descriptions (e.g. `"从浏览器下载"`) in `DetailFragment`
 *    (`J0.k.o0(K0.b)`) so the full download URL (`bVar.o`) and native Copy button (`@id/from_content`)
 *    are always displayed without permanently mutating the `DownloadInfo` model.
 *
 * Bytecode-verified against HyperOS 4.0.6.0 (`OS4.0.6.0.XBLCNXM`, SDK 37) `com.android.providers.downloads.ui.apk`:
 * - `J0.h` (`ContentFragment`, extends `miuix.appcompat.app.Fragment`, strings `"tab_index"`, `"Alt+Enter"`):
 *   - `protected void e0(miuix.appcompat.app.ActionBar)` -> inflates `@id/icon_xl` into `ImageView` field `n`.
 * - `J0.k` (`DetailFragment`, string `"[[DetailFragment recommendview::statisticsExpo]] entry"`):
 *   - `public void o0(K0.b)` -> binds task details (`from_uri`, `from_content`, `llDownloadEngine`, `tvEngineTip`).
 * - `K0.b` (`DownloadInfo` parcelable model):
 *   - `public String o` (full download URL)
 *   - `public String y` (masked source description matched against `"从.+下载"`).
 */
class DownloadUiHookStrategy : HookStrategy {
    override val id: String = "download_ui_purify"
    override val targetPackage: String = "com.android.providers.downloads.ui"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        val dl = config.system.downloads
        return config.moduleEnabled && (dl.hideXunleiBrand || dl.showFullDownloadUrl)
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        installContentFragmentBrandHooks(module, classLoader, config, handles)
        installDetailFragmentHooks(module, classLoader, config, handles)

        return handles
    }

    private fun installContentFragmentBrandHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. Resolve R8-obfuscated ContentFragment (J0.h on OS4.0.6.0) via DexKitCacheManager + fallback
        val contentFragmentName = DexKitCacheManager.getOrFindClass("dlui_content_fragment") { bridge ->
            bridge.findClass(
                FindClass.create().matcher(
                    ClassMatcher.create()
                        .superClass("miuix.appcompat.app.Fragment")
                        .usingStrings("tab_index", "Alt+Enter")
                )
            ).singleOrNull()?.name
        } ?: "J0.h"

        val contentFragmentCls = ReflectHelper.loadClassOrNull(classLoader, contentFragmentName)
            ?: ReflectHelper.loadClassOrNull(classLoader, "J0.h")

        val miuixActionBarCls = ReflectHelper.loadClassOrNull(classLoader, "miuix.appcompat.app.ActionBar")
        if (contentFragmentCls != null && miuixActionBarCls != null) {
            val xlIconFields = contentFragmentCls.declaredFields
                .filter { ImageView::class.java.isAssignableFrom(it.type) }
                .onEach { runCatching { it.isAccessible = true } }

            val initActionBarMethod = contentFragmentCls.declaredMethods.firstOrNull { m ->
                m.returnType == Void.TYPE &&
                    m.parameterCount == 1 &&
                    m.parameterTypes[0] == miuixActionBarCls
            }?.apply { isAccessible = true }

            if (initActionBarMethod != null) {
                ReflectHelper.hookAfter(
                    module,
                    "${id}_content_actionbar_xl",
                    initActionBarMethod
                ) { chain, _ ->
                    if (!config.moduleEnabled || !config.system.downloads.hideXunleiBrand) return@hookAfter
                    val fragment = chain.thisObject ?: return@hookAfter
                    hideActionBarXlIcon(fragment, xlIconFields)
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(contentFragmentCls, "onResume")?.let { onResume ->
                ReflectHelper.hookAfter(module, "${id}_content_resume_xl", onResume) { chain, _ ->
                    if (!config.moduleEnabled || !config.system.downloads.hideXunleiBrand) return@hookAfter
                    val fragment = chain.thisObject ?: return@hookAfter
                    hideActionBarXlIcon(fragment, xlIconFields)
                }?.let { handles.add(it) }
            }
        }

        // 2. Optional legacy/helper ActionBar movable container initializer if present in DEX
        val legacyActionBarDesc = DexKitCacheManager.getOrFindMethod("dlui_legacy_actionbar_xl") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .returnType("void")
                        .paramCount(4)
                        .usingStrings("not found ACTION_BAR_MOVABLE_CONTAINER ")
                )
            ).singleOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }
        legacyActionBarDesc?.resolve(classLoader)?.let { method ->
            if (method.parameterCount >= 4 && ImageView::class.java.isAssignableFrom(method.parameterTypes[3])) {
                ReflectHelper.hookSafe(module, "${id}_legacy_actionbar_xl", method) { chain ->
                    if (config.moduleEnabled && config.system.downloads.hideXunleiBrand) {
                        val args = Array(chain.args.size) { idx -> chain.args[idx] }
                        (args[3] as? ImageView)?.apply {
                            isClickable = false
                            visibility = View.GONE
                        }
                        args[3] = null
                        chain.proceed(args)
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }
    }

    private fun hideActionBarXlIcon(fragment: Any, xlIconFields: List<Field>) {
        for (field in xlIconFields) {
            val icon = runCatching { field.get(fragment) as? ImageView }.getOrNull() ?: continue
            val resName = runCatching {
                if (icon.id != View.NO_ID) icon.resources.getResourceEntryName(icon.id) else ""
            }.getOrDefault("")
            if (xlIconFields.size == 1 || resName.contains("xl", ignoreCase = true)) {
                icon.isClickable = false
                icon.visibility = View.GONE
                val parent = icon.parent
                if (parent is ViewGroup && parent.childCount <= 1) {
                    parent.visibility = View.GONE
                }
            }
        }
    }

    private fun installDetailFragmentHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // Resolve DetailFragment.o0(K0.b) (binds task detail UI)
        val detailBindDesc = DexKitCacheManager.getOrFindMethod("dlui_detail_bind_task") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .declaredClass(
                            ClassMatcher.create()
                                .usingStrings("[[DetailFragment recommendview::statisticsExpo]] entry")
                        )
                        .returnType("void")
                        .paramCount(1)
                        .usingStrings("from_browser")
                )
            ).singleOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        } ?: DexMethodDescriptor("J0.k", "o0", listOf("K0.b"))

        val bindMethod = detailBindDesc.resolve(classLoader)
            ?: DexMethodDescriptor("J0.k", "o0", listOf("K0.b")).resolve(classLoader)
        if (bindMethod == null) {
            HookLogger.warn(module, "${id}_detail_bind_missing", "target=${detailBindDesc.className}#${detailBindDesc.methodName}")
            return
        }

        val detailFragmentCls = bindMethod.declaringClass
        val taskInfoCls = bindMethod.parameterTypes.firstOrNull() ?: return

        // Resolve [urlFieldName, descFieldName] on DownloadInfo (K0.b -> ["o", "y"] on OS4.0.6.0)
        val infoFieldNames = DexKitCacheManager.getOrFindStrings("dlui_task_info_url_desc_fields") { bridge ->
            val urlField = bridge.findField(
                FindField.create().matcher(
                    FieldMatcher.create()
                        .declaredClass(taskInfoCls.name)
                        .type("java.lang.String")
                        .addReadMethod(
                            MethodMatcher.create()
                                .declaredClass(detailFragmentCls.name)
                                .name("onClick")
                        )
                )
            ).firstOrNull()?.fieldName

            val readStringFields = bridge.findField(
                FindField.create().matcher(
                    FieldMatcher.create()
                        .declaredClass(taskInfoCls.name)
                        .type("java.lang.String")
                        .addReadMethod(
                            MethodMatcher.create()
                                .declaredClass(detailFragmentCls.name)
                                .name(bindMethod.name)
                                .paramCount(1)
                        )
                )
            ).map { it.fieldName }.distinct()

            // In DetailFragment.o0(b), b.y (desc), b.r (referer pkg), and b.o (url) are read;
            // b.y is passed to DetailFragment.T(String) ("从.+下载") whereas b.r is only used for K0.a sub-items.
            val descCandidates = bridge.findField(
                FindField.create().matcher(
                    FieldMatcher.create()
                        .declaredClass(taskInfoCls.name)
                        .type("java.lang.String")
                        .addWriteMethod(
                            MethodMatcher.create()
                                .usingStrings("column_app_name", "title")
                        )
                )
            ).map { it.fieldName }

            val resolvedUrl = urlField ?: "o"
            val resolvedDesc = descCandidates.firstOrNull { it in readStringFields && it != resolvedUrl }
                ?: if ("y" in readStringFields) "y" else readStringFields.lastOrNull { it != resolvedUrl } ?: "y"
            listOf(resolvedUrl, resolvedDesc)
        }

        val urlFieldName = infoFieldNames.getOrNull(0)?.takeIf { it.isNotBlank() } ?: "o"
        val descFieldName = infoFieldNames.getOrNull(1)?.takeIf { it.isNotBlank() } ?: "y"
        val urlField = ReflectHelper.findFieldOrNull(taskInfoCls, urlFieldName)
            ?: ReflectHelper.findFieldOrNull(taskInfoCls, "o")
        val descField = ReflectHelper.findFieldOrNull(taskInfoCls, descFieldName)
            ?: ReflectHelper.findFieldOrNull(taskInfoCls, "y")

        ReflectHelper.hookSafe(module, "${id}_detail_bind_task", bindMethod) { chain ->
            val dlCfg = config.system.downloads
            val activeShowUrl = config.moduleEnabled && dlCfg.showFullDownloadUrl
            val activeHideBrand = config.moduleEnabled && dlCfg.hideXunleiBrand
            val taskObj = chain.args.getOrNull(0)

            var savedDesc: Any? = null
            var descOverridden = false
            if (activeShowUrl && taskObj != null && descField != null) {
                val currentUrl = runCatching { urlField?.get(taskObj) as? String }.getOrNull()
                if (!currentUrl.isNullOrBlank()) {
                    savedDesc = runCatching { descField.get(taskObj) }.getOrNull()
                    if (savedDesc is String && savedDesc.isNotEmpty()) {
                        runCatching {
                            descField.set(taskObj, "")
                            descOverridden = true
                        }
                    }
                }
            }

            val result = try {
                chain.proceed()
            } finally {
                if (descOverridden && taskObj != null && descField != null) {
                    runCatching { descField.set(taskObj, savedDesc) }
                }
            }

            val fragment = chain.thisObject
            if (fragment != null) {
                val rootView = findFragmentRootView(fragment)
                if (activeShowUrl && taskObj != null) {
                    val currentUrl = runCatching { urlField?.get(taskObj) as? String }.getOrNull()
                    if (!currentUrl.isNullOrBlank() && !isLocalTorrentPath(currentUrl)) {
                        ensureCopyButtonVisible(fragment, rootView)
                    }
                }
                if (activeHideBrand) {
                    hideDetailXunleiViews(fragment, rootView)
                }
            }

            result
        }?.let { handles.add(it) }

        // Also hide Xunlei speedup/engine views right after view inflation on DetailFragment
        ReflectHelper.findMethodExactOrR8(
            detailFragmentCls,
            "onViewCreated",
            View::class.java,
            Bundle::class.java
        )?.let { onViewCreated ->
            ReflectHelper.hookAfter(module, "${id}_detail_view_created", onViewCreated) { chain, _ ->
                if (!config.moduleEnabled || !config.system.downloads.hideXunleiBrand) return@hookAfter
                val view = chain.args.getOrNull(0) as? View
                val fragment = chain.thisObject ?: return@hookAfter
                hideDetailXunleiViews(fragment, view)
            }?.let { handles.add(it) }
        }
    }

    private fun isLocalTorrentPath(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.endsWith(".torrent", ignoreCase = true) &&
            (trimmed.startsWith("/") || trimmed.startsWith("file://", ignoreCase = true)) &&
            runCatching { File(trimmed.removePrefix("file://")).exists() }.getOrDefault(false)
    }

    private fun findFragmentRootView(fragment: Any): View? {
        ReflectHelper.findMethodExactOrR8(fragment.javaClass, "getView")?.let { getView ->
            (runCatching { getView.invoke(fragment) }.getOrNull() as? View)?.let { return it }
        }
        return null
    }

    private fun ensureCopyButtonVisible(fragment: Any, rootView: View?) {
        val v = rootView ?: return
        val res = v.resources ?: return
        val pkg = v.context?.packageName ?: targetPackage
        val copyViewId = res.getIdentifier("from_content", "id", pkg)
        if (copyViewId != 0) {
            (v.findViewById<View>(copyViewId) as? TextView)?.let { copyTv ->
                if (copyTv.visibility != View.VISIBLE && !TextUtils.isEmpty(copyTv.text)) {
                    copyTv.visibility = View.VISIBLE
                }
            }
        }
    }

    private fun hideDetailXunleiViews(fragment: Any, rootView: View?) {
        val v = rootView ?: findFragmentRootView(fragment) ?: return
        val res = v.resources ?: return
        val pkg = v.context?.packageName ?: targetPackage

        for (idName in listOf("llDownloadEngine", "speedup_layout", "speedup_content")) {
            val viewId = res.getIdentifier(idName, "id", pkg)
            if (viewId != 0) {
                v.findViewById<View>(viewId)?.let { target ->
                    target.isClickable = false
                    target.visibility = View.GONE
                }
            }
        }
    }
}
