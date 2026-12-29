package com.eggfine.hypergo.hook.rules.misc

import com.eggfine.hypergo.hook.compat.FidoTargets
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/**
 * 2. MI FIDO (`com.fido.asm`) Passkey vendor allowlist / Origin / AssetLinks verification bypass.
 *
 * Verified against HyperOS 4 `_refs/com.fido.asm.apk`:
 * - `com.xiaomi.fido2.MiFidoApplication.init()` initializes `d5.b` (`AppAuthenticationManager`),
 *   registering `d5.b$a` (`n2.c$c`) into `n2.c` (`FacetIDsValidator`).
 * - `m2.j.y()` (`Fido2Processor`) invokes `n2.c.b().f(context, req, transport)`:
 *   - First checks `((com.fido.fido2.client.logical.transport.local.a) bVar).isValidateFacet()`
 *     implemented as `public final boolean isValidateFacet()` in `z1.a` (superclass of `TeeTransport`).
 *   - Then dispatches to `n2.c.a(...)` -> `n2.e.a(...)` -> `d5.b.c/d(...)` (POST to
 *     `https://api.account.xiaomi.com/pass/verify/assetlink`) or `n2.b` (`trusted-browsers.json`)
 *     and `n2.a` (`/.well-known/assetlinks.json` / `fido2-trusted-facets.json`).
 */
class MiFidoPasskeyHookStrategy : HookStrategy {
    override val id: String = "util_mifido_unlock_passkeys"
    override val targetPackage: String = "com.fido.asm"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled && config.system.utilitiesIme.miFidoUnlockPasskeys
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        val hooked = HashSet<String>()

        fun hookOnce(suffix: String, method: Method?, interceptor: (XposedInterface.Chain) -> Any?) {
            if (method == null) return
            val key = "${method.declaringClass.name}#${method.name}(${method.parameterTypes.joinToString(",") { it.name }})"
            if (!hooked.add(key)) return
            ReflectHelper.hookSafe(module, "${id}_$suffix", method, onIntercept = interceptor)?.let { handles.add(it) }
        }

        // 1. Short-circuit `isValidateFacet()` of what `com.xiaomi.fido2.TeeTransport` extends
        hookOnce("transport_validate_facet", FidoTargets.checksCaller.find(classLoader)) { chain ->
            if (config.moduleEnabled && config.system.utilitiesIme.miFidoUnlockPasskeys) {
                false
            } else {
                chain.proceed()
            }
        }

        // 2. Bypass the two top-level validate methods of `FacetIDsValidator`
        FidoTargets.validator.find(classLoader)?.let { cls ->
            val validateEntry = cls.declaredMethods.firstOrNull { m ->
                m.returnType == Void.TYPE && m.parameterCount == 3 && !Modifier.isStatic(m.modifiers)
            }
            hookOnce("facet_validator_f", validateEntry) { chain ->
                if (config.moduleEnabled && config.system.utilitiesIme.miFidoUnlockPasskeys) {
                    null
                } else {
                    chain.proceed()
                }
            }

            val executeValidate = cls.declaredMethods.firstOrNull { m ->
                m.returnType == Void.TYPE && m.parameterCount == 5 && !Modifier.isStatic(m.modifiers)
            }
            hookOnce("facet_validator_a", executeValidate) { chain ->
                if (config.moduleEnabled && config.system.utilitiesIme.miFidoUnlockPasskeys) {
                    null
                } else {
                    chain.proceed()
                }
            }
        }

        // 3. Bypass Xiaomi remote `AppAuthenticationManager` (https://api.account.xiaomi.com/pass/verify/assetlink)
        FidoTargets.authentication.find(classLoader)?.let { cls ->
            val targetMethods = cls.declaredMethods.filter { m ->
                !Modifier.isStatic(m.modifiers) &&
                    m.returnType != Void.TYPE &&
                    !m.returnType.isPrimitive &&
                    m.parameterCount in 4..6 &&
                    m.parameterTypes.firstOrNull() == String::class.java
            }
            targetMethods.forEachIndexed { idx, m ->
                hookOnce("app_auth_${m.name}_$idx", m) { chain ->
                    if (!config.moduleEnabled || !config.system.utilitiesIme.miFidoUnlockPasskeys) {
                        return@hookOnce chain.proceed()
                    }
                    buildTrustedValidateResult(m.returnType) ?: chain.proceed()
                }
            }
        }

        // 4. Belt-and-suspenders: bypass `AppClient` & `BrowserClient`
        hookOnce("app_client_q", FidoTargets.isAppTrusted.find(classLoader)) { chain ->
            if (config.moduleEnabled && config.system.utilitiesIme.miFidoUnlockPasskeys) true else chain.proceed()
        }

        hookOnce("browser_client_q", FidoTargets.isBrowserTrusted.find(classLoader)) { chain ->
            if (config.moduleEnabled && config.system.utilitiesIme.miFidoUnlockPasskeys) true else chain.proceed()
        }

        hookOnce("browser_client_r", FidoTargets.isSiteTrusted.find(classLoader)) { chain ->
            if (config.moduleEnabled && config.system.utilitiesIme.miFidoUnlockPasskeys) true else chain.proceed()
        }

        return handles
    }

    private fun buildTrustedValidateResult(resultCls: Class<*>): Any? {
        return runCatching {
            val instance = resultCls.getDeclaredConstructor().apply { isAccessible = true }.newInstance()
            val boolSetter = resultCls.declaredMethods.firstOrNull {
                it.parameterCount == 1 && it.parameterTypes[0] == Boolean::class.javaPrimitiveType
            }?.apply { isAccessible = true }
            if (boolSetter != null) {
                boolSetter.invoke(instance, true)
            } else {
                resultCls.declaredFields.firstOrNull {
                    it.type == Boolean::class.javaPrimitiveType && !Modifier.isStatic(it.modifiers)
                }?.apply { isAccessible = true }?.setBoolean(instance, true)
            }
            val msgSetter = resultCls.declaredMethods.firstOrNull {
                it.parameterCount == 1 && it.parameterTypes[0] == String::class.java
            }?.apply { isAccessible = true }
            if (msgSetter != null) {
                msgSetter.invoke(instance, "ok")
            } else {
                resultCls.declaredFields.firstOrNull {
                    it.type == String::class.java && !Modifier.isStatic(it.modifiers)
                }?.apply { isAccessible = true }?.set(instance, "ok")
            }
            instance
        }.getOrNull()
    }
}
