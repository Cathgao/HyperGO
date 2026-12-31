package com.eggfine.hypergo.hook.rules.framework

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.SparseArray
import android.view.Display
import com.eggfine.hypergo.hook.core.AppRefreshRates
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * The highest refresh rate of the app in front (`services.jar` and `miui-services.jar`, HyperOS 4.0.6.0 and 4.0.10).
 *
 * `DisplayModeDirectorImpl.getMiuiRefreshRateRange()` is where HyperOS puts together its own limit: the rate of the display
 * settings, the one that PowerKeeper chose for the app, the one for videos and so on. It becomes the vote
 * `PRIORITY_MIUI_REFRESH_RATE`, so that a range given back here takes the place of all of them, be it lower or higher. The votes for
 * heat and what the app asks for are others and still count, and the panel goes lower by itself while nothing moves.
 *
 * Power saving has no vote to rely on: `updateLowPowerModeSettingLocked()` always clears `PRIORITY_LOW_POWER_MODE_RENDER_RATE`, and
 * the security app writes 60 Hz into the settings that this range is made from. So the range of the system stays while power is saved.
 *
 * While windows open, close or move, `com.miui.server.mirim.policy.RefreshRatePolicy` puts the rate of the whole system in place of
 * every vote for a moment. That stays as it is, so these animations are as smooth as anywhere else.
 *
 * `WindowManagerServiceImpl.notifyTaskFocusChange(ActivityRecord)` says which app is in front, for each display on its own.
 */
class AppRefreshRateStrategy : HookStrategy {
    override val id = "system_app_refresh_rate"
    override val targetPackage = "system"
    override val isSystemServer = true

    /** Always there, so that apps can be chosen without restarting the phone. */
    override fun isEnabled(config: HookConfigStore) = config.moduleEnabled

    @Volatile
    private var front: String? = null

    /** Whether the start and end of power saving are noticed. Until then the limit of the system stays. */
    @Volatile
    private var isWatching = false

    @Volatile
    private var known: Pair<String, Map<String, Int>> = "" to emptyMap()

    private val official by lazy { AppRefreshRates.official() }

    override fun install(module: XposedModule, classLoader: ClassLoader, config: HookConfigStore): List<XposedInterface.HookHandle> {
        val director = ReflectHelper.loadClassOrNull(classLoader, "com.android.server.display.mode.DisplayModeDirectorImpl", module)
        val stub = ReflectHelper.loadClassOrNull(classLoader, "com.android.server.display.mode.DisplayModeDirectorStub", module)
        val windows = ReflectHelper.loadClassOrNull(classLoader, "com.android.server.wm.WindowManagerServiceImpl", module)
        val activity = ReflectHelper.loadClassOrNull(classLoader, "com.android.server.wm.ActivityRecord", module)
        if (director == null || stub == null || windows == null || activity == null) return emptyList()

        val range = ReflectHelper.findMethodExactOrR8(director, "getMiuiRefreshRateRange")
        val focus = ReflectHelper.findMethodExactOrR8(windows, "notifyTaskFocusChange", activity)
        val display = ReflectHelper.findMethodExactOrR8(activity, "getDisplayId")
        // Without one of these it could not tell when to leave the limit of the system alone.
        val missing = listOf("mContext", "mLock", "mSettingsObserver", "mDisplayModeDirector", *HOLDS)
            .filter { ReflectHelper.findFieldOrNull(director, it) == null } +
            listOf("packageName").filter { ReflectHelper.findFieldOrNull(activity, it) == null }
        if (range == null || focus == null || display == null || missing.isNotEmpty()) {
            HookLogger.warn(
                module, "method_missing",
                "id=$id range=${range != null} focus=${focus != null} display=${display != null} fields=$missing"
            )
            return emptyList()
        }
        val newRange = range.returnType.getDeclaredConstructor(Float::class.javaPrimitiveType, Float::class.javaPrimitiveType)
            .apply { isAccessible = true }

        val limit = ReflectHelper.hookSafe(module, "${id}_range", range) { chain ->
            val original = chain.proceed()
            val impl = chain.thisObject
            val rate = wanted(config)
            if (rate == 0 || !isWatching || isHeld(impl) || isSaving(impl) || !isSupported(impl, rate)) original
            else newRange.newInstance(0f, rate.toFloat())
        } ?: return emptyList()

        val follow = ReflectHelper.hookAfter(module, "${id}_focus", focus) { chain, _ ->
            val record = chain.getArg(0) ?: return@hookAfter
            // Going back from another display to the app that is still in front here makes no call.
            if (ReflectHelper.invokeMethod(record, "getDisplayId") != Display.DEFAULT_DISPLAY) return@hookAfter
            val before = wanted(config)
            front = ReflectHelper.getFieldValue<String>(record, "packageName")
            if (wanted(config) != before) refresh(stub, config)
        }
        config.observe({ it.framework.appRefreshRateOn to it.framework.appRefreshRates }) { refresh(stub, config) }
        return listOfNotNull(limit, follow)
    }

