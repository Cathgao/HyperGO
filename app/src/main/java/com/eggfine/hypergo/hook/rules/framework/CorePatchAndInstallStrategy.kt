package com.eggfine.hypergo.hook.rules.framework

import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * System Server (`system`) package manager & default component strategy for HyperOS 4 (Android 17).
 *
 * Verified against real HyperOS 4.0.6.0 `services.jar`, `miui-services.jar`, and `framework.jar`:
 * - `com.android.server.pm.PackageManagerServiceUtils`: `verifySignatures`, `compareSignatures`, `checkDowngrade`
 * - `com.android.server.pm.InstallPackageHelper`: `doesSignatureMatchForPermissions`
 * - `android.util.apk.ApkSignatureVerifier`: `getMinimumSignatureSchemeVersionForTargetSdk`,
 *   `verifySignaturesInternal`, `unsafeGetCertsWithoutVerification`
 * - `com.android.server.pm.PackageManagerServiceImpl`: `getCurrentPackageInstaller`,
 *   `updateDefaultPkgInstallerLocked`, `protectAppFromDeleting`, `needSkipUninstallApp`,
 *   `protectAppFromClearData`, `shouldInstallTargetSdkFail`, `assertValidApkAndInstaller`,
 *   `checkInstallRestriction`, `verifyInstallFromShell`
 * - `com.android.server.pm.verify.domain.DomainVerificationService`: `approvalLevelForDomain`
 */
class CorePatchAndInstallStrategy : HookStrategy {
    override val id: String = "system_corepatch_and_install"
    override val targetPackage: String = "system"
    override val isSystemServer: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled && config.system.framework.isCorePatchOrInstallActive()
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        val cfg = config.system.framework

        // 1. ApkSignatureVerifier (signature scheme & digest verification options)
        if (cfg.corePatchDisableDigestVerify) {
            ReflectHelper.loadClassOrNull(classLoader, "android.util.apk.ApkSignatureVerifier", module)?.let { cls ->
                val unsafeGetCerts = ReflectHelper.findAllMethodsByNameOrR8(cls, "unsafeGetCertsWithoutVerification")
                    .firstOrNull {
                        it.parameterCount == 3 &&
                            it.parameterTypes[1] == String::class.java &&
                            it.parameterTypes[2] == Int::class.javaPrimitiveType
                    }

                ReflectHelper.findMethodExactOrR8(
                    cls,
                    "getMinimumSignatureSchemeVersionForTargetSdk",
                    Int::class.javaPrimitiveType!!
                )?.takeIf { it.returnType == Int::class.javaPrimitiveType }?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_min_sig_scheme", m) { chain ->
                        if (config.moduleEnabled && config.system.framework.corePatchDisableDigestVerify) {
                            1
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }

                ReflectHelper.findAllMethodsByNameOrR8(cls, "verifySignaturesInternal")
                    .filter {
                        it.parameterCount == 4 &&
                            it.parameterTypes[1] == String::class.java &&
                            it.parameterTypes[2] == Int::class.javaPrimitiveType &&
                            it.parameterTypes[3] == Boolean::class.javaPrimitiveType
                    }
                    .forEach { m ->
                        ReflectHelper.hookSafe(module, "${id}_verify_sig_internal", m) { chain ->
                            if (!config.moduleEnabled || !config.system.framework.corePatchDisableDigestVerify) {
                                return@hookSafe chain.proceed()
                            }
                            val input = chain.getArg(0)
                            val apkPath = chain.getArg(1)
                            val res = chain.proceed(arrayOf(input, apkPath, 1, false))
                            if (unsafeGetCerts != null && res != null &&
                                ReflectHelper.invokeMethod(res, "isError") == true
                            ) {
                                runCatching { unsafeGetCerts.invoke(null, input, apkPath, 1) }
                                    .getOrNull() ?: res
                            } else {
                                res
                            }
                        }?.let { handles.add(it) }
                    }
            }
        }

