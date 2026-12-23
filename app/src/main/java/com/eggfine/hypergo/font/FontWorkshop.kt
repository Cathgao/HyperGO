package com.eggfine.hypergo.font

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.net.Uri
import android.os.Process
import android.util.Xml
import androidx.core.content.edit
import com.eggfine.hypergo.data.DiagnosticTools
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.OutputStream
import java.io.StringWriter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** A font the user imported into the theme manager, not one from the store. */
class ThemeFont(val id: String, val title: String, val sizeBytes: Long)

/** Files of the font workshop: the font being worked on, its settings, and what is made from it. */
object FontWorkshop {

    /** Any larger and the app could run out of memory. */
    private const val MAX_FONT_BYTES = 80L * 1024 * 1024

    private const val PREFS = "font_workshop"
    private const val KEY_TITLE = "title"
    private const val KEY_SCALE = "scale"
    private const val KEY_OFFSET = "offset"
    private const val KEY_WEIGHT = "weight"
    private const val KEY_SYSTEM_LINE_HEIGHT = "system_line_height"

    private fun folder(context: Context) = File(context.filesDir, "font_workshop").apply { mkdirs() }
    private fun source(context: Context) = File(folder(context), "source")
    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** The font from last time. */
    suspend fun open(context: Context): FontFile? = withContext(Dispatchers.IO) {
        val file = source(context)
        if (file.exists()) runCatching { FontFile.parse(file.readBytes()) }.getOrNull() else null
    }

    fun adjust(context: Context): FontAdjust = prefs(context).run {
        FontAdjust(
            scale = getFloat(KEY_SCALE, 1f),
            offset = getFloat(KEY_OFFSET, 0f),
            weight = getInt(KEY_WEIGHT, 0),
            systemLineHeight = getBoolean(KEY_SYSTEM_LINE_HEIGHT, true)
        )
    }

    fun title(context: Context): String = prefs(context).getString(KEY_TITLE, null).orEmpty()

    fun save(context: Context, adjust: FontAdjust, title: String) = prefs(context).edit {
        putString(KEY_TITLE, title)
        putFloat(KEY_SCALE, adjust.scale)
        putFloat(KEY_OFFSET, adjust.offset)
        putInt(KEY_WEIGHT, adjust.weight)
        putBoolean(KEY_SYSTEM_LINE_HEIGHT, adjust.systemLineHeight)
    }

