package com.eggfine.hypergo.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.KeyTrigger
import com.eggfine.hypergo.hook.rules.gesture.KeyActions
import kotlin.concurrent.thread

/**
 * The commands behind `KeyAction.COMMAND`. They run with root access, so they are kept apart from the settings: nobody
 * can bring one along in a shared configuration or a backup.
 */
class KeyCommands(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("key_commands", Context.MODE_PRIVATE)

    operator fun get(trigger: KeyTrigger): String = prefs.getString(trigger.name, "").orEmpty()

    operator fun set(trigger: KeyTrigger, command: String) =
        prefs.edit().putString(trigger.name, command.trim().take(MAX_CHARS)).apply()

    private companion object {
        const val MAX_CHARS = 4000
    }
}

/**
 * Runs the command of a gesture. Apps cannot send this (see the manifest), and all it says is which gesture.
 */
class CommandReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val name = intent.getStringExtra(KeyActions.EXTRA_TRIGGER)
        val trigger = KeyTrigger.entries.firstOrNull { it.name == name } ?: return
        val command = KeyCommands(context)[trigger]
        if (command.isBlank()) return
        val pending = goAsync()
        thread(name = "HyperGO-Command") {
            try {
                val result = DiagnosticTools.executeShell(command, useRoot = true, timeoutSec = TIMEOUT_SEC)
                Log.i("HyperGO-Command", "$trigger exit=${result.exitCode}")
                if (result.exitCode == DiagnosticTools.EXIT_SU_UNAVAILABLE) context.mainExecutor.execute {
                    Toast.makeText(context, R.string.key_command_no_root, Toast.LENGTH_LONG).show()
                }
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        /** A receiver in the foreground has ten seconds. */
        const val TIMEOUT_SEC = 9L
    }
}
