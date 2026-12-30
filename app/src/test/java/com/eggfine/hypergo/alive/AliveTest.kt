package com.eggfine.hypergo.alive

import com.eggfine.hypergo.alive.gl.Shapes
import com.eggfine.hypergo.alive.scene.Rough
import com.eggfine.hypergo.hook.rules.framework.AliveAodStrategy
import com.eggfine.hypergo.hook.rules.theme.AliveHomeColorsStrategy
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

class AliveTest {
    // Motion

    @Test fun curvesStartAndEndExactly() {
        for (ease in listOf(Ease.Linear, Ease.Standard, Ease.cubic(.33f, 0f, .67f, 1f), Ease.cubic(.2f, 1.2f, .3f, 1f))) {
            assertEquals(0f, ease.at(0f), 1e-4f)
            assertEquals(1f, ease.at(1f), 1e-4f)
        }
        assertEquals(.5f, Ease.cubic(.33f, 0f, .67f, 1f).at(.5f), 1e-3f)
    }

    @Test fun aTransitionCanTurnAroundOnTheWay() {
        val motion = Motion(floatArrayOf(0f, 10f))
        motion.animate(floatArrayOf(100f, 20f), listOf(Track(0..0, 1000, Ease.Linear), Track(1..1, 500, Ease.Linear, delay = 200)))
        assertTrue(motion.advance(.5f))
        assertEquals(50f, motion.now[0], .01f)
        assertEquals(16f, motion.now[1], .01f)
        motion.animate(floatArrayOf(0f, 10f), listOf(Track(0..1, 100, Ease.Linear)))
        assertTrue(motion.advance(.05f))
        assertEquals(25f, motion.now[0], .01f)
        assertFalse(motion.advance(.1f))
        assertFalse(motion.running)
        assertArrayEquals(floatArrayOf(0f, 10f), motion.now, 0f)
    }

    @Test fun aBentPathLeavesTheLineButArrives() {
        val motion = Motion(floatArrayOf(0f, 0f))
        motion.animate(floatArrayOf(10f, 0f), listOf(Track(0..1, 1000, Ease.Linear, via = floatArrayOf(5f, 8f))))
        motion.advance(.5f)
        assertEquals(5f, motion.now[0], .01f)
        assertEquals(4f, motion.now[1], .01f)
        motion.advance(1f)
        assertArrayEquals(floatArrayOf(10f, 0f), motion.now, 0f)
    }

    @Test fun drawingComesToRest() {
        val awake = Awake()
        assertEquals(0f, awake.speed, 0f)
        awake.wake(10f, 4f)
        assertEquals(1f, awake.speed, 0f)
        awake.advance(8f)
        assertEquals(.5f, awake.speed, .001f)
        awake.advance(5f)
        assertEquals(0f, awake.speed, 0f)
        awake.endless = true
        assertEquals(1f, awake.speed, 0f)
    }

    @Test fun springsArriveAndOnlySwingWhenTold() {
        for (damping in listOf(1f, .4f)) {
            val spring = Spring(0f)
            spring.to(1f, damping, 100f)
            var highest = 0f
            var frames = 0
            while (spring.advance(1 / 60f) && frames++ < 600) highest = maxOf(highest, spring.value)
            assertEquals(1f, spring.value, 0f)
            assertTrue(frames < 600)
            assertEquals(damping < 1f, highest > 1.02f)
        }
    }

    // Scenes

    @Test fun unlockingShowsTheHomeSceneEvenWhenNobodyTellsOfIt() {
        var locked = true
        val guide = SceneGuide({ 0L }) { locked }
        assertEquals(AliveScene.AOD, guide.sleep())
        assertFalse(guide.watching)
        assertEquals(AliveScene.KEYGUARD, guide.wake())
        assertTrue(guide.watching)
        assertEquals(AliveScene.KEYGUARD, guide.check())
        locked = false
        assertEquals(AliveScene.UNLOCKED, guide.check())
        assertFalse(guide.watching)
    }

