package com.eggfine.hypergo.hook.rules.systemui.notifcc

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.PrefKeys
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.nio.ByteBuffer
import java.util.zip.InflaterInputStream
import java.util.zip.ZipInputStream
import kotlin.concurrent.thread

/**
 * The pictures, films and fonts of Flyme's control centre. They do not come with HyperGO: the user fetches them, and the app
 * hands them on as one file. Until then the pictures of HyperOS and those that the module draws are shown.
 */
internal class FlymeGlyphs(private val config: HookConfigStore, private val arrived: () -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var files: Map<String, ByteArray> = emptyMap()
    private val stills = HashMap<String, Bitmap?>()
    private val fonts = HashMap<String, Typeface?>()
    private var lookedAt = Long.MIN_VALUE / 2
    private var isLooking = false

    val areHere: Boolean get() = files.isNotEmpty()

    /** On the main thread. The file may come at any time, so this is asked whenever the panel opens. */
    fun look() {
        val now = SystemClock.uptimeMillis()
        if (areHere || isLooking || now - lookedAt < PAUSE_MS) return
        lookedAt = now
        isLooking = true
        thread(name = "HyperGO-glyphs", priority = Thread.MIN_PRIORITY) {
            val found = runCatching { config.readRemoteFileBytes(PrefKeys.REMOTE_FILE_PANEL)?.let(FlymeFiles::unpack) }.getOrNull().orEmpty()
            main.post {
                isLooking = false
                if (found.isEmpty()) return@post
                files = found
                arrived()
            }
        }
    }

    fun has(name: String) = "$name.png" in files

    /** White with alpha, to be tinted. */
    fun still(context: Context, name: String): Drawable? {
        val data = files["$name.png"] ?: return null
        val picture = stills.getOrPut(name) { BitmapFactory.decodeByteArray(data, 0, data.size) } ?: return null
        return BitmapDrawable(context.resources, picture)
    }

    fun film(name: String): FlymeFilm? = files["$name.a8"]?.let { runCatching { FlymeFilm(FilmReader(it)) }.getOrNull() }

    fun font(name: String): Typeface? {
        val data = files["$name.ttf"] ?: return null
        return fonts.getOrPut(name) {
            runCatching {
                val buffer = ByteBuffer.allocateDirect(data.size).put(data).apply { flip() }
                Typeface.CustomFallbackBuilder(FontFamily.Builder(Font.Builder(buffer).build()).build()).setSystemFallback("sans-serif").build()
            }.getOrNull()
        }
    }

    private companion object {
        const val PAUSE_MS = 3000L
    }
}

/** What belongs to what. Nothing here knows Android. */
internal object FlymeFiles {
    private const val MOST = 1 shl 20
    private val NAME = Regex("""[0-9a-z_]+\.(png|a8|ttf)""")

    /** Empty where it is not the file that it should be. */
    fun unpack(data: ByteArray): Map<String, ByteArray> {
        val found = HashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(data)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!NAME.matches(entry.name)) return emptyMap()
                val file = zip.readNBytes(MOST + 1)
                if (file.size > MOST) return emptyMap()
                found[entry.name] = file
            }
        }
        return if ("wifi.png" in found) found else emptyMap()
    }

    /** Flyme's name for a tile of HyperOS, null where Flyme has nothing like it. */
    fun nameOf(spec: String): String? = when (spec) {
        "wifi", "airplane", "autobrightness", "rotation", "hotspot", "flashlight", "screenshot", "nfc", "vpn", "cast" -> spec
        "cell" -> "mobile"
        "bt" -> "bluetooth"
        "quietmode" -> "dnd"
        "gps", "location" -> "location"
        "batterysaver", "powersaver" -> "battery"
        "night" -> "dark"
        "papermode" -> "night"
        "mute" -> "bell"
        "vibrate" -> "shake"
        "screenrecord" -> "screenrecord"
        else -> when {
            !spec.startsWith("custom(") -> null
            "mishare" in spec -> "share"
            "screenrecorder" in spec -> "screenrecord"
            "com.milink.service/" in spec -> "cast"
            "calculator" in spec -> "calculator"
            "soundrecorder" in spec -> "recorder"
            else -> null
        }
    }

    /** Pictures that have more empty room around them get a larger field, so that all look alike. In dp. */
    fun field(name: String): Pair<Float, Float> = when (name) {
        "flashlight" -> 24f to 34f
        "location", "autobrightness", "bell", "shake", "mute", "rotation", "hotspot", "battery", "dark", "night", "share" -> 30f to 30f
        "cast" -> 22f to 18f
        else -> 24f to 24f
    }
}

/** Reads the frames one after the other. Each one is stored as its difference from the one before. */
internal class FilmReader(data: ByteArray) {
    private val head = DataInputStream(ByteArrayInputStream(data))
    val width = head.readUnsignedShort()
    val height = head.readUnsignedShort()
    val count = head.readUnsignedShort()

    /** Some have their own shades of grey, which show how one state turns into the other. The others are only shapes. */
    val hasInk = head.readUnsignedByte() == 2
    private val body = DataInputStream(InflaterInputStream(head))
    val alpha = ByteArray(width * height)
    val ink = if (hasInk) ByteArray(width * height) else null
    private val change = ByteArray(width * height)

    var at = -1
        private set

    init {
        require(width in 1..512 && height in 1..512 && count in 1..600) { "film $width x $height x $count" }
    }

    /** False at the end. */
    fun next(): Boolean {
        if (at + 1 >= count) return false
        add(alpha)
        ink?.let(::add)
        at++
        return true
    }

    private fun add(plane: ByteArray) {
        body.readFully(change)
        for (i in plane.indices) plane[i] = (plane[i] + change[i]).toByte()
    }
}

/** One of Flyme's films, 60 pictures in a second. */
internal class FlymeFilm(private val reader: FilmReader) {
    private val pixels = IntArray(reader.width * reader.height)
    private val picture = Bitmap.createBitmap(reader.width, reader.height, Bitmap.Config.ARGB_8888)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val place = RectF()
    private var tint = 0

    val count get() = reader.count

    /** Draws the picture that belongs to [millis] after the start. False once it is over. */
    fun draw(canvas: Canvas, millis: Long, x: Float, y: Float, high: Float, color: Int): Boolean {
        val wanted = (millis * 60 / 1000).toInt()
        if (wanted >= reader.count) return false
        show(wanted)
        draw(canvas, x, y, high, color)
        return true
    }

    /** Only forwards. */
    fun show(frame: Int) {
        var isNew = false
        while (reader.at < frame && reader.next()) isNew = true
        if (!isNew) return
        val ink = reader.ink
        for (i in pixels.indices) {
            val shade = if (ink == null) 0xFF else ink[i].toInt() and 0xFF
            pixels[i] = (reader.alpha[i].toInt() and 0xFF shl 24) or shade * 0x010101
        }
        picture.setPixels(pixels, 0, reader.width, 0, 0, reader.width, reader.height)
    }

    /** Every picture for itself, as white shapes. */
    fun all(): List<Bitmap> = List(reader.count) { frame ->
        show(frame)
        picture.extractAlpha()
    }

    /** With its middle at [x] and [y]. */
    fun draw(canvas: Canvas, x: Float, y: Float, high: Float, color: Int) {
        if (!reader.hasInk && (color != tint || paint.colorFilter == null)) {
            tint = color
            paint.colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
        }
        val wide = high * reader.width / reader.height
        place.set(x - wide / 2, y - high / 2, x + wide / 2, y + high / 2)
        canvas.drawBitmap(picture, null, place, paint)
    }
}
