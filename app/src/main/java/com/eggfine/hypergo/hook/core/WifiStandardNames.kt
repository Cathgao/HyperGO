package com.eggfine.hypergo.hook.core

/** The names that the user gave to the generations of Wi-Fi, written like `6:6E,7:7`. */
internal object WifiStandardNames {

    /** By generation. The last one counts if there are several, and an empty one hides the number. */
    fun parse(table: String): Map<String, String> {
        val names = HashMap<String, String>()
        for (entry in table.split(",")) {
            val parts = entry.split(":")
            if (parts.size == 2) names[parts[0].trim()] = parts[1].trim()
        }
        return names
    }
}
