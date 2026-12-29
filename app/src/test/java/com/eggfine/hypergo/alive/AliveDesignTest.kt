package com.eggfine.hypergo.alive

import com.eggfine.hypergo.alive.scene.MusicLook
import com.eggfine.hypergo.alive.scene.OwnScenes
import com.eggfine.hypergo.alive.scene.PhotoSetup
import com.eggfine.hypergo.alive.scene.WordSetup
import com.eggfine.hypergo.alive.scene.WordStyle
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.random.Random

class AliveDesignTest {
    private val book = AliveTest.Json(File("src/main/assets/alive/scenes.json").readText()).read() as Map<*, *>

    private fun list(series: String, variant: Int): List<FloatArray> = ((book[series] as Map<*, *>)[variant.toString()] as List<*>)
        .map { scene -> (scene as List<*>).map { (it as Number).toFloat() }.toFloatArray() }

    /** As the renderers get them. */
    private fun scenes(base: AliveWallpaper): List<FloatArray> = when (base.series) {
        AliveSeries.BUBBLE -> list("bubble", base.variant) + list("bubble", 2)
        AliveSeries.FLOW -> OwnScenes.flow(base.variant)
        AliveSeries.RIBBON -> OwnScenes.ribbon(base.variant)
        else -> list(base.series.name.lowercase(), base.variant)
    }

    private val bases = AliveKnobs.SERIES.flatMap(AliveCatalog::of)
    private val drawn = bases.filter { AliveKnobs.hasScenes(it.series) }

    private fun design(base: AliveWallpaper) = AliveDesign("own_test", "Test", base.id)
    private fun light(color: Int) = MusicColors.hsl(color)[2]

    @Test fun aDesignWithoutChangesIsTheOriginal() {
        for (base in drawn) {
            val scenes = scenes(base)
            AliveKnobs.scenes(design(base), scenes).forEachIndexed { i, scene -> assertArrayEquals("${base.id} $i", scenes[i], scene, 0f) }
        }
        for (variant in 1..2) assertTrue(AliveKnobs.musicLook(null, variant) === MusicLook.of(variant))
    }

    @Test fun theOriginalIsLeftAlone() {
        val base = drawn.first()
        val scenes = scenes(base)
        val before = scenes.map { it.copyOf() }
        AliveKnobs.scenes(AliveIdeas.surprise(design(base), scenes, Random(1)), scenes)
        scenes.forEachIndexed { i, scene -> assertArrayEquals(before[i], scene, 0f) }
    }

    @Test fun designsSurviveBeingStored() {
        val designs = bases.mapIndexed { i, base ->
            AliveIdeas.surprise(design(base), if (base in drawn) scenes(base) else null, Random(i))
                .copy(id = "own_$i", name = "My  night $i", ownScreens = i % 2 == 0, ownNight = i % 3 == 0, shuffle = i % 5 == 0)
        }
        for (some in designs.chunked(AliveDesign.MAX_COUNT)) assertEquals(some, AliveDesignText.read(AliveDesignText.write(some)))
        assertEquals(emptyList<AliveDesign>(), AliveDesignText.read(""))
    }

    @Test fun damagedDesignsDoNoHarm() {
        assertNull(AliveDesignText.readOne("nonsense"))
        assertNull(AliveDesignText.readOne("design own_1 cosmic_99\nname a"))
        assertNull(AliveDesignText.readOne("design cosmic_1 cosmic_1\nname a"))
        // This one cannot be changed.
        assertNull(AliveDesignText.readOne("design own_1 flower_1\nname a"))
        val read = AliveDesignText.readOne("design own_1 cosmic_1\nname  a \ncolor body zz\ncolor body 1234567\ncolor nose 112233\ncolor body.keyguard 112233\n" +
            "number size.keyguard 99\nnumber size NaN\nnumber spin NaN\nnumber x.aod 1e9\nnumber size.aod 2\nnumber\nfuture thing")!!
        assertEquals("a", read.name)
        assertEquals(mapOf("body.keyguard" to 0x112233), read.colors)
        assertEquals(mapOf("size.keyguard" to 2f, "x.aod" to 1f, "size.aod" to .5f), read.numbers)
    }

