package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.graphics.BitmapFactory
import android.os.Handler
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.PrefKeys
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

/** The file with the icons that Flyme's designers drew for the status bar. Nothing here knows Android. */
internal object GlyphPack {
    /** Which app gets which picture: a package and a name in each line. */
    private const val TABLE = "packages.txt"
    private const val MOST = 1 shl 17
    private val NAME = Regex("""[0-9a-z_]+\.(png|txt)""")

    /** The picture for each package. Empty where it is not the file that it should be. */
    fun unpack(data: ByteArray): Map<String, ByteArray> {
        val files = HashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(data)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!NAME.matches(entry.name)) return emptyMap()
                val file = zip.readNBytes(MOST + 1)
                if (file.size > MOST) return emptyMap()
                files[entry.name] = file
            }
        }
        val table = files[TABLE]?.decodeToString() ?: return emptyMap()
        val pictures = HashMap<String, ByteArray>()
        for (line in table.lineSequence()) {
            if (line.isEmpty()) continue
            val name = line.substringAfter(' ', "")
            pictures[line.substringBefore(' ')] = files["$name.png"] ?: return emptyMap()
        }
        return pictures
    }

    fun pictureOf(file: ByteArray): GlyphPicture? {
        val bitmap = BitmapFactory.decodeByteArray(file, 0, file.size) ?: return null
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return GlyphPicture(bitmap.width, bitmap.height, pixels).also { bitmap.recycle() }
    }
}

/**
 * Hands out what is in the [GlyphPack]. It does not come with HyperGO: the user fetches it, which may be at any time, so
 * this looks again now and then until it is there, and calls [arrived]. Everything happens on [worker].
 */
internal class FlymeDrawings(
    private val config: HookConfigStore,
    private val worker: () -> Handler,
    private val isWanted: () -> Boolean,
    private val arrived: () -> Unit
) {
    private var pictures: Map<String, ByteArray> = emptyMap()
    private var pause = FIRST_PAUSE_MS
    private val search = Runnable(::find)

    @Volatile
    var areHere = false
        private set

    /** The one for [packageName], or null when Flyme has none. */
    fun of(packageName: String): GlyphPicture? = pictures[packageName]?.let(GlyphPack::pictureOf)

    fun look() {
        if (areHere) return
        worker().run {
            removeCallbacks(search)
            post { pause = FIRST_PAUSE_MS }
            post(search)
        }
    }

    private fun find() {
        if (areHere || !isWanted()) return
        pictures = runCatching { config.readRemoteFileBytes(PrefKeys.REMOTE_FILE_GLYPHS)?.let(GlyphPack::unpack) }.getOrNull().orEmpty()
        areHere = pictures.isNotEmpty()
        if (areHere) return arrived()
        worker().postDelayed(search, pause)
        pause = (pause * 2).coerceAtMost(LAST_PAUSE_MS)
    }

    private companion object {
        const val FIRST_PAUSE_MS = 3_000L
        const val LAST_PAUSE_MS = 300_000L
    }
}
