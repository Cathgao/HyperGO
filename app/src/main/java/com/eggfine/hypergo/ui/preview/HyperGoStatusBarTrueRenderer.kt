package com.eggfine.hypergo.ui.preview

import androidx.compose.ui.unit.Dp
import com.eggfine.hypergo.data.RemoteFiles
import com.eggfine.hypergo.hook.core.NetSpeedText
import com.eggfine.hypergo.hook.core.typefaceOf
import com.eggfine.hypergo.ui.designsystem.WhileVisible
import com.eggfine.hypergo.data.TempSourceAvailability
import com.eggfine.hypergo.hook.core.BatteryDetailPlace
import com.eggfine.hypergo.hook.core.BatteryTempSource
import com.eggfine.hypergo.hook.core.FusedIconStyle
import com.eggfine.hypergo.hook.core.FusedIconState
import com.eggfine.hypergo.hook.core.FusedIconPainter
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import com.eggfine.hypergo.hook.core.RowItem
import com.eggfine.hypergo.hook.core.RowZone
import com.eggfine.hypergo.hook.core.clockText
import com.eggfine.hypergo.hook.core.statusBarTime
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Resources
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF as AndroidRectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.BatteryManager
import android.provider.Settings
import android.text.format.DateFormat
import android.view.WindowManager
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Headset
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Card as M3Card
import androidx.compose.material3.CardDefaults as M3CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.AppLanguage
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.hook.core.BatteryVisualStyle
import com.eggfine.hypergo.hook.core.MobileTypeFontStyle
import com.eggfine.hypergo.hook.core.NetworkSpeedStyle
import com.eggfine.hypergo.hook.core.PrefKeys
import com.eggfine.hypergo.hook.core.SignalIconStyle
import com.eggfine.hypergo.hook.core.StatusBarCatalog
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.WifiIconStyle
import com.eggfine.hypergo.hook.rules.systemui.statusbar.NotificationLines
import com.eggfine.hypergo.hook.rules.systemui.statusbar.SignalAndWifiDrawableRenderer
import com.eggfine.hypergo.hook.rules.systemui.statusbar.StatusIconRules
import com.eggfine.hypergo.hook.rules.systemui.statusbar.SystemHiddenIcons
import com.eggfine.hypergo.hook.rules.systemui.statusbar.SystemIconExtras
import com.eggfine.hypergo.ui.designsystem.HyperGoSquircleShape
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
import com.eggfine.hypergo.ui.designsystem.LocalIsDarkTheme
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import com.eggfine.hypergo.ui.designsystem.StatusBarLayoutDirection
import com.eggfine.hypergo.ui.designsystem.TabularNumStyle
import com.eggfine.hypergo.ui.designsystem.keepValueOrder
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File
import java.net.NetworkInterface
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// ============================================================================
// 1. SystemUI Resource & Variable Font Mirror Bridge (UI Process)
// ============================================================================

private object PreviewAssetCache {
    private val typefaceCache = ConcurrentHashMap<String, Typeface>()

    @Volatile
    private var cachedSysUiRes: Resources? = null

    @Volatile
    private var sysUiResChecked: Boolean = false

    @Volatile
    private var cachedWifiDrawableState: Drawable.ConstantState? = null

    @Volatile
    private var wifiChecked: Boolean = false

    private val slotDrawableStates = ConcurrentHashMap<String, Drawable.ConstantState>()
    private val slotDrawableChecked = ConcurrentHashMap<String, Boolean>()

    private val miSansPaths = listOf(
        "/system/fonts/MiSansVF.ttf",
        "/product/fonts/MiSansVF.ttf",
        "/system/fonts/MiSansLatinVF.ttf",
        "/system/fonts/MiSans-VF.ttf",
        "/system/fonts/RobotoFlex-Regular.ttf"
    )
    private val miSansCondensedPaths = listOf(
        "/product/fonts/MiSansCondensed2T.ttf",
        "/system/fonts/MiSansCondensed2T.ttf"
    )
    private val robotoFlexPaths = listOf(
        "/system/fonts/RobotoFlex-Regular.ttf",
        "/product/fonts/RobotoFlex-Regular.ttf"
    )
    private val miSansRoundedPaths = listOf(
        "/product/fonts/MiSansRoundedF.ttf",
        "/system/fonts/MiSansRoundedF.ttf"
    )

    private fun firstReadable(paths: List<String>): File? =
        paths.asSequence().map(::File).firstOrNull { it.exists() && it.canRead() }

    fun getSystemUiResources(context: Context): Resources? {
        if (sysUiResChecked) return cachedSysUiRes
        val loaded = runCatching {
            context.packageManager.getResourcesForApplication("com.android.systemui")
        }.getOrNull()
        cachedSysUiRes = loaded
        sysUiResChecked = true
        return loaded
    }

    fun getNativeStatusBarHeightPx(context: Context): Int {
        val sysRes = getSystemUiResources(context)
        if (sysRes != null) {
            val id = sysRes.getIdentifier("status_bar_height", "dimen", "com.android.systemui")
            if (id != 0) {
                val px = runCatching { sysRes.getDimensionPixelSize(id) }.getOrDefault(0)
                if (px > 0) return px
            }
        }
        val fwId = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        if (fwId != 0) {
            val px = runCatching { context.resources.getDimensionPixelSize(fwId) }.getOrDefault(0)
            if (px > 0) return px
        }
        return (38f * context.resources.displayMetrics.density).roundToInt()
    }

    fun systemIconOrder(context: Context): List<String> = getSystemUiResources(context)?.let { res ->
        runCatching { res.getStringArray(res.getIdentifier("config_statusBarIcons", "array", "com.android.systemui")).toList() }.getOrNull()
    } ?: StatusIconRules.SYSTEM_ORDER

    fun loadNativeWifiDrawable(context: Context): Drawable? {
        val sysRes = getSystemUiResources(context) ?: return null
        if (!wifiChecked) {
            val candidates = listOf(
                "stat_sys_wifi_signal_4",
                "ic_wifi_signal_4",
                "stat_sys_wifi_signal_4_fully",
                "stat_sys_wifi_6_signal_4"
            )
            for (name in candidates) {
                val id = sysRes.getIdentifier(name, "drawable", "com.android.systemui")
                if (id != 0) {
                    val dr = runCatching { sysRes.getDrawable(id, null) }.getOrNull()
                    if (dr?.constantState != null) {
                        cachedWifiDrawableState = dr.constantState
                        break
                    }
                }
            }
            wifiChecked = true
        }
        return cachedWifiDrawableState?.newDrawable(sysRes)?.mutate()
    }

    fun loadNativeSlotDrawable(context: Context, slot: String): Drawable? {
        val sysRes = getSystemUiResources(context) ?: return null
        if (slotDrawableChecked[slot] != true) {
            val names = when (slot) {
                "alarm_clock" -> listOf("stat_sys_alarm", "stat_sys_alarm_dim")
                "zen" -> listOf("stat_sys_dnd", "stat_sys_zen_important")
                "volume" -> listOf("stat_sys_ringer_silent", "stat_sys_ringer_vibrate")
                "location" -> listOf("stat_sys_location", "ic_location")
                "bluetooth", "bluetooth_handsfree_battery" -> listOf("stat_sys_data_bluetooth_connected", "stat_sys_data_bluetooth")
                "headset", "wireless_headset" -> listOf("stat_sys_headset", "stat_sys_headset_mic")
                "nfc" -> listOf("stat_sys_nfc")
                "vpn" -> listOf("stat_sys_vpn_ic")
                "hotspot" -> listOf("stat_sys_hotspot")
                "airplane" -> listOf("stat_sys_airplane_mode")
                else -> emptyList()
            }
            for (name in names) {
                val id = sysRes.getIdentifier(name, "drawable", "com.android.systemui")
                if (id != 0) {
                    val dr = runCatching { sysRes.getDrawable(id, null) }.getOrNull()
                    if (dr?.constantState != null) {
                        slotDrawableStates[slot] = dr.constantState!!
                        break
                    }
                }
            }
            slotDrawableChecked[slot] = true
        }
        return slotDrawableStates[slot]?.newDrawable(sysRes)?.mutate()
    }

    fun resolveGlobalTypeface(
        config: StatusBarConfig?,
        targetWeight: Int,
        fallbackWeight: Int,
        remoteVer: Int
    ): Typeface {
        val effWeight = when {
            config != null && config.fontEnabled && targetWeight >= 100 -> targetWeight.coerceIn(100, 900)
            config != null && config.fontEnabled && config.fontMode != 0 -> fallbackWeight.coerceIn(100, 900)
            else -> fallbackWeight.coerceIn(100, 900)
        }
        val mode = if (config?.fontEnabled == true) config.fontMode else 1
        val key = "glob:$mode:$effWeight:$remoteVer"
        typefaceCache[key]?.let { return it }

        val built = when (mode) {
            2 -> typefaceOf(
                RemoteFiles.file(PrefKeys.REMOTE_FILE_CUSTOM_FONT),
                effWeight,
                "'wght' $effWeight"
            ) ?: typefaceOf(firstReadable(miSansPaths), effWeight, "'wght' $effWeight")
            1 -> typefaceOf(firstReadable(miSansPaths), effWeight, "'wght' $effWeight")
            else -> typefaceOf(firstReadable(miSansPaths), effWeight, "'wght' $effWeight")
                ?: runCatching { Typeface.create(Typeface.DEFAULT, effWeight, false) }.getOrNull()
        } ?: runCatching { Typeface.create(Typeface.DEFAULT, effWeight, false) }.getOrDefault(Typeface.DEFAULT)

        typefaceCache[key] = built
        return built
    }

    fun resolveMobileTypeStyle(
        config: StatusBarConfig?,
        remoteVer: Int
    ): Pair<Typeface, Float> {
        val cfg = config ?: StatusBarConfig()
        val style = MobileTypeFontStyle.fromCode(cfg.mobileTypeFontMode)
        val explicitWeight = when {
            cfg.mobileTypeFontWeight >= 100 -> cfg.mobileTypeFontWeight.coerceIn(100, 900)
            cfg.fontEnabled && cfg.fontWeightMobileType >= 100 -> cfg.fontWeightMobileType.coerceIn(100, 900)
            else -> 0
        }
        val effWeight = if (explicitWeight >= 100) explicitWeight else 650
        val widthScale = cfg.mobileTypeWidthScale.coerceIn(0.65f, 1.30f)
        val wdthVal = (widthScale * 100f).roundToInt().coerceIn(50, 150)

        val key = "mtype:${style.code}:$effWeight:$wdthVal:${cfg.fontEnabled}:${cfg.fontMode}:$remoteVer"
        val tf = typefaceCache.getOrPut(key) {
            when (style) {
                MobileTypeFontStyle.DEFAULT -> {
                    if (cfg.fontEnabled) {
                        resolveGlobalTypeface(cfg, effWeight, 650, remoteVer)
                    } else {
                        typefaceOf(firstReadable(miSansPaths), effWeight, "'wght' $effWeight")
                            ?: Typeface.create(Typeface.DEFAULT, effWeight, false)
                    }
                }
                MobileTypeFontStyle.MI_SANS -> {
                    typefaceOf(firstReadable(miSansPaths), effWeight, "'wght' $effWeight")
                        ?: Typeface.create(Typeface.DEFAULT, effWeight, false)
                }
                MobileTypeFontStyle.MI_SANS_CONDENSED -> {
                    val condFile = firstReadable(miSansCondensedPaths)
                    if (condFile != null) {
                        typefaceOf(condFile, effWeight, "'wght' $effWeight, 'wdth' ${wdthVal.coerceIn(50, 140)}")
                            ?: typefaceOf(condFile, effWeight, "'wght' $effWeight")
                            ?: Typeface.create(Typeface.DEFAULT, effWeight, false)
                    } else {
                        typefaceOf(firstReadable(miSansPaths), effWeight, "'wght' $effWeight")
                            ?: Typeface.create(Typeface.DEFAULT, effWeight, false)
                    }
                }
                MobileTypeFontStyle.ROBOTO_FLEX -> {
                    typefaceOf(firstReadable(robotoFlexPaths), effWeight, "'wght' $effWeight, 'wdth' $wdthVal")
                        ?: Typeface.create(Typeface.SANS_SERIF, effWeight, false)
                }
                MobileTypeFontStyle.MI_SANS_ROUNDED -> {
                    val rnd = firstReadable(miSansRoundedPaths)
                    typefaceOf(rnd, effWeight, "'wght' $effWeight, 'wdth' $wdthVal")
                        ?: typefaceOf(rnd, effWeight, "'wght' $effWeight")
                        ?: typefaceOf(firstReadable(miSansPaths), effWeight, "'wght' $effWeight")
                        ?: Typeface.create(Typeface.DEFAULT, effWeight, false)
                }
                MobileTypeFontStyle.CUSTOM_FILE -> {
                    typefaceOf(
                        RemoteFiles.file(PrefKeys.REMOTE_FILE_MOBILE_TYPE_FONT),
                        effWeight,
                        if (explicitWeight >= 100) "'wght' $explicitWeight" else null
                    ) ?: typefaceOf(firstReadable(miSansPaths), effWeight, "'wght' $effWeight")
                        ?: Typeface.create(Typeface.DEFAULT, effWeight, false)
                }
            }
        }

        val scaleX = when (style) {
            MobileTypeFontStyle.DEFAULT -> if (abs(widthScale - 1.0f) >= 0.01f) widthScale else 0.94f
            MobileTypeFontStyle.MI_SANS, MobileTypeFontStyle.CUSTOM_FILE -> widthScale
            MobileTypeFontStyle.MI_SANS_CONDENSED ->
                if (firstReadable(miSansCondensedPaths) != null) 1.0f else (widthScale * 0.86f).coerceIn(0.60f, 1.25f)
            MobileTypeFontStyle.ROBOTO_FLEX, MobileTypeFontStyle.MI_SANS_ROUNDED -> 1.0f
        }
        return tf to scaleX
    }
}

// ============================================================================
// 2. TrueSignalStyleIcon (100% SignalAndWifiDrawableRenderer.StackedSignalDrawable)
// ============================================================================

