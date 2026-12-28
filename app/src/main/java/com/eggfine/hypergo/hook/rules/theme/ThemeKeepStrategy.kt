package com.eggfine.hypergo.hook.rules.theme

import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.io.File

/**
 * Keeps imported themes and fonts, and the icons of [IconBridge], from being thrown away again.
 *
 * Theme Store is not the only one that asks for a licence. Half an hour after a start, and then every eight hours,
 * the system looks at every file in `/data/system/theme` itself and removes what no licence mentions. Verified
 * against HyperOS 4.0.6.0, `miui-framework.jar`: `ActivityManagerServiceImpl.finishBooting` starts `DrmBroadcast`,
 * whose alarm reaches `ThemeReceiver.validateTheme(Context, String, String, Map)`; what is in the map afterwards goes.
 *
 * Files that a licence does mention are left to the system: a trial that is over still ends.
 */
class ThemeKeepStrategy : HookStrategy {
    override val id = "theme_keep_imports"
    override val targetPackage = "system"
    override val isSystemServer = true

    override fun install(module: XposedModule, classLoader: ClassLoader, config: HookConfigStore): List<XposedInterface.HookHandle> {
        val receiver = ReflectHelper.loadClassOrNull(classLoader, "miui.drm.ThemeReceiver", module) ?: return emptyList()
        val validate = ReflectHelper.findMethodByNameOrR8(receiver, "validateTheme", 4) ?: run {
            HookLogger.warn(module, "method_missing", "id=$id method=validateTheme")
            return emptyList()
        }
        return listOfNotNull(
            ReflectHelper.hookAfter(module, id, validate) { chain, _ ->
                if (!config.moduleEnabled) return@hookAfter
                @Suppress("UNCHECKED_CAST")
                val invalid = chain.getArg(3) as? MutableMap<String, Any?> ?: return@hookAfter
                val keepAll = config.system.themeManager.restoreLocalThemeImport
                val kept = invalid.filter { (path, result) ->
                    isWithoutLicence(result?.toString()) && (keepAll || IconShelf.isOurs(File(path)))
                }.keys
                if (kept.isEmpty()) return@hookAfter
                HookLogger.info(module, "theme_kept", "files=${kept.joinToString { it.substringAfterLast('/') }}")
                invalid.keys.removeAll(kept)
            }
        )
    }

    internal companion object {
        private val WITHOUT_LICENCE = setOf(
            "DRM_ERROR_ASSET_NOT_MATCH",
            "DRM_ERROR_RIGHT_OBJECT_IS_NULL",
            "DRM_ERROR_RIGHT_FILE_NOT_EXISTS",
            "DRM_ERROR_UNKNOWN"
        )

        /** As opposed to one that is over, or was made out for another phone. */
        fun isWithoutLicence(result: String?): Boolean = result in WITHOUT_LICENCE
    }
}
