package com.eggfine.hypergo.hook.compat

/** Contacts and phone, with the shop of the carriers in it. */
internal object ContactsTargets : AppTargets("com.android.contacts", "18.30.00.73", "18.30.00.77") {
    private const val SIM_TABS = "com.mobile.businesshall.widget.SimContainerView"

    val shopAdapter = type("contacts_bh_container_adapter") {
        like(only = true) { strings("_siminfo", "onPackageWidgetClickListener") }
        build("18.30.00.73", "t4.b")
        name("com.mobile.businesshall.ui.main.home.homeDecompose.ContainerAdapter", Span.UNSEEN)
    }
    val shopItemCount = method("contacts_bh_adapter_item_count", INT, emptyList()) {
        like(only = true) { of(shopAdapter); numbers(10, 8) }
        build("18.30.00.73", "t4.b", "o")
    }
    val shopDialog = type("contacts_bh_recommend_dialog") {
        like(only = true) { strings("RecommendDialogFragment", "Failed to parse BusinessChannelContext") }
        build("18.30.00.73", "s4.w")
        name("com.mobile.businesshall.ui.main.home.RecommendDialogFragment", Span.UNSEEN)
    }

    /** Lays out the tabs anew when a SIM card changes. */
    val refreshSimTabs = method("contacts_sim_tabs_refresh", VOID, emptyList()) {
        like { of(SIM_TABS); strings("VS") }
        build("18.30.00.73", SIM_TABS, "O0")
    }
}

internal object MmsTargets : AppTargets("com.android.mms", "18.0.0.48", "18.0.0.54") {
    /** Whether a `MessageItem` is of type 11, an advertising card. */
    val isPromotion = method("mms_msg_item_is_ad_type11", BOOLEAN, emptyList()) {
        like(only = true) { ofUsing("understandMessageSync find cache success", "copyFileForCopy: copyToFile failed"); numbers(11) }
        build("18.0.0.48", "com.android.mms.ui.j1", "s")
    }
    val copyCode = method("mms_vc_copy_build_intent", INTENT, isStatic = true) {
        like(only = true) { strings("extra_text", "is_verification_code", "function_copy") }
        build("18.0.0.48", "com.android.mms.transaction.VerificationCodeCopyReceiver", "a")
    }
    val fillContact = method("mms_fill_smart_contact_b2c", VOID, isStatic = true) {
        like(only = true) { strings("fillSmartContactByB2c: old smart contact is not null") }
        build("18.0.0.48", "x3.a", "b")
    }
    val isOldDevice = method("mms_devices_util_is_old", BOOLEAN, emptyList(), isStatic = true) {
        name("com.android.mms.storage.DevicesUtil", "isOldDevice")
        like(only = true) { strings("current device is old device:", "isOld") }
    }
}

internal object InCallTargets : AppTargets("com.android.incallui", "40.01.58", "40.01.64") {
    val playVideoTone = method("incallui_set_playing_video_crbt", VOID, listOf(INT, BOOLEAN)) {
        name("com.android.incallui.Call", "setPlayingVideoCrbt")
        like(only = true) { strings("setPlayingVideoCrbt, mVideoCrbtMode:") }
    }
    val answer = method("incallui_answer_incoming_call_4", VOID, listOf(CONTEXT, STRING, INT, BOOLEAN)) {
        name("com.android.incallui.InCallPresenter", "answerIncomingCall")
        like(only = true) { strings("Skip start activity in game mode.") }
    }
}

internal object TelecomTargets : AppTargets("com.android.server.telecom", "17 OS4.0.6", "17 OS4.0.10") {
    /** `MiuiScamReminder`: the code of a call that turns on forwarding. */
    val forwardingCode = method("telecom_is_potential_cfummi", STRING, listOf(STRING)) {
        name("com.android.server.telecom.MiuiScamReminder", "isPotentialInCfummi")
        like(only = true) { strings("(21|67|62|61)") }
    }
    val isForwardingCode = method("telecom_is_call_forwarding_mmi", BOOLEAN, listOf("android.net.Uri")) {
        name("com.android.server.telecom.MmiUtils", "isCallForwardingMmiCode")
        like(only = true) { strings("21", "67", "61", "62", "002", "004") }
    }
}

/** Activates SIM cards for messages over the internet. */
internal object SimActivateTargets : AppTargets("com.xiaomi.simactivate.service", "26.09.08-R") {
    private const val APP = "com.xiaomi.activate"
    private const val PENDING = "android.app.PendingIntent"

    /** `ActivateServiceBinder` */
    val start = method("simact_start_activate_sim", VOID, count = 7) {
        like { inside(APP); name("startActivateSim") }
        build("26.09.08-R", "$APP.f", "startActivateSim")
    }

    /** `SimActivateExecutor` */
    val submit = method("simact_executor_submit", VOID, count = 8, isStatic = true) {
        like { ofUsing("SimActivateExecutorThread", "SimActivateExecutor") }
        build("26.09.08-R", "$APP.simactivate.r", "d")
    }

    /** `MiuiSysImpl` */
    val sendSms = method("simact_sys_send_sms", BOOLEAN, count = 6, isStatic = false) {
        like { strings("MiuiSysImpl", "SMS sent via SmsManager for subId: ") }
        build("26.09.08-R", "i1.b", "L")
    }

    /** `ActivateNotification` */
    val notification = type("simact_activate_notification") {
        like { strings("ActivateNotification", "com.xiaomi.simactivate.service.NOTIFY_CHANNEL_ID") }
        build("26.09.08-R", "$APP.ui.e")
    }
    val showForCard = method("simact_notify_card", VOID, listOf(CONTEXT, INT, PENDING, STRING, STRING, STRING)) {
        like { of(notification) }
        build("26.09.08-R", "$APP.ui.e", "k")
    }
    val showForAll = method("simact_notify_all", VOID, listOf(CONTEXT, INT)) {
        like { of(notification); strings("com.xiaomi.simactivate.service.NOTIFY_CHANNEL_ID") }
        build("26.09.08-R", "$APP.ui.e", "l")
    }
}
