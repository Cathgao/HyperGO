package com.eggfine.hypergo.hook.rules.settings

import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Proxy

/**
 * Shows the options of a notification category that HyperOS leaves out: importance and lock screen reminders.
 *
 * Verified against HyperOS 4.0.6.0 `com.android.settings`, `notification.ChannelNotificationSettings`:
 * `onResume` adds `miui_channel_notification_settings`, which still has both, then calls
 * `setupChannelDefaultPrefs`, `removeDefaultPrefs` (takes them out with `setPrefVisible`) and
 * `updateDependents`, which still takes care of their state as long as the fields are set.
 */
class ChannelNotificationStrategy : HookStrategy {
    override val id: String = "settings_channel_notification"
    override val targetPackage: String = "com.android.settings"
    override val matchAllSubProcesses: Boolean = true

    /** Kept enabled with the module, so that it can be switched on without restarting the settings. */
    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        val pageCls = ReflectHelper.loadClassOrNull(classLoader, "$PACKAGE.ChannelNotificationSettings", module) ?: return handles
        val baseCls = ReflectHelper.loadClassOrNull(classLoader, "$PACKAGE.BaseNotificationSettings", module) ?: return handles
        fun isOn() = config.moduleEnabled && config.system.settingsStorage.moreChannelOptions

        ReflectHelper.findMethodByNameOrR8(baseCls, "setPrefVisible", 2)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_keep", m) { chain ->
                val preference = chain.getArg(0)
                val key = if (isOn() && pageCls.isInstance(chain.thisObject)) keyOf(preference) else null
                if (key == IMPORTANCE || key == KEYGUARD) chain.proceed(arrayOf(preference, true)) else chain.proceed()
            }?.let { handles.add(it) }
        }
        ReflectHelper.findMethodByNameOrR8(pageCls, "setupChannelDefaultPrefs", 0)?.let { m ->
            ReflectHelper.hookAfter(module, "${id}_setup", m) { chain, _ ->
                val page = chain.thisObject ?: return@hookAfter
                if (!isOn()) return@hookAfter
                runCatching { setUp(classLoader, page) }
                    .onFailure { HookLogger.error(module, "channel_options_failed", "id=$id", it) }
            }?.let { handles.add(it) }
        }
        return handles
    }

    private fun keyOf(preference: Any?): String? = ReflectHelper.invokeMethod(preference, "getKey") as? String

    private fun setUp(classLoader: ClassLoader, page: Any) {
        val importance = ReflectHelper.invokeMethod(page, "findPreference", IMPORTANCE)
        if (importance != null) {
            ReflectHelper.setFieldValue(page, "mImportance", importance)
            val level = ReflectHelper.getFieldValue<Int>(page, "mBackupImportance") ?: UNSPECIFIED
            ReflectHelper.invokeMethod(importance, "setValue", (if (level in 1..4) level else DEFAULT).toString())
            onChange(classLoader, importance) { value ->
                val chosen = (value as? String)?.toIntOrNull() ?: return@onChange false
                changeImportance(page, chosen)
                true
            }
        }
        val keyguard = ReflectHelper.invokeMethod(page, "findPreference", KEYGUARD)
        if (keyguard != null) {
            ReflectHelper.setFieldValue(page, "mAllowKeyguard", keyguard)
            onChange(classLoader, keyguard) { value ->
                val helper = classLoader.loadClass("$PACKAGE.NotificationSettingsHelper")
                val channel = ReflectHelper.getFieldValue<Any>(page, "mChannel")
                ReflectHelper.invokeStaticMethod(
                    helper, "setShowKeyguard",
                    ReflectHelper.invokeMethod(page, "getContext"),
                    ReflectHelper.getFieldValue<String>(page, "mTargetPkg"),
                    ReflectHelper.invokeMethod(channel, "getId"),
                    value == true
                )
                true
            }
        }
    }

    /** As the listener does that the settings still have for it. */
    private fun changeImportance(page: Any, importance: Int) {
        val channel = ReflectHelper.getFieldValue<Any>(page, "mChannel") ?: return
        if (ReflectHelper.invokeMethod(channel, "getImportance") == 0) return
        ReflectHelper.setFieldValue(page, "mBackupImportance", importance)
        ReflectHelper.invokeMethod(channel, "setImportance", importance)
        ReflectHelper.invokeMethod(channel, "lockFields", USER_LOCKED_IMPORTANCE)
        ReflectHelper.invokeMethod(
            ReflectHelper.getFieldValue<Any>(page, "mBackend"), "updateChannel",
            ReflectHelper.getFieldValue<String>(page, "mPkg"),
            ReflectHelper.getFieldValue<Int>(page, "mUid"),
            channel
        )
        ReflectHelper.invokeMethod(page, "updateDependents", false)
    }

    private fun onChange(classLoader: ClassLoader, preference: Any, action: (Any?) -> Boolean) {
        val listenerCls = classLoader.loadClass("androidx.preference.Preference\$OnPreferenceChangeListener")
        val listener = Proxy.newProxyInstance(classLoader, arrayOf(listenerCls)) { proxy, method, args ->
            when (method.name) {
                "onPreferenceChange" -> runCatching { action(args?.getOrNull(1)) }.getOrDefault(false)
                "equals" -> proxy === args?.getOrNull(0)
                "hashCode" -> System.identityHashCode(proxy)
                "toString" -> "ChannelOption"
                else -> null
            }
        }
        ReflectHelper.invokeMethod(preference, "setOnPreferenceChangeListener", listener)
    }

    private companion object {
        const val PACKAGE = "com.android.settings.notification"
        const val IMPORTANCE = "importance"
        const val KEYGUARD = "allow_keyguard"

        /** `NotificationManager.IMPORTANCE_UNSPECIFIED`, `IMPORTANCE_DEFAULT`, `NotificationChannel.USER_LOCKED_IMPORTANCE` */
        const val UNSPECIFIED = -1000
        const val DEFAULT = 3
        const val USER_LOCKED_IMPORTANCE = 4
    }
}
