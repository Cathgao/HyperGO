package com.eggfine.hypergo.ui

/** What the module is doing right now, as the home page shows it. */
enum class ModuleStatus {
    /** Just started; LSPosed may still answer. */
    CONNECTING,

    /** Loaded, with every feature free to work. */
    ACTIVE,

    /** Loaded, but some features do not work, or kept failing and were turned off to protect the system. */
    TRIPPED,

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
        notWorkingCount > 0 -> ModuleStatus.TRIPPED
        else -> ModuleStatus.ACTIVE
    }