    @Test fun aLeavingLockScreenDoesNotComeBackThroughALateSignal() {
        var now = 10_000L
        var locked = true
        val guide = SceneGuide({ now }) { locked }
        guide.wake()
        assertEquals(AliveScene.UNLOCKED, guide.leave())
        now += 200
        assertEquals(AliveScene.UNLOCKED, guide.wake())
        assertEquals(AliveScene.UNLOCKED, guide.check())
        // Locked again right after: the old signal no longer counts.
        assertEquals(AliveScene.AOD, guide.sleep())
        now += 200
        assertEquals(AliveScene.KEYGUARD, guide.wake())
        guide.leave()
        now += 5_000
        assertEquals(AliveScene.KEYGUARD, guide.wake())
        locked = false
        assertEquals(AliveScene.UNLOCKED, guide.wake())
    }

    @Test fun aSleepingPhoneIsNotWokenByACheck() {
        val guide = SceneGuide({ 0L }) { false }
        guide.sleep()
        assertEquals(AliveScene.AOD, guide.check())
        assertEquals(AliveScene.UNLOCKED, guide.wake())
    }

    @Test fun theAlwaysOnChoiceOutlivesARestartButNotAnotherWallpaper() {
        val alive = "com.eggfine.hypergo"
        assertTrue(AliveAodStrategy.allows(alive, settled = false, before = false))
        assertTrue(AliveAodStrategy.allows(alive, settled = true, before = false))
        // Before the first unlock a stand-in is shown.
        assertTrue(AliveAodStrategy.allows(null, settled = false, before = true))
        assertFalse(AliveAodStrategy.allows(null, settled = false, before = false))
        assertFalse(AliveAodStrategy.allows(null, settled = true, before = true))
        assertTrue(AliveAodStrategy.allows("com.miui.miwallpaper", settled = false, before = true))
        assertFalse(AliveAodStrategy.allows("com.example.wallpaper", settled = true, before = true))
    }

    @Test fun theHomeScreenHearsWhetherTheStatusBarLiesOnADarkWallpaper() {
        val sent = mapOf("status_bar_rect" to 0, "status_bar_rect_landscape" to 0, "clock_style_rect" to 0)
        assertEquals(
            mapOf<Any?, Any?>("status_bar_rect" to 1, "status_bar_rect_landscape" to 1, "clock_style_rect" to 0),
            AliveHomeColorsStrategy.withStatusBar(sent, isLight = false)
        )
        assertEquals(mapOf<Any?, Any?>("status_bar_rect" to 0), AliveHomeColorsStrategy.withStatusBar(emptyMap<String, Int>(), isLight = true))
    }

    // Catalogue and data

    @Test fun everyDrawnDesignHasItsScenesByDayAndNight() {
        val scenes = Json(File("src/main/assets/alive/scenes.json").readText()).read() as Map<*, *>
        for (series in listOf(AliveSeries.COSMIC, AliveSeries.PHOENIX, AliveSeries.BUBBLE)) {
            val data = scenes[series.name.lowercase()] as Map<*, *>
            assertEquals(AliveCatalog.of(series).map { "${it.variant}" }.toSet(), data.keys)
            val sizes = data.values.flatMap { design -> (design as List<*>).also { assertEquals(if (series == AliveSeries.BUBBLE) 3 else 6, it.size) }.map { (it as List<*>).size } }
            assertEquals(1, sizes.toSet().size)
        }
    }

    @Test fun designsAreFoundByTheirName() {
        assertEquals(AliveCatalog.all.size, AliveCatalog.all.map { it.id }.toSet().size)
        for (wallpaper in AliveCatalog.all) assertEquals(wallpaper, AliveCatalog.find(wallpaper.id))
        assertEquals(AliveCatalog.default, AliveCatalog.find("cosmic_2"))
        assertEquals(AliveCatalog.default, AliveCatalog.find(null))
        assertNull(AliveCatalog.default.pack)
        assertTrue(AliveSeries.entries.all { AliveCatalog.of(it).isNotEmpty() })
    }

    // Words

    private fun even(count: Int, value: Float = 1f) = FloatArray(count) { value }

