package com.eggfine.hypergo.hook.core

import android.content.SharedPreferences
import androidx.annotation.StringRes
import com.eggfine.hypergo.R
import kotlin.math.abs

/**
 * Shared preference keys & Remote File names synchronized between App (libxposed/service)
 * and hooked SystemUI processes (XposedModule.getRemotePreferences / openRemoteFile).
 */
object PrefKeys {
    const val REMOTE_PREFS_GROUP = "hypergo_prefs"
    const val MODULE_ENABLED = "module_enabled"
    const val DEBUG_LOG_ENABLED = "debug_log_enabled"

    // Remote File names (no path separators per libxposed API 102 contract)
    const val REMOTE_FILE_CUSTOM_FONT = "sb_custom_font.ttf"
    const val REMOTE_FILE_MOBILE_TYPE_FONT = "sb_mobile_type_font.ttf"
    const val REMOTE_FILE_SIGNAL_SINGLE_SVG = "sb_signal_single.svg"
    const val REMOTE_FILE_SIGNAL_STACKED_SVG = "sb_signal_stacked.svg"
    const val REMOTE_FILE_WIFI_SVG = "sb_wifi_custom.svg"

    /** How the motor goes along with the ringtones of Flyme. */
    const val REMOTE_FILE_RINGS = "flyme_rings.txt"

    /** The same for its sounds of notifications. */
    const val REMOTE_FILE_TONES = "flyme_tones.txt"

    /** The pictures of Flyme's control centre. */
    const val REMOTE_FILE_PANEL = "flyme_panel.zip"

    /** The icons that Flyme has for the status bar. */
    const val REMOTE_FILE_GLYPHS = "flyme_glyphs.zip"

    // Settings have their keys where they are stored, in `stored()` of each config. These are also used elsewhere.
    const val SHADE_CLOCK_SCALE = "sb_shade_clock_scale"
    const val CENTER_SHADE_CLOCK_SCALE = "sb_center_shade_clock_scale" // only from versions without the one above
    const val BATTERY_DETAIL_BEFORE_ICON = "sb_bat_detail_before_icon" // slot, or empty for the battery
    const val BATTERY_DETAIL_ICONS_AFTER = "sb_bat_detail_icons_after" // 0..12, only from versions without the one above
    const val HIDDEN_STATUS_BAR_ICONS = "sb_icon_hide_sb" // slots
    const val HIDDEN_CONTROL_CENTER_ICONS = "sb_icon_hide_cc" // slots
    const val MOBILE_HIDE_NO_SIM = "sb_mobile_hide_no_sim" // only from versions where the lists of hidden icons did not have it
    const val GESTURE_SINGLE_TAP_ACTION = "sb_gesture_single" // KeyAction.statusCode, or 0 and KeyTrigger.STATUS_TAP.key
    const val GESTURE_DOUBLE_TAP_ACTION = "sb_gesture_double" // KeyAction.statusCode, or 0 and KeyTrigger.STATUS_DOUBLE_TAP.key
}

enum class BatteryTempSource(val code: Int, @StringRes val labelRes: Int) {
    BATTERY(0, R.string.temp_source_battery),
    VIRTUAL_SKIN(1, R.string.temp_source_virtual_skin),
    CPU_MAX(2, R.string.temp_source_cpu_max),
    GPU(3, R.string.temp_source_gpu);

    companion object {
        fun fromCode(code: Int): BatteryTempSource = entries.firstOrNull { it.code == code } ?: BATTERY
    }
}

/** Where the status bar shows the hardware info, in reading order. */
enum class BatteryDetailPlace(@StringRes val labelRes: Int) {
    AFTER_BATTERY(R.string.right_of_battery),
    BEFORE_BATTERY(R.string.left_of_battery),
    AFTER_CLOCK(R.string.right_of_clock)
}

enum class BatteryVisualStyle(val code: Int, @StringRes val labelRes: Int) {
    DEFAULT(0, R.string.system_default),
    ICON_ONLY(1, R.string.battery_style_icon_only),
    PERCENT_INSIDE(2, R.string.battery_style_percent_inside),
    PERCENT_OUTSIDE(3, R.string.battery_style_percent_outside),
    TEXT_ONLY(4, R.string.battery_style_number_only),
    TOP_LINE(5, R.string.battery_style_top_line),
    HIDDEN(6, R.string.battery_style_hidden);

    // What the system shows by itself can be any of them.
    val hasNumberInside: Boolean get() = this == DEFAULT || this == PERCENT_INSIDE
    val hasNumberOutside: Boolean get() = this == DEFAULT || this == PERCENT_OUTSIDE || this == TEXT_ONLY
    val hasIconAndNumber: Boolean get() = this == DEFAULT || this == PERCENT_OUTSIDE

    companion object {
        fun fromCode(code: Int): BatteryVisualStyle = entries.firstOrNull { it.code == code } ?: DEFAULT
    }
}

enum class SignalIconStyle(val code: Int, @StringRes val labelRes: Int) {
    HYPEROS3(0, R.string.hyperos_3_rounded_capsule),
    IOS26(1, R.string.ios_26_classic_bars),
    IOS27(2, R.string.ios_27_slim_capsule),
    CUSTOM_SVG(3, R.string.custom_svg_import);

    companion object {
        fun fromCode(code: Int): SignalIconStyle = entries.firstOrNull { it.code == code } ?: HYPEROS3
    }
}

enum class MobileTypeFontStyle(val code: Int, @StringRes val labelRes: Int) {
    DEFAULT(0, R.string.system_default),
    MI_SANS(1, R.string.misans_variable),
    MI_SANS_CONDENSED(2, R.string.misans_condensed),
    ROBOTO_FLEX(3, R.string.roboto_flex_similar_sf_pro),
    MI_SANS_ROUNDED(4, R.string.misans_rounded),
    CUSTOM_FILE(5, R.string.custom_font_file);

    companion object {
        fun fromCode(code: Int): MobileTypeFontStyle = entries.firstOrNull { it.code == code } ?: DEFAULT
    }
}

/** With the font of the network type at the stacked signal: a narrow one, unless another is chosen. */
internal fun StatusBarConfig.withStackedTypeFont(): StatusBarConfig {
    if (mobileTypeFontMode != MobileTypeFontStyle.DEFAULT.code) return this
    val narrow = if (stackedSignalCondensedFont == 1) MobileTypeFontStyle.ROBOTO_FLEX else MobileTypeFontStyle.MI_SANS_CONDENSED
    return copy(mobileTypeFontMode = narrow.code)
}

enum class WifiIconStyle(val code: Int, @StringRes val labelRes: Int) {
    DEFAULT(0, R.string.system_default),
    HYPEROS2(1, R.string.hyperos_2_classic_arcs),
    HYPEROS3(2, R.string.hyperos_3_solid_fan),
    IOS26(3, R.string.ios_26_compact_arcs),
    IOS27(4, R.string.ios_27_soft_arcs),
    CUSTOM_SVG(5, R.string.custom_svg_import);

    companion object {
        fun fromCode(code: Int): WifiIconStyle = entries.firstOrNull { it.code == code } ?: DEFAULT
    }
}

enum class NetworkSpeedStyle(val code: Int, @StringRes val labelRes: Int) {
    DEFAULT(0, R.string.system_default),
    SINGLE_LINE(1, R.string.single_line_value_plus_unit),
    DUAL_ROW(2, R.string.two_lines_value_above_unit),
    SEPARATED(3, R.string.separate_upload_download),
    ARROW(4, R.string.arrows),
    FILLED_TRIANGLE(5, R.string.filled_triangles),
    OUTLINE_TRIANGLE(6, R.string.outlined_triangles);

    companion object {
        fun fromCode(code: Int): NetworkSpeedStyle = entries.firstOrNull { it.code == code } ?: DEFAULT
    }
}

/**
 * Built-in catalog of HyperOS 4 status bar icon slots (verified against MiuiIconManagerUtils).
 */
data class IconSlotSpec(
    val slot: String,
    @StringRes val labelRes: Int,
    @StringRes val categoryRes: Int
)