    @Test fun wordsKeepEveryCharacter() {
        val said = "热爱\\n\n无界 \\ text word_text #1"
        val design = AliveDesign("own_1", "a", "word_1", texts = mapOf(WordSetup.TEXT to said, WordSetup.FONT to "0123456789ab", WordSetup.FONT_NAME to "My Font"))
        assertEquals(design, AliveDesignText.readOne(AliveDesignText.write(design)))
    }

    @Test fun aNameOfAFileCannotLeadElsewhere() {
        fun read(line: String) = AliveDesignText.readOne("design own_1 photo_1\nname a\n$line")!!.texts
        assertEquals(mapOf("photo" to "0123456789ab"), read("text photo 0123456789ab"))
        for (name in listOf("../../shared_prefs/x", "0123456789AB", "0123456789abc", "photo.jpg", "")) assertTrue(name, read("text photo $name").isEmpty())
        assertTrue(AliveDesignText.readOne("design own_1 word_1\nname a\ntext word_font ../a")!!.texts.isEmpty())
        // Only what the series knows.
        assertTrue(AliveDesignText.readOne("design own_1 cosmic_1\nname a\ntext photo 0123456789ab")!!.texts.isEmpty())
    }

    @Test fun aSecondOfTheSameIdIsLeftOut() {
        val one = AliveDesignText.write(design(drawn.first()))
        assertEquals(1, AliveDesignText.read("$one\n\n$one").size)
    }

    @Test fun namesAreFree() {
        assertEquals("Nebula 2", AliveDesign.freeName("Nebula", emptyList()))
        assertEquals("Nebula 4", AliveDesign.freeName("Nebula 2", listOf("Nebula 2", "Nebula 3")))
        val long = AliveDesign.freeName("n".repeat(40), emptyList())
        assertTrue(long.length <= AliveDesign.MAX_NAME_LENGTH && long.endsWith(" 2"))
        assertEquals("a b", AliveDesign.cleanName(" a\n b\t"))
    }

    @Test fun aColourIsSeenWhereItWasPicked() {
        for (base in drawn) for (knob in AliveKnobs.colors(base.series)) {
            val out = AliveKnobs.scenes(design(base).copy(colors = mapOf(knob.key to 0x3377cc)), scenes(base))
            assertEquals("${base.id} ${knob.key}", 0x3377cc, AliveKnobs.colorAt(out[AliveScene.KEYGUARD.ordinal], knob.main))
        }
    }

    @Test fun theNightFollowsUntilItHasItsOwn() {
        val base = AliveCatalog.find("cosmic_4")
        val knob = AliveKnobs.colors(AliveSeries.COSMIC).first { it.key == "body" }
        val lock = AliveScene.KEYGUARD.ordinal
        val shared = design(base).copy(colors = mapOf("body" to 0xcc7733, "body.night" to 0x224466))
        val follows = AliveKnobs.scenes(shared, scenes(base))
        assertTrue(light(AliveKnobs.colorAt(follows[lock + 3], knob.main)) < light(0xcc7733))
        val own = AliveKnobs.scenes(shared.copy(ownNight = true), scenes(base))
        assertEquals(0xcc7733, AliveKnobs.colorAt(own[lock], knob.main))
        assertEquals(0x224466, AliveKnobs.colorAt(own[lock + 3], knob.main))
    }

    @Test fun eachScreenCanHaveItsOwn() {
        val base = drawn.first()
        val knob = AliveKnobs.colors(AliveSeries.COSMIC).first { it.key == "line1" }
        val design = design(base).copy(colors = mapOf("line1" to 0xcc7733, "line1.unlocked" to 0x33cc77))
        assertNotEquals(0x33cc77, AliveKnobs.colorAt(AliveKnobs.scenes(design, scenes(base))[2], knob.main))
        val own = AliveKnobs.scenes(design.copy(ownScreens = true), scenes(base))
        assertEquals(0x33cc77, AliveKnobs.colorAt(own[2], knob.main))
        assertEquals(0xcc7733, AliveKnobs.colorAt(own[1], knob.main))
    }

