package com.eggfine.hypergo.hook.core

import android.content.SharedPreferences
import com.eggfine.hypergo.data.MapPreferences
import io.github.libxposed.api.XposedModule
import org.junit.Assert.assertEquals
import org.junit.Test

/** A feature is only told of changes to its own settings, but always of a pause and of its end. */
class ObserveStatusBarTest {
    private val store = HookConfigStore(object : XposedModule() {})
    private val told = ArrayList<String>()

    /** As if the app had just stored [values], and nothing else. */
    private fun store(vararg values: Pair<String, Any>) {
        HookConfigStore::class.java.getDeclaredMethod("applyChanges", SharedPreferences::class.java)
            .apply { isAccessible = true }.invoke(store, MapPreferences(values.toMap()))
    }

    private fun observe() = store.observeStatusBar({ listOf(it.clockEnabled, it.clockCustomSizeSp) }) {
        told += "${it.clockEnabled} ${it.clockCustomSizeSp} ${store.moduleEnabled}"
    }

    @Test
    fun `other settings do not matter`() {
        observe()
        store("sb_row_scale" to 1.2f)
        store("sb_row_scale" to 1.3f, "sb_netspeed_en" to true)
        assertEquals(emptyList<String>(), told)
        store("sb_row_scale" to 1.3f, "sb_clock_enabled" to true)
        store("sb_clock_enabled" to true)
        store("sb_clock_enabled" to true, "sb_clock_custom_size" to 15f)
        store()
        assertEquals(listOf("true 0.0 true", "true 15.0 true", "false 0.0 true"), told)
    }

    @Test
    fun `what is set when it starts to listen is not a change`() {
        store("sb_clock_enabled" to true)
        observe()
        store("sb_clock_enabled" to true, "sb_row_scale" to 1.2f)
        assertEquals(emptyList<String>(), told)
        store("sb_row_scale" to 1.2f)
        assertEquals(listOf("false 0.0 true"), told)
    }

    @Test
    fun `a pause and its end reach everyone`() {
        observe()
        // With nothing of its own changed.
        store(PrefKeys.MODULE_ENABLED to false)
        store(PrefKeys.MODULE_ENABLED to true)
        store(PrefKeys.MODULE_ENABLED to true, "sb_clock_enabled" to true)
        store(PrefKeys.MODULE_ENABLED to false, "sb_clock_enabled" to true)
        // Changed during the pause, which shows once it ends.
        store(PrefKeys.MODULE_ENABLED to false, "sb_clock_enabled" to true, "sb_clock_custom_size" to 15f)
        store(PrefKeys.MODULE_ENABLED to true, "sb_clock_enabled" to true, "sb_clock_custom_size" to 15f)
        assertEquals(
            listOf("false 0.0 false", "false 0.0 true", "true 0.0 true", "false 0.0 false", "true 15.0 true"),
            told
        )
    }
}
