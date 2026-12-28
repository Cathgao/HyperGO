package com.eggfine.hypergo.data

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** A file on the net whose length and checksum are known before it is fetched. */
internal class RemoteFile(val url: String, val size: Long, val sha256: String)

internal object Download {
    private const val TIMEOUT_MS = 20_000

    fun open(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = TIMEOUT_MS
        readTimeout = TIMEOUT_MS
        // The default names the model and the build of the phone.
        setRequestProperty("User-Agent", "HyperGO")
    }

    /** Goes on where [part] ends. Whether it is the right file is up to [sha256]. */
    suspend fun fetch(file: RemoteFile, part: File, onProgress: suspend (Long) -> Unit) {
        if (part.length() > file.size) part.delete()
        var done = part.length()
        onProgress(done)
        if (done == file.size) return
        val connection = open(file.url)
        try {
            if (done > 0) connection.setRequestProperty("Range", "bytes=$done-")
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) throw IOException("HTTP $code")
            val goesOn = code == HttpURLConnection.HTTP_PARTIAL
            if (!goesOn) done = 0
            var reported = done
            connection.inputStream.use { input ->
                FileOutputStream(part, goesOn).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        done += count
                        if (done > file.size) throw IOException("longer than announced")
                        output.write(buffer, 0, count)
                        if (done - reported >= file.size / 100 || done == file.size) {
                            reported = done
                            onProgress(done)
                        }
                    }
                }
            }
            if (done < file.size) throw IOException("ended early")
        } finally {
            connection.disconnect()
        }
    }

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
