package com.eggfine.hypergo.hook.compat

/** AI Engine. */
internal object AicrTargets : AppTargets("com.xiaomi.aicr", "4.13.8", "4.13.12") {
    private const val WRITING = "com.hyperos.agent.creation.activity.GlobalAiWritingActivity"
    private const val COPIED = "com.xiaomi.aicr.copydirect.IntentActivity"
    private const val MEMORY = "AicrDeviceMemoryManagerViewModel"

    /** `ScreenContentService`: whether an app may not be read. */
    val isAppUnreadable = method("aicr_screen_perception_disable_pkg", BOOLEAN, listOf(STRING)) {
        like { ofUsing("ScreenContentService", "[CatchWay] captureScreenContent pkg=") }
        build("4.13.8", "fk8", "k")
    }

    /** Reads `support_app_list.json`. */
    val writingApps = method("aicr_writing_load_support_apps", ARRAY_LIST, listOf(WRITING, STRING)) {
        like { strings("fail to load json ") }
        build("4.13.8", "g40", "a")
    }

    /** `CreationAgentPlugin`: whether the writing button may be shown. */
    val canShowWriting = method("aicr_creation_plugin_can_show", BOOLEAN, listOf(BOOLEAN)) {
        like { strings("CreationAgentPlugin", "Cannot show creation button: Note not support") }
        build("4.13.8", "wt1", "e")
    }

    val hasMemoryDevice = method("aicr_memory_check_device_model", BOOLEAN, emptyList()) {
        like { strings(MEMORY, "checkSupportDeviceModel :") }
        build("4.13.8", "kn", "f")
    }

    val isMemoryAllowed = method("aicr_memory_vm_cloud_switch", BOOLEAN, emptyList()) {
        like { strings(MEMORY, "read memory cloud switch enabled=") }
        build("4.13.8", "kn", "l")
    }

    /** `BuildSwitches` */
    val isMemoryBuiltIn = method("aicr_build_switches_memory_cloud", BOOLEAN, listOf(CONTEXT)) {
        like { strings("memory_cloud", "memory_cloud_last_fetched_at") }
        build("4.13.8", "hq0", "f")
    }

    /** `SmartPasswordUtils`: opens a copied link in Mi Browser. */
    val openCopiedLink = method("aicr_copy_jump_mi_browser", VOID, listOf(COPIED, STRING)) {
        like { strings("jumpToMiBrowser: ///////////////////", "clipboard_open") }
        build("4.13.8", "l69", "g0")
    }

    /** The second `SmartPasswordUtils`: makes the intent that opens a link in Mi Browser. */
    val linkIntent = method("aicr_hce_build_browser_intent", INTENT, listOf(STRING)) {
        like { strings("open_source", "clipboard_open") }
        build("4.13.8", "k69", "j")
    }

    /** Whether there is an app for this kind of text. It goes through all kinds by their number. */
    val hasAppForKind = method("aicr_copy_type_ready", BOOLEAN, listOf(CONTEXT, INT)) {
        like(upTo("4.13.8")) { nextTo(openCopiedLink); strings("com.android.browser", "com.taobao.taobao", "com.dragon.read") }
        // The packages moved into fields, whose names are kept.
        like(since("4.13.12")) { nextTo(openCopiedLink); fields("PACKAGE_NAME_XIAOMI_BROWSER", "PACKAGE_NAME_TAOBAO") }
        build("4.13.8", "l69", "J")
    }

    /** The app for this kind of text. */
    val appForKind = method("aicr_copy_start_app_pkg", STRING, listOf(CONTEXT, INT)) {
        like(upTo("4.13.8")) { nextTo(openCopiedLink); strings("com.android.browser", "com.taobao.taobao", "com.dragon.read") }
        like(since("4.13.12")) { nextTo(openCopiedLink); fields("PACKAGE_NAME_XIAOMI_BROWSER", "PACKAGE_NAME_TAOBAO") }
        build("4.13.8", "l69", "n")
    }

    /** Whether an app is installed. Both `SmartPasswordUtils` have one of their own. */
    val isInstalledForCopied = method("aicr_copy_is_install_app", BOOLEAN, listOf(CONTEXT, STRING)) {
        like { nextTo(openCopiedLink); strings("isInstallForApp: ///////////////////") }
        build("4.13.8", "l69", "K")
    }
    val isInstalledForLink = method("aicr_hce_is_install_app", BOOLEAN, listOf(CONTEXT, STRING)) {
        like { nextTo(linkIntent); strings("isInstallForApp: ///////////////////") }
        build("4.13.8", "k69", "k")
    }
}

/** Mi AI, whose methods mostly keep their names while the classes do not. */
internal object VoiceAssistTargets : AppTargets("com.miui.voiceassist", "8.2.70.8421", "8.2.100.12415") {
    private const val UTILS = "com.xiaomi.voiceassistant.utils"

