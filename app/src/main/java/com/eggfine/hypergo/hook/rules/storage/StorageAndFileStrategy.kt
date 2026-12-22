package com.eggfine.hypergo.hook.rules.storage

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.text.TextUtils
import android.widget.TextView
import android.widget.Toast
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.HookStrings
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * Unlocks SAF directory tree restrictions (`Android/data`, `Android/obb`, `Download`)
 * in HyperOS 4 ExternalStorage (`com.android.externalstorage`).
 *
 * Verified against real HyperOS 4.0.6.0 `com.android.externalstorage.apk`:
 * - `com.android.externalstorage.ExternalStorageProvider`:
 *   `shouldBlockDirectoryFromTree(String)Z`, `isRestrictedPath(String, String)Z`, `shouldHideDocument(String)Z`
 */
class ExternalStorageHookStrategy : HookStrategy {
    override val id: String = "external_storage_unlock"
    override val targetPackage: String = "com.android.externalstorage"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled && config.system.settingsStorage.unlockAndroidDataStorage
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.externalstorage.ExternalStorageProvider",
            module
        )?.let { cls ->
            for (name in listOf("shouldBlockDirectoryFromTree", "isRestrictedPath", "shouldHideDocument")) {
                ReflectHelper.findAllMethodsByNameOrR8(cls, name).forEach { m ->
                    if (m.returnType == Boolean::class.javaPrimitiveType) {
                        ReflectHelper.hookSafe(module, "${id}_$name", m) { chain ->
                            if (config.moduleEnabled && config.system.settingsStorage.unlockAndroidDataStorage) {
                                false
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
                }
            }
        }

        return handles
    }
}

/**
 * File Explorer readability & long-press copy helper for HyperOS 4 (`com.android.fileexplorer`).
 *
 * Verified against real HyperOS 4.0.6.0 `com.android.fileexplorer.apk`:
 * - `com.android.fileexplorer.util.TextViewUtils`:
 *   `fitEllipsize(FileItem, TextView, boolean)`, `textViewEllipsize(String, TextView, boolean)`,
 *   `ellipsize(TextView)`, `ellipsizeDirectory(TextView)`
 * - Intercepts BEFORE `ellipsize` / `ellipsizeDirectory` mutates `tv.text` into two-line `str1 + "\n" + str2..`,
 *   preserving the full untruncated filename for single-line middle truncation and long-press clipboard copy.
 */
class FileExplorerHookStrategy : HookStrategy {
    override val id: String = "file_explorer_enhance"
    override val targetPackage: String = "com.android.fileexplorer"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled && config.system.settingsStorage.fileExplorerSingleLineFolder
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        ReflectHelper.loadClassOrNull(classLoader, "com.android.fileexplorer.util.TextViewUtils", module)?.let { cls ->
            ReflectHelper.findAllMethodsByNameOrR8(cls, "fitEllipsize")
                .filter { it.parameterCount == 3 && it.returnType == Void.TYPE }
                .forEach { m ->
                    ReflectHelper.hookSafe(module, "${id}_fit_ellipsize_3", m) { chain ->
                        if (!config.moduleEnabled || !config.system.settingsStorage.fileExplorerSingleLineFolder) {
                            return@hookSafe chain.proceed()
                        }
                        val tv = chain.getArg(1) as? TextView ?: return@hookSafe null
                        val fileItem = chain.getArg(0)
                        val itemPath = if (fileItem != null) {
                            ReflectHelper.invokeMethod(fileItem, "getPath") as? String
                        } else {
                            null
                        }
                        if (itemPath != null) {
                            tv.tag = itemPath
                        }
                        val itemName = if (fileItem != null) {
                            ReflectHelper.invokeMethod(fileItem, "getFileName") as? String
                        } else {
                            null
                        }
                        val fullName = itemName?.takeIf { it.isNotBlank() }
                            ?: extractBaseName(itemPath)
                            ?: tv.text?.toString().orEmpty()
                        applySingleLineAndCopy(module, tv, fullName)
                        null
                    }?.let { handles.add(it) }
                }

            ReflectHelper.findMethodExactOrR8(
                cls,
                "textViewEllipsize",
                String::class.java,
                TextView::class.java,
                Boolean::class.javaPrimitiveType!!
            )?.let { m ->
                if (m.returnType == Void.TYPE) {
                    ReflectHelper.hookSafe(module, "${id}_tv_ellipsize", m) { chain ->
                        if (!config.moduleEnabled || !config.system.settingsStorage.fileExplorerSingleLineFolder) {
                            return@hookSafe chain.proceed()
                        }
                        val rawTag = chain.getArg(0) as? String
                        val tv = chain.getArg(1) as? TextView ?: return@hookSafe null
                        tv.tag = rawTag
                        val curText = tv.text?.toString().orEmpty()
                        val fullName = curText.takeIf { it.isNotBlank() && !it.contains('\n') }
                            ?: extractBaseName(rawTag)
                            ?: curText
                        applySingleLineAndCopy(module, tv, fullName)
                        null
                    }?.let { handles.add(it) }
                }
            }

            for (name in listOf("ellipsize", "ellipsizeDirectory")) {
                ReflectHelper.findMethodExactOrR8(cls, name, TextView::class.java)?.let { m ->
                    if (m.returnType == Void.TYPE) {
                        ReflectHelper.hookSafe(module, "${id}_$name", m) { chain ->
                            if (!config.moduleEnabled || !config.system.settingsStorage.fileExplorerSingleLineFolder) {
                                return@hookSafe chain.proceed()
                            }
                            val tv = chain.getArg(0) as? TextView ?: return@hookSafe null
                            val curText = tv.text?.toString().orEmpty()
                            val fullName = curText.takeIf { it.isNotBlank() && !it.contains('\n') }
                                ?: extractBaseName(tv.tag as? String)
                                ?: curText.replace("\n", "")
                            applySingleLineAndCopy(module, tv, fullName)
                            null
                        }?.let { handles.add(it) }
                    }
                }
            }
        }

        return handles
    }

    private fun extractBaseName(pathOrName: String?): String? {
        if (pathOrName.isNullOrBlank()) return null
        val trimmed = pathOrName.trimEnd('/')
        val slash = trimmed.lastIndexOf('/')
        val name = if (slash >= 0) trimmed.substring(slash + 1) else trimmed
        return name.takeIf { it.isNotBlank() }
    }

    private fun applySingleLineAndCopy(module: XposedModule, tv: TextView, fullName: String) {
        if (fullName.isNotBlank() && tv.text?.toString() != fullName) {
            tv.text = fullName
        }
        tv.setTag(FULL_NAME_TAG_KEY, fullName)
        tv.isSingleLine = true
        tv.maxLines = 1
        tv.ellipsize = TextUtils.TruncateAt.MIDDLE
        if (tv.getTag(LONG_PRESS_TAG_KEY) == null) {
            tv.setTag(LONG_PRESS_TAG_KEY, true)
            tv.setOnLongClickListener { view ->
                val textView = view as? TextView
                val text = (textView?.getTag(FULL_NAME_TAG_KEY) as? String)
                    ?.takeIf { it.isNotBlank() }
                    ?: textView?.text?.toString().orEmpty()
                if (text.isNotBlank()) {
                    val cm = view.context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("filename", text))
                    val message = HookStrings.get(module, view.context, R.string.hook_copied, text)
                    Toast.makeText(view.context, message, Toast.LENGTH_SHORT).show()
                    true
                } else {
                    false
                }
            }
        }
    }

    companion object {
        private const val LONG_PRESS_TAG_KEY = 0x7F119001
        private const val FULL_NAME_TAG_KEY = 0x7F119002
    }
}

