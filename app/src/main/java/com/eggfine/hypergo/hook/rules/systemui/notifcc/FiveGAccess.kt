package com.eggfine.hypergo.hook.rules.systemui.notifcc

import java.lang.reflect.Method
import java.lang.reflect.Modifier

/** Publish the phone interface only once both reads and the write have been resolved. */
internal class FiveGAccess private constructor(
    private val getDefault: Method,
    private val capable: Method,
    private val enabled: Method,
    private val setEnabled: Method
) {
    @Volatile
    private var cachedManager: Any? = null

    private fun manager(): Any? {
        cachedManager?.let { return it }
        return synchronized(this) {
            cachedManager ?: getDefault.invoke(null)?.also { cachedManager = it }
        }
    }

    /** A failed query is not an instruction to enable the radio. */
    fun read(): Boolean? = runCatching {
        val manager = manager() ?: return@runCatching null
        if (capable.invoke(manager) == true) enabled.invoke(manager) as? Boolean else null
    }.getOrNull()

    fun change(checked: Boolean?) {
        val current = read() ?: return
        val manager = manager() ?: return
        val next = checked ?: !current
        if (next != current) setEnabled.invoke(manager, next)
    }

    companion object {
        fun resolve(type: Class<*>): FiveGAccess {
            val boolean = Boolean::class.javaPrimitiveType!!
            fun reader(name: String) = type.getDeclaredMethod(name).apply {
                require(returnType == boolean)
                isAccessible = true
            }
            val setter = type.getDeclaredMethod("setUserFiveGEnabled", boolean).apply {
                require(returnType == Void.TYPE || returnType == boolean)
                isAccessible = true
            }
            // Defer getDefault() until runtime: calling it in onPackageReady runs static
            // initializers before SystemUI has a Context, poisoning TelephonyManager$Holder.
            val getDefault = type.getDeclaredMethod("getDefault").apply {
                require(Modifier.isStatic(modifiers))
                isAccessible = true
            }
            return FiveGAccess(
                getDefault, reader("isFiveGCapable"), reader("isUserFiveGEnabled"), setter
            )
        }
    }
}
