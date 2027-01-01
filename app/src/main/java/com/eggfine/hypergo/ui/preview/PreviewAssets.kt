package com.eggfine.hypergo.ui.preview

import android.content.Context
import android.content.res.Resources
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import com.eggfine.hypergo.data.RemoteFiles
import com.eggfine.hypergo.hook.core.MobileTypeFontStyle
import com.eggfine.hypergo.hook.core.PrefKeys
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.typefaceOf
import com.eggfine.hypergo.hook.rules.systemui.statusbar.StatusIconRules
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.roundToInt

// What the preview takes from the phone to look like the real status bar: the pictures of System UI and the fonts.

internal object PreviewAssetCache {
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
