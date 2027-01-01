package com.eggfine.hypergo.ui

import com.eggfine.hypergo.BuildConfig
import com.eggfine.hypergo.data.FeatureReport
import com.eggfine.hypergo.data.HookReports
import com.eggfine.hypergo.data.PausedTarget
import com.eggfine.hypergo.data.ProcessReport
import com.eggfine.hypergo.hook.core.HookReport.State
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.SettingCatalog

/** The reports of the hooked apps, in terms of the pages the user knows. */
class RunRecord(
    val apps: List<AppRecord>,
    val problems: List<Problem>,
    val paused: List<PausedTarget>
) {
    val workingCount: Int get() = apps.sumOf { it.workingCount }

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
    data class Problem(val packageName: String, val page: HyperGoSubPage, val report: FeatureReport) {
        val state: State get() = report.state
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
        /** From harmless to serious, as one page can have several features in the same app. */
        private val SEVERITY = listOf(State.OFF, State.WORKING, State.NOT_FOUND, State.FAILED, State.STOPPED)

        fun of(reports: HookReports, config: ConfigSnapshot): RunRecord {
            val active = SettingCatalog.activeCounts(config)
            val pausedNames = reports.paused.mapTo(HashSet()) { it.name }
            val apps = reports.processes.filter { it.isAlive }.groupBy { it.packageName }.map { (name, processes) ->
                AppRecord(
                    packageName = name,
                    features = pageStates(name, processes, active),
                    isPaused = name in pausedNames || processes.any { it.isPaused },
                    isOutdated = processes.any { it.moduleVersion != BuildConfig.VERSION_CODE }
                )
            }.sortedWith(compareByDescending<AppRecord> { it.isPaused }.thenByDescending { it.problemCount }.thenByDescending { it.workingCount })
            return RunRecord(
                apps = apps,
                problems = apps.flatMap { app -> app.features.mapNotNull { it.problem } },
                paused = reports.paused
            )
        }

        private fun pageStates(packageName: String, processes: List<ProcessReport>, active: Map<HyperGoSubPage, Int>): List<PageState> =
            processes.flatMap { it.features }.filter { it.id !in PARTS_WITHOUT_PAGE }.flatMap { feature ->
                val known = pagesOf(feature.id)
                val pages = known.ifEmpty { listOf(listOfPagesFor(packageName)) }
                // Nobody can tell whether one without a page is in use, so it is shown as it is.
                val inUse = if (known.isEmpty()) pages else pages.filter { (active[it] ?: 0) > 0 }
                when {
                    feature.state == State.OFF -> listOf(PageState(pages.first(), State.OFF, null))
                    // Some always look for their place. That only matters when a setting of them is in use.
                    inUse.isEmpty() && !feature.state.isFailure -> listOf(PageState(pages.first(), State.OFF, null))
                    feature.state.isProblem -> {
                        val page = inUse.firstOrNull() ?: pages.first()
                        listOf(PageState(page, feature.state, Problem(packageName, page, feature)))
                    }
                    else -> inUse.map { PageState(it, feature.state, null) }
                }
            }.groupBy { it.page }.map { (_, states) -> states.maxBy { SEVERITY.indexOf(it.state) } }
                .sortedByDescending { SEVERITY.indexOf(it.state) }
    }
}

private val State.isFailure: Boolean get() = this == State.FAILED || this == State.STOPPED
val State.isProblem: Boolean get() = isFailure || this == State.NOT_FOUND
