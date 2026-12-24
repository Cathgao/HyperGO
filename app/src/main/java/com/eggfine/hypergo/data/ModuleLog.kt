package com.eggfine.hypergo.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One entry of the module log of LSPosed. */
data class LogEntry(
    /** "18:41:02", or empty when the line does not say. */
    val time: String,
    val level: Level,
    /** What HyperGO calls it, like `strategy_installed`; empty for lines of others. */
    val event: String,
    private val fields: Map<String, String>,
    val raw: String
) {
    enum class Level { INFO, WARNING, ERROR }

    /** The ID of the feature, or the start of the ID of one of its hooks. */
    val feature: String get() = fields["id"] ?: fields["target"].orEmpty()
    val target: String get() = fields["target"].orEmpty()
    val process: String get() = fields["package"] ?: fields["process"].orEmpty()

    companion object {
        private val HEADER = Regex("""^\[\s*(?:\d{4}-)?\d\d-\d\d[T ](\d\d:\d\d:\d\d)\S*\s.*?\s([VDIWEF])/[^\]]*]\s?(.*)$""")
        private val TIME = Regex("""\b(\d\d:\d\d:\d\d)\b""")
        private val LEVEL = Regex("""(?:^|\s)([VDIWEF])[/ ]""")
        private val EVENT = Regex("""\bevent=(\w+)""")
        private val FIELD = Regex("""\b(id|target|package|process)=(\S+)""")

        /** The newest first. Lines without a head of their own, like stack traces, belong to the one before. */
        fun parse(text: String): List<LogEntry> {
            val blocks = ArrayList<StringBuilder>()
            for (line in text.lineSequence()) {
                if (line.isBlank()) continue
                if (line.startsWith("[") || blocks.isEmpty()) blocks += StringBuilder(line) else blocks.last().append('\n').append(line)
            }
            return blocks.asReversed().map { of(it.toString()) }
        }

        private fun of(raw: String): LogEntry {
            val first = raw.lineSequence().first()
            val header = HEADER.matchEntire(first)
            val message = header?.groupValues?.get(3) ?: first
            val level = when (header?.groupValues?.get(2) ?: LEVEL.find(first)?.groupValues?.get(1)) {
                "E", "F" -> Level.ERROR
                "W" -> Level.WARNING
                else -> Level.INFO
            }
            return LogEntry(
                time = header?.groupValues?.get(1) ?: TIME.find(first)?.value.orEmpty(),
                level = level,
                event = EVENT.find(message)?.groupValues?.get(1).orEmpty(),
                fields = FIELD.findAll(message).associate { it.groupValues[1] to it.groupValues[2] },
                raw = raw
            )
        }
    }
}

/** The module log files of LSPosed, which only root can read. */
object ModuleLog {
    private const val MAX_BYTES = 400 * 1024

    /**
     * What HyperGO wrote since the phone started and the time before, so that a crash that ended in a
     * restart is still there. `null` without root.
     */
    suspend fun read(): String? = withContext(Dispatchers.IO) {
        val result = DiagnosticTools.runRootCommand(
            "for f in \$(ls -1tr /data/adb/lspd/log.old/modules*.log /data/adb/lspd/log/modules*.log 2>/dev/null); do cat \"\$f\"; echo; done " +
                "| awk '/^\\[/{k=/HyperGO|com\\.eggfine\\.hypergo/} k' | tail -c $MAX_BYTES"
        )
        if (result.exitCode == 0) result.output else null
    }
}
