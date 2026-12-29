package com.eggfine.hypergo.hook.compat

import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.query.FindField
import org.luckypray.dexkit.query.matchers.FieldMatcher
import org.luckypray.dexkit.query.matchers.MethodMatcher
import org.luckypray.dexkit.result.MethodData

/** Headphones. It belongs to the system, so its version stays while its code changes. */
internal object BluetoothTargets : AppTargets("com.xiaomi.bluetooth", "17 OS4.0.6", "17 OS4.0.10") {
    private const val TALK = "com.android.bluetooth.ble.app.headset.notificationtalk.MiHeadsetNotificationListener"

    /** `ProvisionUtil` */
    val isTestBuild = method("bt_provision_is_root_m", BOOLEAN, emptyList(), isStatic = true) {
        like { strings("ProvisionUtil", "isRootBuild true") }
        build("17 OS4.0.6", "o1.f", "h")
    }
    val isFastConnectOn = method("bt_provision_fast_connect_m", BOOLEAN, listOf(CONTEXT), isStatic = true) {
        like { strings("ProvisionUtil", "persist.bluetooth.disablemifastconnect") }
        build("17 OS4.0.6", "o1.f", "f")
    }

    /** Whether the screen is on while notifications are read out. */
    val isScreenOn = method("bt_notif_talk_screen_on_m", BOOLEAN, emptyList(), isStatic = false) {
        like { of(TALK); strings("power") }
        build("17 OS4.0.6", TALK, "m")
    }
    val readOut = method("bt_notif_talk_dispatch_m", VOID, listOf(STRING, STRING, STRING), isStatic = false) {
        like { of(TALK); strings("notificationTalkAppList", "notificationTalkSwitch") }
        build("17 OS4.0.6", TALK, "j")
    }
    val readSetting = method("bt_notif_talk_read_pref_m", STRING, listOf(STRING, STRING), isStatic = false) {
        like { of(TALK) }
        build("17 OS4.0.6", TALK, "h")
    }
}

/** CarWith, whose classes keep their packages and lose their names. */
internal object CarWithTargets : AppTargets("com.miui.carlink", "4.0.20-20260923", "4.0.23-20261016") {
    private const val OLD = "4.0.20-20260923"
    private const val UTILS = "com.carwith.common.utils"
    private const val REMOVE_IF = "Ljava/util/Collection;->removeIf(Ljava/util/function/Predicate;)Z"

    /** `CarThirdAppsMgr`: which apps may run on the screen of the car. */
    val apps = type("carwith_third_apps_mgr_cls") {
        like { strings("CarThirdAppsMgr", "isAvailableTheApp: context or pkgName is empty", "isOnTheBlacklist: Parameters of the abnormal") }
        build(OLD, "$UTILS.d0")
    }
    val isAppListed = method("carwith_is_listed_m", BOOLEAN, listOf(STRING), isStatic = false) {
        search("the one of #carwith_third_apps_mgr_cls that only passes on to one with two texts") { bridge, loader ->
            listing(bridge, loader)?.first?.descriptor()
        }
        build(OLD, "$UTILS.d0", "q")
    }
    val isAppListedAs = method("carwith_is_listed_as_m", BOOLEAN, listOf(STRING, STRING), isStatic = false) {
        search("what #carwith_is_listed_m passes on to") { bridge, loader -> listing(bridge, loader)?.second?.descriptor() }
        build(OLD, "$UTILS.d0", "s")
    }
    val isAppBlocked = method("carwith_is_on_blacklist_m", BOOLEAN, listOf(STRING, LONG)) {
        like { of(apps); strings("isOnTheBlacklist: Parameters of the abnormal") }
        build(OLD, "$UTILS.d0", "i0")
    }
    val isAppNewEnough = method("carwith_check_version_m", BOOLEAN, listOf(STRING, LONG)) {
        like { of(apps); strings(" is an unsupported app") }
        build(OLD, "$UTILS.d0", "n")
    }
    val isAppSupported = method("carwith_is_supported_m", BOOLEAN, listOf(STRING)) {
        like { of(apps); strings("isSupportTheApp: context or pkgName is empty") }
        build(OLD, "$UTILS.d0", "k0")
    }
    val isAppAvailable = method("carwith_is_available_app_m", BOOLEAN, listOf(STRING, BOOLEAN)) {
        like { of(apps); strings("isAvailableTheApp: context or pkgName is empty") }
        build(OLD, "$UTILS.d0", "e0")
    }
    val allowedApps = method("carwith_allowed_apps_m", LIST, emptyList()) {
        like { of(apps); calls("Lcom/carwith/common/bean/CloudControlBean;->getAppWhiteList()Ljava/util/List;") }
        build(OLD, "$UTILS.d0", "P")
    }
    val allowedAppsFor = method("carwith_allowed_apps_for_m", LIST, listOf(INT)) {
        like { of(apps) }
        build(OLD, "$UTILS.d0", "Q")
    }

