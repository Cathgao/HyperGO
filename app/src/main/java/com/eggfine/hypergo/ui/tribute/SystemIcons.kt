package com.eggfine.hypergo.ui.tribute

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import com.eggfine.hypergo.ui.designsystem.themeIcons
import com.eggfine.hypergo.ui.tribute.IconPens.WHITE
import com.eggfine.hypergo.ui.tribute.IconPens.across
import com.eggfine.hypergo.ui.tribute.IconPens.box
import com.eggfine.hypergo.ui.tribute.IconPens.bubble
import com.eggfine.hypergo.ui.tribute.IconPens.disc
import com.eggfine.hypergo.ui.tribute.IconPens.down
import com.eggfine.hypergo.ui.tribute.IconPens.line
import com.eggfine.hypergo.ui.tribute.IconPens.plus
import com.eggfine.hypergo.ui.tribute.IconPens.ring
import com.eggfine.hypergo.ui.tribute.IconPens.shape
import com.eggfine.hypergo.ui.tribute.IconPens.umbrella
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The apps of HyperOS that a generation of Flyme icons covers, in the order in which they are shown. */
internal enum class SystemApp(vararg val icons: String) {
    /** The dialler is a part of the contacts, so its icon goes by the name of its page. */
    PHONE("com.android.contacts.activities.TwelveKeyDialer", "com.android.contacts.TwelveKeyDialer", "com.android.phone"),
    CONTACTS("com.android.contacts"),
    MESSAGE("com.android.mms"),
    BROWSER("com.android.browser", "com.mi.globalbrowser"),
    CAMERA("com.android.camera"),
    GALLERY("com.miui.gallery"),
    SETTINGS("com.android.settings"),
    CLOCK("com.android.deskclock"),
    CALENDAR("com.android.calendar", "com.xiaomi.calendar"),
    WEATHER("com.miui.weather2"),
    NOTES("com.miui.notes"),
    CALCULATOR("com.miui.calculator"),
    FOLDER("com.android.fileexplorer", "com.mi.android.globalFileexplorer", "com.android.documentsui"),
    RECORDER("com.android.soundrecorder"),
    MAIL("com.android.email"),
    MUSIC("com.miui.player", "com.android.music"),
    VIDEO("com.miui.video", "com.miui.videoplayer"),
    THEME("com.miui.themestore", "com.android.thememanager"),
    STORE("com.xiaomi.market"),
    SAFE("com.miui.securitymanager", "com.miui.securitycenter"),
    GAME("com.xiaomi.gamecenter"),
    NEWS("com.miui.newhome", "com.yidian.xiaomi"),
    COMPASS("com.miui.compass"),
    SCANNER("com.xiaomi.scanner", "com.miui.barcodescanner"),
    REMOTE("com.duokan.phone.remotecontroller"),
    DOWNLOAD("com.android.providers.downloads.ui"),
    UPDATE("com.android.updater"),
    SCREEN("com.miui.screenrecorder"),
    ASSISTANT("com.miui.voiceassistProxy", "com.miui.voiceassist"),
    SMART("com.xiaomi.smarthome"),
    CLOUD("com.miui.cloudservice", "com.miui.micloudsync"),
    WALLET("com.mipay.wallet"),
    FIND("com.xiaomi.finddevice", "com.miui.findmy"),
    RADIO("com.miui.fmradio"),
    MOVE("com.miui.huanji"),
    SHOP("com.xiaomi.shop"),
    CLUB("com.xiaomi.vipaccount"),
    CARE("com.miui.miservice"),
    SIM("com.miui.virtualsim");

    /** The names of these icons in [AgeIcons]. */
    val key = name.lowercase()
}

/** The generations whose icons can take the place of those of HyperOS. */
internal enum class IconAge(val number: Int, val year: Int, val era: Era, val wallpaper: String?) {
    ONE(1, 2012, Eras.one, null),
    TWO(2, 2012, Eras.two, null),
    THREE(3, 2013, Eras.three, null),
    FOUR(4, 2014, Eras.four, null),
    FIVE(5, 2015, Eras.five, null),
    SIX(6, 2016, Eras.six, null),
    SEVEN(7, 2018, Eras.seven, null),
    EIGHT(8, 2019, Eras.eight, "bubble_1"),
    TWELVE(12, 2025, Eras.nine, "music_1");

