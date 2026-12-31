package com.eggfine.hypergo.hook.core

/** What the weather tokens show. Temperatures are in the unit that is chosen in the weather app. */
data class WeatherValues(
    /** As the weather app calls it, in its own language. */
    val condition: String?,
    val temperature: Int,
    val high: Int?,
    val low: Int?
) {
    companion object {
        private val NUMBER = Regex("[-−]?\\d+")
        private val POSSIBLE = -150..200

        /** From the columns of the weather app, or null while it knows no temperature: the rest means nothing then. */
        fun of(column: (String) -> String?): WeatherValues? {
            // The current one comes with its unit, like "25℃".
            fun degrees(name: String) = column(name)?.let(NUMBER::find)?.value?.replace('−', '-')?.toIntOrNull()?.takeIf { it in POSSIBLE }
            val temperature = degrees("temperature") ?: return null
            val high = degrees("tmphighs")
            val low = degrees("tmplows")
            val isRange = high != null && low != null && low <= high
            return WeatherValues(
                condition = column("description")?.trim()?.takeIf { it.isNotEmpty() },
                temperature = temperature,
                high = high.takeIf { isRange },
                low = low.takeIf { isRange }
            )
        }
    }
}
