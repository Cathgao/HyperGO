package com.eggfine.hypergo.hook.rules.theme

import com.eggfine.hypergo.ui.tribute.AgeIcons
import com.eggfine.hypergo.ui.tribute.Art
import com.eggfine.hypergo.ui.tribute.IconAge
import com.eggfine.hypergo.ui.tribute.IconPack
import com.eggfine.hypergo.ui.tribute.SystemApp
import com.eggfine.hypergo.ui.tribute.SystemIcons
import com.eggfine.hypergo.ui.tribute.loadIconNames
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory

class IconShelfTest {
    @get:Rule val temporary = TemporaryFolder()
    private val folder get() = temporary.root
    private val shelf by lazy { IconShelf(folder) }
    private val icons get() = File(folder, "icons")

    private fun zip(vararg entries: Pair<String, String>) = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip -> for ((name, text) in entries) { zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray()); zip.closeEntry() } }
    }.toByteArray()

    private fun pack(age: IconAge) = ByteArrayOutputStream().also { out ->
        IconPack.write(out, age, AgeIcons.leaf(age.number), { it.key.toByteArray() }) { _: Art -> byteArrayOf(1) }
    }.toByteArray()

    private fun files() = folder.list().orEmpty().sorted()

    @Test fun iconsComeAndGo() {
        assertEquals("", shelf.current())
        assertTrue(shelf.put(pack(IconAge.FIVE).inputStream()))
        assertEquals(IconPack.mark(IconAge.FIVE), shelf.current())
        assertTrue(shelf.put(pack(IconAge.TWELVE).inputStream()))
        assertEquals("12.4", shelf.current())
        assertEquals(listOf("icons"), files())
        assertTrue(shelf.clear())
        assertEquals("", shelf.current())
        assertEquals(emptyList<String>(), files())
        assertFalse(shelf.clear())
    }

    @Test fun iconsOfTheUsersThemeComeBack() {
        val theirs = zip("res/drawable-xxhdpi/com.android.mms.png" to "theirs")
        icons.writeBytes(theirs)
        assertEquals("", shelf.current())
        assertTrue(shelf.put(pack(IconAge.TWO).inputStream()))
        assertTrue(shelf.put(pack(IconAge.THREE).inputStream()))
        assertTrue(shelf.clear())
        assertArrayEquals(theirs, icons.readBytes())
        assertEquals(listOf("icons"), files())
    }

    @Test fun aThemeThatWasAppliedLaterStays() {
        icons.writeBytes(zip("a.png" to "first theme"))
        assertTrue(shelf.put(pack(IconAge.SIX).inputStream()))
        val later = zip("b.png" to "second theme")
        icons.writeBytes(later)
        assertEquals("", shelf.current())
        assertFalse(shelf.clear())
        assertArrayEquals(later, icons.readBytes())
        assertEquals(listOf("icons"), files())
    }

    @Test fun anOldThemeDoesNotComeBackOverTheDefaultOne() {
        icons.writeBytes(zip("a.png" to "first theme"))
        assertTrue(shelf.put(pack(IconAge.SIX).inputStream()))
        // Theme Store went back to the default theme.
        assertTrue(icons.delete())
        assertTrue(shelf.put(pack(IconAge.SEVEN).inputStream()))
        assertTrue(shelf.clear())
        assertEquals(emptyList<String>(), files())
    }

    @Test fun onlyIconPackagesAreTaken() {
        val good = pack(IconAge.FOUR)
        assertTrue(shelf.put(good.inputStream()))
        val bad = listOf(
            ByteArray(0), "no zip".toByteArray(), good.copyOf(good.size / 2), zip("res/drawable-xxhdpi/com.android.mms.png" to "x"),
            zip(IconShelf.MARK to "five"), zip(IconShelf.MARK to "5", "../../evil.png" to "x"), zip(IconShelf.MARK to "5", "theme_values.xml" to "x"), zip(IconShelf.MARK to "5", "nightmode/theme_values_dark.xml" to "x"),
            zip(IconShelf.MARK to "5", "/etc/a.png" to "x"), zip(IconShelf.MARK to "5", "a.sh" to "x"),
            zip(IconShelf.MARK to "5", "fancy_icons/../evil.xml" to "x")
        )
        for (pack in bad) assertFalse(shelf.put(pack.inputStream()))
        assertArrayEquals(good, icons.readBytes())
        assertEquals(listOf("icons"), files())
    }

    @Test fun everyGenerationHasEveryIcon() {
        for (age in IconAge.entries) {
            val file = temporary.newFile("pack${age.number}").apply { writeBytes(pack(age)) }
            assertTrue(IconShelf.isPack(file))
            ZipFile(file).use { zip ->
                val names = zip.entries().asSequence().map { it.name }.toList()
                for (app in SystemApp.entries) for (icon in app.icons) assertTrue("$age $icon", "res/drawable-xxhdpi/$icon.png" in names)
                assertEquals(age == IconAge.FIVE, "fancy_icons/com.android.deskclock/manifest.xml" in names)
                if (age.number in AgeIcons.leaves) for (icon in SystemApp.CALENDAR.icons) {
                    assertEquals(if (age.number in 4..6) 34 else 33, names.count { it.startsWith("fancy_icons/$icon/") })
                    for (day in 1..31) assertTrue("fancy_icons/$icon/num_$day.png" in names)
                }
            }
        }
        val all = SystemApp.entries.flatMap { it.icons.toList() }
        assertEquals(all.size, all.toSet().size)
    }

    /** Only what Flyme never had is drawn, and nobody has to look at an empty place. */
    @Test fun nearlyAllIconsAreOriginals() {
        loadIconNames()
        assertFalse("icons for other apps are read when they are needed", AgeIcons.has("com.example.other"))
        fun drawn(age: IconAge) = SystemApp.entries.filter { it != SystemApp.CALENDAR && AgeIcons.find(age.number, it.key) == null }.toSet()
        val never = setOf(SystemApp.COMPASS, SystemApp.SCANNER, SystemApp.REMOTE, SystemApp.SCREEN, SystemApp.SMART, SystemApp.CLOUD, SystemApp.RADIO, SystemApp.CARE, SystemApp.SIM)
        for (age in IconAge.entries) when {
            age == IconAge.TWELVE -> Unit
            age.number >= 3 -> assertEquals("$age", never, drawn(age))
            else -> assertEquals("$age", never + setOf(SystemApp.WEATHER, SystemApp.SAFE, SystemApp.GAME, SystemApp.NEWS, SystemApp.UPDATE, SystemApp.ASSISTANT, SystemApp.WALLET, SystemApp.FIND, SystemApp.MOVE, SystemApp.SHOP, SystemApp.CLUB), drawn(age))
        }
        for (age in AgeIcons.leaves) {
            assertTrue(AgeIcons.has("$age/page"))
            if (age > 2) for (digit in 0..9) assertTrue(AgeIcons.has("$age/day_$digit"))
        }
        // The own icon comes first, then the generation next to it, and never one of the other manner.
        assertEquals(listOf(1, 2), AgeIcons.near(1))
        assertEquals(listOf(6, 5, 7, 4, 8, 3), AgeIcons.near(6))
        assertEquals("6/phone", AgeIcons.find(6, "phone"))
        assertEquals("4/contacts", AgeIcons.find(6, "contacts"))
    }

    /**
     * The home screen lights the edge of an icon along the outline of HyperOS, so every package has to ask for that one.
     * HyperOS takes an outline for a whole one only if it reaches the upper edge in the middle.
     */
    @Test fun everyPackageBringsTheOutlineOfTheHomeScreen() {
        for (age in IconAge.entries) {
            assertTrue(shelf.put(pack(age).inputStream()))
            val text = ZipFile(icons).use { zip -> zip.getInputStream(zip.getEntry("transform_config.xml")).use { String(it.readBytes()) } }
            val config = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(text.byteInputStream()).documentElement.getElementsByTagName("Config")
            val values = (0 until config.length).associate { config.item(it).attributes.run { getNamedItem("name").nodeValue to getNamedItem("value").nodeValue } }
            assertEquals(mapOf("SupportLayerIcon" to "false", "UseDynamicIcon" to "false", "ConfigIconMask" to SystemIcons.OUTLINE), values)
        }
        assertTrue(SystemIcons.OUTLINE.matches(Regex("""M( -?[0-9.]+| [CLHVZ])+""")))
        val numbers = Regex("""[0-9.]+""").findAll(SystemIcons.OUTLINE).map { it.value.toFloat() }.toList()
        assertEquals(0f, numbers.min(), 0f)
        assertEquals(100f, numbers.max(), 0f)
    }

    @Test fun squareIconsReachTheOutline() {
        assertTrue(SystemApp.entries.all { SystemIcons.fills(IconAge.TWELVE, it) })
        assertTrue(SystemIcons.fills(IconAge.EIGHT, SystemApp.CALENDAR) && SystemIcons.fills(IconAge.EIGHT, SystemApp.SCANNER))
        assertFalse(SystemIcons.fills(IconAge.TWO, SystemApp.CALENDAR) || SystemIcons.fills(IconAge.TWO, SystemApp.SCANNER) || SystemIcons.fills(IconAge.EIGHT, SystemApp.COMPASS))
    }

    @Test fun theCalendarFollowsTheDay() {
        for (age in AgeIcons.leaves) {
            val leaf = AgeIcons.leaf(age)!!
            val text = IconPack.calendar(leaf)
            val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(text.byteInputStream()).documentElement
            assertEquals("Icon", root.tagName)
            assertEquals("DateTime.Day", root.getAttribute("useVariableUpdater"))
            val pictures = root.getElementsByTagName("Image")
            assertEquals("#date", pictures.item(1).attributes.getNamedItem("srcid").nodeValue)
            val words = root.getElementsByTagName("Text")
            assertEquals(1, words.length)
            assertTrue(words.item(0).attributes.getNamedItem("color").nodeValue.matches(Regex("#FF[0-9A-F]{6}")))
        }
    }

    @Test fun theClockOfFlyme5Goes() {
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(IconPack.clock().byteInputStream()).documentElement
        assertEquals("DateTime.Second", root.getAttribute("useVariableUpdater"))
        val pictures = root.getElementsByTagName("Image")
        assertEquals(listOf("bg.png", "hour.png", "minute.png", "second.png"), (0 until pictures.length).map { pictures.item(it).attributes.getNamedItem("src").nodeValue })
    }
}