    @Test fun fourCharactersStandInTwoColumnsFromTheRight() {
        val block = WordText.arrange(even(4), even(4, 0f), IntArray(4) { 1 }, vertical = true, dp = 3f)
        assertEquals(block.x[0], block.x[1], 0f)
        assertEquals(block.x[2], block.x[3], 0f)
        assertTrue(block.x[0] > block.x[2])
        assertTrue(block.y[1] > block.y[0])
        assertEquals(block.y[0], block.y[2], 0f)
        assertTrue(block.width <= 220f * 3 + .5f)
    }

    @Test fun textStaysInsideItsRoom() {
        for (vertical in listOf(true, false)) for (count in 1..16) {
            val block = WordText.arrange(even(count), even(count, 0f), IntArray(count) { 1 }, vertical, 2f)
            assertTrue(block.size > 0f)
            for (i in 0 until count) {
                assertTrue(block.x[i] >= -.5f && block.x[i] + block.size <= block.width + .5f)
                for (k in 0 until i) assertTrue(block.x[i] != block.x[k] || block.y[i] != block.y[k])
            }
        }
    }

    @Test fun wordsKeepTheirBlanksAndLines() {
        // "ab cd" may only end after b, and the blank takes room only while both stand in one line.
        val space = floatArrayOf(0f, .3f, 0f, 0f)
        val line = WordText.arrange(even(4, .5f), space, intArrayOf(0, 1, 0, 1), vertical = false, dp = 2f)
        val step = line.x[1] - line.x[0]
        if (line.y[1] == line.y[2]) assertEquals(step + .3f * line.size, line.x[2] - line.x[1], .01f)
        else assertEquals(line.x[0], line.x[2], .01f)
        val forced = WordText.arrange(even(2, .5f), even(2, 0f), intArrayOf(2, 1), vertical = false, dp = 2f)
        assertTrue(forced.y[1] > forced.y[0])
    }

    @Test fun nineStrokesStayOnTheScreenAndTheSameSeedGivesTheSamePicture() {
        val cells = List(9) { WordCell(it + 1, 9000f - it * 800f, 1, listOf(floatArrayOf(.5f, .5f), floatArrayOf(.4f, .6f))) }
        val parts = List(30) { WordPart(.2f + it % 7 * .1f, .1f + it % 5 * .2f, .02f + it * .004f) }
        fun picture(seed: Int) = WordScatter(1200f, 2670f, 3f, cells, Random(seed)).place(parts)
        for (seed in 0 until 40) {
            val spots = picture(seed)
            assertEquals((0..8).toList(), spots.map { it.cell }.filter { it >= 0 }.sorted())
            spots.zip(picture(seed)).forEach { (a, b) ->
                assertEquals(a.x, b.x, 0f)
                assertEquals(a.y, b.y, 0f)
            }
            for (spot in spots) if (spot.cell >= 0) assertTrue(spot.x in 0f..1200f && spot.y in -60f..2730f && spot.size > 0f)
        }
        val few = WordScatter(1200f, 2670f, 3f, cells, Random(1)).place(parts.take(4))
        assertEquals(4, few.count { it.cell >= 0 })
    }

    // Colours

    @Test fun musicAlwaysHasThreeColours() {
        assertTrue(MusicColors.sets.size > 60)
        assertTrue(MusicColors.sets.all { set -> set.size == 3 && set.all { it in 0..0xffffff } })
        assertEquals(9, MusicColors.shades(MusicColors.sets[0], false).size)
        assertEquals(18, MusicColors.shades(MusicColors.sets[0], true).size)
        for (color in listOf(0x000000, 0xffffff, 0x206cff, 0x808080, 0xce3b81)) {
            val (h, s, l) = MusicColors.hsl(color)
            val back = MusicColors.rgb(h, s, l)
            for (shift in listOf(16, 8, 0)) assertTrue(abs((color shr shift and 255) - (back shr shift and 255)) <= 1)
        }
    }

