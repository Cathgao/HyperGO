package com.eggfine.hypergo.data

import android.content.Context
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.hook.core.SystemModuleCatalog

/** The scopes HyperGO works in, as far as this phone has them. */
object ModuleScopes {
    /** The system app that runs the rear display; phones without one do not have it. */
    private const val REAR_DISPLAY = "com.xiaomi.subscreencenter"

    private const val SYSTEM = "system"

    @Volatile
    private var known: Set<String>? = null

    /** LSPosed cannot select an app that is not there. */
    private val installed: Set<String> get() = known ?: readInstalled()

    /** Looks for all of them, also those that are disabled. The manifest makes them visible to HyperGO. Takes a moment. */
    fun readInstalled(): Set<String> {
        val context = HyperGoApp.instance
        return SystemModuleCatalog.declaredScopes.map { it.first }.filterTo(HashSet()) { it == SYSTEM || context.isInstalled(it) }.also { known = it }
    }

    /** Looks for all of them, which takes a moment. */
    fun prepare() {
        installed
    }

    /** Asked for before the first page is there, so it does not look for the others. */
    val hasRearDisplay: Boolean by lazy { HyperGoApp.instance.isInstalled(REAR_DISPLAY) }

    /** Packages and their labels; a scope that is [selected] is there in any case. */
    fun available(selected: Collection<String>): List<Pair<String, Int>> =
        SystemModuleCatalog.declaredScopes.filter { (scope, _) -> scope in installed || scope in selected }

    fun isSelected(scope: String, selected: Collection<String>): Boolean =
        // LSPosed calls the system either way.
        scope in selected || (scope == SYSTEM && "android" in selected)

    /** What is recommended and could be selected in LSPosed, but is not. */
    fun missing(selected: Collection<String>): List<String> =
        available(selected).map { it.first }.filterNot { isSelected(it, selected) }

    /** "55/56" */
    fun ratio(selected: Collection<String>): Pair<Int, Int> {
        val all = available(selected).size
        return all - missing(selected).size to all
    }

    private fun Context.isInstalled(packageName: String): Boolean =
        runCatching { packageManager.getPackageInfo(packageName, 0) }.isSuccess
}
