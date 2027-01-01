package com.eggfine.hypergo.ui.search

import com.eggfine.hypergo.R
import com.eggfine.hypergo.ui.HomeCategory
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.HyperGoTab
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import com.eggfine.hypergo.ui.screens.MAX_SEARCH_ROWS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** The rows of the search refer to the catalog by their texts, so a row that moves must move in both. */
class FeatureSearchTest {
    private val rows = FeatureSearchIndex.allFeatures

    @Test
    fun `ids are unique, as pinned rows are stored by them`() = assertEquals(emptyList<String>(), rows.groupBy { it.id }.filter { it.value.size > 1 }.keys.toList())

    @Test
    fun `only rows with an id that stays can be pinned`() {
        for (row in rows) assertEquals(row.id, row.takeIf { !it.isGenerated }, FeatureSearchIndex.byId(row.id))
        assertTrue(HyperGoSubPage.entries.flatMap(FeatureSearchIndex::onPage).none { it.isGenerated || it.tab != null })
    }

    @Test
    fun `every switch is known to the catalog`() {
        val switches = rows.filter { it.isSwitch }
        assertTrue(switches.size > 200)
        for (row in switches) assertNotNull(row.id, row.switch)
    }

    @Test
    fun `switches say what they were turned to`() {
        val untouched = ConfigSnapshot()
        val allOn = SettingCatalog.entries.fold(untouched) { config, entry -> entry.switch?.turn?.invoke(config, true) ?: config }
        for (row in rows) {
            val switch = row.switch ?: continue
            for (config in listOf(untouched, allOn)) for (on in listOf(true, false)) {
                assertEquals("${row.id} $on", on, switch.isOn(switch.turn(config, on)))
            }
        }
    }

    @Test
    fun `every setting is found by its full name`() = inEveryLanguage { language, texts, words ->
        SettingCatalog.entries.mapNotNull { entry ->
            val title = entry.titleArgRes?.let { texts.get(entry.titleRes, texts.get(it)) } ?: texts.get(entry.titleRes)
            val place = FeatureSearchIndex.search(title, words).indexOfFirst {
                it.targetPage == entry.page && it.titleRes == entry.titleRes && it.titleArgRes == entry.titleArgRes && it.sectionRes == entry.groupRes
            }
            when {
                place < 0 -> "$language: $title on ${entry.page} is not found"
                place >= MAX_SEARCH_ROWS -> "$language: $title on ${entry.page} is found, but ${place + 1}th, and only $MAX_SEARCH_ROWS are shown"
                else -> null
            }
        }
    }

    /** Two rows that look the same would lead to different places. Pages have a group of their own. */
    @Test
    fun `every row can be told from the others`() = inEveryLanguage { language, texts, _ ->
        rows.groupBy { Triple(it.isPage, it.title(texts), it.place(texts)) }.filterValues { it.size > 1 }.map { (row, same) -> "$language: $row stands for ${same.map { it.id }}" }
    }

    @Test
    fun `written rows come before generated ones, unless a whole title is typed`() = inEveryLanguage { language, texts, words ->
        rows.map { it.title(texts).take(2) }.distinct().mapNotNull { query ->
            val found = FeatureSearchIndex.search(query, words).filter { !it.isPage && (!it.isGenerated || it.title(texts).length > 2) }
            "$language: $query".takeIf { found != found.sortedBy { it.isGenerated } }
        }
    }

    @Test
    fun `a page comes first when its name is typed`() = inEveryLanguage { language, texts, words ->
        val pages = HomeCategory.entries.map { it.page } + HomeCategory.settingPages
        pages.distinct().mapNotNull { page ->
            val found = FeatureSearchIndex.search(texts.get(page.titleRes), words)
            "$language: $page is not first, but ${found.firstOrNull()?.id}".takeUnless { found.first().run { isPage && targetPage == page } }
        } + rows.map { it.title(texts) }.distinct().mapNotNull { query ->
            val found = FeatureSearchIndex.search(query, words)
            "$language: $query has pages between the settings".takeIf { found != found.sortedBy { !it.isPage } }
        }
    }