    @Test fun aPhotoGivesColoursThatDiffer() {
        val pixels = IntArray(900) { if (it < 500) 0x2040c0 else if (it < 750) 0xe0c040 else 0x902030 }
        val (a, b, c) = PhotoColors.three(pixels)
        assertTrue(PhotoColors.distance(a, 0x2040c0) < 8f)
        assertTrue(PhotoColors.distance(a, b) > 20f && PhotoColors.distance(b, c) > 20f && PhotoColors.distance(a, c) > 20f)
        assertEquals(3, PhotoColors.three(IntArray(100) { 0x303030 }).toSet().size)
        assertEquals(3, PhotoColors.three(IntArray(0)).size)
    }

    // Original packages

    @Test fun onlyKnownFilesAreTaken() {
        assertEquals("flower_3.mp4", OriginalFiles.fileName("assets/video/mz_video_wallpaper_m2582_v3.mp4"))
        assertEquals("clip_2.mp4", OriginalFiles.fileName("assets/video/aod_style_arc_2.mp4"))
        assertEquals("clip_5.png", OriginalFiles.fileName("assets/video/aod_style_5_start.png"))
        for (name in listOf("assets/video/mz_video_wallpaper_m2582_v5.mp4", "../flower_1.mp4", "assets/video/../aod_style_1.mp4", "classes.dex"))
            assertNull(OriginalFiles.fileName(name))
        assertEquals("界", OriginalFiles.strokeOf("assets/界"))
        for (name in listOf("assets/a", "assets/界界", "界", "assets/./界")) assertNull(OriginalFiles.strokeOf(name))
    }

    @Test fun packagesInsideAnArchiveAreSearched() {
        val apk = zip("assets/video/aod_style_door_4.mp4" to "film".toByteArray(), "assets/爱" to "svg".toByteArray(), "res/x" to ByteArray(9))
        val firmware = zip("readme.txt" to ByteArray(3), "app/AliveWallPaper.apk" to apk, "assets/video/mz_video_wallpaper_m2582_v1.mp4" to "one".toByteArray())
        val found = LinkedHashMap<String, String>()
        val finder = object : OriginalFiles.Finder {
            override fun file(name: String, content: InputStream) { found[name] = content.readBytes().decodeToString() }
            override fun stroke(character: String, content: InputStream) { found[character] = content.readBytes().decodeToString() }
        }
        assertTrue(OriginalFiles.search(firmware.inputStream(), 0, finder))
        assertEquals(mapOf("clip_4.mp4" to "film", "爱" to "svg", "flower_1.mp4" to "one"), found.toMap())
        assertFalse(OriginalFiles.search(zip("a" to ByteArray(1)).inputStream(), 0, finder))
        assertFalse(OriginalFiles.search("not an archive".byteInputStream(), 0, finder))
    }

