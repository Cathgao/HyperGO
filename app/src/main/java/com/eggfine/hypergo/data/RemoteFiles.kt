package com.eggfine.hypergo.data

import com.eggfine.hypergo.HyperGoApp
import io.github.libxposed.service.XposedService
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Imported fonts and pictures. LSPosed hands them on to the hooked apps, and the app keeps a copy, so that previews show
 * them at once and an import without a connection is not lost.
 */
object RemoteFiles {
    private const val MAX_READ_BYTES = 48 * 1024 * 1024

    private val folder get() = File(HyperGoApp.instance.filesDir, "remote_mirror").apply { mkdirs() }

    /** An empty file here stands for one of the same name that LSPosed has not got yet. Without the folder, it is all of them. */
    private val waiting get() = File(HyperGoApp.instance.noBackupFilesDir, "remote_waiting")

    private val changes = MutableStateFlow(0)

    /** Goes up whenever one may have changed. */
    val version: StateFlow<Int> = changes.asStateFlow()

    private fun copyOf(name: String): File? =
        if (name.isBlank() || name.contains('/') || name.contains('\\')) null else File(folder, name)

    /** Returns whether LSPosed has it, too. If not, it gets it with the next connection. */
    @Synchronized
    fun write(name: String, bytes: ByteArray): Boolean {
        val copy = copyOf(name) ?: return false
        val mark = File(waiting, name)
        runCatching { mark.createNewFile() }
        // A preview may still have the old file mapped, so it is replaced rather than overwritten
        runCatching {
            val next = File(folder, "$name.new")
            next.writeBytes(bytes)
            next.renameTo(copy)
        }
        changes.update { it + 1 }
        val isDelivered = Framework.service?.let { runCatching { it.put(name, bytes) }.isSuccess } == true
        if (isDelivered) mark.delete()
        return isDelivered
    }

    private fun XposedService.put(name: String, bytes: ByteArray) = openRemoteFile(name).use { pfd ->
        FileOutputStream(pfd.fileDescriptor).use { out ->
            // Truncated last: the old font can still be mapped in the hooked process
            out.write(bytes)
            out.flush()
            out.channel.truncate(bytes.size.toLong())
        }
    }

    /** Brings LSPosed what it lacks: files from a time without a connection, or all of them after it was set up anew. */
    @Synchronized
    fun deliver(service: XposedService) {
        if (!waiting.isDirectory) {
            waiting.mkdirs()
            for (file in folder.listFiles().orEmpty()) runCatching { File(waiting, file.name).createNewFile() }
        }
        for (file in folder.listFiles().orEmpty()) {
            val size = file.length()
            if (!file.isFile || size <= 0L || size > MAX_READ_BYTES || file.name.endsWith(".new")) continue
            val mark = File(waiting, file.name)
            runCatching {
                val isThere = !mark.exists() && service.openRemoteFile(file.name).use { it.statSize } == size
                if (!isThere) {
                    mark.createNewFile()
                    service.put(file.name, file.readBytes())
                    mark.delete()
                }
            }
        }
        changes.update { it + 1 }
    }

    /** The own copy, fetched from LSPosed if there is none. */
    fun file(name: String): File? {
        val copy = copyOf(name) ?: return null
        if (copy.isFile && copy.length() > 0L) return copy
        val service = Framework.service ?: return null
        val fetched = runCatching {
            service.openRemoteFile(name).use { pfd ->
                FileInputStream(pfd.fileDescriptor).use { input ->
                    val out = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (true) {
                        val n = input.read(buffer)
                        if (n <= 0 || out.size() + n > MAX_READ_BYTES) break
                        out.write(buffer, 0, n)
                    }
                    out.toByteArray()
                }
            }
        }.getOrNull()
        if (fetched == null || fetched.isEmpty()) return null
        runCatching { copy.writeBytes(fetched) }
        return copy.takeIf { it.length() > 0L }
    }

    fun read(name: String): ByteArray? = file(name)?.let { file -> runCatching { file.readBytes().takeIf { it.isNotEmpty() } }.getOrNull() }
}
