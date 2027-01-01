package com.eggfine.hypergo.hook.rules.security

import android.app.Activity
import android.app.job.JobParameters
import android.os.Message
import android.view.View
import com.eggfine.hypergo.hook.compat.SecurityCenterTargets
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * `lockSecurityScore100`: `ScoreManager` and the saved score say 100, nothing is taken off, and `MainFragment` neither
 * scans by itself, nor lowers the score (`what == 801`), nor asks to optimize before it closes.
 */
internal fun HookStrategy.installLockScore100Hooks(
    module: XposedModule,
    classLoader: ClassLoader,
    config: HookConfigStore,
    handles: MutableList<XposedInterface.HookHandle>
) {
    // 1. Block background ScanJobService periodic minus-score scans
    ReflectHelper.loadClassOrNull(
        classLoader,
        "com.miui.securityscan.job.ScanJobService"
    )?.let { jobCls ->
        ReflectHelper.findMethodExactOrR8(jobCls, "onStartJob", JobParameters::class.java)?.let { method ->
            if (method.returnType == Boolean::class.javaPrimitiveType) {
                ReflectHelper.hookSafe(module, "${id}_scan_job_start", method) { chain ->
                    if (config.moduleEnabled && config.system.security.lockSecurityScore100) {
                        false
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }
    }

    // 2. Lock ScoreManager current score -> 100 and minus/predict/cache scores -> 0
    SecurityCenterTargets.score.find(classLoader)?.let { method ->
        ReflectHelper.hookSafe(module, "${id}_score_mgr_current", method) { chain ->
            if (config.moduleEnabled && config.system.security.lockSecurityScore100) {
                100
            } else {
                chain.proceed()
            }
        }?.let { handles.add(it) }
    }

    SecurityCenterTargets.predictedLoss.find(classLoader)?.let { method ->
        ReflectHelper.hookSafe(module, "${id}_score_mgr_minus", method) { chain ->
            if (config.moduleEnabled && config.system.security.lockSecurityScore100) {
                0
            } else {
                chain.proceed()
            }
        }?.let { handles.add(it) }
    }

    SecurityCenterTargets.junkLoss.find(classLoader)?.let { method ->
        ReflectHelper.hookSafe(module, "${id}_score_mgr_cache_minus", method) { chain ->
            if (config.moduleEnabled && config.system.security.lockSecurityScore100) {
                0
            } else {
                chain.proceed()
            }
        }?.let { handles.add(it) }
    }

    // 3. Lock persisted security score preference
    SecurityCenterTargets.readScore.find(classLoader)?.let { method ->
        ReflectHelper.hookSafe(module, "${id}_pref_score_get", method) { chain ->
            if (config.moduleEnabled && config.system.security.lockSecurityScore100) {
                100
            } else {
                chain.proceed()
            }
        }?.let { handles.add(it) }
    }

    SecurityCenterTargets.writeScore.find(classLoader)?.let { method ->
        if (method.returnType == Void.TYPE && method.parameterCount == 2) {
            ReflectHelper.hookSafe(module, "${id}_pref_score_set", method) { chain ->
                if (config.moduleEnabled && config.system.security.lockSecurityScore100) {
                    val args = Array(chain.args.size) { idx -> chain.args[idx] }
                    args[1] = 100
                    chain.proceed(args)
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }
    }

    // 4. Suppress MainFragment auto-scan, incremental score drop (what=801), optimize button, and exit nag dialog

    SecurityCenterTargets.startScan.find(classLoader)?.let { method ->
        ReflectHelper.hookSafe(module, "${id}_main_skip_autoscan", method) { chain ->
            if (config.moduleEnabled && config.system.security.lockSecurityScore100) {
                null
            } else {
                chain.proceed()
            }
        }?.let { handles.add(it) }
    }

    SecurityCenterTargets.handleMessage.find(classLoader)?.let { method ->
        ReflectHelper.hookSafe(module, "${id}_main_block_msg_801", method) { chain ->
            val msg = chain.args.getOrNull(0) as? Message
            if (config.moduleEnabled && config.system.security.lockSecurityScore100 && msg?.what == 801) {
                null
            } else {
                chain.proceed()
            }
        }?.let { handles.add(it) }
    }

    SecurityCenterTargets.optimize.find(classLoader)?.let { method ->
        ReflectHelper.hookSafe(module, "${id}_main_disable_optimize_click", method) { chain ->
            if (config.moduleEnabled && config.system.security.lockSecurityScore100) {
                null
            } else {
                chain.proceed()
            }
        }?.let { handles.add(it) }
    }

    ReflectHelper.loadClassOrNull(
        classLoader,
        "com.miui.securityscan.ui.main.MainVideoView"
    )?.let { videoViewCls ->
        ReflectHelper.findMethodExactOrR8(videoViewCls, "onClick", View::class.java)?.let { onClick ->
            if (onClick.returnType == Void.TYPE) {
                ReflectHelper.hookSafe(module, "${id}_video_view_disable_click", onClick) { chain ->
                    if (config.moduleEnabled && config.system.security.lockSecurityScore100) {
                        null
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }
    }

    SecurityCenterTargets.askBeforeExit.find(classLoader)?.let { method ->
        val getActivityMethod = ReflectHelper.findMethodExactOrR8(method.declaringClass, "getActivity")
        ReflectHelper.hookSafe(module, "${id}_main_skip_exit_nag", method) { chain ->
            if (config.moduleEnabled && config.system.security.lockSecurityScore100) {
                val frag = chain.thisObject
                val act = if (frag != null && getActivityMethod != null) {
                    runCatching { getActivityMethod.invoke(frag) as? Activity }.getOrNull()
                } else {
                    null
                }
                if (act != null && !act.isFinishing) {
                    act.finish()
                    return@hookSafe null
                }
            }
            chain.proceed()
        }?.let { handles.add(it) }
    }
}
