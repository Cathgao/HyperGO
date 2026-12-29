package com.eggfine.hypergo.hook.compat

/** Themes. Its classes keep their names, and its methods get strange ones. */
internal object ThemeManagerTargets : AppTargets("com.android.thememanager", "11.5.6.0", "11.6.0.0") {
    private const val APP = "com.android.thememanager"
    private const val OLD = "11.5.6.0"
    private const val TABS = "$APP.ThemeResourceTabActivity"
    private const val CLASSIC = "$APP.activity.LocalResourceListFragment"
    private const val MINE = "$APP.mine.local.view.fragment.LocalThemeFragment"
    private const val DRM = "$APP.controller.online.DrmService"
    private const val HELPER = "$APP.basemodule.resource.ResourceHelper"
    private const val COMPATIBLE = "$APP.miuixcompat.MIUIXCompatUtil"
    private const val RESOURCE = "$APP.basemodule.resource.model.Resource"
    private const val GUESTS = "$APP.detail.theme.util.AnonymousUseManager"
    private const val UTILS = "$APP.basemodule.utils.MiuiUtils"

    val showSplash = method("thm_tab_try_splash", VOID, emptyList()) {
        like { of(TABS); strings("trySplash: calling package = ", "tryAdSplash : start") }
        build(OLD, TABS, "uj2j")
    }

    /** Counts what someone without an account has used. */
    val guests = type("thm_anon_use_mgr") {
        name(GUESTS)
        like { strings("anonymous_use_resources") }
    }

    /** The button for importing at the end of the old list. */
    val classicFooter = method("thm_classic_local_footer", VIEW, emptyList()) {
        absent(Span.ALL, "the old list has no such button any more")
        like(Span.UNSEEN) { of(CLASSIC); strings("getFooterView mActivityRef.get() is recycle", "category_type") }
    }
    val addImport = method("thm_mine_local_attach_import", VOID, emptyList(), isStatic = false) {
        like { of(MINE); calls("Landroidx/fragment/app/Fragment;->getView()Landroid/view/View;") }
        build(OLD, MINE, "kt06")
    }
    val checkRights = method("thm_drm_service_check_rights", "miui.drm.DrmManager\$DrmResult", listOf(RESOURCE)) {
        like { of(DRM) }
        build(OLD, DRM, "q")
    }

    /** Whether the phone is on the list of those with AI wallpapers. */
    val hasAiWallpaper = methods("thm_ai_wallpaper_gates", BOOLEAN, emptyList(), isStatic = true) {
        like { of(UTILS); calls("Ljava/util/Set;->contains(Ljava/lang/Object;)Z") }
        build(OLD, UTILS to "t", UTILS to "wvg")
    }

    /** Whether the version of a theme fits. */
    val fitsPlatform = method("thm_res_helper_platform_ver", BOOLEAN, listOf(INT, STRING), isStatic = true) {
        like { of(HELPER) }
        build(OLD, HELPER, "yz")
    }
    val fitsComponent = method("thm_miuix_comp_compat", BOOLEAN, isStatic = true) {
        like { of(COMPATIBLE); strings("checkComponentCompatible not compatible for :") }
        build(OLD, COMPATIBLE, "toq")
    }
    val fitsVersion = method("thm_miuix_float_version", BOOLEAN, listOf(STRING, FLOAT), isStatic = true) {
        like { of(COMPATIBLE) }
        build(OLD, COMPATIBLE, "fu4")
    }
    val hasV12 = method("thm_miuix_v12_subres", BOOLEAN, isStatic = true) {
        like { of(COMPATIBLE); strings("_v12") }
        build(OLD, COMPATIBLE, "i")
    }
}

/** Shows the wallpaper. */
internal object WallpaperTargets : AppTargets("com.miui.miwallpaper", "7.1.3-ALPHA-09201915", "7.2.3-ALPHA-11201538") {
    private const val CONTROLLER = "com.miui.miwallpaper.manager.WallpaperServiceController"
    private const val ENGINE = "com.miui.miwallpaper.wallpaperservice.impl.VideoEngineImpl"
    private const val PLAYER = "com.miui.miwallpaper.container.video.FastPlayerImpl"

    /** Two of them log the same text: one before the engines are told about the change, one after. */
    val setLocked = methods("vwp_keyguard_locked_setters", VOID, listOf(BOOLEAN)) {
        like { of(CONTROLLER); strings("setKeyguardLocked = ") }
    }
    val isSameVideo = method("vwp_same_video", BOOLEAN, emptyList()) {
        like { strings("isSameVideoWallpaper = ", ", sameEffect = ") }
    }
    val canPlay = method("vwp_can_play", BOOLEAN, emptyList()) {
        like { of(ENGINE); strings("canPlay: !mSurfaceHasCreated") }
    }
    val setLoop = method("vwp_fast_set_loop", VOID, listOf(BOOLEAN)) {
        like { of(PLAYER); strings("setLoop ") }
    }
    val setState = method("vwp_fast_set_state", VOID, listOf(INT)) {
        like { strings("FastPlayerImp##setState state=") }
    }
    val restart = method("vwp_fast_restart", VOID, emptyList()) {
        like { strings("FastPlayerImp##startInternal ignore mState=") }
    }
    val start = method("vwp_fast_start", VOID, emptyList()) {
        like { strings("start: speed before=") }
    }
    val complete = method("vwp_media_completion", VOID, listOf("android.media.MediaPlayer")) {
        like { strings("onCompletion, ") }
    }
}
