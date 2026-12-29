package com.eggfine.hypergo.hook.compat

import org.luckypray.dexkit.query.FindMethod
import org.luckypray.dexkit.query.matchers.MethodMatcher

/** Installs apps. Its models keep their names in every version, what works with them does not. */
internal object InstallerTargets : AppTargets("com.miui.packageinstaller", "5.5.7.0.0-20261012") {
    private const val KNOWN = "5.5.7.0.0-20261012"
    private const val CLOUD = "com.miui.packageInstaller.model.CloudParams"
    private const val VIRUS = "com.miui.packageInstaller.model.Virus"
    private const val SCANNER = "com.miui.packageInstaller.c0"

    /** Whether advertising and recommendations are on. */
    val showsAds = listOf(setting("pi_ads", "ads_enable", "o"), setting("pi_recommend", "app_store_recommend", "p"))
    val isSafeModeOff = listOf(
        setting("pi_safe_mode_off", "user_close_security_mode_flag", "l"),
        setting("pi_safe_mode_off_model", "installerCloseSafetyModel", "a")
    )
    val isSafeModeOn = listOf(
        setting("pi_safe_mode_error", "security_mode_app_error_install", "i"),
        setting("pi_safe_mode_verify", "secure_verify_enable", "q"),
        setting("pi_safe_mode_model", "installerOpenSafetyModel", "r")
    )

    /** `(CloudParams, Virus) -> strategy`, which is an enum. */
    val strategy = method("pi_install_strategy", params = listOf(CLOUD, VIRUS)) {
        search("the one that returns neither boolean nor void") { bridge, _ ->
            bridge.findMethod(FindMethod.create().matcher(MethodMatcher.create().paramTypes(CLOUD, VIRUS)))
                .firstOrNull { it.returnTypeName != BOOLEAN && it.returnTypeName != VOID }?.descriptor()
        }
        build(KNOWN, "h2.b", "g")
    }

    /** `FullSafeHelper`, all of whose questions are about whether something is a risk. */
    val isRisk = methods("pi_full_safe", BOOLEAN) {
        like { nextTo(strategy) }
        build(KNOWN, *("ijklmnopqrs".map { "h2.b" to it.toString() }).toTypedArray())
    }

    /** `NewVirusScanner` */
    val scans = listOf(
        method("pi_scan_guard", count = 5) {
            like { ofUsing("NewVirusScanner"); strings("content://guard/install_scan") }
            build(KNOWN, SCANNER, "c")
        },
        method("pi_scan_result", VIRUS, listOf(LIST)) {
            like { ofUsing("NewVirusScanner"); strings("doVirusCheckNew: threat detected - level=") }
            build(KNOWN, SCANNER, "d")
        },
        method("pi_scan_new", "java.lang.Object", count = 3) {
            like { strings("NewVirusScanner", "install_before") }
            build(KNOWN, SCANNER, "e")
        },
        method("pi_scan_old", "java.lang.Object", count = 4) {
            like { strings("NewVirusScanner", "com.miui.packageinstaller.provider") }
            build(KNOWN, SCANNER, "f")
        }
    )

    private fun setting(key: String, name: String, built: String) = method(key, BOOLEAN, emptyList()) {
        like { strings(name) }
        build(KNOWN, "B0.c", built)
    }
}

/** Updates the system. */
internal object UpdaterTargets : AppTargets("com.android.updater", "9.7.3", "9.7.9") {
    private const val OLD = "9.7.3"
    private const val DOWNLOADS = "com.android.updater.AutoDownloadManager"
    private const val RELEASE = "Landroid/os/Build\$VERSION;->RELEASE:Ljava/lang/String;"

    val validatesTime = method("upd_validates_time", BOOLEAN, emptyList(), isStatic = true) {
        like { strings("support_ota_validate") }
        build(OLD, "f0.l", "o1")
    }
    val device = method("upd_mod_device", STRING, emptyList(), isStatic = true) {
        like { strings("ro.product.mod_device", "_pro") }
        build(OLD, "f0.l", "H")
    }
    val showDialog = method("upd_new_version_dialog", VOID, listOf(INT)) {
        like { of("com.android.updater.NewVersionDialogActivity"); strings("NEW_VER_DIALOG_COUNT = ") }
        build(OLD, "com.android.updater.NewVersionDialogActivity", "U0")
    }

    /** Everything that has to be true for a download to start by itself. */
    val mayDownload = methods("upd_auto_download_rules", BOOLEAN, isStatic = true) {
        like { of(DOWNLOADS) }
        build(OLD, *("klmnop".map { DOWNLOADS to it.toString() }).toTypedArray())
    }
    val downloadsAlone = method("upd_auto_download", BOOLEAN, listOf(CONTEXT), isStatic = true) {
        like { strings("auto_download"); calls("Landroid/provider/Settings\$Secure;->putInt(Landroid/content/ContentResolver;Ljava/lang/String;I)Z") }
        build(OLD, "q0.v", "b")
    }

    /** The version of Android, as it is, with two numbers, and at the front of something longer. */
    val android = methods("upd_android", STRING, emptyList(), isStatic = true) {
        like { reads(RELEASE); without() }
        build(OLD, "f0.l" to "z", "x2.t" to "m")
    }
    val androidShort = method("upd_android_short", STRING, emptyList(), isStatic = true) {
        like { reads(RELEASE); strings(".0"); calls("Ljava/lang/String;->split(Ljava/lang/String;)[Ljava/lang/String;") }
        build(OLD, "f0.l", "A")
    }
    val androidLong = methods("upd_android_long", STRING, emptyList(), isStatic = true) {
        like { reads(RELEASE); strings("-") }
        build(OLD, "B2.Z" to "a")
    }

    /** The version of HyperOS, of its short name, and of what it updates by itself. Several classes ask for them. */
    val system = methods("upd_os_incremental_all", STRING, emptyList()) {
        like { strings("ro.mi.os.version.incremental") }
        build(OLD, "f0.l" to "R", "B2.m4" to "u", "x2.t" to "l")
    }
    val systemName = methods("upd_os_short_name_all", STRING, emptyList()) {
        like { strings("ro.mi.os.version.name") }
        build(OLD, "f0.l" to "Z", "B2.m4" to "s")
    }
    val components = methods("upd_xms_version_all", STRING, emptyList()) {
        like { strings("persist.sys.xms.version") }
        build(OLD, "q0.x" to "E")
    }
}
