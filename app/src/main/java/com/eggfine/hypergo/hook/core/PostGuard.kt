package com.eggfine.hypergo.hook.core

import android.os.Looper
import android.os.SystemClock
import io.github.libxposed.api.XposedModule
import java.util.concurrent.ConcurrentHashMap

/**
 * Keeps an app going when something fails that HyperGO gave to a `Handler`, or a receiver of its own. No hook is
 * around those, so one of them would end the whole app, and after a few times all of HyperGO in it.
 *
 * It is the last resort of the main thread and costs nothing before: by then the loop has ended, and it is
 * started again. Only what the loop called directly may go on like that, as nothing of the system is left half
 * done. What fails while the system draws or animates ends the app as ever.
 */
internal class PostGuard(
    private val previous: Thread.UncaughtExceptionHandler,
    private val isOwn: (String) -> Boolean,
    private val mayGoOn: (Throwable, Array<StackTraceElement>) -> Boolean,
    private val loop: () -> Unit
) : Thread.UncaughtExceptionHandler {

    override fun uncaughtException(thread: Thread, first: Throwable) {
        var thrown = first
        while (true) {
            val stack = runCatching { ownCall(thrown, isOwn) }.getOrNull()
            if (stack == null || !runCatching { mayGoOn(thrown, stack) }.getOrDefault(false)) break
            try {
                return loop()
            } catch (next: Throwable) {
                thrown = next
            }
        }
        previous.uncaughtException(thread, thrown)
    }

    companion object {
        private const val HANDLER = "android.os.Handler"
        private const val LOOPER = "android.os.Looper"
        private const val RECEIVERS = "android.app.LoadedApk\$ReceiverDispatcher"

        /** So many failures at once are more than one bad task: then the app ends and [CrashGuard] takes over. */
        private const val MAX_FAILURES = FailureWindow.MAX
        private const val SPAN_MS = 10_000L

        /** The features by the names of their classes. */
        private val features = ConcurrentHashMap<String, String>()
        private var isInstalled = false

        fun register(strategy: HookStrategy) {
            for (part in strategy.helpers + strategy.javaClass) features[part.name] = strategy.id
        }

        /** To be called on any thread, before the first feature is installed. */
        @Synchronized
        fun install(module: XposedModule) {
            if (isInstalled) return
            val thread = Looper.getMainLooper()?.thread ?: return
            isInstalled = true
            val own = PostGuard::class.java.classLoader
            val flood = FailureWindow(SPAN_MS)
            thread.uncaughtExceptionHandler = PostGuard(
                previous = thread.uncaughtExceptionHandler ?: return,
                // Most names are short ones in a release, but the class loader is that of HyperGO.
                isOwn = { it.startsWith("com.eggfine.hypergo.") || runCatching { Class.forName(it, false, own).classLoader === own }.getOrDefault(false) },
                mayGoOn = { thrown, stack ->
                    val mayGoOn = SafeModeFuse.enabled && thrown !is VirtualMachineError &&
                        !flood.add(SystemClock.elapsedRealtime(), MAX_FAILURES)
                    if (mayGoOn) SafeModeFuse.failedOutside(module, featureOf(stack, features), whereOf(stack), thrown)
                    mayGoOn
                },
                loop = Looper::loop
            )
        }

        /** The calls from the loop up to where [thrown] comes from, if the first of them went to HyperGO. */
        internal fun ownCall(thrown: Throwable, isOwn: (String) -> Boolean): Array<StackTraceElement>? {
            val stack = thrown.stackTrace
            var index = stack.indexOfLast { it.className == HANDLER }
            if (index < 0 || stack.getOrNull(index + 1)?.className != LOOPER) return null
            while (index >= 0 && (stack[index].className == HANDLER || stack[index].className.startsWith(RECEIVERS))) index--
            // The system has finished the broadcast before it throws what the receiver threw.
            if (index < 0) return thrown.cause?.takeIf { it !== thrown }?.let { ownCall(it, isOwn) }
            return if (isOwn(stack[index].className)) stack.copyOfRange(0, index + 1) else null
        }

        /** The feature that the loop called, rather than one that this one uses. */
        internal fun featureOf(stack: Array<StackTraceElement>, features: Map<String, String>): String? =
            stack.reversed().firstNotNullOfOrNull { features[it.className.substringBefore('$')] }

        /**
         * In a release the loop calls a class that many files share. The hooks keep their names, but what R8
         * makes itself is called `a` or `s80`, even next to them.
         */
        internal fun whereOf(stack: Array<StackTraceElement>): String {
            val named = stack.lastOrNull { it.className.startsWith("com.eggfine.hypergo.hook.") && nameOf(it)[0].isUpperCase() }
            return nameOf(named ?: stack.last())
        }

        private fun nameOf(call: StackTraceElement) = call.className.substringAfterLast('.')
    }
}