    private fun zip(vararg files: Pair<String, ByteArray>) = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip ->
            for ((name, bytes) in files) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
            }
        }
    }.toByteArray()

    // Shapes

    @Test fun shapesOnlyUseTheirOwnPoints() {
        val ball = Shapes.ball(12, 16) { far, turn -> far to turn }
        for (shape in listOf(Shapes.screen(), ball, Shapes.strip(20, 2f, 1f))) {
            val points = shape.position.size / 3
            assertTrue(shape.index.all { it in 0 until points })
            assertEquals(0, shape.index.size % 3)
            shape.coord?.let { assertEquals(points, it.size / 2) }
        }
        for (i in ball.position.indices step 3) assertEquals(1f,
            sqrt(ball.position[i] * ball.position[i] + ball.position[i + 1] * ball.position[i + 1] + ball.position[i + 2] * ball.position[i + 2]), 1e-4f)
    }

    @Test fun roughGlassHasNoSeam() {
        for (noise in listOf(Rough.grain(128), Rough.clouds(128))) {
            fun at(x: Int, y: Int) = noise[(y and 127) * 128 + (x and 127)].toInt() and 255
            fun jump(x: Int) = (0 until 128).sumOf { abs(at(x, it) - at(x - 1, it)) }
            val usual = (1 until 128).map(::jump).average()
            assertTrue(jump(0) < usual * 1.6)
            assertTrue(noise.toSet().size > 60)
        }
    }

    /** The JSON classes of Android are only stubs here. */
    internal class Json(private val text: String) {
        private var at = 0

        fun read(): Any {
            skip()
            return when (text[at]) {
                '{' -> buildMap { list('}') { val key = word(); skip(); at++; put(key, read()) } }
                '[' -> buildList { list(']') { add(read()) } }
                '"' -> word()
                else -> text.substring(at, text.indexOfAny(charArrayOf(',', ']', '}', ' ', '\n', '\r'), at)).also { at += it.length }.toDouble()
            }
        }

        private fun list(end: Char, item: () -> Unit) {
            at++
            while (true) {
                skip()
                if (text[at] == end) { at++; return }
                if (text[at] == ',') { at++; skip() }
                item()
            }
        }

        private fun word(): String { val end = text.indexOf('"', at + 1); return text.substring(at + 1, end).also { at = end + 1 } }
        private fun skip() { while (text[at].isWhitespace()) at++ }
    }

    @Test fun theShadeShowsTheLockSceneUntilItIsClosed() {
        var locked = false
        val guide = SceneGuide({ 0L }) { locked }
        assertEquals(AliveScene.UNLOCKED, guide.wake())
        assertEquals(AliveScene.KEYGUARD, guide.shade(true))
        // Over an app the wallpaper only comes into view now, and nobody may ask whether the phone is still locked.
        assertEquals(AliveScene.KEYGUARD, guide.wake())
        assertFalse(guide.watching)
        assertEquals(AliveScene.KEYGUARD, guide.check())
        assertEquals(AliveScene.UNLOCKED, guide.shade(false))
        guide.shade(true)
        assertEquals(AliveScene.AOD, guide.sleep())
        assertEquals(AliveScene.AOD, guide.shade(false))
        assertEquals(AliveScene.AOD, guide.shade(true))
        locked = true
        assertEquals(AliveScene.KEYGUARD, guide.wake())
        assertTrue(guide.watching)
        guide.shade(true)
        assertEquals(AliveScene.KEYGUARD, guide.shade(false))
        guide.shade(true)
        assertEquals(AliveScene.UNLOCKED, guide.leave())
    }

    @Test fun aHiddenWallpaperForgetsTheShade() {
        val guide = SceneGuide({ 0L }) { false }
        guide.wake()
        assertFalse(guide.hide())
        guide.shade(true)
        assertTrue(guide.hide())
        assertEquals(AliveScene.UNLOCKED, guide.wake())
    }

    @Test fun afterTheFingerThePictureGoesTheRestByItself() {
        val pull = Pull()
        pull.letGo(true)
        assertFalse(pull.active)
        pull.at(.4f)
        assertFalse(pull.advance(1f))
        assertEquals(.4f, pull.share, 0f)
        pull.letGo(true)
        assertTrue(pull.advance(.1f))
        assertEquals(.6f, pull.share, .001f)
        // Caught again
        pull.at(.5f)
        assertFalse(pull.advance(1f))
        pull.letGo(false)
        var frames = 0
        while (pull.active) { pull.advance(1f / 60f); frames++ }
        assertEquals(0f, pull.share, 0f)
        assertEquals(15f, frames.toFloat(), 1f)
    }

    @Test fun aPlacedMotionKeepsItsCurvesAndCanGoOn() {
        val motion = Motion(floatArrayOf(0f, 0f))
        val tracks = listOf(Track(0..0, 100, Ease.Linear), Track(1..1, 900, Ease.cubic(.33f, 0f, .67f, 1f)))
        motion.place(floatArrayOf(0f, 10f), floatArrayOf(1f, 20f), tracks, .25f)
        assertEquals(.25f, motion.now[0], .001f)
        assertTrue(motion.now[1] > 10f && motion.now[1] < 12.5f)
        assertFalse(motion.running)
        motion.place(floatArrayOf(0f, 10f), floatArrayOf(1f, 20f), tracks, 1f)
        assertEquals(20f, motion.now[1], .001f)
        motion.animate(floatArrayOf(0f, 10f), tracks)
        while (motion.advance(.05f)) Unit
        assertEquals(0f, motion.now[0], 0f)
    }
}
