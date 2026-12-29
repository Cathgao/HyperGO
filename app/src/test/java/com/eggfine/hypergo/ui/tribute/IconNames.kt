package com.eggfine.hypergo.ui.tribute

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Lets [AgeIcons] know what is in the downloaded pack, by the names of its files. The pictures themselves are empty. */
internal fun loadIconNames() {
    val pack = File.createTempFile("icons", ".zip")
    try {
        ZipOutputStream(pack.outputStream()).use { zip ->
            AgeIcons::class.java.getResourceAsStream("/flyme_icons.txt")!!.bufferedReader().forEachLine {
                zip.putNextEntry(ZipEntry(it))
                zip.closeEntry()
            }
            zip.putNextEntry(ZipEntry("com.example.other"))
            zip.closeEntry()
        }
        AgeIcons.load(pack)
    } finally {
        pack.delete()
    }
}
