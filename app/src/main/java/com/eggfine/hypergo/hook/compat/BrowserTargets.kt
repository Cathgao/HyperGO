package com.eggfine.hypergo.hook.compat

/** Mi Browser, whose own classes keep their names. */
internal object BrowserTargets : AppTargets("com.android.browser", "20.32.1021111") {
    private const val APP = "com.android.browser"
    private const val KNOWN = "20.32.1021111"
    private const val SPLASH = "$APP.splash.SplashAdManager"
    private const val SYSTEM_SPLASH = "com.msa.sdk.core.splash.SystemSplashAd"
    private const val PUSH = "$APP.push.OpenPuhDialogManager"

    /** `KvPrefs`, with a method for each switch. */
    val switches = type("brw_kvprefs_cls") {
        name("miui.browser.util.prefs.KvPrefs")
        like { strings("pref_ad_open_ad_more", "ad_app_download_exit_switch") }
    }

    /** Switches for advertising and recommendations. */
    val adSwitches = listOf(
        switch("brw_kv_hot_spot", "default_page_real_time_hot_spot_switch", "p0"),
        switch("brw_kv_guess_want", "default_page_guess_you_want_switch", "o0"),
        switch("brw_kv_ad_dl_exit", "ad_app_download_exit_switch", "i5"),
        switch("brw_kv_ad_dl_push", "ad_app_download_push_switch", "h5"),
        switch("brw_kv_ad_dl_home", "ad_app_download_home_switch", "g5"),
        switch("brw_kv_rec_popup", "rec_popup_card_switch", "j6")
    )

    /** Whether the search engine can be chosen in the search field. */
    val canChooseEngine = switch("brw_kv_show_sug_switch", "pref_show_sug_switch_view", "y6")

    val openThirdApp = method("brw_splash_third_open", VOID) {
        name(SPLASH, "onTrackAppOpenThird")
        like { of(SPLASH); strings("onTrackAppOpenThird appLaunchWay:") }
    }
    val hasSystemSplash = method("brw_msa_passive_splash", BOOLEAN) {
        name(SYSTEM_SPLASH, "getIsSupportPassiveSplashAd")
        like { of(SYSTEM_SPLASH); strings("SystemSplashAd", "support_passive") }
    }
    val askForPush = method("brw_open_push_dlg", VOID) {
        name(PUSH, "checkShow")
        like { of(PUSH); strings("pref_push_pop_dialog") }
    }
    val checkUpdate = type("brw_market_check_update_task") {
        name("com.market.sdk.XiaomiUpdateAgent\$CheckUpdateTask")
        like { strings("MarketUpdateAgent", "packageName") }
    }
    val simpleHome = type("brw_simple_home_layout") {
        name("$APP.homepage.SimpleVersionHomeLayout")
        like { strings("hot_card_tag_click") }
    }
    val isDebug = method("brw_settings_get_debug", BOOLEAN, emptyList()) {
        name("$APP.BrowserSettings", "getDebugMode")
        like { of("$APP.BrowserSettings"); strings("pref_key_debug_mode") }
    }

    private fun switch(key: String, setting: String, name: String) = method(key, BOOLEAN, emptyList()) {
        like { of(switches); strings(setting) }
        build(KNOWN, "miui.browser.util.prefs.KvPrefs", name)
    }
}
