package com.eggfine.hypergo.ui.tribute

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.random.Random

/** Paints a whole screen that is so wide and so high. */
internal typealias Scene = DrawScope.(w: Float, h: Float) -> Unit

/**
 * How Flyme looked at a time. Up to Flyme 7 its wallpapers stood still, so they are painted here: the ones the phones
 * came with, drawn again after pictures. From Flyme 8 on there is Alive.
 *
 * [desk] holds up to five lines of four and the dock from 20 on. [round] is what became of the corners of a page.
 */
internal class Era(
    /** Which icons of [AgeIcons] these are, or 0 where the names on the [desk] are those of the apps of Flyme 12. */
    val number: Int, val desk: Map<Int, String>, val rows: Int, val head: Scene?,
    val lock: Scene? = null, val home: Scene? = lock, val face: Scene = Faces.narrow,
    /** Dark writing, on the one wallpaper that is light. */
    val dark: Boolean = false,
    val round: Float = 1f,
    /** The black line of the older phones above their pages. */
    val strip: Boolean = false,
    /** How round square icons are, measured on the originals. The same goes for those of other makers. */
    val corner: Float = .27f
)

internal object Eras {
    private fun desk(vararg rows: String, dock: String) = buildMap {
        rows.forEachIndexed { r, row -> row.split(' ').forEachIndexed { i, name -> if (name != "-") put(r * 4 + i, name) } }
        val last = dock.split(' ')
        last.forEachIndexed { i, name -> put(20 + i, name) }
    }

    val one = Era(1, desk("calendar calculator mail clock", "settings store gallery camera", "folder notes - -", dock = "phone home message"), 3, Heads.search,
        Papers.night, face = Faces.first, round = .1f, strip = true, corner = .1f)
    val two = Era(2, desk("calendar clock mail calculator", "music video gallery camera", "folder - store settings", dock = "phone home message"), 3, Heads.search,
        Papers.balloons, Papers.lake, Faces.second, round = .1f, strip = true, corner = .1f)
    val three = Era(3, desk("calendar clock mail calculator", "music video gallery camera", "recorder notes painter -", "folder download store settings", dock = "phone browser message"), 4, Heads.box,
        Papers.aurora, face = Faces.thin, round = .1f, strip = true, corner = .03f)
    val four = Era(4, desk("calendar mail clock calculator", "music video camera gallery", "store news folder settings", dock = "phone browser message"), 3, Heads.degrees,
        Papers.diamonds, face = Faces.thin, round = .1f, corner = .02f)
    val five = Era(5, desk("clock gallery music video", "theme life news safe", "store game settings toolbox", dock = "phone browser message camera"), 3, Heads.degreesAndSearch,
        Papers.facets, Papers.blue, Faces.thin, round = .1f, corner = .04f)
    val six = Era(6, desk("clock calendar safe music", "video news gallery store", "game life theme -", dock = "phone browser message camera"), 3, Heads.whiteSearch,
        Papers.circles, face = Faces.thin, dark = true, round = .3f, corner = .035f)
    val seven = Era(7, desk("clock calendar gallery settings", "news video theme safe", "store game notes calculator", dock = "phone message browser camera"), 3, Heads.time,
        Papers.haze, face = Faces.thin, round = .5f, corner = .08f)
    val eight = Era(8, desk("clock calendar gallery settings", "news video theme safe", "notes calculator folder toolbox", "store game - -", dock = "phone message browser camera"), 4, Heads.time,
        corner = .08f)

    /** The icons of Flyme 9 and later, as they lie in the firmware. */
    private val now = listOf(
        "com.android.settings", "com.meizu.mstore", "com.meizu.media.gallery", "com.meizu.media.music",
        "com.meizu.flyme.weather", "com.android.alarmclock", "com.meizu.notepaper", "com.meizu.filemanager",
        "com.meizu.media.video", "com.meizu.safe", "com.meizu.customizecenter", "com.meizu.flyme.toolbox",
        "com.meizu.flyme.calculator", "com.meizu.media.reader", "com.meizu.flyme.gamecenter", "com.meizu.flyme.find",
        "com.android.email", "com.meizu.voiceassistant", "com.flyme.meizu.store", "com.meizu.flyme.flymebbs",
        "com.android.dialer", "com.android.mms", "com.android.browser", "com.meizu.media.camera"
    ).withIndex().associate { it.index to it.value }
    val nine = Era(0, now, 5, null)

