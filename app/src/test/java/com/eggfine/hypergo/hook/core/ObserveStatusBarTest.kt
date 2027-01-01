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
        store(PrefKeys.ROW_SCALE to 1.2f)
        store(PrefKeys.ROW_SCALE to 1.3f, PrefKeys.NET_SPEED_ENABLED to true)
        assertEquals(emptyList<String>(), told)
        store(PrefKeys.ROW_SCALE to 1.3f, PrefKeys.CLOCK_ENABLED to true)
        store(PrefKeys.CLOCK_ENABLED to true)
        store(PrefKeys.CLOCK_ENABLED to true, PrefKeys.CLOCK_CUSTOM_SIZE to 15f)
        store()
        assertEquals(listOf("true 0.0 true", "true 15.0 true", "false 0.0 true"), told)
    }

    @Test
    fun `what is set when it starts to listen is not a change`() {
        store(PrefKeys.CLOCK_ENABLED to true)
        observe()
        store(PrefKeys.CLOCK_ENABLED to true, PrefKeys.ROW_SCALE to 1.2f)
        assertEquals(emptyList<String>(), told)
        store(PrefKeys.ROW_SCALE to 1.2f)
        assertEquals(listOf("false 0.0 true"), told)
    }

    @Test
    fun `a pause and its end reach everyone`() {
        observe()
        // With nothing of its own changed.
        store(PrefKeys.MODULE_ENABLED to false)
        store(PrefKeys.MODULE_ENABLED to true)
        store(PrefKeys.MODULE_ENABLED to true, PrefKeys.CLOCK_ENABLED to true)
        store(PrefKeys.MODULE_ENABLED to false, PrefKeys.CLOCK_ENABLED to true)
        // Changed during the pause, which shows once it ends.
        store(PrefKeys.MODULE_ENABLED to false, PrefKeys.CLOCK_ENABLED to true, PrefKeys.CLOCK_CUSTOM_SIZE to 15f)
        store(PrefKeys.MODULE_ENABLED to true, PrefKeys.CLOCK_ENABLED to true, PrefKeys.CLOCK_CUSTOM_SIZE to 15f)
        assertEquals(
            listOf("false 0.0 false", "false 0.0 true", "true 0.0 true", "false 0.0 false", "true 15.0 true"),
            told
        )
    }
}
