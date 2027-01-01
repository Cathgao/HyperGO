package com.eggfine.hypergo.hook.rules.gesture

import android.content.Context
import android.os.Handler
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Proxy

/**
 * Tells when something else comes to the front than what was there at [watch], such as a call or the app of a notification.
 * A window of the system stays over all of them by itself. Nothing is registered before [watch] and after [leave]. SystemUI
 * hands on what the system says about the tasks, always on the main thread, where this belongs as well.
 */
internal class FrontTask(
    private val module: XposedModule, private val loader: ClassLoader, private val main: Handler, private val onChange: () -> Unit
) {
    private val below = TaskBelow()
    private var context: Context? = null
    private var listener: Any? = null
    private val source: Any? by lazy {
        ReflectHelper.loadClassOrNull(loader, "com.android.systemui.shared.system.TaskStackChangeListeners", module)
            ?.let { ReflectHelper.getStaticFieldValue<Any>(it, "INSTANCE") }
    }

    fun watch(context: Context) {
        leave()
        runCatching {
            val type = loader.loadClass("com.android.systemui.shared.system.TaskStackChangeListener")
            val made = Proxy.newProxyInstance(loader, arrayOf(type)) { proxy, method, args ->
                if (method.name == "onTaskStackChanged" || method.name == "onTaskMovedToFront") lookLater()
                when (method.name) {
                    "equals" -> proxy === args?.getOrNull(0)
                    "hashCode" -> System.identityHashCode(proxy)
                    "toString" -> "FrontTask"
                    // Null for a question with yes or no would be a crash in SystemUI.
                    else -> if (method.returnType == Boolean::class.javaPrimitiveType) false else null
                }
            }
            val from = checkNotNull(source) { "no source" }
            from.javaClass.getMethod("registerTaskStackListener", type).invoke(from, made)
            listener = made
            this.context = context
            below.remember(FlymeApps.topTask(context)?.taskId)
        }.onFailure { HookLogger.warn(module, "flyme_front_task", "fallback=stays", it) }
    }

    fun leave() {
        val old = listener ?: return
        listener = null
        context = null
        main.removeCallbacks(look)
        ReflectHelper.invokeMethod(source, "unregisterTaskStackListener", old)
    }

    /** SystemUI holds a lock while it tells us, and [leave] needs another one that somebody may have who waits for the first. */
    private fun lookLater() {
        main.removeCallbacks(look)
        main.post(look)
    }

    private val look = Runnable {
        val from = context ?: return@Runnable
        if (below.isLeft(runCatching { FlymeApps.topTask(from)?.taskId }.getOrNull())) onChange()
    }
}

/** The task that a window was opened over. */
internal class TaskBelow {
    private var task: Int? = null

    fun remember(top: Int?) { task = top }

    /** Whether another one is on [top] now. When nobody can tell which one it is, nothing has changed. */
    fun isLeft(top: Int?): Boolean {
        if (top == null) return false
        val old = task
        if (old == null) task = top
        return old != null && old != top
    }
}
