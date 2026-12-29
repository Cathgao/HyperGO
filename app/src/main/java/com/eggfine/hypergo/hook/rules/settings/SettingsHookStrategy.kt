package com.eggfine.hypergo.hook.rules.settings

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.net.Uri
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiManager
import android.os.Bundle
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.HookStrings
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.WeakHashMap

/**
 * System Settings integration & high-risk permission unlock for HyperOS 4 (`com.android.settings`).
 *
 * Verified against real HyperOS 4.0.6.0 `com.android.settings.apk`:
 * - `com.android.settings.MiuiSettings.updateHeaderList(List)`
 * - `com.android.settings.MiuiSettings.onHeaderClick(PreferenceActivity$Header, int)`
 * - `com.android.settings.MiuiSettings$HeaderAdapter.setIcon(HeaderViewHolder, PreferenceActivity$Header)`
 * - `com.android.settings.RestrictedSettingsFragment`:
 *   `isUiRestricted()Z`, `isUiRestrictedByOnlyAdmin()Z`, `isRestrictedAndNotProviderProtected()Z`
 */
class SettingsHookStrategy : HookStrategy {
    override val id: String = "system_settings_integration"
    override val targetPackage: String = "com.android.settings"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled && config.system.settingsStorage.isSettingsActive()
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        installHeaderAndGoogleHooks(module, classLoader, config, handles)
        installUnrestrictSpecialPermsHooks(module, classLoader, config, handles)
        installDirectJumpPermsHooks(module, classLoader, config, handles)
        installNeverSleepTimeoutHooks(module, classLoader, config, handles)
        installSavedWifiPasswordHooks(module, classLoader, config, handles)
        installUsbDefaultSilentHooks(module, classLoader, config, handles)
        installCellularDebugHooks(module, classLoader, config, handles)

