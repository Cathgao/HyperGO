package com.eggfine.hypergo.ui.catalog

import androidx.annotation.StringRes
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.SystemModulesConfig

/** Features that can damage the phone or its data. Each risk is explained once, before first use. */
enum class RiskySetting(
    @StringRes val messageRes: Int,
    val isOn: (SystemModulesConfig) -> Boolean
) {
    SIGNATURE_CHECKS(
        messageRes = R.string.risk_signature_checks,
        isOn = {
            it.framework.corePatchDisableDigestVerify ||
                it.framework.corePatchAllowMismatchedSign ||
                it.framework.corePatchBypassPermissionSign
        }
    ),
    PROTECTED_APPS(
        messageRes = R.string.risk_protected_apps,
        isOn = { it.framework.allowUninstallProtectedApps }
    ),
    OTA_VALIDATION(
        messageRes = R.string.risk_ota_validation,
        isOn = { it.updater.disableOtaValidate }
    ),
    OLDER_PATCH(
        messageRes = R.string.risk_older_patch,
        isOn = { it.updater.allowOlderPatch }
    ),
    OTHER_MODEL(
        messageRes = R.string.risk_other_model,
        isOn = { it.updater.spoofModDevice.isNotBlank() }
    ),
    THERMAL_LIMITS(
        messageRes = R.string.risk_thermal_limits,
        isOn = { it.framework.disableThermalKillAndLimit }
    ),
    FIXED_DEBUG_PORT(
        messageRes = R.string.risk_fixed_debug_port,
        isOn = { it.framework.adbFixedTcpPortEnabled }
    )
}
