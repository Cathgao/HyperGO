package com.eggfine.hypergo.data

import android.os.Build

/** The HyperOS on this phone. HyperGO is only made for version 4. */
data class OsVersion(
    /** As the phone shows it. */
    val name: String,
    val isHyperOs4: Boolean
) {
    companion object {
        fun read(): OsVersion = of(
            code = readSystemProp("ro.mi.os.version.code"),
            versionName = readSystemProp("ro.mi.os.version.name"),
            incremental = readSystemProp("ro.mi.os.version.incremental"),
            fallback = readSystemProp("ro.build.version.incremental").ifBlank { Build.DISPLAY }
        )

        internal fun of(code: String, versionName: String, incremental: String, fallback: String) = OsVersion(
            name = incremental.ifBlank { fallback },
            isHyperOs4 = code == "4" ||
                versionName.startsWith("OS4", ignoreCase = true) ||
                incremental.startsWith("OS4", ignoreCase = true) ||
                incremental.startsWith("4.")
        )
    }
}

internal fun readSystemProp(key: String): String = runCatching {
    Class.forName("android.os.SystemProperties")
        .getMethod("get", String::class.java, String::class.java)
        .invoke(null, key, "") as? String
}.getOrNull().orEmpty().trim()