    val title get() = "Flyme $number"

    companion object {
        fun of(number: Int?) = entries.firstOrNull { it.number == number }
    }
}

/**
 * One icon for every [SystemApp] of every generation. Nearly all of them are the originals, from [AgeIcons] or for
 * Flyme 12 from its own firmware. The few apps that Flyme never had are drawn here in the manner of the generation.
 */
internal object SystemIcons {
    /** The outline of all icons of Flyme 12, `config_icon_mask` in its framework. */
    private const val FLYME = "M 0 23.81 C 0 14.48 2.24 9.48 5.86 5.86 C 9.48 2.24 14.48 0 23.81 0 L 76.19 0 C 85.52 0 90.52 2.24 94.14 5.86 " +
        "C 97.76 9.48 100 14.48 100 23.81 L 100 76.19 C 100 85.52 97.76 90.52 94.14 94.14 C 90.52 97.76 85.52 100 76.19 100 L 23.81 100 " +
        "C 14.48 100 9.48 97.76 5.86 94.14 C 2.24 90.52 0 85.52 0 76.19 L 0 23.81 Z"
    /** The outline of HyperOS, from its default icon package. */
    private const val HYPER = "M 0 42.7 C 0 27.7 0 20.3 2.9 14.6 C 5.5 9.5 9.5 5.5 14.6 2.9 C 20.3 0 27.7 0 42.7 0 L 57.3 0 C 72.3 0 79.7 0 85.4 2.9 " +
        "C 90.5 5.5 94.5 9.5 97.1 14.6 C 100 20.3 100 27.7 100 42.7 V 57.3 C 100 72.3 100 79.7 97.1 85.4 C 94.5 90.5 90.5 94.5 85.4 97.1 " +
        "C 79.7 100 72.3 100 57.3 100 H 42.7 C 27.7 100 20.3 100 14.6 97.1 C 9.5 94.5 5.5 90.5 2.9 85.4 C 0 79.7 0 72.3 0 57.3 L 0 42.7 Z"

    /**
     * The home screen of HyperOS has one outline for all icons. It cuts those of other apps with it, and draws a light
     * along it on every icon, so whatever does not follow it looks cut or doubled. With [all] it is the outline of the
     * generation, as Flyme cut every icon alike, or else the one of HyperOS.
     */
    fun outline(age: IconAge, all: Boolean): String = when {
        !all -> HYPER
        age == IconAge.TWELVE -> FLYME
        else -> {
            val r = age.era.corner * 100
            // As far from the corner as the handles of a quarter of a circle are.
            val k = r * .4477f
            fun f(v: Float) = "%.2f".format(Locale.ROOT, v)
            "M 0 ${f(r)} C 0 ${f(k)} ${f(k)} 0 ${f(r)} 0 L ${f(100 - r)} 0 C ${f(100 - k)} 0 100 ${f(k)} 100 ${f(r)} L 100 ${f(100 - r)} " +
                "C 100 ${f(100 - k)} ${f(100 - k)} 100 ${f(100 - r)} 100 L ${f(r)} 100 C ${f(k)} 100 0 ${f(100 - k)} 0 ${f(100 - r)} Z"
        }
    }

    fun path(outline: String): Path = PathParser().parsePathString(outline).toPath()

    /** Whether the icon covers everything within the outline. */
    fun fills(age: IconAge, app: SystemApp): Boolean = when {
        age == IconAge.TWELVE -> true
        app == SystemApp.CALENDAR -> age >= IconAge.THREE
        else -> AgeIcons.find(age.number, app.key)?.let(AgeIcons::fills) ?: (age >= IconAge.THREE && !plate(app).second)
    }

