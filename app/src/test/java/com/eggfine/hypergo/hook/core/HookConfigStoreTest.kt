package com.eggfine.hypergo.hook.core

import com.eggfine.hypergo.data.MapPreferences
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A feature that is stopped has to put everything back, as it does while HyperGO is paused, and the others go on. */
class HookConfigStoreTest {
    private fun store(vararg values: Pair<String, Any>): HookConfigStore {
        val framework = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(XposedInterface::class.java)) { _, method, _ ->
            if (method.name == "getRemotePreferences") MapPreferences(values.toMap()) else null
        } as XposedInterface
        val module = object : XposedModule() {}
        module.attachFramework(framework) {}
        return HookConfigStore(module).apply { init() }
    }

    private val shared = store(PrefKeys.FUSED_ICON_ENABLED to true, PrefKeys.CLOCK_ENABLED to true)
    private val fused = shared.forFeature()
    private val clock = shared.forFeature()

    @Test
    fun `features see the settings`() {
        assertTrue(shared.statusBar.fusedIconEnabled)
        assertEquals(shared.statusBar, fused.statusBar)
        assertEquals(shared.system, fused.system)
        assertTrue(fused.moduleEnabled)
    }

    @Test
    fun `the stopped one is told like in a pause, the others that it is off`() {
        val told = ArrayList<String>()
        fused.addOnChangeListener { told += "fused ${it.fusedIconEnabled} ${fused.moduleEnabled} ${it == StatusBarConfig()}" }
        clock.addOnChangeListener { told += "clock ${it.fusedIconEnabled} ${clock.moduleEnabled} ${it.clockEnabled}" }
        fused.observe({ it.gestureNav }) { told += "observed ${fused.moduleEnabled}" }
        clock.observe({ it.gestureNav }) { told += "not to be seen" }
        repeat(2) { fused.stop { it.copy(fusedIconEnabled = false) } }
        assertEquals(listOf("fused false false true", "observed false", "clock false true true"), told)
        assertFalse(fused.moduleEnabled)
        assertEquals(StatusBarConfig(), fused.statusBar)
        assertTrue(clock.moduleEnabled)
        assertTrue(clock.statusBar.clockEnabled)
        assertFalse(clock.statusBar.fusedIconEnabled)
    }

    @Test
    fun `one that fails while it stops does not keep the others from it`() {
        val told = ArrayList<String>()
        fused.addOnChangeListener { told += "first" }
        fused.stop { it }
        assertEquals(listOf("first"), told)
        assertTrue(clock.statusBar.fusedIconEnabled)
    }
}
