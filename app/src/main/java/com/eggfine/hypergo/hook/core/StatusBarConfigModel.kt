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

    // === 1.1 Clock & Variable Font ===
    const val CENTER_SHADE_CLOCK = "sb_center_shade_clock"
    const val SHADE_CLOCK_SCALE = "sb_shade_clock_scale"
    const val CENTER_SHADE_CLOCK_SCALE = "sb_center_shade_clock_scale" // only from versions without the one above
    const val CENTER_SHADE_DATE_PATTERN = "sb_center_shade_date_pattern"
    const val CLOCK_ENABLED = "sb_clock_enabled"
    const val CLOCK_GEEK_MODE = "sb_clock_geek_mode"
    const val CLOCK_SHOW_SECONDS = "sb_clock_show_seconds"
    const val CLOCK_LEADING_ZERO = "sb_clock_leading_zero"
    const val CLOCK_SHOW_AM_PM = "sb_clock_show_am_pm"
    const val CLOCK_FIXED_WIDTH = "sb_clock_fixed_width"
    const val CLOCK_DISABLE_ANIM = "sb_clock_disable_anim"
    const val CLOCK_FIX_COLOR = "sb_clock_fix_color"
    const val CLOCK_HIDE_PAD_DATE = "sb_clock_hide_pad_date"
    const val CLOCK_PATTERN_STATUSBAR = "sb_clock_pat_sb"
    const val CLOCK_PATTERN_BIG = "sb_clock_pat_big"
    const val CLOCK_PATTERN_DATE = "sb_clock_pat_date"
    const val CLOCK_PATTERN_LANDSCAPE = "sb_clock_pat_land"
    const val CLOCK_PATTERN_CC_DATE = "sb_clock_pat_cc_date"
    const val CLOCK_CUSTOM_SIZE = "sb_clock_custom_size" // 0f = default, else sp
    const val CLOCK_PADDING_START = "sb_clock_pad_start" // -1 = default, else dp
    const val CLOCK_PADDING_END = "sb_clock_pad_end" // -1 = default, else dp
    const val CLOCK_LINE_SPACING = "sb_clock_line_spacing" // 1.0f = default
    const val CLOCK_ALIGN_MODE = "sb_clock_align_mode" // 0=start, 1=center, 2=end
    const val CLOCK_SEGMENTS_ENABLED = "sb_clock_segments_en"
    const val CLOCK_SEGMENTS = "sb_clock_segments" // SegmentCodec

    /** Counts the imported fonts and icons, as the settings around them can stay the same. */
    const val FILE_REVISION = "sb_file_revision"
    const val FONT_ENABLED = "sb_font_enabled"
    const val FONT_MODE = "sb_font_mode" // 0=system default, 1=MiSansVF, 2=custom remote font
    const val FONT_WEIGHT_CLOCK = "sb_fw_clock" // 0=default, else 100..900
    const val FONT_WEIGHT_DATE = "sb_fw_date"
    const val FONT_WEIGHT_BIG_CLOCK = "sb_fw_big_clock"
    const val FONT_WEIGHT_CC_DATE = "sb_fw_cc_date"
    const val FONT_WEIGHT_CARRIER = "sb_fw_carrier"
    const val FONT_WEIGHT_MOBILE_TYPE = "sb_fw_mobile_type"
    const val FONT_WEIGHT_BATTERY = "sb_fw_battery"
    const val FONT_WEIGHT_NET_SPEED = "sb_fw_net_speed"

    // === 1.2 Mobile Network & 5G ===
    const val MOBILE_HIDE_SIM1 = "sb_mobile_hide_sim1"
    const val MOBILE_HIDE_SIM2 = "sb_mobile_hide_sim2"
    const val MOBILE_ONLY_DATA_SIM = "sb_mobile_only_data_sim"
    const val MOBILE_HIDE_NO_SIM = "sb_mobile_hide_no_sim"
    const val MOBILE_REAL_SIGNAL_LEVEL = "sb_mobile_real_signal_level"
    const val MOBILE_CUSTOM_TYPE_ENABLED = "sb_mobile_custom_type_en"
    const val MOBILE_CUSTOM_TYPE_MAP = "sb_mobile_custom_type_map" // '|' joined 15 slots
    const val MOBILE_STANDALONE_TYPE = "sb_mobile_standalone_type" // 0=default, 1=force on, 2=force off
    const val MOBILE_TYPE_FONT_MODE = "sb_mobile_type_font_mode" // MobileTypeFontStyle.code
    const val MOBILE_TYPE_FONT_WEIGHT = "sb_mobile_type_font_weight" // 0=default, else 100..900
    const val MOBILE_TYPE_WIDTH_SCALE = "sb_mobile_type_width_scale" // 0.70..1.20
    const val FIVE_GA_ENABLED = "sb_mobile_5ga_enabled"
    const val FIVE_GA_SIZE = "sb_mobile_5ga_size"
    const val FIVE_GA_WIDTH = "sb_mobile_5ga_width"
    const val FIVE_GA_LIFT = "sb_mobile_5ga_lift"
    const val FIVE_GA_SPACING = "sb_mobile_5ga_spacing"
    const val MOBILE_TYPE_SIZE = "sb_mobile_type_size" // 0f = default, else sp
    const val MOBILE_TYPE_OFFSET_Y = "sb_mobile_type_offset_y" // dp
    const val MOBILE_SWAP_TYPE_SIGNAL = "sb_mobile_swap_type_sig"
    const val MOBILE_HIDE_TYPE = "sb_mobile_hide_type"
    const val MOBILE_HIDE_TYPE_ON_WIFI = "sb_mobile_hide_type_wifi"
    const val MOBILE_HIDE_ON_WIFI = "sb_mobile_hide_wifi"
    const val MOBILE_HIDE_ACTIVITY = "sb_mobile_hide_activity"
    const val MOBILE_HIDE_ROAM = "sb_mobile_hide_roam"
    const val MOBILE_HIDE_SMALL_ROAM = "sb_mobile_hide_small_roam"
    const val MOBILE_DISABLE_GLOBAL_ROAM = "sb_mobile_disable_global_roam"
    const val MOBILE_HIDE_VOLTE = "sb_mobile_hide_volte"
    const val MOBILE_HIDE_VOLTE_NO_SVC = "sb_mobile_hide_volte_nosvc"
    const val MOBILE_HIDE_VOWIFI = "sb_mobile_hide_vowifi"
    const val MOBILE_HIDE_HD = "sb_mobile_hide_hd"

    // === 1.2b Dual-Row / Stacked Signal Icon (Hyper Helper style) ===
    const val STACKED_SIGNAL_ENABLED = "sb_stacked_enabled"
    const val STACKED_SIGNAL_STYLE = "sb_stacked_style" // 0=HyperOS3, 1=iOS26, 2=iOS27, 3=CustomSVG
    const val STACKED_SIGNAL_SCALE = "sb_stacked_scale" // 0.7..1.4
    const val STACKED_SIGNAL_FG_ALPHA = "sb_stacked_fg_alpha" // 0.3..1.0
    const val STACKED_SIGNAL_BG_ALPHA = "sb_stacked_bg_alpha" // 0.1..0.8
    const val STACKED_SIGNAL_ERR_ALPHA = "sb_stacked_err_alpha" // 0.2..1.0
    const val STACKED_SIGNAL_SHOW_SMALL_TYPE = "sb_stacked_small_type"
    const val STACKED_SIGNAL_SHOW_LARGE_TYPE = "sb_stacked_large_type"
    const val STACKED_SIGNAL_LARGE_TYPE_OFFSET_Y = "sb_stacked_large_off_y"
    const val STACKED_SIGNAL_CONDENSED_FONT = "sb_stacked_condensed_font" // 0=MiSans, 1=SFPro
    const val STACKED_SIGNAL_HIDE_DISCONNECTED = "sb_stacked_hide_disc"
    const val STACKED_SIGNAL_HIDE_ON_WIFI = "sb_stacked_hide_wifi"

    // === 1.3a WLAN ===
    const val WIFI_STANDARD_MODE = "sb_wifi_std_mode" // 0=default, 1=always show, 2=hide, 3=custom
    const val WIFI_STANDARD_CUSTOM_MAP = "sb_wifi_std_custom" // "4:4,5:5,6:6,7:7"
    const val WIFI_HIDE_ACTIVITY = "sb_wifi_hide_activity"
    const val WIFI_ACTIVITY_RIGHT = "sb_wifi_activity_right"
    const val WIFI_HIDE_UNAVAILABLE = "sb_wifi_hide_unavail"
    const val WIFI_PADDING_START = "sb_wifi_pad_start" // -1=default
    const val WIFI_PADDING_END = "sb_wifi_pad_end" // -1=default
    const val WIFI_SWAP_MOBILE = "sb_wifi_swap_mobile"
    const val WIFI_CUSTOM_ICON_STYLE = "sb_wifi_icon_style" // 0=default, 1=HyperOS2, 2=HyperOS3, 3=iOS26, 4=iOS27, 5=CustomSVG
    const val WIFI_CUSTOM_ICON_SCALE = "sb_wifi_icon_scale"

    // === 1.3b Battery Style & Detailed Info ===
    const val BATTERY_STYLE_SB = "sb_bat_style_sb" // 0=default, 1=iconOnly, 2=inside, 3=outside, 4=textOnly, 5=topLine, 6=hidden
    const val BATTERY_STYLE_CC = "sb_bat_style_cc" // same 0..6
    const val BATTERY_HIDE_CHARGING = "sb_bat_hide_charging"
    const val BATTERY_SWAP_ICON_PERCENT = "sb_bat_swap_icon_pct"
    const val BATTERY_PERCENT_SIZE = "sb_bat_pct_size" // 0f=default, else sp
    const val BATTERY_INSIDE_SIZE = "sb_bat_inside_size" // 0f=default
    const val BATTERY_ICON_SCALE = "sb_bat_icon_scale" // 0.6f..1.6f, 1.0f=default
    const val BATTERY_ICON_SCALE_WITH_INSIDE_TEXT = "sb_bat_icon_scale_inside_text"
    const val BATTERY_MARK_MODE = "sb_bat_mark_mode" // 0=default, 1=matchDigit, 2=hide
    const val BATTERY_MARK_OFFSET_Y = "sb_bat_mark_offset_y" // dp
    const val BATTERY_PADDING_START = "sb_bat_pad_start" // -1=default
    const val BATTERY_PADDING_END = "sb_bat_pad_end" // -1=default

    const val BATTERY_DETAIL_ENABLED = "sb_bat_detail_en"
    const val BATTERY_DETAIL_SHOW_TEMP = "sb_bat_detail_temp"
    const val BATTERY_DETAIL_TEMP_SOURCE = "sb_bat_detail_temp_src" // 0=battery, 1=virtualSkin, 2=cpuMax, 3=gpu
    const val BATTERY_DETAIL_SHOW_CURRENT = "sb_bat_detail_curr"
    const val BATTERY_DETAIL_SHOW_POWER = "sb_bat_detail_power"
    const val BATTERY_DETAIL_CHARGING_ONLY = "sb_bat_detail_chg_only"
    const val BATTERY_DETAIL_DUAL_ROW = "sb_bat_detail_dual_row"
    const val BATTERY_DETAIL_LEFT_SIDE = "sb_bat_detail_left"
    const val BATTERY_DETAIL_AFTER_CLOCK = "sb_bat_detail_clock"
    const val BATTERY_DETAIL_BEFORE_ICON = "sb_bat_detail_before_icon" // slot, or empty for the battery
    const val BATTERY_DETAIL_ICONS_AFTER = "sb_bat_detail_icons_after" // 0..12, only from versions without the one above
    const val BATTERY_DETAIL_REVERSE = "sb_bat_detail_reverse"
    const val BATTERY_DETAIL_POSITIVE_CURRENT = "sb_bat_detail_pos_curr"
    const val BATTERY_DETAIL_CURRENT_RATIO = "sb_bat_detail_curr_ratio" // 0=auto, 1=mA, 2=uA(/1000)
    const val BATTERY_DETAIL_DECIMAL_TEMP = "sb_bat_detail_dec_temp"
    const val BATTERY_DETAIL_HIDE_UNIT = "sb_bat_detail_hide_unit"
    const val BATTERY_DETAIL_REFRESH_SEC = "sb_bat_detail_refresh" // 1..10
    const val BATTERY_DETAIL_TEXT_SIZE = "sb_bat_detail_size" // sp
    const val BATTERY_DETAIL_BOLD = "sb_bat_detail_bold"
    const val BATTERY_DETAIL_FIXED_WIDTH = "sb_bat_detail_fixed_w"

    // === 1.3c Network Speed ===
    const val NET_SPEED_ENABLED = "sb_netspeed_en"
    const val NET_SPEED_STYLE = "sb_netspeed_style" // 0=default, 1=singleLine, 2=dualRow, 3=separated, 4=arrow(↑↓), 5=filledTri(▲▼), 6=outlineTri(△▽)
    const val NET_SPEED_UNIT_STYLE = "sb_netspeed_unit" // 0=default(K/s), 1=short(K), 2=KB, 3=KB/s, 4=hideUnit
    const val NET_SPEED_REFRESH_SEC = "sb_netspeed_refresh" // 1..6
    const val NET_SPEED_SCALE = "sb_netspeed_scale" // 0.7..1.4
    const val NET_SPEED_AUTO_HIDE = "sb_netspeed_auto_hide"
    const val NET_SPEED_HIDE_THRESHOLD_KB = "sb_netspeed_threshold_kb"
    const val NET_SPEED_SWAP_ICON = "sb_netspeed_swap_icon"
    const val NET_SPEED_ALIGN_MODE = "sb_netspeed_align_mode" // 0=left, 1=center, 2=right

    // === 1.4 Icon Tuner, Order, Left Container, Compound, Notifications, Island, Gestures, Sampling ===
    const val IGNORE_SYS_ICON_HIDE = "sb_ignore_sys_hide"
    const val ICON_HIDE_SB_SLOTS = "sb_icon_hide_sb" // comma-separated slot names
    const val ICON_HIDE_CC_SLOTS = "sb_icon_hide_cc" // comma-separated slot names
    const val ALARM_PRE_RING_HOURS = "sb_alarm_pre_ring_h" // 0=off, 1..24
    const val ICON_CUSTOM_ORDER_ENABLED = "sb_icon_order_en"
    const val ICON_CUSTOM_ORDER_LIST = "sb_icon_order_list" // comma-separated slot names
    const val ICON_AUTO_MOVE_INVISIBLE = "sb_icon_auto_move_inv"

    const val LEFT_CONTAINER_ENABLED = "sb_left_container_en"
    const val LEFT_CONTAINER_UNLOCKED_ONLY = "sb_left_container_unlock"
    const val LEFT_CONTAINER_SLOTS = "sb_left_container_slots" // comma-separated
    const val LEFT_CONTAINER_BLOCK_SLOTS = "sb_left_container_block"

    const val COMPOUND_ICON_ENABLED = "sb_compound_en"
    const val COMPOUND_ICON_PRIORITY = "sb_compound_priority" // comma-separated: zen,volume,alarm_clock,location

    const val NOTIF_MAX_ICONS = "sb_notif_max_icons" // 0=default, 1..10
    const val NOTIF_TWO_LINES = "sb_notif_two_lines"
    const val NOTIF_ICON_SCALE = "sb_notif_icon_scale"
    const val NOTIF_PLAIN_ICONS = "sb_notif_plain_icons"
    const val NOTIF_GLYPHS = "sb_notif_glyphs"
    const val NOTIF_GLYPH_OWN_FIRST = "sb_notif_glyph_own_first"
    const val NOTIF_GLYPH_SKIP = "sb_notif_glyph_skip" // packages, comma-separated

    // === Whole status bar row (collapsed status bar only; per-icon settings apply on top) ===
    const val ROW_SCALE = "sb_row_scale" // 0.6..1.4, 1.0=default
    const val ROW_OFFSET_Y = "sb_row_offset_y" // dp, -8..8, 0=default
    const val ROW_LEFT_MARGIN = "sb_row_left_margin" // dp, -24..24, 0=default
    const val ROW_RIGHT_MARGIN = "sb_row_right_margin" // dp, -24..24, 0=default
    const val DUAL_ROW_ENABLED = "sb_dual_row_en"
    const val DUAL_ROW_LAYOUT = "sb_dual_row_layout" // DualRowLayout.encode
    const val DUAL_ROW_TOP_SCALE = "sb_dual_row_top_scale"
    const val DUAL_ROW_BOTTOM_SCALE = "sb_dual_row_bottom_scale"
    const val DUAL_ROW_DISTANCE = "sb_dual_row_distance" // dp between the centers of the rows
    const val DUAL_ROW_ITEM_GAP = "sb_dual_row_item_gap" // dp
    const val DUAL_ROW_BOTTOM_INSET = "sb_dual_row_bottom_inset" // dp, towards the middle

    const val FUSED_ICON_ENABLED = "sb_fused_icon"
    const val FUSED_ICON_STYLE = "sb_fused_icon_style"
    const val FUSED_ICON_TWO_ROWS = "sb_fused_icon_two_rows"
    const val FUSED_ICON_HIDE_ORIGINALS = "sb_fused_icon_hide_originals"

    const val ISLAND_UNLOCK_WHITELIST = "sb_island_unlock_wl"
    const val ISLAND_UNLOCK_MEDIA_MINIWINDOW = "sb_island_media_mw"
    const val HIDE_STRONG_TOAST = "sb_hide_strong_toast"
    const val ISLAND_ALWAYS_ON = "sb_island_always_on"
    const val ISLAND_ALWAYS_ON_WIDTH_DP = "sb_island_always_on_w"
    const val ISLAND_ALWAYS_ON_HEIGHT_DP = "sb_island_always_on_h"
    const val ISLAND_ALWAYS_ON_TOP_MARGIN_DP = "sb_island_always_on_top"
    const val ISLAND_TAP_FEEDBACK = "sb_island_tap_feedback"

    const val GESTURE_SINGLE_TAP_ACTION = "sb_gesture_single" // KeyAction.statusCode, or 0 and KeyTrigger.STATUS_TAP.key
    const val GESTURE_DOUBLE_TAP_ACTION = "sb_gesture_double" // KeyAction.statusCode, or 0 and KeyTrigger.STATUS_DOUBLE_TAP.key

    const val REGION_SAMPLING_MODE = "sb_region_sampling" // 0=default, 1=forceOn, 2=forceOff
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
    DEFAULT(0, R.string.follow_system_default),
    ICON_ONLY(1, R.string.battery_icon_only),
    PERCENT_INSIDE(2, R.string.percentage_inside_icon),
    PERCENT_OUTSIDE(3, R.string.percentage_outside_icon),
    TEXT_ONLY(4, R.string.percentage_only),
    TOP_LINE(5, R.string.thin_line_at_top),
    HIDDEN(6, R.string.fully_hidden);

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
    DEFAULT(0, R.string.follow_system_default),
    MI_SANS(1, R.string.misans_variable),
    MI_SANS_CONDENSED(2, R.string.misans_condensed),
    ROBOTO_FLEX(3, R.string.roboto_flex_similar_sf_pro),
    MI_SANS_ROUNDED(4, R.string.misans_rounded),
    CUSTOM_FILE(5, R.string.custom_font_file);

    companion object {
        fun fromCode(code: Int): MobileTypeFontStyle = entries.firstOrNull { it.code == code } ?: DEFAULT
    }
}

