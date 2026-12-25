package com.eggfine.hypergo.hook.core

import java.util.concurrent.Executor

/**
 * Single-flight hardware temperature coordinator.
 *
 * Guarantees:
 * - At most one in-flight read per `sourceCode`, shared across all subscribed views and timer ticks.
 * - Normal periodic refreshes or multiple visible views never cancel an in-flight read.
 * - Unsubscribing, switching source, or disabling invalidates only that subscriber's delivery
 *   without blocking the caller thread.
 */
class TempSourceCoordinator(
    private val ioExecutor: Executor,
    private val readTemp: (sourceCode: Int) -> Float?,
    private val onNoSubscribers: () -> Unit,
    private val deliver: (Runnable) -> Unit,
    private val onBackendSample: ((sourceCode: Int, tempC: Float?) -> Unit)? = null
) {
    private val lock = Any()
    private val subscribersBySource = HashMap<Int, LinkedHashSet<Subscription>>()
    private val inFlightSources = HashSet<Int>()

    class Subscription(
        val sourceCode: Int,
        val onResult: (Float?) -> Unit
    ) {
        @Volatile
        internal var active: Boolean = true
    }

    /** Subscribes [onResult] to [sourceCode] (replaces nothing; caller should unsubscribe old handle). */
    fun subscribe(sourceCode: Int, onResult: (Float?) -> Unit): Subscription {
        val sub = Subscription(sourceCode, onResult)
        synchronized(lock) {
            subscribersBySource.getOrPut(sourceCode) { LinkedHashSet() }.add(sub)
        }
        return sub
    }

    /** Cancels [subscription] immediately on caller thread; queues cleanup if no subscribers remain. */
    fun unsubscribe(subscription: Subscription?) {
        if (subscription == null) return
        subscription.active = false
        val empty = synchronized(lock) {
            val set = subscribersBySource[subscription.sourceCode]
            set?.remove(subscription)
            if (set != null && set.isEmpty()) {
                subscribersBySource.remove(subscription.sourceCode)
            }
            subscribersBySource.isEmpty()
        }
        if (empty) {
            onNoSubscribers()
        }
    }

    /**
     * Ensures one in-flight read is running for [sourceCode].
     * If a read is already in flight for this source, this call is a no-op and the result
     * will be delivered to all active subscribers once that read finishes.
     *
     * @return `true` if a new read was dispatched, `false` if coalesced into an existing in-flight read.
     */
    fun requestRead(sourceCode: Int): Boolean {
        synchronized(lock) {
            if (sourceCode in inFlightSources) return false
            if (subscribersBySource[sourceCode].isNullOrEmpty()) return false
            inFlightSources.add(sourceCode)
        }
        ioExecutor.execute {
            val value = runCatching { readTemp(sourceCode) }.getOrNull()
            onBackendSample?.invoke(sourceCode, value)
            val targets = synchronized(lock) {
                inFlightSources.remove(sourceCode)
                subscribersBySource[sourceCode]?.filter { it.active }?.toList().orEmpty()
            }
            if (targets.isNotEmpty()) {
                deliver {
                    for (sub in targets) {
                        if (sub.active) {
                            sub.onResult(value)
                        }
                    }
                }
            }
        }
        return true
    }

    /** Number of currently active subscribers across all sources (for diagnostics/tests). */
    fun activeSubscriberCount(): Int = synchronized(lock) {
        subscribersBySource.values.sumOf { it.size }
    }
}
