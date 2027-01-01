package com.eggfine.hypergo.hook.compat

import java.lang.reflect.Modifier

/** Security. */
internal object SecurityCenterTargets : AppTargets("com.miui.securitycenter", "13.8.0-261020.0.1", "13.8.1-261023.0.1") {
    private const val OLD = "13.8.0-261020.0.1"
    private const val SCORE = "com.miui.securityscan.scanner.ScoreManager"
    private const val MAIN = "com.miui.securityscan.MainFragment"
    private const val CONFIRM = "com.miui.wakepath.ui.ConfirmStartActivity"
    private const val DETAILS = "com.miui.appmanager.fragment.ApplicationsDetailsFragment"
    private const val VERIFY = "com.miui.permcenter.install.AdbInstallVerifyActivity"
    private const val GRID = "com.miui.common.card.models.FuncGrid6CardModel\$FuncGrid6ViewHolder"
    private const val PERMISSION = "com.miui.permcenter.privacymanager.InterceptPermissionFragment"

    val splash = type("sc_screen_ad_utils") {
        like(only = true) { strings("ScreenAdUtils", "adSwitchOff") }
        build(OLD, "gk.u")
    }
    val cards = type("sc_func_grid6_vh") {
        name(GRID)
        like(only = true) { strings("FuncGrid6ViewHolder", "appmanager_red") }
    }

    /** The score, and what is taken off it. */
    val score = method("sc_score_get_current", INT, emptyList()) {
        like(only = true) { of(SCORE); numbers(41, 100, 0) }
        build(OLD, SCORE, "j")
    }
    val predictedLoss = method("sc_score_minus_predict", INT, emptyList()) {
        like(only = true) { of(SCORE); strings("getMinusPredictScore") }
        build(OLD, SCORE, "q")
    }
    val junkLoss = method("sc_score_cache_minus", INT, emptyList()) {
        like(only = true) { of(SCORE); numbers(259200000L, 172800000L, 86400000L, 43200000L, 21600000L) }
        build(OLD, SCORE, "f")
    }
    val readScore = method("sc_pref_score_get", INT, listOf(CONTEXT)) {
        like(only = true) { strings("key_score_in_security") }
        build(OLD, "zi.z", "s")
    }
    val writeScore = method("sc_pref_score_set", VOID, listOf(CONTEXT, INT)) {
        like(only = true) { strings("key_score_in_security") }
        build(OLD, "zi.z", "p0")
    }
    val warnsOfApps = method("sc_pref_risk_warning", BOOLEAN, emptyList(), isStatic = true) {
        like(only = true) { strings("key_risk_application_warning_enable") }
        build(OLD, "zi.z", "j")
    }

    val startScan = method("sc_main_start_scan", VOID, emptyList()) {
        like(only = true) { of(MAIN); strings("incremental_scan_fg", "scan") }
        build(OLD, MAIN, "f3")
    }
    val handleMessage = method("sc_main_handle_msg", VOID, listOf("android.os.Message")) {
        like(only = true) { of(MAIN); strings("update score after incremental scan: ") }
        build(OLD, MAIN, "A")
    }
    val optimize = method("sc_main_optimize_click", VOID, listOf(INT)) {
        like(only = true) { of(MAIN); strings("optimize", "optimize_content") }
        build(OLD, MAIN, "A2")
    }
    val askBeforeExit = method("sc_main_exit_dialog", VOID, listOf(BOOLEAN)) {
        like(only = true) { of(MAIN); numbers(3, 6, 9) }
        build(OLD, MAIN, "b2")
    }

    /** Answers whether an app may open another. */
    val answerStart = method("sc_wakepath_confirm_allow", VOID, listOf(BOOLEAN)) {
        like(only = true) { of(CONFIRM); strings("remountFileException!") }
        build(OLD, CONFIRM, "J0")
    }

    /** The row for battery saver in the details of an app, which only gets `true` for apps of the user. */
    val showBatteryRow = method("sc_app_detail_battery_row", VOID, listOf(BOOLEAN)) {
        like(only = true) { of(DETAILS); strings("app_management_pref") }
        build(OLD, DETAILS, "X2")
    }
    val showLoaded = method("sc_app_detail_loaded", VOID, count = 2, isStatic = false) {
        like(only = true) { of(DETAILS); strings("00004", "enter_way") }
        build(OLD, DETAILS, "z3")
    }