enum class WifiIconStyle(val code: Int, @StringRes val labelRes: Int) {
    DEFAULT(0, R.string.follow_system_default),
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
    val mobileHideNoSim: Boolean = false,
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

    /** The default is only the default without the older value. */
    fun withTypeFontWeight(weight: Int): StatusBarConfig =
        copy(mobileTypeFontWeight = weight, fontWeightMobileType = if (weight < 100) 0 else fontWeightMobileType)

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
        if (mobileHideSim1 || mobileHideSim2 || mobileHideOnWifi || mobileOnlyDataSim || mobileHideNoSim || mobileRealSignalLevel ||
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
        editor.putBoolean(PrefKeys.CENTER_SHADE_CLOCK, centerShadeClock)
        editor.putFloat(PrefKeys.SHADE_CLOCK_SCALE, centerShadeClockScale)
        editor.putString(PrefKeys.CENTER_SHADE_DATE_PATTERN, centerShadeDatePattern)
        editor.putBoolean(PrefKeys.CLOCK_ENABLED, clockEnabled)
        editor.putBoolean(PrefKeys.CLOCK_GEEK_MODE, clockGeekMode)
        editor.putBoolean(PrefKeys.CLOCK_SHOW_SECONDS, clockShowSeconds)
        editor.putBoolean(PrefKeys.CLOCK_LEADING_ZERO, clockLeadingZero)
        editor.putBoolean(PrefKeys.CLOCK_SHOW_AM_PM, clockShowAmPm)
        editor.putBoolean(PrefKeys.CLOCK_FIXED_WIDTH, clockFixedWidth)
        editor.putBoolean(PrefKeys.CLOCK_DISABLE_ANIM, clockDisableAnim)
        editor.putBoolean(PrefKeys.CLOCK_FIX_COLOR, clockFixColor)
        editor.putBoolean(PrefKeys.CLOCK_HIDE_PAD_DATE, clockHidePadDate)
        editor.putString(PrefKeys.CLOCK_PATTERN_STATUSBAR, clockPatternStatusBar)
        editor.putString(PrefKeys.CLOCK_PATTERN_BIG, clockPatternBig)
        editor.putString(PrefKeys.CLOCK_PATTERN_DATE, clockPatternDate)
        editor.putString(PrefKeys.CLOCK_PATTERN_LANDSCAPE, clockPatternLandscape)
        editor.putString(PrefKeys.CLOCK_PATTERN_CC_DATE, clockPatternCcDate)
        editor.putFloat(PrefKeys.CLOCK_CUSTOM_SIZE, clockCustomSizeSp)
        editor.putInt(PrefKeys.CLOCK_PADDING_START, clockPaddingStartDp)
        editor.putInt(PrefKeys.CLOCK_PADDING_END, clockPaddingEndDp)
        editor.putFloat(PrefKeys.CLOCK_LINE_SPACING, clockLineSpacing)
        editor.putInt(PrefKeys.CLOCK_ALIGN_MODE, clockAlignMode)
        editor.putBoolean(PrefKeys.CLOCK_SEGMENTS_ENABLED, clockSegmentsEnabled)
        editor.putString(PrefKeys.CLOCK_SEGMENTS, clockSegments)

        editor.putInt(PrefKeys.FILE_REVISION, fileRevision)
        editor.putBoolean(PrefKeys.FONT_ENABLED, fontEnabled)
        editor.putInt(PrefKeys.FONT_MODE, fontMode)
        editor.putInt(PrefKeys.FONT_WEIGHT_CLOCK, fontWeightClock)
        editor.putInt(PrefKeys.FONT_WEIGHT_DATE, fontWeightDate)
        editor.putInt(PrefKeys.FONT_WEIGHT_BIG_CLOCK, fontWeightBigClock)
        editor.putInt(PrefKeys.FONT_WEIGHT_CC_DATE, fontWeightCcDate)
        editor.putInt(PrefKeys.FONT_WEIGHT_CARRIER, fontWeightCarrier)
        editor.putInt(PrefKeys.FONT_WEIGHT_MOBILE_TYPE, fontWeightMobileType)
        editor.putInt(PrefKeys.FONT_WEIGHT_BATTERY, fontWeightBattery)
        editor.putInt(PrefKeys.FONT_WEIGHT_NET_SPEED, fontWeightNetSpeed)

        editor.putBoolean(PrefKeys.MOBILE_HIDE_SIM1, mobileHideSim1)
        editor.putBoolean(PrefKeys.MOBILE_HIDE_SIM2, mobileHideSim2)
        editor.putBoolean(PrefKeys.MOBILE_HIDE_ON_WIFI, mobileHideOnWifi)
        editor.putBoolean(PrefKeys.MOBILE_ONLY_DATA_SIM, mobileOnlyDataSim)
        editor.putBoolean(PrefKeys.MOBILE_HIDE_NO_SIM, mobileHideNoSim)
        editor.putBoolean(PrefKeys.MOBILE_REAL_SIGNAL_LEVEL, mobileRealSignalLevel)
        editor.putBoolean(PrefKeys.MOBILE_CUSTOM_TYPE_ENABLED, mobileCustomTypeEnabled)
        editor.putString(PrefKeys.MOBILE_CUSTOM_TYPE_MAP, mobileCustomTypeNames.joinToString("|"))
        editor.putInt(PrefKeys.MOBILE_STANDALONE_TYPE, mobileStandaloneType)
        editor.putInt(PrefKeys.MOBILE_TYPE_FONT_MODE, mobileTypeFontMode)
        editor.putInt(PrefKeys.MOBILE_TYPE_FONT_WEIGHT, mobileTypeFontWeight)
        editor.putFloat(PrefKeys.MOBILE_TYPE_WIDTH_SCALE, mobileTypeWidthScale)
        editor.putBoolean(PrefKeys.FIVE_GA_ENABLED, fiveGa.enabled)
        editor.putInt(PrefKeys.FIVE_GA_SIZE, fiveGa.size)
        editor.putInt(PrefKeys.FIVE_GA_WIDTH, fiveGa.width)
        editor.putInt(PrefKeys.FIVE_GA_LIFT, fiveGa.lift)
        editor.putInt(PrefKeys.FIVE_GA_SPACING, fiveGa.spacing)
        editor.putFloat(PrefKeys.MOBILE_TYPE_SIZE, mobileTypeSizeSp)
        editor.putFloat(PrefKeys.MOBILE_TYPE_OFFSET_Y, mobileTypeOffsetYDp)
        editor.putBoolean(PrefKeys.MOBILE_SWAP_TYPE_SIGNAL, mobileSwapTypeSignal)
        editor.putBoolean(PrefKeys.MOBILE_HIDE_TYPE, mobileHideType)
        editor.putBoolean(PrefKeys.MOBILE_HIDE_TYPE_ON_WIFI, mobileHideTypeOnWifi)
        editor.putBoolean(PrefKeys.MOBILE_HIDE_ACTIVITY, mobileHideActivity)
        editor.putBoolean(PrefKeys.MOBILE_HIDE_ROAM, mobileHideRoam)
        editor.putBoolean(PrefKeys.MOBILE_HIDE_SMALL_ROAM, mobileHideSmallRoam)
        editor.putBoolean(PrefKeys.MOBILE_DISABLE_GLOBAL_ROAM, mobileDisableGlobalRoam)
        editor.putBoolean(PrefKeys.MOBILE_HIDE_VOLTE, mobileHideVolte)
        editor.putBoolean(PrefKeys.MOBILE_HIDE_VOLTE_NO_SVC, mobileHideVolteNoService)
        editor.putBoolean(PrefKeys.MOBILE_HIDE_VOWIFI, mobileHideVowifi)
        editor.putBoolean(PrefKeys.MOBILE_HIDE_HD, mobileHideHd)

        editor.putBoolean(PrefKeys.STACKED_SIGNAL_ENABLED, stackedSignalEnabled)
        editor.putInt(PrefKeys.STACKED_SIGNAL_STYLE, stackedSignalStyle)
        editor.putFloat(PrefKeys.STACKED_SIGNAL_SCALE, stackedSignalScale)
        editor.putFloat(PrefKeys.STACKED_SIGNAL_FG_ALPHA, stackedSignalFgAlpha)
        editor.putFloat(PrefKeys.STACKED_SIGNAL_BG_ALPHA, stackedSignalBgAlpha)
        editor.putFloat(PrefKeys.STACKED_SIGNAL_ERR_ALPHA, stackedSignalErrAlpha)
        editor.putBoolean(PrefKeys.STACKED_SIGNAL_SHOW_SMALL_TYPE, stackedSignalShowSmallType)
        editor.putBoolean(PrefKeys.STACKED_SIGNAL_SHOW_LARGE_TYPE, stackedSignalShowLargeType)
        editor.putFloat(PrefKeys.STACKED_SIGNAL_LARGE_TYPE_OFFSET_Y, stackedSignalLargeTypeOffsetY)
        editor.putInt(PrefKeys.STACKED_SIGNAL_CONDENSED_FONT, stackedSignalCondensedFont)
        editor.putBoolean(PrefKeys.STACKED_SIGNAL_HIDE_DISCONNECTED, stackedSignalHideDisconnected)
        editor.putBoolean(PrefKeys.STACKED_SIGNAL_HIDE_ON_WIFI, stackedSignalHideOnWifi)

        editor.putInt(PrefKeys.WIFI_STANDARD_MODE, wifiStandardMode)
        editor.putString(PrefKeys.WIFI_STANDARD_CUSTOM_MAP, wifiStandardCustomMap)
        editor.putBoolean(PrefKeys.WIFI_HIDE_ACTIVITY, wifiHideActivity)
        editor.putBoolean(PrefKeys.WIFI_ACTIVITY_RIGHT, wifiActivityRight)
        editor.putBoolean(PrefKeys.WIFI_HIDE_UNAVAILABLE, wifiHideUnavailable)
        editor.putInt(PrefKeys.WIFI_PADDING_START, wifiPaddingStartDp)
        editor.putInt(PrefKeys.WIFI_PADDING_END, wifiPaddingEndDp)
        editor.putBoolean(PrefKeys.WIFI_SWAP_MOBILE, wifiSwapMobile)
        editor.putInt(PrefKeys.WIFI_CUSTOM_ICON_STYLE, wifiCustomIconStyle)
        editor.putFloat(PrefKeys.WIFI_CUSTOM_ICON_SCALE, wifiCustomIconScale)

        editor.putInt(PrefKeys.BATTERY_STYLE_SB, batteryStyleStatusBar)
        editor.putInt(PrefKeys.BATTERY_STYLE_CC, batteryStyleControlCenter)
        editor.putBoolean(PrefKeys.BATTERY_HIDE_CHARGING, batteryHideChargingIcon)
        editor.putBoolean(PrefKeys.BATTERY_SWAP_ICON_PERCENT, batterySwapIconPercent)
        editor.putFloat(PrefKeys.BATTERY_PERCENT_SIZE, batteryPercentSizeSp)
        editor.putFloat(PrefKeys.BATTERY_INSIDE_SIZE, batteryInsideSizeSp)
        editor.putFloat(PrefKeys.BATTERY_ICON_SCALE, batteryIconScale)
        editor.putBoolean(PrefKeys.BATTERY_ICON_SCALE_WITH_INSIDE_TEXT, batteryIconScaleWithInsideText)
        editor.putInt(PrefKeys.BATTERY_MARK_MODE, batteryMarkMode)
        editor.putFloat(PrefKeys.BATTERY_MARK_OFFSET_Y, batteryMarkOffsetYDp)
        editor.putInt(PrefKeys.BATTERY_PADDING_START, batteryPaddingStartDp)
        editor.putInt(PrefKeys.BATTERY_PADDING_END, batteryPaddingEndDp)

        editor.putBoolean(PrefKeys.BATTERY_DETAIL_ENABLED, batteryDetailEnabled)
        editor.putBoolean(PrefKeys.BATTERY_DETAIL_SHOW_TEMP, batteryDetailShowTemp)
        editor.putInt(PrefKeys.BATTERY_DETAIL_TEMP_SOURCE, batteryDetailTempSource)
        editor.putBoolean(PrefKeys.BATTERY_DETAIL_SHOW_CURRENT, batteryDetailShowCurrent)
        editor.putBoolean(PrefKeys.BATTERY_DETAIL_SHOW_POWER, batteryDetailShowPower)
        editor.putBoolean(PrefKeys.BATTERY_DETAIL_CHARGING_ONLY, batteryDetailChargingOnly)
        editor.putBoolean(PrefKeys.BATTERY_DETAIL_DUAL_ROW, batteryDetailDualRow)
        editor.putBoolean(PrefKeys.BATTERY_DETAIL_LEFT_SIDE, batteryDetailLeftSide)
        editor.putBoolean(PrefKeys.BATTERY_DETAIL_AFTER_CLOCK, batteryDetailAfterClock)
        editor.putString(PrefKeys.BATTERY_DETAIL_BEFORE_ICON, batteryDetailBeforeIcon)
        editor.putBoolean(PrefKeys.BATTERY_DETAIL_REVERSE, batteryDetailReverse)
        editor.putBoolean(PrefKeys.BATTERY_DETAIL_POSITIVE_CURRENT, batteryDetailPositiveCurrent)
        editor.putInt(PrefKeys.BATTERY_DETAIL_CURRENT_RATIO, batteryDetailCurrentRatio)
        editor.putBoolean(PrefKeys.BATTERY_DETAIL_DECIMAL_TEMP, batteryDetailDecimalTemp)
        editor.putBoolean(PrefKeys.BATTERY_DETAIL_HIDE_UNIT, batteryDetailHideUnit)
        editor.putInt(PrefKeys.BATTERY_DETAIL_REFRESH_SEC, batteryDetailRefreshSec)
        editor.putFloat(PrefKeys.BATTERY_DETAIL_TEXT_SIZE, batteryDetailTextSizeSp)
        editor.putBoolean(PrefKeys.BATTERY_DETAIL_BOLD, batteryDetailBold)
        editor.putBoolean(PrefKeys.BATTERY_DETAIL_FIXED_WIDTH, batteryDetailFixedWidth)

        editor.putBoolean(PrefKeys.NET_SPEED_ENABLED, netSpeedEnabled)
        editor.putInt(PrefKeys.NET_SPEED_STYLE, netSpeedStyle)
        editor.putInt(PrefKeys.NET_SPEED_UNIT_STYLE, netSpeedUnitStyle)
        editor.putInt(PrefKeys.NET_SPEED_REFRESH_SEC, netSpeedRefreshSec)
        editor.putFloat(PrefKeys.NET_SPEED_SCALE, netSpeedScale)
        editor.putBoolean(PrefKeys.NET_SPEED_AUTO_HIDE, netSpeedAutoHide)
        editor.putInt(PrefKeys.NET_SPEED_HIDE_THRESHOLD_KB, netSpeedHideThresholdKb)
        editor.putBoolean(PrefKeys.NET_SPEED_SWAP_ICON, netSpeedSwapIcon)
        editor.putInt(PrefKeys.NET_SPEED_ALIGN_MODE, netSpeedAlignMode)

        editor.putBoolean(PrefKeys.IGNORE_SYS_ICON_HIDE, ignoreSysIconHide)
        editor.putString(PrefKeys.ICON_HIDE_SB_SLOTS, hiddenStatusBarSlots.joinToString(","))
        editor.putString(PrefKeys.ICON_HIDE_CC_SLOTS, hiddenControlCenterSlots.joinToString(","))
        editor.putInt(PrefKeys.ALARM_PRE_RING_HOURS, alarmPreRingHours)
        editor.putBoolean(PrefKeys.ICON_CUSTOM_ORDER_ENABLED, iconCustomOrderEnabled)
        editor.putString(PrefKeys.ICON_CUSTOM_ORDER_LIST, iconCustomOrder.joinToString(","))
        editor.putBoolean(PrefKeys.ICON_AUTO_MOVE_INVISIBLE, iconAutoMoveInvisible)

        editor.putBoolean(PrefKeys.LEFT_CONTAINER_ENABLED, leftContainerEnabled)
        editor.putBoolean(PrefKeys.LEFT_CONTAINER_UNLOCKED_ONLY, leftContainerUnlockedOnly)
        editor.putString(PrefKeys.LEFT_CONTAINER_SLOTS, leftContainerSlots.joinToString(","))
        editor.putString(PrefKeys.LEFT_CONTAINER_BLOCK_SLOTS, leftContainerBlockSlots.joinToString(","))

        editor.putBoolean(PrefKeys.COMPOUND_ICON_ENABLED, compoundIconEnabled)
        editor.putString(PrefKeys.COMPOUND_ICON_PRIORITY, compoundIconPriority.joinToString(","))

        editor.putInt(PrefKeys.NOTIF_MAX_ICONS, notifMaxIcons)
        editor.putBoolean(PrefKeys.NOTIF_TWO_LINES, notifTwoLines)
        editor.putFloat(PrefKeys.NOTIF_ICON_SCALE, notifIconScale)
        editor.putBoolean(PrefKeys.NOTIF_PLAIN_ICONS, notifPlainIcons)
        editor.putBoolean(PrefKeys.NOTIF_GLYPHS, notifGlyphs)
        editor.putBoolean(PrefKeys.NOTIF_GLYPH_OWN_FIRST, notifGlyphOwnFirst)
        editor.putString(PrefKeys.NOTIF_GLYPH_SKIP, notifGlyphSkip)
        editor.putFloat(PrefKeys.ROW_SCALE, rowScale)
        editor.putFloat(PrefKeys.ROW_OFFSET_Y, rowOffsetYDp)
        editor.putFloat(PrefKeys.ROW_LEFT_MARGIN, rowLeftMarginDp)
        editor.putFloat(PrefKeys.ROW_RIGHT_MARGIN, rowRightMarginDp)
        editor.putBoolean(PrefKeys.DUAL_ROW_ENABLED, dualRowEnabled)
        editor.putString(PrefKeys.DUAL_ROW_LAYOUT, dualRowLayoutCode)
        editor.putFloat(PrefKeys.DUAL_ROW_TOP_SCALE, dualRowTopScale)
        editor.putFloat(PrefKeys.DUAL_ROW_BOTTOM_SCALE, dualRowBottomScale)
        editor.putFloat(PrefKeys.DUAL_ROW_DISTANCE, dualRowDistanceDp)
        editor.putFloat(PrefKeys.DUAL_ROW_ITEM_GAP, dualRowItemGapDp)
        editor.putFloat(PrefKeys.DUAL_ROW_BOTTOM_INSET, dualRowBottomInsetDp)
        editor.putBoolean(PrefKeys.FUSED_ICON_ENABLED, fusedIconEnabled)
        editor.putString(PrefKeys.FUSED_ICON_STYLE, fusedIconCode)
        editor.putBoolean(PrefKeys.FUSED_ICON_TWO_ROWS, fusedInTwoRows)
        editor.putBoolean(PrefKeys.FUSED_ICON_HIDE_ORIGINALS, fusedHidesOriginals)

        editor.putBoolean(PrefKeys.ISLAND_UNLOCK_WHITELIST, islandUnlockWhitelist)
        editor.putBoolean(PrefKeys.ISLAND_UNLOCK_MEDIA_MINIWINDOW, islandUnlockMediaMiniWindow)
        editor.putBoolean(PrefKeys.HIDE_STRONG_TOAST, hideStrongToast)
        editor.putBoolean(PrefKeys.ISLAND_ALWAYS_ON, islandAlwaysOn)
        editor.putInt(PrefKeys.ISLAND_ALWAYS_ON_WIDTH_DP, islandAlwaysOnWidthDp)
        editor.putInt(PrefKeys.ISLAND_ALWAYS_ON_HEIGHT_DP, islandAlwaysOnHeightDp)
        editor.putInt(PrefKeys.ISLAND_ALWAYS_ON_TOP_MARGIN_DP, islandAlwaysOnTopMarginDp)
        editor.putBoolean(PrefKeys.ISLAND_TAP_FEEDBACK, islandTapFeedback)

        editor.putInt(PrefKeys.GESTURE_SINGLE_TAP_ACTION, gestureSingleTap.action.statusCode ?: 0)
        editor.putString(KeyTrigger.STATUS_TAP.key, gestureSingleTap.statusBarText())
        editor.putInt(PrefKeys.GESTURE_DOUBLE_TAP_ACTION, gestureDoubleTap.action.statusCode ?: 0)
        editor.putString(KeyTrigger.STATUS_DOUBLE_TAP.key, gestureDoubleTap.statusBarText())

        editor.putInt(PrefKeys.REGION_SAMPLING_MODE, regionSamplingMode)
    }

