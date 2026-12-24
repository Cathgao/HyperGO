package com.eggfine.hypergo.data

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import com.eggfine.hypergo.BuildConfig
import com.eggfine.hypergo.FrameworkStatus
import com.eggfine.hypergo.hook.core.SystemBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Puts what helps to find a problem into one file. Nothing leaves the phone until the user shares it. */
object ReportExporter {

    /** Written for the developer, so [summary] and the names of the files are not translated. */
    suspend fun create(
        context: Context,
        prefs: HyperGoPreferences,
        framework: FrameworkStatus,
        reports: HookReports?,
        problems: List<String>
    ): File? = withContext(Dispatchers.IO) {
        runCatching {
            val folder = File(context.cacheDir, "reports").apply {
                deleteRecursively()
                mkdirs()
            }
            val stamp = SimpleDateFormat("MMdd_HHmm", Locale.US).format(Date())
            val file = File(folder, "HyperGO_report_$stamp.zip")
            val log = ModuleLog.read()
            ZipOutputStream(file.outputStream().buffered()).use { zip ->
                fun add(name: String, text: String) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(text.toByteArray())
                    zip.closeEntry()
                }
                add("summary.txt", summary(framework, reports, problems, hasLog = log != null))
                add("settings.json", BackupAndRestoreHelper.toJson(prefs).toString(2))
                add("results.json", "[" + SystemBridge.readReports().orEmpty().joinToString(",\n") + "]")
                if (log != null) {
                    add("log.txt", log)
                    add("exits.txt", exits(reports))
                }
            }
            file
        }.getOrNull()
    }

    private fun summary(framework: FrameworkStatus, reports: HookReports?, problems: List<String>, hasLog: Boolean) = buildString {
        appendLine("HyperGO ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        appendLine("手机：${DeviceInfo.model}（${Build.DEVICE}）")
        appendLine("系统：${DeviceInfo.osVersion}，Android ${Build.VERSION.RELEASE}（SDK ${Build.VERSION.SDK_INT}）")
        appendLine("框架：${DeviceInfo.describe(framework)}")
        val missing = if (framework.isBound) ModuleScopes.missing(framework.scopes) else emptyList()
        appendLine("没勾选的作用域：${missing.joinToString().ifEmpty { "无" }}")
        appendLine("日志：${if (hasLog) "有" else "无 Root，未包含"}")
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
            appendLine("- ${process.processName} v${process.moduleVersion}${if (process.isAlive) "" else "（已退出）"} $counts")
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

    fun share(context: Context, file: File): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("application/zip")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(file.name, uri)
        context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
}
