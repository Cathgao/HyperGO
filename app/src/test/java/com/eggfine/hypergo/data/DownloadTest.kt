package com.eggfine.hypergo.data

import com.eggfine.hypergo.alive.AliveCatalog
import com.eggfine.hypergo.alive.AlivePack
import com.eggfine.hypergo.alive.AliveSeries
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadTest {
    private val content = ByteArray(300_000) { (it * 31 % 251).toByte() }
    private val part = File.createTempFile("pack", ".load").apply { delete() }
    private val server = ServerSocket(0, 5, InetAddress.getLoopbackAddress())

    @After
    fun close() {
        server.close()
        part.delete()
    }

    /** Answers one request and tells what was asked for. */
    private fun serve(ranges: Boolean = true, send: Int = Int.MAX_VALUE): () -> String? {
        var range: String? = null
        val worker = thread {
            server.accept().use { socket ->
                val lines = socket.getInputStream().bufferedReader().let { reader -> generateSequence { reader.readLine() }.takeWhile { it.isNotEmpty() }.toList() }
                range = lines.firstOrNull { it.startsWith("Range:") }?.substringAfter("bytes=")
                val from = if (ranges) range?.substringBefore('-')?.toInt() ?: 0 else 0
                val body = content.copyOfRange(from, content.size)
                socket.getOutputStream().apply {
                    write("HTTP/1.1 ${if (from > 0) "206 Partial Content" else "200 OK"}\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                    write(body, 0, minOf(send, body.size))
                    flush()
                }
            }
        }
        return { worker.join(5_000); range }
    }

    private fun fetch(size: Long = content.size.toLong()): List<Long> {
        val seen = ArrayList<Long>()
        runBlocking { Download.fetch(RemoteFile("http://127.0.0.1:${server.localPort}/x", size, ""), part) { seen += it } }
        return seen
    }

    @Test
    fun fetchesTheWholeFile() {
        val asked = serve()
        val seen = fetch()
        assertNull(asked())
        assertArrayEquals(content, part.readBytes())
        assertEquals(0L, seen.first())
        assertEquals(content.size.toLong(), seen.last())
        assertEquals(seen.sorted(), seen)
        // It is complete, so nobody is asked again: a second request would wait for ever.
        assertEquals(listOf(content.size.toLong()), fetch())
    }

    @Test
    fun goesOnWhereItStopped() {
        serve(send = 100_000)
        assertThrows(IOException::class.java) { fetch() }
        val there = part.length()
        assertTrue("$there", there in 1..100_000)
        val asked = serve()
        fetch()
        assertEquals("$there-", asked())
        assertArrayEquals(content, part.readBytes())
    }

    @Test
    fun startsAgainWhenTheServerCannotGoOn() {
        part.writeBytes(ByteArray(5_000))
        serve(ranges = false)
        fetch()
        assertArrayEquals(content, part.readBytes())
    }

    @Test
    fun refusesMoreThanAnnounced() {
        serve()
        assertThrows(IOException::class.java) { fetch(size = 100_000) }
        assertTrue(part.length() <= 100_000)
    }

    @Test
    fun checksumsAreHexadecimal() {
        part.writeText("abc")
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", Download.sha256(part))
    }

    @Test
    fun packsBelongToTheirWallpapers() {
        for (wallpaper in AliveCatalog.all) assertEquals(wallpaper.id, when (wallpaper.series) {
            AliveSeries.FLOWER -> "flower_${wallpaper.variant}.mp4"
            AliveSeries.WORD -> "strokes.zip"
            else -> null
        }, wallpaper.pack?.remote?.url?.substringAfterLast('/'))
        val files = AlivePack.entries.map { it.remote }
        assertTrue(files.all { it.url.startsWith("https://github.com/EggFine/HyperGO-Extras/releases/download/alive-1/") })
        assertTrue(files.all { it.sha256.matches(Regex("[0-9a-f]{64}")) })
        // An imported file is recognised by its size.
        assertEquals(files.size, files.map { it.size }.toSet().size)
    }

    @Test
    fun iconsAndRingtonesComeFromTheirOwnRelease() {
        val files = FlymePack.entries.map { it.remote }
        assertEquals(listOf("flyme-1/flyme_sounds.zip", "flyme-1/flyme_icons.zip", "rings-1/flyme_rings.zip", "panel-1/flyme_panel.zip", "glyphs-1/flyme_glyphs.zip", "tones-1/flyme_tones.zip"),
            files.map { it.url.removePrefix("https://github.com/EggFine/HyperGO-Extras/releases/download/") })
        assertEquals(files.size, files.map { it.size }.toSet().size)
        assertTrue(files.all { it.sha256.matches(Regex("[0-9a-f]{64}")) })
    }

    /** Nothing of Flyme's icons and ringtones may come back into the app by accident. */
    @Test
    fun theAppBringsNeitherIconsNorRingtones() {
        val names = File("src/main/res/raw").list().orEmpty()
        assertTrue(names.isNotEmpty())
        assertEquals(emptyList<String>(), names.filter { it.endsWith(".ogg") || it.endsWith(".zip") })
    }
}
