package com.eggfine.hypergo.hook.core

import kotlin.math.roundToInt

/** The highest refresh rate that single apps may use, stored as `package:rate` with commas in between. */
internal object AppRefreshRates {
    /** The lower ones are for pictures that stand still. Scrolling with them would look broken. */
    private const val LOWEST = 60

    fun parse(text: String): Map<String, Int> = csvList(text).mapNotNull { part ->
        val packageName = part.substringBefore(':').trim()
        val rate = part.substringAfter(':', "").trim().toIntOrNull()
        if (packageName.isEmpty() || rate == null || rate < LOWEST) null else packageName to rate
    }.toMap()

    private fun format(rates: Map<String, Int>): String = rates.entries.joinToString(",") { "${it.key}:${it.value}" }

    /** [text] with [packages] as the only apps that have [rate]. Another rate that one of them had is gone. */
    fun assign(text: String, rate: Int, packages: List<String>): String =
        format(parse(text).filter { it.value != rate && it.key !in packages } + packages.associateWith { rate })

    /** The rates to choose from: those the system itself offers for a screen with [modes], or else all that are fit for use. */
    fun offered(modes: List<Float>, official: IntArray?): List<Int> {
        val real = modes.map { it.roundToInt() }.filter { it >= LOWEST }.distinct().sorted()
        return real.filter { official != null && it in official }.ifEmpty { real }
    }

    /** What the display settings of HyperOS offer on this phone, from `/product/etc/device_features`. */
    fun official(): IntArray? = runCatching {
        Class.forName("miui.util.FeatureParser").getMethod("getIntArray", String::class.java).invoke(null, "fpsList") as? IntArray
    }.getOrNull()
}
