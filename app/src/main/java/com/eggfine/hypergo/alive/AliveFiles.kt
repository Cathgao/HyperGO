package com.eggfine.hypergo.alive

import android.content.Context
import android.net.Uri
import com.eggfine.hypergo.alive.scene.PhotoSetup
import com.eggfine.hypergo.alive.scene.WordSetup
import com.eggfine.hypergo.font.FontFile
import com.eggfine.hypergo.ui.BigChangeStore
import java.io.File
import java.util.UUID

/**
 * The photos and fonts of the user's own wallpapers. A file never changes: another photo is another file, so a step
 * can be taken back and an edit given up. What no design names any more goes with [sweep].
 */
object AliveFiles {
    private const val LARGEST_FONT = 64 * 1024 * 1024
    private const val GRACE = 24 * 60 * 60 * 1000L
    private val TOKEN = Regex("[0-9a-f]{12}")

    private fun newToken() = UUID.randomUUID().toString().filter { it != '-' }.take(12)

    /** `null` for what cannot be the name of a file here. Designs may come from others. */
    private fun file(context: Context, token: String?, kind: String): File? =
        token?.takeIf(TOKEN::matches)?.let { File(AliveSettings.folder(context), "own_$it.$kind") }

    internal fun photo(context: Context, token: String?): File? = file(context, token, "jpg")?.takeIf { it.length() > 0L }
    internal fun font(context: Context, token: String?): File? = file(context, token, "ttf")?.takeIf { it.length() > 0L }

    internal fun cleanText(key: String, text: String, most: Int): String? = when (key) {
        PhotoSetup.PHOTO, PhotoSetup.HOME_PHOTO -> text.takeIf(TOKEN::matches)
        WordSetup.FONT -> text.takeIf { WordFont.isKnown(it) || TOKEN.matches(it) }
        else -> text.filter { it == '\n' || !it.isISOControl() }.take(most).takeIf { it.isNotBlank() }
    }

    /** Copies a picture and returns the name it has here. */
    fun addPhoto(context: Context, source: Uri): String =
        newToken().also { AlivePhotos.import(context, source, file(context, it, "jpg")!!) }

    /** Keeps the photo of the shared photo wallpaper for a design, as that one may change. */
    internal fun keepPhoto(context: Context, home: Boolean): String? {
        val photo = AlivePhotos.shared(context, home)?.takeIf { it.length() > 0L } ?: return null
        return newToken().also { photo.copyTo(file(context, it, "jpg")!!) }
    }

    class Font(val token: String, val name: String)

    /** Copies a font. `null` when it is not one that the phone can draw. */
    fun addFont(context: Context, source: Uri): Font? {
        val token = newToken()
        val target = file(context, token, "ttf")!!
        try {
            val bytes = context.contentResolver.openInputStream(source)?.use { it.readNBytes(LARGEST_FONT + 1) } ?: return null
            if (bytes.size > LARGEST_FONT) return null
            val name = FontFile.parse(bytes).name.trim().take(60)
            target.writeBytes(bytes)
            if (WordFont.typeface(target, null) == null) return null.also { target.delete() }
            return Font(token, name.ifEmpty { token })
        } catch (_: Exception) {
            target.delete()
            return null
        }
    }

    /** Whether the strokes of a font can be made thicker. */
    internal fun hasWeights(context: Context, token: String): Boolean =
        font(context, token)?.let { file -> runCatching { FontFile.parse(file.readBytes()).weightAxis != null }.getOrDefault(false) } ?: false

    /** Gives the files of designs that were just dropped or changed another day, as that can still be taken back. */
    internal fun release(context: Context, names: Set<String>) {
        for (name in names) (photo(context, name) ?: font(context, name))?.setLastModified(System.currentTimeMillis())
    }

    /** The files of the designs from before the last big change, which the user can still go back to. */
    private fun keptNames(context: Context): List<String> =
        (BigChangeStore(context).last?.read()?.first?.alive?.get(AliveSettings.DESIGNS) as? String)?.let(AliveDesignText::read).orEmpty().flatMap { it.texts.values }

    /** Removes the files that no stored design needs. A new one may belong to a design that is still in the workshop. */
    fun sweep(context: Context) {
        val names = AliveSettings.of(context).designs.flatMapTo(HashSet()) { it.texts.values } + keptNames(context)
        val recent = System.currentTimeMillis() - GRACE
        AliveSettings.folder(context).listFiles { file -> file.name.startsWith("own_") && file.lastModified() < recent }?.forEach { file ->
            if (file.name.removePrefix("own_").substringBefore('.') !in names) file.delete()
        }
    }
}
