package com.eggfine.hypergo.hook.rules.misc

import android.app.Activity
import android.app.Dialog
import android.content.ContentProvider
import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.Bundle
import android.provider.Settings
import android.text.InputFilter
import android.text.TextUtils
import android.view.View
import android.widget.EditText
import com.eggfine.hypergo.hook.core.DexKitCacheManager
import com.eggfine.hypergo.hook.core.DexMethodDescriptor
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import org.json.JSONArray
import org.json.JSONObject

/**
 * 3. Xiaomi Phrase & System Clipboard (`com.miui.phrase`) count & expiration limit unlock.
 *
 * Verified against HyperOS 4 `_refs/com.miui.phrase.apk`:
 * - Frequent phrase 20-item UI caps in `com.miui.phrase.PhraseEditActivity#onClick(View)` (`R.id.fab`)
 *   and quick-phrase dialog `com.miui.phrase.l#onClick(View)` (`R.id.add_phrase`), plus optional
 *   `EditText` length filter in `com.miui.phrase.AddPhraseActivity#onCreate(Bundle)`.
 * - System clipboard 72h expiry (`TWELVE_HOUR_TIME_INTERVAL = 259200000L`) and 20-item truncation in:
 *   - `N1.c#e(Context, SQLiteDatabase, ClipboardContentModel, String)` (save path called by `InputProvider`)
 *   - `com.miui.inputmethod.MiuiClipboardManager#getNoExpiredClipboardData(Context, String, long)`
 *   - `com.miui.inputmethod.MiuiClipboardManager#addContentListToJsonArray(String, boolean, List, String)`
 *   - `com.miui.inputmethod.InputMethodClipboardPhrasePopupView#lambda$updateClipboardData$12(ClipboardContentModel)`
 *   - `com.miui.inputmethod.MiuiClipboardManager#init()` (`MAX_CLIP_CONTENT_SIZE = 30000`) and
 *     legacy clear helpers (`clearOldClipboard`, `clearOldClipboardContent`, `clearOldClipboardNew`).
 * - Bonus IME synergy (gated by `imeUnlockFullScreenBar`): `com.miui.provider.InputProvider#f()`
 *   whitelists only 4 OEM keyboards (`f2954f`); allowing the current default IME package grants
 *   full clipboard & phrase access to unlocked 3rd-party IMEs without opening access to arbitrary apps.
 */
class PhraseHookStrategy : HookStrategy {
    override val id: String = "util_miui_phrase_clipboard_limits"
    override val targetPackage: String = "com.miui.phrase"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled &&
            (config.system.utilitiesIme.phraseUnlockClipboardLimits ||
                config.system.utilitiesIme.imeUnlockFullScreenBar)
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        val addPhraseActivityCls = ReflectHelper.loadClassOrNull(classLoader, "com.miui.phrase.AddPhraseActivity")
        val clipboardMgrCls = ReflectHelper.loadClassOrNull(classLoader, "com.miui.inputmethod.MiuiClipboardManager")
        val clipModelCls = ReflectHelper.loadClassOrNull(classLoader, "com.miui.inputmethod.ClipboardContentModel")