    /** What has to be taken from the bundled icons. */
    val bundled get() = now.values + DRAWN + "com.meizu.mznfcpay"
}

/** The two wallpapers of an era that has no Alive. */
internal class Stills(val lock: ImageBitmap, val home: ImageBitmap) {
    companion object {
        /** [wide] and [high] are in pixels, [w] and [h] in the units of the picture. */
        fun paint(era: Era, wide: Int, high: Int, w: Float, h: Float): Stills? {
            val lock = era.lock ?: return null
            fun picture(scene: Scene): ImageBitmap {
                val picture = ImageBitmap(wide, high)
                CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(picture), Size(wide.toFloat(), high.toFloat())) {
                    withTransform({ scale(wide / w, high / h, Offset.Zero) }) { scene(w, h) }
                }
                return picture
            }
            val first = picture(lock)
            return Stills(first, if (era.home == null || era.home === lock) first else picture(era.home))
        }
    }
}

private fun DrawScope.fill(w: Float, h: Float, vararg stops: Pair<Float, Color>) = drawRect(Brush.verticalGradient(*stops, startY = 0f, endY = h), Offset.Zero, Size(w, h))
private fun DrawScope.glow(x: Float, y: Float, r: Float, c: Color, w: Float, h: Float) = drawRect(Brush.radialGradient(listOf(c, c.copy(c.alpha * .45f), c.copy(0f)), Offset(x, y), r), Offset.Zero, Size(w, h))
private fun DrawScope.words(text: String, x: Float, y: Float, size: Float, c: Color, face: android.graphics.Typeface = Pens.light, left: Boolean = false) = drawIntoCanvas {
    val pen = Pens.of(face, size, c)
    it.nativeCanvas.drawText(text, if (left) x + pen.measureText(text) / 2 else x, y - (pen.ascent() + pen.descent()) / 2, pen)
}
private fun poly(vararg p: Float) = Path().apply { moveTo(p[0], p[1]); for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1]); close() }

internal object Papers {
    /** Flyme 1: stars over the last light, and rocks before it. */
    val night: Scene = { w, h ->
        fill(w, h, 0f to Color(0xFF060A28), .34f to Color(0xFF0A1450), .56f to Color(0xFF103C78), .68f to Color(0xFF1F86A6), .76f to Color(0xFF8CC4C0), .80f to Color(0xFF6C8F98), 1f to Color(0xFF1B2A40))
        glow(w * .80f, h * .46f, w * .52f, Color(0x4D4F8FD8), w, h)
        glow(w * .30f, h * .70f, w * .7f, Color(0x3345B8C8), w, h)
        val random = Random(11)
        repeat(330) {
            val near = it % 3 == 0
            val x = if (near) w * (.80f + .2f * (random.nextFloat() + random.nextFloat() - 1f)) else random.nextFloat() * w
            val y = if (near) h * (.46f + .13f * (random.nextFloat() + random.nextFloat() - 1f)) else random.nextFloat() * random.nextFloat() * h * .70f
            drawCircle(Color.White, .35f + 1.05f * random.nextFloat() * random.nextFloat(), Offset(x, y), .25f + .7f * random.nextFloat())
        }
        // Still water, and the rocks at its shore.
        drawRect(Brush.verticalGradient(listOf(Color(0xFF6F98A4), Color(0xFF2B4964), Color(0xFF0C1526)), h * .82f, h), Offset(0f, h * .82f), Size(w, h * .18f))
        drawPath(poly(0f, h * .815f, w * .10f, h * .80f, w * .22f, h * .815f, w * .30f, h * .825f, 0f, h * .83f), Color(0xFF2E3B4C))
        val rocks = poly(w * .24f, h, w * .27f, h * .865f, w * .33f, h * .835f, w * .38f, h * .845f, w * .44f, h * .82f, w * .50f, h * .835f, w * .56f, h * .815f, w * .60f, h * .775f, w * .635f, h * .755f,
            w * .67f, h * .752f, w * .71f, h * .775f, w * .74f, h * .80f, w * .80f, h * .812f, w * .87f, h * .805f, w * .93f, h * .825f, w, h * .815f, w, h)
        drawPath(rocks, Brush.verticalGradient(listOf(Color(0xFF6B4638), Color(0xFF2C1D22), Color(0xFF0A0A12)), h * .75f, h * .94f))
        drawPath(poly(w * .60f, h * .775f, w * .635f, h * .755f, w * .67f, h * .752f, w * .655f, h * .80f, w * .62f, h * .86f, w * .585f, h * .84f), Color(0x40D89A74))
    }