        // 2. PackageManagerServiceUtils (downgrade + signature comparison)
        if (cfg.corePatchAllowDowngrade || cfg.corePatchAllowMismatchedSign) {
            ReflectHelper.loadClassOrNull(classLoader, "com.android.server.pm.PackageManagerServiceUtils", module)
                ?.let { cls ->
                    if (cfg.corePatchAllowDowngrade) {
                        ReflectHelper.findAllMethodsByNameOrR8(cls, "checkDowngrade")
                            .filter { it.returnType == Void.TYPE }
                            .forEach { m ->
                                ReflectHelper.hookSafe(module, "${id}_downgrade_${m.parameterCount}", m) { chain ->
                                    if (config.moduleEnabled && config.system.framework.corePatchAllowDowngrade) {
                                        null
                                    } else {
                                        chain.proceed()
                                    }
                                }?.let { handles.add(it) }
                            }
                    }

                    if (cfg.corePatchAllowMismatchedSign) {
                        ReflectHelper.findAllMethodsByNameOrR8(cls, "verifySignatures").forEach { m ->
                            if (m.returnType == Boolean::class.javaPrimitiveType) {
                                ReflectHelper.hookSafe(module, "${id}_verify_sigs_${m.parameterCount}", m) { chain ->
                                    if (!config.moduleEnabled || !config.system.framework.corePatchAllowMismatchedSign) {
                                        return@hookSafe chain.proceed()
                                    }
                                    try {
                                        chain.proceed()
                                    } catch (t: Throwable) {
                                        val isPme =
                                            t.javaClass.name == "com.android.server.pm.PackageManagerException" ||
                                                t.cause?.javaClass?.name ==
                                                "com.android.server.pm.PackageManagerException"
                                        if (isPme) {
                                            // Must return false (compatMatch = false). Returning true forces
                                            // KeySetManagerService.removeAppKeySetDataLPw on APEX/new packages
                                            // and crashes system_server during boot.
                                            false
                                        } else {
                                            throw t
                                        }
                                    }
                                }?.let { handles.add(it) }
                            }
                        }
                        for (cmpName in listOf("compareSignatures", "compareSignatureArrays")) {
                            ReflectHelper.findAllMethodsByNameOrR8(cls, cmpName).forEach { m ->
                                if (m.returnType == Int::class.javaPrimitiveType) {
                                    ReflectHelper.hookSafe(module, "${id}_${cmpName}_${m.parameterCount}", m) { chain ->
                                        if (!config.moduleEnabled || !config.system.framework.corePatchAllowMismatchedSign) {
                                            return@hookSafe chain.proceed()
                                        }
                                        val raw = chain.proceed()
                                        val orig = raw as? Int ?: return@hookSafe raw
                                        if (orig == -3) {
                                            0 // PackageManager.SIGNATURE_MATCH (only override SIGNATURE_NO_MATCH)
                                        } else {
                                            orig
                                        }
                                    }?.let { handles.add(it) }
                                }
                            }
                        }
                    }
                }
        }

        // 3. InstallPackageHelper permission signature check
        if (cfg.corePatchBypassPermissionSign) {
            ReflectHelper.loadClassOrNull(classLoader, "com.android.server.pm.InstallPackageHelper", module)
                ?.let { cls ->
                    ReflectHelper.findAllMethodsByNameOrR8(cls, "doesSignatureMatchForPermissions")
                        .filter { it.returnType == Boolean::class.javaPrimitiveType }
                        .forEach { m ->
                            ReflectHelper.hookSafe(module, "${id}_perm_sig_${m.parameterCount}", m) { chain ->
                                if (config.moduleEnabled && config.system.framework.corePatchBypassPermissionSign) {
                                    true
                                } else {
                                    chain.proceed()
                                }
                            }?.let { handles.add(it) }
                        }
                }
        }

