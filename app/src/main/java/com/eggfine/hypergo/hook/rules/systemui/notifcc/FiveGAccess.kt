package com.eggfine.hypergo.hook.rules.systemui.notifcc

import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/** Publish the phone interface only once both reads and the write have been resolved. */
internal class FiveGAccess private constructor(
    private val getDefault: Method,
    private val capable: Method,
    private val enabled: Method,
    private val setEnabled: Method,
    private val enabledForSlot: Method?,
    private val setEnabledForSlot: Method?,
    private val phoneCount: Method?,
    private val dualSupported: Method?,
    private val dataSlotProvider: () -> Int?,
    private val hasIccCardProvider: (Int) -> Boolean?,
    private val onFailure: (Throwable) -> Unit
) {
    @Volatile
    private var cachedManager: Any? = null

    private fun manager(): Any {
        cachedManager?.let { return it }
        return synchronized(this) {
            cachedManager ?: checkNotNull(getDefault.invoke(null)) { "No phone manager" }.also { cachedManager = it }
        }
    }

    private data class DualSimLayout(
        val count: Int,
        val dataSlot: Int,
        val setEnabledForSlot: Method
    )

    /** A failed query is not an instruction to enable the radio. Without the report the toggle would just be missing. */
    fun read(): Boolean? = runCatching { manager() }
        .onFailure { onFailure((it as? InvocationTargetException)?.targetException ?: it) }
        .getOrNull()?.let(::read)

    private fun read(manager: Any): Boolean? = runCatching {
        if (capable.invoke(manager) == true) enabled.invoke(manager) as? Boolean else null
    }.onFailure { onFailure((it as? InvocationTargetException)?.targetException ?: it) }.getOrNull()

    private fun readSlot(manager: Any, slotId: Int): Boolean? = runCatching {
        enabledForSlot?.invoke(manager, slotId) as? Boolean
    }.onFailure { onFailure((it as? InvocationTargetException)?.targetException ?: it) }.getOrNull()

    private fun supportsBoth(manager: Any): Boolean = runCatching { dualSupported?.invoke(manager) == true }.getOrDefault(false)

    private fun resolveDualSimLayout(manager: Any): DualSimLayout? {
        val countMethod = phoneCount ?: return null
        val setter = setEnabledForSlot ?: return null
        if (enabledForSlot == null) return null
        val count = runCatching { countMethod.invoke(manager) as? Int }.getOrNull() ?: return null
        if (count <= 1) return null
        val dataSlot = runCatching { dataSlotProvider() }.getOrNull() ?: return null
        if (dataSlot !in 0 until count) return null
        return DualSimLayout(count, dataSlot, setter)
    }

    fun change(checked: Boolean?, disableNonDataSimFiveG: Boolean = false) {
        val manager = runCatching { manager() }
            .onFailure { onFailure((it as? InvocationTargetException)?.targetException ?: it) }
            .getOrNull() ?: return
        val current = read(manager) ?: return
        val next = checked ?: !current
        val layout = resolveDualSimLayout(manager)
        if (layout == null) {
            if (next != current) setEnabled.invoke(manager, next)
            return
        }
        if (next != current) {
            layout.setEnabledForSlot.invoke(manager, next, layout.dataSlot)
        }
        // The setter does not ask whether the phone can have 5G on both SIMs, and would allow it on the other one anyway.
        if (next && !disableNonDataSimFiveG && !supportsBoth(manager)) return
        val otherTarget = if (disableNonDataSimFiveG) false else next
        for (slot in 0 until layout.count) {
            if (slot == layout.dataSlot) continue
            if (hasIccCardProvider(slot) == false) continue
            val otherCurrent = readSlot(manager, slot) ?: continue
            if (otherCurrent != otherTarget) {
                layout.setEnabledForSlot.invoke(manager, otherTarget, slot)
            }
        }
    }

    companion object {
        fun resolve(
            type: Class<*>,
            dataSlotProvider: (() -> Int?)? = null,
            hasIccCardProvider: ((Int) -> Boolean?)? = null,
            onFailure: (Throwable) -> Unit = {}
        ): FiveGAccess {
            val boolean = Boolean::class.javaPrimitiveType!!
            val int = Int::class.javaPrimitiveType!!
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
            val slotReader = runCatching {
                type.getDeclaredMethod("isUserFiveGEnabled", int).apply {
                    require(returnType == boolean)
                    isAccessible = true
                }
            }.getOrNull()
            val slotSetter = runCatching {
                type.getDeclaredMethod("setUserFiveGEnabled", boolean, int).apply {
                    require(returnType == Void.TYPE || returnType == boolean)
                    isAccessible = true
                }
            }.getOrNull()
            val countReader = runCatching {
                type.getDeclaredMethod("getPhoneCount").apply {
                    require(returnType == int)
                    isAccessible = true
                }
            }.getOrNull()
            val dualReader = runCatching { reader("isDualNrSupported") }.getOrNull()
            val slotResolver = dataSlotProvider ?: resolveDefaultDataSlotProvider(type.classLoader)
            val cardResolver = hasIccCardProvider ?: resolveHasIccCardProvider(type.classLoader)
            return FiveGAccess(
                getDefault,
                reader("isFiveGCapable"),
                reader("isUserFiveGEnabled"),
                setter,
                slotReader,
                slotSetter,
                countReader,
                dualReader,
                slotResolver,
                cardResolver,
                onFailure
            )
        }

        private fun resolveHasIccCardProvider(classLoader: ClassLoader?): (Int) -> Boolean? {
            val tmExCls = runCatching {
                Class.forName("miui.telephony.TelephonyManagerEx", false, classLoader)
            }.getOrNull() ?: return { null }
            val getDefault = runCatching {
                tmExCls.getDeclaredMethod("getDefault").apply {
                    require(Modifier.isStatic(modifiers))
                    isAccessible = true
                }
            }.getOrNull() ?: return { null }
            val hasIcc = runCatching {
                tmExCls.getDeclaredMethod("hasIccCard", Int::class.javaPrimitiveType!!).apply {
                    require(returnType == Boolean::class.javaPrimitiveType)
                    isAccessible = true
                }
            }.getOrNull() ?: return { null }
            return { slot ->
                runCatching {
                    val tmEx = getDefault.invoke(null) ?: return@runCatching null
                    hasIcc.invoke(tmEx, slot) as? Boolean
                }.getOrNull()
            }
        }

        private fun resolveDefaultDataSlotProvider(classLoader: ClassLoader?): () -> Int? {
            val method = runCatching {
                Class.forName("miui.telephony.DefaultSimManager", false, classLoader)
                    .getDeclaredMethod("getDefaultDataSlotId")
                    .apply {
                        require(Modifier.isStatic(modifiers) && returnType == Int::class.javaPrimitiveType)
                        isAccessible = true
                    }
            }.getOrNull() ?: return { null }
            return { method.invoke(null) as? Int }
        }
    }
}
