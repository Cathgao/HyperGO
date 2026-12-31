package com.eggfine.hypergo.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

class AnnouncementsTest {
    private val today = LocalDate.of(2027, 1, 10)

    private fun entry(id: String, date: String, more: String = "", text: String = """{"zh": "正文", "en": "Text"}""") =
        """{"id": "$id", "date": "$date", "title": {"zh": "标题", "en": "Title"}, "text": $text $more}"""

    private fun parse(vararg entries: String, versionCode: Int = 16) =
        Announcements.parse("""{"announcements": [${entries.joinToString()}]}""", versionCode, today)

    @Test
    fun `the newest comes first and tomorrow's is not shown yet`() {
        val all = parse(entry("old", "2027-01-01"), entry("new", "2027-01-10"), entry("tomorrow", "2027-01-11"))
        assertEquals(listOf("new", "old"), all.map { it.id })
    }

    @Test
    fun `a text appears in the language of the app, or in English`() {
        val one = parse(entry("a", "2027-01-01")).single()
        assertEquals("标题", one.title("zh"))
        assertEquals("Title", one.title("ja"))
        assertEquals("正文", parse(entry("a", "2027-01-01", text = """{"zh": "正文"}""")).single().text("fr"))
    }

    @Test
    fun `only the versions it is about show it`() {
        val limited = entry("a", "2027-01-01", """, "minVersionCode": 14, "maxVersionCode": 15""")
        assertEquals(listOf(0, 1, 1, 0), (13..16).map { parse(limited, versionCode = it).size })
    }

    @Test
    fun `one with a mistake does not hide the others`() {
        val broken = listOf(
            entry("no-date", "soon"), entry("no-text", "2027-01-01", text = "{}"), entry("", "2027-01-01"),
            entry("app-link", "2027-01-01", """, "link": "intent://open#Intent;end""""),
            entry("no-number", "2027-01-01", """, "maxVersionCode": "v15""""), """{"id": "half"}""", "7"
        )
        assertEquals(listOf("good"), parse(*broken.toTypedArray(), entry("good", "2027-01-01", """, "unknown": 1""")).map { it.id })
        for (text in listOf("", "<html>", "[]", "{}", """{"announcements": 3}""")) {
            assertEquals(emptyList<Announcement>(), Announcements.parse(text, 16, today))
        }
    }

    @Test
    fun `the home page shows what is important, then what is new, and nothing old or seen`() {
        val all = parse(
            entry("ended", "2026-12-01"), entry("short", "2027-01-08", """, "until": "2027-01-09""""),
            entry("important", "2027-01-02", """, "important": true"""), entry("new", "2027-01-09")
        )
        assertEquals("important", Announcements.forHome(all, emptySet(), today)?.id)
        assertEquals("new", Announcements.forHome(all, setOf("important"), today)?.id)
        assertNull(Announcements.forHome(all, setOf("important", "new"), today))
    }

    /** What is merged is on every phone within hours, so a mistake has to be found here. */
    @Test
    fun `the published file has no mistakes`() {
        val entries = Announcements.readAll(File("../announcements.json").readText().also { assertTrue("announcements" in it) })
            .mapIndexed { index, entry -> entry.getOrElse { throw AssertionError("announcement ${index + 1}: ${it.message}", it) } }
        assertEquals("an ID is used twice", entries.size, entries.map { it.id }.toSet().size)
        for (entry in entries) {
            assertTrue("${entry.id} ends before it starts", entry.until >= entry.date)
            assertTrue("${entry.id} is for no version", !entry.versions.isEmpty())
            for (language in listOf("zh", "en")) assertTrue("${entry.id} has no text in $language", entry.isIn(language))
        }
    }
}