    private class Ball(val x: Float, val y: Float, val r: Float, val c: Long, val a: Float)

    /** Flyme 2: balloons over the clouds. */
    val balloons: Scene = { w, h ->
        fill(w, h, 0f to Color(0xFF0B1B3E), .10f to Color(0xFF1B3F8C), .26f to Color(0xFF4F83D0), .40f to Color(0xFF9FC3EE), .52f to Color(0xFFB9D8F2), .58f to Color(0xFF8DBBE8), .72f to Color(0xFF3E86DC), 1f to Color(0xFF1E62C4))
        for ((x, y, r) in listOf(Triple(.1f, .53f, .7f), Triple(.7f, .50f, .8f), Triple(.45f, .57f, .6f))) glow(w * x, h * y, w * r * .6f, Color(0x40FFFFFF), w, h)
        for (b in listOf(
            Ball(.26f, .365f, .082f, 0xFF4C63D0, .82f), Ball(.86f, .60f, .097f, 0xFF7DB8E4, .62f), Ball(.47f, .528f, .113f, 0xFF4E95D8, .86f), Ball(.44f, .705f, .092f, 0xFF63C2DE, .72f),
            Ball(.33f, .835f, .128f, 0xFF3344D6, .80f), Ball(.25f, .71f, .130f, 0xFF3B8CEC, .88f), Ball(.94f, .915f, .17f, 0xFF4B97EC, .82f), Ball(.57f, .862f, .162f, 0xFF2B84E8, .90f),
            Ball(.06f, .89f, .17f, 0xFF4A9BEE, .80f), Ball(.20f, .965f, .17f, 0xFF2340C8, .82f), Ball(.77f, .965f, .16f, 0xFF4EA2F0, .84f), Ball(.40f, .985f, .18f, 0xFF3C8FEA, .84f)
        )) balloon(w * b.x, h * b.y, w * b.r, Color(b.c), b.a)
    }

    private fun DrawScope.balloon(x: Float, y: Float, r: Float, c: Color, a: Float) {
        val shape = Path().apply {
            moveTo(x, y + r * 1.22f)
            cubicTo(x - r * .52f, y + r * 1.0f, x - r, y + r * .52f, x - r, y - r * .02f)
            cubicTo(x - r, y - r * .62f, x - r * .55f, y - r * 1.04f, x, y - r * 1.04f)
            cubicTo(x + r * .55f, y - r * 1.04f, x + r, y - r * .62f, x + r, y - r * .02f)
            cubicTo(x + r, y + r * .52f, x + r * .52f, y + r * 1.0f, x, y + r * 1.22f)
        }
        drawPath(shape, c, a * .80f)
        drawPath(shape, Brush.radialGradient(listOf(Color.White.copy(.50f), Color.White.copy(.10f), Color.Transparent), Offset(x - r * .28f, y - r * .42f), r * 1.15f), a)
        drawPath(shape, Brush.radialGradient(0f to Color.Transparent, .72f to Color.Transparent, 1f to Color(0xFF123A9A).copy(.42f), center = Offset(x - r * .1f, y - r * .12f), radius = r * 1.32f), a)
        drawPath(poly(x - r * .09f, y + r * 1.31f, x, y + r * 1.19f, x + r * .09f, y + r * 1.31f), c, a)
    }

    /** Flyme 2, at home: a lake after sunset. */
    val lake: Scene = { w, h ->
        fill(w, h, 0f to Color(0xFF55586A), .22f to Color(0xFF8B8894), .44f to Color(0xFFB9AEA8), .58f to Color(0xFFDDBE9E), .665f to Color(0xFFE9A878), .70f to Color(0xFFD98F66))
        for (i in 0..5) drawOval(Color(0xFFF3E3D6).copy(.05f), Offset(w * (-.2f + .18f * i), h * (.10f + .055f * i)), Size(w * .9f, h * .035f))
        drawPath(poly(0f, h * .690f, w * .09f, h * .682f, w * .18f, h * .693f, w * .30f, h * .686f, w * .42f, h * .672f, w * .50f, h * .678f, w * .60f, h * .660f, w * .68f, h * .650f, w * .75f, h * .665f, w * .86f, h * .672f, w, h * .684f, w, h * .76f, 0f, h * .76f), Color(0xFF2A2B33))
        drawPath(poly(0f, h * .705f, w * .16f, h * .712f, w * .34f, h * .700f, w * .55f, h * .712f, w * .78f, h * .698f, w, h * .708f, w, h * .77f, 0f, h * .77f), Color(0xFF17191E))
        drawRect(Brush.verticalGradient(listOf(Color(0xFF2A3A44), Color(0xFF48606A), Color(0xFF223039), Color(0xFF0E151A)), h * .745f, h), Offset(0f, h * .745f), Size(w, h * .255f))
        val random = Random(5)
        clipRect(0f, h * .745f, w, h) {
            repeat(46) { val y = h * (.75f + .24f * random.nextFloat()); drawOval((if (it % 2 == 0) Color(0xFF9DB3B8) else Color(0xFF0B1014)).copy(.10f), Offset(w * (random.nextFloat() * 1.2f - .4f), y), Size(w * (.3f + .6f * random.nextFloat()), 2f + 5f * random.nextFloat())) }
        }
    }

