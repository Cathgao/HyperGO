package com.eggfine.hypergo.alive

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Process
import android.provider.Settings
import android.util.Log

/**
 * HyperOS has a permission of its own for live wallpapers, off by default. Without it the wallpaper setting
 * of the system closes again at once and says nothing.
 */
internal object WallpaperAccess {
    private const val HYPEROS_OP = 10045

    /** Other systems do not know this permission and do not need it. */
    fun missing(context: Context): Boolean = runCatching {
        val int = Int::class.javaPrimitiveType
        val mode = AppOpsManager::class.java.getMethod("checkOpNoThrow", int, int, String::class.java)
            .invoke(context.getSystemService(AppOpsManager::class.java), HYPEROS_OP, Process.myUid(), context.packageName)
        mode != AppOpsManager.MODE_ALLOWED
    }.onFailure { Log.i("HyperGoAlive", "no live wallpaper permission here: ${it.cause ?: it}") }.getOrDefault(false)

    fun openSettings(context: Context): Boolean {
        val editor = Intent("miui.intent.action.APP_PERM_EDITOR").setPackage("com.miui.securitycenter")
            .putExtra("extra_pkgname", context.packageName)
        val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        return listOf(editor, details).any { runCatching { context.startActivity(it) }.isSuccess }
    }
}
