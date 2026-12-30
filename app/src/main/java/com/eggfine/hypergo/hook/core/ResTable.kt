package com.eggfine.hypergo.hook.core

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Writes a table of resources with a single length in it, in the format of `resources.arsc`. Android lays such a table over
 * that of an app (`ResourcesLoader`), so that everything in the app that uses the length gets the other one: the code as well
 * as the shapes that are written down in XML. Nothing outside of the process changes.
 */
object ResTable {
    /** Widths of screens for which apps have lengths of their own. The table must have the same ones, or those would win. */
    private val WIDTHS = listOf(0, 300, 304, 320, 340, 360, 380, 392, 400, 411, 432, 480, 540, 600, 640, 720, 840, 1000)

    /** [id] is that of the length called [name] in [packageName], and [dp] its new value. */
    fun length(id: Int, packageName: String, name: String, dp: Int): ByteArray {
        require(dp in 0..0xFFFF) { "dp $dp" }
        val type = id ushr 16 and 0xFF
        val entry = id and 0xFFFF
        require(type in 1..255 && packageName.length < 128) { "id $id" }
        // The names of the types go by their number. Only the one of ours matters.
        val types = strings(List(type) { if (it == type - 1) "dimen" else "t$it" })
        val keys = strings(listOf(name))
        val specSize = 16 + 4 * (entry + 1)
        val valueSize = 20 + CONFIG + 4 * (entry + 1) + 16
        val packageSize = PACKAGE + types.size + keys.size + specSize + WIDTHS.size * valueSize
        val values = strings(emptyList())
        val out = ByteBuffer.allocate(12 + values.size + packageSize).order(ByteOrder.LITTLE_ENDIAN)
        fun chunk(kind: Int, head: Int, size: Int) = out.putShort(kind.toShort()).putShort(head.toShort()).putInt(size)

        chunk(0x0002, 12, out.capacity()).putInt(1)
        out.put(values)

        chunk(0x0200, PACKAGE, packageSize).putInt(id ushr 24)
        for (i in 0 until 128) out.putChar(packageName.getOrElse(i) { '\u0000' })
        out.putInt(PACKAGE).putInt(type).putInt(PACKAGE + types.size).putInt(1).putInt(0)
        out.put(types).put(keys)

        chunk(0x0202, 16, specSize).put(type.toByte()).put(0).putShort(0).putInt(entry + 1)
        // It depends on the width of the screen, which is what the flag says.
        repeat(entry) { out.putInt(0) }
        out.putInt(0x2000)

        for (width in WIDTHS) {
            chunk(0x0201, 20 + CONFIG, valueSize).put(type.toByte()).put(0).putShort(0).putInt(entry + 1).putInt(20 + CONFIG + 4 * (entry + 1))
            val config = ByteArray(CONFIG)
            ByteBuffer.wrap(config).order(ByteOrder.LITTLE_ENDIAN).putInt(0, CONFIG).putShort(30, width.toShort())
            out.put(config)
            repeat(entry) { out.putInt(-1) }
            out.putInt(0)
            // The entry with its name, and the value: a length in dp
            out.putShort(8).putShort(0).putInt(0)
            out.putShort(8).put(0).put(0x05).putInt(dp shl 8 or 1)
        }
        check(!out.hasRemaining()) { "${out.remaining()} bytes are missing" }
        return out.array()
    }

    /** All of them are plain letters, so each one is as many bytes as it has characters. */
    private fun strings(all: List<String>): ByteArray {
        val text = java.io.ByteArrayOutputStream()
        val starts = all.map { word ->
            text.size().also {
                text.write(word.length)
                text.write(word.length)
                text.write(word.toByteArray(Charsets.US_ASCII))
                text.write(0)
            }
        }
        while (text.size() % 4 != 0) text.write(0)
        val size = 28 + 4 * all.size + text.size()
        return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(0x0001).putShort(28).putInt(size)
            .putInt(all.size).putInt(0).putInt(0x100).putInt(if (all.isEmpty()) 0 else 28 + 4 * all.size).putInt(0)
            .apply { starts.forEach(::putInt) }.put(text.toByteArray()).array()
    }

    private const val PACKAGE = 288
    private const val CONFIG = 64
}