    /** `PowerNoticeUI` */
    val showLowBattery = method("sc_power_low_battery_dialog", VOID, emptyList()) {
        like(only = true) { strings("low_battery_dialog_disabled", "PowerNoticeUI") }
        build(OLD, "oh.v", "R0")
    }
    val playLowBattery = method("sc_power_low_battery_sound", VOID, emptyList()) {
        like(only = true) { strings("low_battery_sound", "playLowBatterySound") }
        build(OLD, "oh.v", "D0")
    }

    /** What comes in place of the dialog while the screen is off or lies on its side. Its channel plays the same sound. */
    val notifyLowBattery = method("sc_power_low_battery_notice", VOID, listOf(CONTEXT, INT), isStatic = true) {
        like(only = true) { strings("LowBatteryNotification", "batteryNoticeNew") }
        build(OLD, "oh.x", "f0")
    }

    val sidebarApps = method("sc_sidebar_recommend_loader", ARRAY_LIST, emptyList()) {
        like(only = true) { strings("ANTI.V2RecommendLoader", " recommend apps (social=") }
        build(OLD, "f4.l0", "b")
    }

    /** `GameToastWindowManager` */
    val gameToasts = type("sc_game_toast_wm") {
        like(only = true) { strings("GameToastWindowManager", "showWildModeToastView: ") }
        build(OLD, "ub.a1")
    }
    val showGameToast = listOf(
        method("sc_game_wild_toast", VOID) {
            like(only = true) { of(gameToasts); strings("showWildModeToastView: ") }
            build(OLD, "ub.a1", "X")
        },
        method("sc_game_new_wild_toast", VOID) {
            like(only = true) { of(gameToasts); strings("showNewWildModeToastView: ") }
            build(OLD, "ub.a1", "V")
        },
        method("sc_game_window_toast", VOID) {
            like(only = true) { of(gameToasts); strings("showWindowToastView: mHandler is null") }
            build(OLD, "ub.a1", "Z")
        },
        method("sc_game_new_win_toast", VOID) {
            like(only = true) { of(gameToasts); strings("showNewWindowToastView: ") }
            build(OLD, "ub.a1", "W")
        }
    )
    val boardTemperature = method("sc_video_toolbox_board_temp", FLOAT, emptyList()) {
        like(only = true) { strings("VideoToolboxTempMonitor", "read board temp fail, node=") }
        build(OLD, "hb.m", "q")
    }

    /** Take accessibility services away. */
    val dropServices = method("sc_a11y_batch_remove", LIST, listOf(LIST)) {
        like(only = true) { strings("enabled_accessibility_services") }
        build(OLD, "v4.c", "i")
    }
    val dropService = method("sc_a11y_single_close", VOID, listOf(CONTEXT, STRING, STRING)) {
        like(only = true) { strings("AccessibilityUtils", "failed to close accessibility") }
        build(OLD, "n6.a", "b")
    }

    /** Installing over USB: what stands between the switch and turning it on. */
    val askForAccount = method("sc_adb_verify_login", VOID, listOf("android.os.Bundle")) {
        like(only = true) { of(VERIFY); strings("passportapi", "com.xiaomi") }
        build(OLD, VERIFY, "y0")
    }
    val askForNetwork = method("sc_adb_verify_network", VOID, emptyList()) {
        like(only = true) { of(VERIFY); calls("Landroid/view/View;->inflate(Landroid/content/Context;ILandroid/view/ViewGroup;)Landroid/view/View;") }
        build(OLD, VERIFY, "C0")
    }

    val applyInstallSwitch = method("sc_adb_verify_apply", VOID, emptyList()) {
        like(only = true) { of(VERIFY); callsInto("com.miui.permcenter.install.AdbInputApplyActivity", BOOLEAN) }
        build(OLD, VERIFY, "z0")
    }

    /** The seconds one has to wait before a permission can be given. */
    val waitForPermission = listOf("com.miui.permcenter.privacymanager.InterceptBaseFragment", PERMISSION).map { fragment ->
        method("sc_permission_wait_${fragment.substringAfterLast('.')}", INT, emptyList()) {
            like(only = true) { of(fragment); modifiers(Modifier.PROTECTED) }
            build(OLD, fragment, "g0")
        }
    }
    val setUpPermission = method("sc_permission_view", VOID, listOf(VIEW), isStatic = false) {
        like(only = true) { of(PERMISSION); calls("Landroid/app/Activity;->isInMultiWindowMode()Z") }
        build(OLD, PERMISSION, "i0")
    }