@Composable
fun TrueSignalStyleIcon(
    styleCode: Int,
    color: Color,
    stacked: Boolean = true,
    config: StatusBarConfig? = null,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val remoteVer by RemoteFiles.version.collectAsState()
    val style = SignalIconStyle.fromCode(styleCode)
    val cfg = config ?: StatusBarConfig()

    val parsedCustomSvg = remember(style, stacked, remoteVer) {
        if (style != SignalIconStyle.CUSTOM_SVG) {
            null
        } else {
            val primaryName = if (stacked) {
                PrefKeys.REMOTE_FILE_SIGNAL_STACKED_SVG
            } else {
                PrefKeys.REMOTE_FILE_SIGNAL_SINGLE_SVG
            }
            val fallbackName = if (stacked) {
                PrefKeys.REMOTE_FILE_SIGNAL_SINGLE_SVG
            } else {
                PrefKeys.REMOTE_FILE_SIGNAL_STACKED_SVG
            }
            val bytes = RemoteFiles.read(primaryName)
                ?: RemoteFiles.read(fallbackName)
            SignalAndWifiDrawableRenderer.parseSvg(bytes?.toString(Charsets.UTF_8))
        }
    }

    if (style == SignalIconStyle.CUSTOM_SVG && parsedCustomSvg == null) {
        UnimportedSvgPlaceholder(color = color, modifier = modifier.size(width = 26.dp, height = 16.dp))
        return
    }

    val (typeTf, typeScaleX) = remember(
        cfg.mobileTypeFontMode,
        cfg.mobileTypeFontWeight,
        cfg.mobileTypeWidthScale,
        cfg.fontEnabled,
        cfg.fontMode,
        cfg.fontWeightMobileType,
        remoteVer
    ) {
        PreviewAssetCache.resolveMobileTypeStyle(cfg, remoteVer)
    }

    val smallLabel = remember(config, stacked) {
        if (config != null &&
            stacked &&
            config.stackedSignalShowSmallType &&
            !config.stackedSignalShowLargeType &&
            !config.mobileHideType
        ) {
            resolve5GLabel(config)
        } else {
            null
        }
    }

    val baseIconHeightPx = with(density) { 15.dp.roundToPx().coerceAtLeast(14) }
    val customTypeSizePx = if (config != null && config.mobileTypeSizeSp >= 6f) {
        with(density) { (config.mobileTypeSizeSp * 0.72f).sp.toPx() }
    } else {
        0f
    }
    val typeOffsetYPx = if (config != null) {
        with(density) { (config.mobileTypeOffsetYDp * 0.75f).dp.toPx() }
    } else {
        0f
    }

    val drawable = remember(
        baseIconHeightPx,
        style,
        stacked,
        cfg.stackedSignalScale,
        cfg.stackedSignalFgAlpha,
        cfg.stackedSignalBgAlpha,
        cfg.stackedSignalErrAlpha,
        smallLabel,
        cfg.fiveGa,
        customTypeSizePx,
        typeOffsetYPx,
        typeScaleX,
        cfg.mobileSwapTypeSignal,
        typeTf,
        parsedCustomSvg
    ) {
        SignalAndWifiDrawableRenderer.StackedSignalDrawable(
            iconHeightPx = baseIconHeightPx,
            style = style,
            isDualSim = stacked,
            sim1Level = 4,
            sim1Error = false,
            sim2Level = 3,
            sim2Error = false,
            scale = if (config != null) cfg.stackedSignalScale else 1.0f,
            fgAlpha = cfg.stackedSignalFgAlpha,
            bgAlpha = cfg.stackedSignalBgAlpha,
            errAlpha = cfg.stackedSignalErrAlpha,
            smallTypeText = smallLabel,
            fiveGa = cfg.fiveGa,
            typeSizePx = customTypeSizePx,
            typeOffsetYPx = typeOffsetYPx,
            typeScaleX = typeScaleX,
            swapTypeSignal = cfg.mobileSwapTypeSignal,
            customTypeface = typeTf,
            customSvg = parsedCustomSvg,
            tintColor = color.toArgb()
        )
    }

    val intrinsicW = with(density) { drawable.intrinsicWidth.toDp().coerceAtLeast(16.dp) }
    val intrinsicH = with(density) { drawable.intrinsicHeight.toDp().coerceAtLeast(14.dp) }

    Canvas(modifier = modifier.size(width = intrinsicW, height = intrinsicH)) {
        val iw = drawable.intrinsicWidth.coerceAtLeast(1).toFloat()
        val ih = drawable.intrinsicHeight.coerceAtLeast(1).toFloat()
        val fit = min(size.width / iw, size.height / ih)
        val dw = (iw * fit).roundToInt().coerceAtLeast(1)
        val dh = (ih * fit).roundToInt().coerceAtLeast(1)
        val left = ((size.width - dw) / 2f).roundToInt()
        val top = ((size.height - dh) / 2f).roundToInt()

        drawable.setTint(color.toArgb())
        drawable.setBounds(left, top, left + dw, top + dh)
        drawIntoCanvas { canvas ->
            drawable.draw(canvas.nativeCanvas)
        }
    }
}

// ============================================================================
// 3. TrueWifiStyleIcon (SystemUI Default Drawable + CustomWifiDrawable)
// ============================================================================

@Composable
fun TrueWifiStyleIcon(
    styleCode: Int,
    color: Color,
    config: StatusBarConfig? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val remoteVer by RemoteFiles.version.collectAsState()
    val style = WifiIconStyle.fromCode(styleCode)
    val scale = config?.wifiCustomIconScale ?: 1.0f

    val parsedCustomSvg = remember(style, remoteVer) {
        if (style != WifiIconStyle.CUSTOM_SVG) {
            null
        } else {
            val bytes = RemoteFiles.read(PrefKeys.REMOTE_FILE_WIFI_SVG)
            SignalAndWifiDrawableRenderer.parseSvg(bytes?.toString(Charsets.UTF_8))
        }
    }

    if (style == WifiIconStyle.CUSTOM_SVG && parsedCustomSvg == null) {
        UnimportedSvgPlaceholder(color = color, modifier = modifier.size(width = 24.dp, height = 16.dp))
        return
    }

    val nativeDefaultWifi = remember(context, style) {
        if (style == WifiIconStyle.DEFAULT) {
            PreviewAssetCache.loadNativeWifiDrawable(context)
        } else {
            null
        }
    }

    val baseIconHeightPx = with(density) { 15.dp.roundToPx().coerceAtLeast(14) }
    val drawable: Drawable = remember(style, scale, baseIconHeightPx, parsedCustomSvg, nativeDefaultWifi) {
        if (style == WifiIconStyle.DEFAULT && nativeDefaultWifi != null) {
            nativeDefaultWifi
        } else {
            val effectiveStyle = if (style == WifiIconStyle.DEFAULT) WifiIconStyle.HYPEROS3 else style
            SignalAndWifiDrawableRenderer.CustomWifiDrawable(
                iconHeightPx = baseIconHeightPx,
                style = effectiveStyle,
                level = 4,
                scale = scale,
                customSvg = parsedCustomSvg,
                tintColor = color.toArgb()
            )
        }
    }

    val baseW = drawable.intrinsicWidth.takeIf { it > 0 } ?: baseIconHeightPx
    val baseH = drawable.intrinsicHeight.takeIf { it > 0 } ?: baseIconHeightPx
    val normFactor = if (style == WifiIconStyle.DEFAULT && baseH > 0) {
        (baseIconHeightPx * scale) / baseH.toFloat()
    } else {
        1f
    }
    val minW = with(density) { (baseW * normFactor).roundToInt().toDp().coerceAtLeast(15.dp) }
    val minH = with(density) { (baseH * normFactor).roundToInt().toDp().coerceAtLeast(14.dp) }

    Canvas(modifier = modifier.size(width = minW, height = minH)) {
        val iw = baseW.toFloat()
        val ih = baseH.toFloat()
        val fit = min(size.width / iw, size.height / ih)
        val dw = (iw * fit).roundToInt().coerceAtLeast(1)
        val dh = (ih * fit).roundToInt().coerceAtLeast(1)
        val left = ((size.width - dw) / 2f).roundToInt()
        val top = ((size.height - dh) / 2f).roundToInt()

        drawable.setTint(color.toArgb())
        drawable.setBounds(left, top, left + dw, top + dh)
        drawIntoCanvas { canvas ->
            drawable.draw(canvas.nativeCanvas)
        }
    }
}

@Composable
private fun UnimportedSvgPlaceholder(color: Color, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val textPaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.SUBPIXEL_TEXT_FLAG).apply {
            textAlign = AndroidPaint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, 600, false)
        }
    }
    Canvas(modifier = modifier) {
        val strokePx = with(density) { 1.dp.toPx() }
        val r = with(density) { 4.dp.toPx() }
        val inset = strokePx
        drawRoundRect(
            color = color.copy(alpha = 0.38f),
            topLeft = Offset(inset, inset),
            size = Size((size.width - inset * 2f).coerceAtLeast(2f), (size.height - inset * 2f).coerceAtLeast(2f)),
            cornerRadius = CornerRadius(r, r),
            style = Stroke(
                width = strokePx,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(strokePx * 2.5f, strokePx * 2f))
            )
        )
        drawIntoCanvas { c ->
            textPaint.color = color.copy(alpha = 0.82f).toArgb()
            textPaint.textSize = min(size.height * 0.52f, with(density) { 8.5.sp.toPx() })
            val fm = textPaint.fontMetrics
            val baseline = (size.height - (fm.descent - fm.ascent)) / 2f - fm.ascent
            c.nativeCanvas.drawText("SVG", size.width / 2f, baseline, textPaint)
        }
    }
}

// ============================================================================
// 4. TrueBatteryStyleIcon (Real Device BatteryManager + Hollow Clear Capsule)
// ============================================================================

private data class RealBatterySnapshot(
    val level: Int = 86,
    val isCharging: Boolean = false,
    val tempC: Float = 32.5f,
    val voltageV: Float = 4.25f,
    val rawCurrentNow: Int = -320
)

private data class Charge(val level: Int, val isCharging: Boolean)

/** All that an icon shows. The system tells when it changes, so there is no need to ask again and again. */
@Composable
private fun rememberCharge(): Charge {
    val context = LocalContext.current
    fun read(intent: Intent? = null) = readBatterySnapshotOnce(context, intent).let { Charge(it.level, it.isCharging) }
    var charge by remember(context) { mutableStateOf(read()) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                charge = read(intent)
            }
        }
        runCatching { context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    return charge
}

@Composable
private fun rememberRealBatterySnapshot(
    refreshSec: Int = 2,
    tempSourceCode: Int = BatteryTempSource.BATTERY.code
): RealBatterySnapshot {
    val context = LocalContext.current
    val tempSource = remember(tempSourceCode) { BatteryTempSource.fromCode(tempSourceCode) }
    var snapshot by remember(context) {
        val base = readBatterySnapshotOnce(context)
        mutableStateOf(if (tempSource == BatteryTempSource.BATTERY) base else base.copy(tempC = Float.NaN))
    }

    DisposableEffect(context, tempSource) {
        if (tempSource != BatteryTempSource.BATTERY) {
            snapshot = snapshot.copy(tempC = Float.NaN)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val base = readBatterySnapshotOnce(context, intent)
                snapshot = if (tempSource == BatteryTempSource.BATTERY) base else base.copy(tempC = snapshot.tempC)
            }
        }
        runCatching {
            context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
            TempSourceAvailability.releasePreviewReader()
        }
    }

    WhileVisible(context, refreshSec, tempSourceCode) {
        val intervalMs = refreshSec.coerceIn(1, 10) * 1000L
        while (true) {
            val base = readBatterySnapshotOnce(context)
            snapshot = if (tempSource == BatteryTempSource.BATTERY) {
                base
            } else {
                val hwTemp = suspendCancellableCoroutine<Float?> { cont ->
                    TempSourceAvailability.readTempForPreviewAsync(tempSource) { value ->
                        if (cont.isActive) cont.resume(value)
                    }
                }
                // Never silently fall back to battery temperature for a selected hardware source.
                base.copy(tempC = hwTemp ?: Float.NaN)
            }
            delay(intervalMs)
        }
    }
    return snapshot
}

private fun readBatterySnapshotOnce(context: Context, broadcastIntent: Intent? = null): RealBatterySnapshot {
    val sticky = broadcastIntent ?: runCatching {
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }.getOrNull()

    val rawLevel = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, 86) ?: 86
    val scale = (sticky?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100).coerceAtLeast(1)
    val pct = ((rawLevel * 100f) / scale).roundToInt().coerceIn(0, 100)

    val status = sticky?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val plugged = sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
    val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
        status == BatteryManager.BATTERY_STATUS_FULL ||
        plugged != 0

    val tempTenth = sticky?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 325) ?: 325
    val tempC = tempTenth / 10f
    val voltageMv = sticky?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 4200) ?: 4200
    val voltageV = if (voltageMv > 100) voltageMv / 1000f else voltageMv.toFloat()

    val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    val currentNow = runCatching {
        bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0
    }.getOrDefault(0)

    return RealBatterySnapshot(
        level = pct,
        isCharging = isCharging,
        tempC = tempC,
        voltageV = voltageV,
        rawCurrentNow = currentNow
    )
}