    /** @throws FontFormatException when the file is not a usable font */
    suspend fun import(context: Context, uri: Uri): FontFile = withContext(Dispatchers.IO) {
        val next = File(folder(context), "source.new")
        context.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input)
            next.outputStream().use { input.copyTo(it) }
        }
        accept(context, next)
    }

    private fun accept(context: Context, next: File): FontFile {
        try {
            if (next.length() > MAX_FONT_BYTES) throw FontFormatException("too large")
            val font = FontFile.parse(next.readBytes())
            // Android has the last word on whether it can draw with it
            Typeface.Builder(next).build() ?: throw FontFormatException("rejected by Android")
            next.renameTo(source(context))
            return font
        } finally {
            next.delete()
        }
    }

    // region Fonts in the theme manager

    private const val THEME_DATA = "/data/media/0/Android/data/com.android.thememanager/files/MIUI/theme/.data"
    private const val FONT_MARK = "__HYPERGO_FONT__"
    private const val STORE_MARK = "__HYPERGO_STORE__"
    private val SAFE_ID = Regex("[A-Za-z0-9_-]+")

    /**
     * Fonts that were imported from a file. Those from the store have an online id, belong to a theme that
     * has one, or come with a rights file; they are not offered. `null` when there is no root access.
     */
    suspend fun themeFonts(): List<ThemeFont>? = withContext(Dispatchers.IO) {
        val command = """
            cd $THEME_DATA/meta 2>/dev/null || exit 0
            for f in ${'$'}(grep -L '"onlineId": null' theme/*.mrm 2>/dev/null); do echo "$STORE_MARK${'$'}f"; done
            for f in ${'$'}(grep -l '"onlineId": null' fonts/*.mrm 2>/dev/null); do
            id=${'$'}{f##*/}; id=${'$'}{id%.mrm}
            [ -s "../content/fonts/${'$'}id.mrc" ] || continue
            ls ../rights/fonts/ ../rights/theme/ 2>/dev/null | grep -qF "${'$'}id" && continue
            echo "$FONT_MARK${'$'}id ${'$'}(stat -c %s "../content/fonts/${'$'}id.mrc")"; cat "${'$'}f"; echo
            done
        """.trimIndent()
        val result = DiagnosticTools.executeShell(command, useRoot = true, timeoutSec = 15)
        if (result.exitCode != 0) return@withContext null
        val storeThemes = Regex("$STORE_MARK\\S*?([A-Za-z0-9_-]+)\\.mrm").findAll(result.output).map { it.groupValues[1] }.toSet()
        result.output.split(FONT_MARK).drop(1).mapNotNull { block ->
            val (id, size) = block.lineSequence().first().trim().split(' ').takeIf { it.size == 2 } ?: return@mapNotNull null
            val meta = runCatching { JSONObject(block.substringAfter('\n')) }.getOrNull() ?: return@mapNotNull null
            val parents = meta.optJSONArray("parentResources")
            val fromStore = !meta.isNull("productId") ||
                (0 until (parents?.length() ?: 0)).any { parents?.optJSONObject(it)?.optString("localId") in storeThemes }
            if (fromStore || !SAFE_ID.matches(id)) return@mapNotNull null
            val titles = meta.optJSONObject("titles")
            val title = titles?.optString("zh_CN")?.ifBlank { null } ?: titles?.optString("fallback")?.ifBlank { null } ?: id
            ThemeFont(id, title, size.toLongOrNull() ?: 0L)
        }.sortedBy { it.title }
    }

    suspend fun import(context: Context, font: ThemeFont): FontFile = withContext(Dispatchers.IO) {
        val next = File(folder(context), "source.new")
        val uid = Process.myUid()
        val result = DiagnosticTools.executeShell(
            "cat '$THEME_DATA/content/fonts/${font.id}.mrc' > '${next.path}' && chown $uid:$uid '${next.path}' && restorecon '${next.path}'",
            useRoot = true,
            timeoutSec = 30
        )
        if (result.exitCode != 0 || !next.exists()) {
            next.delete()
            throw FontFormatException(result.output)
        }
        accept(context, next)
    }

    // endregion

    private val previewLock = Mutex()

    /** Builds the font and loads it, so the preview shows exactly what gets exported. */
    suspend fun preview(context: Context, font: FontFile, adjust: FontAdjust): Typeface? = withContext(Dispatchers.IO) {
        previewLock.withLock { buildPreview(context, font, adjust) }
    }

    private fun buildPreview(context: Context, font: FontFile, adjust: FontAdjust): Typeface? {
        val folder = File(context.cacheDir, "font_workshop").apply { mkdirs() }
        // A typeface keeps its file mapped: every build needs its own, and the old ones can only be unlinked
        folder.listFiles()?.forEach { it.delete() }
        val file = File(folder, "preview_${System.nanoTime()}.ttf")
        return runCatching {
            file.outputStream().buffered().use { font.write(it, adjust, "Preview") }
            Typeface.Builder(file).apply {
                font.weightAxis?.let { setFontVariationSettings("'wght' ${it.systemSteps[REGULAR_STEP]}") }
            }.build()
        }.getOrNull()
    }

    /** Size and position that make the characters of the font as tall and as high up as those of MiSans. */
    suspend fun matchSystem(context: Context, font: FontFile, adjust: FontAdjust): FontAdjust {
        val (character, reference) = REFERENCES.firstOrNull { (char, _) -> font.covers(char.code) } ?: return adjust
        val typeface = preview(context, font, FontAdjust()) ?: return adjust
        val bounds = Rect()
        Paint().apply {
            this.typeface = typeface
            textSize = 1000f
        }.getTextBounds(character.toString(), 0, 1, bounds)
        if (bounds.isEmpty) return adjust
        val (bottom, top) = reference
        val scale = ((top - bottom) * 1000f / bounds.height()).coerceIn(SCALE_RANGE)
        val center = -bounds.exactCenterY() / 1000f * scale
        return adjust.copy(scale = scale, offset = (center - (top + bottom) / 2f).coerceIn(OFFSET_RANGE))
    }

    suspend fun exportFont(context: Context, uri: Uri, font: FontFile, adjust: FontAdjust, title: String): Boolean =
        export(context, uri) { font.write(it, adjust, title) }

    /** Packs the font the way the theme manager expects it; see its `ThemeImportService`. */
    suspend fun exportTheme(context: Context, uri: Uri, font: FontFile, adjust: FontAdjust, title: String): Boolean {
        val typeface = preview(context, font, adjust) ?: return false
        return export(context, uri) { out ->
            ZipOutputStream(out).apply {
                setLevel(6)
                putNextEntry(ZipEntry("description.xml"))
                write(description(title, font).toByteArray())
                closeEntry()
                putNextEntry(ZipEntry("fonts/Roboto-Regular.ttf"))
                font.write(this, adjust, title)
                closeEntry()
                for ((name, width) in listOf("preview_fonts_0.jpg" to 1080, "preview_fonts_small_0.jpg" to 540)) {
                    putNextEntry(ZipEntry("preview/$name"))
                    val image = previewImage(typeface, title, width)
                    image.compress(Bitmap.CompressFormat.JPEG, 90, this)
                    image.recycle()
                    closeEntry()
                }
                finish()
            }
        }
    }

    private suspend fun export(context: Context, uri: Uri, write: (OutputStream) -> Unit): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(uri, "wt").use { out ->
                requireNotNull(out).buffered(1 shl 16).also(write).flush()
            }
        }.isSuccess
    }

    private fun description(title: String, font: FontFile): String = StringWriter().also { writer ->
        Xml.newSerializer().apply {
            setOutput(writer)
            startDocument("UTF-8", true)
            startTag(null, "theme")
            val values = listOfNotNull(
                "title" to title,
                "designer" to "HyperGO",
                "author" to "HyperGO",
                "version" to "1.0",
                "uiVersion" to "10",
                // Makes HyperOS treat it as a variable font whose weight can be set in Settings
                font.weightAxis?.let { "fontWeight" to it.systemSteps.joinToString(",") }
            )
            for ((tag, value) in values) {
                startTag(null, tag)
                text(value)
                endTag(null, tag)
            }
            endTag(null, "theme")
            endDocument()
        }
    }.toString()

    private fun previewImage(typeface: Typeface, title: String, width: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, width * 16 / 9, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        canvas.scale(width / 1080f, width / 1080f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            color = Color.BLACK
        }
        var y = 420f
        for ((text, size) in listOf(title to 110f, "09:41" to 260f, "天地玄黄 宇宙洪荒" to 96f, "Aa Bb Cc Dd Ee Ff" to 96f, "0123456789" to 96f)) {
            paint.textSize = size
            // Long names are made to fit
            paint.measureText(text).let { if (it > 920f) paint.textSize = size * 920f / it }
            y += size
            canvas.drawText(text, 80f, y, paint)
            y += 60f
        }
        return bitmap
    }

    /** Index of the regular weight in [WeightAxis.systemSteps]. */
    private const val REGULAR_STEP = 4

    val SCALE_RANGE = 0.7f..1.5f
    val OFFSET_RANGE = -0.2f..0.2f

    /** Bottom and top of these characters in MiSans, in em above the baseline. */
    private val REFERENCES = listOf(
        '国' to (-0.067f to 0.803f),
        'H' to (0f to 0.742f)
    )
}
