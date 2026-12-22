package com.eggfine.hypergo.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button as M3Button
import androidx.compose.material3.FilledTonalButton as M3FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text as M3Text
import androidx.compose.material3.TextButton as M3TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.eggfine.hypergo.BuildConfig
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.hook.core.SystemModuleCatalog
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoFeedback
import com.eggfine.hypergo.ui.designsystem.LocalIsDarkTheme
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.TabRowDefaults
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

private data class DeviceAboutInfo(
    val displayName: String,
    val marketModel: String,
    val androidVersion: String,
    val osVersion: String,
    val hardwareCode: String,
    val isHyperOs4: Boolean
)

private fun readSystemProp(key: String): String {
    return runCatching {
        val spClass = Class.forName("android.os.SystemProperties")
        val getMethod = spClass.getMethod("get", String::class.java, String::class.java)
        (getMethod.invoke(null, key, "") as? String).orEmpty().trim()
    }.getOrDefault("")
}

private fun loadDeviceAboutInfo(): DeviceAboutInfo {
    val marketName = readSystemProp("ro.product.marketname")
        .ifBlank { readSystemProp("ro.product.odm.marketname") }
        .ifBlank { Build.MODEL }
    val customName = readSystemProp("persist.sys.device_name")
        .ifBlank { marketName }
    val osCode = readSystemProp("ro.mi.os.version.code")
    val osName = readSystemProp("ro.mi.os.version.name")
    val osIncremental = readSystemProp("ro.mi.os.version.incremental")
    val osVersion = osIncremental
        .ifBlank { readSystemProp("ro.build.version.incremental") }
        .ifBlank { Build.DISPLAY }
    val androidVersion = readSystemProp("ro.build.version.release")
        .ifBlank { Build.VERSION.RELEASE }
    val hwCode = listOf(Build.MODEL, Build.DEVICE)
        .filter { it.isNotBlank() }
        .distinct()
        .joinToString(" / ")

    val isHyperOs4 = osCode == "4" ||
        osName.startsWith("OS4", ignoreCase = true) ||
        osIncremental.startsWith("OS4", ignoreCase = true) ||
        osIncremental.startsWith("4.")

    return DeviceAboutInfo(
        displayName = customName,
        marketModel = marketName,
        androidVersion = androidVersion,
        osVersion = osVersion,
        hardwareCode = hwCode,
        isHyperOs4 = isHyperOs4
    )
}

