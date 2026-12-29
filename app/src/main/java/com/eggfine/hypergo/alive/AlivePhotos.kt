package com.eggfine.hypergo.alive

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.net.Uri
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** The user's photos for the photo wallpaper. The home screen may have one of its own. */
object AlivePhotos {
    private const val LONGEST = 2800

    private fun file(context: Context, home: Boolean) = File(AliveSettings.folder(context), if (home) "photo_home.jpg" else "photo.jpg")

    /** The photo of the wallpaper that is not a design of the user. */
    internal fun shared(context: Context, home: Boolean): File? = file(context, home).takeIf { it.length() > 0L }

    fun has(context: Context, home: Boolean): Boolean = shared(context, home) != null

    /** Changes with the photos themselves, not with how they are shown. */
    internal fun stamp(context: Context): Long = file(context, false).lastModified() * 31 + file(context, true).lastModified()

    /** Width by height of the photo, or `null` while there is only the sample. */
    fun aspect(file: File?): Float? {
        if (file == null) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        return if (bounds.outWidth > 0 && bounds.outHeight > 0) bounds.outWidth.toFloat() / bounds.outHeight else null
    }

    /** Copies a photo, so it stays when the original is moved or deleted. */
    fun import(context: Context, source: Uri, home: Boolean) {
        import(context, source, file(context, home))
        AliveSettings.of(context).change { }
    }

    internal fun import(context: Context, source: Uri, target: File) {
        val picture = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, source)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longest = max(info.size.width, info.size.height)
            if (longest > LONGEST) {
                val part = LONGEST.toFloat() / longest
                decoder.setTargetSize((info.size.width * part).toInt().coerceAtLeast(1), (info.size.height * part).toInt().coerceAtLeast(1))
            }
        }
        val part = File(target.path + ".part")
        try {
            part.outputStream().use { check(picture.compress(Bitmap.CompressFormat.JPEG, 95, it)) { "compress" } }
            check(part.renameTo(target)) { "rename" }
        } finally {
            part.delete()
        }
    }

    fun forgetHome(context: Context) {
        file(context, true).delete()
        AliveSettings.of(context).change { }
    }

    /** The photo, made just large enough for a screen of this size. */
    internal fun load(file: File?, width: Int, height: Int): Bitmap {
        if (file == null) return sample(width, height)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return sample(width, height)
        var step = 1
        while (min(bounds.outWidth / (step * 2) / width.toFloat(), bounds.outHeight / (step * 2) / height.toFloat()) >= 1f) step *= 2
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = step }) ?: sample(width, height)
    }

    /** Three colours of a photo that is not kept. */
    internal fun colors(context: Context, source: Uri): IntArray =
        colors(ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, source)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val part = min(1f, 224f / max(info.size.width, info.size.height))
            decoder.setTargetSize((info.size.width * part).toInt().coerceAtLeast(1), (info.size.height * part).toInt().coerceAtLeast(1))
        })

    internal fun colors(photo: Bitmap): IntArray {
        val part = min(1f, 112f / max(photo.width, photo.height))
        val small = photo.scale((photo.width * part).toInt().coerceAtLeast(1), (photo.height * part).toInt().coerceAtLeast(1))
        val pixels = IntArray(small.width * small.height)
        small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
        return PhotoColors.three(pixels)
    }

    /** Hills at dusk, shown until the user chooses a photo. */
    private fun sample(width: Int, height: Int): Bitmap {
        val picture = createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(picture)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val w = width.toFloat()
        val h = height.toFloat()
        paint.shader = LinearGradient(0f, 0f, 0f, h * .75f, intArrayOf(0xFF27406E.toInt(), 0xFF7A7FB5.toInt(), 0xFFF2A98B.toInt(), 0xFFFFD9A8.toInt()),
            floatArrayOf(0f, .45f, .8f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
        paint.color = 0xFFFFF1D6.toInt()
        canvas.drawCircle(w * .68f, h * .47f, w * .11f, paint)
        val hills = intArrayOf(0xFF8F7FA8.toInt(), 0xFF5E5F92.toInt(), 0xFF35477A.toInt(), 0xFF1B2B52.toInt())
        hills.forEachIndexed { n, color ->
            val path = Path().apply {
                moveTo(0f, h)
                for (i in 0..48) {
                    val x = i / 48f
                    val y = .56f + n * .1f + .035f * sin(x * (5f + n) + n * 1.9f) + .014f * sin(x * (13f + 3 * n) + n)
                    lineTo(x * w, y * h)
                }
                lineTo(w, h)
                close()
            }
            paint.color = color
            canvas.drawPath(path, paint)
        }
        return picture
    }
}
