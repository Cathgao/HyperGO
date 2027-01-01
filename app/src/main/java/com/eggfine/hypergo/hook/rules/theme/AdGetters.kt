package com.eggfine.hypergo.hook.rules.theme

import com.eggfine.hypergo.hook.core.ReflectHelper
import java.lang.reflect.Method

/** How the theme store gets at the ads of a card, see `AdInfoResponse`. */
internal object AdGetters {
    private val BOOLEAN = Boolean::class.javaPrimitiveType!!

    /** Everything asks with whether to leave out dismissed ads; the one without a parameter only calls this. */
    fun one(response: Class<*>): Method? = ReflectHelper.findMethodExactOrR8(response, "getAdInfo", BOOLEAN)

    fun all(response: Class<*>): Method? = ReflectHelper.findMethodExactOrR8(response, "getAdInfos", BOOLEAN)
        ?.takeIf { it.returnType == List::class.java }
}

/**
 * Whether to keep the ads from the store. The holder of a video ad fails if its ad is gone, so once the store may have
 * lists with ads in them, they stay until it starts anew.
 */
internal class AdGate {
    @Volatile
    private var hasLetThrough = false

    fun isShut(isWanted: Boolean): Boolean {
        if (!isWanted) hasLetThrough = true
        return isWanted && !hasLetThrough
    }
}
