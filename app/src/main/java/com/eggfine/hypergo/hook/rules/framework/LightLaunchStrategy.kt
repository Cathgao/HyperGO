package com.eggfine.hypergo.hook.rules.framework

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.WindowChoice
import com.eggfine.hypergo.hook.core.WindowScene
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/** Classify the final, resolved cross-app launch. Never examine the shared text or URL. */
internal fun lightScene(action: String?, scheme: String?, target: String): WindowScene? = when {
    action == Intent.ACTION_MAIN || action == Intent.ACTION_CHOOSER || action == null -> null
    action == Intent.ACTION_SEND || action == Intent.ACTION_SEND_MULTIPLE -> WindowScene.SHARE
    action == Intent.ACTION_PROCESS_TEXT || action == Intent.ACTION_WEB_SEARCH || action == Intent.ACTION_SEARCH -> WindowScene.TEXT
    target == "com.android.settings" -> when (action) {
        "android.settings.SETTINGS", "android.settings.APPLICATION_DETAILS_SETTINGS", "android.settings.WIFI_SETTINGS",
        "android.settings.BLUETOOTH_SETTINGS", "android.settings.LOCATION_SOURCE_SETTINGS",
        "android.settings.APP_NOTIFICATION_SETTINGS", "android.settings.CHANNEL_NOTIFICATION_SETTINGS",
        "android.settings.DISPLAY_SETTINGS", "android.settings.SOUND_SETTINGS", "android.settings.WIRELESS_SETTINGS" -> WindowScene.SETTINGS
        else -> null
    }
    action == Intent.ACTION_VIEW && (scheme == "https" || scheme == "http") -> WindowScene.LINK
    action == Intent.ACTION_VIEW -> WindowScene.OTHER
    else -> null
}

internal const val LIGHT_LAUNCH_ACTION = "com.eggfine.hypergo.LIGHT_TASK_STARTED"

/**
 * Android 17 ActivityStarter.startActivityUnchecked(ActivityRecord, ActivityRecord, …,
 * ActivityOptions, Task, TaskFragment, …). All normal resolution, caller and URI grant
 * checks stay in the platform. Do not replace a requested display, task, or result flow.
 */
class LightLaunchStrategy : HookStrategy {
    override val id = "flyme_light_launch"
    override val targetPackage = "system"
    override val isSystemServer = true
    override fun isEnabled(config: HookConfigStore) = config.moduleEnabled

    override fun install(module: XposedModule, classLoader: ClassLoader, config: HookConfigStore): List<XposedInterface.HookHandle> {
        val starter = ReflectHelper.loadClassOrNull(classLoader, "com.android.server.wm.ActivityStarter", module)
            ?: return emptyList()
        val method = starter.declaredMethods.singleOrNull { m ->
            val p = m.parameterTypes
            m.name == "startActivityUnchecked" && p.size >= 8 && p[0].simpleName == "ActivityRecord" &&
                p[1] == p[0] && p[5] == ActivityOptions::class.java && p[6].simpleName == "Task" && p[7].simpleName == "TaskFragment"
        } ?: run {
            HookLogger.warn(module, "method_missing", "id=$id method=startActivityUnchecked")
            return emptyList()
        }
        val int = Int::class.javaPrimitiveType!!
        val mode = ReflectHelper.findMethodExactOrR8(ActivityOptions::class.java, "setLaunchWindowingMode", int)
            ?: return emptyList()
        val main = Handler(Looper.getMainLooper())
        return listOfNotNull(ReflectHelper.hookSafe(module, id, method) { chain ->
            val settings = config.system.flyme
            if (!config.moduleEnabled || !settings.light || chain.getArg(6) != null || chain.getArg(7) != null)
                return@hookSafe chain.proceed()
            val record = chain.getArg(0) ?: return@hookSafe chain.proceed()
            val intent = ReflectHelper.getFieldValue<Intent>(record, "intent") ?: return@hookSafe chain.proceed()
            val target = intent.component?.packageName ?: return@hookSafe chain.proceed()
            val scene = lightScene(intent.action, intent.scheme, target) ?: return@hookSafe chain.proceed()
            val source = chain.getArg(1)
            val caller = ReflectHelper.getFieldValue<String>(record, "launchedFromPackage") ?: return@hookSafe chain.proceed()
            val from = ReflectHelper.getFieldValue<String>(source, "packageName")
                ?.takeUnless { it == "android" || it == "com.android.intentresolver" } ?: caller
            if (source == null && scene != WindowScene.SHARE || from == "com.android.systemui" ||
                ReflectHelper.getFieldValue<Any>(record, "resultTo") != null ||
                ReflectHelper.getFieldValue<Int>(record, "mUserId") != 0 ||
                ReflectHelper.getFieldValue<Any>(ReflectHelper.getFieldValue<Any>(chain.thisObject, "mRequest"),
                    "originatingPendingIntent") != null
            ) return@hookSafe chain.proceed()
            val choice = settings.choose(from, target, scene)
            if (choice == WindowChoice.SYSTEM) return@hookSafe chain.proceed()
            val previous = chain.getArg(5) as? ActivityOptions
            if (previous != null && ((ReflectHelper.invokeMethod(previous, "getLaunchWindowingMode") as? Int ?: 0) != 0 ||
                    (ReflectHelper.invokeMethod(previous, "getLaunchTaskId") as? Int ?: -1) >= 0 ||
                    previous.launchDisplayId > 0 || previous.launchBounds != null)
            ) return@hookSafe chain.proceed()
            val options = previous ?: ActivityOptions.makeBasic()
            mode.invoke(options, 5)
            ReflectHelper.invokeMethod(options, "setMiuiConfigFlag", 2)
            if (settings.openScale > 0) {
                ReflectHelper.invokeMethod(ReflectHelper.invokeMethod(options, "getActivityOptionsInjector"),
                    "setFreeformScale", settings.openScale / 100f)
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val args = Array<Any?>(method.parameterCount) { i -> if (i == 5) options else chain.getArg(i) }
            val result = chain.proceed(args)
            if ((result as? Int) in 0..3) {
                val task = ReflectHelper.invokeMethod(record, "getTask")
                    ?: ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(chain.thisObject, "mLastStartActivityRecord"), "getTask")
                val taskId = ReflectHelper.getFieldValue<Int>(task, "mTaskId") ?: return@hookSafe result
                val service = ReflectHelper.getFieldValue<Any>(record, "mAtmService")
                val context = ReflectHelper.getFieldValue<Context>(service, "mContext") ?: return@hookSafe result
                // Never perform package queries, IPC to SystemUI or UI work under the activity lock.
                main.post {
                    runCatching {
                        val signal = Intent(LIGHT_LAUNCH_ACTION).setPackage("com.android.systemui")
                            .addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY)
                            .putExtra("task", taskId).putExtra("app", target)
                            .putExtra("free", choice == WindowChoice.FREE)
                        context.sendBroadcast(signal, "android.permission.STATUS_BAR_SERVICE")
                    }.onFailure { HookLogger.warn(module, "flyme_window_signal", "id=$id", it) }
                }
            }
            result
        })
    }
}
