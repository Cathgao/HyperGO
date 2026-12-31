package com.eggfine.hypergo.ui.share

import android.content.Intent
import com.eggfine.hypergo.hook.core.AppShareContract
import java.io.File
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** An installed app as the files it consists of: the package, and the parts that a store has added for this phone. */
internal class AppPackage(private val packageName: String, label: String, private val version: String, val files: List<File>) {
    val label = label.ifBlank { packageName }

    /** Several files only install together, so they leave as one. */
    val isBundle get() = files.size > 1
    val size get() = files.sumOf { it.length() }
    val fileName get() = fileNameOf(label, version, packageName, if (isBundle) "apks" else "apk")

    companion object {
        fun from(intent: Intent): AppPackage? {
            val packageName = intent.getStringExtra(AppShareContract.EXTRA_PACKAGE) ?: return null
            val files = intent.getStringArrayExtra(AppShareContract.EXTRA_FILES)?.map(::File).orEmpty()
            if (files.isEmpty()) return null
            return AppPackage(
                packageName, intent.getStringExtra(AppShareContract.EXTRA_LABEL).orEmpty(),
                intent.getStringExtra(AppShareContract.EXTRA_VERSION).orEmpty(), files
            )
        }

        /** The name that the receiver sees, without what a file name cannot have on some system. */
        fun fileNameOf(label: String, version: String, packageName: String, extension: String): String {
            fun clean(text: String, length: Int): String {
                val kept = buildString {
                    text.codePoints().forEach {
                        when {
                            // Nobody sees these, but they can turn the rest of the name around.
                            Character.getType(it) == Character.FORMAT.toInt() -> Unit
                            Character.isISOControl(it) || it < 128 && it.toChar() in "\\/:*?\"<>|" -> append(' ')
                            else -> appendCodePoint(it)
                        }
                    }
                }
                val short = kept.split(' ').filter(String::isNotEmpty).joinToString(" ").trim('.', ' ').take(length)
                // Never half of an emoji.
                return if (short.lastOrNull()?.isHighSurrogate() == true) short.dropLast(1) else short
            }
            val name = clean(label, 60).ifEmpty { packageName }
            val number = clean(version, 40)
            return (if (number.isEmpty()) name else "${name}_$number") + ".$extension"
        }

        /**
         * Puts [files] into one `.apks`. Packages are compressed already, so they are only stored, and because the checksum comes
         * before the content every file is read twice. [onBytes] gets what has been read; an exception from it ends the work.
         * [target] is closed in any case, which the zip alone does not do when it ends within a file.
         */
        fun bundle(files: List<File>, target: OutputStream, onBytes: (Long) -> Unit) {
            val buffer = ByteArray(1 shl 18)
            var total = 0L
            fun File.readAll(use: (Int) -> Unit) = inputStream().use { input ->
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    use(count)
                    total += count
                    onBytes(total)
                }
            }
            target.use {
                ZipOutputStream(it).use { zip ->
                    zip.setMethod(ZipOutputStream.STORED)
                    for (file in files) {
                        val sum = CRC32()
                        var length = 0L
                        file.readAll { count ->
                            sum.update(buffer, 0, count)
                            length += count
                        }
                        zip.putNextEntry(ZipEntry(file.name).apply {
                            size = length
                            compressedSize = length
                            crc = sum.value
                        })
                        file.readAll { count -> zip.write(buffer, 0, count) }
                        zip.closeEntry()
                    }
                }
            }
        }
    }
}
