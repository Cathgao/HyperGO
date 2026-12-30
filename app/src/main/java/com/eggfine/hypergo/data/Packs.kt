package com.eggfine.hypergo.data

import android.content.Context
import android.net.Uri
import androidx.annotation.StringRes
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.PrefKeys
import com.eggfine.hypergo.hook.rules.systemui.notifcc.FlymeFiles
import com.eggfine.hypergo.hook.rules.systemui.statusbar.GlyphPack
import com.eggfine.hypergo.ring.RingScore
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile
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
 * Material of Flyme that does not come with HyperGO. It lies in a repository of its own, HyperGO-Extras, and a file
 * there never changes: a new one gets another name.
 */
interface Pack {
    val remote: RemoteFile
    val size: Long get() = remote.size

    fun isHere(context: Context): Boolean

    /** What is there of it while it is on its way. */
    fun part(context: Context): File

    /** Everything that belongs to it on this phone. */
    fun files(context: Context): List<File>

    /** Puts a complete and checked [file] where it is used. */
    fun place(context: Context, file: File): Boolean
}

/** Fetches packs. It goes on when the page is left, and an interrupted download goes on where it stopped. */
object Packs {
    internal const val PLACE = "https://github.com/EggFine/HyperGO-Extras/releases/download"

    sealed interface State {
        /** [waiting] while another one is still on its way. */
        data class Running(val done: Long, val waiting: Boolean = false) : State
        data class Failed(@StringRes val reason: Int) : State
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val jobs = HashMap<Pack, Job>()
    /** One after the other, so that the first one is soon there. */
    private val queue = Mutex()
    private val current = MutableStateFlow<Map<Pack, State>>(emptyMap())
    val states: StateFlow<Map<Pack, State>> = current.asStateFlow()

    private val changes = MutableStateFlow(0)
    /** Counts how often one has arrived or was removed. */
    val arrivals: StateFlow<Int> = changes.asStateFlow()

    private fun set(pack: Pack, state: State?) = current.update { if (state == null) it - pack else it + (pack to state) }

    fun start(context: Context, pack: Pack) {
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

    fun stop(pack: Pack) {
        jobs.remove(pack)?.cancel()
        set(pack, null)
    }

    private suspend fun load(context: Context, pack: Pack): Int? {
        val part = pack.part(context)
        // A zip is unpacked next to itself.
        if (part.parentFile!!.usableSpace < pack.size * 2 - part.length()) return R.string.alive_pack_no_space
        // On the main thread, where a stopped one no longer gets through.
        Download.fetch(pack.remote, part) { withContext(Dispatchers.Main) { set(pack, State.Running(it)) } }
        return if (install(context, pack, part)) null else R.string.alive_pack_damaged
    }

    /** Puts a complete [file] in its place, if it is the right one. It is gone afterwards. */
    private fun install(context: Context, pack: Pack, file: File): Boolean = try {
        file.length() == pack.size && Download.sha256(file) == pack.remote.sha256 && pack.place(context, file).also { if (it) changes.update { n -> n + 1 } }
    } finally {
        file.delete()
    }

    /** Takes the one of [packs] that [source] is, or `null` when it is none of them. */
    fun import(context: Context, source: Uri, packs: List<Pack>): Boolean? {
        val size = context.contentResolver.openAssetFileDescriptor(source, "r")?.use { it.length } ?: return null
        val pack = packs.firstOrNull { it.size == size } ?: return null
        val copy = File(pack.part(context).path + ".import")
        try {
            val input = context.contentResolver.openInputStream(source) ?: return null
            input.use { from -> copy.outputStream().use { from.copyTo(it, 1 shl 16) } }
            return install(context, pack, copy)
        } finally {
            copy.delete()
        }
    }

    fun sizeOf(context: Context, packs: List<Pack>): Long = packs.sumOf { pack ->
        (pack.files(context) + pack.part(context)).sumOf { file -> file.walkTopDown().sumOf { if (it.isFile) it.length() else 0L } }
    }

    /** From the main thread. */
    suspend fun remove(context: Context, packs: List<Pack>) {
        packs.forEach(::stop)
        withContext(Dispatchers.IO) {
            for (pack in packs) (pack.files(context) + pack.part(context)).forEach { it.deleteRecursively() }
        }
        changes.update { it + 1 }
    }
}

/** What the Flyme topic shows of Flyme itself. */
enum class FlymePack(private val file: String, size: Long, sha256: String, release: String = "flyme-1") : Pack {
    /** Ringtones and touch sounds, for the generations of Flyme. */
    SOUNDS("flyme_sounds.zip", 2160077, "570cc79a87af7e6ae43e305e54c02ba8404f94f7dce5f02f7c4e52c92ff1b484"),
    /** The icons of all generations, by number and name, and those of Flyme 12 for other apps, by package. */
    ICONS("flyme_icons.zip", 7107997, "3bb53d4d7ed2c7fc397b9cbc272690c2b939fe3ae8869e154354fe40257a7293"),
    /** The ringtones of Flyme 12, and how the motor goes along with each. */
    RINGS("flyme_rings.zip", 11862490, "a12740722e3d1a58cefeb6f4c06868bd8ccc94735e27db5bc8f33fa87b443398", "rings-1"),
    /** The icons of the control centre of Flyme 12, their films and the font of its clock. */
    PANEL("flyme_panel.zip", 1393019, "7756e59c75eb9813c6098e2cb5a60256f728c7ed06be9e30de735a4628933ec1", "panel-1"),
    /** The icons that Flyme 12 has for notifications in the status bar, and which apps they are for. */
    GLYPHS("flyme_glyphs.zip", 189208, "35910e56b0828c5c9ccb4372094eb61a6ea5e07a3777e87a1d34324146eee4f7", "glyphs-1"),
    /** The sounds of Flyme 12 for notifications, and how the motor goes along with each. */
    TONES("flyme_tones.zip", 842525, "36bb2ef20af026d966ea8dd63cff7c2cbc9861ea6bf7c094405dfc1540cfc72f", "tones-1");

