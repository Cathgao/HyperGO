package com.eggfine.hypergo.data

import android.annotation.SuppressLint
import android.os.Build
import com.eggfine.hypergo.data.FrameworkStatus

/** What a report has to name about the phone. */
object DeviceInfo {
    /** "Xiaomi 17 Pro" */
    val model: String by lazy {
        property("ro.product.marketname").ifBlank { property("ro.product.odm.marketname") }.ifBlank { Build.MODEL.orEmpty() }
    }

    /** "OS4.0.6.0.XBLCNXM" */
    val osVersion: String by lazy {
        property("ro.mi.os.version.incremental").ifBlank { property("ro.build.version.incremental") }.ifBlank { Build.DISPLAY.orEmpty() }
    }

    /** "LSPosed 2.2.3 (API 102)" */
    fun describe(framework: FrameworkStatus): String = if (framework.isBound) {
        "${framework.frameworkName.ifBlank { "LSPosed" }} ${framework.frameworkVersion} (API ${framework.apiVersion})".replace("  ", " ")
    } else {
        ""
    }

    @SuppressLint("PrivateApi")
    fun property(key: String): String = runCatching {
        Class.forName("android.os.SystemProperties")
            .getMethod("get", String::class.java, String::class.java)
            .invoke(null, key, "") as? String
    }.getOrNull().orEmpty().trim()
}
