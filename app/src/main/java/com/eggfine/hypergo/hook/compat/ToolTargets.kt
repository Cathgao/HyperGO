package com.eggfine.hypergo.hook.compat

import org.luckypray.dexkit.query.FindField
import org.luckypray.dexkit.query.matchers.FieldMatcher
import org.luckypray.dexkit.query.matchers.MethodMatcher

internal object CloudServiceTargets : AppTargets("com.miui.cloudservice", "1.12.0.10.25", "1.12.0.10.60") {
    /** Takes what cannot be synced from the list. */
    val dropUnsupported = method("cloudservice_sync_filter", VOID) {
        like { strings("support_google_csp_sync") }
        build("1.12.0.10.25", "Y4.a\$c", "a")
    }
}

internal object HuanjiTargets : AppTargets("com.miui.huanji", "4.6.2.4") {
    private const val FILTER = "com.miui.huanji.micloud.AppFilter"

    val skipsFile = method("huanji_skip_file_path", BOOLEAN, count = 1) {
        like { strings(" skip file path ") }
        build("4.6.2.4", FILTER, "m")
    }

    /** All that keep an app from being moved: by its package, or because it is on one of the lists. */
    val skipsApp = methods("huanji_skip_app", BOOLEAN, listOf(STRING), isStatic = true) {
        build("4.6.2.4", FILTER to "d", FILTER to "e", FILTER to "i", FILTER to "l")
    }
}

/** Passkeys. */
internal object FidoTargets : AppTargets("com.fido.asm", "220260918", "220261023") {
    private const val OLD = "220260918"

    val checksCaller = method("mifido_is_validate_facet", BOOLEAN, emptyList()) {
        like { name("isValidateFacet") }
        build(OLD, "z1.a", "isValidateFacet")
    }

    /** `FacetIDsValidator` */
    val validator = type("mifido_facet_validator_cls") {
        like { strings("FacetIDsValidator must run work thread", "VendorValidateListener execute") }
        build(OLD, "n2.c")
    }

    /** `AppAuthenticationManager` */
    val authentication = type("mifido_app_auth_mgr_cls") {
        like { strings("https://api.account.xiaomi.com/pass/verify/assetlink", "checkBrowserAppAuthenticationSync>>>") }
        build(OLD, "d5.b")
    }
    val isAppTrusted = method("mifido_app_client_validate", BOOLEAN, emptyList()) {
        like { strings("AppClient", "validateFacetId:", "validateFacetId failed") }
        build(OLD, "n2.a", "q")
    }
    val isBrowserTrusted = method("mifido_browser_client_app", BOOLEAN, emptyList()) {
        like { strings("BrowserClient", "validateFacetIdApp:") }
        build(OLD, "n2.b", "q")
    }
    val isSiteTrusted = method("mifido_browser_client_web", BOOLEAN, emptyList()) {
        like { strings("BrowserClient", "validateFacetIdBrowser:") }
        build(OLD, "n2.b", "r")
    }
}

/** Passwords. Their fields are read and written by name, see `PasswordsHookStrategy`. */
internal object PasswordsTargets : AppTargets("com.miui.passwords", "1.1.25", "1.1.28") {
    private const val OLD = "1.1.25"

    val encrypt = method("passwords_sync_e2ee_encrypt", BOOLEAN, count = 2) {
        like { strings("decrypted password error by local key!", "encryptedPassword") }
        build(OLD, "P2.c", "j")
    }
    val decrypt = method("passwords_sync_e2ee_decrypt", BOOLEAN, count = 1) {
        like { strings("start e2ee decrypted , json = ", "encryptedPassword") }
        build(OLD, "P2.c", "g")
    }
    val toJson = method("passwords_record_to_server_json", "org.json.JSONObject", count = 1) {
        like { strings("parse to server content json error = ", "syncExtensionStr1") }
        build(OLD, "u2.d", "J")
    }
    val fromJson = method("passwords_record_from_server_json", count = 2) {
        like { strings("start parse cloud content json = ", "syncExtensionStr1") }
        build(OLD, "P2.c", "G")
    }
    val cipher = type("passwords_e2ee_cipher_cls") {
        like { strings("encrypt data length too short", "need prefix") }
        build(OLD, "H3.c")
    }
    val key = type("passwords_e2ee_key_entry_cls") {
        like { strings("KeyEntry{nameSpace=", "encryptedRecordKey") }
        build(OLD, "I3.h")
    }
    val keys = type("passwords_e2ee_key_mgr_cls") {
        like { strings("context is null or nameSpace is null", "DECRYPT_APPKEY") }
        build(OLD, "I3.d")
    }
}