@Composable
fun AboutScreen(
    state: HyperGoUiState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    onRefreshFramework: () -> Unit
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current
    val uiStyle = LocalUiStyle.current
    val showFeedback = LocalHyperGoFeedback.current
    val device = remember { loadDeviceAboutInfo() }
    val fw = state.framework
    var showSponsorSheet by remember { mutableStateOf(false) }

    val buildTag = if (BuildConfig.DEBUG) "debug" else "release"
    val versionSubtitle = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) | $buildTag"

    Box(modifier = modifier.fillMaxSize()) {
        // Layer 0: Exact HyperCeiler AGSL RuntimeShader background (RenderEffect.createShaderEffect)
        AndroidView(
            factory = { ctx ->
                HyperCeilerBgEffectView(ctx).apply {
                    setDarkTheme(isDark)
                }
            },
            update = { view ->
                view.setDarkTheme(isDark)
            },
            modifier = Modifier.fillMaxSize()
        )

        // Layer 1: Scrollable About content using 100% official Miuix Card (12.dp margin) & Preferences
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(
                top = 0.dp,
                bottom = contentPadding.calculateBottomPadding() + 24.dp
            ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item(key = "about_hero") {
                AndroidView(
                    factory = { ctx ->
                        HyperCeilerHeroHeaderView(ctx).apply {
                            bind(versionSubtitle, isDark)
                        }
                    },
                    update = { view ->
                        view.bind(versionSubtitle, isDark)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (!device.isHyperOs4) {
                item(key = "about_os_warn") {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        colors = CardDefaults.defaultColors(
                            color = MiuixTheme.colorScheme.errorContainer
                        )
                    ) {
                        BasicComponent(
                            title = stringResource(R.string.unsupported_system_version),
                            summary = stringResource(R.string.unsupported_system_version_summary, device.osVersion)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }

            item(key = "about_device") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    BasicComponent(
                        title = stringResource(R.string.device_name),
                        endActions = {
                            MiuixText(
                                text = device.displayName,
                                fontSize = MiuixTheme.textStyles.body2.fontSize,
                                color = MiuixTheme.colorScheme.onSurfaceVariantActions
                            )
                        }
                    )
                    BasicComponent(
                        title = stringResource(R.string.device_model),
                        endActions = {
                            MiuixText(
                                text = device.marketModel,
                                fontSize = MiuixTheme.textStyles.body2.fontSize,
                                color = MiuixTheme.colorScheme.onSurfaceVariantActions
                            )
                        }
                    )
                    BasicComponent(
                        title = stringResource(R.string.android_version),
                        endActions = {
                            MiuixText(
                                text = device.androidVersion,
                                fontSize = MiuixTheme.textStyles.body2.fontSize,
                                color = MiuixTheme.colorScheme.onSurfaceVariantActions
                            )
                        }
                    )
                    BasicComponent(
                        title = stringResource(R.string.os_version),
                        endActions = {
                            MiuixText(
                                text = device.osVersion,
                                fontSize = MiuixTheme.textStyles.body2.fontSize,
                                color = MiuixTheme.colorScheme.onSurfaceVariantActions
                            )
                        }
                    )
                }
                Spacer(Modifier.height(12.dp))
            }

            item(key = "about_qq_group") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    ArrowPreference(
                        title = stringResource(R.string.qq_group),
                        summary = stringResource(R.string.qq_group_summary),
                        endActions = {
                            MiuixText(
                                text = "979604922",
                                fontSize = MiuixTheme.textStyles.body2.fontSize,
                                color = MiuixTheme.colorScheme.onSurfaceVariantActions
                            )
                        },
                        onClick = {
                            val qqGroupNumber = "979604922"
                            val qqGroupUri =
                                "mqqapi://card/show_pslcard?src_type=internal&version=1&uin=$qqGroupNumber&card_type=group&source=qrcode"
                            val opened = runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(qqGroupUri))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                                true
                            }.getOrDefault(false)
                            if (!opened) {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("qq_group", qqGroupNumber))
                                val msg = HyperGoApp.str(R.string.qq_group_number_copied, qqGroupNumber)
                                if (uiStyle == UiStyle.MIUIX) {
                                    showFeedback(msg)
                                } else {
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    )
                    ArrowPreference(
                        title = stringResource(R.string.support_hypergo),
                        summary = stringResource(R.string.support_hypergo_summary),
                        endActions = {
                            MiuixText(
                                text = stringResource(R.string.wechat_alipay),
                                fontSize = MiuixTheme.textStyles.body2.fontSize,
                                color = MiuixTheme.colorScheme.onSurfaceVariantActions
                            )
                        },
                        onClick = { showSponsorSheet = true }
                    )
                }
                Spacer(Modifier.height(12.dp))
            }

            item(key = "about_framework") {
                val frameworkText = if (fw.isBound) {
                    "${fw.frameworkName.ifBlank { "LSPosed" }} API ${fw.apiVersion}"
                } else {
                    stringResource(R.string.not_active)
                }
                val scopeText = if (fw.isBound) {
                    "${fw.scopes.size} / ${SystemModuleCatalog.declaredScopes.size}"
                } else {
                    stringResource(R.string.scopes_declared, SystemModuleCatalog.declaredScopes.size)
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    ArrowPreference(
                        title = stringResource(R.string.framework_status),
                        summary = if (fw.isBound) stringResource(R.string.tap_refresh_framework_connection) else stringResource(R.string.module_isnt_active_tap_refresh),
                        endActions = {
                            MiuixText(
                                text = frameworkText,
                                fontSize = MiuixTheme.textStyles.body2.fontSize,
                                color = MiuixTheme.colorScheme.onSurfaceVariantActions
                            )
                        },
                        onClick = onRefreshFramework
                    )
                    BasicComponent(
                        title = stringResource(R.string.active_scopes),
                        endActions = {
                            MiuixText(
                                text = scopeText,
                                fontSize = MiuixTheme.textStyles.body2.fontSize,
                                color = MiuixTheme.colorScheme.onSurfaceVariantActions
                            )
                        }
                    )
                    BasicComponent(
                        title = stringResource(R.string.module_package),
                        endActions = {
                            MiuixText(
                                text = BuildConfig.APPLICATION_ID,
                                fontSize = MiuixTheme.textStyles.body2.fontSize,
                                color = MiuixTheme.colorScheme.onSurfaceVariantActions
                            )
                        }
                    )
                    if (device.hardwareCode.isNotBlank()) {
                        BasicComponent(
                            title = stringResource(R.string.hardware_codename),
                            endActions = {
                                MiuixText(
                                    text = device.hardwareCode,
                                    fontSize = MiuixTheme.textStyles.body2.fontSize,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantActions
                                )
                            }
                        )
                    }
                }
            }
        }

        SponsorSupportSheet(
            show = showSponsorSheet,
            uiStyle = uiStyle,
            onDismiss = { showSponsorSheet = false },
            onShowFeedback = { msg ->
                if (uiStyle == UiStyle.MIUIX) {
                    showFeedback(msg)
                } else {
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
}

@Composable
private fun SponsorSupportSheet(
    show: Boolean,
    uiStyle: UiStyle,
    onDismiss: () -> Unit,
    onShowFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val channelTabs = listOf(stringResource(R.string.wechat_pay), stringResource(R.string.alipay))
    var selectedChannel by remember { mutableIntStateOf(0) }
    var isSaving by remember { mutableStateOf(false) }
    var savedStatusText by remember { mutableStateOf<String?>(null) }

    val isWeChat = selectedChannel == 0
    val qrResId = if (isWeChat) R.drawable.qr_sponsor_wechat else R.drawable.qr_sponsor_alipay
    val channelLabel = if (isWeChat) stringResource(R.string.wechat_pay_qr_code) else stringResource(R.string.alipay_qr_code)
    val openAppLabel = if (isWeChat) stringResource(R.string.open_wechat) else stringResource(R.string.open_alipay)

    val handleSaveQr: () -> Unit = {
        if (!isSaving) {
            isSaving = true
            val targetWeChat = isWeChat
            val targetRes = qrResId
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    saveSponsorQrToGallery(
                        context = context,
                        drawableResId = targetRes,
                        isWeChat = targetWeChat
                    )
                }
                isSaving = false
                val msg = when {
                    ok && targetWeChat -> HyperGoApp.str(R.string.wechat_pay_qr_code_saved)
                    ok -> HyperGoApp.str(R.string.alipay_qr_code_saved_your_gallery)
                    else -> HyperGoApp.str(R.string.couldnt_save_qr_code_try_again)
                }
                savedStatusText = if (ok) msg else null
                onShowFeedback(msg)
            }
        }
    }

    val handleOpenApp: () -> Unit = {
        val opened = launchSponsorPaymentApp(context, isWeChat = isWeChat)
        if (!opened) {
            onShowFeedback(
                HyperGoApp.str(if (isWeChat) R.string.wechat_isnt_installed else R.string.alipay_isnt_installed)
            )
        }
    }

    when (uiStyle) {
        UiStyle.MIUIX -> {
            OverlayBottomSheet(
                show = show,
                title = stringResource(R.string.support_hypergo),
                endAction = {
                    MiuixIconButton(
                        onClick = onDismiss,
                        backgroundColor = MiuixTheme.colorScheme.secondaryContainer,
                        cornerRadius = 16.dp,
                        minHeight = 32.dp,
                        minWidth = 32.dp
                    ) {
                        MiuixIcon(
                            imageVector = MiuixIcons.Close,
                            contentDescription = stringResource(R.string.close),
                            tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                },
                backgroundColor = MiuixTheme.colorScheme.surface,
                onDismissRequest = {
                    savedStatusText = null
                    onDismiss()
                },
                insideMargin = DpSize(12.dp, 0.dp),
                defaultWindowInsetsPadding = true
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    TabRowWithContour(
                        tabs = channelTabs,
                        selectedTabIndex = selectedChannel,
                        onTabSelected = { idx ->
                            selectedChannel = idx
                            savedStatusText = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        maxWidth = 360.dp,
                        colors = TabRowDefaults.tabRowColors(
                            backgroundColor = MiuixTheme.colorScheme.secondaryContainer,
                            selectedBackgroundColor = MiuixTheme.colorScheme.surfaceContainer
                        )
                    )

                    Spacer(Modifier.height(12.dp))

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = PaddingValues(16.dp),
                        colors = CardDefaults.defaultColors()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(id = qrResId),
                                    contentDescription = channelLabel,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .heightIn(max = 330.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                )
                            }
                            if (!savedStatusText.isNullOrBlank()) {
                                Spacer(Modifier.height(10.dp))
                                MiuixText(
                                    text = savedStatusText.orEmpty(),
                                    fontSize = MiuixTheme.textStyles.body2.fontSize,
                                    color = MiuixTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TextButton(
                            text = stringResource(R.string.save_qr_code_gallery),
                            enabled = !isSaving,
                            onClick = handleSaveQr,
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                            modifier = Modifier.weight(1.25f)
                        )
                        TextButton(
                            text = openAppLabel,
                            onClick = handleOpenApp,
                            colors = ButtonDefaults.textButtonColors(),
                            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        UiStyle.NATIVE -> {
            if (!show) return
            AlertDialog(
                onDismissRequest = {
                    savedStatusText = null
                    onDismiss()
                },
                title = { M3Text(text = stringResource(R.string.support_hypergo)) },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                        ) {
                            channelTabs.forEachIndexed { idx, label ->
                                FilterChip(
                                    selected = selectedChannel == idx,
                                    onClick = {
                                        selectedChannel = idx
                                        savedStatusText = null
                                    },
                                    label = { M3Text(text = label) }
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(id = qrResId),
                                    contentDescription = channelLabel,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .heightIn(max = 300.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            M3Button(
                                onClick = handleSaveQr,
                                enabled = !isSaving,
                                modifier = Modifier.weight(1.25f),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                            ) {
                                M3Text(text = stringResource(R.string.save_qr_code_gallery))
                            }
                            M3FilledTonalButton(
                                onClick = handleOpenApp,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                            ) {
                                M3Text(text = openAppLabel)
                            }
                        }
                    }
                },
                confirmButton = {
                    M3TextButton(
                        onClick = {
                            savedStatusText = null
                            onDismiss()
                        }
                    ) {
                        M3Text(text = stringResource(R.string.close))
                    }
                }
            )
        }
    }
}

private fun saveSponsorQrToGallery(
    context: Context,
    @DrawableRes drawableResId: Int,
    isWeChat: Boolean
): Boolean {
    val ext = if (isWeChat) "png" else "jpg"
    val mimeType = if (isWeChat) "image/png" else "image/jpeg"
    val prefix = if (isWeChat) "HyperGO_WeChat" else "HyperGO_Alipay"
    val fileName = "${prefix}_${System.currentTimeMillis()}.$ext"

    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
        put(MediaStore.Images.Media.MIME_TYPE, mimeType)
        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/HyperGO")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }

    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
    return try {
        val written = resolver.openOutputStream(uri)?.use { out ->
            val copiedRaw = runCatching {
                context.resources.openRawResource(drawableResId).use { input ->
                    input.copyTo(out)
                }
                true
            }.getOrDefault(false)

            if (copiedRaw) {
                true
            } else {
                val bmp = BitmapFactory.decodeResource(context.resources, drawableResId)
                if (bmp != null) {
                    val format = if (isWeChat) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                    val ok = bmp.compress(format, 100, out)
                    bmp.recycle()
                    ok
                } else {
                    false
                }
            }
        } ?: false

        if (!written) {
            runCatching { resolver.delete(uri, null, null) }
            return false
        }

        val publishValues = ContentValues().apply {
            put(MediaStore.Images.Media.IS_PENDING, 0)
        }
        resolver.update(uri, publishValues, null, null)
        true
    } catch (_: Throwable) {
        runCatching { resolver.delete(uri, null, null) }
        false
    }
}

private fun launchSponsorPaymentApp(
    context: Context,
    isWeChat: Boolean
): Boolean {
    val pkg = if (isWeChat) "com.tencent.mm" else "com.eg.android.AlipayGphone"
    val pmLaunchIntent = runCatching {
        context.packageManager.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }.getOrNull()

    if (pmLaunchIntent != null) {
        val started = runCatching {
            context.startActivity(pmLaunchIntent)
            true
        }.getOrDefault(false)
        if (started) return true
    }

    // Fallback intents for Android 11+ package visibility without requiring QUERY_ALL_PACKAGES
    val fallbackIntents = if (isWeChat) {
        listOf(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setClassName("com.tencent.mm", "com.tencent.mm.ui.LauncherUI")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            Intent(Intent.ACTION_VIEW, Uri.parse("weixin://"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } else {
        listOf(
            Intent(Intent.ACTION_VIEW, Uri.parse("alipays://platformapi/startapp?saId=10000007"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setClassName("com.eg.android.AlipayGphone", "com.eg.android.AlipayGphone.AlipayLogin")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            Intent(Intent.ACTION_VIEW, Uri.parse("alipays://"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    for (intent in fallbackIntents) {
        val started = runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (started) return true
    }
    return false
}