    /** Flyme 3: green light in a blue night. */
    val aurora: Scene = { w, h ->
        fill(w, h, 0f to Color(0xFF1B6484), .22f to Color(0xFF1C4C6C), .5f to Color(0xFF1C3350), .78f to Color(0xFF1C2140), 1f to Color(0xFF1D1332))
        glow(w * .74f, h * .44f, w * .82f, Color(0xD03C8A5C), w, h); glow(w * .62f, h * .50f, w * .42f, Color(0x5563B070), w, h)
        glow(w * .95f, h * .05f, w * .9f, Color(0x661E7F9A), w, h); glow(w * .02f, h * .96f, w * .8f, Color(0x8C2A1240), w, h); glow(w * .05f, h * .42f, w * .6f, Color(0x55122A4A), w, h)
    }

    /** Flyme 4: green lozenges. */
    val diamonds: Scene = { w, h ->
        drawRect(Brush.linearGradient(listOf(Color(0xFF0C8C5A), Color(0xFF07704F), Color(0xFF08574E), Color(0xFF0B4350)), Offset(w * .2f, 0f), Offset(w * .8f, h)), Offset.Zero, Size(w, h))
        val a = w * .245f
        val b = h * .150f
        for ((x, y, k) in listOf(Triple(.19f, .13f, 1f), Triple(.62f, .06f, -.6f), Triple(.95f, .20f, .8f), Triple(.42f, .30f, -.8f), Triple(.76f, .42f, .9f), Triple(.10f, .47f, -.7f), Triple(.30f, .62f, .6f),
            Triple(.92f, .66f, -.9f), Triple(.60f, .76f, 1f), Triple(.05f, .84f, .8f), Triple(.38f, .94f, -.8f), Triple(.88f, .97f, .7f))) for (s in listOf(1f, .72f)) {
            val c = if (k > 0) Color(0xFF3FD08C).copy(.085f * k) else Color(0xFF01302F).copy(-.13f * k)
            drawPath(poly(w * x, h * y - b * s, w * x + a * s, h * y, w * x, h * y + b * s, w * x - a * s, h * y), c)
        }
    }

    /** Flyme 5: folded blue. */
    val facets: Scene = { w, h ->
        drawRect(Brush.linearGradient(listOf(Color(0xFF3E8FD0), Color(0xFF1C66AE), Color(0xFF0D3F80)), Offset(0f, 0f), Offset(w * .7f, h)), Offset.Zero, Size(w, h))
        fun face(c: Color, to: Color, vararg p: Float) = drawPath(Path().apply { moveTo(p[0] * w, p[1] * h); for (i in 2 until p.size step 2) lineTo(p[i] * w, p[i + 1] * h); close() }, Brush.linearGradient(listOf(c, to), Offset(p[0] * w, p[1] * h), Offset(p[4] * w, p[5] * h)))
        face(Color(0x596EC2F2), Color(0x00308CD0), 0f, 0f, 0f, .30f, .78f, .42f, 1f, .33f, .62f, 0f)
        face(Color(0x7308306C), Color(0x00104A90), .44f, .30f, 1f, .06f, 1f, .40f, .78f, .42f)
        face(Color(0x6652A8E4), Color(0x1A1A5CA8), 0f, .30f, .46f, .30f, .80f, .43f, 0f, .56f)
        face(Color(0x8C0A3674), Color(0x33124E96), 0f, .53f, .31f, .575f, .62f, .80f, 0f, .82f)
        face(Color(0x735BB2EA), Color(0x1A2A7CC4), .31f, .575f, .80f, .43f, 1f, .52f, 1f, .72f)
        face(Color(0x66103C7E), Color(0x002A7CC4), .31f, .575f, 1f, .72f, 1f, .93f, .55f, .74f)
        face(Color(0x5964B8EC), Color(0x0D1C5CA6), 0f, .82f, .55f, .74f, 1f, .92f, 1f, 1f, 0f, 1f)
    }