/** Phrases and the clipboard. */
internal object PhraseTargets : AppTargets("com.miui.phrase", "5.7.4", "5.7.8") {
    val dialog = type("phrase_quick_dialog_cls") {
        like {
            extends("android.app.Dialog")
            implements("android.view.View\$OnClickListener")
            strings("status_bar_height", "dimen", "android")
        }
        build("5.7.4", "com.miui.phrase.l")
    }
    val addCopied = method("phrase_clip_save_append", STRING, count = 4) {
        like { strings("InputPhraseUtils", "addContentToJsonArray newList size = ") }
        build("5.7.4", "N1.c", "e")
    }
    val isCallerAllowed = method("phrase_input_provider_whitelist", BOOLEAN, emptyList()) {
        like { strings("InputProvider", "Invalid caller UID: ") }
        build("5.7.4", "com.miui.provider.InputProvider", "f")
    }
}

internal object DownloadUiTargets : AppTargets("com.android.providers.downloads.ui", "126.07.02.806006", "126.10.08.806007") {
    private const val OLD = "126.07.02.806006"

    /** `ContentFragment` */
    val list = type("dlui_content_fragment") {
        like(only = true) { extends("miuix.appcompat.app.Fragment"); strings("tab_index", "Alt+Enter") }
        build(OLD, "J0.h")
    }
    val setUpBar = method("dlui_content_actionbar", VOID, listOf("miuix.appcompat.app.ActionBar")) {
        like { of(list) }
        build(OLD, "J0.h", "e0")
    }

    /** Puts the logo of Xunlei next to the title. */
    val setUpMovableBar = method("dlui_legacy_actionbar_xl", VOID, count = 4) {
        absent(upTo(OLD), "J0.h does it by itself")
        like(since("126.10.08.806007"), only = true) { strings("not found ACTION_BAR_MOVABLE_CONTAINER ") }
    }

    /** `DetailFragment`: shows a download. */
    val showDetails = method("dlui_detail_bind_task", VOID, count = 1) {
        like(only = true) { ofUsing("[[DetailFragment recommendview::statisticsExpo]] entry"); strings("from_browser") }
        build(OLD, "J0.k", "o0")
    }

    /** The fields with the address and the line "from … downloaded" of a download. */
    val addressAndOrigin = names("dlui_task_info_url_desc_fields") {
        search("what #dlui_detail_bind_task and its onClick read") { bridge, loader ->
            val show = showDetails.find(loader) ?: return@search null
            val download = show.parameterTypes.first().name
            fun texts(by: FieldMatcher.() -> Unit) = bridge.findField(
                FindField.create().matcher(FieldMatcher.create().declaredClass(download).type(STRING).apply(by))
            ).map { it.fieldName }.distinct()

            val screen = show.declaringClass.name
            val address = texts { addReadMethod(MethodMatcher.create().declaredClass(screen).name("onClick")) }.firstOrNull() ?: "o"
            val read = texts { addReadMethod(MethodMatcher.create().declaredClass(screen).name(show.name).paramCount(1)) }
            // The one with the package it came from is read there, too, but does not come out of the database like this.
            val origin = texts { addWriteMethod(MethodMatcher.create().usingStrings("column_app_name", "title")) }
                .firstOrNull { it in read && it != address }
            listOf(address, origin ?: if ("y" in read) "y" else read.lastOrNull { it != address } ?: "y")
        }
        build(OLD, "o", "y")
    }
}

internal object SearchTargets : AppTargets("com.android.quicksearchbox", "13.1.0.110324") {
    val engine = type("qsb_search_engine_item") {
        like(only = true) { strings("SearchEngineItem{searchEngineName='", "title_zh_CN") }
        build("13.1.0.110324", "com.android.quicksearchbox.xiaomi.searchengine.h")
    }
    val engines = type("qsb_search_engine_set") {
        like(only = true) { strings("SearchEngineSet{searchBox=") }
        build("13.1.0.110324", "E2.a")
    }
}

/** HyperOS 4 has a launcher without any Java. This is for the others. */
internal object HomeTargets : AppTargets("com.miui.home") {
    val recents = type("miuihome_recents_container") {
        like(Span.UNSEEN, only = true) { field("mClearAnimView") }
    }
}
