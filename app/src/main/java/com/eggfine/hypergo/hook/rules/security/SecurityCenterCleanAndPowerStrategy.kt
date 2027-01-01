package com.eggfine.hypergo.hook.rules.security

import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * Homepage purification, score, splash and Security Center UI strategy
 * for HyperOS 4 Security Center (`com.miui.securitycenter`).
 *
 * Strictly independent from [SecurityCenterHookStrategy] (anti-fraud / countdown / privacy hooks).
 *
 * Each switch has its hooks in a file of its own. When one of them is on, those of all are placed, so that the others
 * follow a change right away.
 */
class SecurityCenterCleanAndPowerStrategy : HookStrategy {
    override val id: String = "security_center_clean_and_power"
    override val targetPackage: String = "com.miui.securitycenter"
    override val matchAllSubProcesses: Boolean = true

    // PowerSaveService, which warns of a low battery, lives in the dot-separated remote process.
    override fun matchesProcess(processName: String?): Boolean =
        super.matchesProcess(processName) || processName == "$targetPackage.remote"

    private val bubbleApps = BubbleApps(id)

    override fun isEnabled(config: HookConfigStore): Boolean {
        val sec = config.system.security
        return config.moduleEnabled && (
            sec.lockSecurityScore100 ||
                sec.cleanSecurityHomeCards ||
                sec.skipSecuritySplash ||
                sec.removeChainLaunchDialog ||
                sec.unlockBubbleWhitelist ||
                sec.unlockSystemAppNetworkAndBattery ||
                sec.enhanceAppInfoGeekDetails ||
                sec.hideLowBattery20Dialog ||
                sec.cleanSidebarGameVideoToolbox ||
                sec.liftVideoToolboxHeatLimit ||
                sec.appLockShufflePin ||
                sec.bypassUsbInstallAndA11yGuard ||
                sec.keepAccessibilityServices
            )
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        if (HookLogger.process == "$targetPackage.remote") {
            if (config.system.security.hideLowBattery20Dialog) installLowBatteryHooks(module, classLoader, config, handles)
            return handles
        }

        installSkipSplashHooks(module, classLoader, config, handles)
        installCleanHomeCardsHooks(module, classLoader, config, handles)
        installLockScore100Hooks(module, classLoader, config, handles)
        installChainLaunchConfirmHooks(module, classLoader, config, handles)
        bubbleApps.installBubbleAppListHooks(module, classLoader, config, handles)
        installSystemAppNetAndPowerHooks(module, classLoader, config, handles)
        installAppInfoDetailsHooks(module, classLoader, config, handles)
        installLowBatteryHooks(module, classLoader, config, handles)
        installToolboxAndSidebarHooks(module, classLoader, config, handles)
        installNumericKeypadOrderHooks(module, classLoader, config, handles)
        installUsbDialogAndA11yKeepHooks(module, classLoader, config, handles)

        return handles
    }
}