    val blue: Scene = { w, h ->
        fill(w, h, 0f to Color(0xFF1D72B2), .3f to Color(0xFF2B8AC8), .55f to Color(0xFF2079BC), 1f to Color(0xFF0E4B8C))
        glow(w * .55f, h * .34f, w * .8f, Color(0x4D5CB6EA), w, h); glow(w, h, w * .8f, Color(0x590A3672), w, h)
    }

    /** Flyme 6: circles that let the light through. Alive would set them in motion three years later. */
    val circles: Scene = { w, h ->
        drawRect(Brush.linearGradient(listOf(Color(0xFFF1F8FB), Color(0xFFE2E8EF), Color(0xFFDCE4F2)), Offset(0f, 0f), Offset(w, h * .7f)), Offset.Zero, Size(w, h))
        glow(0f, h * .52f, w * .8f, Color(0x5980E6DC), w, h)
        fun round(x: Float, y: Float, r: Float, a: Color, b: Color, turn: Float = 1f) =
            drawCircle(Brush.linearGradient(listOf(a, b), Offset(w * x - w * r * .7f * turn, h * y - w * r * .7f), Offset(w * x + w * r * .7f * turn, h * y + w * r * .7f)), w * r, Offset(w * x, h * y))
        round(.83f, .755f, .285f, Color(0xD92FC9C4), Color(0x8CC5F0EA))
        round(.91f, .545f, .185f, Color(0xFF1D56EA), Color(0xD94AB4F0))
        round(.57f, .440f, .143f, Color(0xF52BD3CB), Color(0xB3BFF3EC), -1f)
        round(.21f, .535f, .168f, Color(0xF5C6F08C), Color(0xF52FE3A8), -1f)
        round(.46f, .655f, .200f, Color(0xFF3440D8), Color(0xF26E50D6), -1f)
        round(.83f, .350f, .060f, Color(0xFF4A2BE0), Color(0xFF7A52E8), -1f)
        round(.13f, 1.04f, .62f, Color(0xFF12A9E0), Color(0xFF1569D8))
        drawCircle(Color.White.copy(.16f), w * .33f, Offset(w * .97f, h * .93f))
    }

    /** Flyme 7: almost black, with a green and a blue haze. */
    val haze: Scene = { w, h ->
        fill(w, h, 0f to Color(0xFF0B1C1B), .35f to Color(0xFF16262B), .65f to Color(0xFF101418), 1f to Color(0xFF0C1414))
        glow(w * .92f, h * .06f, w * .95f, Color(0xB3205E72), w, h); glow(w * .05f, h * .04f, w * .6f, Color(0x8C04221A), w, h)
        glow(w * .30f, h * .52f, w * .62f, Color(0x40384656), w, h); glow(w * .95f, h, w * .7f, Color(0x40173430), w, h)
    }
}

/** What stood over the icons. */
internal object Heads {
    private fun DrawScope.lens(x: Float, y: Float, c: Color, r: Float = 6.5f) { drawCircle(c, r, Offset(x, y), style = Stroke(1.8f)); drawLine(c, Offset(x + r * .75f, y + r * .75f), Offset(x + r * 1.55f, y + r * 1.55f), 2f, StrokeCap.Round) }
    private fun cloud(x: Float, y: Float, s: Float) = Path().apply {
        moveTo(x - 14f * s, y + 8f * s); cubicTo(x - 22f * s, y + 8f * s, x - 22f * s, y - 4f * s, x - 13f * s, y - 4f * s)
        cubicTo(x - 12f * s, y - 16f * s, x + 6f * s, y - 16f * s, x + 8f * s, y - 5f * s); cubicTo(x + 19f * s, y - 6f * s, x + 20f * s, y + 8f * s, x + 10f * s, y + 8f * s); close()
    }