    private fun wanted(config: HookConfigStore): Int {
        val framework = config.system.framework
        if (!config.moduleEnabled || !framework.appRefreshRateOn) return 0
        val text = framework.appRefreshRates
        val rates = known.takeIf { it.first == text } ?: (text to AppRefreshRates.parse(text)).also { known = it }
        return rates.second[front] ?: 0
    }

    /**
     * Has the limit made again. That is always done later and on the thread of the display: the window manager may be locked now and
     * must not wait, and whatever limit is being made at this moment with the app or settings from before is replaced afterwards.
     */
    private fun refresh(stub: Class<*>, config: HookConfigStore) {
        val impl = ReflectHelper.invokeStaticMethod(stub, "getInstance") ?: return
        val handler = Handler(ReflectHelper.invokeMethod(impl, "getDisplayModeThreadLooper") as? Looper ?: Looper.getMainLooper())
        handler.post {
            if (!isWatching) isWatching = watchSaving(impl, handler, config)
            update(impl)
        }
    }

    /** The system does not make the limit again when power saving starts or ends, only when the rates in the settings change. */
    private fun watchSaving(impl: Any, handler: Handler, config: HookConfigStore): Boolean {
        val resolver = ReflectHelper.getFieldValue<Context>(impl, "mContext")?.contentResolver ?: return false
        val observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) {
                if (wanted(config) != 0) update(impl)
            }
        }
        return runCatching {
            resolver.registerContentObserver(Settings.Global.getUriFor(LOW_POWER), false, observer)
            SAVING.forEach { resolver.registerContentObserver(Settings.System.getUriFor(it), false, observer) }
        }.onFailure { runCatching { resolver.unregisterContentObserver(observer) } }.isSuccess
    }

    /** Android's own switch stays off while the phone charges, even with the one of HyperOS on. */
    private fun isSaving(impl: Any?): Boolean {
        val resolver = ReflectHelper.getFieldValue<Context>(impl, "mContext")?.contentResolver ?: return true
        return Settings.Global.getInt(resolver, LOW_POWER, 0) != 0 || SAVING.any { Settings.System.getInt(resolver, it, 0) != 0 }
    }

    /** Another screen is connected, the phone is locked, or it is too slow for several windows at a higher rate. */
    private fun isHeld(impl: Any?): Boolean = HOLDS.any { name ->
        when (val value = ReflectHelper.getFieldValue<Any>(impl, name)) {
            is Boolean -> value
            is Float -> value > 0f
            else -> true
        }
    }

    /** A rate that the screen does not have, as from the settings of another phone, would leave it without any mode to choose. */
    private fun isSupported(impl: Any?, rate: Int): Boolean {
        val modes = ReflectHelper.getFieldValue<SparseArray<Array<Display.Mode>>>(
            ReflectHelper.getFieldValue<Any>(impl, "mDisplayModeDirector"), "mSupportedModesByDisplay"
        )?.get(Display.DEFAULT_DISPLAY) ?: return false
        return rate in AppRefreshRates.offered(modes.map { it.refreshRate }, official)
    }

    /** What the system does itself after a change, for example in `setVideoMaxRefreshRate`. */
    private fun update(impl: Any) {
        val lock = ReflectHelper.getFieldValue<Any>(impl, "mLock") ?: return
        synchronized(lock) {
            ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(impl, "mSettingsObserver"), "updateMiuiRefreshRateSettingLocked")
        }
        ReflectHelper.invokeMethod(impl, "notifyDisplayModeSpecsChanged")
    }

    private companion object {
        const val LOW_POWER = "low_power"

        /** Power saving and extreme power saving of HyperOS, in `Settings.System`. */
        val SAVING = arrayOf("POWER_SAVE_MODE_OPEN", "power_supersave_mode_open")

        val HOLDS = arrayOf("mExternalDisplayActuallyEnabled", "mMultiDisplaysLimit", "mLockedMaxRefreshRate", "mMultiWindowRefreshRate")
    }
}
