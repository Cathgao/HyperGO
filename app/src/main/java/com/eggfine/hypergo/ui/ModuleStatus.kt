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

    /** Loaded, but features that kept failing were turned off to protect the system. */
    TRIPPED,

    /** Turned on in LSPosed, but the phone has not restarted since. */
    WAITING,

    /** The system still runs the HyperGO from before an update. */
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
            ownVersion = BuildConfig.VERSION_CODE
        ) ?: if (trippedCount > 0) ModuleStatus.TRIPPED else ModuleStatus.ACTIVE
    }

/** What LSPosed may call the process of the system. */
private val SYSTEM_PROCESSES = setOf(HookReports.SYSTEM, "system_server", "android")

/**
 * What keeps HyperGO from working in the system, or `null` when nothing is known to.
 *
 * @param reports what the system answered; `null` when it did not
 * @param targets where LSPosed has loaded HyperGO; it may leave out the system, or say nothing at all
 * @param isSystemSelected without this scope the system never answers, which then means nothing
 */
internal fun systemStatus(
    isAsked: Boolean,
    reports: HookReports?,
    targets: List<RunningTargetInfo>,
    isSystemSelected: Boolean,
    ownVersion: Int
): ModuleStatus? {
    if (!isAsked) return ModuleStatus.CONNECTING
    val process = reports?.processes?.firstOrNull { it.packageName == HookReports.SYSTEM }
    val target = targets.firstOrNull { it.processName in SYSTEM_PROCESSES }
    val version = process?.moduleVersion?.toLong()?.takeIf { it > 0 } ?: target?.moduleVersion ?: 0L
    return when {
        reports != null && reports.paused.any { it.name == HookReports.SYSTEM } -> ModuleStatus.STOPPED
        version > 0 && version != ownVersion.toLong() -> ModuleStatus.OUTDATED
        // Allowed to run again, which it does from the next start on.
        process?.isPaused == true -> ModuleStatus.WAITING
        reports != null || !isSystemSelected -> null
        target != null -> ModuleStatus.SILENT
        else -> ModuleStatus.WAITING
    }
}

/** Whether HyperGO still has to be set up, and how many of the three steps are behind the user. */
internal val HyperGoUiState.setupStepsDone: Int?
    get() = when {
        // The steps do not help before LSPosed is updated.
        isFrameworkOutdated -> null
        status == ModuleStatus.INACTIVE -> 0
        status == ModuleStatus.WAITING -> 2
        else -> null
    }