@Composable
fun TrueBatteryStyleIcon(
    styleCode: Int,
    color: Color,
    config: StatusBarConfig? = null,
    modifier: Modifier = Modifier,
    isCharging: Boolean = false
) {
    val density = LocalDensity.current
    val remoteVer by RemoteFiles.version.collectAsState()
    val cfg = config ?: StatusBarConfig()
    val style = BatteryVisualStyle.fromCode(styleCode)
    val bat = rememberCharge().let { if (isCharging) it.copy(isCharging = true) else it }

    val batteryTf = remember(cfg.fontEnabled, cfg.fontMode, cfg.fontWeightBattery, remoteVer) {
        PreviewAssetCache.resolveGlobalTypeface(
            config = cfg,
            targetWeight = cfg.fontWeightBattery,
            fallbackWeight = 620,
            remoteVer = remoteVer
        )
    }

    val clearPaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.SUBPIXEL_TEXT_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            fontFeatureSettings = "tnum"
        }
    }
    val fgTextPaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.SUBPIXEL_TEXT_FLAG).apply {
            fontFeatureSettings = "tnum"
        }
    }
    val fillPaint = remember { AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG) }
    val strokePaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            this.style = AndroidPaint.Style.STROKE
        }
    }
    val boltPath = remember { AndroidPath() }
    val tmpRect = remember { AndroidRectF() }

    // Pre-calculate intrinsic dimensions so both selector cards and 1:1 status bar size accurately
    val iconScale = if (config != null) cfg.batteryIconScale.coerceIn(0.6f, 1.6f) else 1.0f
    val scaleInsideText = if (config != null) cfg.batteryIconScaleWithInsideText else true
    val levelStr = bat.level.toString()
    val showChargingBolt = bat.isCharging && !cfg.batteryHideChargingIcon
    val pctSp = if (cfg.batteryPercentSizeSp >= 1f) cfg.batteryPercentSizeSp else 11.2f
    val baseInsideSp = if (cfg.batteryInsideSizeSp >= 1f) cfg.batteryInsideSizeSp else 8.2f
    val insideSp = if (scaleInsideText) baseInsideSp * iconScale else baseInsideSp
    val markMode = cfg.batteryMarkMode // 0=default small, 1=match digit, 2=hide

    val (intrinsicWidthDp, intrinsicHeightDp) = with(density) {
        val hollowPillW = (22.8f * iconScale).dp.toPx()
        val iconCapsuleW = (23.7f * iconScale).dp.toPx()
        val capsuleH = (11.8f * iconScale).dp.toPx()
        fgTextPaint.typeface = batteryTf
        fgTextPaint.textSize = pctSp.sp.toPx()
        val numW = fgTextPaint.measureText(levelStr)
        val markW = when (markMode) {
            2 -> 0f
            1 -> fgTextPaint.measureText("%")
            else -> {
                fgTextPaint.textSize = (pctSp * 0.74f).sp.toPx()
                fgTextPaint.measureText("%")
            }
        }
        val hollowExtBoltW = if (showChargingBolt) (6.5f * iconScale).dp.toPx() else 0f
        val outsideBoltScale = if (style == BatteryVisualStyle.TEXT_ONLY) 1.0f else iconScale
        val outsideBoltW = if (showChargingBolt && (style == BatteryVisualStyle.PERCENT_OUTSIDE || style == BatteryVisualStyle.TEXT_ONLY)) {
            (6f * outsideBoltScale).dp.toPx()
        } else {
            0f
        }
        val insideTextW = if (style == BatteryVisualStyle.DEFAULT || style == BatteryVisualStyle.PERCENT_INSIDE) {
            fgTextPaint.textSize = insideSp.sp.toPx()
            fgTextPaint.measureText(levelStr)
        } else {
            0f
        }
        val totalPxW = when (style) {
            BatteryVisualStyle.DEFAULT, BatteryVisualStyle.PERCENT_INSIDE ->
                max(hollowPillW, insideTextW) + hollowExtBoltW + 2.dp.toPx()
            BatteryVisualStyle.ICON_ONLY ->
                iconCapsuleW + 2.dp.toPx()
            BatteryVisualStyle.PERCENT_OUTSIDE ->
                iconCapsuleW + 3.5.dp.toPx() + numW + markW + outsideBoltW
            BatteryVisualStyle.TEXT_ONLY ->
                numW + markW + outsideBoltW + 2.dp.toPx()
            BatteryVisualStyle.TOP_LINE -> 28.dp.toPx()
            BatteryVisualStyle.HIDDEN -> 24.dp.toPx()
        }
        val textMinH = when (style) {
            BatteryVisualStyle.DEFAULT, BatteryVisualStyle.PERCENT_INSIDE -> insideSp.sp.toPx() + 2.dp.toPx()
            BatteryVisualStyle.PERCENT_OUTSIDE, BatteryVisualStyle.TEXT_ONLY ->
                pctSp.sp.toPx() + 2.dp.toPx() + if (markMode == 2) 0f else 2f * abs(cfg.batteryMarkOffsetYDp).dp.toPx()
            else -> 0f
        }
        val minBaseH = if (style == BatteryVisualStyle.TOP_LINE || style == BatteryVisualStyle.HIDDEN) {
            15.dp.toPx()
        } else {
            (15.dp.toPx() * min(iconScale, 1.0f)).coerceAtLeast(11.dp.toPx())
        }
        val totalPxH = max(max(capsuleH + 2.dp.toPx(), textMinH), minBaseH)
        totalPxW.toDp() to totalPxH.toDp()
    }

    Canvas(
        modifier = modifier.size(
            width = intrinsicWidthDp,
            height = intrinsicHeightDp
        )
    ) {
        val targetW = with(density) { intrinsicWidthDp.toPx() }.coerceAtLeast(1f)
        val targetH = with(density) { intrinsicHeightDp.toPx() }.coerceAtLeast(1f)
        val fit = min(size.width / targetW, size.height / targetH)
        val ox = (size.width - targetW * fit) / 2f
        val oy = (size.height - targetH * fit) / 2f

        drawIntoCanvas { composeCanvas ->
            val nc = composeCanvas.nativeCanvas
            nc.save()
            nc.translate(ox, oy)
            nc.scale(fit, fit)

            val cy = targetH / 2f
            val baseBodyH = with(density) { 11.6.dp.toPx() }
            val baseBodyW = with(density) { 21.4.dp.toPx() }
            val bodyH = with(density) { (11.6f * iconScale).dp.toPx() }
            val hollowBodyW = with(density) { (22.8f * iconScale).dp.toPx() }
            val bodyW = with(density) { (21.4f * iconScale).dp.toPx() }
            val nubW = with(density) { (1.45f * iconScale).dp.toPx() }
            val nubH = with(density) { (4.2f * iconScale).dp.toPx() }
            val nubGap = with(density) { (0.85f * iconScale).dp.toPx() }
            val hollowRadius = bodyH * 0.46f
            val bodyRadius = bodyH * 0.34f
            val baseBodyRadius = baseBodyH * 0.34f
            val fgArgb = color.toArgb()
            val chargeGreen = 0xFF2EE05B.toInt()
            val lowRed = 0xFFFF3B30.toInt()

            fun drawHollowOrIconCapsule(startX: Float, hollowDigits: Boolean) {
                val top = cy - bodyH / 2f
                val bottom = cy + bodyH / 2f

                if (hollowDigits) {
                    val pillRight = startX + hollowBodyW
                    val extBoltSpan = if (showChargingBolt) with(density) { (6.5f * iconScale).dp.toPx() } else 0f
                    val layerSave = nc.saveLayer(
                        min(startX, 0f) - 2f,
                        min(top, 0f) - 2f,
                        max(pillRight + extBoltSpan, targetW) + 2f,
                        max(bottom, targetH) + 2f,
                        null
                    )

                    // HyperOS 4 pure rounded capsule (no protruding right anode nub; bodyRadius = bodyH * 0.46f)
                    fillPaint.color = color.copy(alpha = 0.28f).toArgb()
                    tmpRect.set(startX, top, pillRight, bottom)
                    nc.drawRoundRect(tmpRect, hollowRadius, hollowRadius, fillPaint)

                    val fillFrac = (bat.level / 100f).coerceIn(0.06f, 1f)
                    val fillRight = startX + hollowBodyW * fillFrac
                    nc.save()
                    tmpRect.set(startX, top, pillRight, bottom)
                    val clipPath = AndroidPath().apply {
                        addRoundRect(tmpRect, hollowRadius, hollowRadius, AndroidPath.Direction.CW)
                    }
                    nc.clipPath(clipPath)
                    nc.clipRect(startX, top, fillRight, bottom)
                    fillPaint.color = when {
                        bat.isCharging -> chargeGreen
                        bat.level <= 20 -> lowRed
                        else -> fgArgb
                    }
                    nc.drawRect(startX, top, fillRight, bottom, fillPaint)
                    nc.restore()

                    // Digits strictly centered horizontally inside capsule
                    val inTextPx = with(density) { insideSp.sp.toPx() }
                    clearPaint.typeface = batteryTf
                    clearPaint.textSize = inTextPx
                    fgTextPaint.typeface = batteryTf
                    fgTextPaint.textSize = inTextPx

                    val digitsW = fgTextPaint.measureText(levelStr)
                    val textX = startX + (hollowBodyW - digitsW) / 2f
                    val fm = fgTextPaint.fontMetrics
                    val baseline = cy - (fm.descent + fm.ascent) / 2f

                    if (bat.isCharging || bat.level <= 20) {
                        fgTextPaint.color = android.graphics.Color.WHITE
                        nc.drawText(levelStr, textX, baseline, fgTextPaint)
                    } else {
                        nc.save()
                        nc.clipRect(startX, top, fillRight, bottom)
                        nc.drawText(levelStr, textX, baseline, clearPaint)
                        nc.restore()

                        nc.save()
                        nc.clipRect(fillRight, min(top, 0f), max(pillRight, targetW), max(bottom, targetH))
                        fgTextPaint.color = color.copy(alpha = 0.90f).toArgb()
                        nc.drawText(levelStr, textX, baseline, fgTextPaint)
                        nc.restore()
                    }

                    // External standalone lightning bolt to the right of the capsule: [96] ⚡
                    if (showChargingBolt) {
                        drawLightningBolt(
                            nc,
                            cx = pillRight + extBoltSpan * 0.54f,
                            cy = cy,
                            h = bodyH * 0.80f,
                            argb = fgArgb,
                            path = boltPath,
                            paint = fillPaint
                        )
                    }

                    nc.restoreToCount(layerSave)
                } else {
                    val right = startX + bodyW
                    val layerSave = nc.saveLayer(
                        startX - 2f,
                        top - 2f,
                        right + nubGap + nubW + 2f,
                        bottom + 2f,
                        null
                    )

                    // ICON_ONLY / PERCENT_OUTSIDE capsule: crisp outline + inset fill
                    val sw = with(density) { (1.1f * iconScale).dp.toPx() }
                    strokePaint.strokeWidth = sw
                    strokePaint.color = color.copy(alpha = 0.85f).toArgb()
                    tmpRect.set(startX + sw / 2f, top + sw / 2f, right - sw / 2f, bottom - sw / 2f)
                    nc.drawRoundRect(tmpRect, bodyRadius, bodyRadius, strokePaint)

                    fillPaint.color = color.copy(alpha = 0.55f).toArgb()
                    tmpRect.set(right + nubGap, cy - nubH / 2f, right + nubGap + nubW, cy + nubH / 2f)
                    nc.drawRoundRect(tmpRect, nubW * 0.6f, nubW * 0.6f, fillPaint)

                    val inset = sw * 1.65f
                    val innerMaxW = (bodyW - inset * 2f).coerceAtLeast(1f)
                    val innerW = innerMaxW * (bat.level / 100f).coerceIn(0.08f, 1f)
                    fillPaint.color = when {
                        bat.isCharging -> chargeGreen
                        bat.level <= 20 -> lowRed
                        else -> fgArgb
                    }
                    tmpRect.set(startX + inset, top + inset, startX + inset + innerW, bottom - inset)
                    val ir = (bodyRadius - inset * 0.7f).coerceAtLeast(1f)
                    nc.drawRoundRect(tmpRect, ir, ir, fillPaint)

                    if (showChargingBolt && style == BatteryVisualStyle.ICON_ONLY) {
                        drawLightningBolt(
                            nc,
                            cx = startX + bodyW / 2f,
                            cy = cy,
                            h = bodyH * 0.64f,
                            argb = android.graphics.Color.WHITE,
                            path = boltPath,
                            paint = fillPaint
                        )
                    }
                    nc.restoreToCount(layerSave)
                }
            }

            fun drawOutsidePercentBlock(startX: Float): Float {
                fgTextPaint.typeface = batteryTf
                fgTextPaint.color = fgArgb
                val mainPx = with(density) { pctSp.sp.toPx() }
                fgTextPaint.textSize = mainPx
                val fm = fgTextPaint.fontMetrics
                val base = cy - (fm.descent + fm.ascent) / 2f
                nc.drawText(levelStr, startX, base, fgTextPaint)
                var curX = startX + fgTextPaint.measureText(levelStr)

                if (markMode != 2) {
                    val markPx = if (markMode == 1) mainPx else mainPx * 0.74f
                    fgTextPaint.textSize = markPx
                    val offY = with(density) { cfg.batteryMarkOffsetYDp.dp.toPx() }
                    nc.drawText("%", curX + with(density) { 0.5.dp.toPx() }, base + offY, fgTextPaint)
                    curX += fgTextPaint.measureText("%") + with(density) { 0.5.dp.toPx() }
                }
                if (showChargingBolt) {
                    val outsideBoltScale = if (style == BatteryVisualStyle.TEXT_ONLY) 1.0f else iconScale
                    val bw = with(density) { (5.2f * outsideBoltScale).dp.toPx() }
                    val boltH = with(density) { (11.6f * outsideBoltScale).dp.toPx() } * 0.66f
                    drawLightningBolt(
                        nc,
                        cx = curX + bw * 0.55f,
                        cy = cy,
                        h = boltH,
                        argb = fgArgb,
                        path = boltPath,
                        paint = fillPaint
                    )
                    curX += bw
                }
                return curX - startX
            }

            when (style) {
                BatteryVisualStyle.DEFAULT, BatteryVisualStyle.PERCENT_INSIDE -> {
                    val extBoltW = if (showChargingBolt) with(density) { (6.5f * iconScale).dp.toPx() } else 0f
                    val totalHollowW = hollowBodyW + extBoltW
                    drawHollowOrIconCapsule(startX = (targetW - totalHollowW) / 2f, hollowDigits = true)
                }

                BatteryVisualStyle.ICON_ONLY -> {
                    drawHollowOrIconCapsule(startX = (targetW - (bodyW + nubGap + nubW)) / 2f, hollowDigits = false)
                }

                BatteryVisualStyle.PERCENT_OUTSIDE -> {
                    val gap = with(density) { 2.8.dp.toPx() }
                    val capTotalW = bodyW + nubGap + nubW
                    if (cfg.batterySwapIconPercent) {
                        val usedTextW = drawOutsidePercentBlock(startX = 0f)
                        drawHollowOrIconCapsule(startX = usedTextW + gap, hollowDigits = false)
                    } else {
                        drawHollowOrIconCapsule(startX = 0f, hollowDigits = false)
                        drawOutsidePercentBlock(startX = capTotalW + gap)
                    }
                }

                BatteryVisualStyle.TEXT_ONLY -> {
                    drawOutsidePercentBlock(startX = with(density) { 1.dp.toPx() })
                }

                BatteryVisualStyle.TOP_LINE -> {
                    val lineH = with(density) { 2.2.dp.toPx() }
                    val boxTop = cy - baseBodyH * 0.45f
                    val boxBot = cy + baseBodyH * 0.45f
                    strokePaint.strokeWidth = with(density) { 0.8.dp.toPx() }
                    strokePaint.color = color.copy(alpha = 0.25f).toArgb()
                    tmpRect.set(1f, boxTop, targetW - 1f, boxBot)
                    nc.drawRoundRect(tmpRect, baseBodyRadius * 0.8f, baseBodyRadius * 0.8f, strokePaint)

                    fillPaint.color = if (bat.isCharging) chargeGreen else 0xFF2468F2.toInt()
                    val progW = (targetW - 4f) * (bat.level / 100f).coerceIn(0.12f, 1f)
                    tmpRect.set(2f, boxTop, 2f + progW, boxTop + lineH)
                    nc.drawRoundRect(tmpRect, lineH / 2f, lineH / 2f, fillPaint)
                }

                BatteryVisualStyle.HIDDEN -> {
                    val sw = with(density) { 1.dp.toPx() }
                    val sx = (targetW - baseBodyW) / 2f
                    strokePaint.strokeWidth = sw
                    strokePaint.color = color.copy(alpha = 0.35f).toArgb()
                    tmpRect.set(sx, cy - baseBodyH * 0.42f, sx + baseBodyW, cy + baseBodyH * 0.42f)
                    nc.drawRoundRect(tmpRect, baseBodyRadius * 0.8f, baseBodyRadius * 0.8f, strokePaint)
                    nc.drawLine(
                        sx + 2f,
                        cy + baseBodyH * 0.48f,
                        sx + baseBodyW - 2f,
                        cy - baseBodyH * 0.48f,
                        strokePaint
                    )
                }
            }

            nc.restore()
        }
    }
}

