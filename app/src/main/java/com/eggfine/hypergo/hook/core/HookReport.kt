package com.eggfine.hypergo.hook.core

import android.app.Application
import android.os.Process
import com.eggfine.hypergo.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * What HyperGO did in this process: which features found their place, which did not, and what failed
 * later on. It goes to [SystemBridge], where the app reads it, so no root and no log file is needed.
 */
object HookReport {
    /** Part of the format between the processes: add to it, never rename. */
    enum class State(val code: String) {
        WORKING("ok"),

        /** Nothing could be hooked, as the system has none of the places it looks for. */
        NOT_FOUND("none"),
        FAILED("error"),

        /** Kept failing and was turned off until the process starts again. */
        STOPPED("stopped"),
        OFF("off")
    }

    class Feature internal constructor(val id: String) {
        internal var state = State.OFF
        internal var hooks = 0

        /** Every hook so far; [hooks] only has those that the strategy has handed over. */
        internal var placed = 0
        internal val missing = LinkedHashSet<String>()

        /** Not there either, but only looked for later on. This says nothing about [state]. */
        internal val missed = LinkedHashSet<String>()
        internal val errors = LinkedHashMap<String, Failure>()

        /** What a working feature could not do, in a word its page knows. */
        internal var remark: String? = null

        internal fun toJson(withMissed: Boolean = true) = JSONObject().apply {
            put("id", id)
            put("state", state.code)
            if (hooks > 0) put("hooks", hooks)
            if (missing.isNotEmpty()) put("missing", JSONArray(missing.toList()))
            remark?.let { put("remark", it) }
            if (withMissed && missed.isNotEmpty()) put("missed", JSONArray(missed.toList()))
            if (errors.isNotEmpty()) {
                put("errors", JSONArray(errors.map { (where, failure) ->
                    JSONObject().put("at", where).put("what", failure.what).put("count", failure.count)
                }))
            }
        }
    }

    /** Where a feature failed that threw instead of placing its hooks. */
    const val INSTALL = "install"

    internal class Failure(val what: String, var count: Int = 1)

    private const val MAX_MISSING = 24
    private const val MAX_MISSED = 64
    private const val MAX_MISSED_EACH = 16
    private const val MAX_ERRORS = 8
    private const val MAX_TEXT = 300
    private const val MAX_CALLS = 40L
    private const val UPDATE_DELAY_MS = 3_000L

    private val features = LinkedHashMap<String, Feature>()
    private val installing = ThreadLocal<Feature>()
    private val running = ThreadLocal.withInitial { arrayOfNulls<Any>(1) }

    /** The ids of the features by the names of their classes. */
    private val owners = HashMap<String, String>()

    /** What nobody can say the feature of. */
    private val missedByNobody = LinkedHashSet<String>()
    private var missedCount = 0
    private var missedMore = 0
    private var scanMs = 0L
    private var isUpdateQueued = false
    private var packageName = ""
    private var processName = ""
    private var startedAt = 0L

    /** Set when [CrashGuard] keeps HyperGO out of this process. */
    @Volatile
    var isPaused = false

    private val sender by lazy {
        ScheduledThreadPoolExecutor(1) { Thread(it, "HyperGO-report").apply { isDaemon = true } }.apply {
            setKeepAliveTime(10, TimeUnit.SECONDS)
            allowCoreThreadTimeOut(true)
        }
    }

    /** The feature that is being installed on this thread. Hooks keep it, to name it when they fail. */
    val current: Feature? get() = installing.get()

    /** Returns whether this is the first package; others, like plugins, belong to the report of that one. */
    fun begin(packageName: String, processName: String): Boolean {
        if (this.packageName.isNotEmpty()) return false
        this.packageName = packageName
        this.processName = processName
        startedAt = System.currentTimeMillis()
        return true
    }

    /** Runs [install] and takes note of what it does not find. */
    fun <T> record(id: String, install: (Feature) -> T): T {
        val feature = synchronized(features) { features.getOrPut(id) { Feature(id) } }
        installing.set(feature)
        try {
            return install(feature)
        } finally {
            installing.remove()
        }
    }

    fun placed(feature: Feature?) {
        if (feature != null) synchronized(features) { feature.placed++ }
    }

    /** Runs [install] for a feature that was installed without it, as its setting was off then. */
    fun recordLate(id: String, install: () -> Unit) = record(id) { feature ->
        val before = feature.placed
        install()
        val added = feature.placed - before
        if (added > 0) {
            val isFailing = feature.state == State.FAILED || feature.state == State.STOPPED
            setState(id, if (isFailing) feature.state else State.WORKING, added)
            publishSoon()
        }
    }

    fun setState(id: String, state: State, hooks: Int = 0) = synchronized(features) {
        features.getOrPut(id) { Feature(id) }.let {
            it.state = state
            it.hooks += hooks
        }
    }

    /** A class, field or method the system does not have. Only counts while a feature is installed. */
    fun missing(what: String) = missing { what }

    /** Without the text where nobody reads it. */
    inline fun missing(what: () -> String) {
        if (current != null) note(what())
    }

    @PublishedApi
    internal fun note(what: String) {
        val feature = installing.get() ?: return
        synchronized(features) {
            if (feature.missing.size < MAX_MISSING) feature.missing += what.take(MAX_TEXT)
        }
    }

    /** `null` once there is nothing to say any more. */
    fun remark(id: String, remark: String?) {
        synchronized(features) {
            val feature = features[id] ?: return
            if (feature.remark == remark) return
            feature.remark = remark
        }
        publishSoon()
    }