object StatusBarCatalog {
    val defaultMobileTypeNames: List<String> = listOf(
        "G",      // 0: GPRS / 2G
        "E",      // 1: EDGE
        "2G",     // 2: 2G
        "3G",     // 3: 3G
        "H",      // 4: HSDPA/HSUPA
        "H+",     // 5: HSPA+
        "4G",     // 6: LTE
        "4G+",    // 7: LTE CA
        "LTE",    // 8: LTE alt
        "LTE+",   // 9: LTE+ alt
        "5G",     // 10: 5G NR
        "5G+",    // 11: 5G+ / NR CA
        "5GA",    // 12: 5G-Advanced
        "5Ge",    // 13: 5Ge
        "4.5G"    // 14: 4.5G
    )

    val mobileTypeLabels: List<String> = listOf(
        "0 - GPRS (G)",
        "1 - EDGE (E)",
        "2 - 2G",
        "3 - 3G",
        "4 - HSPA (H)",
        "5 - HSPA+ (H+)",
        "6 - 4G",
        "7 - 4G+",
        "8 - LTE",
        "9 - LTE+",
        "10 - 5G",
        "11 - 5G+",
        "12 - 5G-A (5GA)",
        "13 - 5Ge",
        "14 - 4.5G"
    )

    val allIconSlots: List<IconSlotSpec> = listOf(
        IconSlotSpec("wifi", R.string.wifi_icon, R.string.network_and_connectivity),
        IconSlotSpec("mobile", R.string.mobile_signal, R.string.network_and_connectivity),
        IconSlotSpec("no_sim", R.string.no_sim_card, R.string.network_and_connectivity),
        IconSlotSpec("network_speed", R.string.network_speed, R.string.network_and_connectivity),
        IconSlotSpec("hotspot", R.string.personal_hotspot, R.string.network_and_connectivity),
        IconSlotSpec("vpn", R.string.vpn_key, R.string.network_and_connectivity),
        IconSlotSpec("airplane", R.string.airplane_mode, R.string.network_and_connectivity),
        IconSlotSpec("data_saver", R.string.data_saver, R.string.network_and_connectivity),
        IconSlotSpec("bluetooth", R.string.bluetooth, R.string.peripherals_and_audio),
        IconSlotSpec("bluetooth_handsfree_battery", R.string.bluetooth_device_battery, R.string.peripherals_and_audio),
        IconSlotSpec("headset", R.string.wired_headset, R.string.peripherals_and_audio),
        IconSlotSpec("wireless_headset", R.string.wireless_headset, R.string.peripherals_and_audio),
        IconSlotSpec("nfc", R.string.nfc, R.string.peripherals_and_audio),
        IconSlotSpec("handle_battery", R.string.camera_grip_battery, R.string.peripherals_and_audio),
        IconSlotSpec("location", R.string.location_services, R.string.system_status),
        IconSlotSpec("alarm_clock", R.string.alarm, R.string.system_status),
        IconSlotSpec("volume", R.string.silent_vibrate, R.string.system_status),
        IconSlotSpec("zen", R.string.do_not_disturb, R.string.system_status),
        IconSlotSpec("second_space", R.string.second_space, R.string.system_status),
        IconSlotSpec("camera", R.string.camera_privacy_indicator, R.string.system_status),
        IconSlotSpec("phone", R.string.linked_phone, R.string.hyperconnect_devices),
        IconSlotSpec("pad", R.string.linked_tablet, R.string.hyperconnect_devices),
        IconSlotSpec("pc", R.string.linked_computer, R.string.hyperconnect_devices),
        IconSlotSpec("tv", R.string.linked_tv, R.string.hyperconnect_devices),
        IconSlotSpec("car", R.string.linked_car, R.string.hyperconnect_devices),
        IconSlotSpec("sound_box", R.string.linked_speaker, R.string.hyperconnect_devices),
        IconSlotSpec("stereo", R.string.linked_stereo, R.string.hyperconnect_devices),
        IconSlotSpec("glasses", R.string.linked_glasses, R.string.hyperconnect_devices),
        IconSlotSpec("dist_compute", R.string.linked_distributed_computing, R.string.hyperconnect_devices)
    )

    val defaultIconOrder: List<String> = listOf(
        "network_speed",
        "alarm_clock",
        "zen",
        "volume",
        "location",
        "bluetooth",
        "bluetooth_handsfree_battery",
        "headset",
        "wireless_headset",
        "nfc",
        "vpn",
        "hotspot",
        "data_saver",
        "second_space",
        "airplane",
        "wifi",
        "mobile",
        "no_sim"
    )

    /** `config_statusBarIcons` of System UI, from the start to the end. The same in HyperOS 4.0.6 and 4.0.10. */
    val systemIconOrder: List<String> = listOf(
        "handle", "network_speed", "mute", "micphone", "headset", "mikey", "privacy_mode", "nfc", "gps", "missed_call",
        "managed_profile", "second_space", "ime", "cast", "location", "stealth", "tty", "alarm_clock", "vpn", "ethernet",
        "handle_battery", "bluetooth", "bluetooth_handsfree_battery", "hotspot", "sound_box_group", "stereo",
        "sound_box_screen", "sound_box", "wireless_headset", "zen", "volume", "dist_compute", "camera", "glasses", "car", "tv",
        "pc", "pad", "phone", "hd", "airplane", "mobile", "demo_mobile", "no_sim", "wifi", "demo_wifi"
    )

    /** `MiuiIconManagerUtils.CONTROL_CENTER_BLOCK_LIST` as far as it is in [allIconSlots]. The same in HyperOS 4.0.6 and 4.0.10. */
    val neverInControlCenter: Set<String> =
        setOf("car", "tv", "pc", "pad", "phone", "sound_box", "stereo", "glasses", "camera", "wireless_headset")

    /** What the hardware info can be put left of. Other icons are rare, or the system never shows them at the top right. */
    val batteryDetailIcons: List<String> = listOf(
        "network_speed", "location", "alarm_clock", "vpn", "bluetooth", "hotspot", "wireless_headset", "zen", "volume",
        "airplane", "mobile", "wifi"
    )

    /** The name of one of [batteryDetailIcons], or of the battery for none. */
    @StringRes
    fun labelOfBatteryDetailIcon(slot: String): Int = allIconSlots.firstOrNull { it.slot == slot }?.labelRes ?: R.string.battery

    val defaultCompoundPriority: List<String> = listOf(
        "zen",
        "volume",
        "alarm_clock",
        "location"
    )

    /** Icons that can move to the left side, in the order the page lists them. */
    val leftContainerSlotLabels: List<Pair<String, Int>> = listOf(
        "alarm_clock" to R.string.alarm,
        "zen" to R.string.do_not_disturb,
        "volume" to R.string.silent_vibrate,
        "location" to R.string.location,
        "bluetooth" to R.string.bluetooth,
        "bluetooth_handsfree_battery" to R.string.bluetooth_battery,
        "headset" to R.string.wired_headset,
        "wireless_headset" to R.string.wireless_headset,
        "nfc" to R.string.nfc,
        "vpn" to R.string.vpn,
        "hotspot" to R.string.hotspot,
        "airplane" to R.string.airplane_mode,
        "network_speed" to R.string.network_speed
    )

    val compoundSlotLabels: Map<String, Int> = mapOf(
        "zen" to R.string.do_not_disturb,
        "volume" to R.string.silent_vibrate,
        "alarm_clock" to R.string.alarm,
        "location" to R.string.location
    )
}

/**
 * Immutable snapshot of ALL Module 1 (Status Bar) preferences.
 * Used identically on both App UI side and hooked SystemUI process side.
 */
