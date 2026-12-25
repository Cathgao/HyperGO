package com.eggfine.hypergo.data

import android.content.SharedPreferences

/**
 * Stores only what [write] changes. LSPosed passes every stored key on to every hooked app, whether or
 * not its value is a new one.
 */
internal fun SharedPreferences.editChanged(write: (SharedPreferences.Editor) -> Unit) {
    val values = CollectingEditor().also(write).values
    val now = all
    val changed = values.filter { (key, value) -> now[key] != value }
    if (changed.isNotEmpty()) edit().putAll(changed).apply()
}

/** What [write] would store, by key. */
internal fun collectValues(write: (SharedPreferences.Editor) -> Unit): Map<String, Any> =
    CollectingEditor().also(write).values.mapNotNull { (key, value) -> value?.let { key to it } }.toMap()

private fun SharedPreferences.Editor.putAll(values: Map<String, Any?>): SharedPreferences.Editor {
    for ((key, value) in values) {
        when (value) {
            null -> remove(key)
            is Boolean -> putBoolean(key, value)
            is Int -> putInt(key, value)
            is Float -> putFloat(key, value)
            is Long -> putLong(key, value)
            is String -> putString(key, value)
            is Set<*> -> putStringSet(key, value.filterIsInstance<String>().toSet())
        }
    }
    return this
}

/** Keeps what would be stored; `null` stands for a removed key. */
private class CollectingEditor : SharedPreferences.Editor {
    val values = LinkedHashMap<String, Any?>()

    private fun put(key: String, value: Any?) = apply { values[key] = value }

    override fun putString(key: String, value: String?) = put(key, value)
    override fun putStringSet(key: String, values: Set<String>?) = put(key, values)
    override fun putInt(key: String, value: Int) = put(key, value)
    override fun putLong(key: String, value: Long) = put(key, value)
    override fun putFloat(key: String, value: Float) = put(key, value)
    override fun putBoolean(key: String, value: Boolean) = put(key, value)
    override fun remove(key: String) = put(key, null)
    override fun clear(): SharedPreferences.Editor = throw UnsupportedOperationException()
    override fun commit(): Boolean = throw UnsupportedOperationException()
    override fun apply(): Unit = throw UnsupportedOperationException()
}