        return handles
    }

    private fun installHeaderAndGoogleHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val miuiSettingsCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.settings.MiuiSettings",
            module
        )
        val headerCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.settingslib.miuisettings.preference.PreferenceActivity\$Header",
            module
        )

        if (miuiSettingsCls != null && headerCls != null) {
            ReflectHelper.findMethodExactOrR8(miuiSettingsCls, "updateHeaderList", List::class.java)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_inject_header", m) { chain, _ ->
                    if (!config.moduleEnabled) return@hookAfter
                    val cur = config.system.settingsStorage
                    @Suppress("UNCHECKED_CAST")
                    val headers = chain.getArg(0) as? MutableList<Any> ?: return@hookAfter
                    val activity = chain.thisObject as? Activity

                    if (cur.restoreGoogleAndCellularDebugEntry && activity != null) {
                        injectGoogleSettingsHeaderIfMissing(miuiSettingsCls, headerCls, activity, headers)
                    }

                    if (!cur.injectSettingsEntry) return@hookAfter

                    val alreadyPresent = headers.any { h ->
                        ReflectHelper.getFieldValue<Long>(h, "id") == HYPERGO_HEADER_ID
                    }
                    if (alreadyPresent) return@hookAfter

                    val header = runCatching { headerCls.getDeclaredConstructor().newInstance() }.getOrNull()
                        ?: return@hookAfter
                    ReflectHelper.setFieldValue(header, "id", HYPERGO_HEADER_ID)
                    ReflectHelper.setFieldValue(header, "title", cur.settingsEntryTitle.ifBlank { "HyperGO" })
                    val launchIntent = Intent(Intent.ACTION_MAIN).apply {
                        component = ComponentName("com.eggfine.hypergo", "com.eggfine.hypergo.MainActivity")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    ReflectHelper.setFieldValue(header, "intent", launchIntent)

                    val insertIdx = when (cur.settingsEntryPosition) {
                        0 -> {
                            val myDeviceIdx = headers.indexOfFirst { h ->
                                val frag = ReflectHelper.getFieldValue<String>(h, "fragment").orEmpty()
                                val titleText = ReflectHelper.getFieldValue<CharSequence>(h, "title")?.toString().orEmpty()
                                frag.contains("MiuiMyDeviceSettings", ignoreCase = true) ||
                                    titleText == "我的设备" ||
                                    titleText.equals("My device", ignoreCase = true) ||
                                    titleText.equals("About phone", ignoreCase = true)
                            }
                            if (myDeviceIdx >= 0) (myDeviceIdx + 1).coerceAtMost(headers.size) else minOf(2, headers.size)
                        }
                        1 -> (headers.size - 3).coerceIn(0, headers.size)
                        else -> headers.size
                    }
                    headers.add(insertIdx, header)
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(
                miuiSettingsCls,
                "onHeaderClick",
                headerCls,
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_header_click", m) { chain ->
                    if (config.moduleEnabled && config.system.settingsStorage.injectSettingsEntry) {
                        val header = chain.getArg(0)
                        val headerId = ReflectHelper.getFieldValue<Long>(header, "id")
                        if (headerId == HYPERGO_HEADER_ID) {
                            val activity = chain.thisObject as? Activity
                            val intent = Intent(Intent.ACTION_MAIN).apply {
                                component = ComponentName("com.eggfine.hypergo", "com.eggfine.hypergo.MainActivity")
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            runCatching { activity?.startActivity(intent) }
                            return@hookSafe null
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        ReflectHelper.loadClassOrNull(classLoader, "com.android.settings.MiuiSettings\$HeaderAdapter")?.let { cls ->
            ReflectHelper.findAllMethodsByNameOrR8(cls, "setIcon")
                .filter { it.parameterCount == 2 }
                .forEach { m ->
                    ReflectHelper.hookAfter(module, "${id}_header_icon", m) { chain, _ ->
                        if (!config.moduleEnabled || !config.system.settingsStorage.injectSettingsEntry) return@hookAfter
                        bindHyperGoHeaderIcon(chain.getArg(0), chain.getArg(1))
                    }?.let { handles.add(it) }
                }

            cls.declaredMethods
                .filter {
                    it.name == "onBindViewHolder" &&
                        it.parameterCount == 2 &&
                        it.parameterTypes[1] == Int::class.javaPrimitiveType &&
                        it.parameterTypes[0].name.endsWith("HeaderViewHolder")
                }
                .forEach { m ->
                    ReflectHelper.hookAfter(module, "${id}_header_bind_icon", m) { chain, _ ->
                        if (!config.moduleEnabled || !config.system.settingsStorage.injectSettingsEntry) return@hookAfter
                        val pos = (chain.getArg(1) as? Number)?.toInt() ?: return@hookAfter
                        val header = ReflectHelper.invokeMethod(chain.thisObject, "getItem", pos)
                            ?: return@hookAfter
                        bindHyperGoHeaderIcon(chain.getArg(0), header)
                    }?.let { handles.add(it) }
                }
        }
    }

    private fun installUnrestrictSpecialPermsHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        ReflectHelper.loadClassOrNull(classLoader, "com.android.settings.RestrictedSettingsFragment", module)
            ?.let { cls ->
                val unlockMethods = listOf(
                    "isUiRestricted",
                    "isUiRestrictedByOnlyAdmin",
                    "isRestrictedAndNotProviderProtected"
                )
                for (name in unlockMethods) {
                    ReflectHelper.findAllMethodsByNameOrR8(cls, name).forEach { m ->
                        if (m.returnType == Boolean::class.javaPrimitiveType) {
                            ReflectHelper.hookSafe(module, "${id}_unrestrict_$name", m) { chain ->
                                if (config.moduleEnabled && config.system.settingsStorage.quickGrantHighRiskPerms) {
                                    false
                                } else {
                                    chain.proceed()
                                }
                            }?.let { handles.add(it) }
                        }
                    }
                }
            }

        ReflectHelper.loadClassOrNull(classLoader, "android.app.ecm.EnhancedConfirmationManager")?.let { cls ->
            ReflectHelper.findAllMethodsByNameOrR8(cls, "isRestricted")
                .filter { it.returnType == Boolean::class.javaPrimitiveType }
                .forEach { m ->
                    ReflectHelper.hookSafe(module, "${id}_ecm_is_restricted", m) { chain ->
                        if (config.moduleEnabled && config.system.settingsStorage.quickGrantHighRiskPerms) {
                            false
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
        }

        ReflectHelper.loadClassOrNull(classLoader, "com.android.settingslib.RestrictedLockUtilsInternal")?.let { cls ->
            ReflectHelper.findAllMethodsByNameOrR8(cls, "isEnhancedConfirmationRestricted")
                .filter { it.returnType == Boolean::class.javaPrimitiveType }
                .forEach { m ->
                    ReflectHelper.hookSafe(module, "${id}_rlu_ecm_bool", m) { chain ->
                        if (config.moduleEnabled && config.system.settingsStorage.quickGrantHighRiskPerms) {
                            false
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            ReflectHelper.findAllMethodsByNameOrR8(cls, "checkIfRequiresEnhancedConfirmation")
                .filter { it.returnType == Intent::class.java }
                .forEach { m ->
                    ReflectHelper.hookSafe(module, "${id}_rlu_ecm_intent", m) { chain ->
                        if (config.moduleEnabled && config.system.settingsStorage.quickGrantHighRiskPerms) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
        }

        ReflectHelper.loadClassOrNull(classLoader, "com.android.settingslib.RestrictedPreferenceHelper")?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "isDisabledByEcm")?.let { m ->
                if (m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_rph_is_disabled_ecm", m) { chain ->
                        if (config.moduleEnabled && config.system.settingsStorage.quickGrantHighRiskPerms) {
                            false
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
            for (setterName in listOf("setDisabledByEcm", "setDisabledByHyper")) {
                ReflectHelper.findMethodExactOrR8(cls, setterName, Intent::class.java)?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_rph_$setterName", m) { chain ->
                        if (config.moduleEnabled &&
                            config.system.settingsStorage.quickGrantHighRiskPerms &&
                            chain.args.size == 1 &&
                            chain.getArg(0) != null
                        ) {
                            chain.proceed(arrayOf<Any?>(null))
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
            ReflectHelper.findAllMethodsByNameOrR8(cls, "checkPermissionDisabledAndSetDisabledByHyper")
                .filter { it.parameterCount == 5 && it.returnType == Void.TYPE }
                .forEach { m ->
                    ReflectHelper.hookSafe(module, "${id}_rph_hyper_perm_check", m) { chain ->
                        if (config.moduleEnabled &&
                            config.system.settingsStorage.quickGrantHighRiskPerms &&
                            chain.args.size == 5 &&
                            chain.args[4] is Boolean
                        ) {
                            val patched = chain.args.toTypedArray()
                            patched[4] = true
                            chain.proceed(patched)
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
        }
    }

    @Volatile
    private var cachedIconBitmap: Bitmap? = null

    @Volatile
    private var cachedIconSizePx: Int = 0

    private fun bindHyperGoHeaderIcon(holder: Any?, header: Any?) {
        if (holder == null || header == null) return
        if (ReflectHelper.getFieldValue<Long>(header, "id") != HYPERGO_HEADER_ID) return
        val iconView = ReflectHelper.getFieldValue<ImageView>(holder, "icon")
            ?: holder.javaClass.declaredFields
                .firstOrNull { ImageView::class.java.isAssignableFrom(it.type) }
                ?.apply { isAccessible = true }
                ?.get(holder) as? ImageView
            ?: return

        // MiuiSettings$HeaderAdapter.setIcon sets iconView.visibility = INVISIBLE (0x4) when header.iconRes == 0!
        iconView.visibility = View.VISIBLE
        iconView.imageAlpha = 255
        iconView.imageTintList = null
        iconView.colorFilter = null
        iconView.setImageBitmap(getOrCreateHyperGoIconBitmap(iconView))
    }

    private fun getOrCreateHyperGoIconBitmap(iconView: ImageView): Bitmap {
        val ctx = iconView.context
        val res = iconView.resources
        val sizeResId = res.getIdentifier("header_icon_size", "dimen", ctx.packageName)
            .takeIf { it != 0 }
            ?: res.getIdentifier("header_icon_size", "dimen", "com.android.settings")
        val targetSizePx = (if (sizeResId != 0) res.getDimensionPixelSize(sizeResId) else 0)
            .takeIf { it > 0 }
            ?: ReflectHelper.dpToPx(ctx, 28f)

        val existing = cachedIconBitmap
        if (existing != null && !existing.isRecycled && cachedIconSizePx == targetSizePx) {
            return existing
        }

        val sourceDrawable = loadHyperGoBrandDrawable(ctx, targetSizePx)
        val bmp = Bitmap.createBitmap(targetSizePx, targetSizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        sourceDrawable.setBounds(0, 0, targetSizePx, targetSizePx)
        sourceDrawable.draw(canvas)

        cachedIconSizePx = targetSizePx
        cachedIconBitmap = bmp
        return bmp
    }

    private fun loadHyperGoBrandDrawable(context: Context, fallbackSizePx: Int): Drawable {
        // 1. Prefer ic_hypergo_brand from HyperGO package resources (exact HyperOS squircle, works even if launcher icon is hidden)
        runCatching {
            val pkgCtx = context.createPackageContext(
                "com.eggfine.hypergo",
                Context.CONTEXT_IGNORE_SECURITY
            )
            val resId = pkgCtx.resources.getIdentifier(
                "ic_hypergo_brand",
                "drawable",
                "com.eggfine.hypergo"
            )
            if (resId != 0) {
                pkgCtx.resources.getDrawable(resId, pkgCtx.theme)?.let { return it }
            }
        }
        // 2. Fallback to PackageManager application icon
        runCatching {
            return context.packageManager.getApplicationIcon("com.eggfine.hypergo")
        }
        // 3. Vector badge fallback
        val sizePx = fallbackSizePx
        return object : Drawable() {
            private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            private val hexPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(145, 255, 255, 255)
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            private val rect = RectF()
            private val hexPath = android.graphics.Path()
            private val arrowPath = android.graphics.Path()

            override fun getIntrinsicWidth(): Int = sizePx
            override fun getIntrinsicHeight(): Int = sizePx

            override fun draw(canvas: Canvas) {
                val b = bounds
                val w = b.width().toFloat().takeIf { it > 0f } ?: sizePx.toFloat()
                val h = b.height().toFloat().takeIf { it > 0f } ?: sizePx.toFloat()
                rect.set(b.left.toFloat(), b.top.toFloat(), b.left + w, b.top + h)
                bgPaint.shader = LinearGradient(
                    rect.left,
                    rect.bottom,
                    rect.right,
                    rect.top,
                    intArrayOf(0xFF8CE6FF.toInt(), 0xFF3DD5FF.toInt(), 0xFF5FDFCB.toInt(), 0xFFA3EA6E.toInt()),
                    floatArrayOf(0f, 0.24f, 0.6f, 1f),
                    Shader.TileMode.CLAMP
                )
                val radius = w * 0.24f
                canvas.drawRoundRect(rect, radius, radius, bgPaint)

                val sx = w / 96f
                val sy = h / 96f
                hexPaint.strokeWidth = 7.5f * sx
                arrowPaint.strokeWidth = 9.5f * sx

                hexPath.reset()
                hexPath.moveTo(rect.left + 55f * sx, rect.top + 22f * sy)
                hexPath.lineTo(rect.left + 45f * sx, rect.top + 16f * sy)
                hexPath.lineTo(rect.left + 19f * sx, rect.top + 32f * sy)
                hexPath.lineTo(rect.left + 19f * sx, rect.top + 64f * sy)
                hexPath.lineTo(rect.left + 45f * sx, rect.top + 80f * sy)
                hexPath.lineTo(rect.left + 55f * sx, rect.top + 74f * sy)
                canvas.drawPath(hexPath, hexPaint)

                arrowPath.reset()
                arrowPath.moveTo(rect.left + 40f * sx, rect.top + 33f * sy)
                arrowPath.lineTo(rect.left + 55f * sx, rect.top + 48f * sy)
                arrowPath.lineTo(rect.left + 40f * sx, rect.top + 63f * sy)
                arrowPath.moveTo(rect.left + 60f * sx, rect.top + 33f * sy)
                arrowPath.lineTo(rect.left + 75f * sx, rect.top + 48f * sy)
                arrowPath.lineTo(rect.left + 60f * sx, rect.top + 63f * sy)
                canvas.drawPath(arrowPath, arrowPaint)
            }

            override fun setAlpha(alpha: Int) {
                bgPaint.alpha = alpha
                hexPaint.alpha = (alpha * 0.55f).toInt()
                arrowPaint.alpha = alpha
            }

            override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {
                bgPaint.colorFilter = colorFilter
                hexPaint.colorFilter = colorFilter
                arrowPaint.colorFilter = colorFilter
            }

            @Deprecated("Deprecated in Java")
            override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
        }
    }

    private fun injectGoogleSettingsHeaderIfMissing(
        miuiSettingsCls: Class<*>,
        headerCls: Class<*>,
        activity: Activity,
        headers: MutableList<Any>
    ) {
        val res = activity.resources
        val googleHeaderId = res.getIdentifier("header_google_settings", "id", activity.packageName)
            .takeIf { it != 0 }?.toLong() ?: GOOGLE_FALLBACK_HEADER_ID

        val alreadyExists = headers.any { h ->
            val idVal = ReflectHelper.getFieldValue<Long>(h, "id")
            val intentPkg = ReflectHelper.getFieldValue<Intent>(h, "intent")?.component?.packageName
                ?: ReflectHelper.getFieldValue<Intent>(h, "intent")?.`package`
            idVal == googleHeaderId || intentPkg == "com.google.android.gms"
        }
        if (alreadyExists) return

        val anchorIds = listOf(
            "manufacturer_settings",
            "other_advanced_settings",
            "onedrive_account",
            "accounts_and_backup_settings"
        ).mapNotNull { name ->
            res.getIdentifier(name, "id", activity.packageName).takeIf { it != 0 }?.toLong()
        }.toSet()

        val insertIdx = headers.indexOfFirst { h ->
            val idVal = ReflectHelper.getFieldValue<Long>(h, "id")
            idVal != null && idVal in anchorIds
        }.takeIf { it >= 0 } ?: headers.size

        // 1. Prefer MiuiSettings.getGoogleHeadersTarget(Context) directly (safe on CN ROMs)
        val nativeTargets = ReflectHelper.invokeStaticMethod(
            miuiSettingsCls,
            "getGoogleHeadersTarget",
            activity
        ) as? List<*>
        if (!nativeTargets.isNullOrEmpty()) {
            var offset = insertIdx
            for (item in nativeTargets) {
                if (item != null) {
                    headers.add(offset.coerceAtMost(headers.size), item)
                    offset++
                }
            }
            return
        }

        // 2. Fallback when Google Play Services is installed as a user/basic-GMS package
        val pm = activity.packageManager
        val gmsCandidates = listOf(
            ComponentName("com.google.android.gms", "com.google.android.gms.app.settings.GoogleSettingsIALink"),
            ComponentName("com.google.android.gms", "com.google.android.gms.app.settings.GoogleSettingsLink")
        )
        val resolvedComp = gmsCandidates.firstOrNull { comp ->
            runCatching { pm.getActivityInfo(comp, PackageManager.MATCH_DEFAULT_ONLY) }.isSuccess
        } ?: return

        val header = runCatching { headerCls.getDeclaredConstructor().newInstance() }.getOrNull() ?: return
        ReflectHelper.setFieldValue(header, "id", googleHeaderId)
        ReflectHelper.setFieldValue(header, "title", "Google")
        ReflectHelper.setFieldValue(header, "groupId", 5)
        val googleIconRes = res.getIdentifier("ic_google_settings", "drawable", activity.packageName)
            .takeIf { it != 0 }
            ?: res.getIdentifier("com_google_android_gms", "drawable", activity.packageName)
        if (googleIconRes != 0) {
            ReflectHelper.setFieldValue(header, "iconRes", googleIconRes)
        }
        ReflectHelper.setFieldValue(header, "intent", Intent().setComponent(resolvedComp))
        headers.add(insertIdx.coerceAtMost(headers.size), header)
    }

    private fun installDirectJumpPermsHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val settingsActCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.settings.SettingsActivity"
        ) ?: return
        val subSettingsCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.settings.SubSettings"
        )

        val initialFragField = ReflectHelper.findFieldOrNull(settingsActCls, "initialFragmentName")

        // 1. Direct jump to per-app Overlay & Install Unknown Apps detail fragment
        ReflectHelper.findMethodExactOrR8(
            settingsActCls,
            "redirectTabletActivity",
            Bundle::class.java
        )?.let { redirectMethod ->
            ReflectHelper.hookBefore(module, "${id}_direct_jump_overlay_unknown", redirectMethod) { chain ->
                if (!config.moduleEnabled || !config.system.settingsStorage.directJumpHighRiskPerms) {
                    return@hookBefore
                }
                val act = chain.thisObject as? Activity ?: return@hookBefore
                val intent = act.intent ?: return@hookBefore
                val action = intent.action ?: return@hookBefore
                if (action != "android.settings.action.MANAGE_OVERLAY_PERMISSION" &&
                    action != "android.settings.MANAGE_UNKNOWN_APP_SOURCES"
                ) {
                    return@hookBefore
                }

                var dataUri = intent.data
                if (dataUri == null || dataUri.scheme != "package" || dataUri.schemeSpecificPart.isNullOrBlank()) {
                    val senderPkg = resolveSenderPackage(act, intent)
                    if (!senderPkg.isNullOrBlank()) {
                        dataUri = Uri.parse("package:$senderPkg")
                        intent.data = dataUri
                    }
                }
                if (dataUri != null && dataUri.scheme == "package" && !dataUri.schemeSpecificPart.isNullOrBlank()) {
                    val targetFrag = if (action == "android.settings.action.MANAGE_OVERLAY_PERMISSION") {
                        "com.android.settings.applications.appinfo.DrawOverlayDetails"
                    } else {
                        "com.android.settings.applications.appinfo.ExternalSourcesDetails"
                    }
                    runCatching { initialFragField?.set(act, targetFrag) }
                }
            }?.let(handles::add)
        }

        // 2. Direct jump to caller app's Accessibility service switch page
        if (subSettingsCls != null) {
            ReflectHelper.findMethodExactOrR8(
                settingsActCls,
                "onCreate",
                Bundle::class.java
            )?.let { onCreateMethod ->
                ReflectHelper.hookAfter(module, "${id}_direct_jump_accessibility", onCreateMethod) { chain, _ ->
                    if (!config.moduleEnabled || !config.system.settingsStorage.directJumpHighRiskPerms) {
                        return@hookAfter
                    }
                    if (chain.args.getOrNull(0) != null) return@hookAfter
                    val act = chain.thisObject as? Activity ?: return@hookAfter
                    val intent = act.intent ?: return@hookAfter
                    if (intent.action != "android.settings.ACCESSIBILITY_SETTINGS") return@hookAfter
                    if (intent.getBooleanExtra(EXTRA_A11Y_JUMPED, false)) return@hookAfter

                    val senderPkg = resolveSenderPackage(act, intent) ?: return@hookAfter
                    if (senderPkg == act.packageName ||
                        senderPkg == "com.miui.home" ||
                        senderPkg == "com.android.systemui"
                    ) {
                        return@hookAfter
                    }

                    val a11yMgr = act.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
                        ?: return@hookAfter
                    val matchedService: AccessibilityServiceInfo = a11yMgr.installedAccessibilityServiceList
                        ?.firstOrNull { info -> info.resolveInfo?.serviceInfo?.packageName == senderPkg }
                        ?: return@hookAfter

                    val svcInfo = matchedService.resolveInfo?.serviceInfo ?: return@hookAfter
                    val pm = act.packageManager
                    val appLabel = runCatching {
                        pm.getApplicationLabel(pm.getApplicationInfo(senderPkg, 0)).toString()
                    }.getOrNull().orEmpty().ifBlank { senderPkg }
                    val description = runCatching {
                        matchedService.loadDescription(pm)
                    }.getOrNull().orEmpty()

                    intent.putExtra(EXTRA_A11Y_JUMPED, true)
                    val component = ComponentName(senderPkg, svcInfo.name)
                    val fragArgs = Bundle().apply {
                        putParcelable("component_name", component)
                        putString("package", senderPkg)
                        putString("preference_key", component.flattenToString())
                        putString("title", appLabel)
                        putString("summary", description)
                    }
                    val jumpIntent = Intent(act, subSettingsCls).apply {
                        action = Intent.ACTION_MAIN
                        putExtra(":settings:show_fragment_title", appLabel)
                        putExtra(":settings:source_metrics", 0)
                        putExtra(":settings:show_fragment_title_resid", -1)
                        putExtra(
                            ":settings:show_fragment",
                            "com.android.settings.accessibility.VolumeShortcutToggleAccessibilityServicePreferenceFragment"
                        )
                        putExtra(":settings:show_fragment_args", fragArgs)
                    }
                    runCatching { act.startActivity(jumpIntent) }
                }?.let(handles::add)
            }
        }
    }

    private fun resolveSenderPackage(activity: Activity, intent: Intent): String? {
        val fromField = ReflectHelper.getFieldValue<String>(intent, "mSenderPackageName")
            ?.takeIf { it.isNotBlank() }
        if (fromField != null) return fromField
        val fromCalling = ReflectHelper.invokeMethod(activity, "getInitialCallingPackage") as? String
        return fromCalling?.takeIf { it.isNotBlank() && it != activity.packageName }
    }

    private fun installNeverSleepTimeoutHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val timeoutPrefCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.settings.KeyguardTimeoutDropDownPreference"
        ) ?: return

        val ctxField = ReflectHelper.findFieldOrNull(timeoutPrefCls, "mContext")
        val updateDisableMethod = ReflectHelper.findMethodExactOrR8(
            timeoutPrefCls,
            "updateDisableState",
            Boolean::class.javaPrimitiveType!!
        )
        val setEnabledMethod = ReflectHelper.findMethodExactOrR8(
            timeoutPrefCls,
            "setEnabled",
            Boolean::class.javaPrimitiveType!!
        )

        ReflectHelper.findMethodExactOrR8(timeoutPrefCls, "disableUnusableTimeouts")?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_unlock_never_sleep", m) { chain ->
                if (!config.moduleEnabled || !config.system.settingsStorage.unlockNeverSleepOption) {
                    return@hookSafe chain.proceed()
                }
                val pref = chain.thisObject ?: return@hookSafe chain.proceed()
                val ctx = runCatching { ctxField?.get(pref) as? Context }.getOrNull()
                    ?: return@hookSafe chain.proceed()
                val dpm = ctx.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
                val adminMax = dpm?.getMaximumTimeToLock(null) ?: 0L
                if (adminMax == 0L) {
                    runCatching { updateDisableMethod?.invoke(pref, true) }
                    runCatching { setEnabledMethod?.invoke(pref, true) }
                    return@hookSafe null
                }
                chain.proceed()
            }?.let(handles::add)
        }
    }

    private fun installSavedWifiPasswordHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val savedWifiFragCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.settings.wifi.MiuiSavedAccessPointsWifiSettings"
        )
        val savedPrefCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.settings.wifi.SavedAccessPointPreference"
        )
        val wifiDppUtilsCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.settings.wifi.dpp.WifiDppUtils"
        )

        // 1. Show plaintext Wi-Fi password in Saved Networks list summary & copy on tap
        if (savedPrefCls != null && wifiDppUtilsCls != null) {
            val wifiEntryField = ReflectHelper.findFieldOrNull(savedPrefCls, "mWifiEntry")
            val knownPasswords = WeakHashMap<Any, String>()
            savedPrefCls.declaredMethods.firstOrNull {
                it.name == "onBindViewHolder" && it.parameterCount == 1
            }?.apply { isAccessible = true }?.let { bindMethod ->
                ReflectHelper.hookBefore(module, "${id}_saved_wifi_pwd_summary", bindMethod) { chain ->
                    if (!config.moduleEnabled || !config.system.settingsStorage.showWifiPlaintextPassword) {
                        return@hookBefore
                    }
                    val pref = chain.thisObject ?: return@hookBefore
                    val ctx = ReflectHelper.invokeMethod(pref, "getContext") as? Context ?: return@hookBefore
                    val wifiEntry = runCatching { wifiEntryField?.get(pref) }.getOrNull() ?: return@hookBefore
                    // The system is asked for all networks each time, and it hands out a new configuration after a change.
                    val network = ReflectHelper.invokeMethod(wifiEntry, "getWifiConfiguration") ?: return@hookBefore
                    val plainPwd = knownPasswords[network]
                        ?: extractPlainWifiPassword(ctx, wifiDppUtilsCls, wifiEntry)?.also { if (it.isNotBlank()) knownPasswords[network] = it }
                    if (!plainPwd.isNullOrBlank()) {
                        ReflectHelper.invokeMethod(
                            pref,
                            "setSummary",
                            HookStrings.get(module, ctx, R.string.hook_wifi_password, plainPwd)
                        )
                    }
                }?.let(handles::add)
            }

            if (savedWifiFragCls != null) {
                val actionModeField = ReflectHelper.findFieldOrNull(savedWifiFragCls, "isInActinoMode")
                val wifiMgrField = ReflectHelper.findFieldOrNull(savedWifiFragCls, "mWifiManager")
                savedWifiFragCls.declaredMethods.firstOrNull {
                    it.name == "onPreferenceTreeClick" && it.parameterCount == 2
                }?.apply { isAccessible = true }?.let { treeClickMethod ->
                    ReflectHelper.hookSafe(module, "${id}_saved_wifi_tap_copy", treeClickMethod) { chain ->
                        if (!config.moduleEnabled || !config.system.settingsStorage.showWifiPlaintextPassword) {
                            return@hookSafe chain.proceed()
                        }
                        val frag = chain.thisObject ?: return@hookSafe chain.proceed()
                        val inActionMode = runCatching { actionModeField?.getBoolean(frag) }.getOrNull() == true
                        val clickedPref = chain.args.getOrNull(1)
                        if (!inActionMode && clickedPref != null && savedPrefCls.isInstance(clickedPref)) {
                            val act = ReflectHelper.invokeMethod(frag, "getActivity") as? Activity
                            val wifiEntry = runCatching { wifiEntryField?.get(clickedPref) }.getOrNull()
                            val wifiMgr = runCatching { wifiMgrField?.get(frag) as? WifiManager }.getOrNull()
                            if (act != null && wifiEntry != null) {
                                val pwd = extractPlainWifiPassword(act, wifiDppUtilsCls, wifiEntry, wifiMgr)
                                if (!pwd.isNullOrBlank()) {
                                    val cm = act.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Wi-Fi Password", pwd))
                                    val message = HookStrings.get(module, act, R.string.hook_wifi_password_copied, pwd)
                                    Toast.makeText(act, message, Toast.LENGTH_SHORT).show()
                                    return@hookSafe true
                                }
                            }
                        }
                        chain.proceed()
                    }?.let(handles::add)
                }
            }
        }

        // 2. Ensure QR share generator fragment password view is visible & selectable
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.settings.wifi.dpp.WifiDppQrCodeGeneratorFragment"
        )?.let { qrFragCls ->
            ReflectHelper.findMethodExactOrR8(
                qrFragCls,
                "onViewCreated",
                View::class.java,
                Bundle::class.java
            )?.let { onViewCreated ->
                ReflectHelper.hookAfter(module, "${id}_wifi_qr_pwd_visible", onViewCreated) { chain, _ ->
                    if (!config.moduleEnabled || !config.system.settingsStorage.showWifiPlaintextPassword) {
                        return@hookAfter
                    }
                    val root = chain.args.getOrNull(0) as? View ?: return@hookAfter
                    val pwdResId = root.resources.getIdentifier("password", "id", root.context.packageName)
                    val pwdTv = if (pwdResId != 0) root.findViewById<TextView>(pwdResId) else null
                    if (pwdTv != null && !pwdTv.text.isNullOrBlank()) {
                        pwdTv.visibility = View.VISIBLE
                        pwdTv.setTextIsSelectable(true)
                    }
                }?.let(handles::add)
            }
        }
    }

    private fun extractPlainWifiPassword(
        context: Context,
        wifiDppUtilsCls: Class<*>,
        wifiEntry: Any,
        wifiManagerHint: WifiManager? = null
    ): String? {
        val wifiMgr = wifiManagerHint
            ?: (context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager)
            ?: return null
        val wifiConfig = ReflectHelper.invokeMethod(wifiEntry, "getWifiConfiguration") as? WifiConfiguration
            ?: return null
        val rawKey = ReflectHelper.invokeStaticMethod(
            wifiDppUtilsCls,
            "getPresharedKey",
            wifiMgr,
            wifiConfig
        ) as? String ?: return null
        val unquoted = ReflectHelper.invokeStaticMethod(
            wifiDppUtilsCls,
            "removeFirstAndLastDoubleQuotes",
            rawKey
        ) as? String ?: rawKey
        return unquoted.takeIf { it.isNotBlank() && it != "*" }
    }

    private fun installUsbDefaultSilentHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val usbBackendCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.settings.connecteddevice.usb.UsbBackend"
        )

        // 1. Suppress HyperOS 4 bottom-sheet USB chooser (UsbPreferenceActivity) & apply default USB mode
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.settings.connecteddevice.usb.UsbPreferenceActivity"
        )?.let { usbPrefActCls ->
            val dismissMethod = ReflectHelper.findMethodExactOrR8(usbPrefActCls, "dismissDialogAndFinish")
            ReflectHelper.findMethodExactOrR8(
                usbPrefActCls,
                "onCreate",
                Bundle::class.java
            )?.let { onCreate ->
                ReflectHelper.hookAfter(module, "${id}_usb_pref_silent_default", onCreate) { chain, _ ->
                    if (!config.moduleEnabled || !config.system.settingsStorage.usbDefaultModeNoDialog) {
                        return@hookAfter
                    }
                    val act = chain.thisObject as? Activity ?: return@hookAfter
                    if (usbBackendCls != null) {
                        runCatching {
                            val backend = usbBackendCls.getDeclaredConstructor(Context::class.java).newInstance(act)
                            val defFuncs = (ReflectHelper.invokeMethod(backend, "getDefaultUsbFunctions") as? Long) ?: 0L
                            val curFuncs = (ReflectHelper.invokeMethod(backend, "getCurrentFunctions") as? Long) ?: 0L
                            if (defFuncs != 0L && defFuncs != curFuncs) {
                                val supported = ReflectHelper.invokeMethod(
                                    backend,
                                    "areFunctionsSupported",
                                    defFuncs
                                ) as? Boolean ?: true
                                if (supported) {
                                    ReflectHelper.invokeMethod(backend, "setCurrentFunctions", defFuncs)
                                }
                            }
                        }
                    }
                    if (dismissMethod != null) {
                        runCatching { dismissMethod.invoke(act) }
                    } else if (!act.isFinishing) {
                        act.finish()
                    }
                }?.let(handles::add)
            }
        }

        // 2. Suppress MTP connection failure nag dialog (MtpConnectionActivity)
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.settings.connecteddevice.usb.MtpConnectionActivity"
        )?.let { mtpActCls ->
            ReflectHelper.findMethodExactOrR8(
                mtpActCls,
                "onCreate",
                Bundle::class.java
            )?.let { onCreate ->
                ReflectHelper.hookAfter(module, "${id}_mtp_dialog_suppress", onCreate) { chain, _ ->
                    if (!config.moduleEnabled || !config.system.settingsStorage.usbDefaultModeNoDialog) {
                        return@hookAfter
                    }
                    val act = chain.thisObject as? Activity ?: return@hookAfter
                    val dlg = ReflectHelper.getFieldValue<Any>(act, "mCheckBoxDialog")
                    ReflectHelper.invokeMethod(dlg, "dismiss")
                    if (!act.isFinishing) {
                        act.finish()
                    }
                }?.let(handles::add)
            }
        }
    }

    private fun installCellularDebugHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.settings.development.CellularNetworkPreferenceController"
        )?.let { ctrlCls ->
            for (methodName in listOf(
                "isAvailable",
                "isCellularNetworkAvailable",
                "isFiveGVonrConfigAvailable",
                "isShowPreferredNetworkTypeInDevelopmentAvailable"
            )) {
                for (m in ReflectHelper.findAllMethodsByNameOrR8(ctrlCls, methodName)) {
                    if (m.returnType == Boolean::class.javaPrimitiveType) {
                        ReflectHelper.hookSafe(module, "${id}_cell_debug_${m.name}", m) { chain ->
                            if (config.moduleEnabled && config.system.settingsStorage.restoreGoogleAndCellularDebugEntry) {
                                true
                            } else {
                                chain.proceed()
                            }
                        }?.let(handles::add)
                    }
                }
            }
        }
    }

    companion object {
        private const val HYPERGO_HEADER_ID = 0x48595047L // "HYPG"
        private const val GOOGLE_FALLBACK_HEADER_ID = 0x474F4F47L // "GOOG"
        private const val EXTRA_A11Y_JUMPED = "hypergo_a11y_jumped"
    }
}
