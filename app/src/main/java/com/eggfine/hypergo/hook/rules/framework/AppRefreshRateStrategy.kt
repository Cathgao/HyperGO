package com.eggfine.hypergo.hook.rules.framework

import android.os.Handler
import android.os.Looper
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
 * The highest refresh rate of the app in front (`miui-services.jar`, HyperOS 4.0.6.0 and 4.0.10).
 *
 * `DisplayModeDirectorImpl.getMiuiRefreshRateRange()` is where HyperOS puts together its own limit: the rate that PowerKeeper
 * chose for the app, the one for videos and so on. It becomes the vote `PRIORITY_MIUI_REFRESH_RATE`, so that a range given back
 * here takes the place of all of them. The votes for heat, power saving and what the app asks for are others and still count,
 * and the panel goes lower by itself while nothing moves.
 *
 * While windows open, close or move, `com.miui.server.mirim.policy.RefreshRatePolicy` puts the rate of the whole system in place of
 * every vote for a moment. That stays as it is, so these animations are as smooth as anywhere else.
 *
 * `DisplayManagerServiceImpl.notifyTaskFocusChange(String)` says which app is in front.
 */
class AppRefreshRateStrategy : HookStrategy {
    override val id = "system_app_refresh_rate"
    override val targetPackage = "system"
    override val isSystemServer = true

    /** Always there, so that apps can be chosen without restarting the phone. */
    override fun isEnabled(config: HookConfigStore) = config.moduleEnabled

    @Volatile
    private var front: String? = null

    /** What the current limit was made with, `0` for that of the system. */
    @Volatile
    private var applied = 0

    @Volatile
    private var known: Pair<String, Map<String, Int>> = "" to emptyMap()

    private val official by lazy { AppRefreshRates.official() }

    override fun install(module: XposedModule, classLoader: ClassLoader, config: HookConfigStore): List<XposedInterface.HookHandle> {
        val director = ReflectHelper.loadClassOrNull(classLoader, "com.android.server.display.mode.DisplayModeDirectorImpl", module)
        val stub = ReflectHelper.loadClassOrNull(classLoader, "com.android.server.display.mode.DisplayModeDirectorStub", module)
        val service = ReflectHelper.loadClassOrNull(classLoader, "com.android.server.display.DisplayManagerServiceImpl", module)
        if (director == null || stub == null || service == null) return emptyList()

        val range = ReflectHelper.findMethodExactOrR8(director, "getMiuiRefreshRateRange")
        val focus = ReflectHelper.findMethodExactOrR8(service, "notifyTaskFocusChange", String::class.java)
        // Without one of these it could not tell when to leave the limit of the system alone.
        val missing = listOf("mLock", "mSettingsObserver", "mDisplayModeDirector", *HOLDS)
            .filter { ReflectHelper.findFieldOrNull(director, it) == null }
        if (range == null || focus == null || missing.isNotEmpty()) {
            HookLogger.warn(module, "method_missing", "id=$id range=${range != null} focus=${focus != null} fields=$missing")
            return emptyList()
        }
        val newRange = range.returnType.getDeclaredConstructor(Float::class.javaPrimitiveType, Float::class.javaPrimitiveType)
            .apply { isAccessible = true }

        val limit = ReflectHelper.hookSafe(module, "${id}_range", range) { chain ->
            val original = chain.proceed()
            val rate = wanted(config)
            applied = rate
            if (rate == 0 || isHeld(chain.thisObject) || !isSupported(chain.thisObject, rate)) original
            else newRange.newInstance(0f, rate.toFloat())
        } ?: return emptyList()

        val follow = ReflectHelper.hookAfter(module, "${id}_focus", focus) { chain, _ ->
            front = chain.getArg(0) as? String
            // The window manager is locked here, and the display must not wait for it.
            if (wanted(config) != applied) ReflectHelper.invokeStaticMethod(stub, "getInstance")?.let { impl ->
                Handler(ReflectHelper.invokeMethod(impl, "getDisplayModeThreadLooper") as? Looper ?: Looper.getMainLooper()).post { update(impl) }
            }
        }
        return listOfNotNull(limit, follow)
    }

    private fun wanted(config: HookConfigStore): Int {
        val framework = config.system.framework
        if (!config.moduleEnabled || !framework.appRefreshRateOn) return 0
        val text = framework.appRefreshRates
        val rates = known.takeIf { it.first == text } ?: (text to AppRefreshRates.parse(text)).also { known = it }
        return rates.second[front] ?: 0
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
        val HOLDS = arrayOf("mExternalDisplayActuallyEnabled", "mMultiDisplaysLimit", "mLockedMaxRefreshRate", "mMultiWindowRefreshRate")
    }
}