    @Test
    fun `pages are found by part of a name and by other names`() {
        val words = FeatureSearchIndex.wordsIn(textsIn("values-zh-rCN"))
        for ((query, page) in listOf(
            "电池" to HyperGoSubPage.BATTERY, "时钟" to HyperGoSubPage.CLOCK, "时间" to HyperGoSubPage.CLOCK, "wifi" to HyperGoSubPage.WIFI,
            "超级岛" to HyperGoSubPage.HYPERISLAND, "小白条" to HyperGoSubPage.GESTURE_BAR, "融合" to HyperGoSubPage.FUSED_ICON
        )) assertEquals(query, page, FeatureSearchIndex.search(query, words).first().takeIf { it.isPage }?.targetPage)
    }

    @Test
    fun `the presets come first when they are asked for`() {
        val words = FeatureSearchIndex.wordsIn(textsIn("values-zh-rCN"))
        for (query in listOf("方案", "预设", "一键", "去广告", "推荐方案")) {
            assertTrue(query, FeatureSearchIndex.search(query, words).first().opensPresets)
        }
        assertTrue(FeatureSearchIndex.search("presets", FeatureSearchIndex.wordsIn(textsIn("values"))).first().opensPresets)
    }

    @Test
    fun `no row is described by its own name`() = inEveryLanguage { language, texts, _ ->
        rows.mapNotNull { row ->
            val parts = row.place(texts).split(texts.get(R.string.setting_group_value, "", ""))
            "$language: ${row.title(texts)}, ${row.place(texts)}".takeIf { row.title(texts) in parts || parts.distinct() != parts }
        }
    }

    @Test
    fun `the pages of the app itself are found`() {
        val words = FeatureSearchIndex.wordsIn(textsIn("values-zh-rCN"))
        fun find(query: String) = FeatureSearchIndex.search(query, words)
        for ((query, id) in listOf(
            "备份与恢复" to "app_full_backup", "导入" to "app_import_settings", "主题风格" to "app_interface_style", "深色模式" to "app_color_mode",
            "语言" to "app_language", "运行记录" to "app_run_record", "排错包" to "app_run_export", "反馈问题" to "app_report_problem",
            "公告" to "app_announcements", "暂停" to "app_enable"
        )) assertTrue("$query: ${find(query).map { it.id }}", find(query).take(5).any { it.id == id })
        assertEquals(HyperGoTab.SETTINGS, find("语言").first { it.id == "app_language" }.tab)
    }

    private fun inEveryLanguage(check: (String, SearchTexts, List<SearchWords>) -> List<String>) {
        val folders = File("src/main/res").listFiles { file -> File(file, "strings.xml").exists() }!!.map { it.name }.sorted()
        assertEquals(7, folders.size)
        val problems = folders.flatMap { folder -> textsIn(folder).let { check(folder, it, FeatureSearchIndex.wordsIn(it)) } }
        assertTrue(problems.joinToString("\n", "\n", "\n"), problems.isEmpty())
    }

    /** The texts as the phone shows them, as unit tests have no resources. */
    private fun textsIn(folder: String): SearchTexts {
        val texts = (read("values") + read(folder)).mapKeys { (name, _) -> IDS[name] }
        return SearchTexts { id, args -> texts.getValue(id).let { if (args.isEmpty()) it else it.format(*args) } }
    }

    private fun read(folder: String): Map<String, String> = File("src/main/res", folder).listFiles { file -> file.extension == "xml" }!!.flatMap { file ->
        val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement.childNodes
        (0 until nodes.length).mapNotNull { nodes.item(it) as? Element }.filter { it.tagName == "string" }
            .map { it.getAttribute("name") to it.textContent.replace(ESCAPED, "$1") }
    }.toMap()

    private companion object {
        val IDS: Map<String, Int> = R.string::class.java.fields.associate { it.name to it.getInt(null) }
        val ESCAPED = Regex("""\\(['"@?\\])""")
    }
}