    /** The apps of Flyme 12 that do the same. */
    val originals: Map<SystemApp, String> = mapOf(
        SystemApp.PHONE to "com.android.dialer", SystemApp.MESSAGE to "com.android.mms", SystemApp.BROWSER to "com.android.browser",
        SystemApp.CAMERA to "com.meizu.media.camera", SystemApp.GALLERY to "com.meizu.media.gallery", SystemApp.SETTINGS to "com.android.settings",
        SystemApp.CLOCK to "com.android.alarmclock", SystemApp.WEATHER to "com.meizu.flyme.weather", SystemApp.NOTES to "com.meizu.notepaper",
        SystemApp.CALCULATOR to "com.meizu.flyme.calculator", SystemApp.FOLDER to "com.meizu.filemanager", SystemApp.RECORDER to "com.android.soundrecorder",
        SystemApp.MAIL to "com.android.email", SystemApp.MUSIC to "com.meizu.media.music", SystemApp.VIDEO to "com.meizu.media.video",
        SystemApp.THEME to "com.meizu.customizecenter", SystemApp.STORE to "com.meizu.mstore", SystemApp.SAFE to "com.meizu.safe",
        SystemApp.GAME to "com.meizu.flyme.gamecenter", SystemApp.NEWS to "com.meizu.media.reader", SystemApp.SCANNER to "com.flyme.scanner",
        SystemApp.DOWNLOAD to "com.android.providers.downloads.ui", SystemApp.UPDATE to "com.meizu.flyme.update", SystemApp.ASSISTANT to "com.meizu.voiceassistant",
        SystemApp.SMART to "com.xiaomi.smarthome", SystemApp.WALLET to "com.meizu.mznfcpay", SystemApp.FIND to "com.meizu.flyme.find",
        SystemApp.MOVE to "com.meizu.datamigration", SystemApp.SHOP to "com.flyme.meizu.store", SystemApp.CLUB to "com.meizu.flyme.flymebbs",
        SystemApp.CARE to "com.meizu.mcare", SystemApp.SIM to "com.redteamobile.virtual.softsim"
    )

    /** What lies in the bundled icons of Flyme 12. */
    class Firmware(private val files: Map<String, ByteArray>) {
        private val pictures = HashMap<String, ImageBitmap?>()

        fun picture(name: String): ImageBitmap? = pictures.getOrPut(name) {
            files[name]?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.asImageBitmap()
        }

        companion object {
            fun load(context: Context) = Firmware(themeIcons(context, originals.values.toSet() + List(10) { "calendar_$it" }))
        }
    }

    /** The calendar of this generation, whose date has to follow the days. Flyme 1 had none. */
    fun leaf(age: IconAge, firmware: Firmware?): Leaf? = if (age == IconAge.TWELVE) leaf12(firmware) else AgeIcons.leaf(age.number)

    /** Not cut to the outline yet. Only Flyme 12 needs its [firmware]. */
    fun art(age: IconAge, app: SystemApp, firmware: Firmware?): Art {
        if (app == SystemApp.CALENDAR) leaf(age, firmware)?.let { return it.art() }
        if (age == IconAge.TWELVE) originals[app]?.let { name -> firmware?.picture(name)?.let { return { picture(it) } } }
        else AgeIcons.find(age.number, app.key)?.let { return AgeIcons.art(it) }
        return { sign(age, app) }
    }

    /** `CalendarDrawable` of Flyme, with the numerals of its framework. Its page fills 192 of 216 pixels. */
    private fun leaf12(firmware: Firmware?) = Leaf({ drawRect(Color(0xFFF7F7F7), Offset.Zero, Size(100f, 100f)) }, Leaf.Week(21.4f, 21.4f, Color(0xFFF74244))) { day ->
        val digits = day.toString().map { firmware?.picture("calendar_$it") }
        val wide = 216f * 38f / 162f / 1.92f
        val high = 216f * 87f / 162f / 1.92f
        var x = 50f - wide * digits.size / 2
        for (digit in digits) {
            digit?.let { picture(it, x, (216f * .406f - 12f) / 1.92f, wide, high) }
            x += wide
        }
        if (digits.any { it == null }) label(day.toString(), 50f, 70f, 46f, Color(0xFF1C1C1E), Pens.medium)
    }

    // ---- Plates ----

    /** What a sign is drawn with: white on a plate, blue light on dials like the clock of Flyme 2, frosted glass in Flyme 12. */
    private class Tint(val ink: Color, val soft: Color, val hole: Color)

    private fun Color.light(by: Float) = lerp(this, Color.White, by)