    @Test fun theAlwaysOnDisplayStaysDark() {
        val screens = listOf("", ".aod")
        for (base in drawn) {
            val knobs = AliveKnobs.colors(base.series)
            val colors = knobs.flatMap { knob -> screens.flatMap { listOf(knob.key + it, knob.key + it + ".night") } }.associateWith { 0xffffff }
            val numbers = AliveKnobs.numbers(base.series).associate { it.slot(AliveScene.AOD) to 1e6f }
            val wild = AliveKnobs.clean(design(base).copy(colors = colors, numbers = numbers, ownScreens = true, ownNight = true))!!
            val out = AliveKnobs.scenes(wild, scenes(base))
            for (scene in listOf(out[0], out[3])) for (knob in knobs) for (place in knob.places)
                assertTrue("${base.id} ${knob.key}", light(AliveKnobs.colorAt(scene, place)) <= knob.asleep + .01f)
            when (base.series) {
                AliveSeries.COSMIC -> assertTrue(out[0][2] <= .5f)
                AliveSeries.BUBBLE -> assertTrue(out[0][43] <= 810.5f)
                AliveSeries.PHOENIX -> assertTrue(600f / 1440f / out[0][75] <= .5501f)
                AliveSeries.FLOW -> assertTrue(out[0][17] <= .55f)
                else -> assertTrue(out[0][15] <= 5f && out[0][16] <= .3f)
            }
        }
        for (series in listOf(AliveSeries.COSMIC, AliveSeries.PHOENIX, AliveSeries.BUBBLE, AliveSeries.RIBBON)) assertTrue(AliveKnobs.colors(series).any { it.asleep == 0f })
    }

    @Test fun colorsKeepTheDistanceOfTheOriginal() {
        assertEquals(0x406080, AliveKnobs.adapt(0x406080, 0x808080, 0x808080))
        assertEquals(0, AliveKnobs.adapt(0x406080, 0x808080, 0))
        assertEquals(0xffffff, AliveKnobs.adapt(0x406080, 0x808080, 0xffffff))
        for (from in listOf(0, 0x202020, 0x808080, 0xffffff)) for (to in listOf(0, 0x202020, 0x808080, 0xffffff)) for (picked in listOf(0, 0x123456, 0xffffff)) {
            val l = light(AliveKnobs.adapt(picked, from, to))
            if (light(to) < light(from)) assertTrue(l <= light(picked) + .01f) else assertTrue(l >= light(picked) - .01f)
        }
    }

    @Test fun ideasStayWithinTheirLimits() {
        for (base in bases) for (seed in 0 until 40) {
            val idea = AliveIdeas.surprise(design(base), if (base in drawn) scenes(base) else null, Random(seed))
            assertEquals("${base.id} $seed", idea, AliveKnobs.clean(idea))
            if (base.series != AliveSeries.PHOTO) assertEquals(AliveKnobs.colors(base.series).map { it.key }.toSet(), idea.colors.keys)
        }
    }

    @Test fun largeAreasDoNotClash() {
        // Green next to red.
        val painted = AliveIdeas.paint(design(drawn.first()), intArrayOf(0x3c9a2c, 0xd8302c, 0xf0d0c0))
        fun hue(key: String) = MusicColors.hsl(painted.colors.getValue(key))[0]
        assertTrue(abs((hue("back2") - hue("body") + 540f).mod(360f) - 180f) < 42f)
        assertTrue(abs((hue("line1") - MusicColors.hsl(0xd8302c)[0] + 540f).mod(360f) - 180f) < 2f)
    }