    val search: Scene = { w, _ -> drawRoundRect(Color.White.copy(.36f), Offset(22f, 44f), Size(w - 44f, 42f), CornerRadius(3f)); lens(46f, 63f, Color.White.copy(.85f)) }
    val box: Scene = { w, _ ->
        drawRect(Color.White.copy(.13f), Offset(20f, 40f), Size(w - 40f, 48f)); drawRect(Color.White.copy(.30f), Offset(20f, 88f), Size(w - 40f, 34f))
        drawPath(cloud(50f, 66f, .95f), Color.White, style = Stroke(1.6f)); words("25°", w - 46f, 64f, 24f, Color.White); lens(42f, 103f, Color.White)
    }
    val degrees: Scene = { w, _ ->
        words("28°C", 34f, 92f, 46f, Color.White, left = true); drawPath(cloud(w - 58f, 86f, 1.25f), Color.White)
        for (i in 0..2) drawLine(Color.White, Offset(w - 66f + i * 10f, 102f), Offset(w - 69f + i * 10f, 110f), 1.8f, StrokeCap.Round)
    }
    val degreesAndSearch: Scene = { w, _ ->
        words("6°C", 34f, 78f, 40f, Color.White, left = true); drawPath(cloud(w - 54f, 80f, 1.1f), Color.White)
        drawRoundRect(Color(0xFFF7F8FA), Offset(24f, 116f), Size(w - 48f, 38f), CornerRadius(3f)); lens(46f, 134f, Color(0xFF9A9DA3))
    }
    val whiteSearch: Scene = { w, _ ->
        for (i in 1..4) drawRoundRect(Color.Black.copy(.018f), Offset(24f - i, 46f + i), Size(w - 48f + 2 * i, 42f + i), CornerRadius(4f))
        drawRoundRect(Color.White, Offset(24f, 46f), Size(w - 48f, 42f), CornerRadius(3f)); lens(48f, 66f, Color(0xFF8E9197)); words("6°", w - 46f, 67f, 15f, Color(0xFF2B8FE0), Pens.medium); drawPath(cloud(w - 72f, 69f, .55f), Color(0xFF2B8FE0), style = Stroke(1.6f))
    }
    val time: Scene = { w, _ ->
        words(Faces.time(), 34f, 78f, 42f, Color.White, left = true); words(Faces.date(), 35f, 112f, 13f, Color.White, Pens.medium, left = true); drawPath(cloud(w - 52f, 78f, .85f), Color.White, style = Stroke(1.8f))
    }
}

/** The clocks of the lock screens. All stand where they stood, whatever the height of the screen. */
internal object Faces {
    private val TIME = DateTimeFormatter.ofPattern("HH:mm")
    fun time(): String = LocalDateTime.now().format(TIME)
    /** Some lock screens are drawn anew with every frame. */
    private var dates: Pair<Locale, DateTimeFormatter>? = null
    fun date(): String {
        val locale = Locale.getDefault()
        val format = dates?.takeIf { it.first == locale }?.second
            ?: DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "MMMdEEE"), locale).also { dates = locale to it }
        return LocalDateTime.now().format(format)
    }

    private fun DrawScope.foot(w: Float, y: Float, middle: DrawScope.(Offset) -> Unit) {
        drawGlyph(Glyph.PHONE, Offset(w * .21f, y), Color.White, 27f); middle(Offset(w * .5f, y)); drawGlyph(Glyph.MESSAGE, Offset(w * .78f, y), Color.White, 27f)
    }

    /** Flyme 1: at the left, and a lock between the phone and the messages. */
    val first: Scene = { w, h ->
        words(time(), 26f, h * .105f, 62f, Color.White, left = true); words(date(), 30f, h * .105f + 48f, 14f, Color.White, Pens.medium, left = true)
        foot(w, h - 40f) { drawGlyph(Glyph.LOCK, it, Color.White, 27f) }
    }
    /** Flyme 2: in the middle, and two arrows that point up. Its dot lies under the screen. */
    val second: Scene = { w, h ->
        words(time(), w / 2, h * .150f, 70f, Color.White); words(date(), w / 2, h * .150f + 50f, 14f, Color.White, Pens.medium)
        foot(w, h - 92f - 44f) { drawGlyph(Glyph.UP, it, Color.White, 27f) }
    }
    val thin: Scene = { w, h -> words(time(), w / 2, h * .165f, 74f, Color.White); words(date(), w / 2, h * .165f + 52f, 14f, Color.White, Pens.medium) }
    val narrow: Scene = { w, h -> words(time(), w / 2, h * .20f, 82f, Color.White, Pens.narrow) }
}
