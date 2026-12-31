package com.eggfine.hypergo.hook.core

/** The names that app icons have on the home screen instead of their own, stored as a line of `package<tab>name` for each app. */
internal object AppIconNames {
    /** Far more than fits below an icon. The names travel with every answer that the launcher gets. */
    const val MAX_LENGTH = 40

    private val BREAKS = Regex("""[\p{Cc}\p{Zl}\p{Zp}]""")

    fun parse(text: String): Map<String, String> = text.lines().mapNotNull { line ->
        val packageName = line.substringBefore('\t').trim()
        val name = clean(line.substringAfter('\t', ""))
        if (packageName.isEmpty() || name.isEmpty()) null else packageName to name
    }.toMap()

    /** [text] with [name] for [packageName], or without this app when nothing is left of the name. */
    fun assign(text: String, packageName: String, name: String): String {
        val names = parse(text).toMutableMap()
        val cleaned = clean(name)
        if (cleaned.isEmpty()) names.remove(packageName) else names[packageName] = cleaned
        return names.entries.joinToString("\n") { "${it.key}\t${it.value}" }
    }

    /** As much of [name] as is allowed, without half of a character at the end. */
    fun shorten(name: String): String {
        val short = name.take(MAX_LENGTH)
        return if (short.length < name.length && short.last().isHighSurrogate()) short.dropLast(1) else short
    }

    private fun clean(name: String) = shorten(name.replace(BREAKS, " ").trim()).trimEnd()
}
