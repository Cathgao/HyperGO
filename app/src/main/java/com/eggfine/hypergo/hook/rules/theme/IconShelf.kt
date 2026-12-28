package com.eggfine.hypergo.hook.rules.theme

import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipFile

/**
 * The place where HyperOS keeps the icons of the applied theme: one zip called `icons`, which does not exist while the
 * default theme is in use. HyperGO puts its own package there and marks it, so that it never removes the icons of a
 * theme that the user applied later. The icons that were there before come back with [clear].
 */
internal class IconShelf(private val folder: File, private val open: (File) -> Unit = {}) {
    private val file = File(folder, "icons")
    private val kept = File(folder, ".hypergo_icons")
    private val next = File(folder, ".hypergo_icons_new")

    /** What HyperGO put there, or nothing where the icons are not from HyperGO. */
    fun current(): String = mark(file).orEmpty()

    fun put(pack: InputStream): Boolean {
        try {
            if (!receive(pack) || !isPack(next)) return false
            open(next)
            when {
                // The old copy belongs to a theme that is no longer in use.
                !file.exists() -> kept.deleteRecursively()
                mark(file) == null -> {
                    kept.deleteRecursively()
                    if (!move(file, kept)) return false
                }
            }
            if (move(next, file)) return true
            if (!file.exists()) move(kept, file)
            return false
        } finally {
            next.delete()
        }
    }

    /** Whether the icons are different now. */
    fun clear(): Boolean {
        if (mark(file) == null) {
            kept.deleteRecursively()
            return false
        }
        if (!file.delete()) return false
        if (kept.exists()) move(kept, file)
        return true
    }

    /** In one step, so that nobody ever reads half a package. */
    private fun move(from: File, to: File) = runCatching {
        Files.move(from.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }.isSuccess

    private fun receive(pack: InputStream): Boolean {
        var size = 0L
        next.outputStream().use { out ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = pack.read(buffer)
                if (read < 0) break
                size += read
                if (size > MAX_BYTES) return false
                out.write(buffer, 0, read)
            }
            out.fd.sync()
        }
        return size > 0
    }

    companion object {
        /** Holds which icons these are, as the app wrote it. The system knows no such entry and passes over it. */
        const val MARK = "hypergo_flyme"
        private const val MAX_BYTES = 16L * 1024 * 1024
        private const val MAX_ENTRIES = 1024
        // Wide enough for whatever icon packages can hold, as this part only changes when the phone restarts.
        private val NAME = Regex("""$MARK|(?:[A-Za-z0-9_-][A-Za-z0-9_.-]*/){0,5}[A-Za-z0-9_-][A-Za-z0-9_.-]*\.(?:png|xml)""")
        private val VALUE = Regex("""[0-9.]{1,24}""")
        /** Colours and sizes for the whole system, which have no place among icons. */
        private val FOREIGN = Regex(""".*theme_(?:values|fallback)[^/]*""")

        /** Whether [file] is a package that HyperGO put there. */
        fun isOurs(file: File): Boolean = mark(file) != null

        fun mark(file: File): String? {
            if (!file.isFile) return null
            return runCatching {
                ZipFile(file).use { zip ->
                    zip.getEntry(MARK)?.let { entry -> zip.getInputStream(entry).use { String(it.readNBytes(32)) } }
                }
            }.getOrNull()?.takeIf(VALUE::matches)
        }

        /** Every app of the phone reads this file, so nothing else than icons may get into it. */
        fun isPack(file: File): Boolean = mark(file) != null && runCatching {
            ZipFile(file).use { zip -> zip.size() <= MAX_ENTRIES && zip.entries().asSequence().all { NAME.matches(it.name) && ".." !in it.name && !FOREIGN.matches(it.name) } }
        }.getOrDefault(false)
    }
}
