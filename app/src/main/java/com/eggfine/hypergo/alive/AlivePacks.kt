package com.eggfine.hypergo.alive

import android.content.Context
import android.net.Uri
import com.eggfine.hypergo.data.Pack
import com.eggfine.hypergo.data.Packs
import com.eggfine.hypergo.data.RemoteFile
import java.io.File

/** Material of the original wallpapers that is too large to come with HyperGO. */
enum class AlivePack(private val file: String, size: Long, sha256: String) : Pack {
    FLOWER_1("flower_1.mp4", 56919658, "5c6c8667d2f88bb92884b8a3a764070874e5f4e9e8124120f1570a0dbfb8656d"),
    FLOWER_2("flower_2.mp4", 53645715, "b082a0953b9a3147a185c08d76a79eabcb266a91a657cefec69d70129a0259b8"),
    FLOWER_3("flower_3.mp4", 50462847, "b8afc3d66d8e7bda0001118b02280db9608d6113c339b45957544877a1ecd2da"),
    FLOWER_4("flower_4.mp4", 53425452, "e17aa52ae684fc3f64d132878c9968562668fe59a829783ba106086370764819"),
    /** The five moving shapes for photos on the always-on display. */
    CLIPS("clips.zip", 9049965, "a4b6046702b3a4db795c0d21347a478b6d48c05eca76fc83020a79998d82ba28"),
    /** The strokes of over twenty thousand characters. */
    STROKES("strokes.zip", 25552829, "661279e412f322267cfb162493eb7e78351ae18ccc5ca878787604f01eb0c6c5");

    override val remote = RemoteFile("${Packs.PLACE}/alive-1/$file", size, sha256)

    override fun isHere(context: Context): Boolean = when (this) {
        CLIPS -> OriginalFiles.hasClips(context)
        STROKES -> OriginalFiles.hasStrokes(context)
        else -> OriginalFiles.hasFlower(context, ordinal + 1)
    }

    override fun part(context: Context) = File(AliveSettings.folder(context), "$file.load")

    override fun files(context: Context): List<File> = when (this) {
        CLIPS -> (1..5).flatMap { listOf(OriginalFiles.clip(context, it), OriginalFiles.clipStart(context, it)) }
        STROKES -> listOf(OriginalFiles.strokes(context))
        else -> listOf(OriginalFiles.flower(context, ordinal + 1))
    }

    override fun place(context: Context, file: File): Boolean =
        if (this == CLIPS) file.inputStream().use { OriginalFiles.import(context, it) }
        else file.renameTo(files(context).single()).also { if (it) AliveSettings.of(context).change { } }

    companion object {
        fun flower(variant: Int) = entries[variant - 1]
    }
}

object AlivePacks {
    /** One of the packs or an original package, picked by the user. Returns whether there was anything in it. */
    fun import(context: Context, source: Uri): Boolean = Packs.import(context, source, AlivePack.entries)
        ?: context.contentResolver.openInputStream(source)?.use { OriginalFiles.import(context, it) } ?: false

    /** What can go, which is everything but the material of the wallpaper in use. */
    fun removable(context: Context, inUse: AliveWallpaper?): List<AlivePack> {
        // A photo may use one of the clips at any time.
        val needed = if (inUse?.series == AliveSeries.PHOTO) AlivePack.CLIPS else inUse?.pack
        return AlivePack.entries.filter { it != needed && (it.isHere(context) || it.part(context).exists()) }
    }

    suspend fun remove(context: Context, packs: List<AlivePack>) {
        Packs.remove(context, packs)
        AliveSettings.of(context).change { }
    }
}