    @Test fun theFaceStaysWhereItIsWhenItGrows() {
        val base = AliveCatalog.of(AliveSeries.PHOENIX).first()
        fun knob(key: String) = AliveKnobs.number(AliveSeries.PHOENIX, key)
        for (scene in AliveScene.entries) {
            val before = scenes(base)[scene.ordinal]
            val size = if (scene == AliveScene.AOD) .3f else 1.2f
            val after = AliveKnobs.scenes(design(base).copy(numbers = mapOf(knob("size").slot(scene) to size)), scenes(base))[scene.ordinal]
            assertEquals(size, knob("size").read(after), 1e-3f)
            for (key in listOf("x", "y")) assertEquals(knob(key).read(before), knob(key).read(after), 1e-3f)
        }
        assertEquals(.335f, knob("y").read(scenes(base)[0]), .01f)
    }

    @Test fun ownSeriesAreCompleteAndDarkWhileAsleep() {
        assertEquals(OwnScenes.FLOWS, AliveCatalog.of(AliveSeries.FLOW).size)
        assertEquals(OwnScenes.RIBBONS, AliveCatalog.of(AliveSeries.RIBBON).size)
        for (base in AliveCatalog.of(AliveSeries.FLOW) + AliveCatalog.of(AliveSeries.RIBBON)) {
            val scenes = scenes(base)
            assertEquals(6, scenes.size)
            assertEquals(1, scenes.map { it.size }.toSet().size)
            for (n in 0..2) assertTrue("${base.id} $n", scenes[n].take(12).sum() >= scenes[n + 3].take(12).sum())
            // A pool of light, or a few lines on black.
            if (base.series == AliveSeries.FLOW) assertTrue(scenes[0][17] < .4f) else assertTrue(scenes[0].take(6).all { it == 0f })
        }
    }

    private val ink = WordStyle(listOf(0x204060, 0x406080, 0x6080a0), listOf(0x204060, 0xa0c0e0), floatArrayOf(0f, .3f, 1f), null, floatArrayOf(.8f, .5f, .8f, .5f),
        IntArray(10) { 0x80f0d0b0.toInt() }, IntArray(10) { 0x20c0a080 }, FloatArray(10) { it.toFloat() })

    @Test fun wordsWithoutPickedColoursAreTheOriginal() {
        val same = ink.with(design(AliveCatalog.find("word_1")), false)
        assertEquals(ink.back, same.back)
        assertEquals(ink.text, same.text)
        assertArrayEquals(ink.from, same.from)
        assertArrayEquals(ink.to, same.to)
        assertArrayEquals(ink.stops, same.stops, 0f)
        // At night they are as the original would be then.
        val late = ink.with(design(AliveCatalog.find("word_1")).copy(ownNight = true), true)
        assertEquals(ink.back.map { ink.nightOf(it, 0) }, late.back)
    }

    @Test fun pickedStrokesKeepTheirStrength() {
        val design = design(AliveCatalog.find("word_1")).copy(colors = mapOf("stroke1" to 0x3355cc, "back1" to 0x112233, "stroke2.night" to 0x77aa33))
        val own = ink.with(design, false)
        assertEquals(0x80, own.from[0] ushr 24)
        assertEquals(0x3355cc, own.from[0] and 0xffffff)
        assertEquals(0xf0d0b0, own.from[1] and 0xffffff)
        assertTrue(light(own.to[0] and 0xffffff) < light(0x3355cc))
        assertEquals(listOf(0x112233, 0x406080, 0x6080a0), own.back)
        val late = ink.with(design.copy(ownNight = true), true)
        assertEquals(0x77aa33, late.from[1] and 0xffffff)
        assertEquals(ink.nightOf(0x112233, 0), late.back.first())
    }

