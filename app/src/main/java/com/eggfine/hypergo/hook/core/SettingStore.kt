package com.eggfine.hypergo.hook.core

import android.content.SharedPreferences

/**
 * Where the settings are stored. Each config goes through its settings once, in `stored()`, which names the key of
 * a setting, its property and what it may be: [SettingReader] and [SettingWriter] then make that one line both
 * read and write it.
 */
internal interface SettingStore {
    fun switch(key: String, value: Boolean): Boolean

    fun number(key: String, value: Int, clean: (Int) -> Int = { it }): Int

    fun number(key: String, value: Int, range: IntRange): Int = number(key, value) { it.coerceIn(range) }

    fun number(key: String, value: Float, range: ClosedFloatingPointRange<Float>): Float

    /** Zero leaves it to the system, so it is not moved into [range]. */
    fun numberOrZero(key: String, value: Int, range: IntRange): Int = number(key, value) { if (it <= 0) 0 else it.coerceIn(range) }

    /** For a value that is stored as text. */
    fun <T> text(key: String, value: T, encode: (T) -> String, decode: (String) -> T): T

    fun text(key: String, value: String, clean: (String) -> String = { it }): String = text(key, value, { it }, clean)

    fun names(key: String, value: Set<String>): Set<String> = text(key, value, { it.joinToString(",") }, { csvList(it).toSet() })
}

/** Gives back what is stored, made to fit, or else the value it is given: on a config of defaults, the default. */
internal class SettingReader(private val sp: SharedPreferences) : SettingStore {
    override fun switch(key: String, value: Boolean) = sp.getBoolean(key, value)

    override fun number(key: String, value: Int, clean: (Int) -> Int) = clean(sp.getInt(key, value))

    override fun number(key: String, value: Float, range: ClosedFloatingPointRange<Float>) =
        sp.getFloat(key, value).let { if (it.isFinite()) it.coerceIn(range.start, range.endInclusive) else value }

    override fun <T> text(key: String, value: T, encode: (T) -> String, decode: (String) -> T): T =
        sp.getString(key, null)?.let(decode) ?: value
}

/** Stores the values as they are. */
internal class SettingWriter(private val editor: SharedPreferences.Editor) : SettingStore {
    override fun switch(key: String, value: Boolean) = value.also { editor.putBoolean(key, it) }

    override fun number(key: String, value: Int, clean: (Int) -> Int) = value.also { editor.putInt(key, it) }

    override fun number(key: String, value: Float, range: ClosedFloatingPointRange<Float>) = value.also { editor.putFloat(key, it) }

    override fun <T> text(key: String, value: T, encode: (T) -> String, decode: (String) -> T) = value.also { editor.putString(key, encode(it)) }
}
