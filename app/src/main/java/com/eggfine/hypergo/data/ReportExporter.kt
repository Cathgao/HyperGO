package com.eggfine.hypergo.data

import android.content.Context
import android.os.Build
import com.eggfine.hypergo.BuildConfig
import com.eggfine.hypergo.data.FrameworkStatus
import com.eggfine.hypergo.hook.core.SystemBridge
import com.eggfine.hypergo.hook.core.SystemModuleCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** The stored settings for a report. What is [personal] is not among the [values], there is only how much of it there is. */
class ReportSettings(val values: Map<String, Any?>, val personal: Map<String, Int>) {
    /** Like a backup, so that it can be imported to try the settings out. That leaves out what is personal. */
    fun toJson(): JSONObject = BackupAndRestoreHelper.toJson(values)
        .put("personal", JSONObject().apply { for ((key, count) in personal) put(key, "已填 $count 项") })
}

/** Another app may only read a file some time after it was shared. */
private const val KEPT_MS = 60 * 60 * 1000L

/** For files that leave the app. The ones of the last hour stay, as someone may still be sending them. */
internal fun outgoingFolder(context: Context): File = File(context.cacheDir, "reports").apply {
    mkdirs()
    dropOldFiles(this, System.currentTimeMillis())
}

internal fun dropOldFiles(folder: File, now: Long) {
    folder.listFiles()?.filter { now - it.lastModified() > KEPT_MS }?.forEach { it.delete() }
}

/** Puts what helps to find a problem into one file. Nothing leaves the phone until the user shares it. */
object ReportExporter {

    fun fileName(): String = "HyperGO_report_${SimpleDateFormat("MMdd_HHmm", Locale.US).format(Date())}.zip"

    /** Written for the developer, so [summary] and the names of the files are not translated. */
    suspend fun create(
        context: Context,
        settings: ReportSettings,
        framework: FrameworkStatus,
        reports: HookReports?,
        problems: List<String>,
        withModules: Boolean
    ): File? = withContext(Dispatchers.IO) {
        runCatching {
            // Whoever has the last one of the same minute open can still read it to its end.
            val file = File(outgoingFolder(context), fileName()).apply { delete() }
            val log = ModuleLog.read()
            ZipOutputStream(file.outputStream().buffered()).use { zip ->
                fun add(name: String, text: String) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(text.toByteArray())
                    zip.closeEntry()
                }
                val modules = if (withModules) {
                    OtherModules.describe(OtherModules.find(context), SystemModuleCatalog.declaredScopes.mapTo(HashSet()) { it.first })
                } else {
                    "没有选择带上"
                }
                add("summary.txt", summary(framework, reports, problems, modules, AodState.read(context), hasLog = log != null))
                add("settings.json", settings.toJson().toString(2))
                add("results.json", "[" + SystemBridge.readReports().orEmpty().joinToString(",\n") + "]")
                if (log != null) {
                    add("log.txt", log)
                    add("exits.txt", exits(reports))
                }
            }
            file
        }.getOrNull()
    }

    internal fun summary(
        framework: FrameworkStatus, reports: HookReports?, problems: List<String>, modules: String, aod: String, hasLog: Boolean
    ) = buildString {
        appendLine("HyperGO ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        appendLine("手机：${DeviceInfo.model}（${Build.DEVICE}）")
        appendLine("系统：${DeviceInfo.osVersion}，Android ${Build.VERSION.RELEASE}（SDK ${Build.VERSION.SDK_INT}）")
        appendLine("框架：${DeviceInfo.describe(framework)}")
        val missing = if (framework.isBound) ModuleScopes.missing(framework.scopes) else emptyList()
        appendLine("没勾选的作用域：${missing.joinToString().ifEmpty { "无" }}")
        appendLine("改同样应用的其他模块（装了不等于启用，没有图标和设置入口的看不到）：$modules")
        appendLine("日志：${if (hasLog) "有" else "无 Root，未包含"}")
        appendLine()
        appendLine("息屏状态（导出时系统里的值）")
        appendLine(aod)
        appendLine()
        if (reports == null) {
            appendLine("system_server 没有应答：没勾选系统框架，或更新后还没重启手机。")
            return@buildString
        }
        for (pause in reports.paused) appendLine("已暂停：${pause.name}，崩溃 ${pause.count} 次 ${pause.reason}")
        appendLine("需要留意（${problems.size}）")
        problems.forEach { appendLine("- $it") }
        appendLine()
        appendLine("运行过的进程（${reports.processes.size}）")
        for (process in reports.processes) {
            val counts = process.features.groupingBy { it.state.code }.eachCount()
            appendLine("- ${process.processName} v${process.moduleVersion}${if (process.isAlive) "" else "（已退出）"} $counts${if (process.scanMs > 0) "，含扫描的启动用时 ${process.scanMs} 毫秒" else ""}")
        }
        val missed = reports.processes.filter { it.missedCount > 0 }
        if (missed.isEmpty()) return@buildString
        appendLine()
        appendLine("运行中没找到的成员，功能可能照常工作（${missed.sumOf { it.missedCount }}）")
        for (process in missed) {
            appendLine("[${process.processName}]")
            appendLine(missedIn(listOf(process)))
        }
    }

    /** Why System UI and the apps with problems ended the last few times. */
    private suspend fun exits(reports: HookReports?): String {
        val packages = setOf("com.android.systemui") + reports?.paused.orEmpty().map { it.name }
        val names = packages.filter { name -> name.all { it.isLetterOrDigit() || it in "._" } }
        return names.map { name ->
            DiagnosticTools.runRootCommand("dumpsys activity exit-info $name | grep -E 'timestamp|reason|description' | head -n 60").output
        }.joinToString("\n\n")
    }
}
