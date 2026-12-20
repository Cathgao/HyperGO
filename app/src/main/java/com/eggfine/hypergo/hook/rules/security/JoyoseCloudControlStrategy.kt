package com.eggfine.hypergo.hook.rules.security

import android.app.job.JobParameters
import android.content.Context
import android.content.Intent
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * Cloud configuration sync toggle for HyperOS 4 Joyose (`com.xiaomi.joyose`).
 *
 * Verified against HyperOS 4.0.6.0 `com.xiaomi.joyose.apk`:
 * - `com.xiaomi.joyose.cloud.CloudServerReceiver.onReceive(Context, Intent)`
 * - `com.xiaomi.joyose.JoyoseJobScheduleService.onStartJob(JobParameters)`
 * - `com.xiaomi.teg.config.CloudConfig.updateData()`
 */
class JoyoseCloudControlStrategy : HookStrategy {
    override val id: String = "joyose_cloud_control"
    override val targetPackage: String = "com.xiaomi.joyose"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled && config.system.security.blockJoyoseCloudControl
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        ReflectHelper.loadClassOrNull(classLoader, "com.xiaomi.joyose.cloud.CloudServerReceiver")?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "onReceive", Context::class.java, Intent::class.java)?.let { m ->
                if (m.returnType == Void.TYPE) {
                    ReflectHelper.hookSafe(module, "${id}_receiver", m) { chain ->
                        if (config.moduleEnabled && config.system.security.blockJoyoseCloudControl) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        ReflectHelper.loadClassOrNull(classLoader, "com.xiaomi.joyose.JoyoseJobScheduleService")?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "onStartJob", JobParameters::class.java)?.let { m ->
                if (m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_job", m) { chain ->
                        if (config.moduleEnabled && config.system.security.blockJoyoseCloudControl) {
                            false
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        ReflectHelper.loadClassOrNull(classLoader, "com.xiaomi.teg.config.CloudConfig")?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "updateData")?.let { m ->
                if (m.returnType == Void.TYPE) {
                    ReflectHelper.hookSafe(module, "${id}_cloud_update", m) { chain ->
                        if (config.moduleEnabled && config.system.security.blockJoyoseCloudControl) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        return handles
    }
}
