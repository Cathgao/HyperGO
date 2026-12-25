package com.eggfine.hypergo.hook.rules.settings

import android.app.NotificationChannel
import android.content.Context
import android.widget.Toast
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.HookStrings
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Proxy

/** HyperOS 4 calls setupChannelDefaultPrefs, removeDefaultPrefs and updateDependents on every resume. */
class ChannelNotificationStrategy : HookStrategy {
    override val id = "settings_channel_notification"
    override val targetPackage = "com.android.settings"
    override val matchAllSubProcesses = true
    override fun isEnabled(config: HookConfigStore) = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val pageCls = ReflectHelper.loadClassOrNull(classLoader, "$PACKAGE.ChannelNotificationSettings", module)
            ?: return emptyList()
        val setup = ReflectHelper.findMethodByNameOrR8(pageCls, "setupChannelDefaultPrefs", 0)
        val visible = ReflectHelper.findMethodByNameOrR8(pageCls, "setPrefVisible", 2)
        val refresh = ReflectHelper.findMethodByNameOrR8(pageCls, "updateDependents", 1)
        if (setup == null || visible == null || refresh == null) {
            HookLogger.warn(module, "channel_methods_missing",
                "setupChannelDefaultPrefs=${setup != null} setPrefVisible=${visible != null} updateDependents=${refresh != null}")
            return emptyList()
        }
        fun isOn() = config.moduleEnabled && config.system.settingsStorage.moreChannelOptions
        val handles = mutableListOf<XposedInterface.HookHandle>()
        handles += ReflectHelper.hookAfter(module, "${id}_refresh", refresh) { chain, _ ->
            val page = chain.thisObject ?: return@hookAfter
            if (!isOn()) return@hookAfter
            val pref = ReflectHelper.getFieldValue<Any>(page, "mImportance") ?: return@hookAfter
            val channel = ReflectHelper.getFieldValue<NotificationChannel>(page, "mChannel") ?: return@hookAfter
            val blocked = chain.getArg(0) == true || channel.importance == 0
            val editable = ReflectHelper.invokeMethod(page, "isChannelConfigurable", channel) != false
            ReflectHelper.invokeMethod(pref, "setEnabled", !blocked && editable)
            val context = ReflectHelper.invokeMethod(pref, "getContext") as? Context ?: return@hookAfter
            val hint = if (blocked) HookStrings.get(module, context, R.string.channel_enable_first) else ""
            ReflectHelper.invokeMethod(pref, "setSummary", hint)
            if (!blocked) setLevel(pref, channel.importance)
        } ?: return handles
        handles += ReflectHelper.hookAfter(module, "${id}_setup", setup) { chain, _ ->
            val page = chain.thisObject ?: return@hookAfter
            if (!isOn()) return@hookAfter
            fun bind(key: String, field: String, prepare: (Any) -> (Any?) -> Boolean) {
                runCatching {
                    val pref = checkNotNull(ReflectHelper.invokeMethod(page, "findPreference", key))
                    val listener = prepare(pref)
                    onChange(classLoader, pref) { value ->
                        val accepted = runCatching { isOn() && listener(value) }
                            .onFailure { HookLogger.error(module, "channel_write_failed", "key=$key", it) }
                            .getOrDefault(false)
                        if (!accepted) {
                            HookLogger.warn(module, "channel_change_rejected", "key=$key")
                            val context = ReflectHelper.invokeMethod(pref, "getContext") as? Context
                            if (context != null) {
                                val text = HookStrings.get(module, context, R.string.channel_save_failed)
                                if (text.isNotBlank()) Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
                            }
                        }
                        accepted
                    }
                    // Only expose the exact Preference instance with a successfully bound listener.
                    check(ReflectHelper.setFieldValue(page, field, pref))
                }.onFailure { HookLogger.error(module, "channel_options_failed", "key=$key", it) }
            }
            bind(IMPORTANCE, "mImportance") { pref ->
                val backend = checkNotNull(ReflectHelper.getFieldValue<Any>(page, "mBackend"))
                val pkg = checkNotNull(ReflectHelper.getFieldValue<String>(page, "mPkg")).also { check(it.isNotBlank()) }
                val uid = checkNotNull(ReflectHelper.getFieldValue<Int>(page, "mUid")).also { check(it >= 0) }
                val backup = checkNotNull(ReflectHelper.getFieldValue<Int>(page, "mBackupImportance"))
                val get = checkNotNull(ReflectHelper.findMethodByNameOrR8(backend.javaClass, "getChannel", 4))
                val update = checkNotNull(ReflectHelper.findMethodByNameOrR8(backend.javaClass, "updateChannel", 3))
                val lock = checkNotNull(ReflectHelper.findMethodByNameOrR8(NotificationChannel::class.java, "lockFields", 1))
                setLevel(pref, backup)
                return@bind save@{ raw ->
                    val requested = (raw as? String)?.toIntOrNull() ?: return@save false
                    val channel = ReflectHelper.getFieldValue<NotificationChannel>(page, "mChannel") ?: return@save false
                    if (ReflectHelper.invokeMethod(page, "isChannelConfigurable", channel) == false) return@save false
                    val saved = saveChannelImportance(channel.importance, requested, read = {
                        val copy = get.invoke(backend, pkg, uid, channel.id, channel.conversationId) as? NotificationChannel
                        copy?.takeIf { it.id == channel.id && it.conversationId == channel.conversationId }
                    }, level = { it.importance }) { copy, level ->
                        copy.importance = level
                        lock.invoke(copy, USER_LOCKED_IMPORTANCE)
                        update.invoke(backend, pkg, uid, copy)
                    } ?: return@save false
                    check(ReflectHelper.setFieldValue(page, "mChannel", saved))
                    check(ReflectHelper.setFieldValue(page, "mBackupImportance", saved.importance))
                    refresh.invoke(page, false)
                    true
                }
            }
            bind(KEYGUARD, "mAllowKeyguard") {
                val helper = classLoader.loadClass("$PACKAGE.NotificationSettingsHelper")
                val setter = checkNotNull(ReflectHelper.findMethodByNameOrR8(helper, "setShowKeyguard", 4))
                val context = checkNotNull(ReflectHelper.invokeMethod(page, "getContext") as? Context)
                val target = checkNotNull(ReflectHelper.getFieldValue<String>(page, "mTargetPkg"))
                return@bind save@{ value ->
                    val channel = ReflectHelper.getFieldValue<NotificationChannel>(page, "mChannel") ?: return@save false
                    if (channel.importance == 0 || value !is Boolean) return@save false
                    setter.invoke(null, context, target, channel.id, value)
                    true
                }
            }
        } ?: return handles
        ReflectHelper.hookSafe(module, "${id}_keep", visible) { chain ->
            val page = chain.thisObject
            val pref = chain.getArg(0)
            if (pref == null || !isOn() || !pageCls.isInstance(page)) return@hookSafe chain.proceed()
            val field = when (ReflectHelper.invokeMethod(pref, "getKey")) {
                IMPORTANCE -> "mImportance"
                KEYGUARD -> "mAllowKeyguard"
                else -> return@hookSafe chain.proceed()
            }
            if (pref === ReflectHelper.getFieldValue<Any>(page, field)) chain.proceed(arrayOf(pref, true))
            else chain.proceed()
        }?.let { handles.add(it) }
        return handles
    }

    private fun setLevel(pref: Any, level: Int) {
        val set = checkNotNull(ReflectHelper.findMethodExactOrR8(pref.javaClass, "setValue", String::class.java))
        set.invoke(pref, (if (level in 1..4) level else 3).toString())
    }

    private fun onChange(classLoader: ClassLoader, preference: Any, action: (Any?) -> Boolean) {
        val listenerCls = classLoader.loadClass("androidx.preference.Preference\$OnPreferenceChangeListener")
        val listener = Proxy.newProxyInstance(classLoader, arrayOf(listenerCls)) { proxy, method, args ->
            when (method.name) {
                "onPreferenceChange" -> action(args?.getOrNull(1))
                "equals" -> proxy === args?.getOrNull(0)
                "hashCode" -> System.identityHashCode(proxy)
                "toString" -> "ChannelOption"
                else -> null
            }
        }
        checkNotNull(ReflectHelper.findMethodExactOrR8(preference.javaClass, "setOnPreferenceChangeListener", listenerCls))
            .invoke(preference, listener)
    }

    private companion object {
        const val PACKAGE = "com.android.settings.notification"
        const val IMPORTANCE = "importance"
        const val KEYGUARD = "allow_keyguard"
        const val USER_LOCKED_IMPORTANCE = 4
    }
}
