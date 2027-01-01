package com.eggfine.hypergo.hook.rules.security

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.compat.SecurityCenterTargets
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.HookStrings
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

private const val GEEK_CATEGORY_KEY = "hypergo_geek_category"
private const val EXTRA_GEEK_PKG = "hypergo_pkg"
private const val EXTRA_GEEK_VCODE = "hypergo_vcode"
private const val EXTRA_GEEK_UID = "hypergo_uid"
private const val EXTRA_GEEK_MIN_SDK = "hypergo_min_sdk"
private const val EXTRA_GEEK_TARGET_SDK = "hypergo_target_sdk"

private val HookConfigStore.showsAppDetails: Boolean get() = moduleEnabled && system.security.enhanceAppInfoGeekDetails

/** `enhanceAppInfoGeekDetails`: more about an app on its info page, to be copied with a tap, and its icon opens it. */
internal fun HookStrategy.installAppInfoDetailsHooks(
    module: XposedModule,
    classLoader: ClassLoader,
    config: HookConfigStore,
    handles: MutableList<XposedInterface.HookHandle>
) {
    val fragCls = ReflectHelper.loadClassOrNull(
        classLoader,
        "com.miui.appmanager.fragment.ApplicationsDetailsFragment"
    ) ?: return
    val titlePrefCls = ReflectHelper.loadClassOrNull(
        classLoader,
        "com.miui.appmanager.widget.AppDetailTitlePreference"
    )
    val prefCls = ReflectHelper.loadClassOrNull(classLoader, "androidx.preference.Preference")
    val prefGroupCls = ReflectHelper.loadClassOrNull(classLoader, "androidx.preference.PreferenceGroup")
    val prefCatCls = ReflectHelper.loadClassOrNull(classLoader, "androidx.preference.PreferenceCategory")
    val textPrefCls = ReflectHelper.loadClassOrNull(classLoader, "miuix.preference.TextPreference")

    val pkgInfoField = fragCls.declaredFields.firstOrNull { it.type == PackageInfo::class.java }
        ?.apply { isAccessible = true }
    val appInfoField = fragCls.declaredFields.firstOrNull { it.type == ApplicationInfo::class.java }
        ?.apply { isAccessible = true }
    val titlePrefField = if (titlePrefCls != null) {
        fragCls.declaredFields.firstOrNull { it.type == titlePrefCls }?.apply { isAccessible = true }
    } else {
        null
    }

    // 1. Tag AppDetailTitlePreference with package metadata in initView()
    ReflectHelper.findMethodExactOrR8(fragCls, "initView")?.let { initViewMethod ->
        ReflectHelper.hookAfter(module, "${id}_app_detail_tag_title", initViewMethod) { chain, _ ->
            val frag = chain.thisObject ?: return@hookAfter
            val pkgInfo = runCatching { pkgInfoField?.get(frag) as? PackageInfo }.getOrNull() ?: return@hookAfter
            val titlePref = runCatching { titlePrefField?.get(frag) }.getOrNull() ?: return@hookAfter
            val extras = ReflectHelper.invokeMethod(titlePref, "getExtras") as? Bundle ?: return@hookAfter
            extras.putString(EXTRA_GEEK_PKG, pkgInfo.packageName)
            extras.putLong(EXTRA_GEEK_VCODE, pkgInfo.longVersionCode)
            pkgInfo.applicationInfo?.let { ai ->
                extras.putInt(EXTRA_GEEK_UID, ai.uid)
                extras.putInt(EXTRA_GEEK_MIN_SDK, ai.minSdkVersion)
                extras.putInt(EXTRA_GEEK_TARGET_SDK, ai.targetSdkVersion)
            }
        }?.let(handles::add)
    }

    // 2. AppDetailTitlePreference: tap icon to launch app, long-press label to copy package name, enrich version line
    if (titlePrefCls != null) {
        titlePrefCls.declaredMethods.firstOrNull {
            it.name == "onBindViewHolder" && it.parameterCount == 1
        }?.apply { isAccessible = true }?.let { bindMethod ->
            val iconField = titlePrefCls.declaredFields.firstOrNull { it.type == ImageView::class.java }
                ?.apply { isAccessible = true }
            val iconUriField = ReflectHelper.findFieldOrNull(titlePrefCls, "b")

            ReflectHelper.hookAfter(module, "${id}_app_detail_title_bind", bindMethod) { chain, _ ->
                if (!config.showsAppDetails) return@hookAfter
                val pref = chain.thisObject ?: return@hookAfter
                val extras = ReflectHelper.invokeMethod(pref, "getExtras") as? Bundle
                val pkg = extras?.getString(EXTRA_GEEK_PKG)?.takeIf { it.isNotBlank() }
                    ?: (runCatching { iconUriField?.get(pref) as? String }.getOrNull())
                        ?.substringAfter("://", "")
                        ?.takeIf { it.isNotBlank() }
                    ?: return@hookAfter

                val iconView = runCatching { iconField?.get(pref) as? ImageView }.getOrNull()
                if (iconView != null) {
                    iconView.isClickable = true
                    iconView.setOnClickListener { v ->
                        if (!config.showsAppDetails) return@setOnClickListener
                        val ctx = v.context ?: return@setOnClickListener
                        val launchIntent = ctx.packageManager.getLaunchIntentForPackage(pkg)
                        if (launchIntent != null) {
                            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            runCatching { ctx.startActivity(launchIntent) }
                        } else {
                            Toast.makeText(ctx, pkg, Toast.LENGTH_SHORT).show()
                        }
                    }
                    iconView.setOnLongClickListener { v ->
                        // A page that is open keeps its listeners and rows when this is turned off.
                        if (!config.showsAppDetails) return@setOnLongClickListener false
                        copyTextWithToast(module, v.context, pkg)
                        true
                    }
                }

                val holder = chain.args.getOrNull(0)
                val itemView = ReflectHelper.getFieldValue<View>(holder, "itemView")
                if (itemView != null && extras != null && extras.containsKey(EXTRA_GEEK_VCODE)) {
                    val verId = itemView.resources.getIdentifier(
                        "app_manager_details_appversion",
                        "id",
                        itemView.context.packageName
                    )
                    val verTv = if (verId != 0) itemView.findViewById<TextView>(verId) else null
                    if (verTv != null) {
                        val curText = verTv.text?.toString().orEmpty()
                        val vCode = extras.getLong(EXTRA_GEEK_VCODE)
                        val suffix = " ($vCode)"
                        if (!curText.contains(suffix)) {
                            verTv.text = curText + suffix
                        }
                    }
                }
            }?.let(handles::add)
        }
    }

    // 3. Append copyable geek metadata rows (Package, UID, SDKs, APK Path, Data Path) in onLoadFinished
    if (prefCls != null && prefGroupCls != null && prefCatCls != null && textPrefCls != null) {
        val catCtor = runCatching { prefCatCls.getDeclaredConstructor(Context::class.java) }.getOrNull()
        val textPrefCtor = runCatching { textPrefCls.getDeclaredConstructor(Context::class.java) }.getOrNull()
        val addPrefMethod = ReflectHelper.findMethodExactOrR8(prefGroupCls, "addPreference", prefCls)
        val removePrefMethod = ReflectHelper.findMethodExactOrR8(prefGroupCls, "removePreference", prefCls)
        val findPrefMethod = ReflectHelper.findMethodExactOrR8(
            fragCls,
            "findPreference",
            CharSequence::class.java
        )
        val getScreenMethod = ReflectHelper.findMethodExactOrR8(fragCls, "getPreferenceScreen")
        val getContextMethod = ReflectHelper.findMethodExactOrR8(fragCls, "getContext")

        val loaded = fragCls.declaredMethods.filter { it.name == "onLoadFinished" && it.parameterCount == 2 }
        (loaded + listOfNotNull(SecurityCenterTargets.showLoaded.find(classLoader))).forEach { loadMethod ->
            loadMethod.isAccessible = true
            ReflectHelper.hookAfter(module, "${id}_app_detail_geek_${loadMethod.name}", loadMethod) { chain, _ ->
                val frag = chain.thisObject ?: return@hookAfter
                val screen = runCatching { getScreenMethod?.invoke(frag) }.getOrNull() ?: return@hookAfter
                val existingCat = runCatching { findPrefMethod?.invoke(frag, GEEK_CATEGORY_KEY) }.getOrNull()

                if (!config.showsAppDetails) {
                    if (existingCat != null) {
                        runCatching { removePrefMethod?.invoke(screen, existingCat) }
                    }
                    return@hookAfter
                }
                if (existingCat != null || catCtor == null || textPrefCtor == null || addPrefMethod == null) {
                    return@hookAfter
                }

                val ctx = runCatching { getContextMethod?.invoke(frag) as? Context }.getOrNull() ?: return@hookAfter
                val pkgInfo = runCatching { pkgInfoField?.get(frag) as? PackageInfo }.getOrNull() ?: return@hookAfter
                val appInfo = (runCatching { appInfoField?.get(frag) as? ApplicationInfo }.getOrNull())
                    ?: pkgInfo.applicationInfo
                    ?: return@hookAfter

                val category = runCatching { catCtor.newInstance(ctx) }.getOrNull() ?: return@hookAfter
                ReflectHelper.invokeMethod(category, "setKey", GEEK_CATEGORY_KEY)
                ReflectHelper.invokeMethod(
                    category,
                    "setTitle",
                    HookStrings.get(module, ctx, R.string.hook_app_info_title)
                )
                runCatching { addPrefMethod.invoke(screen, category) }

                val rows = listOf(
                    Triple("hypergo_geek_pkg", R.string.hook_app_info_package, pkgInfo.packageName),
                    Triple(
                        "hypergo_geek_sdk",
                        R.string.hook_app_info_sdk_uid,
                        "minSdk ${appInfo.minSdkVersion} / targetSdk ${appInfo.targetSdkVersion} / UID ${appInfo.uid}"
                    ),
                    Triple("hypergo_geek_apk", R.string.hook_app_info_apk_path, appInfo.sourceDir.orEmpty()),
                    Triple("hypergo_geek_data", R.string.hook_app_info_data_dir, appInfo.dataDir.orEmpty())
                )
                for ((key, titleRes, value) in rows) {
                    if (value.isBlank()) continue
                    val item = runCatching { textPrefCtor.newInstance(ctx) }.getOrNull() ?: continue
                    ReflectHelper.invokeMethod(item, "setKey", key)
                    ReflectHelper.invokeMethod(item, "setTitle", HookStrings.get(module, ctx, titleRes))
                    ReflectHelper.invokeMethod(item, "setSummary", value)
                    ReflectHelper.invokeMethod(item, "setOnPreferenceClickListener", frag)
                    runCatching { addPrefMethod.invoke(category, item) }
                }
            }?.let(handles::add)
        }

        fragCls.declaredMethods.firstOrNull {
            it.name == "onPreferenceClick" && it.parameterCount == 1
        }?.apply { isAccessible = true }?.let { clickMethod ->
            ReflectHelper.hookSafe(module, "${id}_app_detail_geek_copy", clickMethod) { chain ->
                val pref = chain.args.getOrNull(0)
                val key = ReflectHelper.invokeMethod(pref, "getKey") as? String
                if (config.showsAppDetails && key != null && key.startsWith("hypergo_geek_")) {
                    val summary = (ReflectHelper.invokeMethod(pref, "getSummary") as? CharSequence)?.toString()
                    val ctx = ReflectHelper.invokeMethod(pref, "getContext") as? Context
                    if (!summary.isNullOrBlank() && ctx != null) {
                        copyTextWithToast(module, ctx, summary)
                        return@hookSafe true
                    }
                }
                chain.proceed()
            }?.let(handles::add)
        }
    }
}

private fun copyTextWithToast(module: XposedModule, context: Context?, text: String) {
    if (context == null || text.isBlank()) return
    runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("HyperGO", text))
        val message = HookStrings.get(module, context, R.string.hook_copied, text)
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
}