    private fun DrawScope.plate(age: IconAge, round: Boolean, c: Color): Tint {
        when (age) {
            IconAge.ONE, IconAge.TWO -> {
                disc(51f, 53f, 46f, Color(0x33000000))
                disc(50f, 50f, 46f, down(Color(0xFFF4F6F8), Color(0xFFA9AEB6)))
                disc(50f, 50f, 40f, Brush.radialGradient(listOf(Color(0xFF3A3E46), Color(0xFF0B0C0F)), Offset(50f, 34f), 60f))
                return Tint(Color(0xFF4C9EFA), Color(0xFF2A62B4), Color(0xFF16181D))
            }
            IconAge.THREE, IconAge.FOUR -> if (round) disc(50f, 50f, 50f, c) else box(0f, 0f, 100f, 100f, c)
            IconAge.FIVE -> if (round) disc(50f, 50f, 50f, across(c.light(.10f), c)) else box(0f, 0f, 100f, 100f, across(c.light(.10f), c))
            IconAge.SIX -> if (round) { disc(50f, 50f, 50f, c); disc(50f, 50f, 38f, c.light(.16f)) } else { box(0f, 0f, 100f, 100f, c); box(0f, 0f, 100f, 50f, c.light(.10f)) }
            IconAge.SEVEN -> if (round) disc(50f, 50f, 50f, across(c.light(.32f), c)) else box(0f, 0f, 100f, 100f, across(c.light(.32f), c))
            IconAge.EIGHT -> if (round) disc(50f, 50f, 50f, across(c.light(.42f), c.light(.08f))) else box(0f, 0f, 100f, 100f, across(c.light(.42f), c.light(.08f)))
            IconAge.TWELVE -> { drawRect(down(c.light(.16f), c), Offset.Zero, Size(100f, 100f)); return Tint(Color(0xF2FFFFFF), Color(0x99FFFFFF), c) }
        }
        return Tint(WHITE, WHITE.copy(.6f), c)
    }

    /** The colour of the plate, and whether it is a round one. */
    private fun plate(app: SystemApp): Pair<Long, Boolean> = when (app) {
        SystemApp.CONTACTS -> 0xFFF39A2B to true
        SystemApp.WEATHER -> 0xFF3B9DEB to false
        SystemApp.SAFE -> 0xFF18B684 to true
        SystemApp.GAME -> 0xFFF2672A to true
        SystemApp.NEWS -> 0xFFE5484A to false
        SystemApp.COMPASS -> 0xFF34373D to true
        SystemApp.SCANNER -> 0xFF22304F to false
        SystemApp.REMOTE -> 0xFF23A99C to false
        SystemApp.UPDATE -> 0xFF2F8DF0 to true
        SystemApp.SCREEN -> 0xFF454B57 to false
        SystemApp.ASSISTANT -> 0xFF7A5CF0 to true
        SystemApp.SMART -> 0xFF3FB984 to true
        SystemApp.CLOUD -> 0xFF4BA6F2 to true
        SystemApp.WALLET -> 0xFF3557C9 to false
        SystemApp.FIND -> 0xFF178A5C to true
        SystemApp.RADIO -> 0xFFE0559A to true
        SystemApp.MOVE -> 0xFF2F8DF0 to true
        SystemApp.SHOP -> 0xFFE8392F to false
        SystemApp.CLUB -> 0xFFEB4A3C to true
        SystemApp.CARE -> 0xFFE8564D to true
        SystemApp.SIM -> 0xFF2A9BE6 to true
        else -> error("$app has an original")
    }

    // ---- Signs ----

