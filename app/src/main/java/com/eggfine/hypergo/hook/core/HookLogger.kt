package com.eggfine.hypergo.hook.core

import android.util.Log
import io.github.libxposed.api.XposedModule

object HookLogger {
    private const val TAG = "HyperGO"

    fun info(module: XposedModule, event: String, details: String = "") {
        val msg = if (details.isBlank()) "event=$event" else "event=$event $details"
        module.log(Log.INFO, TAG, msg)
    }

    fun warn(module: XposedModule, event: String, details: String = "", throwable: Throwable? = null) {
        val msg = if (details.isBlank()) "event=$event" else "event=$event $details"
        if (throwable != null) {
            module.log(Log.WARN, TAG, msg, throwable)
        } else {
            module.log(Log.WARN, TAG, msg)
        }
    }

    fun error(module: XposedModule, event: String, details: String = "", throwable: Throwable? = null) {
        val msg = if (details.isBlank()) "event=$event" else "event=$event $details"
        if (throwable != null) {
            module.log(Log.ERROR, TAG, msg, throwable)
        } else {
            module.log(Log.ERROR, TAG, msg)
        }
    }

    fun codedWarn(
        module: XposedModule,
        code: String,
        event: String,
        target: String,
        reason: String,
        recover: String = "skip",
        throwable: Throwable? = null
    ) {
        warn(
            module,
            event,
            "code=$code target=$target result=fail reason=$reason recover=$recover",
            throwable
        )
    }

    fun codedError(
        module: XposedModule,
        code: String,
        event: String,
        target: String,
        reason: String,
        recover: String = "disable_hook",
        throwable: Throwable? = null
    ) {
        error(
            module,
            event,
            "code=$code target=$target result=fail reason=$reason recover=$recover",
            throwable
        )
    }
}