        // 1. Lift 20-phrase cap in PhraseEditActivity FAB onClick
        ReflectHelper.loadClassOrNull(classLoader, "com.miui.phrase.PhraseEditActivity")?.let { editCls ->
            ReflectHelper.findMethodExactOrR8(editCls, "onClick", View::class.java)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_phrase_edit_fab", m) { chain ->
                    if (!config.moduleEnabled || !config.system.utilitiesIme.phraseUnlockClipboardLimits) {
                        return@hookSafe chain.proceed()
                    }
                    val activity = chain.thisObject as? Activity ?: return@hookSafe chain.proceed()
                    val view = chain.getArg(0) as? View ?: return@hookSafe chain.proceed()
                    val fabId = activity.resources.getIdentifier("fab", "id", activity.packageName)
                    if (fabId != 0 && view.id == fabId && addPhraseActivityCls != null) {
                        val intent = Intent(activity, addPhraseActivityCls).apply {
                            action = "com.miui.intent.action.PHRASE_ADD"
                        }
                        activity.startActivityForResult(intent, 0)
                        null
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        // 2. Lift 20-phrase cap in quick-phrase Dialog (`com.miui.phrase.l#onClick`)
        val phraseDialogClsName = DexKitCacheManager.getOrFindClass("phrase_quick_dialog_cls") { bridge ->
            bridge.findClass {
                matcher {
                    superClass = "android.app.Dialog"
                    interfaces { add("android.view.View\$OnClickListener") }
                    usingStrings("status_bar_height", "dimen", "android")
                }
            }.firstOrNull()?.name
        } ?: "com.miui.phrase.l"

        ReflectHelper.loadClassOrNull(classLoader, phraseDialogClsName)?.let { dlgCls ->
            ReflectHelper.findMethodExactOrR8(dlgCls, "onClick", View::class.java)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_phrase_dialog_add", m) { chain ->
                    if (!config.moduleEnabled || !config.system.utilitiesIme.phraseUnlockClipboardLimits) {
                        return@hookSafe chain.proceed()
                    }
                    val dialog = chain.thisObject as? Dialog ?: return@hookSafe chain.proceed()
                    val view = chain.getArg(0) as? View ?: return@hookSafe chain.proceed()
                    val ctx = dialog.context
                    val addId = ctx.resources.getIdentifier("add_phrase", "id", ctx.packageName)
                    if (addId != 0 && view.id == addId && addPhraseActivityCls != null) {
                        val intent = Intent(ctx, addPhraseActivityCls).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                        }
                        ctx.startActivity(intent)
                        dialog.dismiss()
                        null
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        // 3. Strip any EditText LengthFilter in AddPhraseActivity so long phrases are not truncated
        if (addPhraseActivityCls != null) {
            ReflectHelper.findMethodExactOrR8(addPhraseActivityCls, "onCreate", Bundle::class.java)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_add_phrase_length", m) { chain, _ ->
                    if (!config.moduleEnabled || !config.system.utilitiesIme.phraseUnlockClipboardLimits) return@hookAfter
                    val activity = chain.thisObject as? Activity ?: return@hookAfter
                    val editText = ReflectHelper.getFieldValue<EditText>(activity, "s") ?: return@hookAfter
                    val current = editText.filters ?: return@hookAfter
                    if (current.any { it is InputFilter.LengthFilter }) {
                        editText.filters = current.filterNot { it is InputFilter.LengthFilter }.toTypedArray()
                    }
                }?.let { handles.add(it) }
            }
        }

        // 4. Primary clipboard save pipeline (`N1.c#e`): skip 72h expiration deletion & raise 20-item cap
        val saveAppendMethod = DexKitCacheManager.getOrFindMethod("phrase_clip_save_append") { bridge ->
            val match = bridge.findMethod {
                matcher {
                    usingStrings("InputPhraseUtils", "addContentToJsonArray newList size = ")
                    paramCount = 4
                    returnType = "java.lang.String"
                }
            }.firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(match.className, match.methodName, match.paramTypeNames)
        }?.resolve(classLoader) ?: ReflectHelper.loadClassOrNull(classLoader, "N1.c")?.let { utilCls ->
            utilCls.declaredMethods.firstOrNull { m ->
                m.name == "e" && m.parameterCount == 4 && m.returnType == String::class.java
            }?.apply { isAccessible = true }
        }

        if (saveAppendMethod != null && clipboardMgrCls != null) {
            ReflectHelper.hookSafe(module, "${id}_clip_save_no_expire", saveAppendMethod) { chain ->
                if (!config.moduleEnabled || !config.system.utilitiesIme.phraseUnlockClipboardLimits) {
                    return@hookSafe chain.proceed()
                }
                val newItem = chain.getArg(2)
                val oldJson = chain.getArg(3) as? String
                val existingRaw = ReflectHelper.invokeStaticMethod(clipboardMgrCls, "jsonToBeanList", oldJson) as? List<*>
                    ?: return@hookSafe chain.proceed()

                val merged = ArrayList<Any>(existingRaw.size + 1)
                if (newItem != null) {
                    merged.add(newItem)
                }
                for (item in existingRaw) {
                    if (item == null) continue
                    if (newItem != null && item == newItem) continue
                    if (merged.size >= MAX_UNLOCKED_CLIPBOARD_ITEMS) break
                    merged.add(item)
                }

                val outArray = JSONArray()
                for (item in merged) {
                    val obj = ReflectHelper.invokeMethod(item, "toJSONObject") as? JSONObject ?: continue
                    outArray.put(obj)
                }
                outArray.toString()
            }?.let { handles.add(it) }
        }

        // 5. Clipboard read path & cross-device merge (`MiuiClipboardManager`)
        if (clipboardMgrCls != null) {
            ReflectHelper.findMethodExactOrR8(
                clipboardMgrCls,
                "getNoExpiredClipboardData",
                Context::class.java,
                String::class.java,
                Long::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_clip_read_no_expire", m) { chain ->
                    if (!config.moduleEnabled || !config.system.utilitiesIme.phraseUnlockClipboardLimits) {
                        return@hookSafe chain.proceed()
                    }
                    val rawJson = chain.getArg(1) as? String
                    val parsed = ReflectHelper.invokeStaticMethod(clipboardMgrCls, "jsonToBeanList", rawJson) as? List<*>
                        ?: return@hookSafe chain.proceed()
                    val result = ArrayList<Any>(minOf(parsed.size, MAX_UNLOCKED_CLIPBOARD_ITEMS))
                    for (item in parsed) {
                        if (item == null) continue
                        val content = ReflectHelper.invokeMethod(item, "getContent") as? String
                        if (TextUtils.isEmpty(content)) continue
                        result.add(item)
                        if (result.size >= MAX_UNLOCKED_CLIPBOARD_ITEMS) break
                    }
                    result
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(
                clipboardMgrCls,
                "addContentListToJsonArray",
                String::class.java,
                Boolean::class.javaPrimitiveType!!,
                List::class.java,
                String::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_clip_merge_list", m) { chain ->
                    if (!config.moduleEnabled || !config.system.utilitiesIme.phraseUnlockClipboardLimits) {
                        return@hookSafe chain.proceed()
                    }
                    val deviceId = chain.getArg(0) as? String
                    val keepTemp = chain.getArg(1) as? Boolean ?: false
                    val incoming = chain.getArg(2) as? List<*> ?: emptyList<Any>()
                    val oldJson = chain.getArg(3) as? String
                    val existing = ReflectHelper.invokeStaticMethod(clipboardMgrCls, "jsonToBeanList", oldJson) as? List<*>
                        ?: emptyList<Any>()

                    val unique = LinkedHashSet<Any>()
                    for (item in incoming) if (item != null) unique.add(item)
                    for (item in existing) if (item != null) unique.add(item)

                    val sorted = unique.sortedByDescending { item ->
                        (ReflectHelper.invokeMethod(item, "getTime") as? Long) ?: 0L
                    }
                    val outArray = JSONArray()
                    for (item in sorted) {
                        val isTemp = (ReflectHelper.invokeMethod(item, "isTemp") as? Boolean) ?: false
                        val itemDev = ReflectHelper.invokeMethod(item, "getDeviceId") as? String
                        if (!keepTemp && isTemp && !TextUtils.isEmpty(deviceId) && deviceId == itemDev) {
                            continue
                        }
                        val obj = ReflectHelper.invokeMethod(item, "toJSONObject") as? JSONObject ?: continue
                        outArray.put(obj)
                        if (outArray.length() >= MAX_UNLOCKED_CLIPBOARD_ITEMS) break
                    }
                    outArray.toString()
                }?.let { handles.add(it) }
            }

            // Bump MAX_CLIP_CONTENT_SIZE (30000 -> 300000) when enabled; restore 30000 when disabled
            ReflectHelper.findMethodExactOrR8(clipboardMgrCls, "init")?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_clip_max_content_size", m) { _, _ ->
                    val targetLimit = if (config.moduleEnabled && config.system.utilitiesIme.phraseUnlockClipboardLimits) {
                        MAX_UNLOCKED_CONTENT_CHARS
                    } else {
                        DEFAULT_CONTENT_CHARS
                    }
                    ReflectHelper.setStaticFieldValue(clipboardMgrCls, "MAX_CLIP_CONTENT_SIZE", targetLimit)
                }?.let { handles.add(it) }
            }

