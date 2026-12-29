package com.eggfine.hypergo.hook.rules.security

import com.eggfine.hypergo.hook.compat.GuardProviderTargets
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Modifier

/**
 * Privacy of GuardProvider (`com.miui.guardprovider`): no apps are collected or uploaded for the cloud, no commands are taken from
 * pushed messages, and neither the state of the device nor root managers are reported.
 *
 * What goes by another name in every version stands in [GuardProviderTargets].
 */
class GuardProviderHookStrategy : HookStrategy {
    override val id: String = "guard_provider_privacy"
    override val targetPackage: String = "com.miui.guardprovider"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        val sec = config.system.security
        return config.moduleEnabled && (sec.blockGuardApkUpload || sec.blockGuardPushAndRootReport)
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        val cfg = config.system.security

        // 1. Do not collect apps for the cloud, nor upload them
        if (cfg.blockGuardApkUpload) {
            GuardProviderTargets.collect.find(classLoader)?.let { m ->
                val refuse = m.returnType.declaredMethods.firstOrNull {
                    Modifier.isStatic(it.modifiers) && it.returnType == m.returnType && it.parameterTypes.contentEquals(arrayOf(String::class.java))
                }?.apply { isAccessible = true }
                ReflectHelper.hookSafe(module, "${id}_collect_pkgs", m) { chain ->
                    if (refuse != null && config.moduleEnabled && config.system.security.blockGuardApkUpload) {
                        refuse.invoke(null, "disabled by user")
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
            // What was waiting to be uploaded before.
            GuardProviderTargets.upload.find(classLoader)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_pkg_upload_worker", m) { chain ->
                    if (config.moduleEnabled && config.system.security.blockGuardApkUpload) {
                        createWorkerBailoutResult(classLoader, m.returnType) ?: chain.proceed()
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        // 2. Disable remote push command receiver & device telemetry reporting
        if (cfg.blockGuardPushAndRootReport) {
            ReflectHelper.loadClassOrNull(
                classLoader,
                "com.miui.guardprovider.push.GuardPushMessageReceiver"
            )?.let { cls ->
                ReflectHelper.findAllMethodsByNameOrR8(cls, "onReceivePassThroughMessage")
                    .filter { it.returnType == Void.TYPE }
                    .forEach { m ->
                        ReflectHelper.hookSafe(module, "${id}_push_msg", m) { chain ->
                            if (config.moduleEnabled && config.system.security.blockGuardPushAndRootReport) {
                                null
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
            }

            GuardProviderTargets.hasRootManager.find(classLoader)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_env_state", m) { chain ->
                    if (config.moduleEnabled && config.system.security.blockGuardPushAndRootReport) {
                        false
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }

            // This runnable does many things that have nothing to do with each other, each with another object.
            // Only what it does with the app itself is the report.
            GuardProviderTargets.report.find(classLoader)?.let { m ->
                val given = m.declaringClass.declaredFields.filter { !Modifier.isStatic(it.modifiers) && !it.type.isPrimitive }
                    .onEach { it.isAccessible = true }
                ReflectHelper.hookSafe(module, "${id}_device_reporter", m) { chain ->
                    val isReport = config.moduleEnabled && config.system.security.blockGuardPushAndRootReport &&
                        given.any { it.get(chain.thisObject)?.javaClass?.name == "com.miui.guardprovider.GuardApplication" }
                    if (isReport) null else chain.proceed()
                }?.let { handles.add(it) }
            }

            // It never returns null, so an empty result takes its place.
            GuardProviderTargets.askCloud.find(classLoader)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_remote_check", m) { chain ->
                    if (config.moduleEnabled && config.system.security.blockGuardPushAndRootReport) {
                        if (m.returnType == Void.TYPE) null else instantiateEmptyResult(m.returnType) ?: chain.proceed()
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        return handles
    }

    private fun createWorkerBailoutResult(classLoader: ClassLoader, returnType: Class<*>): Any? {
        if (returnType == Void.TYPE) return null
        // 1. Unobfuscated WorkManager fallback
        ReflectHelper.loadClassOrNull(classLoader, "androidx.work.ListenableWorker\$Result")?.let { resultCls ->
            runCatching {
                val m = resultCls.getDeclaredMethod("success")
                m.isAccessible = true
                m.invoke(null)
            }.getOrNull()?.let { if (returnType.isInstance(it)) return it }
        }
        // 2. HyperOS 4.0.6.0 R8-obfuscated ListenableWorker$Result (`lj1`):
        //    `ij1` is the exact non-retry bailout result instantiated at PackageUploadWorker.a():label_00b4,
        //    and `kj1` is Result$Success.
        for (candidateName in listOf("ij1", "kj1")) {
            val subCls = ReflectHelper.loadClassOrNull(classLoader, candidateName) ?: continue
            if (returnType.isAssignableFrom(subCls)) {
                instantiateEmptyResult(subCls)?.let { return it }
            }
        }
        return instantiateEmptyResult(returnType)
    }

    private fun instantiateEmptyResult(cls: Class<*>): Any? {
        return runCatching {
            val ctor = cls.getDeclaredConstructor()
            ctor.isAccessible = true
            ctor.newInstance()
        }.getOrNull()
    }
}