    private fun DrawScope.path(c: Color, w: Float, vararg p: Float) = drawPath(Path().apply {
        moveTo(p[0], p[1]); for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1])
    }, c, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
    private fun DrawScope.arc(x: Float, y: Float, r: Float, from: Float, sweep: Float, c: Color, w: Float) =
        drawArc(c, from, sweep, false, Offset(x - r, y - r), Size(2 * r, 2 * r), style = Stroke(w, cap = StrokeCap.Round))
    private fun DrawScope.frame(x: Float, y: Float, w: Float, h: Float, r: Float, c: Color, line: Float) =
        drawRoundRect(c, Offset(x, y), Size(w, h), CornerRadius(r), style = Stroke(line))
    private fun DrawScope.cloud(x: Float, y: Float, s: Float, c: Color) = drawPath(Path().apply {
        fun round(cx: Float, cy: Float, r: Float) = addOval(Rect(Offset(x + cx * s, y + cy * s), r * s))
        round(-16f, 5f, 11f); round(1f, -4f, 16f); round(17f, 6f, 10f)
        addRoundRect(RoundRect(Rect(x - 16f * s, y - 2f * s, x + 17f * s, y + 16f * s), CornerRadius(4f * s)))
    }, c)
    private fun heart(x: Float, y: Float, s: Float) = Path().apply {
        moveTo(x, y + 21f * s)
        cubicTo(x - 27f * s, y + 3f * s, x - 27f * s, y - 9f * s, x - 21f * s, y - 16f * s); cubicTo(x - 14f * s, y - 23f * s, x - 4f * s, y - 20f * s, x, y - 11f * s)
        cubicTo(x + 4f * s, y - 20f * s, x + 14f * s, y - 23f * s, x + 21f * s, y - 16f * s); cubicTo(x + 27f * s, y - 9f * s, x + 27f * s, y + 3f * s, x, y + 21f * s); close()
    }

    private fun DrawScope.sign(age: IconAge, app: SystemApp) {
        val (color, round) = plate(app)
        val t = plate(age, round, Color(color))
        // A dial has less room than a plate.
        val size = if (age <= IconAge.TWO) .80f else 1f
        withTransform({ scale(size, size, Offset(50f, 50f)) }) { sign(age, app, t) }
    }

    private fun DrawScope.sign(age: IconAge, app: SystemApp, t: Tint) {
        when (app) {
            SystemApp.CONTACTS -> {
                disc(50f, 37f, 13f, t.ink)
                drawPath(Path().apply { moveTo(26f, 74f); cubicTo(26f, 60f, 36f, 54f, 50f, 54f); cubicTo(64f, 54f, 74f, 60f, 74f, 74f); close() }, t.ink)
            }
            SystemApp.WEATHER -> {
                disc(63f, 38f, 13.5f, if (age <= IconAge.TWO) Color(0xFFF2B53A) else Color(0xFFFFD25A)); cloud(48f, 55f, 1f, t.ink.copy(1f))
            }
            SystemApp.SAFE -> umbrella(t.ink)
            SystemApp.GAME -> { box(22f, 36f, 56f, 30f, t.ink, 15f); plus(37f, 51f, 6f, t.hole, 4f); disc(60f, 47f, 3.4f, t.hole); disc(67f, 55f, 3.4f, t.hole) }
            SystemApp.NEWS -> { box(26f, 26f, 48f, 48f, t.ink, 3f); box(32f, 33f, 17f, 16f, t.hole); for (y in listOf(36f, 46f)) line(54f, y, 68f, y, t.hole, 3.4f); for (y in listOf(57f, 66f)) line(32f, y, 68f, y, t.hole, 3.4f) }
            SystemApp.COMPASS -> {
                for (i in 0 until 24) { val a = i * PI / 12; val from = if (i % 6 == 0) 27f else 31f
                    line(50f + from * cos(a).toFloat(), 50f + from * sin(a).toFloat(), 50f + 36f * cos(a).toFloat(), 50f + 36f * sin(a).toFloat(), if (i % 6 == 0) t.ink else t.soft, 2.4f) }
                withTransform({ rotate(38f, Offset(50f, 50f)) }) { shape(Color(0xFFF0443E), 50f, 26f, 57.5f, 50f, 42.5f, 50f); shape(t.ink, 50f, 74f, 57.5f, 50f, 42.5f, 50f) }
                disc(50f, 50f, 3f, t.hole)
            }
            SystemApp.SCANNER -> {
                for ((x, y) in listOf(1f to 1f, -1f to 1f, 1f to -1f, -1f to -1f)) path(t.ink, 4.6f, 50f - 24f * x, 50f - 11f * y, 50f - 24f * x, 50f - 24f * y, 50f - 11f * x, 50f - 24f * y)
                line(22f, 50f, 78f, 50f, Color(0xFF3DE28C), 4f, StrokeCap.Round)
            }
            SystemApp.REMOTE -> {
                box(37f, 20f, 26f, 60f, t.ink, 7f); disc(50f, 35f, 7.5f, t.hole); disc(50f, 35f, 3f, t.ink)
                for (y in listOf(51f, 60f, 69f)) for (x in listOf(44.5f, 55.5f)) disc(x, y, 2.5f, t.hole)
            }
            SystemApp.UPDATE -> { arc(50f, 50f, 26f, -50f, 280f, t.ink, 5f); shape(t.ink, 59f, 20f, 76f, 27f, 62f, 39f); path(t.ink, 5.4f, 50f, 64f, 50f, 40f); path(t.ink, 5.4f, 40.5f, 49f, 50f, 39f, 59.5f, 49f) }
            SystemApp.SCREEN -> { frame(32f, 21f, 36f, 58f, 6f, t.ink, 4.6f); disc(50f, 50f, 10f, Color(0xFFF0443E)); ring(50f, 50f, 10f, t.ink, 2.6f) }
            SystemApp.ASSISTANT -> { box(41f, 22f, 18f, 33f, t.ink, 9f); arc(50f, 46f, 18f, 0f, 180f, t.ink, 4.6f); line(50f, 64f, 50f, 75f, t.ink, 4.6f); line(39f, 76f, 61f, 76f, t.ink, 4.6f, StrokeCap.Round) }
            SystemApp.SMART -> { shape(t.ink, 50f, 22f, 78f, 47f, 70f, 47f, 70f, 73f, 30f, 73f, 30f, 47f, 22f, 47f); disc(50f, 66f, 3.4f, t.hole); arc(50f, 66f, 9f, -140f, 100f, t.hole, 3.4f); arc(50f, 66f, 16f, -140f, 100f, t.hole, 3.4f) }
            SystemApp.CLOUD -> cloud(50f, 47f, 1.22f, t.ink)
            SystemApp.WALLET -> { box(26f, 27f, 48f, 20f, t.soft, 4f); box(22f, 37f, 56f, 37f, t.ink, 5f); box(60f, 50f, 18f, 11f, t.hole, 5.5f); disc(66f, 55.5f, 2.6f, t.ink) }
            SystemApp.FIND -> { for (r in listOf(16f, 28f)) ring(50f, 50f, r, t.soft, 2.6f); drawArc(t.ink.copy(.45f), -90f, 62f, true, Offset(20f, 20f), Size(60f, 60f)); line(50f, 50f, 76.5f, 35.9f, t.ink, 3.4f, StrokeCap.Round); disc(50f, 50f, 5f, t.ink) }
            SystemApp.RADIO -> { disc(50f, 50f, 7f, t.ink); for (r in listOf(17f, 28f)) { arc(50f, 50f, r, -42f, 84f, t.ink, 4.6f); arc(50f, 50f, r, 138f, 84f, t.ink, 4.6f) } }
            SystemApp.MOVE -> { path(t.ink, 5.4f, 27f, 41f, 72f, 41f); path(t.ink, 5.4f, 60f, 29f, 72f, 41f); path(t.ink, 5.4f, 73f, 59f, 28f, 59f); path(t.ink, 5.4f, 40f, 71f, 28f, 59f) }
            SystemApp.SHOP -> { shape(t.ink, 28f, 38f, 72f, 38f, 76f, 77f, 24f, 77f); arc(50f, 38f, 12f, 180f, 180f, t.ink, 4f); arc(50f, 49f, 11f, 15f, 150f, t.hole, 4f) }
            SystemApp.CLUB -> { drawPath(bubble(24f, 27f, 52f, 36f, 11f, 7f), t.ink); for (x in listOf(38f, 50f, 62f)) disc(x, 45f, 3.8f, t.hole) }
            SystemApp.SIM -> {
                ring(50f, 50f, 26f, t.ink, 4.4f); line(24f, 50f, 76f, 50f, t.ink, 4f)
                drawOval(t.ink, Offset(38f, 24f), Size(24f, 52f), style = Stroke(4f))
            }
            SystemApp.CARE -> drawPath(heart(50f, 51f, 1.12f), t.ink)
            else -> Unit
        }
    }
}
