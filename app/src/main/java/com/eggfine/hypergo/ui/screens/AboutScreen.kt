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
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button as M3Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton as M3FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text as M3Text
import androidx.compose.material3.TextButton as M3TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.BuildConfig
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.OsVersion
import com.eggfine.hypergo.data.Project
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.data.readSystemProp
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.UpdateSearch
import com.eggfine.hypergo.ui.ModuleStatus
import com.eggfine.hypergo.ui.designsystem.HyperGoNotice
import com.eggfine.hypergo.ui.designsystem.HighlightedRow
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDialogButton
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoInfoRow
import com.eggfine.hypergo.ui.designsystem.HyperGoMiuixIcons
import com.eggfine.hypergo.ui.designsystem.LocalAppearance
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoFeedback
import com.eggfine.hypergo.ui.designsystem.LocalIsDarkTheme
import com.eggfine.hypergo.ui.designsystem.LocalIsOnLight
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import com.eggfine.hypergo.ui.designsystem.sidePadding
import com.eggfine.hypergo.ui.festive.LocalFestivity
import com.eggfine.hypergo.ui.festive.whirlsSnow
import com.eggfine.hypergo.ui.light.Light
import com.eggfine.hypergo.ui.light.LightLook
import com.eggfine.hypergo.ui.light.LightPlace
import com.eggfine.hypergo.ui.light.LightScene
import com.eggfine.hypergo.ui.light.MAX_GRAPHIC_WIDTH
import com.eggfine.hypergo.ui.light.VersionLight
import com.eggfine.hypergo.ui.screens.engineering.ReportSheet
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
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.theme.MiuixTheme

private data class DeviceAboutInfo(
    val displayName: String,
    val marketModel: String,
    val androidVersion: String,
    val os: OsVersion,
    val hardwareCode: String
)

private fun loadDeviceAboutInfo(): DeviceAboutInfo {
    val marketName = readSystemProp("ro.product.marketname")
        .ifBlank { readSystemProp("ro.product.odm.marketname") }
        .ifBlank { Build.MODEL }
    val customName = readSystemProp("persist.sys.device_name")
        .ifBlank { marketName }
    val androidVersion = readSystemProp("ro.build.version.release")
        .ifBlank { Build.VERSION.RELEASE }
    val hwCode = listOf(Build.MODEL, Build.DEVICE)
        .filter { it.isNotBlank() }
        .distinct()
        .joinToString(" / ")

    return DeviceAboutInfo(
        displayName = customName,
        marketModel = marketName,
        androidVersion = androidVersion,
        os = OsVersion.read(),
        hardwareCode = hwCode
    )
}

private const val QQ_GROUP = "979604922"
private const val BINANCE_ID = "541486885"
private const val BINANCE_PACKAGE = "com.binance.dev"
private const val BINANCE_TAB = 2

/**
 * The app, its version and the phone it runs on. Tapping the version number opens the version menu,
 * which takes the place of everything below the logo.
 */