data class StatusBarConfig(
    // 1.1 Clock & Font
    val centerShadeClock: Boolean = false,
    val centerShadeClockScale: Float = 1f,
    val centerShadeDatePattern: String = "",
    val clockEnabled: Boolean = false,
    val clockGeekMode: Boolean = false,
    val clockShowSeconds: Boolean = false,
    val clockLeadingZero: Boolean = false,
    val clockShowAmPm: Boolean = false,
    val clockFixedWidth: Boolean = true,
    val clockDisableAnim: Boolean = false,
    val clockFixColor: Boolean = false,
    val clockHidePadDate: Boolean = false,
    val clockPatternStatusBar: String = "",
    val clockPatternBig: String = "",
    val clockPatternDate: String = "",
    val clockPatternLandscape: String = "",
    val clockPatternCcDate: String = "",
    val clockCustomSizeSp: Float = 0f,
    val clockPaddingStartDp: Int = -1,
    val clockPaddingEndDp: Int = -1,
    val clockLineSpacing: Float = 1.0f,
    val clockAlignMode: Int = 0,
    /** Segments of the status bar clock; they replace its pattern, size and line settings. */
    val clockSegmentsEnabled: Boolean = false,
    val clockSegments: String = DEFAULT_CLOCK_SEGMENTS,

    val fileRevision: Int = 0,
    val fontEnabled: Boolean = false,
    val fontMode: Int = 0, // 0=default, 1=MiSansVF, 2=custom remote font
    val fontWeightClock: Int = 0,
    val fontWeightDate: Int = 0,
    val fontWeightBigClock: Int = 0,
    val fontWeightCcDate: Int = 0,
    val fontWeightCarrier: Int = 0,
    val fontWeightMobileType: Int = 0,
    val fontWeightBattery: Int = 0,
    val fontWeightNetSpeed: Int = 0,

    // 1.2 Mobile & 5G
    val mobileHideSim1: Boolean = false,
    val mobileHideSim2: Boolean = false,
    val mobileHideOnWifi: Boolean = false,
    val mobileOnlyDataSim: Boolean = false,
    val mobileRealSignalLevel: Boolean = false,
    val mobileCustomTypeEnabled: Boolean = false,
    val mobileCustomTypeNames: List<String> = StatusBarCatalog.defaultMobileTypeNames,
    val mobileStandaloneType: Int = 0, // 0=default, 1=force on, 2=force off
    val mobileTypeFontMode: Int = MobileTypeFontStyle.DEFAULT.code,
    val mobileTypeFontWeight: Int = 0, // 0=default(650), else 100..900
    val mobileTypeWidthScale: Float = 1.0f, // 0.70..1.20
    val fiveGa: FiveGaStyle = FiveGaStyle(),
    val mobileTypeSizeSp: Float = 0f,
    val mobileTypeOffsetYDp: Float = 0f,
    val mobileSwapTypeSignal: Boolean = false,
    val mobileHideType: Boolean = false,
    val mobileHideTypeOnWifi: Boolean = false,
    val mobileHideActivity: Boolean = false,
    val mobileHideRoam: Boolean = false,
    val mobileHideSmallRoam: Boolean = false,
    val mobileDisableGlobalRoam: Boolean = false,
    val mobileHideVolte: Boolean = false,
    val mobileHideVolteNoService: Boolean = false,
    val mobileHideVowifi: Boolean = false,
    val mobileHideHd: Boolean = false,

    // 1.2b Stacked Signal
    val stackedSignalEnabled: Boolean = false,
    val stackedSignalStyle: Int = SignalIconStyle.HYPEROS3.code,
    val stackedSignalScale: Float = 1.0f,
    val stackedSignalFgAlpha: Float = 1.0f,
    val stackedSignalBgAlpha: Float = 0.35f,
    val stackedSignalErrAlpha: Float = 0.55f,
    val stackedSignalShowSmallType: Boolean = true,
    val stackedSignalShowLargeType: Boolean = false,
    val stackedSignalLargeTypeOffsetY: Float = 0f,
    val stackedSignalCondensedFont: Int = 0, // 0=MiSans, 1=SFPro
    val stackedSignalHideDisconnected: Boolean = false,
    val stackedSignalHideOnWifi: Boolean = false,

    // 1.3a WLAN
    val wifiStandardMode: Int = 0, // 0=default, 1=always show, 2=hide, 3=custom
    val wifiStandardCustomMap: String = "4:4,5:5,6:6,7:7",
    val wifiHideActivity: Boolean = false,
    val wifiActivityRight: Boolean = false,
    val wifiHideUnavailable: Boolean = false,
    val wifiPaddingStartDp: Int = -1,
    val wifiPaddingEndDp: Int = -1,
    val wifiSwapMobile: Boolean = false,
    val wifiCustomIconStyle: Int = WifiIconStyle.DEFAULT.code,
    val wifiCustomIconScale: Float = 1.0f,

    // 1.3b Battery Style & Detail
    val batteryStyleStatusBar: Int = BatteryVisualStyle.DEFAULT.code,
    val batteryStyleControlCenter: Int = BatteryVisualStyle.DEFAULT.code,
    val batteryHideChargingIcon: Boolean = false,
    val batterySwapIconPercent: Boolean = false,
    val batteryPercentSizeSp: Float = 0f,
    val batteryInsideSizeSp: Float = 0f,
    val batteryIconScale: Float = 1.0f,
    val batteryIconScaleWithInsideText: Boolean = true,
    val batteryMarkMode: Int = 0, // 0=default, 1=matchDigit, 2=hide
    val batteryMarkOffsetYDp: Float = 0f,
    val batteryPaddingStartDp: Int = -1,
    val batteryPaddingEndDp: Int = -1,

    val batteryDetailEnabled: Boolean = false,
    val batteryDetailShowTemp: Boolean = true,
    val batteryDetailTempSource: Int = BatteryTempSource.BATTERY.code,
    val batteryDetailShowCurrent: Boolean = true,
    val batteryDetailShowPower: Boolean = true,
    val batteryDetailChargingOnly: Boolean = false,
    val batteryDetailDualRow: Boolean = true,
    val batteryDetailLeftSide: Boolean = false,
    /** On the other side of the status bar. [batteryDetailLeftSide] keeps its meaning wherever there is no clock. */
    val batteryDetailAfterClock: Boolean = false,
    /** On the left side: the slot of the icon that the text stands before, or empty for right next to the battery. */
    val batteryDetailBeforeIcon: String = "",
    val batteryDetailReverse: Boolean = false,
    val batteryDetailPositiveCurrent: Boolean = true,
    val batteryDetailCurrentRatio: Int = 0, // 0=auto, 1=raw(mA), 2=/1000(uA)
    val batteryDetailDecimalTemp: Boolean = true,
    val batteryDetailHideUnit: Boolean = false,
    val batteryDetailRefreshSec: Int = 2,
    val batteryDetailTextSizeSp: Float = 8.0f,
    val batteryDetailBold: Boolean = false,
    val batteryDetailFixedWidth: Boolean = true,

    // 1.3c Network Speed
    val netSpeedEnabled: Boolean = false,
    val netSpeedStyle: Int = NetworkSpeedStyle.DEFAULT.code,
    val netSpeedUnitStyle: Int = 0, // 0=default, 1=K, 2=KB, 3=KB/s, 4=hide
    val netSpeedRefreshSec: Int = 2,
    val netSpeedScale: Float = 1.0f,
    val netSpeedAutoHide: Boolean = false,
    val netSpeedHideThresholdKb: Int = 10,
    val netSpeedSwapIcon: Boolean = false,
    val netSpeedAlignMode: Int = 1, // 0=left, 1=center (as HyperOS does), 2=right

    // 1.4 Icon Tuner, Order, Left Container, Compound, Notifications, Island, Gestures, Sampling
    val ignoreSysIconHide: Boolean = false,
    val hiddenStatusBarSlots: Set<String> = emptySet(),
    val hiddenControlCenterSlots: Set<String> = emptySet(),
    val alarmPreRingHours: Int = 0,
    val iconCustomOrderEnabled: Boolean = false,
    val iconCustomOrder: List<String> = StatusBarCatalog.defaultIconOrder,
    val iconAutoMoveInvisible: Boolean = false,

    val leftContainerEnabled: Boolean = false,
    val leftContainerUnlockedOnly: Boolean = false,
    val leftContainerSlots: Set<String> = setOf("alarm_clock", "zen", "volume"),
    val leftContainerBlockSlots: Set<String> = emptySet(),

    val compoundIconEnabled: Boolean = false,
    val compoundIconPriority: List<String> = StatusBarCatalog.defaultCompoundPriority,

    val notifMaxIcons: Int = 0, // 0=default, 1..10
    val notifTwoLines: Boolean = false,
    /** Size of the icons in two lines. */
    val notifIconScale: Float = 0.78f,
    /** The one-coloured icons that apps draw for the status bar, instead of their app icons. */
    val notifPlainIcons: Boolean = false,
    /** Icons in one colour, those of Flyme and all others redrawn in its manner. Needs Flyme's, and wins over [notifPlainIcons]. */
    val notifGlyphs: Boolean = false,
    /** Whether a good icon of the app itself is kept, rather than drawn anew from its launcher icon. */
    val notifGlyphOwnFirst: Boolean = true,
    /** Packages that keep the icon of the system. */
    val notifGlyphSkip: String = "",

    /** Scale of the whole collapsed status bar row; per-icon sizes are applied inside it. */
    val rowScale: Float = 1.0f, // 0.6..1.4
    /** Vertical offset of the whole collapsed status bar row, in dp; positive moves down. */
    val rowOffsetYDp: Float = 0f, // -8..8
    /** Change to the space between the row and the edge of the screen, in dp; negative values move towards the edge. */
    val rowLeftMarginDp: Float = 0f, // -24..24
    val rowRightMarginDp: Float = 0f, // -24..24

    val dualRowEnabled: Boolean = false,
    /** See [DualRowLayout.encode]; blank means the first preset. */
    val dualRowLayoutCode: String = "",
    val dualRowTopScale: Float = 1.0f, // 0.6..1.2
    val dualRowBottomScale: Float = 1.0f, // 0.6..1.2
    val dualRowDistanceDp: Float = DEFAULT_DUAL_ROW_DISTANCE_DP, // 12..28
    val dualRowItemGapDp: Float = 4f, // 0..12
    val dualRowBottomInsetDp: Float = 0f, // 0..32

    /** One icon for battery, Wi-Fi and signal in the place of the battery. */
    val fusedIconEnabled: Boolean = false,
    /** See [FusedIconStyle.encode]; blank means the first preset. */
    val fusedIconCode: String = "",
    /** With two rows, the icon is as high as both. */
    val fusedInTwoRows: Boolean = true,
    /** Hides the icons of the system whose content it shows. */
    val fusedHidesOriginals: Boolean = true,

    val islandUnlockWhitelist: Boolean = false,
    val islandUnlockMediaMiniWindow: Boolean = false,
    val hideStrongToast: Boolean = false,
    val islandAlwaysOn: Boolean = false,
    val islandAlwaysOnWidthDp: Int = 118,
    val islandAlwaysOnHeightDp: Int = 28,
    val islandAlwaysOnTopMarginDp: Int = 0,
    /** Bounces and vibrates when the idle island is touched. */
    val islandTapFeedback: Boolean = true,

    val gestureSingleTap: KeyShortcut = KeyShortcut(),
    val gestureDoubleTap: KeyShortcut = KeyShortcut(),

    val regionSamplingMode: Int = 0 // 0=default, 1=forceOn, 2=forceOff
) {
    /** Only decoded when it is needed, and once per config. */
    val dualRowLayout: DualRowLayout by lazy(LazyThreadSafetyMode.PUBLICATION) {
        if (dualRowLayoutCode.isBlank()) DualRowPreset.TIME_AND_NOTIFICATIONS.layout else DualRowLayout.decode(dualRowLayoutCode)
    }

    /** [dualRowLayout] with what other settings put into a place of its own. */
    val shownRowLayout: DualRowLayout by lazy(LazyThreadSafetyMode.PUBLICATION) {
        var layout = dualRowLayout
        // Notifications in two lines take up both rows next to the clock, the high icon those at the other end.
        if (notifTwoLines) layout = layout.moved(RowItem.Notifications, RowZone.TOP_LEFT, Int.MAX_VALUE)
        if (isFusedIconHigh) layout = layout.moved(RowItem.Battery, RowZone.TOP_RIGHT, Int.MAX_VALUE)
        layout
    }

    val isFusedIconHigh: Boolean get() = fusedIconEnabled && dualRowEnabled && fusedInTwoRows

    val fusedIconStyle: FusedIconStyle by lazy(LazyThreadSafetyMode.PUBLICATION) {
        if (fusedIconCode.isBlank()) FusedIconStyle() else FusedIconStyle.decode(fusedIconCode)
    }

    /** Status icons that are part of the icon. */
    val slotsInFusedIcon: Set<String>
        get() = if (!fusedIconEnabled || !fusedHidesOriginals) emptySet() else buildSet {
            if (fusedIconStyle.showsWifi) add("wifi")
            if (fusedIconStyle.showsSignal) add("mobile")
        }

    /**
     * The weight of the network type, 0 for the default. It used to be set together with the other fonts as well, and that
     * value still counts as long as there is no other.
     */
    val typeFontWeight: Int
        get() = if (mobileTypeFontWeight >= 100) mobileTypeFontWeight else if (fontEnabled) fontWeightMobileType else 0

    /** Whether the network type is drawn with a font of ours at all. Turning on the status bar font alone does not change it. */
    val typeFontIsOurs: Boolean
        get() = mobileTypeFontMode != MobileTypeFontStyle.DEFAULT.code || typeFontWeight >= 100 || abs(mobileTypeWidthScale - 1f) >= 0.01f

    /** The default is only the default without the older value. */
    fun withTypeFontWeight(weight: Int): StatusBarConfig =
        copy(mobileTypeFontWeight = weight, fontWeightMobileType = if (weight < 100) 0 else fontWeightMobileType)

    /** Hides the icon for no SIM card in the status bar and in Control Center, or shows it in both. */
    fun withNoSimHidden(isHidden: Boolean): StatusBarConfig {
        fun Set<String>.changed() = if (isHidden) this + NO_SIM else this - NO_SIM
        return copy(hiddenStatusBarSlots = hiddenStatusBarSlots.changed(), hiddenControlCenterSlots = hiddenControlCenterSlots.changed())
    }

    /** The name of the place that hides the icon for no SIM card while the other one shows it; `null` if both do the same. */
    val onlyPlaceHidingNoSim: Int?
        get() {
            val inStatusBar = NO_SIM in hiddenStatusBarSlots
            return when {
                inStatusBar == NO_SIM in hiddenControlCenterSlots -> null
                inStatusBar -> R.string.icon_place_status_bar
                else -> R.string.icon_place_control_center
            }
        }

    /** Whether the battery is like that in the status bar or in Control Center, which share the sizes. */
    fun hasBattery(feature: BatteryVisualStyle.() -> Boolean): Boolean =
        listOf(batteryStyleStatusBar, batteryStyleControlCenter).any { BatteryVisualStyle.fromCode(it).feature() }

    val batteryDetailPlace: BatteryDetailPlace
        get() = when {
            batteryDetailAfterClock -> BatteryDetailPlace.AFTER_CLOCK
            batteryDetailLeftSide -> BatteryDetailPlace.BEFORE_BATTERY
            else -> BatteryDetailPlace.AFTER_BATTERY
        }

    fun withBatteryDetailPlace(place: BatteryDetailPlace): StatusBarConfig = copy(
        batteryDetailAfterClock = place == BatteryDetailPlace.AFTER_CLOCK,
        batteryDetailLeftSide = if (place == BatteryDetailPlace.AFTER_CLOCK) batteryDetailLeftSide else place == BatteryDetailPlace.BEFORE_BATTERY
    )

    /**
     * The slots that come after the text on the left side of the battery. It stands before the first of them that has an
     * icon to show, so it keeps its place while the chosen one is away. Without any, it is next to the battery.
     */
    val slotsAfterBatteryDetail: List<String> get() = iconPlaces.dropWhile { it != batteryDetailBeforeIcon }

    /**
     * For what older versions stored: [count] icons between the text and the battery, whichever were there. Only Wi-Fi and the
     * mobile signal nearly always are, and with two SIM cards the signal is there twice, which makes up 1 to 3. More than 10 icons
     * do not fit, so from there on the text was before all of them. What is between cannot be told, so it goes next to the battery.
     */
    private fun withIconsAfterBatteryDetail(count: Int): StatusBarConfig {
        val icon = when (count) {
            in 1..3 -> iconPlaces.filter { it in STEADY_ICONS && isAtTopRight(it) }.asReversed().getOrNull(minOf(count, 2) - 1)
            in 10..Int.MAX_VALUE -> iconPlaces.first { it in StatusBarCatalog.batteryDetailIcons }
            else -> null
        }
        return if (icon == null) this else copy(batteryDetailBeforeIcon = icon)
    }

    private fun isAtTopRight(slot: String): Boolean = slot !in hiddenStatusBarSlots && slot !in slotsInFusedIcon &&
        (!dualRowEnabled || slot in dualRowLayout.iconSlots(RowZone.TOP_RIGHT))

    /** Whether the clock of the status bar has a style of its own. */
    val hasClockStyle: Boolean get() = clockEnabled && clockSegmentsEnabled

    /** An empty style leaves the clock to the other settings. */
    val showsClockSegments: Boolean get() = hasClockStyle && clockSegmentText.segments.isNotEmpty()

    /**
     * Turns the style of the clock on or off. It starts with what the clock shows anyway, so that turning
     * it on changes nothing by itself.
     */
    fun withClockStyle(isOn: Boolean, is24Hour: Boolean): StatusBarConfig {
        if (!isOn) return copy(clockSegmentsEnabled = false)
        return copy(
            clockEnabled = true,
            clockSegmentsEnabled = true,
            clockSegments = if (clockSegments == DEFAULT_CLOCK_SEGMENTS) plainClock(is24Hour) else clockSegments
        )
    }

    private fun plainClock(is24Hour: Boolean): String {
        val pattern = clockPatternStatusBar.trim()
        if (clockEnabled && clockGeekMode && pattern.isNotEmpty() && '\n' !in pattern) {
            if (SegmentTokens.isPattern(pattern)) return SegmentTokens.inBraces(pattern)
        }
        val isPlain = !clockEnabled || clockGeekMode
        val hour = (if (is24Hour) "H" else "h").repeat(if (is24Hour || !isPlain && clockLeadingZero) 2 else 1)
        val seconds = if (!isPlain && clockShowSeconds) ":ss" else ""
        val period = if (!isPlain && clockShowAmPm && !is24Hour) "a " else ""
        return "{$period$hour:mm$seconds}"
    }

    val clockSegmentText: SegmentText by lazy(LazyThreadSafetyMode.PUBLICATION) {
        SegmentCodec.decode(clockSegments).text
    }

    /** Whether anything has a colour of its own on a light background. */
    val hasColorsOnLight: Boolean by lazy(LazyThreadSafetyMode.PUBLICATION) {
        showsClockSegments && clockSegmentText.hasColorsOnLight || fusedIconEnabled && fusedIconStyle.hasColorsOnLight ||
            dualRowEnabled && shownRowLayout.texts.values.any { SegmentCodec.decode(it).text.hasColorsOnLight }
    }

    /** Status icons follow their order in the zones of the two-row layout, or the custom order. */
    val hasIconOrder: Boolean get() = iconCustomOrderEnabled || dualRowEnabled

    val effectiveIconOrder: List<String> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val base = if (iconCustomOrderEnabled) iconCustomOrder else StatusBarCatalog.defaultIconOrder
        if (!dualRowEnabled) return@lazy base
        val order = base.toMutableList()
        for (slot in RowItem.ICON_SLOTS) if (slot != RowItem.Icon.OTHERS && slot !in order) order += slot
        for (zone in RowZone.entries) {
            val slots = dualRowLayout.iconSlots(zone)
            val split = slots.indexOf(RowItem.Icon.OTHERS)
            val placed = slots - RowItem.Icon.OTHERS
            if (split < 0) {
                // Only the order among themselves matters.
                val positions = placed.map { order.indexOf(it) }.sorted()
                placed.forEachIndexed { i, slot -> order[positions[i]] = slot }
            } else {
                order.removeAll(placed)
                order.addAll(0, slots.take(split))
                order.addAll(slots.drop(split + 1))
            }
        }
        order
    }

    /**
     * All slots from the start to the end, whether or not they have an icon at the moment. `IconTunerAndOrderStrategy` sorts them
     * like this, except that it can also put those without an icon first.
     */
    val iconPlaces: List<String> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val chosen = if (hasIconOrder) effectiveIconOrder else emptyList()
        val order = (chosen + (StatusBarCatalog.systemIconOrder - chosen.toSet())).toMutableList()
        val wifi = order.indexOf("wifi")
        val mobile = order.indexOf("mobile")
        if (wifiSwapMobile && !dualRowEnabled) {
            order[wifi] = "mobile"
            order[mobile] = "wifi"
        }
        order
    }

    /** Whether the network speed takes two rows: a single line does not, nor does a value without its unit. */
    val netSpeedHasTwoRows: Boolean
        get() = when (NetworkSpeedStyle.fromCode(netSpeedStyle)) {
            NetworkSpeedStyle.SINGLE_LINE -> false
            NetworkSpeedStyle.DEFAULT, NetworkSpeedStyle.DUAL_ROW -> netSpeedUnitStyle != 4
            else -> true
        }

    /** Count of active feature groups for UI summary badges. */
    fun activeFeatureCount(): Int {
        var count = 0
        if (dualRowEnabled) count++
        if (fusedIconEnabled) count++
        if (changesShadeClock || clockEnabled || fontEnabled) count++
        if (mobileHideSim1 || mobileHideSim2 || mobileHideOnWifi || mobileOnlyDataSim || mobileRealSignalLevel ||
            mobileCustomTypeEnabled || fiveGa.enabled || mobileStandaloneType != 0 || mobileSwapTypeSignal ||
            mobileTypeFontMode != 0 || mobileTypeFontWeight >= 100 || mobileTypeSizeSp >= 1f ||
            mobileHideType || mobileHideTypeOnWifi || mobileHideActivity || mobileHideRoam || mobileHideSmallRoam ||
            mobileDisableGlobalRoam || mobileHideVolte || mobileHideVolteNoService ||
            mobileHideVowifi || mobileHideHd
        ) count++
        if (stackedSignalEnabled) count++
        if (abs(rowScale - 1.0f) >= 0.005f || abs(rowOffsetYDp) >= 0.05f || abs(rowLeftMarginDp) >= 0.05f || abs(rowRightMarginDp) >= 0.05f) count++
        if (wifiStandardMode != 0 || wifiHideActivity || wifiActivityRight || wifiHideUnavailable ||
            wifiSwapMobile || wifiCustomIconStyle != 0 || wifiPaddingStartDp >= 0 || wifiPaddingEndDp >= 0
        ) count++
        if (batteryStyleStatusBar != 0 || batteryStyleControlCenter != 0 || batteryHideChargingIcon ||
            batterySwapIconPercent || batteryPercentSizeSp > 0f || batteryInsideSizeSp > 0f ||
            abs(batteryIconScale - 1.0f) >= 0.005f ||
            batteryMarkMode != 0 || batteryDetailEnabled
        ) count++
        if (netSpeedEnabled) count++
        if (ignoreSysIconHide || hiddenStatusBarSlots.isNotEmpty() || hiddenControlCenterSlots.isNotEmpty() ||
            alarmPreRingHours > 0 || iconCustomOrderEnabled || notifMaxIcons > 0 || notifTwoLines || notifPlainIcons ||
            notifGlyphs
        ) count++
        if (leftContainerEnabled || compoundIconEnabled) count++
        if (islandUnlockWhitelist || islandUnlockMediaMiniWindow || hideStrongToast ||
            islandAlwaysOn ||
            gestureSingleTap.isSet || gestureDoubleTap.isSet || regionSamplingMode != 0
        ) count++
        return count
    }

    fun writeTo(editor: SharedPreferences.Editor) {
        stored(SettingWriter(editor))
        // It is in the lists of hidden icons now, and would hide the icon again after the user has shown it there.
        editor.remove(PrefKeys.MOBILE_HIDE_NO_SIM)
    }

    /** Every setting with its key and what it may be. */
    private fun stored(store: SettingStore) = copy(
        centerShadeClock = store.switch("sb_center_shade_clock", centerShadeClock),
        centerShadeClockScale = store.number(PrefKeys.SHADE_CLOCK_SCALE, centerShadeClockScale, SHADE_CLOCK_SCALES),
        centerShadeDatePattern = store.text("sb_center_shade_date_pattern", centerShadeDatePattern),
        clockEnabled = store.switch("sb_clock_enabled", clockEnabled),
        clockGeekMode = store.switch("sb_clock_geek_mode", clockGeekMode),
        clockShowSeconds = store.switch("sb_clock_show_seconds", clockShowSeconds),
        clockLeadingZero = store.switch("sb_clock_leading_zero", clockLeadingZero),
        clockShowAmPm = store.switch("sb_clock_show_am_pm", clockShowAmPm),
        clockFixedWidth = store.switch("sb_clock_fixed_width", clockFixedWidth),
        clockDisableAnim = store.switch("sb_clock_disable_anim", clockDisableAnim),
        clockFixColor = store.switch("sb_clock_fix_color", clockFixColor),
        clockHidePadDate = store.switch("sb_clock_hide_pad_date", clockHidePadDate),
        clockPatternStatusBar = store.text("sb_clock_pat_sb", clockPatternStatusBar),
        clockPatternBig = store.text("sb_clock_pat_big", clockPatternBig),
        clockPatternDate = store.text("sb_clock_pat_date", clockPatternDate),
        clockPatternLandscape = store.text("sb_clock_pat_land", clockPatternLandscape),
        clockPatternCcDate = store.text("sb_clock_pat_cc_date", clockPatternCcDate),
        clockCustomSizeSp = store.number("sb_clock_custom_size", clockCustomSizeSp, 0f..30f), // 0f = default, else sp
        clockPaddingStartDp = store.number("sb_clock_pad_start", clockPaddingStartDp, -1..32), // -1 = default, else dp
        clockPaddingEndDp = store.number("sb_clock_pad_end", clockPaddingEndDp, -1..32), // -1 = default, else dp
        clockLineSpacing = store.number("sb_clock_line_spacing", clockLineSpacing, 0.6f..2.0f),
        clockAlignMode = store.number("sb_clock_align_mode", clockAlignMode, 0..2), // 0=start, 1=center, 2=end
        clockSegmentsEnabled = store.switch("sb_clock_segments_en", clockSegmentsEnabled),
        clockSegments = store.text("sb_clock_segments", clockSegments), // SegmentCodec

        fileRevision = store.number("sb_file_revision", fileRevision),
        fontEnabled = store.switch("sb_font_enabled", fontEnabled),
        fontMode = store.number("sb_font_mode", fontMode, 0..2), // 0=system default, 1=MiSansVF, 2=custom remote font
        fontWeightClock = store.number("sb_fw_clock", fontWeightClock, 0..900), // 0=default, else 100..900
        fontWeightDate = store.number("sb_fw_date", fontWeightDate, 0..900),
        fontWeightBigClock = store.number("sb_fw_big_clock", fontWeightBigClock, 0..900),
        fontWeightCcDate = store.number("sb_fw_cc_date", fontWeightCcDate, 0..900),
        fontWeightCarrier = store.number("sb_fw_carrier", fontWeightCarrier, 0..900),
        fontWeightMobileType = store.number("sb_fw_mobile_type", fontWeightMobileType, 0..900),
        fontWeightBattery = store.number("sb_fw_battery", fontWeightBattery, 0..900),
        fontWeightNetSpeed = store.number("sb_fw_net_speed", fontWeightNetSpeed, 0..900),

        mobileHideSim1 = store.switch("sb_mobile_hide_sim1", mobileHideSim1),
        mobileHideSim2 = store.switch("sb_mobile_hide_sim2", mobileHideSim2),
        mobileHideOnWifi = store.switch("sb_mobile_hide_wifi", mobileHideOnWifi),
        mobileOnlyDataSim = store.switch("sb_mobile_only_data_sim", mobileOnlyDataSim),
        mobileRealSignalLevel = store.switch("sb_mobile_real_signal_level", mobileRealSignalLevel),
        mobileCustomTypeEnabled = store.switch("sb_mobile_custom_type_en", mobileCustomTypeEnabled),
        mobileCustomTypeNames = store.text("sb_mobile_custom_type_map", mobileCustomTypeNames, { it.joinToString("|") }, ::parseMobileTypes), // '|' joined 15 slots
        mobileStandaloneType = store.number("sb_mobile_standalone_type", mobileStandaloneType, 0..2), // 0=default, 1=force on, 2=force off
        mobileTypeFontMode = store.number("sb_mobile_type_font_mode", mobileTypeFontMode, 0..5), // MobileTypeFontStyle.code
        mobileTypeFontWeight = store.number("sb_mobile_type_font_weight", mobileTypeFontWeight, 0..900), // 0=default, else 100..900
        mobileTypeWidthScale = store.number("sb_mobile_type_width_scale", mobileTypeWidthScale, 0.65f..1.30f),
        fiveGa = fiveGa.run {
            FiveGaStyle(
                enabled = store.switch("sb_mobile_5ga_enabled", enabled),
                size = store.number("sb_mobile_5ga_size", size, FiveGaStyle.SIZE),
                width = store.number("sb_mobile_5ga_width", width, FiveGaStyle.WIDTH),
                lift = store.number("sb_mobile_5ga_lift", lift, FiveGaStyle.LIFT),
                spacing = store.number("sb_mobile_5ga_spacing", spacing, FiveGaStyle.SPACING)
            )
        },
        mobileTypeSizeSp = store.number("sb_mobile_type_size", mobileTypeSizeSp, 0f..22f), // 0f = default, else sp
        mobileTypeOffsetYDp = store.number("sb_mobile_type_offset_y", mobileTypeOffsetYDp, -6f..6f), // dp
        mobileSwapTypeSignal = store.switch("sb_mobile_swap_type_sig", mobileSwapTypeSignal),
        mobileHideType = store.switch("sb_mobile_hide_type", mobileHideType),
        mobileHideTypeOnWifi = store.switch(MOBILE_HIDE_TYPE_ON_WIFI, mobileHideTypeOnWifi),
        mobileHideActivity = store.switch("sb_mobile_hide_activity", mobileHideActivity),
        mobileHideRoam = store.switch("sb_mobile_hide_roam", mobileHideRoam),
        mobileHideSmallRoam = store.switch("sb_mobile_hide_small_roam", mobileHideSmallRoam),
        mobileDisableGlobalRoam = store.switch("sb_mobile_disable_global_roam", mobileDisableGlobalRoam),
        mobileHideVolte = store.switch("sb_mobile_hide_volte", mobileHideVolte),
        mobileHideVolteNoService = store.switch("sb_mobile_hide_volte_nosvc", mobileHideVolteNoService),
        mobileHideVowifi = store.switch("sb_mobile_hide_vowifi", mobileHideVowifi),
        mobileHideHd = store.switch("sb_mobile_hide_hd", mobileHideHd),

        stackedSignalEnabled = store.switch("sb_stacked_enabled", stackedSignalEnabled),
        stackedSignalStyle = store.number("sb_stacked_style", stackedSignalStyle, 0..3), // 0=HyperOS3, 1=iOS26, 2=iOS27, 3=CustomSVG
        stackedSignalScale = store.number("sb_stacked_scale", stackedSignalScale, 0.6f..1.5f),
        stackedSignalFgAlpha = store.number("sb_stacked_fg_alpha", stackedSignalFgAlpha, 0.2f..1.0f),
        stackedSignalBgAlpha = store.number("sb_stacked_bg_alpha", stackedSignalBgAlpha, 0.1f..0.9f),
        stackedSignalErrAlpha = store.number("sb_stacked_err_alpha", stackedSignalErrAlpha, 0.1f..1.0f),
        stackedSignalShowSmallType = store.switch("sb_stacked_small_type", stackedSignalShowSmallType),
        stackedSignalShowLargeType = store.switch("sb_stacked_large_type", stackedSignalShowLargeType),
        stackedSignalLargeTypeOffsetY = store.number("sb_stacked_large_off_y", stackedSignalLargeTypeOffsetY, -6f..6f),
        stackedSignalCondensedFont = store.number("sb_stacked_condensed_font", stackedSignalCondensedFont, 0..1), // 0=MiSans, 1=SFPro
        stackedSignalHideDisconnected = store.switch("sb_stacked_hide_disc", stackedSignalHideDisconnected),
        stackedSignalHideOnWifi = store.switch("sb_stacked_hide_wifi", stackedSignalHideOnWifi),

        wifiStandardMode = store.number("sb_wifi_std_mode", wifiStandardMode, 0..3), // 0=default, 1=always show, 2=hide, 3=custom
        wifiStandardCustomMap = store.text("sb_wifi_std_custom", wifiStandardCustomMap), // 4:4,5:5,6:6,7:7
        wifiHideActivity = store.switch("sb_wifi_hide_activity", wifiHideActivity),
        wifiActivityRight = store.switch("sb_wifi_activity_right", wifiActivityRight),
        wifiHideUnavailable = store.switch("sb_wifi_hide_unavail", wifiHideUnavailable),
        wifiPaddingStartDp = store.number("sb_wifi_pad_start", wifiPaddingStartDp, -1..24), // -1=default
        wifiPaddingEndDp = store.number("sb_wifi_pad_end", wifiPaddingEndDp, -1..24), // -1=default
        wifiSwapMobile = store.switch("sb_wifi_swap_mobile", wifiSwapMobile),
        wifiCustomIconStyle = store.number("sb_wifi_icon_style", wifiCustomIconStyle, 0..5), // 0=default, 1=HyperOS2, 2=HyperOS3, 3=iOS26, 4=iOS27, 5=CustomSVG
        wifiCustomIconScale = store.number("sb_wifi_icon_scale", wifiCustomIconScale, 0.6f..1.5f),

        batteryStyleStatusBar = store.number("sb_bat_style_sb", batteryStyleStatusBar, 0..6), // 0=default, 1=iconOnly, 2=inside, 3=outside, 4=textOnly, 5=topLine, 6=hidden
        batteryStyleControlCenter = store.number("sb_bat_style_cc", batteryStyleControlCenter, 0..6), // same 0..6
        batteryHideChargingIcon = store.switch("sb_bat_hide_charging", batteryHideChargingIcon),
        batterySwapIconPercent = store.switch("sb_bat_swap_icon_pct", batterySwapIconPercent),
        batteryPercentSizeSp = store.number("sb_bat_pct_size", batteryPercentSizeSp, 0f..24f), // 0f=default, else sp
        batteryInsideSizeSp = store.number("sb_bat_inside_size", batteryInsideSizeSp, 0f..20f), // 0f=default
        batteryIconScale = store.number("sb_bat_icon_scale", batteryIconScale, 0.6f..1.6f),
        batteryIconScaleWithInsideText = store.switch("sb_bat_icon_scale_inside_text", batteryIconScaleWithInsideText),
        batteryMarkMode = store.number("sb_bat_mark_mode", batteryMarkMode, 0..2), // 0=default, 1=matchDigit, 2=hide
        batteryMarkOffsetYDp = store.number("sb_bat_mark_offset_y", batteryMarkOffsetYDp, -6f..6f), // dp
        batteryPaddingStartDp = store.number("sb_bat_pad_start", batteryPaddingStartDp, -1..24), // -1=default
        batteryPaddingEndDp = store.number("sb_bat_pad_end", batteryPaddingEndDp, -1..24), // -1=default

        batteryDetailEnabled = store.switch("sb_bat_detail_en", batteryDetailEnabled),
        batteryDetailShowTemp = store.switch("sb_bat_detail_temp", batteryDetailShowTemp),
        batteryDetailTempSource = store.number("sb_bat_detail_temp_src", batteryDetailTempSource, 0..3), // 0=battery, 1=virtualSkin, 2=cpuMax, 3=gpu
        batteryDetailShowCurrent = store.switch("sb_bat_detail_curr", batteryDetailShowCurrent),
        batteryDetailShowPower = store.switch("sb_bat_detail_power", batteryDetailShowPower),
        batteryDetailChargingOnly = store.switch("sb_bat_detail_chg_only", batteryDetailChargingOnly),
        batteryDetailDualRow = store.switch("sb_bat_detail_dual_row", batteryDetailDualRow),
        batteryDetailLeftSide = store.switch("sb_bat_detail_left", batteryDetailLeftSide),
        batteryDetailAfterClock = store.switch("sb_bat_detail_clock", batteryDetailAfterClock),
        batteryDetailBeforeIcon = store.text(PrefKeys.BATTERY_DETAIL_BEFORE_ICON, batteryDetailBeforeIcon) { icon ->
            icon.takeIf { it in StatusBarCatalog.batteryDetailIcons }.orEmpty()
        },
        batteryDetailReverse = store.switch("sb_bat_detail_reverse", batteryDetailReverse),
        batteryDetailPositiveCurrent = store.switch("sb_bat_detail_pos_curr", batteryDetailPositiveCurrent),
        batteryDetailCurrentRatio = store.number("sb_bat_detail_curr_ratio", batteryDetailCurrentRatio, 0..2), // 0=auto, 1=mA, 2=uA(/1000)
        batteryDetailDecimalTemp = store.switch("sb_bat_detail_dec_temp", batteryDetailDecimalTemp),
        batteryDetailHideUnit = store.switch("sb_bat_detail_hide_unit", batteryDetailHideUnit),
        batteryDetailRefreshSec = store.number("sb_bat_detail_refresh", batteryDetailRefreshSec, 1..10),
        batteryDetailTextSizeSp = store.number("sb_bat_detail_size", batteryDetailTextSizeSp, 6f..16f), // sp
        batteryDetailBold = store.switch("sb_bat_detail_bold", batteryDetailBold),
        batteryDetailFixedWidth = store.switch("sb_bat_detail_fixed_w", batteryDetailFixedWidth),

        netSpeedEnabled = store.switch("sb_netspeed_en", netSpeedEnabled),
        netSpeedStyle = store.number("sb_netspeed_style", netSpeedStyle, 0..6), // 0=default, 1=singleLine, 2=dualRow, 3=separated, 4=arrow(↑↓), 5=filledTri(▲▼), 6=outlineTri(△▽)
        netSpeedUnitStyle = store.number("sb_netspeed_unit", netSpeedUnitStyle, 0..4), // 0=default(K/s), 1=short(K), 2=KB, 3=KB/s, 4=hideUnit
        netSpeedRefreshSec = store.number("sb_netspeed_refresh", netSpeedRefreshSec, 1..6),
        netSpeedScale = store.number("sb_netspeed_scale", netSpeedScale, 0.6f..1.5f),
        netSpeedAutoHide = store.switch("sb_netspeed_auto_hide", netSpeedAutoHide),
        netSpeedHideThresholdKb = store.number("sb_netspeed_threshold_kb", netSpeedHideThresholdKb, 0..MAX_NET_SPEED_THRESHOLD_KB),
        netSpeedSwapIcon = store.switch("sb_netspeed_swap_icon", netSpeedSwapIcon),
        netSpeedAlignMode = store.number("sb_netspeed_align_mode", netSpeedAlignMode, 0..2), // 0=left, 1=center, 2=right

        ignoreSysIconHide = store.switch("sb_ignore_sys_hide", ignoreSysIconHide),
        hiddenStatusBarSlots = store.names(PrefKeys.HIDDEN_STATUS_BAR_ICONS, hiddenStatusBarSlots),
        hiddenControlCenterSlots = store.names(PrefKeys.HIDDEN_CONTROL_CENTER_ICONS, hiddenControlCenterSlots),
        alarmPreRingHours = store.number("sb_alarm_pre_ring_h", alarmPreRingHours, 0..24), // 0=off
        iconCustomOrderEnabled = store.switch("sb_icon_order_en", iconCustomOrderEnabled),
        iconCustomOrder = store.text("sb_icon_order_list", iconCustomOrder, { it.joinToString(",") }) {
            csvList(it).ifEmpty { StatusBarCatalog.defaultIconOrder }
        },
        iconAutoMoveInvisible = store.switch("sb_icon_auto_move_inv", iconAutoMoveInvisible),

        leftContainerEnabled = store.switch("sb_left_container_en", leftContainerEnabled),
        leftContainerUnlockedOnly = store.switch("sb_left_container_unlock", leftContainerUnlockedOnly),
        leftContainerSlots = store.names("sb_left_container_slots", leftContainerSlots),
        leftContainerBlockSlots = store.names("sb_left_container_block", leftContainerBlockSlots),

        compoundIconEnabled = store.switch("sb_compound_en", compoundIconEnabled),
        compoundIconPriority = store.text("sb_compound_priority", compoundIconPriority, { it.joinToString(",") }) {
            csvList(it).ifEmpty { StatusBarCatalog.defaultCompoundPriority }
        },

        notifMaxIcons = store.number("sb_notif_max_icons", notifMaxIcons, 0..12), // 0=default
        notifTwoLines = store.switch("sb_notif_two_lines", notifTwoLines),
        notifIconScale = store.number("sb_notif_icon_scale", notifIconScale, 0.5f..1f),
        notifPlainIcons = store.switch("sb_notif_plain_icons", notifPlainIcons),
        notifGlyphs = store.switch("sb_notif_glyphs", notifGlyphs),
        notifGlyphOwnFirst = store.switch("sb_notif_glyph_own_first", notifGlyphOwnFirst),
        notifGlyphSkip = store.text("sb_notif_glyph_skip", notifGlyphSkip) { packageList(it).joinToString(",") }, // packages, comma-separated
        rowScale = store.number("sb_row_scale", rowScale, 0.6f..1.4f),
        rowOffsetYDp = store.number("sb_row_offset_y", rowOffsetYDp, -8f..8f), // dp
        rowLeftMarginDp = store.number("sb_row_left_margin", rowLeftMarginDp, -24f..24f), // dp
        rowRightMarginDp = store.number("sb_row_right_margin", rowRightMarginDp, -24f..24f), // dp
        dualRowEnabled = store.switch("sb_dual_row_en", dualRowEnabled),
        dualRowLayoutCode = store.text("sb_dual_row_layout", dualRowLayoutCode), // DualRowLayout.encode
        dualRowTopScale = store.number("sb_dual_row_top_scale", dualRowTopScale, 0.6f..1.2f),
        dualRowBottomScale = store.number("sb_dual_row_bottom_scale", dualRowBottomScale, 0.6f..1.2f),
        dualRowDistanceDp = store.number("sb_dual_row_distance", dualRowDistanceDp, 12f..28f), // dp between the centers of the rows
        dualRowItemGapDp = store.number("sb_dual_row_item_gap", dualRowItemGapDp, 0f..12f), // dp
        dualRowBottomInsetDp = store.number("sb_dual_row_bottom_inset", dualRowBottomInsetDp, 0f..32f), // dp, towards the middle
        fusedIconEnabled = store.switch("sb_fused_icon", fusedIconEnabled),
        fusedIconCode = store.text("sb_fused_icon_style", fusedIconCode),
        fusedInTwoRows = store.switch("sb_fused_icon_two_rows", fusedInTwoRows),
        fusedHidesOriginals = store.switch("sb_fused_icon_hide_originals", fusedHidesOriginals),

        islandUnlockWhitelist = store.switch("sb_island_unlock_wl", islandUnlockWhitelist),
        islandUnlockMediaMiniWindow = store.switch("sb_island_media_mw", islandUnlockMediaMiniWindow),
        hideStrongToast = store.switch("sb_hide_strong_toast", hideStrongToast),
        islandAlwaysOn = store.switch("sb_island_always_on", islandAlwaysOn),
        islandAlwaysOnWidthDp = store.number("sb_island_always_on_w", islandAlwaysOnWidthDp, 76..190),
        islandAlwaysOnHeightDp = store.number("sb_island_always_on_h", islandAlwaysOnHeightDp, 18..40),
        islandAlwaysOnTopMarginDp = store.number("sb_island_always_on_top", islandAlwaysOnTopMarginDp, -6..14),
        islandTapFeedback = store.switch("sb_island_tap_feedback", islandTapFeedback),

        gestureSingleTap = KeyTrigger.STATUS_TAP.stored(store, PrefKeys.GESTURE_SINGLE_TAP_ACTION, gestureSingleTap),
        gestureDoubleTap = KeyTrigger.STATUS_DOUBLE_TAP.stored(store, PrefKeys.GESTURE_DOUBLE_TAP_ACTION, gestureDoubleTap),

        regionSamplingMode = store.number("sb_region_sampling", regionSamplingMode, 0..2) // 0=default, 1=forceOn, 2=forceOff
    )

    /** With what older versions stored under other keys, or only under the key of another setting. */
    private fun withOlder(sp: SharedPreferences): StatusBarConfig {
        var config = this
        // Older versions kept the size when the clock was no longer centered, where it did nothing.
        if (!sp.contains(PrefKeys.SHADE_CLOCK_SCALE)) {
            val scale = SettingReader(sp).number(PrefKeys.CENTER_SHADE_CLOCK_SCALE, 1f, SHADE_CLOCK_SCALES)
            if (centerShadeClock) config = config.copy(centerShadeClockScale = scale)
        }
        if (!sp.contains(MOBILE_HIDE_TYPE_ON_WIFI)) config = config.copy(mobileHideTypeOnWifi = stackedSignalHideOnWifi)
        if (!sp.contains(PrefKeys.BATTERY_DETAIL_BEFORE_ICON)) {
            config = config.withIconsAfterBatteryDetail(sp.getInt(PrefKeys.BATTERY_DETAIL_ICONS_AFTER, 0))
        }
        if (sp.getBoolean(PrefKeys.MOBILE_HIDE_NO_SIM, false)) config = config.withNoSimHidden(true)
        return config
    }

    companion object {
        const val NO_SIM = "no_sim"
        private val STEADY_ICONS = setOf("wifi", "mobile")
        private val SHADE_CLOCK_SCALES = .7f..1.3f
        private const val MOBILE_HIDE_TYPE_ON_WIFI = "sb_mobile_hide_type_wifi"

        const val DEFAULT_CLOCK_SEGMENTS = "{HH:mm} | size=13 weight=600 br\n{M/d EEE} | size=8.5 weight=500"
        const val DEFAULT_DUAL_ROW_DISTANCE_DP = 19f
        const val MAX_NET_SPEED_THRESHOLD_KB = 2048

        private fun parseMobileTypes(raw: String): List<String> {
            val defaults = StatusBarCatalog.defaultMobileTypeNames
            if (raw.isEmpty()) return defaults
            val split = raw.split("|")
            return List(defaults.size) { idx -> split.getOrElse(idx) { defaults[idx] } }
        }

        /** The saved settings, or the defaults while HyperGO is paused. */
        fun inForce(sp: SharedPreferences): StatusBarConfig =
            if (sp.getBoolean(PrefKeys.MODULE_ENABLED, true)) fromPreferences(sp) else StatusBarConfig()

        fun fromPreferences(sp: SharedPreferences): StatusBarConfig =
            StatusBarConfig().stored(SettingReader(sp)).withOlder(sp)
    }
}