private fun drawLightningBolt(
    canvas: android.graphics.Canvas,
    cx: Float,
    cy: Float,
    h: Float,
    argb: Int,
    path: AndroidPath,
    paint: AndroidPaint
) {
    val halfH = h / 2f
    val w = h * 0.56f
    path.reset()
    path.moveTo(cx + w * 0.14f, cy - halfH)
    path.lineTo(cx - w * 0.48f, cy + halfH * 0.08f)
    path.lineTo(cx - w * 0.04f, cy + halfH * 0.08f)
    path.lineTo(cx - w * 0.18f, cy + halfH)
    path.lineTo(cx + w * 0.48f, cy - halfH * 0.08f)
    path.lineTo(cx + w * 0.04f, cy - halfH * 0.08f)
    path.close()
    paint.style = AndroidPaint.Style.FILL
    paint.color = argb
    canvas.drawPath(path, paint)
}

// ============================================================================
// 5. TrueNetSpeedStylePreview (100% NetworkSpeedHookStrategy L292-465)
// ============================================================================

private data class LiveTrafficRates(
    val upBytesPerSec: Long,
    val downBytesPerSec: Long
)

@Composable
private fun rememberLiveTrafficRates(enabled: Boolean): LiveTrafficRates {
    var rates by remember { mutableStateOf(LiveTrafficRates(upBytesPerSec = 0L, downBytesPerSec = 0L)) }
    WhileVisible(enabled) {
        if (!enabled) return@WhileVisible
        var prevTx = -1L
        var prevRx = -1L
        var prevTimeMs = 0L
        while (true) {
            val now = System.currentTimeMillis()
            val rawTx = runCatching { TrafficStats.getTotalTxBytes() }.getOrDefault(-1L)
            val rawRx = runCatching { TrafficStats.getTotalRxBytes() }.getOrDefault(-1L)
            if (rawTx >= 0L && rawRx >= 0L) {
                val loTx = runCatching { TrafficStats.getTxBytes("lo") }.getOrDefault(0L).coerceAtLeast(0L)
                val loRx = runCatching { TrafficStats.getRxBytes("lo") }.getOrDefault(0L).coerceAtLeast(0L)
                val tx = (rawTx - loTx).coerceAtLeast(0L)
                val rx = (rawRx - loRx).coerceAtLeast(0L)
                val dt = now - prevTimeMs
                if (prevTx >= 0L && prevRx >= 0L && dt > 200L) {
                    val up = ((tx - prevTx).coerceAtLeast(0L) * 1000L) / dt
                    val down = ((rx - prevRx).coerceAtLeast(0L) * 1000L) / dt
                    rates = LiveTrafficRates(upBytesPerSec = up, downBytesPerSec = down)
                }
                prevTx = tx
                prevRx = rx
                prevTimeMs = now
            }
            delay(1000L)
        }
    }
    return rates
}

@Composable
fun TrueNetSpeedStylePreview(
    styleCode: Int,
    color: Color,
    config: StatusBarConfig? = null,
    useLiveTraffic: Boolean = false,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val remoteVer by RemoteFiles.version.collectAsState()
    val cfg = config ?: StatusBarConfig()
    val style = NetworkSpeedStyle.fromCode(styleCode)
    val liveRates = rememberLiveTrafficRates(useLiveTraffic)

    val upBps = if (useLiveTraffic) liveRates.upBytesPerSec else 16L * 1024L
    val downBps = if (useLiveTraffic) liveRates.downBytesPerSec else 248L * 1024L
    val totalBps = (upBps + downBps).coerceAtLeast(0L)

    if (useLiveTraffic && cfg.netSpeedAutoHide && totalBps < cfg.netSpeedHideThresholdKb.toLong() * 1024L) {
        return
    }

    val speedTf = remember(cfg.fontEnabled, cfg.fontMode, cfg.fontWeightNetSpeed, remoteVer) {
        PreviewAssetCache.resolveGlobalTypeface(
            config = cfg,
            targetWeight = cfg.fontWeightNetSpeed,
            fallbackWeight = 540,
            remoteVer = remoteVer
        )
    }

    val unitStyle = if (config != null) cfg.netSpeedUnitStyle else 0
    val scale = if (config != null) cfg.netSpeedScale.coerceIn(0.7f, 1.4f) else 1.0f
    val swapIcon = cfg.netSpeedSwapIcon

    val (topLine, bottomLine) = remember(style, upBps, downBps, totalBps, unitStyle, swapIcon) {
        when (style) {
            NetworkSpeedStyle.DEFAULT, NetworkSpeedStyle.DUAL_ROW -> {
                val (numStr, unitStr) = NetSpeedText.of(totalBps, unitStyle)
                numStr to unitStr.takeIf { it.isNotEmpty() }
            }
            NetworkSpeedStyle.SINGLE_LINE -> {
                val (numStr, unitStr) = NetSpeedText.of(totalBps, unitStyle)
                (if (unitStr.isEmpty()) numStr else "$numStr$unitStr") to null
            }
            NetworkSpeedStyle.SEPARATED -> {
                NetSpeedText.compact(upBps, unitStyle) to NetSpeedText.compact(downBps, unitStyle)
            }
            NetworkSpeedStyle.ARROW -> {
                formatDirectionalLine(upBps, "↑", unitStyle, swapIcon) to
                    formatDirectionalLine(downBps, "↓", unitStyle, swapIcon)
            }
            NetworkSpeedStyle.FILLED_TRIANGLE -> {
                formatDirectionalLine(upBps, "▲", unitStyle, swapIcon) to
                    formatDirectionalLine(downBps, "▼", unitStyle, swapIcon)
            }
            NetworkSpeedStyle.OUTLINE_TRIANGLE -> {
                formatDirectionalLine(upBps, "△", unitStyle, swapIcon) to
                    formatDirectionalLine(downBps, "▽", unitStyle, swapIcon)
            }
        }
    }

    val topPaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.SUBPIXEL_TEXT_FLAG).apply {
            fontFeatureSettings = "tnum"
        }
    }
    val botPaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.SUBPIXEL_TEXT_FLAG).apply {
            fontFeatureSettings = "tnum"
        }
    }

    val baseTopSp = when (style) {
        NetworkSpeedStyle.SINGLE_LINE -> 11.0f
        NetworkSpeedStyle.SEPARATED,
        NetworkSpeedStyle.ARROW,
        NetworkSpeedStyle.FILLED_TRIANGLE,
        NetworkSpeedStyle.OUTLINE_TRIANGLE -> 8.2f
        else -> 8.8f
    }
    val baseBotSp = when (style) {
        NetworkSpeedStyle.SEPARATED,
        NetworkSpeedStyle.ARROW,
        NetworkSpeedStyle.FILLED_TRIANGLE,
        NetworkSpeedStyle.OUTLINE_TRIANGLE -> 8.2f
        else -> 6.8f
    }

    val (intrinsicW, intrinsicH) = with(density) {
        topPaint.typeface = speedTf
        topPaint.textSize = (baseTopSp * scale).sp.toPx()
        botPaint.typeface = speedTf
        botPaint.textSize = (baseBotSp * scale).sp.toPx()

        val w1 = topPaint.measureText(topLine)
        val w2 = if (bottomLine != null) botPaint.measureText(bottomLine) else 0f
        val maxW = (max(w1, w2) + 2.dp.toPx()).toDp()

        val fm1 = topPaint.fontMetrics
        val h1 = fm1.descent - fm1.ascent
        val totalH = if (bottomLine != null) {
            val fm2 = botPaint.fontMetrics
            val h2 = fm2.descent - fm2.ascent
            ((h1 + h2) * 0.86f + 2.dp.toPx()).toDp()
        } else {
            (h1 + 2.dp.toPx()).toDp()
        }
        maxW.coerceAtLeast(18.dp) to totalH.coerceAtLeast(14.dp)
    }

    Canvas(modifier = modifier.size(width = intrinsicW, height = intrinsicH)) {
        val targetW = with(density) { intrinsicW.toPx() }.coerceAtLeast(1f)
        val targetH = with(density) { intrinsicH.toPx() }.coerceAtLeast(1f)
        val fit = min(size.width / targetW, size.height / targetH)
        val ox = (size.width - targetW * fit) / 2f
        val oy = (size.height - targetH * fit) / 2f

        topPaint.typeface = speedTf
        topPaint.textSize = with(density) { (baseTopSp * scale).sp.toPx() }
        topPaint.color = color.toArgb()

        botPaint.typeface = speedTf
        botPaint.textSize = with(density) { (baseBotSp * scale).sp.toPx() }
        botPaint.color = color.copy(alpha = 0.92f).toArgb()

        drawIntoCanvas { composeCanvas ->
            val nc = composeCanvas.nativeCanvas
            nc.save()
            nc.translate(ox, oy)
            nc.scale(fit, fit)

            val edge = with(density) { 1.dp.toPx() }
            val (textAlign, anchorX) = when (cfg.netSpeedAlignMode) {
                0 -> AndroidPaint.Align.LEFT to edge
                2 -> AndroidPaint.Align.RIGHT to targetW - edge
                else -> AndroidPaint.Align.CENTER to targetW / 2f
            }
            topPaint.textAlign = textAlign
            botPaint.textAlign = textAlign
            val fm1 = topPaint.fontMetrics
            if (bottomLine == null) {
                val base = (targetH - (fm1.descent - fm1.ascent)) / 2f - fm1.ascent
                nc.drawText(topLine, anchorX, base, topPaint)
            } else {
                val fm2 = botPaint.fontMetrics
                val h1 = fm1.descent - fm1.ascent
                val h2 = fm2.descent - fm2.ascent
                val gap = -min(h1, h2) * 0.14f
                val totalBlockH = h1 + h2 + gap
                val blockTop = (targetH - totalBlockH) / 2f
                val base1 = blockTop - fm1.ascent
                val base2 = blockTop + h1 + gap - fm2.ascent
                nc.drawText(topLine, anchorX, base1, topPaint)
                nc.drawText(bottomLine, anchorX, base2, botPaint)
            }

            nc.restore()
        }
    }
}

private fun formatDirectionalLine(
    bytesPerSec: Long,
    icon: String,
    unitStyle: Int,
    swapIcon: Boolean
): String {
    val v = NetSpeedText.compact(bytesPerSec, unitStyle)
    return if (swapIcon) "$v$icon" else "$icon$v"
}

// ============================================================================
// 6. TrueHyperOsStatusBarPreview (1:1 Physical Ratio Live Status Bar Strip)
// ============================================================================

@Composable
private fun rememberWifiConnectedState(): Boolean {
    val context = LocalContext.current
    var connected by remember(context) { mutableStateOf(isWifiTransportActiveSafe(context)) }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                connected = isWifiTransportActiveSafe(context, intent)
            }
        }
        val filter = IntentFilter().apply {
            addAction("android.net.wifi.STATE_CHANGE")
            addAction("android.net.wifi.WIFI_STATE_CHANGED")
            addAction("android.net.conn.CONNECTIVITY_CHANGE")
        }
        var registered = false
        runCatching {
            context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            registered = true
        }.onFailure {
            runCatching {
                context.registerReceiver(receiver, filter)
                registered = true
            }
        }
        onDispose {
            if (registered) {
                runCatching { context.unregisterReceiver(receiver) }
            }
        }
    }

    WhileVisible(context) {
        while (true) {
            connected = isWifiTransportActiveSafe(context)
            delay(3000L)
        }
    }
    return connected
}

