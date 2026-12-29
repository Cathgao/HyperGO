package com.eggfine.hypergo.hook.rules.misc

import com.eggfine.hypergo.hook.core.DexKitCacheManager
import com.eggfine.hypergo.hook.core.DexMethodDescriptor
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

        // 1. Short-circuit `isValidateFacet()` in `z1.a` (superclass of `com.xiaomi.fido2.TeeTransport`)
        val isValidateFacetMethod = ReflectHelper.loadClassOrNull(classLoader, "com.xiaomi.fido2.TeeTransport")
            ?.let { ReflectHelper.findMethodExactOrR8(it, "isValidateFacet") }
            ?: ReflectHelper.loadClassOrNull(classLoader, "z1.a")
                ?.let { ReflectHelper.findMethodExactOrR8(it, "isValidateFacet") }
            ?: DexKitCacheManager.getOrFindMethod("mifido_is_validate_facet") { bridge ->
                val match = bridge.findMethod {
                    matcher {
                        name = "isValidateFacet"
                        paramCount = 0
                        returnType = "boolean"
                    }
                }.firstOrNull { !Modifier.isAbstract(it.modifiers) } ?: return@getOrFindMethod null
                DexMethodDescriptor(match.className, match.methodName, emptyList())
            }?.resolve(classLoader)

        hookOnce("transport_validate_facet", isValidateFacetMethod) { chain ->
            if (config.moduleEnabled && config.system.utilitiesIme.miFidoUnlockPasskeys) {
                false
            } else {
                chain.proceed()
            }
        }

        // 2. Bypass `FacetIDsValidator` (`n2.c`) top-level validate methods (`f` and `a`)
        val validatorClsName = DexKitCacheManager.getOrFindClass("mifido_facet_validator_cls") { bridge ->
            bridge.findClass {
                matcher {
                    usingStrings("FacetIDsValidator must run work thread", "VendorValidateListener execute")
                }
            }.firstOrNull()?.name
        } ?: "n2.c"

        ReflectHelper.loadClassOrNull(classLoader, validatorClsName)?.let { cls ->
            val validateEntry = cls.declaredMethods.firstOrNull { m ->
                m.returnType == Void.TYPE && m.parameterCount == 3 && !Modifier.isStatic(m.modifiers)
            } ?: ReflectHelper.findMethodByNameOrR8(cls, "f", 3)
            hookOnce("facet_validator_f", validateEntry) { chain ->
                if (config.moduleEnabled && config.system.utilitiesIme.miFidoUnlockPasskeys) {
                    null
                } else {
                    chain.proceed()
                }
            }

            val executeValidate = cls.declaredMethods.firstOrNull { m ->
                m.returnType == Void.TYPE && m.parameterCount == 5 && !Modifier.isStatic(m.modifiers)
            } ?: ReflectHelper.findMethodByNameOrR8(cls, "a", 5)
            hookOnce("facet_validator_a", executeValidate) { chain ->
                if (config.moduleEnabled && config.system.utilitiesIme.miFidoUnlockPasskeys) {
                    null
                } else {
                    chain.proceed()
                }
            }
        }

        // 3. Bypass Xiaomi remote `AppAuthenticationManager` (`d5.b`, https://api.account.xiaomi.com/pass/verify/assetlink)
        val appAuthClsName = DexKitCacheManager.getOrFindClass("mifido_app_auth_mgr_cls") { bridge ->
            bridge.findClass {
                matcher {
                    usingStrings(
                        "https://api.account.xiaomi.com/pass/verify/assetlink",
                        "checkBrowserAppAuthenticationSync>>>"
                    )
                }
            }.firstOrNull()?.name
        } ?: "d5.b"

        ReflectHelper.loadClassOrNull(classLoader, appAuthClsName)?.let { cls ->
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

        // 4. Belt-and-suspenders: bypass `AppClient` (`n2.a#q`) & `BrowserClient` (`n2.b#q`, `n2.b#r`)
        val appClientMethod = DexKitCacheManager.getOrFindMethod("mifido_app_client_validate") { bridge ->
            val match = bridge.findMethod {
                matcher {
                    usingStrings("AppClient", "validateFacetId:", "validateFacetId failed")
                    paramCount = 0
                    returnType = "boolean"
                }
            }.firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(match.className, match.methodName, emptyList())
        }?.resolve(classLoader) ?: ReflectHelper.loadClassOrNull(classLoader, "n2.a")?.let {
            ReflectHelper.findMethodExactOrR8(it, "q")
        }
        hookOnce("app_client_q", appClientMethod) { chain ->
            if (config.moduleEnabled && config.system.utilitiesIme.miFidoUnlockPasskeys) true else chain.proceed()
        }

        val browserClientAppMethod = DexKitCacheManager.getOrFindMethod("mifido_browser_client_app") { bridge ->
            val match = bridge.findMethod {
                matcher {
                    usingStrings("BrowserClient", "validateFacetIdApp:")
                    paramCount = 0
                    returnType = "boolean"
                }
            }.firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(match.className, match.methodName, emptyList())
        }?.resolve(classLoader) ?: ReflectHelper.loadClassOrNull(classLoader, "n2.b")?.let {
            ReflectHelper.findMethodExactOrR8(it, "q")
        }
        hookOnce("browser_client_q", browserClientAppMethod) { chain ->
            if (config.moduleEnabled && config.system.utilitiesIme.miFidoUnlockPasskeys) true else chain.proceed()
        }

        val browserClientMethod = DexKitCacheManager.getOrFindMethod("mifido_browser_client_web") { bridge ->
            val match = bridge.findMethod {
                matcher {
                    usingStrings("BrowserClient", "validateFacetIdBrowser:")
                    paramCount = 0
                    returnType = "boolean"
                }
            }.firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(match.className, match.methodName, emptyList())
        }?.resolve(classLoader) ?: ReflectHelper.loadClassOrNull(classLoader, "n2.b")?.let {
            ReflectHelper.findMethodExactOrR8(it, "r")
        }
        hookOnce("browser_client_r", browserClientMethod) { chain ->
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
