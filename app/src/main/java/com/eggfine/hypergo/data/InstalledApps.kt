package com.eggfine.hypergo.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator

data class InstalledApp(val packageName: String, val label: String)

/** The apps on this phone that HyperGO can see. */
object InstalledApps {

    private val SEPARATORS = charArrayOf(',', ';', '\n', '\r', ' ', '\t')

    /** HyperOS asks the user before an app may read the list of installed apps. */
    const val LIST_PERMISSION = "com.android.permission.GET_INSTALLED_APPS"

    fun needsPermission(context: Context): Boolean =
        context.checkSelfPermission(LIST_PERMISSION) != PackageManager.PERMISSION_GRANTED &&
            runCatching { context.packageManager.getPermissionInfo(LIST_PERMISSION, 0) }.isSuccess

    /** With [launchable] only the apps that can be opened from the home screen. */
    suspend fun load(context: Context, launchable: Boolean = false): List<InstalledApp> = withContext(Dispatchers.IO) {
        val packageManager = context.packageManager
        val launchers = if (!launchable) null else runCatching {
            packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .mapTo(hashSetOf()) { it.activityInfo.packageName }
        }.getOrNull()
        val collator = Collator.getInstance(context.resources.configuration.locales[0])
        runCatching { packageManager.getInstalledApplications(0) }.getOrDefault(emptyList())
            .filter { it.packageName != context.packageName && (launchers == null || it.packageName in launchers) }
            .map { InstalledApp(it.packageName, it.loadLabel(packageManager).toString()) }
            .sortedWith(compareBy(collator) { it.label })
    }

    /** The app's name, or the package name if the app is not visible on this phone. */
    fun label(context: Context, packageName: String): String = runCatching {
        val packageManager = context.packageManager
        packageManager.getApplicationInfo(packageName, 0).loadLabel(packageManager).toString()
    }.getOrDefault(packageName)

    /** Splits a stored list the same way the hooks do. */
    fun parsePackages(value: String): List<String> =
        value.split(*SEPARATORS).filter { it.isNotEmpty() }.distinct()

    fun formatPackages(packages: List<String>): String = packages.joinToString(",")
}