            // Prevent legacy clipboard wipe helpers from clearing existing clipboard entries
            for (clearName in listOf("clearOldClipboard", "clearOldClipboardContent", "clearOldClipboardNew")) {
                ReflectHelper.findMethodExactOrR8(clipboardMgrCls, clearName, Context::class.java)?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_skip_$clearName", m) { chain ->
                        if (config.moduleEnabled && config.system.utilitiesIme.phraseUnlockClipboardLimits) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        // 6. Live popup list cap (`InputMethodClipboardPhrasePopupView#lambda$updateClipboardData$12`)
        if (clipModelCls != null) {
            ReflectHelper.loadClassOrNull(
                classLoader,
                "com.miui.inputmethod.InputMethodClipboardPhrasePopupView"
            )?.let { popupCls ->
                val updateLambda = ReflectHelper.findMethodExactOrR8(
                    popupCls,
                    "lambda\$updateClipboardData\$12",
                    clipModelCls
                ) ?: popupCls.declaredMethods.firstOrNull { m ->
                    m.name.startsWith("lambda\$updateClipboardData\$") &&
                        m.parameterCount == 1 &&
                        m.parameterTypes[0] == clipModelCls
                }?.apply { isAccessible = true }

                if (updateLambda != null) {
                    ReflectHelper.hookSafe(module, "${id}_popup_live_cap", updateLambda) { chain ->
                        if (!config.moduleEnabled || !config.system.utilitiesIme.phraseUnlockClipboardLimits) {
                            return@hookSafe chain.proceed()
                        }
                        val popup = chain.thisObject ?: return@hookSafe chain.proceed()
                        val adapter = ReflectHelper.getFieldValue<Any>(popup, "mInputMethodClipboardAdapter")
                        @Suppress("UNCHECKED_CAST")
                        val adapterList = ReflectHelper.invokeMethod(adapter, "getAdapterList") as? MutableList<Any?>
                        val newModel = chain.getArg(0)
                        val preservedTail = if (adapterList != null &&
                            adapterList.size in 20 until MAX_UNLOCKED_CLIPBOARD_ITEMS
                        ) {
                            adapterList.lastOrNull()
                        } else {
                            null
                        }

                        val res = chain.proceed()
                        if (preservedTail != null &&
                            adapterList != null &&
                            preservedTail != newModel &&
                            adapterList.size < MAX_UNLOCKED_CLIPBOARD_ITEMS &&
                            !adapterList.contains(preservedTail)
                        ) {
                            adapterList.add(preservedTail)
                            ReflectHelper.setFieldValue(popup, "mCurrentImeClipboardList", adapterList)
                        }
                        res
                    }?.let { handles.add(it) }
                }
            }
        }

        // 7. Synergy for `imeUnlockFullScreenBar`: allow active default 3rd-party IME to access InputProvider
        val inputProviderCheck = DexKitCacheManager.getOrFindMethod("phrase_input_provider_whitelist") { bridge ->
            val match = bridge.findMethod {
                matcher {
                    usingStrings("InputProvider", "Invalid caller UID: ")
                    paramCount = 0
                    returnType = "boolean"
                }
            }.firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(match.className, match.methodName, emptyList())
        }?.resolve(classLoader) ?: ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.provider.InputProvider"
        )?.let { ReflectHelper.findMethodExactOrR8(it, "f") }