        // 4. PackageManagerServiceImpl (MIUI OEM installer & install/uninstall rules)
        val needPmsImpl = cfg.corePatchBypassMinSdk || cfg.useNativePackageInstaller ||
            cfg.allowUninstallProtectedApps || cfg.bypassShellInstallCheck
        if (needPmsImpl) {
            ReflectHelper.loadClassOrNull(classLoader, "com.android.server.pm.PackageManagerServiceImpl", module)
                ?.let { cls ->
                    if (cfg.corePatchBypassMinSdk) {
                        ReflectHelper.findAllMethodsByNameOrR8(cls, "shouldInstallTargetSdkFail")
                            .filter { it.returnType == Boolean::class.javaPrimitiveType }
                            .forEach { m ->
                                ReflectHelper.hookSafe(module, "${id}_min_sdk", m) { chain ->
                                    if (config.moduleEnabled && config.system.framework.corePatchBypassMinSdk) {
                                        false
                                    } else {
                                        chain.proceed()
                                    }
                                }?.let { handles.add(it) }
                            }
                    }

                    if (cfg.useNativePackageInstaller) {
                        ReflectHelper.findMethodExactOrR8(cls, "getCurrentPackageInstaller")
                            ?.takeIf { it.returnType == String::class.java }
                            ?.let { m ->
                                ReflectHelper.hookSafe(module, "${id}_native_installer", m) { chain ->
                                    if (config.moduleEnabled && config.system.framework.useNativePackageInstaller) {
                                        "com.android.packageinstaller"
                                    } else {
                                        chain.proceed()
                                    }
                                }?.let { handles.add(it) }
                            }
                        ReflectHelper.findMethodExactOrR8(cls, "isCTS")
                            ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
                            ?.let { m ->
                                ReflectHelper.hookSafe(module, "${id}_installer_cts", m) { chain ->
                                    if (config.moduleEnabled && config.system.framework.useNativePackageInstaller) {
                                        true
                                    } else {
                                        chain.proceed()
                                    }
                                }?.let { handles.add(it) }
                            }
                    }

                    if (cfg.allowUninstallProtectedApps) {
                        val boolFalseMethods = listOf(
                            "protectAppFromDeleting",
                            "needSkipUninstallApp",
                            "protectAppFromClearData"
                        )
                        for (name in boolFalseMethods) {
                            ReflectHelper.findAllMethodsByNameOrR8(cls, name).forEach { m ->
                                if (m.returnType == Boolean::class.javaPrimitiveType) {
                                    ReflectHelper.hookSafe(module, "${id}_$name", m) { chain ->
                                        if (config.moduleEnabled && config.system.framework.allowUninstallProtectedApps) {
                                            false
                                        } else {
                                            chain.proceed()
                                        }
                                    }?.let { handles.add(it) }
                                }
                            }
                        }
                    }

                    if (cfg.bypassShellInstallCheck) {
                        val voidNoOpMethods = listOf(
                            "assertValidApkAndInstaller",
                            "checkInstallRestriction",
                            "verifyInstallFromShell"
                        )
                        for (name in voidNoOpMethods) {
                            ReflectHelper.findAllMethodsByNameOrR8(cls, name)
                                .filter { it.returnType == Void.TYPE }
                                .forEach { m ->
                                    ReflectHelper.hookSafe(module, "${id}_${name}_${m.parameterCount}", m) { chain ->
                                        if (config.moduleEnabled && config.system.framework.bypassShellInstallCheck) {
                                            null
                                        } else {
                                            chain.proceed()
                                        }
                                    }?.let { handles.add(it) }
                                }
                        }
                    }
                }
        }

        // 5. Disable forced App Link domain verification
        if (cfg.disableDomainVerification) {
            ReflectHelper.loadClassOrNull(
                classLoader,
                "com.android.server.pm.verify.domain.DomainVerificationService",
                module
            )?.let { cls ->
                ReflectHelper.findAllMethodsByNameOrR8(cls, "approvalLevelForDomain").forEach { m ->
                    if (m.returnType == Int::class.javaPrimitiveType) {
                        ReflectHelper.hookSafe(module, "${id}_domain_verify_${m.parameterCount}", m) { chain ->
                            if (config.moduleEnabled && config.system.framework.disableDomainVerification) {
                                0
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
                }
            }
        }

        return handles
    }
}
