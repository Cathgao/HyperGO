package com.eggfine.hypergo.hook.rules.framework

import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * System Server (`system`) display, screenshot, lockscreen, audio, charging, clipboard,
 * ForceDark, rotation suggestion & background UX optimization strategy.
 *
 * Pure HyperOS 4 / Android 17 (`OS4.0.6.0.XBLCNXM`) — ZERO DexKit in `system_server`.
 * All classes and methods are bytecode-verified against real `services.jar`, `miui-services.jar`,
 * and `miui-framework.jar`.
 *
 * Each switch has its hooks in a file of its own, and they are only placed when it is on. `disableTaskSnapshotMask` is in
 * `ScreenCapture.kt`, as `disableFlagSecure` needs its hook too.
 */
class DisplaySecurityAndPerfStrategy : HookStrategy {
    override val id: String = "system_display_security_and_perf"
    override val targetPackage: String = "system"
    override val isSystemServer: Boolean = true

    private val bgClipboardWhitelist = BgClipboardWhitelist(id)

    override fun isEnabled(config: HookConfigStore): Boolean {
        val fw = config.system.framework
        return config.moduleEnabled && (
            fw.isDisplayOrSecurityActive() ||
                fw.isPerfOrBgActive() ||
                config.system.gestureNav.disableTaskSnapshotMask
            )
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        val fw = config.system.framework

        // 1. Remove FLAG_SECURE screenshot/screen-recording restriction
        if (fw.disableFlagSecure) {
            installFlagSecureHooks(module, classLoader, config, handles)
        }

        // 2. Disable Recents task snapshot secure mask (declared on AbsAppSnapshotController in Android 17)
        if (fw.disableFlagSecure || config.system.gestureNav.disableTaskSnapshotMask) {
            installSnapshotMaskHooks(module, classLoader, config, handles)
        }

        // 3. Disable 72h strong-auth periodic PIN/password requirement
        if (fw.disableStrongAuthTimeout) {
            installStrongAuthTimeoutHooks(module, classLoader, config, handles)
        }

        // 4. Allow 360-degree rotation (all 4 orientations)
        if (fw.allowAllRotations) {
            installAllRotationsHooks(module, classLoader, config, handles)
        }

        // 5. Force global advanced texture / background blur support
        if (fw.forceAdvancedTextureBlur) {
            installAdvancedTextureBlurHooks(module, classLoader, config, handles)
        }

        // 6. Hide "displaying over other apps" system alert notification
        if (fw.hideOverlayAlertNotification) {
            installOverlayAlertNotificationHooks(module, classLoader, config, handles)
        }

        // 7. Disable aggressive background process auto-kill in ProcessManagerService
        if (fw.disableBackgroundAutoKill) {
            installBackgroundAutoKillHooks(module, classLoader, config, handles)
        }

        // 8. Hide clipboard access paste toast
        if (fw.disableClipboardToast) {
            installClipboardToastHooks(module, classLoader, config, handles)
        }

        // 9. Disable WakePath call tracking overhead
        if (fw.disableWakePathTrack) {
            installWakePathTrackHooks(module, classLoader, config, handles)
        }

        // 10. Unlock third-party app Force Dark whitelist (ForceDarkAppListManager + Provider)
        if (fw.unlockForceDarkWhitelist) {
            installForceDarkWhitelistHooks(module, classLoader, config, handles)
        }

        // 11. Control corner rotation suggestion button (0=default, 1=force enable, 2=force disable)
        if (fw.rotationSuggestionMode != 0) {
            installRotationSuggestionHooks(module, classLoader, config, handles)
        }

        // 12. Stop forcing Xiaomi GetApps & Xiaomi Downloads on implicit links
        if (fw.stopForceMiStoreAndDownload) {
            installStopForceMiStoreAndDownloadHooks(module, classLoader, config, handles)
        }

        // 13. Custom media volume steps (15..60) on HyperOS 4 stepless & legacy audio streams
        if (fw.customMediaVolumeSteps in 15..60) {
            installCustomMediaVolumeStepsHooks(module, classLoader, config, handles)
        }

        // 14. Disable high-volume safety warning & CSD momentary exposure alerts
        if (fw.disableHighVolumeWarning) {
            installDisableHighVolumeWarningHooks(module, classLoader, config, handles)
        }

        // 15. Disable non-thermal brightness dimming (BCBC, OPR, BCL/cycle-count, dynamic range cap)
        if (fw.disableNonThermalDimming) {
            installDisableNonThermalDimmingHooks(module, classLoader, config, handles)
        }

        // 16. Lift navigation charging cutoff / throttling in MiuiBatteryIntelligence
        if (fw.unlockNavChargingCutoff) {
            installUnlockNavChargingCutoffHooks(module, classLoader, config, handles)
        }

        // 17. Background clipboard read whitelist (ClipboardService + ClipboardChecker)
        if (fw.bgClipboardReadWhitelist.isNotBlank()) {
            bgClipboardWhitelist.installBgClipboardWhitelistHooks(module, classLoader, config, handles)
        }

        return handles
    }
}
