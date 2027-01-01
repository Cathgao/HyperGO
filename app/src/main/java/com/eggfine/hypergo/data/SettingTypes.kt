package com.eggfine.hypergo.data

import android.content.SharedPreferences
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig

/**
 * Which type each stored setting has. No list is kept for that: the code that reads the settings is run, and
 * what it asks for is taken down. A stored value of another type would end the app each time it is read.
 */
internal object SettingTypes {
    /** The types by key. One that is read in two ways, for the sake of an older version, has both. */
    fun of(values: Map<String, Any?> = emptyMap()): Map<String, Set<Class<*>>> {
        val asked = LinkedHashMap<String, MutableSet<Class<*>>>()
        // Some keys are only read when another one is there or is not.
        for (sample in listOf(Asked(values, asked), Asked(emptyMap(), asked), Asked(emptyMap(), asked, hasAll = true))) {
            StatusBarConfig.fromPreferences(sample)
            SystemModulesConfig.fromPreferences(sample)
            HyperGoPreferences.readOwn(sample)
        }
        return asked
    }

    /** What of [values] can be stored. Nobody reads a key that is not known, so it does no harm. */
    fun fitting(values: Map<String, Any>): Map<String, Any> {
        val types = of(values)
        return values.filter { (key, value) -> types[key]?.contains(value.javaClass) != false }
    }

    private class Asked(
        private val values: Map<String, Any?>,
        private val asked: MutableMap<String, MutableSet<Class<*>>>,
        private val hasAll: Boolean = false
    ) : SharedPreferences by MapPreferences(values) {
        private inline fun <reified T : Any> ask(key: String, default: T?): T? {
            asked.getOrPut(key) { LinkedHashSet() } += T::class.javaObjectType
            return values[key] as? T ?: default
        }

        override fun contains(key: String) = hasAll || key in values
        override fun getString(key: String, defValue: String?) = ask(key, defValue)
        override fun getInt(key: String, defValue: Int) = ask(key, defValue)!!
        override fun getLong(key: String, defValue: Long) = ask(key, defValue)!!
        override fun getFloat(key: String, defValue: Float) = ask(key, defValue)!!
        override fun getBoolean(key: String, defValue: Boolean) = ask(key, defValue)!!
    }
}
