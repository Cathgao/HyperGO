package com.eggfine.hypergo.hook.rules.security

import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.security.SecureRandom
import java.util.ArrayList
import java.util.Collections

/** `appLockShufflePin`: the digits of the app lock are in another order each time. */
internal fun HookStrategy.installNumericKeypadOrderHooks(
    module: XposedModule,
    classLoader: ClassLoader,
    config: HookConfigStore,
    handles: MutableList<XposedInterface.HookHandle>
) {
    val keypadCls = ReflectHelper.loadClassOrNull(
        classLoader,
        "com.miui.applicationlock.widget.MiuiNumericInputView"
    ) ?: return

    val rng = SecureRandom()
    for (ctor in keypadCls.declaredConstructors) {
        ctor.isAccessible = true
        ReflectHelper.hookAfter(module, "${id}_applock_shuffle_ctor_${ctor.parameterCount}", ctor) { chain, _ ->
            if (!config.moduleEnabled || !config.system.security.appLockShufflePin) return@hookAfter
            val root = chain.thisObject as? LinearLayout ?: return@hookAfter
            if (root.childCount != 4) return@hookAfter

            val row0 = root.getChildAt(0) as? ViewGroup ?: return@hookAfter
            val row1 = root.getChildAt(1) as? ViewGroup ?: return@hookAfter
            val row2 = root.getChildAt(2) as? ViewGroup ?: return@hookAfter
            val row3 = root.getChildAt(3) as? ViewGroup ?: return@hookAfter
            if (row0.childCount != 3 || row1.childCount != 3 || row2.childCount != 3 || row3.childCount != 3) {
                return@hookAfter
            }

            val leftSpacer = row3.getChildAt(0)
            val rightSpacer = row3.getChildAt(2)
            val digits = ArrayList<View>(10).apply {
                for (i in 0..2) add(row0.getChildAt(i))
                for (i in 0..2) add(row1.getChildAt(i))
                for (i in 0..2) add(row2.getChildAt(i))
                add(row3.getChildAt(1))
            }
            Collections.shuffle(digits, rng)

            row0.removeAllViews()
            row1.removeAllViews()
            row2.removeAllViews()
            row3.removeAllViews()

            for (i in 0..2) row0.addView(digits[i])
            for (i in 3..5) row1.addView(digits[i])
            for (i in 6..8) row2.addView(digits[i])
            row3.addView(leftSpacer)
            row3.addView(digits[9])
            row3.addView(rightSpacer)
        }?.let(handles::add)
    }
}
