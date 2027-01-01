package com.eggfine.hypergo.ui

import android.content.Context
import android.net.Uri
import com.eggfine.hypergo.data.ModuleScopes
import com.eggfine.hypergo.data.Project
import com.eggfine.hypergo.hook.core.HookReport.State
import com.eggfine.hypergo.hook.core.SystemModuleCatalog

private const val MAX_SCOPES = 12
private const val MAX_RESTARTS = 8

/** The form on GitHub with what is known here, about [problem] or in general. It can be read and changed there before it is sent. */
fun HyperGoUiState.problemForm(context: Context, problem: RunRecord.Problem? = null): Uri = Project.problemForm(
    framework = framework,
    feature = problem?.let { context.getString(it.page.titleRes) }.orEmpty(),
    status = statusForForm(
        problem = problem,
        missingScopes = if (framework.isBound) ModuleScopes.missing(framework.scopes) else null,
        text = { context.getString(it) }
    )
)

/**
 * How HyperGO runs, by the same judgement as the run record. For the developer, so only names of the app are translated.
 * It ends up in public: nothing that the user has typed or picked, and no app that HyperGO is not made for.
 *
 * @param missingScopes `null` when LSPosed does not say
 */
internal fun HyperGoUiState.statusForForm(
    problem: RunRecord.Problem?, missingScopes: List<String>?, text: (Int) -> String
): List<String> = buildList {
    add("运行状态：${status.forForm(isFrameworkOutdated)}")
    if (problem != null) add("反馈的这一项：${problem.forForm(text)}")
    val restarts = pendingChanges.map { text(it.scope.labelRes) + if (it.scope.needsReboot) "（要重启手机）" else "" }
    add("改了设置还没重启的：${restarts.forForm(MAX_RESTARTS)}")
    if (missingScopes != null) add("没勾选的作用域：${missingScopes.forForm(MAX_SCOPES)}")

    // Last, as the end is what has to go when it gets too long.
    val record = runRecord
    if (record == null) {
        add("没生效或停用的功能：系统没有应答，不知道")
        return@buildList
    }
    val lines = record.paused.map { "整个应用已暂停，崩溃 ${it.count} 次（${knownName(it.name)}）" } +
        (if (isLauncherStopped) listOf("桌面修改已停用（${RunRecord.LAUNCHER}）") else emptyList()) +
        record.notWorking.map { it.forForm(text) }
    add("没生效或停用的功能：${if (lines.isEmpty()) "无" else "${lines.size} 项"}")
    lines.forEach { add("- $it") }
}

private fun List<String>.forForm(max: Int): String = when {
    isEmpty() -> "无"
    size <= max -> joinToString("、")
    else -> take(max).joinToString("、") + " 等 $size 个"
}

private fun RunRecord.Problem.forForm(text: (Int) -> String): String {
    val what = when {
        state == State.STOPPED -> "连续出错，已停用"
        state == State.NOT_FOUND -> "找不到要改的地方"
        failedToStart -> "启动时出错"
        else -> "出错 $failures 次"
    }
    return "${text(page.titleRes)}：$what（${report.id}，${knownName(packageName)}）"
}

/** LSPosed also loads HyperGO into apps that the user adds by hand. */
private fun knownName(packageName: String): String =
    if (SystemModuleCatalog.declaredScopes.any { it.first == packageName }) packageName else "其他应用"

private fun ModuleStatus.forForm(isFrameworkOutdated: Boolean): String = when (this) {
    ModuleStatus.CONNECTING -> "还没读到"
    ModuleStatus.ACTIVE, ModuleStatus.TRIPPED -> "已激活"
    ModuleStatus.WAITING -> "待重启手机，系统里还没有运行"
    ModuleStatus.OUTDATED -> "待重启手机，系统里还是另一个版本"
    ModuleStatus.SILENT -> "LSPosed 已加载，但系统里没有运行"
    ModuleStatus.STOPPED -> "手机连续启动失败，已退出系统框架"
    ModuleStatus.PAUSED -> "已在 HyperGO 里暂停"
    ModuleStatus.INACTIVE -> if (isFrameworkOutdated) "LSPosed 版本太旧" else "未激活"
}