    /** Take apps out of the lists: by the model of the car, for cars of Xiaomi, and some always. */
    val dropForModel = method("carwith_drop_for_model_m", VOID, listOf(LIST, STRING)) {
        like { of(apps) }
        build(OLD, "$UTILS.d0", "f")
    }
    val dropForOwnCars = method("carwith_drop_for_own_cars_m", VOID, emptyList()) {
        like { of(apps); calls(REMOVE_IF) }
        build(OLD, "$UTILS.d0", "l")
    }
    val dropAlways = method("carwith_drop_always_m", VOID, listOf(LIST)) {
        like { of(apps); calls(REMOVE_IF) }
        build(OLD, "$UTILS.d0", "u0")
    }

    /** `Reflector` */
    val setCastApps = method("carwith_set_cast_apps_m", VOID, listOf("android.os.Bundle")) {
        like { strings("Reflector", "setAppWindowCastWhiteList failed=") }
        build(OLD, "$UTILS.a2", "c0")
    }

    /** `CastFrameRateLimiter` */
    val encoderFps = method("carwith_fps_encoder_m", LONG, emptyList()) {
        like { strings("CastFrameRateLimiter", "Get the frame rate limit value set by the encoder. enter") }
        build(OLD, "$UTILS.f0", "d")
    }
    val chosenFps = method("carwith_fps_chosen_m", INT, emptyList()) {
        like { nextTo(encoderFps); strings("user_setting_framerate"); without("in parseTargetFrameRateFromUser") }
        build(OLD, "$UTILS.f0", "e")
    }
    val isEncoderLimited = method("carwith_fps_is_limited_m", BOOLEAN, emptyList()) {
        like { nextTo(encoderFps); strings("Don't use codec limited fps on Android W.") }
        build(OLD, "$UTILS.f0", "f")
    }
    val limitLayer = method("carwith_fps_layer_m", INT, listOf(INT)) {
        like { nextTo(encoderFps); strings("Unexpected exception in limitFrameBySF: ") }
        build(OLD, "$UTILS.f0", "h")
    }
    val limitDisplay = method("carwith_fps_display_m", BOOLEAN, listOf(INT, "android.hardware.display.VirtualDisplay")) {
        like { nextTo(encoderFps); strings("setVirtualDisplayFrameLimit display is null") }
        build(OLD, "$UTILS.f0", "x")
    }

    /** [isAppListed] and [isAppListedAs]. There is nothing in them to go by but each other. */
    private fun listing(bridge: DexKitBridge, loader: ClassLoader): Pair<MethodData, MethodData>? {
        val owner = bridge.getClassData(apps.find(loader)?.name ?: return null) ?: return null
        return owner.methods.firstNotNullOfOrNull { method ->
            if (method.returnTypeName != BOOLEAN || method.paramTypeNames != listOf(STRING)) return@firstNotNullOfOrNull null
            val next = method.invokes.singleOrNull() ?: return@firstNotNullOfOrNull null
            if (next.className == method.className && next.returnTypeName == BOOLEAN && next.paramTypeNames == listOf(STRING, STRING)) {
                method to next
            } else null
        }
    }
}

/** Calls and messages on other devices. */
internal object PhoneRelayTargets : AppTargets("com.xiaomi.phone", "15.0.3 OS4.0.6", "15.0.3 OS4.0.10") {
    private const val SETTINGS = "com.xiaomi.phone.settings.AiCallSetting"
    private const val DETAILS = "com.xiaomi.phone.settings.AiCallDetailActivity\$AiCallDetailFragment"

    val isAiCallReady = method("phone_aicall_check_condition_m", BOOLEAN, listOf(SETTINGS)) {
        like { of(SETTINGS); strings("checkCondition failed") }
        build("15.0.3 OS4.0.6", SETTINGS, "l")
    }

    /** Goes through all that is needed, and calls what it is given after the last question. That became two of them. */
    val checkAiCall = method("phone_aicall_check_prereq_m", BOOLEAN) {
        like { of(SETTINGS); strings("checkPrerequisites: all conditions met") }
        build("15.0.3 OS4.0.6", SETTINGS, "m")
    }