private fun isWifiTransportActiveSafe(context: Context, broadcastIntent: Intent? = null): Boolean {
    // 1. Primary: ConnectivityManager NetworkCapabilities.TRANSPORT_WIFI
    val cmResult: Boolean? = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return@runCatching null
        val active = cm.activeNetwork
        active != null && cm.getNetworkCapabilities(active)
            ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }.getOrNull()
    if (cmResult != null) return cmResult

    // 2. Fallback when ACCESS_NETWORK_STATE is absent: sticky Wi-Fi state broadcasts
    @Suppress("DEPRECATION")
    val stickyResult: Boolean? = runCatching {
        val wifiStateIntent = if (broadcastIntent?.action == "android.net.wifi.WIFI_STATE_CHANGED") {
            broadcastIntent
        } else {
            context.registerReceiver(null, IntentFilter("android.net.wifi.WIFI_STATE_CHANGED"))
        }
        if (wifiStateIntent != null) {
            val wifiState = wifiStateIntent.getIntExtra("wifi_state", -1)
            if (wifiState == 0 || wifiState == 1) return@runCatching false
        }
        val netIntent = if (broadcastIntent?.action == "android.net.wifi.STATE_CHANGE") {
            broadcastIntent
        } else {
            context.registerReceiver(null, IntentFilter("android.net.wifi.STATE_CHANGE"))
        }
        val netInfo = netIntent?.getParcelableExtra<android.net.NetworkInfo>("networkInfo")
        netInfo?.isConnected
    }.getOrNull()
    if (stickyResult != null) return stickyResult

    // 3. Secondary fallback: active wlan* interface or sysfs operstate
    val ifaceResult: Boolean? = runCatching {
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching null
        while (interfaces.hasMoreElements()) {
            val ni = interfaces.nextElement()
            val name = ni.name?.lowercase(Locale.US) ?: continue
            if ((name == "wlan0" || name.startsWith("wlan")) && ni.isUp && !ni.isLoopback) {
                val addrs = ni.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (!addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                        return@runCatching true
                    }
                }
            }
        }
        false
    }.getOrNull()
    if (ifaceResult != null) return ifaceResult

    return runCatching {
        File("/sys/class/net/wlan0/operstate").takeIf { it.canRead() }
            ?.readText()?.trim()?.equals("up", ignoreCase = true) == true
    }.getOrDefault(false)
}

/** What the preview shows: the phone as it is, or a sample in which the settings of a page can be seen. */
enum class PreviewScene(@StringRes val labelRes: Int?) {
    LIVE(null),
    MOBILE(R.string.fused_sample_mobile),
    CHARGING(R.string.fused_sample_charging),
    ICONS(R.string.preview_sample_icons),
    ICONS_AND_NOTIFICATIONS(R.string.preview_sample_icons_and_notifications);

    val isAboutIcons: Boolean get() = this == ICONS || this == ICONS_AND_NOTIFICATIONS
}

/** What the status bar shows besides its settings. */
private class StatusBarNow(
    /** What is shown in the end, as a phone that is charging needs no sample of that. */
    val scene: PreviewScene,
    val millis: Long,
    val battery: RealBatterySnapshot,
    val showWifi: Boolean,
    val showMobile: Boolean,
    val allowMobileType: Boolean,
    /** The status icons from the start to the end, with those next to the clock. */
    val icons: List<String>,
    /** The most notification icons there can be, null if the scene is not about them. */
    val notifications: Int?,
    val remoteVer: Int
)

/** Active in the sample of the icons: the system hides one of them until the user changes that, and two can be merged. */
private val SAMPLE_ICONS = listOf("nfc", "location", "alarm_clock", "bluetooth", "zen")

/** What the phone would report at about 4 A into the battery, in its own unit and with its own sign. */
internal fun chargingCurrent(raw: Int): Int = (if (raw > 0) -4000 else 4000) * if (abs(raw) > 20_000) 1000 else 1

@Composable
private fun rememberStatusBarNow(config: StatusBarConfig, scene: PreviewScene = PreviewScene.LIVE): StatusBarNow {
    val context = LocalContext.current
    val remoteVer by RemoteFiles.version.collectAsState()
    val isWifiConnected = rememberWifiConnectedState() && scene != PreviewScene.MOBILE
    val mobileAlwaysShowType = config.mobileStandaloneType == 1 &&
        !config.mobileHideTypeOnWifi &&
        !config.stackedSignalHideOnWifi

    var millis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val tickMs = remember(config) { previewInterval(config) }
    WhileVisible(tickMs) {
        while (true) {
            millis = System.currentTimeMillis()
            delay(tickMs)
        }
    }
    val battery = rememberRealBatterySnapshot(
        refreshSec = config.batteryDetailRefreshSec,
        tempSourceCode = if (config.batteryDetailEnabled && config.batteryDetailShowTemp) {
            config.batteryDetailTempSource
        } else {
            BatteryTempSource.BATTERY.code
        }
    )
    val isLive = scene == PreviewScene.LIVE || (scene == PreviewScene.CHARGING && battery.isCharging)
    val showWifi = isWifiConnected || (scene != PreviewScene.MOBILE && config.wifiCustomIconStyle != WifiIconStyle.DEFAULT.code)
    val showMobile = !(config.mobileHideSim1 && config.mobileHideSim2) && !(config.mobileHideOnWifi && isWifiConnected)
    val hiddenBySystem = SystemHiddenIcons.read(context)
    val icons = remember(config, scene, showWifi, showMobile, hiddenBySystem) {
        val active = buildSet {
            // Those on the left are drawn whether they are active or not, to show what the place looks like.
            if (!config.dualRowEnabled) addAll(StatusIconRules.leftSlots(config) - listOf("network_speed", "wifi", "mobile"))
            if (scene.isAboutIcons) addAll(SAMPLE_ICONS) else if (config.compoundIconEnabled) addAll(StatusBarCatalog.defaultCompoundPriority)
            if (config.dualRowEnabled) add("bluetooth")
            if (config.netSpeedEnabled) add("network_speed")
            if (showWifi) add("wifi")
            if (showMobile) add("mobile")
        }
        StatusIconRules.shown(config, active, hiddenBySystem, PreviewAssetCache.systemIconOrder(context))
    }
    return StatusBarNow(
        scene = if (isLive) PreviewScene.LIVE else scene,
        millis = millis,
        battery = if (scene == PreviewScene.CHARGING && !battery.isCharging) {
            battery.copy(isCharging = true, rawCurrentNow = chargingCurrent(battery.rawCurrentNow))
        } else {
            battery
        },
        showWifi = showWifi,
        showMobile = showMobile,
        allowMobileType = !config.mobileHideType && (!isWifiConnected || mobileAlwaysShowType),
        icons = icons,
        notifications = if (scene == PreviewScene.ICONS_AND_NOTIFICATIONS) NotificationLines.limit(config, notificationIconSetting(context)) else null,
        remoteVer = remoteVer
    )
}

/** How many notification icons HyperOS itself is set to show. */
private fun notificationIconSetting(context: Context): Int =
    runCatching { Settings.System.getInt(context.contentResolver, "status_bar_show_notification_icon", 1) }.getOrDefault(1)

/** The clock and the icons next to it, in a single row. */
@Composable
private fun StartIcons(config: StatusBarConfig, now: StatusBarNow, color: Color, scale: Float) {
    TrueClockCanvas(
        config = config,
        nowMillis = now.millis,
        color = color,
        scale = scale,
        remoteVer = now.remoteVer
    )
    if (config.showsBatteryDetail(BatteryDetailPlace.AFTER_CLOCK)) TrueBatteryDetailLabel(config, now.battery, color, scale, now.remoteVer)

    val leftSlots = StatusIconRules.leftSlots(config)
    now.icons.filter { it in leftSlots }.forEach { StatusSlot(it, config, now, color, scale) }
    if (now.notifications != null) NotificationIcons(config, now.notifications, color, scale)
}

/** What the sample notifications look like in one colour, and on which ground if they keep their own. */
private val SAMPLE_NOTIFICATIONS = listOf(
    Icons.AutoMirrored.Rounded.Chat to Color(0xFF34C759),
    Icons.Rounded.Email to Color(0xFF3482FF),
    Icons.Rounded.MusicNote to Color(0xFFFF9500),
    Icons.Rounded.ShoppingCart to Color(0xFFFF3B30),
    Icons.Rounded.Event to Color(0xFF8E5CF7)
)

/** As many as the largest number on the page. */
private const val SAMPLE_NOTIFICATION_COUNT = 10

/**
 * Notification icons after the clock, as many as [most] and the space allow. [secondLineFrom] tells where the second
 * line starts, from the start of the first one and with the space the icons have.
 */
@Composable
private fun NotificationIcons(config: StatusBarConfig, most: Int, color: Color, scale: Float, secondLineFrom: (Int) -> Int = { 0 }) {
    val inTwoLines = config.notifTwoLines
    val cell = (16f * scale * if (inTwoLines) config.notifIconScale else 1f).dp
    Layout(content = {
        repeat(min(most, SAMPLE_NOTIFICATION_COUNT)) { index ->
            val (icon, ground) = SAMPLE_NOTIFICATIONS[index % SAMPLE_NOTIFICATIONS.size]
            val isPlain = config.notifPlainIcons || config.notifGlyphs
            Box(Modifier.size(cell).padding(cell * 0.08f), contentAlignment = Alignment.Center) {
                if (!isPlain) Box(Modifier.fillMaxSize().clip(RoundedCornerShape(30)).background(ground))
                Icon(icon, null, Modifier.fillMaxSize(if (isPlain) 0.9f else 0.66f), if (isPlain) color else Color.White)
            }
        }
    }) { measurables, constraints ->
        val icons = measurables.map { it.measure(Constraints()) }
        val step = icons.firstOrNull()?.width ?: return@Layout layout(0, 0) {}
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else step * icons.size
        val indent = if (inTwoLines && constraints.hasBoundedWidth) secondLineFrom(width) else 0
        val (first, second) = NotificationLines.split(icons.size, width.toFloat(), if (inTwoLines) (width - indent).toFloat() else 0f, step.toFloat())
        val rowScale = config.rowScale.coerceIn(0.6f, 1.4f) * if (config.dualRowEnabled) config.dualRowTopScale else 1f
        val distance = if (inTwoLines) (config.dualRowDistanceDp.dp.toPx() * scale / rowScale).roundToInt() else 0
        // With two rows, the first line stays level with the clock and the second one reaches out. Otherwise the clock is between both.
        val height = if (config.dualRowEnabled) step else step + distance
        layout(max(first * step, if (second > 0) indent + second * step else 0), height) {
            for (i in 0 until first + second) {
                if (i < first) icons[i].place(i * step, 0) else icons[i].place(indent + (i - first) * step, distance)
            }
        }
    }
}

/** Notifications in two lines reach from the first row into the second. */
private fun Modifier.clipAtSides() = drawWithContent { clipRect(top = -size.height, bottom = size.height * 2f) { this@drawWithContent.drawContent() } }

/** A row that leaves out what has no room at its start, as System UI does with the status icons. */
@Composable
private fun EndRow(spacing: Dp, content: @Composable () -> Unit) = Layout(content) { measurables, constraints ->
    val gap = spacing.roundToPx()
    val parts = measurables.map { it.measure(Constraints(maxHeight = constraints.maxHeight)) }
    var width = 0
    val shown = parts.takeLastWhile { part ->
        val wider = width + part.width + if (width > 0) gap else 0
        (wider <= constraints.maxWidth || width == 0).also { if (it) width = wider }
    }
    val height = shown.maxOfOrNull { it.height } ?: 0
    layout(width, height) {
        var x = 0
        for (part in shown) {
            part.place(x, (height - part.height) / 2)
            x += part.width + gap
        }
    }
}

@Composable
private fun StatusSlot(slot: String, config: StatusBarConfig, now: StatusBarNow, color: Color, scale: Float) {
    when (slot) {
        "network_speed" -> ScaledSlotBox(scale = scale) {
            TrueNetSpeedStylePreview(
                styleCode = config.netSpeedStyle,
                color = color,
                config = config,
                useLiveTraffic = true
            )
        }

        "wifi" -> TrueStatusBarWifiCluster(config = config, color = color, scale = scale)

        "mobile" -> TrueStatusBarMobileCluster(
            config = config,
            color = color,
            scale = scale,
            remoteVer = now.remoteVer,
            allowMobileType = now.allowMobileType
        )

        else -> TrueSystemStatusSlotIcon(slot = slot, color = color, scale = scale)
    }
}

/** The icon for battery, Wi-Fi and signal, [height] high. */
@Composable
fun FusedIconPreview(style: FusedIconStyle, state: FusedIconState, color: Color, height: Dp, modifier: Modifier = Modifier) {
    val painter = remember { FusedIconPainter() }
    Canvas(modifier.size(height * style.aspect, height)) {
        drawIntoCanvas {
            painter.draw(
                it.nativeCanvas, size.width / 2f, size.height / 2f, size.height, style, state, color.toArgb(),
                light = backgroundLightFor(color)
            )
        }
    }
}

private fun fusedStateOf(now: StatusBarNow, config: StatusBarConfig) = FusedIconState(
    level = now.battery.level,
    isCharging = now.battery.isCharging,
    wifi = if (now.showWifi) 4 else null,
    fiveGa = config.fiveGa
).withSims(config)

/** Two cards, of which the first one is for data, without those whose signal is hidden. */
private fun FusedIconState.withSims(config: StatusBarConfig): FusedIconState {
    val first = if (config.mobileHideSim1) null else 4
    val second = if (config.mobileHideSim2 || config.mobileOnlyDataSim) null else 3
    return copy(sim1 = first, sim2 = second, dataSignal = first, networkType = if (first ?: second == null) "" else resolve5GLabel(config))
}

/** The icon that is as high as both rows. */
@Composable
private fun HighFusedIcon(config: StatusBarConfig, state: FusedIconState, color: Color, scale: Float, modifier: Modifier = Modifier) {
    val style = config.fusedIconStyle
    FusedIconPreview(style, state, color, (FusedIconStyle.TWO_ROW_HEIGHT_DP * style.size / 100f * scale).dp, modifier)
}

