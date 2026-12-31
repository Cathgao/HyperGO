package com.eggfine.hypergo.data

import org.json.JSONObject
import java.time.LocalDate

/** Something everyone who uses HyperGO should know, from `announcements.json`; see `docs/announcements.md`. */
data class Announcement(
    val id: String,
    /** Nobody sees it before this day. */
    val date: LocalDate,
    /** The last day on which the home page shows it. The page with all of them keeps it. */
    val until: LocalDate,
    val isImportant: Boolean,
    private val titles: Map<String, String>,
    private val texts: Map<String, String>,
    val link: String?,
    /** The version codes it is about. */
    val versions: IntRange
) {
    fun title(language: String): String = titles.inLanguage(language)

    fun text(language: String): String = texts.inLanguage(language)

    internal fun isIn(language: String): Boolean = language in titles && language in texts

    /** English for those whose language is missing, like everywhere in the app. */
    private fun Map<String, String>.inLanguage(language: String): String =
        this[language] ?: this["en"] ?: this["zh"] ?: values.firstOrNull().orEmpty()
}

object Announcements {
    /** On the home page an announcement without an end stays for this long. */
    private const val DEFAULT_DAYS = 30L

    /** The announcements in [json] for [versionCode], the newest first. One that cannot be read does not hide the others. */
    fun parse(json: String, versionCode: Int, today: LocalDate): List<Announcement> =
        readAll(json).mapNotNull { it.getOrNull() }
            .filter { versionCode in it.versions && it.date <= today }
            .distinctBy { it.id }
            .sortedByDescending { it.date }

    internal fun readAll(json: String): List<Result<Announcement>> {
        val list = runCatching { JSONObject(json).getJSONArray("announcements") }.getOrNull() ?: return emptyList()
        return (0 until list.length()).map { index -> runCatching { read(list.getJSONObject(index)) } }
    }

    private fun read(json: JSONObject): Announcement {
        val date = LocalDate.parse(json.getString("date"))
        return Announcement(
            // One line each in the settings, see HyperGoPreferences.seenAnnouncements.
            id = json.getString("id").also { require(it.isNotBlank() && '\n' !in it) },
            date = date,
            until = if (json.has("until")) LocalDate.parse(json.getString("until")) else date.plusDays(DEFAULT_DAYS),
            isImportant = json.optBoolean("important"),
            titles = json.getJSONObject("title").languages(),
            texts = json.getJSONObject("text").languages(),
            // Whatever else is written there must not open another app.
            link = if (json.has("link")) json.getString("link").also { require(it.startsWith("https://")) } else null,
            versions = json.limit("minVersionCode", 0)..json.limit("maxVersionCode", Int.MAX_VALUE)
        )
    }

    /** Without a limit [default]; one that is no number is a mistake, not the end of the limit. */
    private fun JSONObject.limit(name: String, default: Int): Int = if (has(name)) getInt(name) else default

    private fun JSONObject.languages(): Map<String, String> =
        keys().asSequence().associateWith { getString(it).trim() }.also { texts -> require(texts.isNotEmpty() && texts.values.none { it.isEmpty() }) }

    /** The one to show on the home page: important ones first, then the newest. */
    fun forHome(all: List<Announcement>, read: Set<String>, today: LocalDate): Announcement? =
        all.filter { it.id !in read && today <= it.until }.maxWithOrNull(compareBy({ it.isImportant }, { it.date }))
}
