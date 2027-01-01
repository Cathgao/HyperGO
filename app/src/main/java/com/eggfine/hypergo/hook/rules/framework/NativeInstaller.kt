package com.eggfine.hypergo.hook.rules.framework

import android.content.Intent
import android.content.pm.ResolveInfo
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

private const val ANDROID = "com.android.packageinstaller"
private const val XIAOMI = "com.miui.packageinstaller"
private const val USER_RANGE = 100_000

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

/** Who confirms what another app installs. Only the main user has the installer of Android. Null leaves it as it is. */
internal fun confirmingInstaller(asked: String?, user: Int?, isOn: Boolean): String? =
    ANDROID.takeIf { isOn && user == 0 && asked == XIAOMI }

/** Whether [uid] is one of the two installers of the system for its own user, and not just any app that wants to remove another. */
internal fun isSystemInstaller(uid: Int, uidOf: (String) -> Int?): Boolean =
    uid > 0 && (uidOf(ANDROID) == uid || uidOf(XIAOMI) == uid)

/**
 * HyperOS comes with the installer of Android, but takes it away from the main user with every start
 * (`updateDefaultPkgInstallerLocked`), and has its own one open every APK (`hookChooseBestActivity`).
 *
 * Both ask `isCTS` whether to do the opposite. Hooking that is of no use: in 4.0.6 and 4.0.10 it is compiled into the
 * first of them, which never calls it. It would also change what the system thinks of every other installer.
 *
 * The system keeps the one of HyperOS as its required installer, as that is for all users and other ones have no other.
 */
internal class NativeInstaller(private val id: String) {
    @Volatile
    private var isThere = false

    /** The user of the session that is about to ask for a confirmation on this thread. */
    private val asking = ThreadLocal<Int?>()

    fun install(
        module: XposedModule,
        service: Class<*>,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        fun isOn() = config.moduleEnabled && config.system.framework.useNativePackageInstaller

        val loader = service.classLoader ?: return
        val packageManager = ReflectHelper.loadClassOrNull(loader, "com.android.server.pm.PackageManagerService", module) ?: return
        // With two of them, the second asks for the default of the user. That reads settings, which are not there so early.
        val required = listOf("getRequiredInstallerLPr", "getRequiredUninstallerLPr").map { name ->
            ReflectHelper.findMethodByNameOrR8(packageManager, name, 1)?.takeIf { it.returnType == String::class.java } ?: return
        }
        // It is only brought back if all of these are there as well.
        val choose = ReflectHelper.findMethodByNameOrR8(service, "hookChooseBestActivity", 6)
            ?.takeIf { it.returnType == ResolveInfo::class.java } ?: return
        val mayRemove = ReflectHelper.findMethodByNameOrR8(service, "isCallerAllowedToSilentlyUninstall", 2)
            ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType } ?: return
        val update = ReflectHelper.findMethodByNameOrR8(service, "updateDefaultPkgInstallerLocked", 0) ?: return

        ReflectHelper.hookSafe(module, "${id}_choose_installer", choose) { chain ->
            if (!isThere) return@hookSafe chain.proceed()
            val found = (chain.getArg(3) as? List<*>)?.filterIsInstance<ResolveInfo>().orEmpty()
            val equal = found.takeWhile { it.priority == found[0].priority }
            when (val choice = chooseInstaller(equal.map { it.activityInfo?.packageName }, isOn())) {
                null -> chain.proceed()
                // Android's own chooser, which the caller puts up when it gets this back.
                ASK -> chain.getArg(5)
                else -> equal[choice]
            }
        }?.let(handles::add) ?: return
        ReflectHelper.hookSafe(module, "${id}_installer_may_remove", mayRemove) { chain ->
            val isAllowed = chain.proceed()
            if (isAllowed == true || !isThere) return@hookSafe isAllowed
            val uid = chain.getArg(1) as Int
            isSystemInstaller(uid) { name ->
                ReflectHelper.invokeMethod(chain.getArg(0), "getPackageUid", name, 0L, uid / USER_RANGE) as? Int
            }
        }?.let(handles::add) ?: return
        for (method in required) {
            ReflectHelper.hookSafe(module, "${id}_${method.name}", method) { chain ->
                if (isThere) XIAOMI else chain.proceed()
            }?.let(handles::add) ?: return
        }
        ReflectHelper.hookAfter(module, "${id}_keep_native_installer", update) { chain, _ ->
            // The system has taken the one of Android itself while its optimization is switched off.
            val isXiaomi = ReflectHelper.getFieldValue<String>(chain.thisObject, "mCurrentPackageInstaller") == XIAOMI
            // Once switched off, it stays until the next start and still has to be passed over.
            isThere = isXiaomi && if (isOn()) bringBackNativeInstaller(chain.thisObject) else isThere
        }?.let(handles::add)

        confirmForMainUser(module, loader, handles) { isOn() && isThere }
    }

    /** Where this does not work, the installer of HyperOS goes on confirming. */
    private fun confirmForMainUser(
        module: XposedModule,
        loader: ClassLoader,
        handles: MutableList<XposedInterface.HookHandle>,
        isOn: () -> Boolean
    ) {
        val session = ReflectHelper.loadClassOrNull(loader, "com.android.server.pm.PackageInstallerSession", module) ?: return
        val ask = ReflectHelper.findMethodByNameOrR8(session, "sendPendingUserActionIntent", 1) ?: return
        val send = ReflectHelper.findMethodByNameOrR8(session, "sendOnUserActionRequired", 4) ?: return
        ReflectHelper.hookSafe(module, "${id}_confirm_user", ask) { chain ->
            asking.set(ReflectHelper.getFieldValue<Int>(chain.thisObject, "userId"))
            try {
                chain.proceed()
            } finally {
                asking.remove()
            }
        }?.let(handles::add) ?: return
        ReflectHelper.hookBefore(module, "${id}_confirm_installer", send) { chain ->
            val intent = chain.getArg(3) as? Intent
            confirmingInstaller(intent?.`package`, asking.get(), isOn())?.let { intent?.setPackage(it) }
        }?.let(handles::add)
    }
}

/**
 * Undoes that HyperOS has marked it as not installed for the main user. The answer is whether it is there now.
 *
 * Where the system does not tell, nothing is changed: with two installers that nobody knows about, it would look for the default
 * of the user while it starts, and not get through.
 */
internal fun bringBackNativeInstaller(service: Any?): Boolean {
    val settings = ReflectHelper.getFieldValue<Any>(service, "mPkgSettings")
    val packages = ReflectHelper.getFieldValue<Any>(settings, "mPackages")
    val installer = ReflectHelper.invokeMethod(packages, "get", ANDROID) ?: return false
    if (ReflectHelper.invokeMethod(installer, "getInstalled", 0) !is Boolean) return false
    ReflectHelper.invokeMethod(installer, "setInstalled", true, 0)
    return ReflectHelper.invokeMethod(installer, "getInstalled", 0) == true
}
