package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.os.Handler
import android.os.Looper
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.StatusBarConfig
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference

/**
 * Module 1.4c: Custom maximum status bar notification icon count.
 *
 * Verified against HyperOS 4.0.6.0 (`com.android.systemui.apk`):
 * - `com.android.systemui.statusbar.policy.NotificationIconObserver`:
 *   `<init>(MiuiSystemSettingsRepository, RegionController, MiuiOperatorCustomizedPolicy)`,
 *   `regionFlow: StateFlowImpl<String>`, `onRegionChanged(String)`
 * - `com.android.systemui.statusbar.policy.NotificationIconObserver$maxIconFlow$1.invokeSuspend(Object)`
 *   returns boxed `Integer` (`I$0` = MIUI `status_bar_show_notification_icon`: 0 = hide, 1 = 1 icon, 3 = 3 icons).
 *   Note: When MIUI setting `I$0 == 0` (user disabled notification icons in system settings), preserve `0`;
 *   otherwise return `notifMaxIcons`.
 */
class NotificationMaxNumberStrategy : HookStrategy {
    override val id: String = "statusbar_notif_max_number"
    override val targetPackage: String = "com.android.systemui"

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var observerRef: WeakReference<Any>? = null

    @Volatile
    private var lastAppliedMax: Int = 0

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        lastAppliedMax = wantedMax(config.statusBar)

        val observerCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.policy.NotificationIconObserver"
        )
        if (observerCls != null) {
            ReflectHelper.findConstructors(observerCls).forEachIndexed { idx, ctor ->
                ReflectHelper.hookAfter(module, "${id}_obs_init_$idx", ctor) { chain, _ ->
                    val obs = chain.thisObject ?: return@hookAfter
                    observerRef = WeakReference(obs)
                }?.let { handles.add(it) }
            }
        }

        val flowLambdaCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.policy.NotificationIconObserver\$maxIconFlow\$1",
            module
        )
        if (flowLambdaCls != null) {
            ReflectHelper.findMethodExactOrR8(flowLambdaCls, "invokeSuspend", Any::class.java)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_max_icon_flow", m) { chain ->
                    ReflectHelper.getFieldValue<Any>(chain.thisObject, "this\$0")?.let {
                        observerRef = WeakReference(it)
                    }
                    val settingVal = ReflectHelper.getFieldValue<Int>(chain.thisObject, "I\$0")
                    val maxIcons = if (config.moduleEnabled) wantedMax(config.statusBar) else 0
                    val res = chain.proceed()
                    if (maxIcons > 0 && res is Int && settingVal != 0) {
                        maxIcons
                    } else {
                        res
                    }
                }?.let { handles.add(it) }
            }
        }

        // Pulse regionFlow on config changes so flowCombine re-evaluates maxIconFlow$1 immediately!
        config.addOnChangeListener { sb ->
            if (wantedMax(sb) != lastAppliedMax) {
                lastAppliedMax = wantedMax(sb)
                mainHandler.post {
                    val obs = observerRef?.get() ?: return@post
                    val regionFlow = ReflectHelper.getFieldValue<Any>(obs, "regionFlow") ?: return@post
                    val origRegion = (ReflectHelper.readStateFlowValue(regionFlow) as? String) ?: ""
                    ReflectHelper.invokeMethod(obs, "onRegionChanged", "${origRegion}_hypergo")
                    ReflectHelper.invokeMethod(obs, "onRegionChanged", origRegion)
                }
            }
        }

        return handles
    }

    /** Two lines are meant to show everything, unless the user set a number. */
    private fun wantedMax(sb: StatusBarConfig): Int =
        if (sb.notifMaxIcons == 0 && sb.notifTwoLines) MAX_IN_TWO_LINES else sb.notifMaxIcons

    private companion object {
        const val MAX_IN_TWO_LINES = 24
    }
}