    /** Whether the user agreed to the terms of Mi AI. */
    val hasAgreed = method("phone_aicall_cta_agreed_m", BOOLEAN, listOf(CONTEXT), isStatic = true) {
        like { strings("check_cta", "is_agreed") }
        build("15.0.3 OS4.0.6", "k3.a", "a")
    }

    val bindDetails = method("phone_aicall_detail_header_m", VOID, listOf(VIEW)) {
        like { of(DETAILS); strings("button_call_auto_summary") }
        build("15.0.3 OS4.0.6", DETAILS, "w")
    }

    /** The field with the summary of the call. */
    val summary = names("phone_aicall_summary_field") {
        search("the only text field that #phone_aicall_detail_header_m reads") { bridge, loader ->
            val bind = bindDetails.find(loader) ?: return@search null
            bridge.findField(
                FindField.create().matcher(
                    FieldMatcher.create().declaredClass(DETAILS).type(STRING)
                        .addReadMethod(MethodMatcher.create().declaredClass(DETAILS).name(bind.name).paramTypes(VIEW))
                )
            ).map { it.fieldName }.distinct().takeIf { it.size == 1 }
        }
        build("15.0.3 OS4.0.6", "x")
    }
}

/** Other screens. */
internal object MirrorTargets : AppTargets("com.xiaomi.mirror", "18.03.01-26.10.27", "18.06.01-26.11.24") {
    private const val OLD = "18.03.01-26.10.27"

    /** `SynergySdkHelper` */
    val canSendToPhone = method("mirror_send_app_to_phone_m", BOOLEAN, listOf(STRING)) {
        like { strings("SynergySdkHelper", "isSupportSendAppToPhone ") }
        build(OLD, "com.xiaomi.mirror.k0", "E")
    }
    val canSend = method("mirror_send_app_m", BOOLEAN, listOf(STRING, STRING)) {
        like { nextTo(canSendToPhone); strings("AndroidPadCar") }
        build(OLD, "com.xiaomi.mirror.k0", "D")
    }

    /** `CarCloudConfig` */
    val hasCarScreen = method("mirror_car_screen_m", BOOLEAN, listOf(STRING), isStatic = true) {
        like { strings("CarCloudConfig", "isSupportCarSubScreen: all app support") }
        build(OLD, "B2.a", "c")
    }
    val needsCarIcon = method("mirror_car_icon_m", BOOLEAN, listOf(STRING), isStatic = true) {
        like { nextTo(hasCarScreen); strings("needAppIcon: all app support") }
        build(OLD, "B2.a", "e")
    }

    /** The one between these two, which says nothing. Another that is alike turns what it gets around. */
    val hasCarPin = method("mirror_car_pin_m", BOOLEAN, listOf(STRING), isStatic = true) {
        search("the first of the class of #mirror_car_screen_m without text") { bridge, loader ->
            val owner = hasCarScreen.find(loader)?.declaringClass?.name ?: return@search null
            bridge.getClassData(owner)?.methods?.firstOrNull {
                it.returnTypeName == BOOLEAN && it.paramTypeNames == listOf(STRING) && it.usingStrings.isEmpty()
            }?.descriptor()
        }
        build(OLD, "B2.a", "d")
    }

    /** `MiCloudUtils` */
    val hasScreen = method("mirror_is_support_subscreen_m", BOOLEAN, listOf(STRING), isStatic = true) {
        like { strings("MiCloudUtils", "isSupportSubScreen: all app support") }
        build(OLD, "b4.d", "i")
    }
    val hasOldScreen = method("mirror_is_support_subscreen_old_m", BOOLEAN, listOf(STRING), isStatic = true) {
        like { nextTo(hasScreen); strings("isSupportSubScreenOld: all app support") }
        build(OLD, "b4.d", "j")
    }

    /** Whether the app is new enough. */
    val hasScreenVersion = method("mirror_subscreen_version_m", BOOLEAN, listOf(STRING), isStatic = true) {
        like { nextTo(hasScreen); calls(hasScreen); calls("Ljava/lang/Long;->longValue()J") }
        build(OLD, "b4.d", "g")
    }
    val isBlocked = method("mirror_subscreen_blocked_m", BOOLEAN, listOf(STRING), isStatic = true) {
        search("the one of the class of #mirror_is_support_subscreen_m that asks for a switch and a list and has no text") { bridge, loader ->
            val owner = hasScreen.find(loader)?.declaringClass?.name ?: return@search null
            bridge.getClassData(owner)?.methods?.firstOrNull { method ->
                method.returnTypeName == BOOLEAN && method.paramTypeNames == listOf(STRING) && method.usingStrings.isEmpty() &&
                    method.invokes.any { it.returnTypeName == BOOLEAN && it.paramTypeNames.isEmpty() } &&
                    method.invokes.any { it.methodName == "contains" }
            }?.descriptor()
        }
        build(OLD, "b4.d", "h")
    }