    override val remote = RemoteFile("${Packs.PLACE}/$release/$file", size, sha256)

    private fun folder(context: Context) = File(context.noBackupFilesDir, "flyme").apply { mkdirs() }

    /** The icons stay in their archive, and the others are folders. */
    fun home(context: Context): File = File(folder(context), when (this) {
        SOUNDS -> "sounds"
        ICONS, PANEL, GLYPHS -> file
        RINGS -> "rings"
        TONES -> "tones"
    })

    override fun isHere(context: Context): Boolean = home(context).exists()
    override fun part(context: Context) = File(folder(context), "$file.load")
    override fun files(context: Context): List<File> = listOf(home(context))

    override fun place(context: Context, file: File): Boolean {
        val home = home(context)
        if (this == ICONS) return file.renameTo(home)
        if (this == PANEL || this == GLYPHS) {
            // System UI cannot reach the files of this app.
            val data = file.readBytes()
            val isGood = if (this == PANEL) FlymeFiles.unpack(data).isNotEmpty() else GlyphPack.unpack(data).isNotEmpty()
            if (!isGood || !file.renameTo(home)) return false
            RemoteFiles.write(if (this == PANEL) PrefKeys.REMOTE_FILE_PANEL else PrefKeys.REMOTE_FILE_GLYPHS, data)
            return true
        }
        // A folder that is there is a complete one.
        val next = File(home.path + ".new")
        next.deleteRecursively()
        next.mkdirs()
        ZipFile(file).use { zip ->
            for (entry in zip.entries()) {
                if (!NAME.matches(entry.name)) return false
                zip.getInputStream(entry).use { from -> File(next, entry.name).outputStream().use(from::copyTo) }
            }
        }
        // The hooks in the system need them, and cannot reach the files of this app.
        val scores = when (this) {
            RINGS -> PrefKeys.REMOTE_FILE_RINGS
            TONES -> PrefKeys.REMOTE_FILE_TONES
            else -> null
        }
        if (scores != null && RingScore.parse(File(next, SCORES).readText()).isEmpty()) return false
        home.deleteRecursively()
        if (!next.renameTo(home)) return false
        if (scores != null) RemoteFiles.write(scores, File(home, SCORES).readBytes())
        return true
    }

    companion object {
        /** What the topic needs from the start. */
        val BASICS = arrayOf(SOUNDS, ICONS)

        /** Among the [RINGS] and [TONES]. */
        const val SCORES = "scores.txt"
        private val NAME = Regex("""[0-9A-Za-z_]+\.(ogg|txt)""")
    }
}
