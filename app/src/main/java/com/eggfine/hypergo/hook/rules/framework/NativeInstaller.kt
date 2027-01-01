package com.eggfine.hypergo.hook.rules.framework

import android.content.pm.ResolveInfo
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

private const val ANDROID = "com.android.packageinstaller"
private const val XIAOMI = "com.miui.packageinstaller"

/** Lets Android ask the user. */
internal const val ASK = -1

/**
 * Which of [packages] opens, as they can all do it equally well and the user has no default among them.
 * Null leaves it to HyperOS, which is for everything that is not about its two installers.
 */
internal fun chooseInstaller(packages: List<String?>, isOn: Boolean): Int? {
    val android = packages.indexOf(ANDROID)
    val xiaomi = packages.indexOf(XIAOMI)
    return when {
        android < 0 || xiaomi < 0 -> null
        // The other one stays until the next start.
        !isOn -> xiaomi
        packages.all { it == ANDROID || it == XIAOMI } -> android
        else -> ASK
    }
}

/**
 * HyperOS comes with the installer of Android, but takes it away from the user with every start
 * (`updateDefaultPkgInstallerLocked`), and has its own one open every APK (`hookChooseBestActivity`).
 *
 * Both ask `isCTS` whether to do the opposite. Hooking that is of no use: in 4.0.6 and 4.0.10 it is compiled into the
 * first of them, which never calls it. It would also change what the system thinks of every other installer.
 */
internal class NativeInstaller(private val id: String) {
    @Volatile
    private var isThere = false

    fun install(
        module: XposedModule,
        service: Class<*>,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        fun isOn() = config.moduleEnabled && config.system.framework.useNativePackageInstaller

        ReflectHelper.findMethodByNameOrR8(service, "updateDefaultPkgInstallerLocked", 0)?.let { method ->
            ReflectHelper.hookAfter(module, "${id}_keep_native_installer", method) { chain, _ ->
                if (isOn()) isThere = bringBackNativeInstaller(chain.thisObject)
            }?.let(handles::add)
        }
        ReflectHelper.findMethodByNameOrR8(service, "hookChooseBestActivity", 6)
            ?.takeIf { it.returnType == ResolveInfo::class.java }
            ?.let { method ->
                ReflectHelper.hookSafe(module, "${id}_choose_installer", method) { chain ->
                    val found = (chain.getArg(3) as? List<*>)?.filterIsInstance<ResolveInfo>().orEmpty()
                    val equal = found.takeWhile { it.priority == found[0].priority }
                    when (val choice = chooseInstaller(equal.map { it.activityInfo?.packageName }, isOn())) {
                        null -> chain.proceed()
                        // Android's own chooser, which the caller puts up when it gets this back.
                        ASK -> chain.getArg(5)
                        else -> equal[choice]
                    }
                }?.let(handles::add)
            }
        // Asked for when there is more than one. It confirms what other apps install and removes them.
        ReflectHelper.findMethodExactOrR8(service, "getCurrentPackageInstaller")
            ?.takeIf { it.returnType == String::class.java }
            ?.let { method ->
                ReflectHelper.hookSafe(module, "${id}_native_installer", method) { chain ->
                    if (isOn() && isThere) ANDROID else chain.proceed()
                }?.let(handles::add)
            }
    }
}

/** Undoes that HyperOS has marked it as not installed for the main user. The answer is whether it is there now. */
internal fun bringBackNativeInstaller(service: Any?): Boolean {
    val settings = ReflectHelper.getFieldValue<Any>(service, "mPkgSettings")
    val packages = ReflectHelper.getFieldValue<Any>(settings, "mPackages")
    val installer = ReflectHelper.invokeMethod(packages, "get", ANDROID) ?: return false
    ReflectHelper.invokeMethod(installer, "setInstalled", true, 0)
    return ReflectHelper.invokeMethod(installer, "getInstalled", 0) == true
}