    /**
     * Holds the feature whose hook runs on this thread. A hook asks for this once and then only sets what is in it.
     * Threads keep it, so it is of a type of the system: one of HyperGO would keep the old code after a hot reload.
     */
    internal val onThread: Array<Any?> get() = running.get()!!

    internal val runningFeature: Feature? get() = onThread[0] as Feature?

    fun know(strategies: List<HookStrategy>) = synchronized(features) {
        for (strategy in strategies) owners[strategy.javaClass.name] = strategy.id
    }

    /**
     * [clazz] lacks the member [name], and it is not an installation that asks for it, or for a field, which
     * installations do not report. To be called once for each, as it takes its time.
     */
    internal fun missed(clazz: Class<*>?, name: String, what: () -> String) {
        // The app itself uses some of the hooks for its previews.
        if (packageName.isEmpty()) return
        val isFull = synchronized(features) { (missedCount >= MAX_MISSED).also { if (it) missedMore++ } }
        if (isFull) return
        val known = installing.get() ?: runningFeature
        val calls = if (known == null) ownCalls() else emptyList()
        val feature = known ?: synchronized(features) {
            calls.firstNotNullOfOrNull { owners[it.className.substringBefore('$')] }?.let { features[it] }
        }
        if (clazz != null && Substitutes.cover(clazz, name, feature?.id)) return
        val text = (if (feature != null) what() else listOfNotNull(what(), calls.firstOrNull()).joinToString(" @ ")).take(MAX_TEXT)
        synchronized(features) {
            val list = feature?.missed ?: missedByNobody
            if (text in list) return
            if (list.size >= MAX_MISSED_EACH) {
                missedMore++
            } else {
                list += text
                missedCount++
            }
        }
        publishSoon()
    }

    /** Who asked, from the inside out: the calls within HyperGO up to the first one of the system. */
    private fun ownCalls(): List<StackTraceElement> = runCatching {
        val own = HookReport::class.java.classLoader
        StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk { frames ->
            frames.takeWhile { it.declaringClass.classLoader === own }
                .filter { it.declaringClass != HookReport::class.java && it.declaringClass != ReflectHelper::class.java }
                .limit(MAX_CALLS)
                .map { it.toStackTraceElement() }
                .toList()
        }
    }.getOrDefault(emptyList())

    /** How long it took to install the hooks of an app that had to be searched first. */
    internal fun scanned(ms: Long) = synchronized(features) { scanMs += ms }

    fun failed(feature: Feature?, where: String, cause: Throwable, isStopped: Boolean = false) {
        if (feature == null) return
        synchronized(features) {
            val known = feature.errors[where]
            if (known != null) {
                known.count++
            } else if (feature.errors.size < MAX_ERRORS) {
                feature.errors[where] = Failure(describe(cause))
            }
            if (isStopped) feature.state = State.STOPPED else if (feature.state != State.STOPPED) feature.state = State.FAILED
        }
        publishSoon()
    }

    /** The same for a [feature] that is only known by its id, or not at all: then the log has to do. */
    internal fun failed(feature: String?, where: String, cause: Throwable, isStopped: Boolean) {
        val known = feature?.let { synchronized(features) { features[it] } }
        if (known != null) failed(known, where, cause, isStopped) else publishSoon()
    }

    /** The exception and the first own line in its stack, which says where to look. */
    private fun describe(cause: Throwable): String {
        val origin = cause.stackTrace.firstOrNull { it.className.startsWith("com.eggfine.") } ?: cause.stackTrace.firstOrNull()
        val message = cause.message.orEmpty().replace('\n', ' ')
        return "${cause.javaClass.simpleName}: $message @ $origin".take(MAX_TEXT)
    }

    /** Sends the report without keeping the start of the app waiting. */
    fun publish() {
        if (packageName.isEmpty()) return
        runCatching { sender.execute { runCatching { send() } } }
    }

    private fun publishSoon() {
        synchronized(features) {
            if (isUpdateQueued) return
            isUpdateQueued = true
        }
        runCatching {
            sender.schedule({
                synchronized(features) { isUpdateQueued = false }
                runCatching { send() }
            }, UPDATE_DELAY_MS, TimeUnit.MILLISECONDS)
        }
    }

    /** A report that is too long is not sent at all, so what was missed stays out of it then. */
    internal fun toSend(): String = toJson().let { if (it.length > SystemBridge.MAX_REPORT_CHARS) toJson(withMissed = false) else it }

    private fun send() = SystemBridge.publish(packageName, processName, toSend())

    fun clear() = synchronized(features) {
        features.clear()
        missedByNobody.clear()
        missedCount = 0
        missedMore = 0
        scanMs = 0
    }

    fun toJson(withMissed: Boolean = true): String = synchronized(features) {
        val list = JSONArray(features.values.map { it.toJson(withMissed) })
        JSONObject().apply {
            put("version", BuildConfig.VERSION_CODE)
            put("package", packageName)
            put("process", processName.ifEmpty { Application.getProcessName().orEmpty() })
            put("pid", Process.myPid())
            put("started", startedAt)
            put("time", System.currentTimeMillis())
            if (isPaused) put("paused", true)
            put("features", list)
            if (withMissed && missedByNobody.isNotEmpty()) put("missed", JSONArray(missedByNobody.toList()))
            val more = if (withMissed) missedMore else missedMore + missedCount
            if (more > 0) put("missed_more", more)
            if (scanMs > 0) put("scan_ms", scanMs)
            put("log", JSONArray(HookLogger.recent()))
        }.toString()
    }
}
