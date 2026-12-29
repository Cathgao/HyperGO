package com.eggfine.hypergo.hook.rules.misc

import android.content.Context
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * 4. System IME Full-Screen Bottom Bar Optimization (`system_server`).
 *
 * Verified against HyperOS 4 `_refs/miui-services.jar`, `_refs/services.jar`, and `_refs/miui-framework.jar`
 * (strictly unobfuscated system classes; zero DexKit usage inside `system_server`):
 * - `com.android.server.inputmethod.InputMethodManagerServiceImpl`:
 *   - `isCustomizedInputMethod(String)` checks static `customizedInputMethodList` (4 OEM IMEs).
 *   - `isCallingBetweenCustomIME(Context, int, String)` checks `customizedInputMethodList`.
 *   - `shouldSkipResetDefaultImeForXiaomiIme(String)` protects only Xiaomi/Sogou IME from reset.
 * - `com.miui.server.InputMethodHelper#isSupportMiuiBottom()` gates `enable_miui_ime_bottom_view`.
 * - `android.inputmethodservice.InputMethodServiceInjector`:
 *   - `isImeSupport(Context)` and `isCanLoadPlugin(Context)` check `sImeMinVersionSupport` whitelist.
 * - Strictly preserves `com.miui.securityinputmethod` exclusion so secure keyboard routing stays intact.
 */
class SystemImeOptimizationStrategy : HookStrategy {
    override val id: String = "util_system_ime_fullscreen_bar"
    override val targetPackage: String = "system"
    override val isSystemServer: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled && config.system.utilitiesIme.imeUnlockFullScreenBar
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        // 1. `InputMethodManagerServiceImpl` (`miui-services.jar`)
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.server.inputmethod.InputMethodManagerServiceImpl"
        )?.let { immsImplCls ->
            ReflectHelper.findMethodExactOrR8(
                immsImplCls,
                "isCustomizedInputMethod",
                String::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_is_customized_ime", m) { chain ->
                    if (!config.moduleEnabled || !config.system.utilitiesIme.imeUnlockFullScreenBar) {
                        return@hookSafe chain.proceed()
                    }
                    val imeId = chain.getArg(0) as? String
                    if (imeId.isNullOrBlank() || isSecurityIme(imeId)) {
                        chain.proceed()
                    } else {
                        true
                    }
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(
                immsImplCls,
                "isCallingBetweenCustomIME",
                Context::class.java,
                Int::class.javaPrimitiveType!!,
                String::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_calling_between_custom_ime", m) { chain ->
                    if (!config.moduleEnabled || !config.system.utilitiesIme.imeUnlockFullScreenBar) {
                        return@hookSafe chain.proceed()
                    }
                    val ctx = chain.getArg(0) as? Context ?: return@hookSafe chain.proceed()
                    val uid = chain.getArg(1) as? Int ?: return@hookSafe chain.proceed()
                    val targetPkg = chain.getArg(2) as? String
                    if (targetPkg.isNullOrBlank() || isSecurityIme(targetPkg)) {
                        return@hookSafe chain.proceed()
                    }
                    val callerPkgs = runCatching { ctx.packageManager?.getPackagesForUid(uid) }.getOrNull()
                    if (!callerPkgs.isNullOrEmpty()) true else chain.proceed()
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(
                immsImplCls,
                "shouldSkipResetDefaultImeForXiaomiIme",
                String::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_skip_reset_default_ime", m) { chain ->
                    if (!config.moduleEnabled || !config.system.utilitiesIme.imeUnlockFullScreenBar) {
                        return@hookSafe chain.proceed()
                    }
                    val selectedImeId = chain.getArg(0) as? String
                    if (selectedImeId.isNullOrBlank() || isSecurityIme(selectedImeId)) {
                        chain.proceed()
                    } else {
                        true
                    }
                }?.let { handles.add(it) }
            }
        }

        // 2. `InputMethodHelper` (`miui-services.jar`)
        ReflectHelper.loadClassOrNull(classLoader, "com.miui.server.InputMethodHelper")?.let { helperCls ->
            ReflectHelper.findMethodExactOrR8(helperCls, "isSupportMiuiBottom")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_support_miui_bottom", m) { chain ->
                    if (config.moduleEnabled && config.system.utilitiesIme.imeUnlockFullScreenBar) {
                        true
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        // 3. `InputMethodServiceInjector` (`miui-framework.jar` bootclasspath)
        ReflectHelper.loadClassOrNull(
            classLoader,
            "android.inputmethodservice.InputMethodServiceInjector"
        )?.let { injectorCls ->
            for (methodName in listOf("isImeSupport", "isCanLoadPlugin")) {
                ReflectHelper.findMethodExactOrR8(injectorCls, methodName, Context::class.java)?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_injector_$methodName", m) { chain ->
                        if (!config.moduleEnabled || !config.system.utilitiesIme.imeUnlockFullScreenBar) {
                            return@hookSafe chain.proceed()
                        }
                        val ctx = chain.getArg(0) as? Context ?: return@hookSafe chain.proceed()
                        val pkg = runCatching { ctx.packageName }.getOrNull()
                        if (pkg.isNullOrBlank() || isSecurityIme(pkg)) {
                            chain.proceed()
                        } else {
                            true
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        return handles
    }

    private fun isSecurityIme(pkgOrId: String): Boolean {
        return pkgOrId.startsWith(SECURITY_IME_PKG) || pkgOrId.contains(SECURITY_IME_PKG)
    }

    companion object {
        private const val SECURITY_IME_PKG = "com.miui.securityinputmethod"
    }
}
