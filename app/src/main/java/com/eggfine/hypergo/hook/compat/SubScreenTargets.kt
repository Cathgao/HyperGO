package com.eggfine.hypergo.hook.compat

/** The rear screen. */
internal object SubScreenTargets : AppTargets("com.xiaomi.subscreencenter", "RELEASE-1.0.2609141923", "RELEASE-1.0.2611061453") {
    private const val OLD = "RELEASE-1.0.2609141923"

    /**
     * `PersistenceManager`: writes the notes to a file. The runnable that does it names the file, too, and a static one
     * with the same parameters saves something else.
     */
    val savePins = method("subscreen_persist_save_pins", VOID, listOf(ARRAY_LIST), isStatic = false) {
        like { ofUsing("PersistenceManager", "/data/system/theme_magic/users/\$user_id/subscreencenter/pin/pin_info.json") }
        build(OLD, "k2.M", "i")
    }
    val pinStore = type("subscreen_persist_holder_cls") {
        like { holderOf(savePins) }
        build(OLD, "k2.L")
    }

    /** `PinManager` */
    val pins = type("subscreen_pin_mgr_cls") {
        like { strings("PinManager", "Too many pin messages", "Too many pin messages in main thread") }
        build(OLD, "w2.D")
    }
    val pinsHolder = type("subscreen_pin_mgr_holder_cls") {
        like { holderOf(pins) }
        build(OLD, "w2.C")
    }

    /** `SmartAssistantUtils`: whether an app may show something there. */
    val isAppAllowed = method("subscreen_smart_assistant_app_allowed", BOOLEAN, listOf(STRING, "java.util.Set", "java.util.Map"), isStatic = true) {
        like { strings("SmartAssistantUtils", "App %s allowed: %s (app switch: %s)") }
        build(OLD, "A2.g", "k")
    }

    /** `SettingsAppController`: whether Mi Home can show a camera there. */
    val hasHomeCamera = method("subscreen_mihome_cam_support", BOOLEAN, listOf(CONTEXT), isStatic = true) {
        like { strings("SettingsAppController", "isMiHomeAppSupportBackScreenCamera support = ") }
        build(OLD, "y2.u", "h")
    }

    /** `SubScreenAlarmTimeout` */
    val startTimeout = method("subscreen_alarm_timeout_schedule", VOID, listOf(LONG, INT)) {
        like { strings("SubScreenAlarmTimeout", "setExactAndAllowWhileIdle") }
        build(OLD, "C2.a", "b")
    }

    /** Whether the music card knows a player. */
    val isPlayerKnown = method("subscreen_music_pkg_supported", BOOLEAN, listOf(STRING), isStatic = true) {
        like(upTo(OLD)) { ofUsing("unified.music", "com.spotify.music", "sports_schedule"); strings("unified.music", "music") }
        // No longer names Spotify.
        like(since("RELEASE-1.0.2611061453")) { ofUsing("unified.music", "sports_schedule"); strings("unified.music", "music") }
        build(OLD, "A2.a", "c")
    }

    /** Whether the page for notifications is there at all. */
    val hasNotifications = method("subscreen_notif_setting_gate", BOOLEAN, listOf(CONTEXT), isStatic = true) {
        like { ofUsing("SubScreenNotificationManager"); strings("notification keyguard fail no permission!") }
        build(OLD, "k2.L0", "a")
    }
}

/** App vault. */
internal object PersonalAssistantTargets :
    AppTargets("com.miui.personalassistant", "25.41.87.00-10301052", "25.41.91.00-11202016") {
    /** `WidgetBackgroundBlurManager` */
    val isBlurOn = method("pa_widget_blur_enabled", BOOLEAN, emptyList(), isStatic = true) {
        like { ofUsing("WidgetBackgroundBlurManager", "clearContainerBlur: blur switch off") }
        build("25.41.87.00-10301052", "com.miui.personalassistant.core.blur.b", "e")
    }
}
