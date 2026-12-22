package com.eggfine.hypergo.hook.core

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.res.Resources
import androidx.annotation.StringRes
import io.github.libxposed.api.XposedModule

/**
 * HyperGO's own string resources for use inside a hooked process, where `Context.getString` only
 * reaches the host app's resources. The text follows the host's language, not the one picked
 * inside HyperGO.
 */
object HookStrings {
    private val lock = Any()

    @Volatile
    private var moduleResources: Resources? = null
    private var loadFailed = false

    /** Falls back to the plain [args] if the module APK cannot be read from the host process. */
    fun get(module: XposedModule, context: Context, @StringRes id: Int, vararg args: Any): String {
        val resources = moduleResources ?: load(module, context)
        return resources?.let { res ->
            runCatching {
                if (args.isEmpty()) res.getString(id) else res.getString(id, *args)
            }.getOrNull()
        } ?: args.joinToString(" ")
    }

    private fun load(module: XposedModule, context: Context): Resources? = synchronized(lock) {
        moduleResources?.let { return it }
        if (loadFailed) return null
        runCatching {
            val info = ApplicationInfo(module.moduleApplicationInfo)
            if (info.publicSourceDir.isNullOrBlank()) info.publicSourceDir = info.sourceDir
            context.packageManager.getResourcesForApplication(info)
        }.onSuccess {
            moduleResources = it
        }.onFailure { t ->
            loadFailed = true
            HookLogger.warn(module, "module_resources_unavailable", "host=${context.packageName}", t)
        }.getOrNull()
    }
}
