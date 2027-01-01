package com.eggfine.hypergo.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import java.io.File
import java.util.zip.ZipFile

/** Another LSPosed module; [scopes] is empty when it does not say which apps it changes. */
internal data class OtherModule(val name: String, val packageName: String, val version: String, val scopes: Set<String>)

/**
 * The other modules on this phone. Two that change the same place undo each other, which looks like an error of either.
 * Only for the report file, and only when the user wants it there. It names no module that leaves the apps of HyperGO alone.
 */
internal object OtherModules {
    private const val ENTRY = "META-INF/xposed/java_init.list"
    private const val SCOPES = "META-INF/xposed/scope.list"

    /** `null` when HyperOS keeps the list of apps to itself. Takes a moment, as every app has to be opened. */
    fun find(context: Context): List<OtherModule>? {
        if (InstalledApps.needsPermission(context)) return null
        val packages = context.packageManager
        val installed = runCatching { packages.getInstalledPackages(PackageManager.GET_META_DATA) }.getOrNull() ?: return null
        // The report matters more than any one of them.
        return installed.filter { it.packageName != context.packageName }.mapNotNull { runCatching { read(packages, it) }.getOrNull() }
    }

    private fun read(packages: PackageManager, found: PackageInfo): OtherModule? {
        val app = found.applicationInfo?.takeIf { it.flags and ApplicationInfo.FLAG_SYSTEM == 0 } ?: return null
        val scopes = listOfNotNull(app.sourceDir?.let { scopesIn(File(it)) }, scopesOf(packages, app)).ifEmpty { return null }
        return OtherModule(app.loadLabel(packages).toString(), app.packageName, found.versionName.orEmpty(), scopes.flatten().toSet())
    }

    /** Of a module for the new API, which says so inside its package; `null` when [apk] is none. */
    fun scopesIn(apk: File): Set<String>? = runCatching {
        ZipFile(apk).use { zip ->
            if (zip.getEntry(ENTRY) == null) return null
            val list = zip.getEntry(SCOPES) ?: return emptySet()
            zip.getInputStream(list).bufferedReader().readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.toSet()
        }
    }.getOrNull()

    /** Of a module for the old API, which says so in its manifest; `null` when [app] is none. */
    private fun scopesOf(packages: PackageManager, app: ApplicationInfo): Set<String>? {
        val data = app.metaData?.takeIf { it.containsKey("xposedminversion") || it.containsKey("xposedmodule") } ?: return null
        return runCatching {
            val list = data.getInt("xposedscope")
            if (list != 0) packages.getResourcesForApplication(app).getStringArray(list).toSet() else data.getString("xposedscope")?.split(';')?.toSet()
        }.getOrNull().orEmpty()
    }

    /** For the developer. [own] are the scopes of HyperGO. */
    fun describe(modules: List<OtherModule>?, own: Set<String>): String {
        if (modules == null) return "取不到，没有读取应用列表的权限"
        // Both names are in use for the system.
        val same = modules.filter { module -> module.scopes.any { (if (it == "android") "system" else it) in own } }
        val silent = modules.count { it.scopes.isEmpty() }
        return same.joinToString("、") { "${it.name} ${it.version}（${it.packageName}）" }.ifEmpty { "没看到" } +
            if (silent > 0) "。另有 $silent 个模块没写明改哪些应用" else ""
    }
}
