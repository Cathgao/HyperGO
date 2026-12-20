package com.eggfine.hypergo.hook.rules.security

import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * Local privacy & background upload controls for HyperOS 4 GuardProvider (`com.miui.guardprovider`).
 *
 * Verified against HyperOS 4.0.6.0 `com.miui.guardprovider.apk`:
 * - `com.miui.guardprovider.action.impl.PackageUploadWorker.a()`
 * - `com.miui.guardprovider.action.impl.CollectPackagesAction.a(Context, Object)`
 * - `com.miui.guardprovider.push.GuardPushMessageReceiver.onReceivePassThroughMessage(Context, MiPushMessage)`
 * - `af2.n(GuardApplication)Z`, `a3.run()V`, `ar3.g(GuardApplication, re2)`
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

        // 1. Pause background package inventory / APK upload workers
        if (cfg.blockGuardApkUpload) {
            ReflectHelper.loadClassOrNull(
                classLoader,
                "com.miui.guardprovider.action.impl.PackageUploadWorker"
            )?.let { cls ->
                ReflectHelper.findMethodExactOrR8(cls, "a")?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_pkg_upload_worker", m) { chain ->
                        if (config.moduleEnabled && config.system.security.blockGuardApkUpload) {
                            createWorkerBailoutResult(classLoader, m.returnType) ?: chain.proceed()
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }

            ReflectHelper.loadClassOrNull(
                classLoader,
                "com.miui.guardprovider.action.impl.CollectPackagesAction"
            )?.let { cls ->
                ReflectHelper.findAllMethodsByNameOrR8(cls, "a")
                    .filter { it.parameterCount == 2 && it.returnType == Void.TYPE }
                    .forEach { m ->
                        ReflectHelper.hookSafe(module, "${id}_collect_pkgs", m) { chain ->
                            if (config.moduleEnabled && config.system.security.blockGuardApkUpload) {
                                null
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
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

            ReflectHelper.loadClassOrNull(classLoader, "af2")?.let { cls ->
                ReflectHelper.findAllMethodsByNameOrR8(cls, "n")
                    .filter { it.returnType == Boolean::class.javaPrimitiveType }
                    .forEach { m ->
                        ReflectHelper.hookSafe(module, "${id}_env_state", m) { chain ->
                            if (config.moduleEnabled && config.system.security.blockGuardPushAndRootReport) {
                                false
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
            }

            // `a3` is an R8-merged synthetic Runnable with 16 branches (CountDownLatch, EmojiCompat, Toolbar, etc.);
            // ONLY skip when `this.c` is `com.miui.guardprovider.GuardApplication` (branch b == 6: DeviceStateReporter).
            ReflectHelper.loadClassOrNull(classLoader, "a3")?.let { cls ->
                ReflectHelper.findMethodExactOrR8(cls, "run")?.let { m ->
                    if (m.returnType == Void.TYPE) {
                        ReflectHelper.hookSafe(module, "${id}_device_reporter", m) { chain ->
                            if (config.moduleEnabled && config.system.security.blockGuardPushAndRootReport) {
                                val targetObj = ReflectHelper.getFieldValue<Any>(chain.thisObject, "c")
                                if (targetObj?.javaClass?.name == "com.miui.guardprovider.GuardApplication") {
                                    return@hookSafe null
                                }
                            }
                            chain.proceed()
                        }?.let { handles.add(it) }
                    }
                }
            }

            // `ar3.g(GuardApplication, re2)` returns non-null `h63`; instantiate empty result instead of null.
            ReflectHelper.loadClassOrNull(classLoader, "ar3")?.let { cls ->
                ReflectHelper.findAllMethodsByNameOrR8(cls, "g")
                    .filter { it.parameterCount == 2 }
                    .forEach { m ->
                        ReflectHelper.hookSafe(module, "${id}_remote_check", m) { chain ->
                            if (config.moduleEnabled && config.system.security.blockGuardPushAndRootReport) {
                                if (m.returnType == Void.TYPE) {
                                    null
                                } else {
                                    instantiateEmptyResult(m.returnType) ?: chain.proceed()
                                }
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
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