    @Test fun dayAndNightAlwaysHaveAsManyColours() {
        for (count in 2..5) {
            val style = WordStyle(List(count) { 0x204060 + it }, List(2) { 0xa0c0e0 }, FloatArray(count) { it / (count - 1f) }, null, floatArrayOf(.8f, .5f, .8f, .5f),
                IntArray(10) { 0x80f0d0b0.toInt() }, IntArray(10) { 0x20c0a080 }, FloatArray(10))
            for (key in listOf("back1", "back2", "back3", "stroke1", "ink1")) for (night in listOf("", ".night")) {
                val design = design(AliveCatalog.find("word_1")).copy(ownNight = true, colors = mapOf(key + night to 0x112233))
                val day = style.with(design, false)
                val late = style.with(design, true)
                assertEquals("$count $key$night", day.back.size, late.back.size)
                assertEquals(day.back.size, day.stops.size)
                assertArrayEquals(day.stops, late.stops, 0f)
                if (key == "back3") assertEquals(0x112233, (if (night == "") day else late).back.last())
                // What was picked for the night does not show by day.
                if (night != "") assertTrue(0x112233 !in day.back)
            }
        }
    }

    @Test fun photoEffectsKnowTheirUsualValues() {
        fun usual(key: String) = AliveKnobs.number(AliveSeries.PHOTO, key).usual.toInt()
        assertEquals(PhotoSetup.LOCK_RODS, usual(PhotoSetup.LOCK))
        assertEquals(PhotoSetup.HOME_PLAIN, usual(PhotoSetup.HOME))
        assertEquals(PhotoSetup.AOD_LENS, usual(PhotoSetup.AOD))
        for (seed in 0 until 60) {
            val idea = AliveIdeas.surprise(design(AliveCatalog.find("photo_1")), null, Random(seed), clips = false)
            assertTrue(idea.numbers.getValue(PhotoSetup.AOD).toInt() !in PhotoSetup.AOD_CLIPS)
            assertTrue(idea.numbers.getValue(PhotoSetup.LOCK).toInt() in PhotoSetup.LOCK_RODS..PhotoSetup.LOCK_FROST)
        }
    }

    @Test fun moreRoomBetweenCharactersKeepsTheTextInside() {
        val advance = FloatArray(4) { 1f }
        val none = FloatArray(4)
        val breaks = IntArray(4) { 1 }
        for (vertical in listOf(true, false)) for (gap in listOf(0f, .5f, 1f)) for (scale in listOf(.5f, 1f, 1.4f)) {
            val block = WordText.arrange(advance, none, breaks, vertical, 3f, scale, gap)
            assertTrue(block.width <= 220f * 3f * scale + 1f)
            assertTrue(block.height <= (if (vertical) 400f else 220f) * 3f * scale + 1f)
        }
        val plain = WordText.arrange(advance, none, breaks, true, 3f)
        assertEquals(plain.size, WordText.arrange(advance, none, breaks, true, 3f, 1f, 0f).size, 0f)
    }

    @Test fun bandsAlwaysFillTheScreen() {
        for (variant in 1..2) for (count in 3..7) for (curve in listOf(0f, 1f, 1.8f)) {
            val from = AliveKnobs.musicLook(null, variant)
            val look = AliveKnobs.musicLook(design(AliveCatalog.of(AliveSeries.MUSIC).first { it.variant == variant })
                .copy(numbers = mapOf("bands" to count.toFloat(), "curve" to curve)), variant)
            assertEquals(count, look.bands)
            assertEquals(4 * count, look.near.size)
            assertEquals(count, look.nearWidth.size)
            assertEquals(3 + 2 * count, look.calm.size)
            assertTrue(abs(look.nearWidth.sum() - from.nearWidth.sum()) < .35f * from.nearWidth.sum())
        }
    }

    @Test fun musicOnlyKeepsItsColoursWhenAsked() {
        val start = AliveIdeas.paint(design(AliveCatalog.of(AliveSeries.MUSIC).first()), MusicColors.random())
        assertEquals(3, AliveKnobs.musicColors(start)!!.size)
        assertNull(AliveKnobs.musicColors(start.copy(shuffle = true)))
        assertNull(AliveKnobs.musicColors(null))
    }
}
