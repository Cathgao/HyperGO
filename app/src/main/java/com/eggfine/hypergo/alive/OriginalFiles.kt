package com.eggfine.hypergo.alive

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Films and character strokes that only exist inside the original packages. They are not part of
 * HyperGO; the user takes them from the firmware.
 */
object OriginalFiles {
    private const val FLOWERS = 4
    private const val CLIPS = 5
    private val flower = Regex("assets/video/mz_video_wallpaper_m2582_v([1-4])\\.mp4")
    private val clip = Regex("assets/video/aod_style_(?:[a-z]+_)?([1-5])(\\.mp4|_start\\.png)")

    /** A flower film is about 55 MB. Anything far beyond that is not one. */
    private const val LIMIT = 160L * 1024 * 1024
    private const val ALL_STROKES = 1024L * 1024

    fun flower(context: Context, variant: Int): File = File(AliveSettings.folder(context), "flower_$variant.mp4")
    internal fun clip(context: Context, style: Int): File = File(AliveSettings.folder(context), "clip_$style.mp4")
    internal fun clipStart(context: Context, style: Int): File = File(AliveSettings.folder(context), "clip_$style.png")
    internal fun strokes(context: Context): File = File(AliveSettings.folder(context), "strokes.zip")

    fun hasFlower(context: Context, variant: Int): Boolean = flower(context, variant).length() > 0L
    fun hasFlowers(context: Context): Boolean = (1..FLOWERS).all { hasFlower(context, it) }
    fun hasClips(context: Context): Boolean =
        (1..CLIPS).all { clip(context, it).length() > 0L && clipStart(context, it).length() > 0L }

    /** The wallpaper package brings the strokes of five characters along, the word package those of thousands. */
    fun hasStrokes(context: Context): Boolean = strokes(context).length() > ALL_STROKES

    /** Looks through a package or archive, also in packages inside an archive. Returns whether anything was found. */
    fun import(context: Context, source: Uri): Boolean {
        val input = context.contentResolver.openInputStream(source) ?: return false
        val folder = AliveSettings.folder(context)
        val part = File(folder, "strokes.zip.part")
        var strokes: ZipOutputStream? = null
        try {
            val found = input.use { stream ->
                search(stream.buffered(1 shl 16), 0, object : Finder {
                    override fun file(name: String, content: InputStream) = store(File(folder, name), content)
                    override fun stroke(character: String, content: InputStream) {
                        val out = strokes ?: ZipOutputStream(part.outputStream().buffered(1 shl 16)).also { strokes = it }
                        out.putNextEntry(ZipEntry(character))
                        content.copyTo(out)
                        out.closeEntry()
                    }
                })
            }
            strokes?.let {
                it.close()
                strokes = null
                // Five characters never replace the full set.
                val known = strokes(context)
                if (part.length() >= known.length()) check(part.renameTo(known)) { "rename" }
            }
            if (found) AliveSettings.of(context).change { }
            return found
        } finally {
            runCatching { strokes?.close() }
            part.delete()
        }
    }

    internal interface Finder {
        fun file(name: String, content: InputStream)
        fun stroke(character: String, content: InputStream)
    }

    internal fun search(input: InputStream, depth: Int, finder: Finder): Boolean {
        val zip = ZipInputStream(input)
        var found = false
        while (true) {
            val entry = zip.nextEntry ?: break
            val name = fileName(entry.name)
            val stroke = strokeOf(entry.name)
            when {
                name != null -> { finder.file(name, zip); found = true }
                stroke != null -> { finder.stroke(stroke, zip); found = true }
                depth < 2 && entry.name.endsWith(".apk", ignoreCase = true) ->
                    found = search(KeepOpen(zip), depth + 1, finder) || found
            }
        }
        return found
    }

    /** What a file is called here, or null when nobody needs it. */
    internal fun fileName(entry: String): String? {
        flower.matchEntire(entry)?.let { return "flower_${it.groupValues[1]}.mp4" }
        clip.matchEntire(entry)?.let { return "clip_${it.groupValues[1]}" + if (it.groupValues[2] == ".mp4") ".mp4" else ".png" }
        return null
    }

    /** The strokes of a character are in a file that is named after it. */
    internal fun strokeOf(entry: String): String? =
        entry.removePrefix("assets/").takeIf { it.length == 1 && entry.length == 8 && it[0] in '\u4e00'..'\u9fff' }

    private fun store(target: File, content: InputStream) {
        val part = File(target.path + ".part")
        try {
            part.outputStream().use { out ->
                val buffer = ByteArray(1 shl 16)
                var total = 0L
                while (true) {
                    val n = content.read(buffer)
                    if (n < 0) break
                    total += n
                    check(total <= LIMIT) { "file too large" }
                    out.write(buffer, 0, n)
                }
            }
            check(part.renameTo(target)) { "rename" }
        } finally {
            part.delete()
        }
    }

    private class KeepOpen(input: InputStream) : FilterInputStream(input) {
        override fun close() = Unit
    }
}