/** Status icons and battery at the other end of a single row. */
@Composable
private fun EndIcons(config: StatusBarConfig, now: StatusBarNow, color: Color, scale: Float) {
    val density = LocalDensity.current
    val leftSlots = StatusIconRules.leftSlots(config)
    val shownIcons = now.icons.filter { it !in leftSlots }
    val detailAt = SystemIconExtras.placeAmong(shownIcons, config.slotsAfterBatteryDetail)
    val detail: @Composable () -> Unit = {
        if (config.showsBatteryDetail(BatteryDetailPlace.BEFORE_BATTERY)) {
            TrueBatteryDetailLabel(config = config, snapshot = now.battery, color = color, scale = scale, remoteVer = now.remoteVer)
        }
    }

    shownIcons.forEachIndexed { index, slot ->
        if (index == detailAt) detail()
        StatusSlot(slot, config, now, color, scale)
    }

    if (detailAt == shownIcons.size) detail()

    val batStyle = if (config.fusedIconEnabled) BatteryVisualStyle.DEFAULT else BatteryVisualStyle.fromCode(config.batteryStyleStatusBar)
    if (batStyle != BatteryVisualStyle.HIDDEN && batStyle != BatteryVisualStyle.TOP_LINE) {
        val padS = if (config.batteryPaddingStartDp >= 0) {
            with(density) { (config.batteryPaddingStartDp.dp.toPx() * scale).toDp() }
        } else {
            0.dp
        }
        val padE = if (config.batteryPaddingEndDp >= 0) {
            with(density) { (config.batteryPaddingEndDp.dp.toPx() * scale).toDp() }
        } else {
            0.dp
        }
        Box(modifier = Modifier.padding(start = padS, end = padE)) {
            ScaledSlotBox(scale = scale) {
                if (config.fusedIconEnabled) {
                    FusedIconPreview(config.fusedIconStyle, fusedStateOf(now, config), color, (FusedIconStyle.HEIGHT_DP * config.fusedIconStyle.size / 100f).dp)
                } else {
                    TrueBatteryStyleIcon(
                        styleCode = config.batteryStyleStatusBar,
                        color = color,
                        config = config,
                        isCharging = now.battery.isCharging
                    )
                }
            }
        }
    }

    if (config.showsBatteryDetail(BatteryDetailPlace.AFTER_BATTERY)) {
        TrueBatteryDetailLabel(
            config = config,
            snapshot = now.battery,
            color = color,
            scale = scale,
            remoteVer = now.remoteVer
        )
    }
}

/**
 * Both ends of the status bar as it is set up now, without the camera between them. Shrinks until
 * everything fits, but is never larger than on the phone.
 */
@Composable
fun CompactStatusBar(config: StatusBarConfig, color: Color, modifier: Modifier = Modifier) {
    val now = rememberStatusBarNow(config)
    StatusBarLayoutDirection {
        Layout(
            modifier = modifier,
            content = {
                if (config.dualRowEnabled) {
                    for (zone in RowZone.entries) {
                        DualRowZone(
                            config = config,
                            zone = zone,
                            now = now,
                            color = color,
                            scale = 1f,
                            modifier = Modifier
                        )
                    }
                    if (config.isFusedIconHigh) HighFusedIcon(config, fusedStateOf(now, config), color, 1f)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        StartIcons(config, now, color, 1f)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.5.dp)) {
                        EndIcons(config, now, color, 1f)
                    }
                }
            }
        ) { measurables, constraints ->
            // Start and end of the first row, then of the second.
            val parts = measurables.map { it.measure(Constraints()) }
            val rows = parts.take(4).chunked(2)
            val icon = parts.getOrNull(4)
            val taken = icon?.let { it.width + 5.dp.toPx() } ?: 0f
            val rowScale = config.rowScale.coerceIn(0.6f, 1.4f)
            val sizes = if (rows.size == 1) {
                listOf(rowScale)
            } else {
                listOf(rowScale * config.dualRowTopScale, rowScale * config.dualRowBottomScale)
            }
            val gap = 10.dp.toPx()
            val fit = rows.indices.minOf { row ->
                val wanted = rows[row].sumOf { it.width } * sizes[row] + taken
                if (wanted > 0f) ((constraints.maxWidth - gap) / wanted) else 1f
            }.coerceIn(0.2f, 1f)
            val heights = rows.indices.map { row -> rows[row].maxOf { it.height } * sizes[row] * fit }
            val distance = if (rows.size == 1) 0f else config.dualRowDistanceDp.dp.toPx() * fit
            layout(constraints.maxWidth, (heights.first() / 2 + distance + heights.last() / 2).roundToInt()) {
                icon?.placeWithLayer(constraints.maxWidth - icon.width, ((heights.first() + distance - icon.height) / 2f).roundToInt()) {
                    scaleX = fit
                    scaleY = fit
                    transformOrigin = TransformOrigin(1f, 0.5f)
                }
                rows.forEachIndexed { row, ends ->
                    val center = heights.first() / 2 + distance * row
                    ends.forEachIndexed { end, part ->
                        part.placeWithLayer(
                            x = if (end == 0) 0 else constraints.maxWidth - part.width - (taken * fit).roundToInt(),
                            y = (center - part.height / 2f).roundToInt()
                        ) {
                            scaleX = sizes[row] * fit
                            scaleY = scaleX
                            transformOrigin = TransformOrigin(end.toFloat(), 0.5f)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TrueHyperOsStatusBarPreview(
    config: StatusBarConfig,
    modifier: Modifier = Modifier,
    scene: PreviewScene = PreviewScene.LIVE
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val rootView = LocalView.current
    val appDark = LocalIsDarkTheme.current
    val isMiuix = LocalUiStyle.current == UiStyle.MIUIX
    val now = rememberStatusBarNow(config, scene)
    val title = now.scene.labelRes?.let { stringResource(R.string.preview_sample, stringResource(it)) }
        ?: stringResource(R.string.live_status_bar_preview)

    var previewDarkBg by remember(appDark) { mutableStateOf(appDark) }
    var secondRowWidth by remember { mutableIntStateOf(0) }

    val physicalScreenWidthPx = remember(context) {
        val wm = context.getSystemService(WindowManager::class.java)
        (wm?.currentWindowMetrics?.bounds?.width() ?: context.resources.displayMetrics.widthPixels)
            .coerceAtLeast(720)
    }
    val realStatusBarHeightPx = remember(context) {
        PreviewAssetCache.getNativeStatusBarHeightPx(context)
    }

    // Read real Xiaomi front-camera cutout boundingRectTop when available
    val cutoutBounds = rootView.rootWindowInsets?.displayCutout?.boundingRectTop

    val stripBg = if (previewDarkBg) Color(0xFF14171E) else Color(0xFFF1F3F7)
    val stripBorder = if (previewDarkBg) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.05f)
    val barFg = if (previewDarkBg) Color(0xFFFFFFFF) else Color(SignalAndWifiDrawableRenderer.DARK_ICON_COLOR)

    val outerShape = remember { HyperGoSquircleShape(16.dp) }
    val stripShape = remember { HyperGoSquircleShape(11.dp) }

    @Composable
    fun PreviewInnerBody() {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isMiuix) {
                MiuixText(
                    text = title,
                    modifier = Modifier.weight(1f, fill = false),
                    fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            } else {
                Text(
                    text = title,
                    modifier = Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (config.islandAlwaysOn) {
                    val islandDimText = "${config.islandAlwaysOnWidthDp}×${config.islandAlwaysOnHeightDp} dp"
                    if (isMiuix) {
                        MiuixText(
                            text = keepValueOrder(islandDimText),
                            style = MiuixTheme.textStyles.footnote1.merge(TabularNumStyle),
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    } else {
                        Text(
                            text = keepValueOrder(islandDimText),
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumStyle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                val toggleText = if (previewDarkBg) stringResource(R.string.light_background) else stringResource(R.string.dark_background)
                val toggleMod = Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { previewDarkBg = !previewDarkBg }
                    )
                    .padding(horizontal = 4.dp, vertical = 2.dp)

                if (isMiuix) {
                    MiuixText(
                        text = toggleText,
                        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.primary,
                        modifier = toggleMod
                    )
                } else {
                    Text(
                        text = toggleText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = toggleMod
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        StatusBarLayoutDirection {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(stripShape)
                    .background(stripBg)
                    .border(0.5.dp, stripBorder, stripShape)
            ) {
                val stripWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(300f)
                val scale = (stripWidthPx / physicalScreenWidthPx.toFloat()).coerceIn(0.45f, 1.0f)
                // Whole-row size / offset, same as StatusBarRowLayoutStrategy on the device: each block is
                // scaled around its outer edge and shifted, on top of the per-icon sizes inside it.
                val rowScale = config.rowScale.coerceIn(0.6f, 1.4f)
                val rowOffsetPx = with(density) { config.rowOffsetYDp.coerceIn(-8f, 8f).dp.toPx() } * scale
                val stripHeightPx = (realStatusBarHeightPx * scale).coerceAtLeast(with(density) { 30.dp.toPx() })
                val stripHeightDp = with(density) { stripHeightPx.toDp() }

                val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                val startMarginDp = if (isRtl) config.rowRightMarginDp else config.rowLeftMarginDp
                val endMarginDp = if (isRtl) config.rowLeftMarginDp else config.rowRightMarginDp
                val startPadDp = if (config.clockEnabled && config.clockPaddingStartDp >= 0) 14f + config.clockPaddingStartDp else 18f
                val physPadStartPx = with(density) { (startPadDp + startMarginDp).coerceAtLeast(0f).dp.toPx() }
                val physPadEndPx = with(density) { (18f + endMarginDp).coerceAtLeast(12f).dp.toPx() }
                val scaledPadStartDp = with(density) { (physPadStartPx * scale).toDp() }
                val scaledPadEndDp = with(density) { (physPadEndPx * scale).toDp() }

                // Compute exact center cutout / Always-On Dynamic Island bounds in scaled px
                val physHoleW = if (cutoutBounds != null && cutoutBounds.width() > 0) {
                    cutoutBounds.width().toFloat()
                } else {
                    with(density) { 24.dp.toPx() }
                }
                val physHoleCenterX = if (cutoutBounds != null && cutoutBounds.width() > 0) {
                    cutoutBounds.exactCenterX()
                } else {
                    physicalScreenWidthPx / 2f
                }
                val physHoleCenterY = if (cutoutBounds != null && cutoutBounds.height() > 0) {
                    cutoutBounds.exactCenterY().coerceIn(physHoleW * 0.45f, realStatusBarHeightPx - physHoleW * 0.45f)
                } else {
                    realStatusBarHeightPx / 2f
                }

                val physPillW = with(density) { config.islandAlwaysOnWidthDp.dp.toPx() }
                val physPillH = with(density) { config.islandAlwaysOnHeightDp.dp.toPx() }
                val physPillOffY = with(density) { config.islandAlwaysOnTopMarginDp.dp.toPx() }

                val centerSpanHalfPx = if (config.islandAlwaysOn) {
                    (physPillW * 0.5f + with(density) { 6.dp.toPx() }) * scale
                } else {
                    (physHoleW * 0.5f + with(density) { 6.dp.toPx() }) * scale
                }

                val centerXScaled = (physHoleCenterX * scale).coerceIn(stripWidthPx * 0.35f, stripWidthPx * 0.65f)
                val leftMaxWidthDp = with(density) {
                    (centerXScaled - centerSpanHalfPx - physPadStartPx * scale).coerceAtLeast(36f).toDp()
                }
                val rightMaxWidthDp = with(density) {
                    (stripWidthPx - (centerXScaled + centerSpanHalfPx) - physPadEndPx * scale).coerceAtLeast(48f).toDp()
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(stripHeightDp)
                ) {
                    // Top-line battery style along the very top edge of the status bar
                    if (BatteryVisualStyle.fromCode(config.batteryStyleStatusBar) == BatteryVisualStyle.TOP_LINE) {
                        val lineColor = if (now.battery.isCharging) Color(0xFF2EE05B) else Color(0xFF2468F2)
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val lineH = (with(density) { 2.dp.toPx() } * scale).coerceAtLeast(2f)
                            val progW = size.width * (now.battery.level / 100f).coerceIn(0.05f, 1f)
                            drawRect(color = lineColor, topLeft = Offset.Zero, size = Size(progW, lineH))
                        }
                    }

                    // Left cluster: True Clock + optional Left Container slots
                    if (!config.dualRowEnabled) Row(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = scaledPadStartDp)
                            .graphicsLayer {
                                scaleX = rowScale
                                scaleY = rowScale
                                translationY = rowOffsetPx
                                transformOrigin = TransformOrigin(0f, 0.5f)
                            }
                            .width(leftMaxWidthDp)
                            .clipToBounds(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(with(density) { (4.dp.toPx() * scale).toDp() })
                    ) {
                        StartIcons(config, now, barFg, scale)
                    }

                    // Center 1:1 Cutout or Always-On Dynamic Island
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        if (config.islandAlwaysOn) {
                            val w = physPillW * scale
                            val h = physPillH * scale
                            val cx = centerXScaled
                            val cy = (physHoleCenterY + physPillOffY) * scale
                            val clampedTop = (cy - h / 2f).coerceIn(1f, (size.height - h - 1f).coerceAtLeast(1f))
                            val rx = h / 2f

                            drawRoundRect(
                                color = Color(0xFF050608),
                                topLeft = Offset(cx - w / 2f, clampedTop),
                                size = Size(w, h),
                                cornerRadius = CornerRadius(rx, rx)
                            )
                            if (previewDarkBg) {
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.14f),
                                    topLeft = Offset(cx - w / 2f, clampedTop),
                                    size = Size(w, h),
                                    cornerRadius = CornerRadius(rx, rx),
                                    style = Stroke(width = 1f)
                                )
                            }
                            // Subtle front camera lens glint inside capsule
                            val lensR = (physHoleW * 0.22f * scale).coerceIn(2.2f, h * 0.28f)
                            drawCircle(
                                color = Color(0xFF141B29),
                                radius = lensR,
                                center = Offset(cx, clampedTop + h / 2f)
                            )
                        } else {
                            val r = (physHoleW * 0.5f * scale).coerceAtLeast(4f)
                            val cy = (physHoleCenterY * scale).coerceIn(r + 1f, (size.height - r - 1f).coerceAtLeast(r + 1f))
                            drawCircle(
                                color = Color(0xFF07080B),
                                radius = r,
                                center = Offset(centerXScaled, cy)
                            )
                            if (previewDarkBg) {
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.14f),
                                    radius = r,
                                    center = Offset(centerXScaled, cy),
                                    style = Stroke(width = 0.8f)
                                )
                            }
                        }
                    }

                    // Next to the icon that is as high as both rows
                    val highIconDp = if (config.isFusedIconHigh) {
                        val style = config.fusedIconStyle
                        ((FusedIconStyle.TWO_ROW_HEIGHT_DP * style.size / 100f * style.aspect + config.dualRowItemGapDp) * scale).dp
                    } else {
                        0.dp
                    }
                    if (config.isFusedIconHigh) {
                        HighFusedIcon(
                            config, fusedStateOf(now, config), barFg, scale,
                            Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = scaledPadEndDp)
                                .graphicsLayer { translationY = rowOffsetPx }
                        )
                    }
                    if (config.dualRowEnabled) {
                        for (zone in RowZone.entries) {
                            DualRowZone(
                                config = config,
                                zone = zone,
                                now = now,
                                color = barFg,
                                scale = scale,
                                secondLineFrom = { space ->
                                    if (secondRowWidth == 0) 0 else NotificationLines.indent(
                                        contentFrom = with(density) { (config.dualRowBottomInsetDp.dp.toPx() * scale).roundToInt() },
                                        contentWidth = secondRowWidth * rowScale * config.dualRowBottomScale,
                                        gap = with(density) { (4.dp.toPx() * scale).roundToInt() },
                                        iconsFrom = with(density) { leftMaxWidthDp.roundToPx() } - space,
                                        iconsScale = rowScale * config.dualRowTopScale
                                    )
                                },
                                modifier = Modifier
                                    .align(if (zone.isLeft) Alignment.CenterStart else Alignment.CenterEnd)
                                    .padding(
                                        start = if (zone.isLeft) scaledPadStartDp else 0.dp,
                                        end = if (zone.isLeft) 0.dp else scaledPadEndDp + highIconDp
                                    )
                                    .graphicsLayer {
                                        val size = rowScale * if (zone.isTop) config.dualRowTopScale else config.dualRowBottomScale
                                        scaleX = size
                                        scaleY = size
                                        val half = config.dualRowDistanceDp.dp.toPx() * scale / 2f
                                        translationY = rowOffsetPx + if (zone.isTop) -half else half
                                        val inset = if (zone.isTop) 0f else config.dualRowBottomInsetDp.dp.toPx() * scale
                                        translationX = if (zone.isLeft) inset else -inset
                                        transformOrigin = TransformOrigin(if (zone.isLeft) 0f else 1f, 0.5f)
                                    }
                                    .widthIn(max = if (zone.isLeft) leftMaxWidthDp else (rightMaxWidthDp - highIconDp).coerceAtLeast(1.dp))
                                    .clipAtSides()
                                    .onSizeChanged { if (zone == RowZone.BOTTOM_LEFT) secondRowWidth = it.width }
                            )
                        }
                    }

                    // Right cluster: Strictly ordered system status icons + NetSpeed + Signal/Wi-Fi + Battery Detail + Battery
                    if (!config.dualRowEnabled) Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = scaledPadEndDp)
                            .graphicsLayer {
                                scaleX = rowScale
                                scaleY = rowScale
                                translationY = rowOffsetPx
                                transformOrigin = TransformOrigin(1f, 0.5f)
                            }
                            .width(rightMaxWidthDp)
                            .clipToBounds(),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        EndRow(spacing = 3.5.dp * scale) { EndIcons(config, now, barFg, scale) }
                    }
                }
            }
        }
    }

    if (isMiuix) {
        MiuixCard(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            insideMargin = PaddingValues(12.dp)
        ) {
            PreviewInnerBody()
        }
    } else {
        M3Card(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = outerShape,
            colors = M3CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
            ) {
                PreviewInnerBody()
            }
        }
    }
}