        if (inputProviderCheck != null) {
            ReflectHelper.hookSafe(module, "${id}_input_provider_active_ime", inputProviderCheck) { chain ->
                val allowed = chain.proceed() as? Boolean ?: false
                if (allowed || !config.moduleEnabled || !config.system.utilitiesIme.imeUnlockFullScreenBar) {
                    return@hookSafe allowed
                }
                val provider = chain.thisObject as? ContentProvider ?: return@hookSafe false
                val ctx = provider.context ?: return@hookSafe false
                val callingUid = Binder.getCallingUid()
                if (callingUid <= 0) return@hookSafe false
                val callerPkg = runCatching { ctx.packageManager.getNameForUid(callingUid) }.getOrNull()
                    ?: return@hookSafe false
                if (callerPkg == ctx.packageName) return@hookSafe true
                val defaultIme = runCatching {
                    Settings.Secure.getString(ctx.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
                }.getOrNull().orEmpty()
                val activeImePkg = defaultIme.substringBefore('/')
                activeImePkg.isNotEmpty() && callerPkg == activeImePkg
            }?.let { handles.add(it) }
        }

        return handles
    }

    companion object {
        private const val MAX_UNLOCKED_CLIPBOARD_ITEMS = 500
        private const val MAX_UNLOCKED_CONTENT_CHARS = 300_000
        private const val DEFAULT_CONTENT_CHARS = 30_000
    }
}