    /** `LyraServiceManager`: whether a device was sold in the same region. Makes what the others pass on. */
    val compareRegion = method("mirror_lyra_is_same_region_m", params = listOf(STRING, BOOLEAN), isStatic = true) {
        like { strings("LyraServiceManager", "isSameRegion deviceId:") }
        build(OLD, "p2.L", "v")
    }
    val isSameRegion = method("mirror_lyra_region_m", BOOLEAN, listOf(STRING, BOOLEAN), isStatic = true) {
        like { nextTo(compareRegion); calls(compareRegion) }
        build(OLD, "p2.L", "I")
    }
    val isServiceInRegion = method(
        "mirror_lyra_region_service_m", BOOLEAN,
        listOf("com.xiaomi.continuity.networking.BusinessServiceInfo", STRING), isStatic = true
    ) {
        like { nextTo(compareRegion); calls(compareRegion) }
        build(OLD, "p2.L", "G")
    }
    val areInRegion = methods("mirror_lyra_region_short_m", BOOLEAN, listOf(STRING), isStatic = true) {
        like { nextTo(compareRegion); calls(isSameRegion) }
        build(OLD, "p2.L" to "H", "p2.L" to "J")
    }
}

/** What connects devices with each other. */
internal object MisTargets : AppTargets("com.xiaomi.mis", "3.0.10-2026073010", "3.0.13-2026111319") {
    private const val OLD = "3.0.10-2026073010"
    private const val DEVICE = "com.xiaomi.mis.device.c"

    /** `TrustedDeviceManager` */
    val devices = type("mis_trusted_device_mgr_cls") {
        like { strings("TrustedDeviceManager", "setNetworkingType networkingTypes:") }
        build(OLD, "O0.s")
    }

    /** `TeamUpgradeUtils` */
    val hasOldApps = method("mis_team_has_old_m", BOOLEAN, listOf(INT), isStatic = true) {
        like { strings("TeamUpgradeUtils", "the mis team upgrade service is disabled") }
        build(OLD, "r1.G", "g")
    }
    val hasSmallConnect = method("mis_team_has_small_m", BOOLEAN, emptyList(), isStatic = true) {
        like { nextTo(hasOldApps); strings("the min lyra package is installed") }
        build(OLD, "r1.G", "e")
    }
    val isOlderThan = method("mis_team_is_older_m", BOOLEAN, listOf(STRING, LONG), isStatic = true) {
        like { nextTo(hasOldApps); strings(" is not installed!") }
        build(OLD, "r1.G", "f")
    }

    /** The numbers by which it asks for properties of a device. */
    val properties = type("mis_properties_cls") {
        like { strings("PropBuildRegion") }
        build(OLD, "O0.t")
    }

    val isPhone = method("mis_device_is_phone_m", BOOLEAN, emptyList(), isStatic = true) {
        like { inside("com.xiaomi.mis"); ofUsing("ro.build.characteristics"); strings("ro.miui.ui.version.code") }
        build(OLD, DEVICE, "i")
    }

    /** `OsUtil` */
    val region = method("mis_os_region_m", STRING, emptyList(), isStatic = true) {
        like { strings("OsUtil", "getRegion Exception: ") }
        build(OLD, "v2.w", "v")
    }
    val regionsFrom = methods("mis_os_regions_m", STRING, emptyList(), isStatic = true) {
        like { nextTo(region); calls(region) }
        build(OLD, "v2.w" to "t", "v2.w" to "u")
    }
    val isGlobal = method("mis_os_global_m", BOOLEAN, emptyList(), isStatic = true) {
        like { nextTo(region); strings("IS_INTERNATIONAL_BUILD") }
        build(OLD, "v2.w", "r")
    }
    val isGlobalToo = method("mis_os_global_too_m", BOOLEAN, emptyList(), isStatic = true) {
        like { nextTo(region); calls(isGlobal) }
        build(OLD, "v2.w", "s")
    }
}
