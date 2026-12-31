package com.eggfine.hypergo.hook.rules.home

import android.content.pm.ActivityInfo
import android.os.Binder
import com.eggfine.hypergo.hook.core.AppIconNames
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/** The list with what [change] makes of its items, or `null` when it leaves every one of them alone. */
internal fun <T : Any> changeSome(items: List<T>, change: (T) -> T?): List<T>? {
    var isChanged = false
    val all = items.map { item -> change(item)?.also { isChanged = true } ?: item }
    return all.takeIf { isChanged }
}

/**
 * Tells the launcher other names for apps, and nobody else.
 *
 * The launcher of HyperOS 4 has no Java code and asks the system for names in two ways. `libapp_launcher.so` takes the activities from
 * `LauncherAppsService` for the app drawer and for icons that are new. For every icon on the home screen `checkAppLabel` in `libapp.so`
 * then calls `IPackageManager.getActivityInfo`, and what comes back replaces the title that the launcher has stored. So both have to
 * give the same name, and without the second one the old name would be back at once. In both, `nonLocalizedLabel` goes before the
 * label from the resources of the app.
 *
 * The launcher only asks when it starts and when the app is updated. The names of apps without another one are never touched.
 */
class AppIconNameStrategy : HookStrategy {
    override val id = "rename_app_icons"
    override val targetPackage = "system"
    override val isSystemServer = true

    // Not only with names in the list, so that the first one needs no reboot.
    override fun isEnabled(config: HookConfigStore) = config.moduleEnabled

    @Volatile
    private var known: Pair<String, Map<String, String>> = "" to emptyMap()

    override fun install(module: XposedModule, classLoader: ClassLoader, config: HookConfigStore): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        // Every app asks for activities all the time, so phones without a renamed icon are left alone.
        config.whenSystemNeeds({ it.shareSearchNfc.appIconNames.isNotEmpty() }) { hookSystem(module, classLoader, config, handles) }
        return handles
    }

    private fun hookSystem(
        module: XposedModule, classLoader: ClassLoader, config: HookConfigStore, handles: MutableList<XposedInterface.HookHandle>
    ) {
        val packages = ReflectHelper.loadClassOrNull(classLoader, PACKAGES, module) ?: return
        val service = ReflectHelper.loadClassOrNull(classLoader, SERVICE, module) ?: return
        val internal = ReflectHelper.loadClassOrNull(classLoader, LAUNCHER_INFO, module) ?: return
        val newInfo = internal.declaredConstructors.find { it.parameterCount == 4 && it.parameterTypes[0] == ActivityInfo::class.java }
        if (newInfo == null) {
            HookLogger.warn(module, "method_missing", "id=$id method=${internal.simpleName}")
            return
        }
        newInfo.isAccessible = true

        fun hook(owner: Class<*>, name: String, action: (XposedInterface.Chain) -> Any?): XposedInterface.HookHandle? {
            val method = ReflectHelper.findMethodByNameOrR8(owner, name, 3)
            if (method == null) HookLogger.warn(module, "method_missing", "id=$id method=$name")
            return method?.let { ReflectHelper.hookSafe(module, "${id}_$name", it, onIntercept = action) }
        }

        /** What is in [item] belongs to the system, so the launcher gets a copy. */
        fun renamed(item: Any, names: Map<String, String>): Any? {
            val info = ReflectHelper.invokeMethod(item, "getActivityInfo") as? ActivityInfo ?: return null
            val name = names[info.packageName] ?: return null
            return newInfo.newInstance(
                copyOf(info, name), ReflectHelper.invokeMethod(item, "getIncrementalStatesInfo"),
                ReflectHelper.invokeMethod(item, "getUser"), ReflectHelper.invokeMethod(item, "supportsMultiInstance")
            )
        }

        // The original runs first every time: it also checks who is calling. Many apps ask this one, so the caller is looked up last.
        val activity = hook(packages, "getActivityInfo") { chain ->
            val info = chain.proceed()
            val names = names(config)
            if (names.isEmpty() || info !is ActivityInfo) return@hook info
            val name = names[info.packageName] ?: return@hook info
            if (isLauncher(chain.thisObject)) copyOf(info, name) else info
        } ?: return
        val list = hook(service, "getLauncherActivities") { chain ->
            val result = chain.proceed()
            val names = names(config)
            if (names.isEmpty() || result == null || chain.getArg(0) != LAUNCHER) return@hook result
            val items = (ReflectHelper.invokeMethod(result, "getList") as? List<*>)?.filterNotNull() ?: return@hook result
            changeSome(items) { renamed(it, names) }?.let { result.javaClass.getConstructor(List::class.java).newInstance(it) } ?: result
        }
        val single = hook(service, "resolveLauncherActivityInternal") { chain ->
            val result = chain.proceed()
            val names = names(config)
            if (names.isEmpty() || result == null || chain.getArg(0) != LAUNCHER) result else renamed(result, names) ?: result
        }
        handles += listOfNotNull(activity, list, single)
    }

    private fun names(config: HookConfigStore): Map<String, String> {
        if (!config.moduleEnabled) return emptyMap()
        val text = config.system.shareSearchNfc.appIconNames
        return (known.takeIf { it.first == text } ?: (text to AppIconNames.parse(text)).also { known = it }).second
    }

    /** The launcher shares its uid with no other app. */
    private fun isLauncher(packages: Any?): Boolean =
        (ReflectHelper.invokeMethod(packages, "getPackagesForUid", Binder.getCallingUid()) as? Array<*>)?.contains(LAUNCHER) == true

    private fun copyOf(info: ActivityInfo, name: String) = ActivityInfo(info).apply { nonLocalizedLabel = name }

    private companion object {
        const val PACKAGES = "com.android.server.pm.IPackageManagerBase"
        const val SERVICE = "com.android.server.pm.LauncherAppsService\$LauncherAppsImpl"
        const val LAUNCHER_INFO = "android.content.pm.LauncherActivityInfoInternal"
        const val LAUNCHER = "com.miui.home"
    }
}
