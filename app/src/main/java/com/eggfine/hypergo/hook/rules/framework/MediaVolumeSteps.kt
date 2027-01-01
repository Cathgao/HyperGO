package com.eggfine.hypergo.hook.rules.framework

import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import kotlin.math.roundToInt

private const val STREAM_MUSIC = 3

/**
 * `customMediaVolumeSteps`: how many steps the volume of media has, 15 to 60.
 * - `com.android.server.audio.AudioServiceStubImpl.getMusicVolumeStep(ILjava/lang/String;I)I`
 * - `com.android.server.audio.AudioService.MAX_STREAM_VOLUME`
 */
internal fun HookStrategy.installCustomMediaVolumeStepsHooks(
    module: XposedModule,
    classLoader: ClassLoader,
    config: HookConfigStore,
    handles: MutableList<XposedInterface.HookHandle>
) {
    // 13a. HyperOS 4 stepless volume (MAX_STREAM_VOLUME[3] == 150):
    // AudioServiceStubImpl.getMusicVolumeStep(int stream, String callingPackage, int maxVolume)
    // defaults to `maxVolume / 15`; dividing by configured steps (15..60) takes effect immediately.
    ReflectHelper.loadClassOrNull(
        classLoader,
        "com.android.server.audio.AudioServiceStubImpl",
        module
    )?.let { stubCls ->
        ReflectHelper.findMethodExactOrR8(
            stubCls,
            "getMusicVolumeStep",
            Int::class.javaPrimitiveType!!,
            String::class.java,
            Int::class.javaPrimitiveType!!
        )?.takeIf { it.returnType == Int::class.javaPrimitiveType }?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_media_vol_step", m) { chain ->
                if (config.moduleEnabled) {
                    val steps = config.system.framework.customMediaVolumeSteps
                    val stream = chain.getArg(0) as? Int ?: -1
                    val maxVol = chain.getArg(2) as? Int ?: 0
                    if (stream == STREAM_MUSIC && steps in 15..60 && maxVol > 0) {
                        return@hookSafe (maxVol.toFloat() / steps.toFloat()).roundToInt().coerceAtLeast(1)
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }
    }

    // 13b. Fallback for non-stepless AudioService initialization where MAX_STREAM_VOLUME[3] < steps
    ReflectHelper.loadClassOrNull(classLoader, "com.android.server.audio.AudioService")?.let { audioCls ->
        val maxArr = ReflectHelper.getStaticFieldValue<IntArray>(audioCls, "MAX_STREAM_VOLUME")
        val targetSteps = config.system.framework.customMediaVolumeSteps
        if (maxArr != null && maxArr.size > STREAM_MUSIC &&
            targetSteps in 15..60 && maxArr[STREAM_MUSIC] in 1 until targetSteps
        ) {
            maxArr[STREAM_MUSIC] = targetSteps
        }
    }
}
