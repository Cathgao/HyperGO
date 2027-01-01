package com.eggfine.hypergo.hook.core

import android.util.Log
import io.github.libxposed.api.XposedModule

/** Writes to the module log of LSPosed. Warnings and errors also go to the report, see [HookReport]. */
object HookLogger {
    private const val TAG = "HyperGO"
    private const val MAX_RECENT = 40
    private const val MAX_LINE = 400

    private val recent = ArrayDeque<String>()

    @Volatile
    private var module: XposedModule? = null

    /** Where this runs. Warnings name it, as the lines of all apps end up in one file. */
    @Volatile
    var process = ""

    /** The debug log of the settings: says what was not found and what was ignored. */
    @Volatile
    var isDebug = false

    internal val attached: XposedModule? get() = module

    fun attach(module: XposedModule) {
        this.module = module
    }

    fun recent(): List<String> = synchronized(recent) { recent.toList() }

    /** Only with the debug log turned on. [message] is not built otherwise. */
    inline fun debug(message: () -> String) {
        if (isDebug) writeDebug(message())
    }

    @PublishedApi
    internal fun writeDebug(message: String) {
        module?.log(Log.DEBUG, TAG, message)
        remember("D", message)
    }

    fun info(module: XposedModule, event: String, details: String = "") {
        module.log(Log.INFO, TAG, line(event, details))
    }

    fun warn(module: XposedModule, event: String, details: String = "", throwable: Throwable? = null) =
        write(module, Log.WARN, "W", event, details, throwable)

    fun error(module: XposedModule, event: String, details: String = "", throwable: Throwable? = null) =
        write(module, Log.ERROR, "E", event, details, throwable)

    private fun write(module: XposedModule, priority: Int, level: String, event: String, details: String, throwable: Throwable?) {
        val place = if (process.isEmpty() || "process=" in details) "" else " process=$process"
        val message = line(event, details) + place
        remember(level, message)
        if (throwable != null) {
            module.log(priority, TAG, message, throwable)
        } else {
            module.log(priority, TAG, message)
        }
    }

    private fun line(event: String, details: String) = if (details.isBlank()) "event=$event" else "event=$event $details"

    private fun remember(level: String, message: String) = synchronized(recent) {
        recent.addLast("${System.currentTimeMillis()} $level ${message.take(MAX_LINE)}")
        while (recent.size > MAX_RECENT) recent.removeFirst()
    }

    fun codedWarn(
        module: XposedModule,
        code: String,
        event: String,
        target: String,
        reason: String,
        recover: String = "skip",
        throwable: Throwable? = null
    ) = warn(module, event, "code=$code target=$target result=fail reason=$reason recover=$recover", throwable)

    fun codedError(
        module: XposedModule,
        code: String,
        event: String,
        target: String,
        reason: String,
        recover: String = "disable_hook",
        throwable: Throwable? = null
    ) = error(module, event, "code=$code target=$target result=fail reason=$reason recover=$recover", throwable)
}
