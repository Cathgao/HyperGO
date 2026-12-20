package com.eggfine.hypergo.hook.rules.security

import android.app.Service
import android.app.job.JobParameters
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * Privacy toggle for HyperOS 4 MiTrustService (`com.xiaomi.trustservice`).
 *
 * Verified against HyperOS 4.0.6.0 `com.xiaomi.trustservice.apk`:
 * - `X0.b.getDeviceStatus(String, IMiDeviceStatusCallback, int, boolean)`
 */
class MiTrustServiceHookStrategy : HookStrategy {
    override val id: String = "mi_trust_service_privacy"
    override val targetPackage: String = "com.xiaomi.trustservice"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled && config.system.security.blockMiTrustDeviceStatus
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        ReflectHelper.loadClassOrNull(classLoader, "X0.b")?.let { cls ->
            ReflectHelper.findAllMethodsByNameOrR8(cls, "getDeviceStatus")
                .filter { it.parameterCount == 4 && it.returnType == Void.TYPE }
                .forEach { m ->
                    ReflectHelper.hookSafe(module, "${id}_device_status", m) { chain ->
                        if (!config.moduleEnabled || !config.system.security.blockMiTrustDeviceStatus) {
                            return@hookSafe chain.proceed()
                        }
                        val deviceId = chain.getArg(0) as? String ?: ""
                        val callback = chain.getArg(1)
                        if (callback != null) {
                            runCatching {
                                val onResult = callback.javaClass.methods.firstOrNull {
                                    it.name == "onResult" && it.parameterCount == 3
                                }
                                onResult?.invoke(callback, deviceId, 4, "disabled by user")
                            }
                        }
                        null
                    }?.let { handles.add(it) }
                }
        }

        return handles
    }
}

/**
 * Telemetry opt-out strategy for HyperOS 4 MiuiAnalytics (`com.miui.analytics`).
 *
 * Verified against HyperOS 4.0.6.0 `com.miui.analytics.apk`:
 * - `com.miui.analytics.AnalyticsService`
 * - `com.miui.analytics.onetrack.OneTrackService`
 * - `com.miui.analytics.onetrack.TrackService`
 * - `com.miui.analytics.EventService`
 * - `com.miui.analytics.AppenderService`
 * - `com.miui.analytics.internal.WakeupService`
 * - `com.miui.analytics.internal.JobSchedulerService`
 * - `com.miui.analytics.AnalyticsProvider` & `com.miui.analytics.onetrack.db.OneTrackProvider`
 */
class MiuiAnalyticsHookStrategy : HookStrategy {
    override val id: String = "miui_analytics_telemetry"
    override val targetPackage: String = "com.miui.analytics"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled && config.system.security.blockMiuiAnalytics
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        val serviceTargets = listOf(
            "com.miui.analytics.AnalyticsService",
            "com.miui.analytics.onetrack.OneTrackService",
            "com.miui.analytics.OneTrackService",
            "com.miui.analytics.onetrack.TrackService",
            "com.miui.analytics.TrackService",
            "com.miui.analytics.EventService",
            "com.miui.analytics.AppenderService",
            "com.miui.analytics.internal.WakeupService",
            "com.miui.analytics.WakeupService"
        )
        for (clsName in serviceTargets) {
            val cls = ReflectHelper.loadClassOrNull(classLoader, clsName) ?: continue
            ReflectHelper.findMethodExactOrR8(cls, "onBind", Intent::class.java)?.let { m ->
                if (!m.returnType.isPrimitive) {
                    ReflectHelper.hookSafe(module, "${id}_bind_${cls.simpleName}", m) { chain ->
                        if (config.moduleEnabled && config.system.security.blockMiuiAnalytics) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
            ReflectHelper.findMethodExactOrR8(cls, "onHandleIntent", Intent::class.java)?.let { m ->
                if (m.returnType == Void.TYPE) {
                    ReflectHelper.hookSafe(module, "${id}_intent_${cls.simpleName}", m) { chain ->
                        if (config.moduleEnabled && config.system.security.blockMiuiAnalytics) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
            ReflectHelper.findMethodExactOrR8(
                cls,
                "onStartCommand",
                Intent::class.java,
                Int::class.javaPrimitiveType!!,
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                if (m.returnType == Int::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_start_${cls.simpleName}", m) { chain ->
                        if (config.moduleEnabled && config.system.security.blockMiuiAnalytics) {
                            Service.START_NOT_STICKY
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        for (jobClsName in listOf(
            "com.miui.analytics.internal.JobSchedulerService",
            "com.miui.analytics.JobSchedulerService"
        )) {
            val cls = ReflectHelper.loadClassOrNull(classLoader, jobClsName) ?: continue
            ReflectHelper.findMethodExactOrR8(cls, "onStartJob", JobParameters::class.java)?.let { m ->
                if (m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_job_${cls.simpleName}", m) { chain ->
                        if (config.moduleEnabled && config.system.security.blockMiuiAnalytics) {
                            false
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        for (providerClsName in listOf(
            "com.miui.analytics.AnalyticsProvider",
            "com.miui.analytics.onetrack.db.OneTrackProvider"
        )) {
            val cls = ReflectHelper.loadClassOrNull(classLoader, providerClsName) ?: continue
            ReflectHelper.findMethodExactOrR8(
                cls,
                "call",
                String::class.java,
                String::class.java,
                Bundle::class.java
            )?.let { m ->
                if (m.returnType == Bundle::class.java) {
                    ReflectHelper.hookSafe(module, "${id}_provider_call_${cls.simpleName}", m) { chain ->
                        if (config.moduleEnabled && config.system.security.blockMiuiAnalytics) {
                            Bundle()
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
            ReflectHelper.findMethodExactOrR8(cls, "insert", Uri::class.java, ContentValues::class.java)?.let { m ->
                if (!m.returnType.isPrimitive) {
                    ReflectHelper.hookSafe(module, "${id}_provider_insert_${cls.simpleName}", m) { chain ->
                        if (config.moduleEnabled && config.system.security.blockMiuiAnalytics) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
            ReflectHelper.findMethodExactOrR8(
                cls,
                "update",
                Uri::class.java,
                ContentValues::class.java,
                String::class.java,
                Array<String>::class.java
            )?.let { m ->
                if (m.returnType == Int::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_provider_update_${cls.simpleName}", m) { chain ->
                        if (config.moduleEnabled && config.system.security.blockMiuiAnalytics) {
                            0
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