/**
 * Reroutes `ACTION_GET_CONTENT` away from Android PhotoPicker back to DocumentsUI / File Manager
 * on HyperOS 4 (`com.android.photopicker`).
 *
 * Verified against real HyperOS 4.0.6.0 `com.android.photopicker.apk`:
 * - `com.android.photopicker.MainActivity.shouldRerouteGetContentRequest()Z`
 * - `com.android.photopicker.hyper.HyperMainActivity` (fallback check)
 */
class PhotoPickerHookStrategy : HookStrategy {
    override val id: String = "photopicker_reroute"
    override val targetPackage: String = "com.android.photopicker"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled && config.system.settingsStorage.bypassPhotoPicker
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        for (clsName in listOf(
            "com.android.photopicker.MainActivity",
            "com.android.photopicker.hyper.HyperMainActivity"
        )) {
            ReflectHelper.loadClassOrNull(classLoader, clsName)?.let { cls ->
                ReflectHelper.findMethodExactOrR8(cls, "shouldRerouteGetContentRequest")?.let { m ->
                    if (m.returnType == Boolean::class.javaPrimitiveType) {
                        ReflectHelper.hookSafe(module, "${id}_${cls.simpleName}", m) { chain ->
                            if (config.moduleEnabled && config.system.settingsStorage.bypassPhotoPicker) {
                                true
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
                }
            }
        }

        return handles
    }
}
