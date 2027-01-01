package com.eggfine.hypergo.data

import androidx.annotation.StringRes
import com.eggfine.hypergo.R

/**
 * What has to be restarted before a changed setting takes effect.
 *
 * Most hooks are installed when their host process starts, so a switch that was off at that time
 * needs a restart of the host. Settings without a scope apply right away.
 */
enum class RestartScope(
    @StringRes val labelRes: Int,
    /** Force-stopped with `am force-stop`; Android starts them again when they are needed. */
    val packages: List<String> = emptyList(),
    /** Processes that `am force-stop` leaves running or would damage; they are killed by pid. */
    val persistentPackages: List<String> = emptyList()
) {
    SYSTEM_UI(
        labelRes = R.string.scope_systemui_control_center,
        packages = listOf("com.miui.notification", "miui.systemui.plugin"),
        persistentPackages = listOf("com.android.systemui")
    ),
    LAUNCHER(
        labelRes = R.string.system_launcher_and_navigation,
        packages = listOf("com.miui.home"),
        persistentPackages = listOf("com.android.systemui")
    ),
    APP_VAULT(
        labelRes = R.string.app_vault,
        packages = listOf("com.miui.personalassistant")
    ),
    /** App Vault provides the widget store of the rear display. */
    REAR_DISPLAY(
        labelRes = R.string.page_rear_display,
        packages = listOf("com.miui.personalassistant", "com.xiaomi.subscreencenter")
    ),
    HYPER_AI(
        labelRes = R.string.page_hyperai_taplus,
        packages = listOf(
            "com.miui.contentcatcher",
            "com.xiaomi.aiservice",
            "com.miui.voiceassist",
            "com.miui.voicetrigger",
            "com.miui.contentextension",
            "com.xiaomi.aicr"
        )
    ),
    BLUETOOTH_AUDIO(
        labelRes = R.string.bluetooth_and_audio_services,
        packages = listOf("com.miui.audiomonitor", "com.xiaomi.bluetooth")
    ),
    CARWITH(
        labelRes = R.string.carwith,
        packages = listOf("com.miui.carlink")
    ),
    CROSS_DEVICE(
        labelRes = R.string.cross_device_services,
        packages = listOf("com.xiaomi.mirror", "com.xiaomi.phone", "com.xiaomi.mis", "com.milink.service")
    ),
    PACKAGE_INSTALLER(
        labelRes = R.string.package_installer,
        packages = listOf("com.miui.packageinstaller")
    ),
    SCREENSHOT(
        labelRes = R.string.scope_screenshot,
        packages = listOf("com.miui.screenshot")
    ),
    APP_STORE(
        labelRes = R.string.app_store,
        packages = listOf("com.xiaomi.market")
    ),
    UPDATER(
        labelRes = R.string.app_system_updates,
        packages = listOf("com.android.updater")
    ),
    DOWNLOADS(
        labelRes = R.string.app_downloads,
        packages = listOf("com.android.providers.downloads", "com.android.providers.downloads.ui")
    ),
    BROWSER(
        labelRes = R.string.xiaomi_browser,
        packages = listOf("com.android.browser")
    ),
    THEMES(
        labelRes = R.string.themes,
        packages = listOf("com.android.thememanager")
    ),
    /** Killed instead of force-stopped: Android may reset the wallpaper when its app is force-stopped. */
    WALLPAPER(
        labelRes = R.string.wallpaper_service,
        persistentPackages = listOf("com.miui.miwallpaper")
    ),
    CALLS(
        labelRes = R.string.scope_calls_recording,
        packages = listOf("com.miui.audiomonitor", "com.android.incallui")
    ),
    MESSAGES(
        labelRes = R.string.messages_and_contacts,
        packages = listOf("com.android.contacts", "com.android.mms")
    ),
    SECURITY_SERVICES(
        labelRes = R.string.scope_security_services,
        packages = listOf(
            "com.miui.securitycenter",
            "com.miui.guardprovider",
            "com.xiaomi.joyose",
            "com.xiaomi.trustservice",
            "com.miui.analytics"
        )
    ),
    SECURITY_APP(
        labelRes = R.string.app_security,
        packages = listOf("com.miui.securityadd", "com.miui.securitycenter")
    ),
    BATTERY(
        labelRes = R.string.battery_and_performance,
        packages = listOf("com.miui.powerkeeper")
    ),
    SETTINGS(
        labelRes = R.string.app_settings,
        packages = listOf("com.android.settings")
    ),
    STORAGE(
        labelRes = R.string.file_manager_and_storage,
        packages = listOf("com.android.externalstorage", "com.android.fileexplorer", "com.android.photopicker")
    ),
    SHARE_SEARCH(
        labelRes = R.string.scope_share_search,
        packages = listOf("com.android.quicksearchbox", "com.android.intentresolver")
    ),
    NFC_CARDS(
        labelRes = R.string.smart_cards_and_roaming_services,
        packages = listOf("com.xiaomi.simactivate.service", "com.miui.tsmclient"),
        persistentPackages = listOf("com.android.nfc")
    ),
    SYSTEM_TOOLS(
        labelRes = R.string.scope_system_tools,
        packages = listOf(
            "com.duokan.phone.remotecontroller",
            "com.miui.backup",
            "com.miui.huanji",
            "com.miui.cloudservice",
            "com.miui.passwords",
            "com.fido.asm",
            "com.miui.phrase",
            "com.xiaomi.barrage"
        )
    ),

    /** Read by `system_server` or the telephony process, which only start with the phone. */
    PHONE(labelRes = R.string.system_framework);

    val needsReboot: Boolean get() = this == PHONE

    val allPackages: Set<String> get() = (packages + persistentPackages).toSet()

    /** Whose reports tell that this has restarted; empty when they cannot, as the launcher sends none. */
    val reportedBy: Set<String>
        get() = when (this) {
            PHONE -> setOf("system", "com.android.phone")
            LAUNCHER -> emptySet()
            else -> allPackages
        }

    companion object {
        val persistent: Set<String> = entries.flatMapTo(HashSet()) { it.persistentPackages }

        /** What to restart for the app [packageName]; `null` when it is not one of those HyperGO works in. */
        fun of(packageName: String): RestartScope? = entries.firstOrNull { packageName in it.allPackages || packageName in it.reportedBy }

        /** Scopes whose hosts are all part of [restarted]. */
        fun coveredBy(restarted: Collection<String>): Set<RestartScope> =
            entries.filter { !it.needsReboot && restarted.containsAll(it.allPackages) }.toSet()
    }
}
