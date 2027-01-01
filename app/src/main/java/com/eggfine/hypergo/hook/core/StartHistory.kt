package com.eggfine.hypergo.hook.core

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/**
 * What [CrashGuard] knows about the last starts of the system and what follows from it. Nothing here reads
 * a clock or a file. Whatever cannot be told apart from a restart that somebody asked for does not count.
 */
internal object StartHistory {
    /** A start of the system counts as good after this time. */
    const val SETTLED_MS = 120_000L
    const val BOOT_WINDOW_MS = 20 * 60_000L
    const val MAX_BOOTS = 3

    /** For crashes at any time after the start, which need proof. */
    const val CRASH_WINDOW_MS = 30 * 60_000L
    const val MAX_CRASHES = 3
    private const val MAX_KEPT = 12

    enum class End(val code: String) {
        /** Only counts when the start did not last. */
        UNKNOWN(""),
        CRASHED("crash"),
        ASKED("asked")
    }

    /** One start of `system_server`. [boot] is the same for all since the kernel started, or empty. */
    data class Start(
        val at: Long,
        val boot: String = "",
        val isSettled: Boolean = false,
        val end: End = End.UNKNOWN,
        val endedAt: Long = 0L
    )

    /** What the system wrote down itself. The times are those of the wall clock. */
    class Traces(
        /** Why the phone started, not the system: a soft restart leaves it as it was. */
        val bootReason: String = "",
        /** When `system_server` crashed or hung. */
        val crashes: List<Long> = emptyList(),
        /** When a start was through. */
        val completed: List<Long> = emptyList(),
        /** When native code crashed, of whatever process. */
        val tombstones: List<Long> = emptyList()
    )

    /** [starts] includes the one that begins. The numbers are of those before it. */
    class Begun(val starts: List<Start>, val failed: Int, val crashes: Int) {
        val isTooMuch get() = failed >= MAX_BOOTS || crashes >= MAX_CRASHES
    }

    fun begin(earlier: List<Start>, now: Long, boot: String, traces: Traces): Begun {
        val last = earlier.lastOrNull()
        val known = if (last == null) earlier else earlier.dropLast(1) + ended(last, now, boot, traces)
        return Begun(
            starts = (known + Start(now, boot)).takeLast(MAX_KEPT),
            // One that lasted shows that the system starts. The clock may be wrong this early, in either direction.
            failed = known.takeLastWhile { !it.isSettled }.count { it.end != End.ASKED && abs(now - it.at) < BOOT_WINDOW_MS },
            crashes = known.count { it.end == End.CRASHED && now - it.endedAt in 0 until CRASH_WINDOW_MS }
        )
    }

    private fun ended(last: Start, now: Long, boot: String, traces: Traces): Start {
        val isKnown = boot.isNotEmpty() && last.boot.isNotEmpty()
        val isSoft = isKnown && boot == last.boot
        if (isKnown && !isSoft && wasAsked(traces.bootReason)) return last.copy(end = End.ASKED, endedAt = now)
        val during = last.at..now
        traces.crashes.filter { it in during }.maxOrNull()?.let { return last.copy(end = End.CRASHED, endedAt = it) }
        // Restarting only the system leaves no reason behind, but a crash does.
        val isUnharmed = isSoft && traces.completed.any { it in during } && traces.tombstones.none { it in during }
        return if (isUnharmed) last.copy(end = End.ASKED, endedAt = now) else last
    }

    /** Only the menu of the system and HyperGO itself say so. A plain `reboot` can also be a forced one. */
    private fun wasAsked(reason: String) =
        reason.startsWith("reboot,userrequested") || reason.startsWith("shutdown,userrequested")

    /** Takes note that the start of [at] lasted. Its time is set again, as the clock may have been wrong. */
    fun settled(starts: List<Start>, at: Long, correctedAt: Long): List<Start> =
        starts.map { if (it.at == at) it.copy(at = correctedAt, isSettled = true) else it }

    /** The times in the names of the files that `DropBoxManagerService` keeps, as `tag@time.txt.gz`. */
    fun entryTimes(names: List<String>, vararg tags: String): List<Long> = names.mapNotNull { name ->
        val at = name.lastIndexOf('@')
        if (at > 0 && name.substring(0, at) in tags) name.substring(at + 1).substringBefore('.').toLongOrNull() else null
    }

    fun read(state: JSONObject, system: String): List<Start> {
        // What happened to another version of the system says nothing about this one.
        val written = state.optString("system")
        if (written.isNotEmpty() && written != system) return emptyList()
        val starts = state.optJSONArray("starts")
        val known = if (starts == null) emptyList() else (0 until starts.length()).mapNotNull { index ->
            val json = starts.optJSONObject(index) ?: return@mapNotNull null
            Start(
                at = json.optLong("at"),
                boot = json.optString("boot"),
                isSettled = json.optBoolean("settled"),
                end = End.entries.firstOrNull { it.code == json.optString("end") } ?: End.UNKNOWN,
                endedAt = json.optLong("ended")
            )
        }
        // Up to 1.6 there were only the times of the starts that had not lasted.
        val old = state.optJSONArray("boots")
        return known + if (old == null) emptyList() else (0 until old.length()).map { Start(old.optLong(it)) }
    }

    fun write(state: JSONObject, starts: List<Start>, system: String) {
        state.remove("boots")
        state.put("system", system)
        state.put("starts", JSONArray().apply {
            for (start in starts) put(JSONObject().apply {
                put("at", start.at)
                put("boot", start.boot)
                if (start.isSettled) put("settled", true)
                if (start.end != End.UNKNOWN) put("end", start.end.code).put("ended", start.endedAt)
            })
        })
    }
}
