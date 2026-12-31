package com.eggfine.hypergo.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.eggfine.hypergo.hook.core.packageList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator

data class InstalledApp(val packageName: String, val label: String)

/** The apps on this phone that HyperGO can see. */
object InstalledApps {

    /** HyperOS asks the user before an app may read the list of installed apps. */
    const val LIST_PERMISSION = "com.android.permission.GET_INSTALLED_APPS"

    fun needsPermission(context: Context): Boolean =
        context.checkSelfPermission(LIST_PERMISSION) != PackageManager.PERMISSION_GRANTED &&
            runCatching { context.packageManager.getPermissionInfo(LIST_PERMISSION, 0) }.isSuccess

    /**
     * With [launchable] only the apps that can be opened from the home screen, and with [inTextMenu] only those with an
     * entry in the menu on selected text. The ones that HyperGO hides there are not among them.
     */
    suspend fun load(context: Context, launchable: Boolean = false, inTextMenu: Boolean = false): List<InstalledApp> = withContext(Dispatchers.IO) {
        val packageManager = context.packageManager
        val wanted = when {
            launchable -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            inTextMenu -> Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain")
            else -> null
        }
        val offering = wanted?.let { intent ->
            runCatching { packageManager.queryIntentActivities(intent, 0).mapTo(hashSetOf()) { it.activityInfo.packageName } }.getOrNull()
        }
        val collator = Collator.getInstance(context.resources.configuration.locales[0])
        runCatching { packageManager.getInstalledApplications(0) }.getOrDefault(emptyList())
            .filter { it.packageName != context.packageName && (offering == null || it.packageName in offering) }
            .map { InstalledApp(it.packageName, it.loadLabel(packageManager).toString()) }
            .sortedWith(compareBy(collator) { it.label })
    }

    /** The app's name, or the package name if the app is not visible on this phone. */
    fun label(context: Context, packageName: String): String = runCatching {
        val packageManager = context.packageManager
        packageManager.getApplicationInfo(packageName, 0).loadLabel(packageManager).toString()
    }.getOrDefault(packageName)

    /** Splits a stored list the same way the hooks do. */
    fun parsePackages(value: String): List<String> = packageList(value)

    fun formatPackages(packages: List<String>): String = packages.joinToString(",")
}
