package com.eggfine.hypergo.ui

import com.eggfine.hypergo.BuildConfig
import com.eggfine.hypergo.data.HookReports
import com.eggfine.hypergo.data.ModuleScopes
import com.eggfine.hypergo.data.RunningTargetInfo

/** What the module is doing right now, as the home page shows it. */
enum class ModuleStatus {
    /** Just started; LSPosed may still answer. */
    CONNECTING,

    /** Loaded, with every feature free to work. */
    ACTIVE,

    /** Loaded, but some features do not work, or kept failing and were turned off to protect the system. */
    TRIPPED,

    /** The system only starts HyperGO with the next restart of the phone. Apps may already run it. */
    WAITING,

    /** The system still runs another version than the one that is installed. */
    OUTDATED,

    /** Loaded by LSPosed, but it does not run in the system. */
    SILENT,

    /** Stays out of the system, as the phone failed to start several times. */
    STOPPED,

    /** Turned off in HyperGO. */
    PAUSED,

    /** LSPosed has not loaded the module. */
    INACTIVE
}

/** The only API HyperGO is made for; as in `module.prop`. LSPosed does not load it with an older one. */
const val REQUIRED_API = 102

val HyperGoUiState.isFrameworkOutdated: Boolean
    get() = framework.isBound && framework.apiVersion < REQUIRED_API

val HyperGoUiState.status: ModuleStatus
    get() = when {
        !frameworkChecked && !framework.isBound -> ModuleStatus.CONNECTING
        !framework.isBound || isFrameworkOutdated -> ModuleStatus.INACTIVE
        !moduleEnabled -> ModuleStatus.PAUSED
        else -> systemStatus(
            isAsked = hookReportsRead,
            reports = hookReports,
            targets = framework.runningTargets,
            isSystemSelected = ModuleScopes.isSelected(HookReports.SYSTEM, framework.scopes),
            wasEnabledAtBoot = running.enabledAtBoot,
            ownVersion = BuildConfig.VERSION_CODE
        ) ?: if (notWorkingCount > 0) ModuleStatus.TRIPPED else ModuleStatus.ACTIVE
    }

/** What LSPosed may call the process of the system. */
private val SYSTEM_PROCESSES = setOf(HookReports.SYSTEM, "system_server", "android")

/**
 * What keeps HyperGO from working in the system, or `null` when nothing is known to.
 *
 * @param reports what the system answered; `null` when it did not
 * @param targets where LSPosed has loaded HyperGO; it may leave out the system, or say nothing at all
 * @param isSystemSelected without this scope the system never answers, which then means nothing
 * @param wasEnabledAtBoot when HyperGO was switched off then, the system had no reason to start it
 */
internal fun systemStatus(
    isAsked: Boolean,
    reports: HookReports?,
    targets: List<RunningTargetInfo>,
    isSystemSelected: Boolean,
    wasEnabledAtBoot: Boolean,
    ownVersion: Int
): ModuleStatus? {
    if (!isAsked) return ModuleStatus.CONNECTING
    val process = reports?.processes?.firstOrNull { it.packageName == HookReports.SYSTEM }
    val isLoaded = targets.any { it.processName in SYSTEM_PROCESSES }
    val version = systemVersion(reports, targets)
    return when {
        reports != null && reports.paused.any { it.name == HookReports.SYSTEM } -> ModuleStatus.STOPPED
        version > 0 && version != ownVersion.toLong() -> ModuleStatus.OUTDATED
        // Allowed to run again, which it does from the next start on.
        process?.isPaused == true -> ModuleStatus.WAITING
        reports != null || !isSystemSelected -> null
        isLoaded && wasEnabledAtBoot -> ModuleStatus.SILENT
        else -> ModuleStatus.WAITING
    }
}

/** The version of HyperGO in the system, or 0 when neither the system nor LSPosed tells. */
internal fun systemVersion(reports: HookReports?, targets: List<RunningTargetInfo>): Long =
    reports?.processes?.firstOrNull { it.packageName == HookReports.SYSTEM }?.moduleVersion?.toLong()?.takeIf { it > 0 }
        ?: targets.firstOrNull { it.processName in SYSTEM_PROCESSES }?.moduleVersion
        ?: 0L

/** Whether an older version was installed over the one in the system. */
internal val HyperGoUiState.isSystemNewer: Boolean
    get() = systemVersion(hookReports, framework.runningTargets) > BuildConfig.VERSION_CODE

/** Nothing runs HyperGO yet, so this is about the first restart and not about a part that is missing. */
private val HyperGoUiState.isFirstSetup: Boolean
    get() = hookReports == null && framework.runningTargets.isEmpty() && running.enabledAtBoot

/** Whether HyperGO still has to be set up, and how many of the three steps are behind the user. */
internal val HyperGoUiState.setupStepsDone: Int?
    get() = when {
        // The steps do not help before LSPosed is updated.
        isFrameworkOutdated -> null
        status == ModuleStatus.INACTIVE -> 0
        status == ModuleStatus.WAITING && isFirstSetup -> 2
        else -> null
    }
