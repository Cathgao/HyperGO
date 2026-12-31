package com.eggfine.hypergo.hook.rules.systemui

import android.view.View
import android.view.ViewGroup
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.security.SecureRandom
import java.util.Random

/**
 * Shuffles the digits of the lock screen each time it asks for the PIN. They stay where they are after a wrong attempt.
 *
 * The keys themselves change places instead of their labels: each one keeps its digit, letters and spoken name, so what it
 * shows is always what it types, and a real keyboard still finds the key of its digit. Only `KeyguardPINView` is changed, which
 * is also the one of the outer screen of a Flip. The pads for the PIN and PUK of a SIM are classes of their own and stay as they are.
 */
class LockKeypadStrategy : HookStrategy {
    override val id = "lock_screen_keypad"
    override val targetPackage = "com.android.systemui"

    private val random = SecureRandom()

    override fun isEnabled(config: HookConfigStore) = config.moduleEnabled && config.system.security.lockScreenShufflePin

    override fun install(module: XposedModule, classLoader: ClassLoader, config: HookConfigStore): List<XposedInterface.HookHandle> {
        val pad = ReflectHelper.loadClassOrNull(classLoader, "com.android.keyguard.KeyguardPINView") ?: return emptyList()
        fun arrange(view: Any?) {
            if (view is View) arrange(view, LockKeypad.order(isEnabled(config), random))
        }
        return listOfNotNull(
            // It can be shown without an animation, such as after the PIN of a SIM.
            ReflectHelper.findMethodExactOrR8(pad, "onFinishInflate")?.let { method ->
                ReflectHelper.hookAfter(module, "${id}_inflate", method) { chain, _ -> arrange(chain.thisObject) }
            },
            // It is kept from one time to the next. This comes first, as the animation starts with every key hidden and goes row by row.
            ReflectHelper.findMethodExactOrR8(pad, "startAppearAnimation")?.let { method ->
                ReflectHelper.hookBefore(module, "${id}_appear", method) { chain -> arrange(chain.thisObject) }
            }
        )
    }

    companion object {
        private class Place(val row: ViewGroup, val index: Int, val params: ViewGroup.LayoutParams)

        /** Puts the keys of [pad] in the [order] of their digits. Nothing is touched unless all ten are where they are expected. */
        internal fun arrange(pad: View, order: List<Int>) {
            val keys = ReflectHelper.getFieldValue<Array<View?>>(pad, "buttons")?.filterNotNull() ?: return
            // The rows that the animations go by.
            val grid = ReflectHelper.getFieldValue<Array<Array<View?>>>(pad, "mNumViews") ?: return
            val all = ReflectHelper.getFieldValue<Array<Array<View?>>>(pad, "mViews").orEmpty()
            val now = LockKeypad.read(grid.asList(), keys) ?: return
            val wanted = order.map { keys[it] }
            if (wanted == now) return
            val places = now.map { key ->
                val row = key.parent as? ViewGroup ?: return
                Place(row, row.indexOfChild(key), key.layoutParams ?: return)
            }
            try {
                put(wanted, places)
            } catch (failure: Throwable) {
                // A key that is missing could keep the user out, so all of them go back first.
                put(now, places)
                throw failure
            }
            LockKeypad.replace(grid.asList() + all, now, wanted)
        }

        /** Puts each of [keys] at the one of [places] with the same number, wherever it is now. */
        private fun put(keys: List<View>, places: List<Place>) {
            for (key in keys) (key.parent as? ViewGroup)?.removeView(key)
            // From the start of each row, so that every index exists again when its turn comes.
            for ((key, place) in keys.zip(places).sortedBy { it.second.index }) place.row.addView(key, place.index, place.params)
        }
    }
}

/** Where the digits go, apart from the views. */
internal object LockKeypad {
    /** As they are read, row by row. */
    val USUAL = listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 0)

    fun order(isShuffled: Boolean, random: Random): List<Int> = if (isShuffled) USUAL.shuffled(random) else USUAL

    /** The [keys] in the order they are in, or `null` unless [rows] has each of the ten once. */
    fun <T : Any> read(rows: List<Array<T?>>, keys: List<T>): List<T>? =
        rows.flatMap { row -> row.filter { it in keys } }.filterNotNull()
            .takeIf { it.size == USUAL.size && keys.size == USUAL.size && it.toSet().size == USUAL.size }

    /** Puts each of [new] where the one of [old] at the same place was. A row may be in [rows] twice, as two grids share some. */
    fun <T : Any> replace(rows: List<Array<T?>>, old: List<T>, new: List<T>) {
        val moves = old.zip(new).toMap()
        for (row in rows.distinct()) for (i in row.indices) row[i] = moves[row[i]] ?: row[i]
    }
}
