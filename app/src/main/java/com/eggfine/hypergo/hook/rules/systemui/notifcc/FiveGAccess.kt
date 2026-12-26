package com.eggfine.hypergo.hook.rules.systemui.notifcc

import java.lang.reflect.Method

/** Publish the phone interface only once both reads and the write have been resolved. */
internal class FiveGAccess private constructor(
    private val manager: Any,
    private val capable: Method,
    private val enabled: Method,
    private val setEnabled: Method
) {
    /** A failed query is not an instruction to enable the radio. */
    fun read(): Boolean? = runCatching {
        if (capable.invoke(manager) == true) enabled.invoke(manager) as? Boolean else null
    }.getOrNull()

    fun change(checked: Boolean?) {
        val current = read() ?: return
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
            val manager = type.getDeclaredMethod("getDefault").apply { isAccessible = true }.invoke(null)
            return FiveGAccess(
                checkNotNull(manager), reader("isFiveGCapable"), reader("isUserFiveGEnabled"), setter
            )
        }
    }
}