    companion object {
        private val STEADY_ICONS = setOf("wifi", "mobile")

        const val DEFAULT_CLOCK_SEGMENTS = "{HH:mm} | size=13 weight=600 br\n{M/d EEE} | size=8.5 weight=500"
        const val DEFAULT_DUAL_ROW_DISTANCE_DP = 19f
        const val MAX_NET_SPEED_THRESHOLD_KB = 2048

        private fun parseCsvList(raw: String?, fallback: List<String>): List<String> {
            return csvList(raw).ifEmpty { fallback }
        }

        private fun parseMobileTypes(raw: String?): List<String> {
            val defaults = StatusBarCatalog.defaultMobileTypeNames
            if (raw.isNullOrEmpty()) return defaults
            val split = raw.split("|")
            return List(defaults.size) { idx -> split.getOrElse(idx) { defaults[idx] } }
        }

        /** The saved settings, or the defaults while HyperGO is paused. */
        fun inForce(sp: SharedPreferences): StatusBarConfig =
            if (sp.getBoolean(PrefKeys.MODULE_ENABLED, true)) fromPreferences(sp) else StatusBarConfig()

        fun fromPreferences(sp: SharedPreferences): StatusBarConfig {
            val defaultA = FiveGaStyle()
            val leftSlotsRaw = sp.getString(PrefKeys.LEFT_CONTAINER_SLOTS, null)
            val centerShadeClock = sp.getBoolean(PrefKeys.CENTER_SHADE_CLOCK, false)
            val beforeIcon = sp.getString(PrefKeys.BATTERY_DETAIL_BEFORE_ICON, null)
            return StatusBarConfig(
                centerShadeClock = centerShadeClock,
                // Older versions kept the size when the clock was no longer centered, where it did nothing.
                centerShadeClockScale = (if (sp.contains(PrefKeys.SHADE_CLOCK_SCALE)) sp.getFloat(PrefKeys.SHADE_CLOCK_SCALE, 1f)
                else sp.getFloat(PrefKeys.CENTER_SHADE_CLOCK_SCALE, 1f).takeIf { centerShadeClock } ?: 1f)
                    .takeIf { it.isFinite() }?.coerceIn(.7f, 1.3f) ?: 1f,
                centerShadeDatePattern = sp.getString(PrefKeys.CENTER_SHADE_DATE_PATTERN, "").orEmpty(),
                clockEnabled = sp.getBoolean(PrefKeys.CLOCK_ENABLED, false),
                clockGeekMode = sp.getBoolean(PrefKeys.CLOCK_GEEK_MODE, false),
                clockShowSeconds = sp.getBoolean(PrefKeys.CLOCK_SHOW_SECONDS, false),
                clockLeadingZero = sp.getBoolean(PrefKeys.CLOCK_LEADING_ZERO, false),
                clockShowAmPm = sp.getBoolean(PrefKeys.CLOCK_SHOW_AM_PM, false),
                clockFixedWidth = sp.getBoolean(PrefKeys.CLOCK_FIXED_WIDTH, true),
                clockDisableAnim = sp.getBoolean(PrefKeys.CLOCK_DISABLE_ANIM, false),
                clockFixColor = sp.getBoolean(PrefKeys.CLOCK_FIX_COLOR, false),
                clockHidePadDate = sp.getBoolean(PrefKeys.CLOCK_HIDE_PAD_DATE, false),
                clockPatternStatusBar = sp.getString(PrefKeys.CLOCK_PATTERN_STATUSBAR, "") ?: "",
                clockPatternBig = sp.getString(PrefKeys.CLOCK_PATTERN_BIG, "") ?: "",
                clockPatternDate = sp.getString(PrefKeys.CLOCK_PATTERN_DATE, "") ?: "",
                clockPatternLandscape = sp.getString(PrefKeys.CLOCK_PATTERN_LANDSCAPE, "") ?: "",
                clockPatternCcDate = sp.getString(PrefKeys.CLOCK_PATTERN_CC_DATE, "") ?: "",
                clockCustomSizeSp = sp.getFloat(PrefKeys.CLOCK_CUSTOM_SIZE, 0f).coerceIn(0f, 30f),
                clockPaddingStartDp = sp.getInt(PrefKeys.CLOCK_PADDING_START, -1).coerceIn(-1, 32),
                clockPaddingEndDp = sp.getInt(PrefKeys.CLOCK_PADDING_END, -1).coerceIn(-1, 32),
                clockLineSpacing = sp.getFloat(PrefKeys.CLOCK_LINE_SPACING, 1.0f).coerceIn(0.6f, 2.0f),
                clockAlignMode = sp.getInt(PrefKeys.CLOCK_ALIGN_MODE, 0).coerceIn(0, 2),
                clockSegmentsEnabled = sp.getBoolean(PrefKeys.CLOCK_SEGMENTS_ENABLED, false),
                clockSegments = sp.getString(PrefKeys.CLOCK_SEGMENTS, null) ?: DEFAULT_CLOCK_SEGMENTS,

                fileRevision = sp.getInt(PrefKeys.FILE_REVISION, 0),
                fontEnabled = sp.getBoolean(PrefKeys.FONT_ENABLED, false),
                fontMode = sp.getInt(PrefKeys.FONT_MODE, 0).coerceIn(0, 2),
                fontWeightClock = sp.getInt(PrefKeys.FONT_WEIGHT_CLOCK, 0).coerceIn(0, 900),
                fontWeightDate = sp.getInt(PrefKeys.FONT_WEIGHT_DATE, 0).coerceIn(0, 900),
                fontWeightBigClock = sp.getInt(PrefKeys.FONT_WEIGHT_BIG_CLOCK, 0).coerceIn(0, 900),
                fontWeightCcDate = sp.getInt(PrefKeys.FONT_WEIGHT_CC_DATE, 0).coerceIn(0, 900),
                fontWeightCarrier = sp.getInt(PrefKeys.FONT_WEIGHT_CARRIER, 0).coerceIn(0, 900),
                fontWeightMobileType = sp.getInt(PrefKeys.FONT_WEIGHT_MOBILE_TYPE, 0).coerceIn(0, 900),
                fontWeightBattery = sp.getInt(PrefKeys.FONT_WEIGHT_BATTERY, 0).coerceIn(0, 900),
                fontWeightNetSpeed = sp.getInt(PrefKeys.FONT_WEIGHT_NET_SPEED, 0).coerceIn(0, 900),

                mobileHideSim1 = sp.getBoolean(PrefKeys.MOBILE_HIDE_SIM1, false),
                mobileHideSim2 = sp.getBoolean(PrefKeys.MOBILE_HIDE_SIM2, false),
                mobileHideOnWifi = sp.getBoolean(PrefKeys.MOBILE_HIDE_ON_WIFI, false),
                mobileOnlyDataSim = sp.getBoolean(PrefKeys.MOBILE_ONLY_DATA_SIM, false),
                mobileHideNoSim = sp.getBoolean(PrefKeys.MOBILE_HIDE_NO_SIM, false),
                mobileRealSignalLevel = sp.getBoolean(PrefKeys.MOBILE_REAL_SIGNAL_LEVEL, false),
                mobileCustomTypeEnabled = sp.getBoolean(PrefKeys.MOBILE_CUSTOM_TYPE_ENABLED, false),
                mobileCustomTypeNames = parseMobileTypes(sp.getString(PrefKeys.MOBILE_CUSTOM_TYPE_MAP, null)),
                mobileStandaloneType = sp.getInt(PrefKeys.MOBILE_STANDALONE_TYPE, 0).coerceIn(0, 2),
                mobileTypeFontMode = sp.getInt(PrefKeys.MOBILE_TYPE_FONT_MODE, 0).coerceIn(0, 5),
                mobileTypeFontWeight = sp.getInt(PrefKeys.MOBILE_TYPE_FONT_WEIGHT, 0).coerceIn(0, 900),
                mobileTypeWidthScale = sp.getFloat(PrefKeys.MOBILE_TYPE_WIDTH_SCALE, 1.0f).coerceIn(0.65f, 1.30f),
                fiveGa = FiveGaStyle(
                    enabled = sp.getBoolean(PrefKeys.FIVE_GA_ENABLED, false),
                    size = sp.getInt(PrefKeys.FIVE_GA_SIZE, defaultA.size).coerceIn(FiveGaStyle.SIZE),
                    width = sp.getInt(PrefKeys.FIVE_GA_WIDTH, defaultA.width).coerceIn(FiveGaStyle.WIDTH),
                    lift = sp.getInt(PrefKeys.FIVE_GA_LIFT, defaultA.lift).coerceIn(FiveGaStyle.LIFT),
                    spacing = sp.getInt(PrefKeys.FIVE_GA_SPACING, defaultA.spacing).coerceIn(FiveGaStyle.SPACING)
                ),
                mobileTypeSizeSp = sp.getFloat(PrefKeys.MOBILE_TYPE_SIZE, 0f).coerceIn(0f, 22f),
                mobileTypeOffsetYDp = sp.getFloat(PrefKeys.MOBILE_TYPE_OFFSET_Y, 0f).coerceIn(-6f, 6f),
                mobileSwapTypeSignal = sp.getBoolean(PrefKeys.MOBILE_SWAP_TYPE_SIGNAL, false),
                mobileHideType = sp.getBoolean(PrefKeys.MOBILE_HIDE_TYPE, false),
                mobileHideTypeOnWifi = sp.getBoolean(
                    PrefKeys.MOBILE_HIDE_TYPE_ON_WIFI,
                    sp.getBoolean(PrefKeys.STACKED_SIGNAL_HIDE_ON_WIFI, false)
                ),
                mobileHideActivity = sp.getBoolean(PrefKeys.MOBILE_HIDE_ACTIVITY, false),
                mobileHideRoam = sp.getBoolean(PrefKeys.MOBILE_HIDE_ROAM, false),
                mobileHideSmallRoam = sp.getBoolean(PrefKeys.MOBILE_HIDE_SMALL_ROAM, false),
                mobileDisableGlobalRoam = sp.getBoolean(PrefKeys.MOBILE_DISABLE_GLOBAL_ROAM, false),
                mobileHideVolte = sp.getBoolean(PrefKeys.MOBILE_HIDE_VOLTE, false),
                mobileHideVolteNoService = sp.getBoolean(PrefKeys.MOBILE_HIDE_VOLTE_NO_SVC, false),
                mobileHideVowifi = sp.getBoolean(PrefKeys.MOBILE_HIDE_VOWIFI, false),
                mobileHideHd = sp.getBoolean(PrefKeys.MOBILE_HIDE_HD, false),

                stackedSignalEnabled = sp.getBoolean(PrefKeys.STACKED_SIGNAL_ENABLED, false),
                stackedSignalStyle = sp.getInt(PrefKeys.STACKED_SIGNAL_STYLE, 0).coerceIn(0, 3),
                stackedSignalScale = sp.getFloat(PrefKeys.STACKED_SIGNAL_SCALE, 1.0f).coerceIn(0.6f, 1.5f),
                stackedSignalFgAlpha = sp.getFloat(PrefKeys.STACKED_SIGNAL_FG_ALPHA, 1.0f).coerceIn(0.2f, 1.0f),
                stackedSignalBgAlpha = sp.getFloat(PrefKeys.STACKED_SIGNAL_BG_ALPHA, 0.35f).coerceIn(0.1f, 0.9f),
                stackedSignalErrAlpha = sp.getFloat(PrefKeys.STACKED_SIGNAL_ERR_ALPHA, 0.55f).coerceIn(0.1f, 1.0f),
                stackedSignalShowSmallType = sp.getBoolean(PrefKeys.STACKED_SIGNAL_SHOW_SMALL_TYPE, true),
                stackedSignalShowLargeType = sp.getBoolean(PrefKeys.STACKED_SIGNAL_SHOW_LARGE_TYPE, false),
                stackedSignalLargeTypeOffsetY = sp.getFloat(PrefKeys.STACKED_SIGNAL_LARGE_TYPE_OFFSET_Y, 0f).coerceIn(-6f, 6f),
                stackedSignalCondensedFont = sp.getInt(PrefKeys.STACKED_SIGNAL_CONDENSED_FONT, 0).coerceIn(0, 1),
                stackedSignalHideDisconnected = sp.getBoolean(PrefKeys.STACKED_SIGNAL_HIDE_DISCONNECTED, false),
                stackedSignalHideOnWifi = sp.getBoolean(PrefKeys.STACKED_SIGNAL_HIDE_ON_WIFI, false),

                wifiStandardMode = sp.getInt(PrefKeys.WIFI_STANDARD_MODE, 0).coerceIn(0, 3),
                wifiStandardCustomMap = sp.getString(PrefKeys.WIFI_STANDARD_CUSTOM_MAP, "4:4,5:5,6:6,7:7") ?: "4:4,5:5,6:6,7:7",
                wifiHideActivity = sp.getBoolean(PrefKeys.WIFI_HIDE_ACTIVITY, false),
                wifiActivityRight = sp.getBoolean(PrefKeys.WIFI_ACTIVITY_RIGHT, false),
                wifiHideUnavailable = sp.getBoolean(PrefKeys.WIFI_HIDE_UNAVAILABLE, false),
                wifiPaddingStartDp = sp.getInt(PrefKeys.WIFI_PADDING_START, -1).coerceIn(-1, 24),
                wifiPaddingEndDp = sp.getInt(PrefKeys.WIFI_PADDING_END, -1).coerceIn(-1, 24),
                wifiSwapMobile = sp.getBoolean(PrefKeys.WIFI_SWAP_MOBILE, false),
                wifiCustomIconStyle = sp.getInt(PrefKeys.WIFI_CUSTOM_ICON_STYLE, 0).coerceIn(0, 5),
                wifiCustomIconScale = sp.getFloat(PrefKeys.WIFI_CUSTOM_ICON_SCALE, 1.0f).coerceIn(0.6f, 1.5f),

                batteryStyleStatusBar = sp.getInt(PrefKeys.BATTERY_STYLE_SB, 0).coerceIn(0, 6),
                batteryStyleControlCenter = sp.getInt(PrefKeys.BATTERY_STYLE_CC, 0).coerceIn(0, 6),
                batteryHideChargingIcon = sp.getBoolean(PrefKeys.BATTERY_HIDE_CHARGING, false),
                batterySwapIconPercent = sp.getBoolean(PrefKeys.BATTERY_SWAP_ICON_PERCENT, false),
                batteryPercentSizeSp = sp.getFloat(PrefKeys.BATTERY_PERCENT_SIZE, 0f).coerceIn(0f, 24f),
                batteryInsideSizeSp = sp.getFloat(PrefKeys.BATTERY_INSIDE_SIZE, 0f).coerceIn(0f, 20f),
                batteryIconScale = sp.getFloat(PrefKeys.BATTERY_ICON_SCALE, 1.0f).coerceIn(0.6f, 1.6f),
                batteryIconScaleWithInsideText = sp.getBoolean(PrefKeys.BATTERY_ICON_SCALE_WITH_INSIDE_TEXT, true),
                batteryMarkMode = sp.getInt(PrefKeys.BATTERY_MARK_MODE, 0).coerceIn(0, 2),
                batteryMarkOffsetYDp = sp.getFloat(PrefKeys.BATTERY_MARK_OFFSET_Y, 0f).coerceIn(-6f, 6f),
                batteryPaddingStartDp = sp.getInt(PrefKeys.BATTERY_PADDING_START, -1).coerceIn(-1, 24),
                batteryPaddingEndDp = sp.getInt(PrefKeys.BATTERY_PADDING_END, -1).coerceIn(-1, 24),

                batteryDetailEnabled = sp.getBoolean(PrefKeys.BATTERY_DETAIL_ENABLED, false),
                batteryDetailShowTemp = sp.getBoolean(PrefKeys.BATTERY_DETAIL_SHOW_TEMP, true),
                batteryDetailTempSource = sp.getInt(PrefKeys.BATTERY_DETAIL_TEMP_SOURCE, 0).coerceIn(0, 3),
                batteryDetailShowCurrent = sp.getBoolean(PrefKeys.BATTERY_DETAIL_SHOW_CURRENT, true),
                batteryDetailShowPower = sp.getBoolean(PrefKeys.BATTERY_DETAIL_SHOW_POWER, true),
                batteryDetailChargingOnly = sp.getBoolean(PrefKeys.BATTERY_DETAIL_CHARGING_ONLY, false),
                batteryDetailDualRow = sp.getBoolean(PrefKeys.BATTERY_DETAIL_DUAL_ROW, true),
                batteryDetailLeftSide = sp.getBoolean(PrefKeys.BATTERY_DETAIL_LEFT_SIDE, false),
                batteryDetailAfterClock = sp.getBoolean(PrefKeys.BATTERY_DETAIL_AFTER_CLOCK, false),
                batteryDetailBeforeIcon = beforeIcon?.takeIf { it in StatusBarCatalog.batteryDetailIcons }.orEmpty(),
                batteryDetailReverse = sp.getBoolean(PrefKeys.BATTERY_DETAIL_REVERSE, false),
                batteryDetailPositiveCurrent = sp.getBoolean(PrefKeys.BATTERY_DETAIL_POSITIVE_CURRENT, true),
                batteryDetailCurrentRatio = sp.getInt(PrefKeys.BATTERY_DETAIL_CURRENT_RATIO, 0).coerceIn(0, 2),
                batteryDetailDecimalTemp = sp.getBoolean(PrefKeys.BATTERY_DETAIL_DECIMAL_TEMP, true),
                batteryDetailHideUnit = sp.getBoolean(PrefKeys.BATTERY_DETAIL_HIDE_UNIT, false),
                batteryDetailRefreshSec = sp.getInt(PrefKeys.BATTERY_DETAIL_REFRESH_SEC, 2).coerceIn(1, 10),
                batteryDetailTextSizeSp = sp.getFloat(PrefKeys.BATTERY_DETAIL_TEXT_SIZE, 8.0f).coerceIn(6f, 16f),
                batteryDetailBold = sp.getBoolean(PrefKeys.BATTERY_DETAIL_BOLD, false),
                batteryDetailFixedWidth = sp.getBoolean(PrefKeys.BATTERY_DETAIL_FIXED_WIDTH, true),

                netSpeedEnabled = sp.getBoolean(PrefKeys.NET_SPEED_ENABLED, false),
                netSpeedStyle = sp.getInt(PrefKeys.NET_SPEED_STYLE, 0).coerceIn(0, 6),
                netSpeedUnitStyle = sp.getInt(PrefKeys.NET_SPEED_UNIT_STYLE, 0).coerceIn(0, 4),
                netSpeedRefreshSec = sp.getInt(PrefKeys.NET_SPEED_REFRESH_SEC, 2).coerceIn(1, 6),
                netSpeedScale = sp.getFloat(PrefKeys.NET_SPEED_SCALE, 1.0f).coerceIn(0.6f, 1.5f),
                netSpeedAutoHide = sp.getBoolean(PrefKeys.NET_SPEED_AUTO_HIDE, false),
                netSpeedHideThresholdKb = sp.getInt(PrefKeys.NET_SPEED_HIDE_THRESHOLD_KB, 10)
                    .coerceIn(0, MAX_NET_SPEED_THRESHOLD_KB),
                netSpeedSwapIcon = sp.getBoolean(PrefKeys.NET_SPEED_SWAP_ICON, false),
                netSpeedAlignMode = sp.getInt(PrefKeys.NET_SPEED_ALIGN_MODE, 1).coerceIn(0, 2),

                ignoreSysIconHide = sp.getBoolean(PrefKeys.IGNORE_SYS_ICON_HIDE, false),
                hiddenStatusBarSlots = csvList(sp.getString(PrefKeys.ICON_HIDE_SB_SLOTS, "")).toSet(),
                hiddenControlCenterSlots = csvList(sp.getString(PrefKeys.ICON_HIDE_CC_SLOTS, "")).toSet(),
                alarmPreRingHours = sp.getInt(PrefKeys.ALARM_PRE_RING_HOURS, 0).coerceIn(0, 24),
                iconCustomOrderEnabled = sp.getBoolean(PrefKeys.ICON_CUSTOM_ORDER_ENABLED, false),
                iconCustomOrder = parseCsvList(sp.getString(PrefKeys.ICON_CUSTOM_ORDER_LIST, null), StatusBarCatalog.defaultIconOrder),
                iconAutoMoveInvisible = sp.getBoolean(PrefKeys.ICON_AUTO_MOVE_INVISIBLE, false),

                leftContainerEnabled = sp.getBoolean(PrefKeys.LEFT_CONTAINER_ENABLED, false),
                leftContainerUnlockedOnly = sp.getBoolean(PrefKeys.LEFT_CONTAINER_UNLOCKED_ONLY, false),
                leftContainerSlots = if (leftSlotsRaw == null) setOf("alarm_clock", "zen", "volume") else csvList(leftSlotsRaw).toSet(),
                leftContainerBlockSlots = csvList(sp.getString(PrefKeys.LEFT_CONTAINER_BLOCK_SLOTS, "")).toSet(),

                compoundIconEnabled = sp.getBoolean(PrefKeys.COMPOUND_ICON_ENABLED, false),
                compoundIconPriority = parseCsvList(sp.getString(PrefKeys.COMPOUND_ICON_PRIORITY, null), StatusBarCatalog.defaultCompoundPriority),

                notifMaxIcons = sp.getInt(PrefKeys.NOTIF_MAX_ICONS, 0).coerceIn(0, 12),
                notifTwoLines = sp.getBoolean(PrefKeys.NOTIF_TWO_LINES, false),
                notifIconScale = sp.getFloat(PrefKeys.NOTIF_ICON_SCALE, 0.78f).coerceIn(0.5f, 1f),
                notifPlainIcons = sp.getBoolean(PrefKeys.NOTIF_PLAIN_ICONS, false),
                notifGlyphs = sp.getBoolean(PrefKeys.NOTIF_GLYPHS, false),
                notifGlyphOwnFirst = sp.getBoolean(PrefKeys.NOTIF_GLYPH_OWN_FIRST, true),
                notifGlyphSkip = packageList(sp.getString(PrefKeys.NOTIF_GLYPH_SKIP, "").orEmpty()).joinToString(","),
                rowScale = sp.getFloat(PrefKeys.ROW_SCALE, 1.0f).coerceIn(0.6f, 1.4f),
                rowOffsetYDp = sp.getFloat(PrefKeys.ROW_OFFSET_Y, 0f).coerceIn(-8f, 8f),
                rowLeftMarginDp = sp.getFloat(PrefKeys.ROW_LEFT_MARGIN, 0f).coerceIn(-24f, 24f),
                rowRightMarginDp = sp.getFloat(PrefKeys.ROW_RIGHT_MARGIN, 0f).coerceIn(-24f, 24f),
                dualRowEnabled = sp.getBoolean(PrefKeys.DUAL_ROW_ENABLED, false),
                dualRowLayoutCode = sp.getString(PrefKeys.DUAL_ROW_LAYOUT, "") ?: "",
                dualRowTopScale = sp.getFloat(PrefKeys.DUAL_ROW_TOP_SCALE, 1f).coerceIn(0.6f, 1.2f),
                dualRowBottomScale = sp.getFloat(PrefKeys.DUAL_ROW_BOTTOM_SCALE, 1f).coerceIn(0.6f, 1.2f),
                dualRowDistanceDp = sp.getFloat(PrefKeys.DUAL_ROW_DISTANCE, DEFAULT_DUAL_ROW_DISTANCE_DP).coerceIn(12f, 28f),
                dualRowItemGapDp = sp.getFloat(PrefKeys.DUAL_ROW_ITEM_GAP, 4f).coerceIn(0f, 12f),
                dualRowBottomInsetDp = sp.getFloat(PrefKeys.DUAL_ROW_BOTTOM_INSET, 0f).coerceIn(0f, 32f),
                fusedIconEnabled = sp.getBoolean(PrefKeys.FUSED_ICON_ENABLED, false),
                fusedIconCode = sp.getString(PrefKeys.FUSED_ICON_STYLE, "") ?: "",
                fusedInTwoRows = sp.getBoolean(PrefKeys.FUSED_ICON_TWO_ROWS, true),
                fusedHidesOriginals = sp.getBoolean(PrefKeys.FUSED_ICON_HIDE_ORIGINALS, true),

                islandUnlockWhitelist = sp.getBoolean(PrefKeys.ISLAND_UNLOCK_WHITELIST, false),
                islandUnlockMediaMiniWindow = sp.getBoolean(PrefKeys.ISLAND_UNLOCK_MEDIA_MINIWINDOW, false),
                hideStrongToast = sp.getBoolean(PrefKeys.HIDE_STRONG_TOAST, false),
                islandAlwaysOn = sp.getBoolean(PrefKeys.ISLAND_ALWAYS_ON, false),
                islandAlwaysOnWidthDp = sp.getInt(PrefKeys.ISLAND_ALWAYS_ON_WIDTH_DP, 118).coerceIn(76, 190),
                islandAlwaysOnHeightDp = sp.getInt(PrefKeys.ISLAND_ALWAYS_ON_HEIGHT_DP, 28).coerceIn(18, 40),
                islandAlwaysOnTopMarginDp = sp.getInt(PrefKeys.ISLAND_ALWAYS_ON_TOP_MARGIN_DP, 0).coerceIn(-6, 14),
                islandTapFeedback = sp.getBoolean(PrefKeys.ISLAND_TAP_FEEDBACK, true),

                gestureSingleTap = KeyTrigger.STATUS_TAP.readStatusBar(sp.getInt(PrefKeys.GESTURE_SINGLE_TAP_ACTION, 0), sp.getString(KeyTrigger.STATUS_TAP.key, "")),
                gestureDoubleTap = KeyTrigger.STATUS_DOUBLE_TAP.readStatusBar(sp.getInt(PrefKeys.GESTURE_DOUBLE_TAP_ACTION, 0), sp.getString(KeyTrigger.STATUS_DOUBLE_TAP.key, "")),

                regionSamplingMode = sp.getInt(PrefKeys.REGION_SAMPLING_MODE, 0).coerceIn(0, 2)
            ).run {
                if (beforeIcon == null) withIconsAfterBatteryDetail(sp.getInt(PrefKeys.BATTERY_DETAIL_ICONS_AFTER, 0)) else this
            }
        }
    }
}
