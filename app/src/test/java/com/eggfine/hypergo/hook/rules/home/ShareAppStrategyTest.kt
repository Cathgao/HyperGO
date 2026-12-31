package com.eggfine.hypergo.hook.rules.home

import android.content.pm.ApplicationInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareAppStrategyTest {
    /** The menu as the launcher sorts it, with the new row as `null`. */
    private fun menuOf(rows: List<MenuRow>): List<Int?> {
        val place = placeInMenu(rows)
        val all = rows.mapIndexed { index, row -> index to row }.toMutableList<Pair<Int?, MenuRow>>()
        all.add(place.after + 1, null to place.row)
        return all.sortedWith(compareBy({ !it.second.isManifest }, { it.second.rank })).map { it.first }
    }

    @Test
    fun `the row stands alone in an app without shortcuts`() {
        assertEquals(MenuPlace(-1, MenuRow(false, 0)), placeInMenu(emptyList()))
    }

    @Test
    fun `it comes last behind up to three shortcuts`() {
        assertEquals(listOf(0, null), menuOf(listOf(MenuRow(false, 0))))
        assertEquals(listOf(1, 0, null), menuOf(listOf(MenuRow(false, 0), MenuRow(true, 5))))
        assertEquals(listOf(2, 1, 0, null), menuOf(listOf(MenuRow(false, 2), MenuRow(false, 1), MenuRow(true, 0))))
        assertEquals(listOf(0, 1, 2, null), menuOf(listOf(MenuRow(true, 0), MenuRow(true, 1), MenuRow(true, 2))))
    }

    @Test
    fun `it is the fourth where an app has more`() {
        assertEquals(listOf(0, 1, 2, null, 3), menuOf(List(4) { MenuRow(false, it) }))
        assertEquals(listOf(4, 3, 0, null, 1, 2), menuOf(listOf(MenuRow(false, 0), MenuRow(false, 1), MenuRow(false, 2), MenuRow(true, 1), MenuRow(true, 0))))
    }

    @Test
    fun `shortcuts of the same rank keep it in the fourth place`() {
        assertEquals(listOf(0, 1, 2, null, 3, 4), menuOf(List(5) { MenuRow(false, 0) }))
    }

    @Test
    fun `only the menu gets the row`() {
        val all = 1 or 2 or 8
        assertTrue(isMenuQuery("com.example", null, all))
        assertTrue(isMenuQuery("com.example", emptyList<String>(), 1))
        assertFalse("pinned shortcuts are checked against the home screen", isMenuQuery("com.example", null, 2))
        assertFalse(isMenuQuery(null, null, all))
        assertFalse("a shortcut that is looked up by its id", isMenuQuery("com.example", listOf("a"), all))
        assertFalse("only ids and the like", isMenuQuery("com.example", null, all or 4))
    }

    private fun app(flags: Int, source: String?, vararg splits: String) = ApplicationInfo().apply {
        this.flags = flags
        sourceDir = source
        splitSourceDirs = splits.takeIf { it.isNotEmpty() }?.let { arrayOf(*it) }
    }

    @Test
    fun `every file of an installed app is shared`() {
        assertEquals(listOf("/data/app/a/base.apk"), filesToShare(app(0, "/data/app/a/base.apk")))
        assertEquals(
            listOf("/data/app/a/base.apk", "/data/app/a/split_config.zh.apk"),
            filesToShare(app(0, "/data/app/a/base.apk", "/data/app/a/split_config.zh.apk"))
        )
    }

    @Test
    fun `apps of the system only once they were updated`() {
        val system = ApplicationInfo.FLAG_SYSTEM
        assertEquals(emptyList<String>(), filesToShare(app(system, "/product/app/a/a.apk")))
        assertEquals(1, filesToShare(app(system or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP, "/data/app/a/base.apk")).size)
        assertEquals("archived", emptyList<String>(), filesToShare(app(0, null)))
    }
}