@Composable
internal fun AboutScreen(
    state: HyperGoUiState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    scrollState: ScrollState,
    version: VersionLight,
    onRefreshFramework: () -> Unit,
    onRefreshStars: () -> Unit,
    onSearchForUpdate: () -> Unit,
    updateActions: UpdateActions,
    onOpenSubPage: (HyperGoSubPage) -> Unit,
    onOpenSubPageAt: (HyperGoSubPage, HighlightedRow) -> Unit,
    onShareReport: (withModules: Boolean) -> Unit,
    onSaveReport: (target: Uri, withModules: Boolean) -> Unit
) {
    var showSponsorSheet by remember { mutableStateOf(false) }
    // Choosing where to save the file can take the page off the screen.
    var showReportSheet by rememberSaveable { mutableStateOf(false) }
    val uiStyle = LocalUiStyle.current

    LaunchedEffect(Unit) { onRefreshStars() }
    LaunchedEffect(version.isOpen) {
        if (version.isOpen) scrollState.animateScrollTo(0)
    }
    // The bar of the version menu is lower than the title of this page, but the card stays in place.
    var aboutTop by remember { mutableStateOf(contentPadding.calculateTopPadding()) }
    if (!version.isOpen) aboutTop = contentPadding.calculateTopPadding()

    // The light and the title on it stay in the middle of the screen. Only what is read and tapped moves aside.
    val sides = sidePadding()
    val cards = @Composable {
        Column(Modifier.fillMaxWidth().padding(sides), horizontalAlignment = Alignment.CenterHorizontally) {
            AboutCards(
                state, onRefreshFramework, onSearchForUpdate, updateActions, onOpenSubPage,
                onReport = { showReportSheet = true }, onSupport = { showSponsorSheet = true }
            )
        }
    }
    val menu = @Composable {
        Column(Modifier.fillMaxWidth().padding(sides), horizontalAlignment = Alignment.CenterHorizontally) {
            VersionStepper(version)
            HiddenTools(state, onOpenSubPage, onOpenSubPageAt)
        }
    }

    BoxWithConstraints(modifier) {
        // The light measures everything from the width of the screen, so the text does as well.
        val unit = min(maxWidth, MAX_GRAPHIC_WIDTH)
        Column(
            modifier = Modifier
                .verticalScroll(scrollState)
                .fillMaxWidth()
                .padding(bottom = contentPadding.calculateBottomPadding() + 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when {
                uiStyle == UiStyle.NATIVE -> {
                    Spacer(Modifier.height(contentPadding.calculateTopPadding()))
                    AboutOrVersion(
                        isVersion = version.isOpen,
                        about = {
                            MaterialLogo(version)
                            cards()
                        },
                        menu = {
                            MaterialVersionDigits(version, Modifier.padding(top = 28.dp, bottom = 20.dp))
                            menu()
                        }
                    )
                }

                LocalIsOnLight.current -> AboutOrVersion(
                    isVersion = version.isOpen,
                    about = {
                        Spacer(
                            Modifier
                                .fillMaxWidth()
                                .height(unit * 0.667f)
                                .whirlsSnow()
                        )
                        AboutTitle(version, 40.sp)
                        Spacer(Modifier.height(14.dp))
                        cards()
                    },
                    menu = {
                        Spacer(
                            Modifier
                                .fillMaxWidth()
                                .height(unit * 0.86f)
                                .turnsVersions(version)
                        )
                        menu()
                    }
                )

                else -> {
                    Spacer(Modifier.height(aboutTop + 6.dp))
                    val direction = LocalLayoutDirection.current
                    val taken = sides.calculateStartPadding(direction) + sides.calculateEndPadding(direction)
                    val cardUnit = min(this@BoxWithConstraints.maxWidth - taken - 24.dp, MAX_GRAPHIC_WIDTH)
                    Card(
                        Modifier
                            .fillMaxWidth()
                            .padding(sides)
                            .padding(horizontal = 12.dp)
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(cardUnit * 0.575f)
                        ) {
                            val isDark = LocalIsDarkTheme.current
                            val effect = LocalAppearance.current.effect
                            val custom = LocalAppearance.current.custom
                            val festivity = LocalFestivity.current
                            val isRaised = festivity?.isRaised == true && version.taps == 0 && !version.isOpen
                            val look = remember(effect, custom, isDark, festivity?.festival, isRaised) {
                                LightLook.of(
                                    effect, LightPlace.CARD, LightScene.LOGO, ModuleStatus.ACTIVE, isDark, custom,
                                    festivity, isRaised
                                )
                            }
                            SideEffect { version.showOn(LightPlace.CARD) }
                            Light(look, Modifier.matchParentSize(), version = version, festivity = festivity)
                            AboutOrVersion(
                                isVersion = version.isOpen,
                                about = {
                                    Spacer(
                                        Modifier
                                            .fillMaxWidth()
                                            .height(cardUnit * 0.342f)
                                            .whirlsSnow()
                                    )
                                    AboutTitle(version, 29.sp)
                                },
                                menu = { Spacer(Modifier.fillMaxSize().turnsVersions(version)) }
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    AboutOrVersion(isVersion = version.isOpen, about = { cards() }, menu = { menu() })
                }
            }
        }
    }

    SponsorSupportSheet(show = showSponsorSheet, onDismiss = { showSponsorSheet = false })
    ReportSheet(
        show = showReportSheet,
        state = state,
        onDismiss = { showReportSheet = false },
        onShareReport = onShareReport,
        onSaveReport = onSaveReport,
        offersForm = true
    )
}

@Composable
private fun AboutTitle(version: VersionLight, size: TextUnit) {
    val color = MiuixTheme.colorScheme.onSurface
    BasicText(
        text = stringResource(R.string.app_name),
        style = LightTitleStyle(ModuleStatus.ACTIVE).copy(fontSize = size, lineHeight = size * 1.26f),
        modifier = Modifier.semantics { heading() }
    )
    MiuixText(
        text = versionText,
        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
        color = color.copy(alpha = if (LocalIsDarkTheme.current) 0.8f else 0.7f),
        modifier = Modifier.opensVersions(version)
    )
}

/** The shape that stands for a working module, and the name below it. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MaterialLogo(version: VersionLight) {
    val colors = MaterialTheme.colorScheme
    val scale by animateFloatAsState(
        targetValue = 1f + 0.03f * version.taps,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "taps"
    )
    Spacer(Modifier.height(36.dp))
    StatusShape(
        status = ModuleStatus.ACTIVE,
        about = true,
        shape = MaterialShapes.Cookie12Sided.toShape(),
        color = colors.primary,
        markColor = colors.onPrimary,
        modifier = Modifier
            .size(148.dp)
            .whirlsSnow()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    )
    Spacer(Modifier.height(14.dp))
    M3Text(
        text = stringResource(R.string.app_name),
        fontSize = 36.sp,
        lineHeight = 44.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.semantics { heading() }
    )
    M3Text(
        text = versionText,
        style = MaterialTheme.typography.bodyMedium,
        color = colors.onSurfaceVariant,
        modifier = Modifier.opensVersions(version)
    )
    Spacer(Modifier.height(8.dp))
}

/** "Canary 1.3.0 (5)" */
private val versionText: String
    @Composable get() = stringResource(
        R.string.text_with_detail,
        BuildConfig.VERSION_NAME,
        if (BuildConfig.DEBUG) "${BuildConfig.VERSION_CODE}, debug" else BuildConfig.VERSION_CODE.toString()
    )

@Composable
private fun AboutCards(
    state: HyperGoUiState,
    onRefreshFramework: () -> Unit,
    onSearchForUpdate: () -> Unit,
    updateActions: UpdateActions,
    onOpenSubPage: (HyperGoSubPage) -> Unit,
    onReport: () -> Unit,
    onSupport: () -> Unit
) {
    val context = LocalContext.current
    val showMessage = rememberMessage()
    val device = remember { loadDeviceAboutInfo() }
    val framework = state.framework

    if (!device.os.isHyperOs4) {
        HyperGoNotice(
            title = stringResource(R.string.unsupported_system_version),
            summary = stringResource(R.string.unsupported_system_version_summary, device.os.name)
        )
        Spacer(Modifier.height(12.dp))
    }

    HyperGoCard {
        listOf(
            R.string.device_name to device.displayName,
            R.string.device_model to device.marketModel,
            R.string.android_version to device.androidVersion,
            R.string.os_version to device.os.name,
            R.string.hardware_codename to device.hardwareCode
        ).filter { it.second.isNotBlank() }.forEachIndexed { index, (title, value) ->
            if (index > 0) HyperGoDivider()
            HyperGoInfoRow(title = stringResource(title), value = value)
        }
    }
    Spacer(Modifier.height(6.dp))
    state.newestVersion?.let {
        UpdateCard(it, state.updateDownload, updateActions)
        // Unlike the other cards, this one has no room of its own below it in the Material theme.
        Spacer(Modifier.height(if (LocalUiStyle.current == UiStyle.NATIVE) 14.dp else 6.dp))
    }
    val open = rememberPageOpener()
    HyperGoCard {
        HyperGoActionItem(
            title = stringResource(R.string.update_search),
            summary = if (state.updateSearch == UpdateSearch.FAILED) stringResource(R.string.update_search_failed) else null,
            trailingText = when {
                state.updateSearch == UpdateSearch.RUNNING -> stringResource(R.string.update_searching)
                state.newestVersion != null -> stringResource(R.string.update_found)
                state.updateSearch == UpdateSearch.DONE -> stringResource(R.string.update_up_to_date)
                else -> null
            },
            onClick = onSearchForUpdate
        )
        HyperGoDivider()
        HyperGoActionItem(
            title = stringResource(R.string.page_announcements),
            summary = stringResource(R.string.announcements_about_summary),
            trailingText = state.unseenAnnouncements.takeIf { it > 0 }?.let { stringResource(R.string.announcements_unread, it) },
            onClick = { onOpenSubPage(HyperGoSubPage.ANNOUNCEMENTS) }
        )
        HyperGoDivider()
        HyperGoActionItem(
            title = stringResource(R.string.github_repository),
            summary = stringResource(R.string.github_repository_summary),
            onClick = { open(Uri.parse(Project.PAGE)) }
        )
        HyperGoDivider()
        HyperGoActionItem(
            title = stringResource(R.string.report_problem),
            summary = stringResource(R.string.report_problem_summary),
            onClick = onReport
        )
        HyperGoDivider()
        HyperGoActionItem(
            title = stringResource(R.string.suggest_feature),
            summary = stringResource(R.string.suggest_feature_summary),
            onClick = { open(Project.suggestionForm()) }
        )
        HyperGoDivider()
        HyperGoActionItem(
            title = stringResource(R.string.qq_group),
            summary = stringResource(R.string.qq_group_summary),
            trailingText = QQ_GROUP,
            onClick = {
                if (!openQqGroup(context)) {
                    context.copyText(QQ_GROUP)
                    showMessage(HyperGoApp.str(R.string.qq_group_number_copied, QQ_GROUP))
                }
            }
        )
    }
    Spacer(Modifier.height(6.dp))
    HyperGoCard {
        HyperGoActionItem(
            title = stringResource(R.string.support_star_title),
            summary = stringResource(R.string.support_star_summary),
            trailingText = state.stars?.let { "★ $it" },
            onClick = { open(Uri.parse(Project.PAGE)) }
        )
        HyperGoDivider()
        HyperGoActionItem(
            title = stringResource(R.string.support_hypergo),
            summary = stringResource(R.string.wechat_alipay),
            onClick = onSupport
        )
    }
    Spacer(Modifier.height(6.dp))
    HyperGoCard {
        HyperGoActionItem(
            title = stringResource(R.string.framework_status),
            summary = stringResource(
                if (framework.isBound) R.string.tap_refresh_framework_connection else R.string.module_isnt_active_tap_refresh
            ),
            trailingText = if (framework.isBound) {
                "${framework.frameworkName.ifBlank { "LSPosed" }} API ${framework.apiVersion}"
            } else {
                stringResource(R.string.not_active)
            },
            onClick = onRefreshFramework
        )
        HyperGoDivider()
        HyperGoInfoRow(title = stringResource(R.string.module_package), value = BuildConfig.APPLICATION_ID)
    }
}

/** Shows a short message the way the style of the app does it. */
@Composable
private fun rememberMessage(): (String) -> Unit {
    val context = LocalContext.current
    val feedback = LocalHyperGoFeedback.current
    return if (LocalUiStyle.current == UiStyle.MIUIX) feedback else ({ Toast.makeText(context, it, Toast.LENGTH_SHORT).show() })
}

/** Opens a page on the web, or copies its address when no app can. */
@Composable
internal fun rememberPageOpener(): (Uri) -> Unit {
    val context = LocalContext.current
    val showMessage = rememberMessage()
    return { page ->
        if (!openPage(context, page)) {
            context.copyText(page.toString())
            showMessage(HyperGoApp.str(R.string.no_browser))
        }
    }
}

private fun Context.copyText(text: String) {
    getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("HyperGO", text))
}

private fun openPage(context: Context, page: Uri): Boolean = runCatching {
    context.startActivity(Intent(Intent.ACTION_VIEW, page).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}.isSuccess

private fun openQqGroup(context: Context): Boolean = runCatching {
    context.startActivity(
        Intent(
            Intent.ACTION_VIEW,
            Uri.parse(
                "mqqapi://card/show_pslcard?src_type=internal&version=1&uin=$QQ_GROUP&card_type=group&source=qrcode"
            )
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}.isSuccess

@Composable
internal fun SponsorSupportSheet(show: Boolean, onDismiss: () -> Unit) {
    val uiStyle = LocalUiStyle.current
    val onShowFeedback = rememberMessage()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val channelTabs = listOf(stringResource(R.string.wechat_pay), stringResource(R.string.alipay), "USDT")
    var selectedChannel by remember { mutableIntStateOf(0) }
    var isSaving by remember { mutableStateOf(false) }
    var savedStatusText by remember { mutableStateOf<String?>(null) }

    val isBinance = selectedChannel == BINANCE_TAB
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
                            imageVector = HyperGoMiuixIcons.Close,
                            contentDescription = stringResource(R.string.close),
                            tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                            modifier = Modifier.size(20.dp)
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
                            if (isBinance) BinanceId() else Box(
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

                    if (isBinance) BinanceButtons(onShowFeedback) else Row(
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
                            if (isBinance) BinanceId(Modifier.padding(16.dp)) else Box(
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

                        if (isBinance) BinanceButtons(onShowFeedback) else Row(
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

@Composable
private fun BinanceId(modifier: Modifier = Modifier) {
    val colors = LocalHyperGoColors.current
    Column(
        modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        M3Text(stringResource(R.string.binance_id), color = colors.secondaryText, fontSize = 14.sp)
        SelectionContainer {
            M3Text(BINANCE_ID, color = colors.primaryText, fontSize = 34.sp, lineHeight = 46.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(8.dp))
        M3Text(
            stringResource(R.string.binance_steps),
            color = colors.secondaryText, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun BinanceButtons(onShowFeedback: (String) -> Unit) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        HyperGoDialogButton(
            text = stringResource(R.string.copy_binance_id),
            onClick = {
                context.copyText(BINANCE_ID)
                onShowFeedback(HyperGoApp.str(R.string.binance_id_copied))
            },
            isPrimary = true,
            modifier = Modifier.weight(1f)
        )
        HyperGoDialogButton(
            text = stringResource(R.string.open_binance),
            onClick = {
                val app = context.packageManager.getLaunchIntentForPackage(BINANCE_PACKAGE)
                if (app == null) onShowFeedback(HyperGoApp.str(R.string.binance_isnt_installed)) else context.startActivity(app)
            },
            modifier = Modifier.weight(1f)
        )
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
