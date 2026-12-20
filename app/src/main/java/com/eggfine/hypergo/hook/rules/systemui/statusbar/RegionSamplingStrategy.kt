package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.os.Handler
import android.os.Looper
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference

/**
 * Module 1.4e: Status bar adaptive light/dark region sampling override.
 *
 * Verified against HyperOS 4.0.6.0 (`com.android.systemui.apk`):
 * - `com.miui.systemui.statusbar.core.StatusBarRegionSamplingInteractor`:
 *   11-arg `<init>`, `_isOnLauncher: StateFlowImpl<Boolean>`, `regionSampling: Flow<Boolean>`
 * - `com.miui.systemui.statusbar.core.StatusBarRegionSamplingInteractor$regionSampling$1.invokeSuspend(Object)`:
 *   combines `I$0` (statusBarState: 1 = KEYGUARD), `Z$0` (isNightMode), `Z$1` (isOnLauncher).
 *   Stock HyperOS 4 disables region sampling whenever `!Z$0` (Light Mode) or `Z$1` (on Launcher) or `I$0 == 1` (Keyguard).
 *   - Mode 1 (Force Enable): enables adaptive sampling across apps & Launcher in both Light and Dark modes (except Keyguard `I$0 == 1`).
 *   - Mode 2 (Force Disable): returns `Boolean.FALSE` directly.
 */
class RegionSamplingStrategy : HookStrategy {
    override val id: String = "statusbar_region_sampling"
    override val targetPackage: String = "com.android.systemui"

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var interactorRef: WeakReference<Any>? = null

    @Volatile
    private var lastAppliedMode: Int = 0

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        lastAppliedMode = config.statusBar.regionSamplingMode

        val interactorCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.systemui.statusbar.core.StatusBarRegionSamplingInteractor"
        )
        if (interactorCls != null) {
            ReflectHelper.findConstructors(interactorCls).forEachIndexed { idx, ctor ->
                ReflectHelper.hookAfter(module, "${id}_interactor_init_$idx", ctor) { chain, _ ->
                    val inst = chain.thisObject ?: return@hookAfter
                    interactorRef = WeakReference(inst)
                }?.let { handles.add(it) }
            }
        }

        val samplingLambdaCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.systemui.statusbar.core.StatusBarRegionSamplingInteractor\$regionSampling\$1",
            module
        )
        if (samplingLambdaCls != null) {
            ReflectHelper.findMethodExactOrR8(samplingLambdaCls, "invokeSuspend", Any::class.java)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_sampling_flow", m) { chain ->
                    val mode = if (config.moduleEnabled) config.statusBar.regionSamplingMode else 0
                    when (mode) {
                        1 -> {
                            // Force enable in both Light & Dark modes (including Launcher), except Keyguard (state == 1)
                            val state = ReflectHelper.getFieldValue<Int>(chain.thisObject, "I\$0") ?: 0
                            ReflectHelper.setFieldValue(chain.thisObject, "Z\$0", true)
                            ReflectHelper.setFieldValue(chain.thisObject, "Z\$1", false)
                            chain.proceed()
                            state != 1
                        }

                        2 -> false // Force disable region sampling
                        else -> chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        // Pulse _isOnLauncher StateFlowImpl on config changes so combine() re-emits immediately!
        config.addOnChangeListener { sb ->
            if (sb.regionSamplingMode != lastAppliedMode) {
                lastAppliedMode = sb.regionSamplingMode
                mainHandler.post {
                    val inst = interactorRef?.get() ?: return@post
                    val launcherFlow = ReflectHelper.getFieldValue<Any>(inst, "_isOnLauncher") ?: return@post
                    val cur = (ReflectHelper.readStateFlowValue(launcherFlow) as? Boolean) ?: false
                    ReflectHelper.invokeMethod(launcherFlow, "setValue", !cur)
                    ReflectHelper.invokeMethod(launcherFlow, "setValue", cur)
                }
            }
        }

        return handles
    }
}
