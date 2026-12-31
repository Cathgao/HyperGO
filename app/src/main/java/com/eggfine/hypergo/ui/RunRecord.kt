package com.eggfine.hypergo.ui

import com.eggfine.hypergo.BuildConfig
import com.eggfine.hypergo.data.FeatureReport
import com.eggfine.hypergo.data.HookReports
import com.eggfine.hypergo.data.PausedTarget
import com.eggfine.hypergo.data.ProcessReport
import com.eggfine.hypergo.hook.core.HookReport
import com.eggfine.hypergo.hook.core.HookReport.State
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.SettingCatalog

/** The reports of the hooked apps, in terms of the pages the user knows. */
class RunRecord(
    val apps: List<AppRecord>,
    val problems: List<Problem>,
    val paused: List<PausedTarget>,
    /** Pages with a setting in use in one of the [paused] apps. */
    private val pausedPages: Set<HyperGoSubPage>
) {
    val workingCount: Int get() = apps.sumOf { it.workingCount }

    /** Without what only fails now and then, or is not in use. */
    val notWorking: List<Problem> get() = problems.filter { it.isNotWorking }

    val stopped: List<Problem> get() = notWorking.filter { it.state == State.STOPPED }

    fun isPausedOn(page: HyperGoSubPage): Boolean = page in pausedPages

    /** What may keep a setting in use on [page] from working. One feature can have settings on several pages. */
    fun problemOn(page: HyperGoSubPage): Problem? = notWorking.firstOrNull { page in it.pagesInUse }

    data class AppRecord(
        val packageName: String,
        val features: List<PageState>,
        val isPaused: Boolean,
        /** Started before HyperGO was updated. */
        val isOutdated: Boolean
    ) {
        val workingCount: Int get() = features.count { it.state == State.WORKING }
        val problemCount: Int get() = features.count { it.state.isProblem }
    }

    data class PageState(val page: HyperGoSubPage, val state: State, val problem: Problem?)

    /** A feature that does not do what its settings promise. */
    data class Problem(
        val packageName: String,
        val page: HyperGoSubPage,
        val report: FeatureReport,
        /** Every page with a setting in use that this, or what [page] hides behind it, may concern. Empty when it is not in use. */
        val pagesInUse: Set<HyperGoSubPage>
    ) {
        val state: State get() = report.state

        val isInUse: Boolean get() = pagesInUse.isNotEmpty()

        /** Errors while it runs leave the rest of the feature working; one at the start leaves nothing of it. */
        val isNotWorking: Boolean
            get() = isInUse && (state != State.FAILED || failedToStart)

        val failedToStart: Boolean
            get() = state == State.FAILED && report.hooks == 0 && report.errors.any { it.where == HookReport.INSTALL }
        val failures: Int get() = report.errors.sumOf { it.count }

        /** For the developer. */
        val details: String
            get() = buildList {
                add("${report.id}, ${report.state.code}, hooks=${report.hooks}")
                report.errors.forEach { add("${it.where} ×${it.count}\n${it.what}") }
                if (report.missing.isNotEmpty()) add("not found:\n" + report.missing.joinToString("\n"))
            }.joinToString("\n\n")
    }

    companion object {
        /** The launcher runs no Java code, so it has no reports, only a note that it crashed. */
        const val LAUNCHER = "com.miui.home"

        /** From harmless to serious, as one page can have several features in the same app. */
        private val SEVERITY = listOf(State.OFF, State.WORKING, State.NOT_FOUND, State.FAILED, State.STOPPED)
        private val BY_SEVERITY = compareBy<PageState>({ it.problem?.isNotWorking == true }, { SEVERITY.indexOf(it.state) })

        fun of(
            reports: HookReports,
            config: ConfigSnapshot,
            active: Map<HyperGoSubPage, Int> = SettingCatalog.activeCounts(config)
        ): RunRecord {
            val pausedNames = reports.paused.mapTo(HashSet()) { it.name }
            val apps = reports.processes.filter { it.isAlive }.groupBy { it.packageName }.map { (name, processes) ->
                AppRecord(
                    packageName = name,
                    features = pageStates(name, processes, config, active),
                    isPaused = name in pausedNames || processes.any { it.isPaused },
                    isOutdated = processes.any { it.moduleVersion != BuildConfig.VERSION_CODE }
                )
            }.sortedWith(compareByDescending<AppRecord> { it.isPaused }.thenByDescending { it.problemCount }.thenByDescending { it.workingCount })
            return RunRecord(
                apps = apps,
                problems = apps.flatMap { app -> app.features.mapNotNull { it.problem } },
                paused = reports.paused,
                pausedPages = reports.paused.flatMapTo(HashSet()) { SettingCatalog.pagesInUseIn(it.name, config) }
            )
        }

        /**
         * How many features do not work in [packages] after their restart at [time]. `null` when that is not
         * known: they have not reported since, or are not running.
         */
        fun notWorkingAfterRestart(reports: HookReports, config: ConfigSnapshot, packages: Set<String>, time: Long): Int? {
            val own = reports.processes.filter { it.isAlive && it.packageName in packages }
            if (own.isEmpty() || own.any { it.started <= time }) return null
            val record = of(reports, config)
            return record.notWorking.count { it.packageName in packages } + record.paused.count { it.name in packages }
        }

        private fun pageStates(
            packageName: String, processes: List<ProcessReport>, config: ConfigSnapshot, active: Map<HyperGoSubPage, Int>
        ): List<PageState> =
            processes.flatMap { it.features }.flatMap { feature ->
                val pages = pagesOf(feature.id)
                val inUse = if (isWanted(feature.id, config)) pages.filter { (active[it] ?: 0) > 0 } else emptyList()
                when {
                    pages.isEmpty() -> emptyList()
                    feature.state == State.OFF -> listOf(PageState(pages.first(), State.OFF, null))
                    // Some always look for their place. That only matters when a setting of them is in use.
                    inUse.isEmpty() && !feature.state.isFailure -> listOf(PageState(pages.first(), State.OFF, null))
                    feature.state.isProblem -> {
                        val page = inUse.firstOrNull() ?: pages.first()
                        listOf(PageState(page, feature.state, Problem(packageName, page, feature, inUse.toSet())))
                    }
                    else -> inUse.map { PageState(it, feature.state, null) }
                }
            }.groupBy { it.page }.map { (_, states) -> worstOf(states) }
                .sortedWith(BY_SEVERITY.reversed())

        /** The others of the same page are not listed, so their pages have to lead to this one. */
        private fun worstOf(states: List<PageState>): PageState {
            val worst = states.maxWith(BY_SEVERITY)
            if (worst.problem?.isNotWorking != true) return worst
            val pages = states.mapNotNull { it.problem }.filter { it.isNotWorking }.flatMapTo(HashSet()) { it.pagesInUse }
            return worst.copy(problem = worst.problem.copy(pagesInUse = pages))
        }
    }
}

private val State.isFailure: Boolean get() = this == State.FAILED || this == State.STOPPED
val State.isProblem: Boolean get() = isFailure || this == State.NOT_FOUND