    /** `PowerRankHelperHolder` */
    val power = type("sc_power_rank_holder") {
        like(only = true) { strings("not support screenPowerSplit", "PowerRankHelperHolder") }
        build(OLD, "com.miui.powercenter.legacypowerrank.f")
    }
    val powerRows = type("sc_power_history_rows") {
        like(only = true) { strings("other-displayName empty") }
        build(OLD, "com.miui.powercenter.batteryhistory.u")
    }
    val hidesSystemPower = method("sc_power_hide_android_sys", BOOLEAN, emptyList()) {
        like(only = true) { of(power); strings("ishtar", "nuwa", "fuxi") }
        build(OLD, "com.miui.powercenter.legacypowerrank.f", "o")
    }
    val refreshPower = method("sc_power_refresh_stats", VOID, emptyList()) {
        like(only = true) { of(power); strings("refreshStats throttled, age=") }
        build(OLD, "com.miui.powercenter.legacypowerrank.f", "s")
    }
    val computePower = method("sc_power_compute_stats", VOID, emptyList(), isStatic = true) {
        like(only = true) { of(power); strings("refreshStats begin", "getMiscUsageList") }
        build(OLD, "com.miui.powercenter.legacypowerrank.f", "t")
    }
}

/** Scans apps for viruses, and reports a lot. */
internal object GuardProviderTargets : AppTargets("com.miui.guardprovider", "3.1.9-20261023.0", "3.1.11-20261127.0") {
    private const val OLD = "3.1.9-20261023.0"
    private const val NEW = "3.1.11-20261127.0"
    private const val APP = "com.miui.guardprovider.GuardApplication"

    /** Asks whether an app is wanted, and has it uploaded then. */
    val collect = method("guard_collect_package", params = listOf(CONTEXT, "java.lang.Object"), isStatic = false) {
        like { of("com.miui.guardprovider.action.impl.CollectPackagesAction"); strings("check API error: ") }
    }
    val upload = method("guard_upload_work", params = emptyList(), isStatic = false) {
        like(upTo(OLD)) { of("com.miui.guardprovider.action.impl.PackageUploadWorker"); strings("PackageUploadWorker", "apkHash") }
        absent(since(NEW), "is no longer a class of its own, and only #guard_collect_package starts it")
    }

    /** `DeviceStateReporter` */
    val hasRootManager = method("guard_has_root_manager", BOOLEAN, listOf(APP), isStatic = true) {
        like { strings("DeviceStateReporter", "root manager found: ") }
        build(OLD, "af2", "n")
    }

    /** Runs many things by their number. The report is the one that is given the app. */
    val report = method("guard_report_state", VOID, emptyList(), isStatic = false) {
        like { name("run"); strings("DeviceStateReporter", "Reported device_state anomaly") }
        build(OLD, "a3", "run")
    }

    /** `MiEngineUtils`: asks the cloud about an app. */
    val askCloud = method("guard_ask_cloud", count = 2, isStatic = true) {
        like { strings("MiEngineUtils", "getAntiDefraudInfo packageName : ") }
        build(OLD, "ar3", "g")
    }
}

internal object TrustServiceTargets : AppTargets("com.xiaomi.trustservice", "1.2.260901", "1.2.260914") {
    val deviceStatus = method("trust_device_status", VOID, count = 4, isStatic = false) {
        like { name("getDeviceStatus") }
        build("1.2.260901", "X0.b", "getDeviceStatus")
    }
}

/** Game Turbo. */
internal object SecurityAddTargets : AppTargets("com.miui.securityadd", "9.52.56-261030.0.1") {
    private const val XUNYOU = "com.miui.gamebooster.xunyou.XunyouNewUserDialogHelper"

    val configuration = method("secadd_gb_config_json", STRING, listOf(CONTEXT)) {
        name("com.miui.gamebooster.SysInfoUtil", "getConfigrationJson")
        like(only = true) { strings("is_international", "gpu_enable") }
    }
    val offerXunyou = method("secadd_xunyou_new_user_dlg", VOID, listOf(ACTIVITY)) {
        name(XUNYOU, "showXunyouNewUserDialog")
        like(only = true) { strings("gt_xunyou_net_privacy_alter_not_show") }
    }
    val askXunyouPrivacy = method("secadd_xunyou_privacy", VOID, listOf(ACTIVITY)) {
        name(XUNYOU, "showPrivacyConfirmDialog")
    }
}