    val isAppUnreadable = method("va_recognize_check_pkg_blacklist", BOOLEAN, emptyList()) {
        like { name("checkPackageNameInAppBlackList"); strings("checkPackageNameInAppBlackList start") }
        build("8.2.70.8421", "g02.d0", "checkPackageNameInAppBlackList")
    }

    /** `BlackListStream` */
    val streamContains = method("va_blacklist_stream_contains", BOOLEAN, listOf("java.io.InputStream", STRING)) {
        like { name("containsPackage"); strings("BlackListStream", "containsPackage") }
        build("8.2.70.8421", "g02.y", "containsPackage")
    }
    val streamIntersect = method("va_blacklist_stream_intersect", LIST, listOf("java.io.InputStream", "java.util.Set")) {
        like { name("intersectInstalled"); strings("BlackListStream", "intersectInstalled") }
        build("8.2.70.8421", "g02.y", "intersectInstalled")
    }

    /** `BlackListWriter` */
    val writeSetting = method("va_blacklist_writer_put_global", VOID, listOf(STRING, STRING)) {
        like { name("putGlobal"); strings("putGlobal skipped: BaseLibrary not initialized") }
        build("8.2.70.8421", "g02.e\$a", "putGlobal")
    }
    val writeUnreadable = method("va_blacklist_write_precomputed", count = 2) {
        like { name("writePreComputedToSettings"); strings("xiaoai_recognize_appblacklist") }
        build("8.2.70.8421", "g02.e", "writePreComputedToSettings")
    }

    /** `TranslationBitmapUtil` */
    val drawTranslation = method("va_wm_translation_draw_text", BITMAP, count = 2) {
        like { name("drawTextOnBitmap"); strings("drawTextOnBitmap, width = ") }
        build("8.2.70.8421", "b61.e", "drawTextOnBitmap")
    }

    /** `TranslateWaterMark` */
    val markTranslation = method("va_wm_translate_add_text", BITMAP, listOf(BITMAP, CONTEXT, STRING)) {
        like { name("addTextWatermark"); strings("MiSans-medium") }
        build("8.2.70.8421", "gs1.c0", "addTextWatermark")
    }

    /** `AiImageTools` */
    val markImage = method("va_wm_ai_image_compose", BITMAP, listOf(CONTEXT, BITMAP)) {
        like { name("composeAiImageWatermark"); strings("composeAiImageWatermark watermark size") }
        build("8.2.70.8421", "kf1.z", "composeAiImageWatermark")
    }

    /** `WatermarkTransformation` */
    val markPreview = method("va_wm_glide_transform", BITMAP, count = 4) {
        like { strings("WatermarkTransformation", "transform distRect = ") }
        build("8.2.70.8421", "bw1.b", "a")
    }

    /** `ThirdAppUtils` */
    val browserIntent = method("va_browser_third_app_intent", INTENT, listOf(STRING)) {
        like { inside(UTILS); name("getBrowserIntent"); strings("mibrowser://home?origin=contentextension&web_url=") }
        build("8.2.70.8421", "$UTILS.o8", "getBrowserIntent")
    }

    /** `IntentUtils` */
    val openInBrowser = method("va_browser_intent_utils_open", INTENT, listOf(STRING)) {
        like { inside(UTILS); name("openInBrowser") }
        build("8.2.70.8421", "$UTILS.t2", "openInBrowser")
    }
    val sendIntent = method("va_browser_send_intent_inner", INT, listOf(INTENT, STRING, STRING, STRING, INT, STRING)) {
        like { inside(UTILS); strings("sendIntentInner fail because empty type") }
    }
}

/** Xiaomi AI service. */
internal object AiServiceTargets : AppTargets("com.xiaomi.aiservice", "4.2.14_a4067c8_260917_cn", "4.2.17_7dc5946_261029_cn") {
    /** `AuthManager` */
    val isAllowed = method("aiservice_auth_manager_authorize", BOOLEAN, listOf("com.xiaomi.taiyi.sdk.transfer.data.AIRequest")) {
        like { strings("AuthManager", " skip by auth disable!") }
        build("4.2.14_a4067c8_260917_cn", "u1.a", "a")
    }
}

/** Voice wake-up. */
internal object VoiceTriggerTargets : AppTargets("com.miui.voicetrigger", "10.0.19.0-xiaomi", "10.0.23.0-xiaomi") {
    val isOnline = method("vt_offline_net_check", BOOLEAN, listOf(CONTEXT), isStatic = true) {
        like { strings("connectivity") }
        build("10.0.19.0-xiaomi", "v0.z", "c")
    }

    /** `WakeWordChecker` */
    val checkWord = method("vt_offline_word_checker", params = listOf(STRING, CONTEXT), isStatic = true) {
        like { strings("WakeWordChecker", "check, word=", "accuracy") }
        build("10.0.19.0-xiaomi", "v0.X", "b")
    }
}
