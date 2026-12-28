package com.eggfine.hypergo.alive

import android.content.Context
import android.net.Uri
import androidx.annotation.StringRes
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.Download
import com.eggfine.hypergo.data.RemoteFile
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Material of the original wallpapers that is too large to come with HyperGO. It lies in a repository of its own, and a
 * file there never changes: a new one would get another name.
 */
enum class AlivePack(private val file: String, val size: Long, private val sha256: String) {
    FLOWER_1("flower_1.mp4", 56919658, "5c6c8667d2f88bb92884b8a3a764070874e5f4e9e8124120f1570a0dbfb8656d"),
    FLOWER_2("flower_2.mp4", 53645715, "b082a0953b9a3147a185c08d76a79eabcb266a91a657cefec69d70129a0259b8"),
    FLOWER_3("flower_3.mp4", 50462847, "b8afc3d66d8e7bda0001118b02280db9608d6113c339b45957544877a1ecd2da"),
    FLOWER_4("flower_4.mp4", 53425452, "e17aa52ae684fc3f64d132878c9968562668fe59a829783ba106086370764819"),
    /** The five moving shapes for photos on the always-on display. */
    CLIPS("clips.zip", 9049965, "a4b6046702b3a4db795c0d21347a478b6d48c05eca76fc83020a79998d82ba28"),
    /** The strokes of over twenty thousand characters. */
    STROKES("strokes.zip", 25552829, "661279e412f322267cfb162493eb7e78351ae18ccc5ca878787604f01eb0c6c5");

    internal val remote get() = RemoteFile("$PLACE/$file", size, sha256)

    fun isHere(context: Context): Boolean = when (this) {
        CLIPS -> OriginalFiles.hasClips(context)
        STROKES -> OriginalFiles.hasStrokes(context)
        else -> OriginalFiles.hasFlower(context, ordinal + 1)
    }

    /** What is there of it while it is on its way. */
    internal fun part(context: Context) = File(AliveSettings.folder(context), "$file.load")

    /** Everything that belongs to it on this phone. */
    internal fun files(context: Context): List<File> = when (this) {
        CLIPS -> (1..5).flatMap { listOf(OriginalFiles.clip(context, it), OriginalFiles.clipStart(context, it)) }
        STROKES -> listOf(OriginalFiles.strokes(context))
        else -> listOf(OriginalFiles.flower(context, ordinal + 1))
    }

    companion object {
        private const val PLACE = "https://github.com/EggFine/HyperGO-Extras/releases/download/alive-1"

        fun flower(variant: Int) = entries[variant - 1]
    }
}

/** Fetches the packs. It goes on when the page is left, and an interrupted download goes on where it stopped. */
object AlivePacks {
    sealed interface State {
        /** [waiting] while another one is still on its way. */
        data class Running(val done: Long, val waiting: Boolean = false) : State
        data class Failed(@StringRes val reason: Int) : State
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val jobs = HashMap<AlivePack, Job>()
    /** One after the other, so that the first one is soon there. */
    private val queue = Mutex()
    private val current = MutableStateFlow<Map<AlivePack, State>>(emptyMap())
    val states: StateFlow<Map<AlivePack, State>> = current.asStateFlow()

    private fun set(pack: AlivePack, state: State?) = current.update { if (state == null) it - pack else it + (pack to state) }

    fun start(context: Context, pack: AlivePack) {
        val app = context.applicationContext
        if (jobs[pack]?.isActive == true || pack.isHere(app)) return
        set(pack, State.Running(pack.part(app).length(), queue.isLocked))
        jobs[pack] = scope.launch {
            val problem = try {
                queue.withLock { withContext(Dispatchers.IO) { load(app, pack) } }
            } catch (_: IOException) {
                R.string.update_failed_network
            }
            set(pack, problem?.let { State.Failed(it) })
        }
    }

    fun stop(pack: AlivePack) {
        jobs.remove(pack)?.cancel()
        set(pack, null)
    }

    private suspend fun load(context: Context, pack: AlivePack): Int? {
        val part = pack.part(context)
        // A zip is unpacked next to itself.
        if (part.parentFile!!.usableSpace < pack.size * 2 - part.length()) return R.string.alive_pack_no_space
        // On the main thread, where a stopped one no longer gets through.
        Download.fetch(pack.remote, part) { withContext(Dispatchers.Main) { set(pack, State.Running(it)) } }
        return if (install(context, pack, part)) null else R.string.alive_pack_damaged
    }

    /** Puts a complete [file] in its place, if it is the right one. It is gone afterwards. */
    private fun install(context: Context, pack: AlivePack, file: File): Boolean = try {
        file.length() == pack.size && Download.sha256(file) == pack.remote.sha256 && when (pack) {
            AlivePack.CLIPS -> file.inputStream().use { OriginalFiles.import(context, it) }
            else -> file.renameTo(pack.files(context).single()).also { if (it) AliveSettings.of(context).change { } }
        }
    } finally {
        file.delete()
    }

    /** One of the packs or an original package, picked by the user. Returns whether there was anything in it. */
    fun import(context: Context, source: Uri): Boolean {
        val size = context.contentResolver.openAssetFileDescriptor(source, "r")?.use { it.length } ?: return false
        val pack = AlivePack.entries.firstOrNull { it.size == size }
        val input = context.contentResolver.openInputStream(source) ?: return false
        if (pack == null) return input.use { OriginalFiles.import(context, it) }
        val copy = File(AliveSettings.folder(context), "import.load")
        try {
            input.use { from -> copy.outputStream().use { from.copyTo(it, 1 shl 16) } }
            return install(context, pack, copy)
        } finally {
            copy.delete()
        }
    }

    /** What can go, which is everything but the material of the wallpaper in use. */
    fun removable(context: Context, inUse: AliveWallpaper?): List<AlivePack> {
        // A photo may use one of the clips at any time.
        val needed = if (inUse?.series == AliveSeries.PHOTO) AlivePack.CLIPS else inUse?.pack
        return AlivePack.entries.filter { it != needed && (it.isHere(context) || it.part(context).exists()) }
    }

    fun sizeOf(context: Context, packs: List<AlivePack>): Long = packs.sumOf { pack -> (pack.files(context) + pack.part(context)).sumOf { it.length() } }

    fun remove(context: Context, packs: List<AlivePack>) {
        for (pack in packs) {
            stop(pack)
            (pack.files(context) + pack.part(context)).forEach { it.delete() }
        }
        AliveSettings.of(context).change { }
    }
}