// ============================================================================
// 7. Internal Sub-Renderers for 1:1 Strip (Clock, Mobile 5G, Wi-Fi, Battery Detail)
// ============================================================================

@Composable
private fun ScaledSlotBox(
    scale: Float,
    content: @Composable () -> Unit
) {
    Layout(content = content) { measurables, constraints ->
        // The content may emit nothing, e.g. network speed hidden by "hide when slow": take no space.
        val measurable = measurables.firstOrNull() ?: return@Layout layout(0, 0) {}
        val placeable = measurable.measure(
            Constraints(
                minWidth = 0,
                maxWidth = Constraints.Infinity,
                minHeight = 0,
                maxHeight = Constraints.Infinity
            )
        )
        val w = (placeable.width * scale).roundToInt().coerceAtLeast(1).coerceAtMost(constraints.maxWidth)
        val h = (placeable.height * scale).roundToInt().coerceAtLeast(1).coerceAtMost(constraints.maxHeight)
        layout(w, h) {
            placeable.placeWithLayer(
                x = ((w - placeable.width) / 2f).roundToInt(),
                y = ((h - placeable.height) / 2f).roundToInt()
            ) {
                scaleX = scale
                scaleY = scale
            }
        }
    }
}

/** One zone of the two-row layout, in the order of its items. */
@Composable
private fun DualRowZone(
    config: StatusBarConfig,
    zone: RowZone,
    now: StatusBarNow,
    color: Color,
    scale: Float,
    modifier: Modifier,
    secondLineFrom: (Int) -> Int = { 0 }
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val nowMillis = now.millis
    val remoteVer = now.remoteVer
    val snapshot = now.battery
    val layout = config.shownRowLayout
    val typeface = remember(config.fontEnabled, config.fontMode, config.fontWeightClock, remoteVer) {
        PreviewAssetCache.resolveGlobalTypeface(config, config.fontWeightClock, 560, remoteVer)
    }
    // Otherwise one icon stands for all that are not placed on their own.
    val others = if (now.scene.isAboutIcons) now.icons - RowItem.ICON_SLOTS.toSet() else listOf("alarm_clock")
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(with(density) { (config.dualRowItemGapDp.dp.toPx() * scale).toDp() })
    ) {
        val items = layout.items(zone).flatMap { item ->
            when {
                item !is RowItem.Icon -> listOf(item)
                item.slot == RowItem.Icon.OTHERS -> others.map { RowItem.Icon(it) }
                else -> listOf(item).filter { it.slot in now.icons }
            }
        }
        // The text goes with the battery, and in its zone it can stand before some of the icons.
        val shownIcons = items.filterIsInstance<RowItem.Icon>()
        val showDetail = config.showsBatteryDetail(BatteryDetailPlace.BEFORE_BATTERY) && zone.isTop && !config.isFusedIconHigh &&
            RowItem.Battery in items
        val detailBefore = shownIcons.getOrNull(SystemIconExtras.placeAmong(shownIcons.map { it.slot }, config.slotsAfterBatteryDetail))
            ?: RowItem.Battery
        for (item in items) {
            if (showDetail && item == detailBefore) TrueBatteryDetailLabel(config, snapshot, color, scale, remoteVer)
            when (item) {
                RowItem.Clock -> {
                    if (zone == RowZone.TOP_LEFT) {
                        TrueClockCanvas(config, nowMillis, color, scale, remoteVer)
                    } else {
                        val text = remember(config) { clockText(config, DateFormat.is24HourFormat(context)) }
                        SegmentTextPreview(text, nowMillis, color, scale, typeface)
                    }
                    if (config.showsBatteryDetail(BatteryDetailPlace.AFTER_CLOCK)) {
                        TrueBatteryDetailLabel(config, snapshot, color, scale, remoteVer)
                    }
                }

                is RowItem.Text -> SegmentTextPreview(remember(layout, item) { layout.text(item) }, nowMillis, color, scale, typeface)

                RowItem.Notifications -> if (now.notifications != null) {
                    NotificationIcons(config, now.notifications, color, scale, secondLineFrom)
                } else repeat(3) { index ->
                    Box(
                        Modifier
                            .size(with(density) { (15.dp.toPx() * scale).toDp() })
                            .clip(RoundedCornerShape(30))
                            .background(SAMPLE_NOTIFICATION_COLORS[index])
                    )
                }

                RowItem.Battery -> if (!config.isFusedIconHigh) {
                    val style = BatteryVisualStyle.fromCode(config.batteryStyleStatusBar)
                    if (config.fusedIconEnabled) {
                        val state = FusedIconState(
                            level = snapshot.level, isCharging = snapshot.isCharging,
                            wifi = if (now.showWifi) 4 else null, fiveGa = config.fiveGa
                        ).withSims(config)
                        FusedIconPreview(config.fusedIconStyle, state, color, (FusedIconStyle.HEIGHT_DP * config.fusedIconStyle.size / 100f * scale).dp)
                    } else if (style != BatteryVisualStyle.HIDDEN && style != BatteryVisualStyle.TOP_LINE) {
                        ScaledSlotBox(scale = scale) {
                            TrueBatteryStyleIcon(styleCode = config.batteryStyleStatusBar, color = color, config = config, isCharging = snapshot.isCharging)
                        }
                    }
                    if (config.showsBatteryDetail(BatteryDetailPlace.AFTER_BATTERY) && zone.isTop) {
                        TrueBatteryDetailLabel(config, snapshot, color, scale, remoteVer)
                    }
                }

                is RowItem.Icon -> StatusSlot(item.slot, config, now, color, scale)
            }
        }
    }
}

private val SAMPLE_NOTIFICATION_COLORS = listOf(Color(0xFF34C759), Color(0xFF3482FF), Color(0xFFFF9500))

@Composable
private fun TrueClockCanvas(
    config: StatusBarConfig,
    nowMillis: Long,
    color: Color,
    scale: Float,
    remoteVer: Int
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val is24 = remember(context) { DateFormat.is24HourFormat(context) }
    val clockLocale = remember(context) { AppLanguage.systemLocale(context) }

    val formatted = remember(
        nowMillis,
        is24,
        config.clockEnabled,
        config.clockGeekMode,
        config.clockPatternStatusBar,
        config.clockShowSeconds,
        config.clockLeadingZero,
        config.clockShowAmPm
    ) {
        config.statusBarTime(is24, Date(nowMillis), clockLocale)
    }

    val clockTf = remember(config.fontEnabled, config.fontMode, config.fontWeightClock, remoteVer) {
        PreviewAssetCache.resolveGlobalTypeface(
            config = config,
            targetWeight = config.fontWeightClock,
            fallbackWeight = 560,
            remoteVer = remoteVer
        )
    }

    if (config.clockEnabled && config.clockSegmentsEnabled && config.clockSegmentText.segments.isNotEmpty()) {
        SegmentTextPreview(config.clockSegmentText, nowMillis, color, scale, clockTf)
        return
    }

    val lines = remember(formatted) { formatted.split('\n').take(2) }
    val multiline = lines.size > 1
    val baseSp = when {
        config.clockEnabled && config.clockCustomSizeSp >= 1f -> config.clockCustomSizeSp
        multiline -> 9.8f
        else -> 13.6f
    }

    val paint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.SUBPIXEL_TEXT_FLAG)
    }

    val padEndPx = if (config.clockEnabled && config.clockPaddingEndDp >= 0) {
        with(density) { config.clockPaddingEndDp.dp.toPx() * scale }
    } else {
        0f
    }

    val (wDp, hDp) = with(density) {
        paint.typeface = clockTf
        paint.textSize = baseSp.sp.toPx() * scale
        paint.fontFeatureSettings = if (!config.clockEnabled || config.clockFixedWidth) "tnum" else null

        val maxLineW = lines.maxOfOrNull { line ->
            val measureTarget = if (!multiline && (!config.clockEnabled || config.clockFixedWidth)) {
                line.replace(Regex("[0-9]"), "8")
            } else {
                line
            }
            paint.measureText(measureTarget)
        } ?: 24f
        val fm = paint.fontMetrics
        val lineH = fm.descent - fm.ascent
        val totalH = if (multiline) {
            lineH * (1f + config.clockLineSpacing.coerceIn(0.6f, 1.8f))
        } else {
            lineH
        }
        (maxLineW + padEndPx + 2f).toDp() to (totalH + 2f).toDp()
    }

    Canvas(modifier = Modifier.size(width = wDp, height = hDp)) {
        paint.typeface = clockTf
        paint.textSize = with(density) { baseSp.sp.toPx() * scale }
        paint.color = color.toArgb()
        paint.fontFeatureSettings = if (!config.clockEnabled || config.clockFixedWidth) "tnum" else null

        val contentW = (size.width - padEndPx).coerceAtLeast(1f)
        val fm = paint.fontMetrics
        val lineH = fm.descent - fm.ascent

        drawIntoCanvas { c ->
            val nc = c.nativeCanvas
            if (!multiline) {
                paint.textAlign = AndroidPaint.Align.LEFT
                val base = (size.height - lineH) / 2f - fm.ascent
                nc.drawText(lines[0], 0f, base, paint)
            } else {
                val mult = config.clockLineSpacing.coerceIn(0.6f, 1.8f)
                val step = lineH * mult
                val totalH = lineH + step
                val topY = (size.height - totalH) / 2f
                val align = if (config.clockEnabled) config.clockAlignMode else 0
                val anchorX = when (align) {
                    1 -> {
                        paint.textAlign = AndroidPaint.Align.CENTER
                        contentW / 2f
                    }
                    2 -> {
                        paint.textAlign = AndroidPaint.Align.RIGHT
                        contentW
                    }
                    else -> {
                        paint.textAlign = AndroidPaint.Align.LEFT
                        0f
                    }
                }
                nc.drawText(lines[0], anchorX, topY - fm.ascent, paint)
                nc.drawText(lines[1], anchorX, topY + step - fm.ascent, paint)
            }
        }
    }
}

@Composable
private fun TrueStatusBarWifiCluster(
    config: StatusBarConfig,
    color: Color,
    scale: Float
) {
    val density = LocalDensity.current
    val padS = if (config.wifiPaddingStartDp >= 0) {
        with(density) { (config.wifiPaddingStartDp.dp.toPx() * scale).toDp() }
    } else {
        0.dp
    }
    val padE = if (config.wifiPaddingEndDp >= 0) {
        with(density) { (config.wifiPaddingEndDp.dp.toPx() * scale).toDp() }
    } else {
        0.dp
    }

    val stdLabel = remember(config.wifiStandardMode, config.wifiStandardCustomMap) {
        when (config.wifiStandardMode) {
            1 -> "7"
            3 -> parseWifiCustomMapLabel(config.wifiStandardCustomMap, 7)
            else -> null
        }
    }

    Row(
        modifier = Modifier.padding(start = padS, end = padE),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(contentAlignment = Alignment.TopStart) {
            ScaledSlotBox(scale = scale) {
                TrueWifiStyleIcon(
                    styleCode = config.wifiCustomIconStyle,
                    color = color,
                    config = config
                )
            }
            if (!stdLabel.isNullOrBlank()) {
                Text(
                    text = stdLabel,
                    fontSize = (6.8f * scale).sp,
                    fontWeight = FontWeight.Bold,
                    color = color,
                    lineHeight = (7.2f * scale).sp
                )
            }
        }
    }
}

private fun parseWifiCustomMapLabel(raw: String, gen: Int): String {
    for (entry in raw.split(",")) {
        val parts = entry.split(":")
        if (parts.size == 2 && parts[0].trim().toIntOrNull() == gen) {
            return parts[1].trim()
        }
    }
    return gen.toString()
}

@Composable
private fun TrueStatusBarMobileCluster(
    config: StatusBarConfig,
    color: Color,
    scale: Float,
    remoteVer: Int,
    allowMobileType: Boolean
) {
    val density = LocalDensity.current
    val dualSimVisible = !config.mobileOnlyDataSim && !config.mobileHideSim1 && !config.mobileHideSim2
    val showStandaloneType = allowMobileType && (
        (!config.stackedSignalEnabled && config.mobileStandaloneType != 2) ||
            (config.stackedSignalEnabled && config.stackedSignalShowLargeType)
        )

    val typeText = remember(config.mobileCustomTypeEnabled, config.mobileCustomTypeNames, config.fiveGa.enabled) {
        resolve5GLabel(config)
    }

    @Composable
    fun TypeBadge() {
        val (tf, scaleX) = remember(
            config.mobileTypeFontMode,
            config.mobileTypeFontWeight,
            config.mobileTypeWidthScale,
            config.fontEnabled,
            config.fontMode,
            config.fontWeightMobileType,
            remoteVer
        ) {
            PreviewAssetCache.resolveMobileTypeStyle(config, remoteVer)
        }
        val paint = remember {
            AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.SUBPIXEL_TEXT_FLAG)
        }
        val sizeSp = if (config.mobileTypeSizeSp >= 6f) config.mobileTypeSizeSp else 10.2f
        val offYDp = if (config.stackedSignalEnabled && config.stackedSignalShowLargeType) {
            config.mobileTypeOffsetYDp + config.stackedSignalLargeTypeOffsetY
        } else {
            config.mobileTypeOffsetYDp
        }

        val (wDp, hDp) = with(density) {
            paint.typeface = tf
            paint.textScaleX = scaleX
            paint.textSize = sizeSp.sp.toPx() * scale
            val w = config.fiveGa.measure(typeText, paint) + 2f
            val fm = paint.fontMetrics
            val h = (fm.descent - fm.ascent) + abs(offYDp.dp.toPx() * scale) * 2f + 2f
            w.toDp() to h.toDp()
        }

        Canvas(modifier = Modifier.size(width = wDp, height = hDp)) {
            paint.typeface = tf
            paint.textScaleX = scaleX
            paint.textSize = with(density) { sizeSp.sp.toPx() * scale }
            paint.color = color.toArgb()
            val fm = paint.fontMetrics
            val offPx = with(density) { offYDp.dp.toPx() * scale }
            val base = (size.height - (fm.descent - fm.ascent)) / 2f - fm.ascent + offPx
            drawIntoCanvas { c ->
                config.fiveGa.draw(c.nativeCanvas, typeText, 0f, base, paint)
            }
        }
    }

    @Composable
    fun BarsUnit() {
        val styleCode = if (config.stackedSignalEnabled) {
            config.stackedSignalStyle
        } else {
            SignalIconStyle.HYPEROS3.code
        }
        val effectiveCfg = if (config.stackedSignalEnabled) {
            if (allowMobileType) config else config.copy(stackedSignalShowSmallType = false)
        } else {
            config.copy(stackedSignalScale = 1.0f, stackedSignalShowSmallType = false)
        }
        ScaledSlotBox(scale = scale) {
            TrueSignalStyleIcon(
                styleCode = styleCode,
                color = color,
                stacked = config.stackedSignalEnabled && dualSimVisible,
                config = effectiveCfg
            )
        }
    }

    // Stock HyperOS 4 default (!mobileSwapTypeSignal): 5G on left, signal bars on right (5G ::::);
    // when mobileSwapTypeSignal == true ("网络类型移至信号右侧"), 5G moves to the right of signal bars (:::: 5G)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(with(density) { (1.5.dp.toPx() * scale).toDp() })
    ) {
        if (showStandaloneType && !config.mobileSwapTypeSignal) {
            TypeBadge()
        }
        BarsUnit()
        if (showStandaloneType && config.mobileSwapTypeSignal) {
            TypeBadge()
        }
    }
}

private fun StatusBarConfig.showsBatteryDetail(place: BatteryDetailPlace) = batteryDetailEnabled && batteryDetailPlace == place

@Composable
private fun TrueBatteryDetailLabel(
    config: StatusBarConfig,
    snapshot: RealBatterySnapshot,
    color: Color,
    scale: Float,
    remoteVer: Int
) {
    if (config.batteryDetailChargingOnly && !snapshot.isCharging) return

    val currentMa = when (config.batteryDetailCurrentRatio) {
        1 -> snapshot.rawCurrentNow.toFloat()
        2 -> snapshot.rawCurrentNow / 1000f
        else -> if (abs(snapshot.rawCurrentNow) > 20_000) snapshot.rawCurrentNow / 1000f else snapshot.rawCurrentNow.toFloat()
    }
    val displayMa = if (config.batteryDetailPositiveCurrent) abs(currentMa) else currentMa
    val watts = abs(currentMa) * snapshot.voltageV / 1000f

    val parts = buildList {
        if (config.batteryDetailShowCurrent) {
            val u = if (config.batteryDetailHideUnit) "" else "mA"
            add("${displayMa.toInt()}$u")
        }
        if (config.batteryDetailShowPower) {
            val u = if (config.batteryDetailHideUnit) "" else "W"
            add("%.1f%s".format(Locale.US, watts, u))
        }
        if (config.batteryDetailShowTemp && snapshot.tempC.isFinite()) {
            val u = if (config.batteryDetailHideUnit) "" else "℃"
            val t = if (config.batteryDetailDecimalTemp) {
                "%.1f".format(Locale.US, snapshot.tempC)
            } else {
                "${snapshot.tempC.toInt()}"
            }
            add("$t$u")
        }
    }.let { if (config.batteryDetailReverse) it.reversed() else it }

    if (parts.isEmpty()) return

    val lines = if (config.batteryDetailDualRow && parts.size >= 2) {
        val split = (parts.size + 1) / 2
        listOf(parts.take(split).joinToString(" "), parts.drop(split).joinToString(" "))
    } else {
        listOf(parts.joinToString(" "))
    }

    val density = LocalDensity.current
    val tf = remember(
        config.fontEnabled,
        config.fontMode,
        config.fontWeightBattery,
        config.fontWeightNetSpeed,
        config.fontWeightClock,
        config.batteryDetailBold,
        remoteVer
    ) {
        val explicitWeight = when {
            config.fontWeightBattery >= 100 -> config.fontWeightBattery
            config.fontWeightNetSpeed >= 100 -> config.fontWeightNetSpeed
            config.fontWeightClock >= 100 -> config.fontWeightClock
            else -> 0
        }
        if (config.fontEnabled && (explicitWeight >= 100 || config.fontMode != 0)) {
            PreviewAssetCache.resolveGlobalTypeface(
                config,
                if (explicitWeight >= 100) explicitWeight else if (config.batteryDetailBold) 700 else 630,
                630,
                remoteVer
            )
        } else {
            PreviewAssetCache.resolveGlobalTypeface(
                config = null,
                targetWeight = 0,
                fallbackWeight = if (config.batteryDetailBold) 700 else 630,
                remoteVer = remoteVer
            )
        }
    }
    val paint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.SUBPIXEL_TEXT_FLAG).apply {
            textAlign = AndroidPaint.Align.CENTER
        }
    }
    val textSp = config.batteryDetailTextSizeSp.coerceIn(6.5f, 14f)

    val (wDp, hDp) = with(density) {
        paint.typeface = tf
        paint.textSize = textSp.sp.toPx() * scale
        paint.fontFeatureSettings = if (config.batteryDetailFixedWidth) "tnum" else null
        val maxW = (lines.maxOf { paint.measureText(it) } + 3.dp.toPx() * scale).toDp()
        val fm = paint.fontMetrics
        val lh = fm.descent - fm.ascent
        val h = (if (lines.size > 1) lh * 1.78f else lh + 2f).toDp()
        maxW to h
    }

    Canvas(modifier = Modifier.size(width = wDp, height = hDp)) {
        paint.typeface = tf
        paint.textSize = with(density) { textSp.sp.toPx() * scale }
        paint.color = color.toArgb()
        paint.fontFeatureSettings = if (config.batteryDetailFixedWidth) "tnum" else null
        val fm = paint.fontMetrics
        val lh = fm.descent - fm.ascent
        val cx = size.width / 2f
        drawIntoCanvas { c ->
            val nc = c.nativeCanvas
            if (lines.size == 1) {
                nc.drawText(lines[0], cx, (size.height - lh) / 2f - fm.ascent, paint)
            } else {
                val step = lh * 0.86f
                val top = (size.height - (lh + step)) / 2f
                nc.drawText(lines[0], cx, top - fm.ascent, paint)
                nc.drawText(lines[1], cx, top + step - fm.ascent, paint)
            }
        }
    }
}

@Composable
private fun TrueSystemStatusSlotIcon(
    slot: String,
    color: Color,
    scale: Float
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val nativeDr = remember(context, slot) { PreviewAssetCache.loadNativeSlotDrawable(context, slot) }
    val sizeDp = with(density) { (14.dp.toPx() * scale).toDp().coerceAtLeast(9.dp) }

    if (nativeDr != null) {
        Canvas(modifier = Modifier.size(sizeDp)) {
            val iw = nativeDr.intrinsicWidth.takeIf { it > 0 }?.toFloat() ?: size.width
            val ih = nativeDr.intrinsicHeight.takeIf { it > 0 }?.toFloat() ?: size.height
            val fit = min(size.width / iw, size.height / ih)
            val dw = (iw * fit).roundToInt().coerceAtLeast(1)
            val dh = (ih * fit).roundToInt().coerceAtLeast(1)
            val l = ((size.width - dw) / 2f).roundToInt()
            val t = ((size.height - dh) / 2f).roundToInt()
            nativeDr.setTint(color.toArgb())
            nativeDr.setBounds(l, t, l + dw, t + dh)
            drawIntoCanvas { c -> nativeDr.draw(c.nativeCanvas) }
        }
    } else {
        val vec = when (slot) {
            "alarm_clock" -> Icons.Rounded.Alarm
            "zen" -> Icons.Rounded.NotificationsOff
            "volume" -> Icons.AutoMirrored.Rounded.VolumeOff
            "location" -> Icons.Rounded.LocationOn
            "bluetooth", "bluetooth_handsfree_battery" -> Icons.Rounded.Bluetooth
            "headset", "wireless_headset" -> Icons.Rounded.Headset
            "nfc" -> Icons.Rounded.Nfc
            "vpn" -> Icons.Rounded.VpnKey
            "hotspot" -> Icons.Rounded.WifiTethering
            "airplane" -> Icons.Rounded.AirplanemodeActive
            else -> null
        } ?: return

        Icon(
            imageVector = vec,
            contentDescription = null,
            tint = color.copy(alpha = 0.90f),
            modifier = Modifier.size(sizeDp)
        )
    }
}

/** A stable sample, even on Wi-Fi or when a user's current mapping has no 5GA text. */
@Composable
internal fun FiveGaPreview(config: StatusBarConfig) {
    val remoteVer by RemoteFiles.version.collectAsState()
    val ink = LocalHyperGoColors.current.primaryText
    val paint = remember(config.mobileTypeFontMode, config.mobileTypeFontWeight, config.mobileTypeWidthScale,
        config.fontEnabled, config.fontWeightMobileType, config.fontMode, remoteVer) {
        val (font, width) = PreviewAssetCache.resolveMobileTypeStyle(config, remoteVer)
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = font
            textScaleX = width
            textAlign = AndroidPaint.Align.CENTER
        }
    }
    Canvas(Modifier.fillMaxWidth().height(72.dp)) {
        paint.color = ink.toArgb()
        paint.textSize = 38.dp.toPx()
        val base = (size.height - paint.ascent() - paint.descent()) / 2f
        drawIntoCanvas { config.fiveGa.draw(it.nativeCanvas, "5GA", size.width / 2f, base, paint) }
    }
}

private fun resolve5GLabel(config: StatusBarConfig): String {
    if (config.fiveGa.enabled) {
        if (!config.mobileCustomTypeEnabled) return "5GA"
        config.mobileCustomTypeNames.getOrNull(12)?.takeIf(config.fiveGa::matches)?.let { return it }
    }
    return if (config.mobileCustomTypeEnabled) {
        config.mobileCustomTypeNames.getOrNull(10)?.ifBlank { "5G" } ?: "5G"
    } else {
        "5G"
    }
}
