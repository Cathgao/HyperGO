package com.eggfine.hypergo.hook.rules.misc

import android.app.Activity
import android.app.Dialog
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.os.Binder
import android.os.Bundle
import android.provider.Settings
import android.text.InputFilter
import android.text.TextUtils
import android.view.View
import android.widget.EditText
import com.eggfine.hypergo.hook.core.DexKitCacheManager
import com.eggfine.hypergo.hook.core.DexMethodDescriptor
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import org.json.JSONArray
import org.json.JSONObject
import java.lang.reflect.Constructor
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/**
 * 1. Xiaomi Passwords (`com.miui.passwords`) dynamic token (TOTP) E2EE cloud sync support.
 *
 * Verified against HyperOS 4 `_refs/com.miui.passwords.apk`:
 * - Local SQLite table `password_record` (`t2.i`) and model `u2.d` store `totpSecret` (`A`),
 *   `totpAlgorithm` (`B`), `totpIssuer` (`C`), `totpDigits` (`D`) plus reserved cloud-synced
 *   columns `syncExtensionStr1..3` (`M`/`N`/`O`) and `syncExtensionNum1..3` (`P`/`Q`/`R`).
 * - `u2.d.J(u2.d)` (server upload JSON) and `P2.c.G(n4.f, Account)` (cloud download parser)
 *   sync `syncExtensionStr1..3` / `syncExtensionNum1..3`, while omitting TOTP fields.
 * - `P2.c.j(u2.d, Cursor)` and `P2.c.g(u2.d)` encrypt/decrypt `password` (`q`) with Xiaomi's
 *   KeyBag E2EE record key (`I3.h` + `H3.c.b(data, keyEntry, mode)`).
 * - We E2EE-encrypt TOTP metadata using the exact same per-record `I3.h` key into
 *   `syncExtensionStr1` (`M`) during upload (`P2.c.j`) and E2EE-decrypt it back into
 *   `totpSecret`/`totpAlgorithm`/`totpIssuer`/`totpDigits` on download (`P2.c.g`), ensuring
 *   zero plaintext secret exposure and full backwards compatibility with non-hooked devices.
 */
class PasswordsHookStrategy : HookStrategy {
    override val id: String = "util_miui_passwords_totp_sync"
    override val targetPackage: String = "com.miui.passwords"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled && config.system.utilitiesIme.cloudAndPasswordsUnlockSync
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        val crypto = resolveE2eeCrypto(classLoader)

        val encryptMethod = DexKitCacheManager.getOrFindMethod("passwords_sync_e2ee_encrypt") { bridge ->
            val match = bridge.findMethod {
                matcher {
                    usingStrings("decrypted password error by local key!", "encryptedPassword")
                    paramCount = 2
                    returnType = "boolean"
                }
            }.firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(
                className = match.className,
                methodName = match.methodName,
                paramTypeNames = match.paramTypeNames
            )
        }?.resolve(classLoader) ?: ReflectHelper.loadClassOrNull(classLoader, "P2.c")?.let { syncCls ->
            ReflectHelper.loadClassOrNull(classLoader, "u2.d")?.let { recordCls ->
                ReflectHelper.findMethodExactOrR8(syncCls, "j", recordCls, Cursor::class.java)
            }
        }

        val decryptMethod = DexKitCacheManager.getOrFindMethod("passwords_sync_e2ee_decrypt") { bridge ->
            val match = bridge.findMethod {
                matcher {
                    usingStrings("start e2ee decrypted , json = ", "encryptedPassword")
                    paramCount = 1
                    returnType = "boolean"
                }
            }.firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(
                className = match.className,
                methodName = match.methodName,
                paramTypeNames = match.paramTypeNames
            )
        }?.resolve(classLoader) ?: ReflectHelper.loadClassOrNull(classLoader, "P2.c")?.let { syncCls ->
            ReflectHelper.loadClassOrNull(classLoader, "u2.d")?.let { recordCls ->
                ReflectHelper.findMethodExactOrR8(syncCls, "g", recordCls)
            }
        }

        val toServerJsonMethod = DexKitCacheManager.getOrFindMethod("passwords_record_to_server_json") { bridge ->
            val match = bridge.findMethod {
                matcher {
                    usingStrings("parse to server content json error = ", "syncExtensionStr1")
                    paramCount = 1
                    returnType = "org.json.JSONObject"
                }
            }.firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(
                className = match.className,
                methodName = match.methodName,
                paramTypeNames = match.paramTypeNames
            )
        }?.resolve(classLoader) ?: ReflectHelper.loadClassOrNull(classLoader, "u2.d")?.let { recordCls ->
            ReflectHelper.findMethodExactOrR8(recordCls, "J", recordCls)
        }

        val fromServerRecordMethod = DexKitCacheManager.getOrFindMethod("passwords_record_from_server_json") { bridge ->
            val match = bridge.findMethod {
                matcher {
                    usingStrings("start parse cloud content json = ", "syncExtensionStr1")
                    paramCount = 2
                }
            }.firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(
                className = match.className,
                methodName = match.methodName,
                paramTypeNames = match.paramTypeNames
            )
        }?.resolve(classLoader) ?: ReflectHelper.loadClassOrNull(classLoader, "P2.c")?.let { syncCls ->
            syncCls.declaredMethods.firstOrNull { m ->
                m.name == "G" && m.parameterCount == 2 && Modifier.isStatic(m.modifiers)
            }?.apply { isAccessible = true }
        }

        // 1. Upload path: E2EE-encrypt TOTP fields into syncExtensionStr1 right after password E2EE succeeds
        if (encryptMethod != null && crypto != null) {
            ReflectHelper.hookSafe(module, "${id}_e2ee_upload_totp", encryptMethod) { chain ->
                val ok = chain.proceed()
                if (!config.moduleEnabled || !config.system.utilitiesIme.cloudAndPasswordsUnlockSync || ok != true) {
                    return@hookSafe ok
                }
                val record = chain.getArg(0) ?: return@hookSafe ok
                val totpSecret = ReflectHelper.getFieldValue<String>(record, "A")?.trim().orEmpty()
                val existingExt1 = ReflectHelper.getFieldValue<String>(record, "M")
                if (totpSecret.isNotEmpty()) {
                    val e2eePwdJson = ReflectHelper.getFieldValue<String>(record, "q")
                    if (!e2eePwdJson.isNullOrBlank()) {
                        val payload = JSONObject().apply {
                            put("s", totpSecret)
                            put("a", ReflectHelper.getFieldValue<String>(record, "B")?.takeIf { it.isNotBlank() } ?: "HMACSHA1")
                            put("i", ReflectHelper.getFieldValue<String>(record, "C").orEmpty())
                            val digits = ReflectHelper.getFieldValue<Int>(record, "D") ?: 6
                            put("d", if (digits > 0) digits else 6)
                        }
                        val encrypted = runE2eeTransform(e2eePwdJson, payload.toString(), crypto, mode = 1)
                        if (!encrypted.isNullOrBlank()) {
                            writeSyncExt1(record, TOTP_EXT_PREFIX + encrypted)
                        }
                    }
                } else if (existingExt1 != null && existingExt1.startsWith(TOTP_EXT_PREFIX)) {
                    // Propagate local TOTP deletion across synced devices
                    writeSyncExt1(record, "")
                }
                ok
            }?.let { handles.add(it) }
        }

        // 2. Download path: capture E2EE key metadata before g(dVar) overwrites q, then decrypt TOTP after g() succeeds
        if (decryptMethod != null && crypto != null) {
            ReflectHelper.hookSafe(module, "${id}_e2ee_download_totp", decryptMethod) { chain ->
                val enabled = config.moduleEnabled && config.system.utilitiesIme.cloudAndPasswordsUnlockSync
                val record = if (enabled) chain.getArg(0) else null
                val rawE2eePwdJson = if (record != null) ReflectHelper.getFieldValue<String>(record, "q") else null
                val ext1 = if (record != null) ReflectHelper.getFieldValue<String>(record, "M") else null

                val ok = chain.proceed()
                if (!enabled || ok != true || record == null) {
                    return@hookSafe ok
                }
                if (!ext1.isNullOrEmpty() && ext1.startsWith(TOTP_EXT_PREFIX) && !rawE2eePwdJson.isNullOrBlank()) {
                    val cipherText = ext1.removePrefix(TOTP_EXT_PREFIX)
                    val decrypted = runE2eeTransform(rawE2eePwdJson, cipherText, crypto, mode = 2)
                    if (!decrypted.isNullOrBlank()) {
                        runCatching {
                            val obj = JSONObject(decrypted)
                            val secret = obj.optString("s").trim()
                            if (secret.isNotEmpty()) {
                                val alg = obj.optString("a").takeIf { it.isNotBlank() } ?: "HMACSHA1"
                                val issuer = obj.optString("i").takeIf { it.isNotEmpty() }
                                val digits = obj.optInt("d", 6).let { if (it > 0) it else 6 }
                                applyTotpToRecord(record, secret, alg, issuer, digits)
                            }
                        }
                    }
                }
                ok
            }?.let { handles.add(it) }
        }

        // 3. Server JSON upload safety hook: ensure non-null syncExtensionStr1 (including empty tombstone) is emitted
        if (toServerJsonMethod != null) {
            ReflectHelper.hookAfter(module, "${id}_to_server_json", toServerJsonMethod) { chain, result ->
                if (!config.moduleEnabled || !config.system.utilitiesIme.cloudAndPasswordsUnlockSync) return@hookAfter
                val record = chain.getArg(0) ?: return@hookAfter
                val json = result as? JSONObject ?: return@hookAfter
                val ext1 = ReflectHelper.getFieldValue<String>(record, "M")
                if (ext1 != null && !json.has("syncExtensionStr1")) {
                    runCatching { json.put("syncExtensionStr1", ext1) }
                }
            }?.let { handles.add(it) }
        }

        // 4. Server record download interop: if server contentJson ever provides native totp* fields directly, parse them
        if (fromServerRecordMethod != null) {
            ReflectHelper.hookAfter(module, "${id}_from_server_json", fromServerRecordMethod) { chain, result ->
                if (!config.moduleEnabled || !config.system.utilitiesIme.cloudAndPasswordsUnlockSync) return@hookAfter
                val record = result ?: return@hookAfter
                val existingSecret = ReflectHelper.getFieldValue<String>(record, "A")
                if (!existingSecret.isNullOrBlank()) return@hookAfter
                val cloudRecord = chain.getArg(0) ?: return@hookAfter
                val contentJson = ReflectHelper.getFieldValue<JSONObject>(cloudRecord, "h") ?: return@hookAfter
                val nativeSecret = contentJson.optString("totpSecret").trim()
                if (nativeSecret.isNotEmpty()) {
                    val alg = contentJson.optString("totpAlgorithm").takeIf { it.isNotBlank() } ?: "HMACSHA1"
                    val issuer = contentJson.optString("totpIssuer").takeIf { it.isNotEmpty() }
                    val digits = contentJson.optInt("totpDigits", 6).let { if (it > 0) it else 6 }
                    applyTotpToRecord(record, nativeSecret, alg, issuer, digits)
                }
            }?.let { handles.add(it) }
        }

        return handles
    }

    private data class E2eeCryptoHandles(
        val cipherCls: Class<*>,
        val cipherMethod: Method,
        val keyEntryCtor: Constructor<*>,
        val keyMgrCls: Class<*>,
        val keyMgrGetInstance: Method
    )

    private fun resolveE2eeCrypto(classLoader: ClassLoader): E2eeCryptoHandles? {
        val cipherClsName = DexKitCacheManager.getOrFindClass("passwords_e2ee_cipher_cls") { bridge ->
            bridge.findClass {
                matcher {
                    usingStrings("encrypt data length too short", "need prefix")
                }
            }.firstOrNull()?.name
        } ?: "H3.c"

        val keyEntryClsName = DexKitCacheManager.getOrFindClass("passwords_e2ee_key_entry_cls") { bridge ->
            bridge.findClass {
                matcher {
                    usingStrings("KeyEntry{nameSpace=", "encryptedRecordKey")
                }
            }.firstOrNull()?.name
        } ?: "I3.h"

        val keyMgrClsName = DexKitCacheManager.getOrFindClass("passwords_e2ee_key_mgr_cls") { bridge ->
            bridge.findClass {
                matcher {
                    usingStrings("context is null or nameSpace is null", "DECRYPT_APPKEY")
                }
            }.firstOrNull()?.name
        } ?: "I3.d"

        val cipherCls = ReflectHelper.loadClassOrNull(classLoader, cipherClsName) ?: return null
        val keyEntryCls = ReflectHelper.loadClassOrNull(classLoader, keyEntryClsName) ?: return null
        val keyMgrCls = ReflectHelper.loadClassOrNull(classLoader, keyMgrClsName) ?: return null

        val cipherMethod = cipherCls.declaredMethods.firstOrNull { m ->
            m.parameterCount == 3 &&
                m.parameterTypes[0] == String::class.java &&
                m.parameterTypes[1] == keyEntryCls &&
                m.parameterTypes[2] == Int::class.javaPrimitiveType &&
                m.returnType == String::class.java
        }?.apply { isAccessible = true } ?: return null

        val keyEntryCtor = keyEntryCls.declaredConstructors.firstOrNull { c ->
            c.parameterCount == 4 &&
                c.parameterTypes[0] == String::class.java &&
                c.parameterTypes[1] == String::class.java &&
                c.parameterTypes[2] == String::class.java &&
                c.parameterTypes[3] == Long::class.javaPrimitiveType
        }?.apply { isAccessible = true } ?: return null

        val keyMgrGetInstance = keyMgrCls.declaredMethods.firstOrNull { m ->
            Modifier.isStatic(m.modifiers) &&
                m.parameterCount == 0 &&
                m.returnType == keyMgrCls
        }?.apply { isAccessible = true } ?: return null

        return E2eeCryptoHandles(
            cipherCls = cipherCls,
            cipherMethod = cipherMethod,
            keyEntryCtor = keyEntryCtor,
            keyMgrCls = keyMgrCls,
            keyMgrGetInstance = keyMgrGetInstance
        )
    }

    private fun runE2eeTransform(
        e2eePwdJson: String,
        input: String,
        crypto: E2eeCryptoHandles,
        mode: Int
    ): String? {
        return runCatching {
            val meta = JSONObject(e2eePwdJson)
            val encRecordKey = meta.optString("encryptedRecordKey")
            val recordIv = meta.optString("recordIV")
            if (encRecordKey.isBlank() || recordIv.isBlank() || !meta.has("appKeyVersion")) {
                return null
            }
            val appKeyVersion = meta.getLong("appKeyVersion")
            val mgr = crypto.keyMgrGetInstance.invoke(null) ?: return null
            val namespace = ReflectHelper.getFieldValue<String>(mgr, "f")
                ?: crypto.keyMgrCls.declaredFields
                    .firstOrNull { it.type == String::class.java && !Modifier.isStatic(it.modifiers) }
                    ?.apply { isAccessible = true }
                    ?.let { it.get(mgr) as? String }
                ?: return null
            val keyEntry = crypto.keyEntryCtor.newInstance(namespace, encRecordKey, recordIv, appKeyVersion)
            val cipher = crypto.cipherCls.getDeclaredConstructor().apply { isAccessible = true }.newInstance()
            crypto.cipherMethod.invoke(cipher, input, keyEntry, mode) as? String
        }.getOrNull()
    }

    private fun writeSyncExt1(record: Any, value: String) {
        ReflectHelper.setFieldValue(record, "M", value)
        val cv = (ReflectHelper.invokeMethod(record, "a") as? ContentValues)
            ?: ReflectHelper.getFieldValue<ContentValues>(record, "a")
        cv?.put("syncExtensionStr1", value)
    }

    private fun applyTotpToRecord(
        record: Any,
        secret: String,
        algorithm: String,
        issuer: String?,
        digits: Int
    ) {
        ReflectHelper.setFieldValue(record, "A", secret)
        ReflectHelper.setFieldValue(record, "B", algorithm)
        ReflectHelper.setFieldValue(record, "C", issuer)
        ReflectHelper.setFieldValue(record, "D", digits)
        val cv = (ReflectHelper.invokeMethod(record, "a") as? ContentValues)
            ?: ReflectHelper.getFieldValue<ContentValues>(record, "a")
        if (cv != null) {
            cv.put("totpSecret", secret)
            cv.put("totpAlgorithm", algorithm)
            if (issuer.isNullOrEmpty()) {
                cv.putNull("totpIssuer")
            } else {
                cv.put("totpIssuer", issuer)
            }
            cv.put("totpDigits", digits)
        }
    }

    companion object {
        private const val TOTP_EXT_PREFIX = "hg_totp_e2ee_v1:"
    }
}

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

/**
 * 3. Xiaomi Phrase & System Clipboard (`com.miui.phrase`) count & expiration limit unlock.
 *
 * Verified against HyperOS 4 `_refs/com.miui.phrase.apk`:
 * - Frequent phrase 20-item UI caps in `com.miui.phrase.PhraseEditActivity#onClick(View)` (`R.id.fab`)
 *   and quick-phrase dialog `com.miui.phrase.l#onClick(View)` (`R.id.add_phrase`), plus optional
 *   `EditText` length filter in `com.miui.phrase.AddPhraseActivity#onCreate(Bundle)`.
 * - System clipboard 72h expiry (`TWELVE_HOUR_TIME_INTERVAL = 259200000L`) and 20-item truncation in:
 *   - `N1.c#e(Context, SQLiteDatabase, ClipboardContentModel, String)` (save path called by `InputProvider`)
 *   - `com.miui.inputmethod.MiuiClipboardManager#getNoExpiredClipboardData(Context, String, long)`
 *   - `com.miui.inputmethod.MiuiClipboardManager#addContentListToJsonArray(String, boolean, List, String)`
 *   - `com.miui.inputmethod.InputMethodClipboardPhrasePopupView#lambda$updateClipboardData$12(ClipboardContentModel)`
 *   - `com.miui.inputmethod.MiuiClipboardManager#init()` (`MAX_CLIP_CONTENT_SIZE = 30000`) and
 *     legacy clear helpers (`clearOldClipboard`, `clearOldClipboardContent`, `clearOldClipboardNew`).
 * - Bonus IME synergy (gated by `imeUnlockFullScreenBar`): `com.miui.provider.InputProvider#f()`
 *   whitelists only 4 OEM keyboards (`f2954f`); allowing the current default IME package grants
 *   full clipboard & phrase access to unlocked 3rd-party IMEs without opening access to arbitrary apps.
 */
class PhraseHookStrategy : HookStrategy {
    override val id: String = "util_miui_phrase_clipboard_limits"
    override val targetPackage: String = "com.miui.phrase"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled &&
            (config.system.utilitiesIme.phraseUnlockClipboardLimits ||
                config.system.utilitiesIme.imeUnlockFullScreenBar)
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        val addPhraseActivityCls = ReflectHelper.loadClassOrNull(classLoader, "com.miui.phrase.AddPhraseActivity")
        val clipboardMgrCls = ReflectHelper.loadClassOrNull(classLoader, "com.miui.inputmethod.MiuiClipboardManager")
        val clipModelCls = ReflectHelper.loadClassOrNull(classLoader, "com.miui.inputmethod.ClipboardContentModel")

        // 1. Lift 20-phrase cap in PhraseEditActivity FAB onClick
        ReflectHelper.loadClassOrNull(classLoader, "com.miui.phrase.PhraseEditActivity")?.let { editCls ->
            ReflectHelper.findMethodExactOrR8(editCls, "onClick", View::class.java)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_phrase_edit_fab", m) { chain ->
                    if (!config.moduleEnabled || !config.system.utilitiesIme.phraseUnlockClipboardLimits) {
                        return@hookSafe chain.proceed()
                    }
                    val activity = chain.thisObject as? Activity ?: return@hookSafe chain.proceed()
                    val view = chain.getArg(0) as? View ?: return@hookSafe chain.proceed()
                    val fabId = activity.resources.getIdentifier("fab", "id", activity.packageName)
                    if (fabId != 0 && view.id == fabId && addPhraseActivityCls != null) {
                        val intent = Intent(activity, addPhraseActivityCls).apply {
                            action = "com.miui.intent.action.PHRASE_ADD"
                        }
                        activity.startActivityForResult(intent, 0)
                        null
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        // 2. Lift 20-phrase cap in quick-phrase Dialog (`com.miui.phrase.l#onClick`)
        val phraseDialogClsName = DexKitCacheManager.getOrFindClass("phrase_quick_dialog_cls") { bridge ->
            bridge.findClass {
                matcher {
                    superClass = "android.app.Dialog"
                    interfaces { add("android.view.View\$OnClickListener") }
                    usingStrings("status_bar_height", "dimen", "android")
                }
            }.firstOrNull()?.name
        } ?: "com.miui.phrase.l"

        ReflectHelper.loadClassOrNull(classLoader, phraseDialogClsName)?.let { dlgCls ->
            ReflectHelper.findMethodExactOrR8(dlgCls, "onClick", View::class.java)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_phrase_dialog_add", m) { chain ->
                    if (!config.moduleEnabled || !config.system.utilitiesIme.phraseUnlockClipboardLimits) {
                        return@hookSafe chain.proceed()
                    }
                    val dialog = chain.thisObject as? Dialog ?: return@hookSafe chain.proceed()
                    val view = chain.getArg(0) as? View ?: return@hookSafe chain.proceed()
                    val ctx = dialog.context
                    val addId = ctx.resources.getIdentifier("add_phrase", "id", ctx.packageName)
                    if (addId != 0 && view.id == addId && addPhraseActivityCls != null) {
                        val intent = Intent(ctx, addPhraseActivityCls).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                        }
                        ctx.startActivity(intent)
                        dialog.dismiss()
                        null
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        // 3. Strip any EditText LengthFilter in AddPhraseActivity so long phrases are not truncated
        if (addPhraseActivityCls != null) {
            ReflectHelper.findMethodExactOrR8(addPhraseActivityCls, "onCreate", Bundle::class.java)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_add_phrase_length", m) { chain, _ ->
                    if (!config.moduleEnabled || !config.system.utilitiesIme.phraseUnlockClipboardLimits) return@hookAfter
                    val activity = chain.thisObject as? Activity ?: return@hookAfter
                    val editText = ReflectHelper.getFieldValue<EditText>(activity, "s") ?: return@hookAfter
                    val current = editText.filters ?: return@hookAfter
                    if (current.any { it is InputFilter.LengthFilter }) {
                        editText.filters = current.filterNot { it is InputFilter.LengthFilter }.toTypedArray()
                    }
                }?.let { handles.add(it) }
            }
        }

        // 4. Primary clipboard save pipeline (`N1.c#e`): skip 72h expiration deletion & raise 20-item cap
        val saveAppendMethod = DexKitCacheManager.getOrFindMethod("phrase_clip_save_append") { bridge ->
            val match = bridge.findMethod {
                matcher {
                    usingStrings("InputPhraseUtils", "addContentToJsonArray newList size = ")
                    paramCount = 4
                    returnType = "java.lang.String"
                }
            }.firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(match.className, match.methodName, match.paramTypeNames)
        }?.resolve(classLoader) ?: ReflectHelper.loadClassOrNull(classLoader, "N1.c")?.let { utilCls ->
            utilCls.declaredMethods.firstOrNull { m ->
                m.name == "e" && m.parameterCount == 4 && m.returnType == String::class.java
            }?.apply { isAccessible = true }
        }

        if (saveAppendMethod != null && clipboardMgrCls != null) {
            ReflectHelper.hookSafe(module, "${id}_clip_save_no_expire", saveAppendMethod) { chain ->
                if (!config.moduleEnabled || !config.system.utilitiesIme.phraseUnlockClipboardLimits) {
                    return@hookSafe chain.proceed()
                }
                val newItem = chain.getArg(2)
                val oldJson = chain.getArg(3) as? String
                val existingRaw = ReflectHelper.invokeStaticMethod(clipboardMgrCls, "jsonToBeanList", oldJson) as? List<*>
                    ?: return@hookSafe chain.proceed()

                val merged = ArrayList<Any>(existingRaw.size + 1)
                if (newItem != null) {
                    merged.add(newItem)
                }
                for (item in existingRaw) {
                    if (item == null) continue
                    if (newItem != null && item == newItem) continue
                    if (merged.size >= MAX_UNLOCKED_CLIPBOARD_ITEMS) break
                    merged.add(item)
                }

                val outArray = JSONArray()
                for (item in merged) {
                    val obj = ReflectHelper.invokeMethod(item, "toJSONObject") as? JSONObject ?: continue
                    outArray.put(obj)
                }
                outArray.toString()
            }?.let { handles.add(it) }
        }

        // 5. Clipboard read path & cross-device merge (`MiuiClipboardManager`)
        if (clipboardMgrCls != null) {
            ReflectHelper.findMethodExactOrR8(
                clipboardMgrCls,
                "getNoExpiredClipboardData",
                Context::class.java,
                String::class.java,
                Long::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_clip_read_no_expire", m) { chain ->
                    if (!config.moduleEnabled || !config.system.utilitiesIme.phraseUnlockClipboardLimits) {
                        return@hookSafe chain.proceed()
                    }
                    val rawJson = chain.getArg(1) as? String
                    val parsed = ReflectHelper.invokeStaticMethod(clipboardMgrCls, "jsonToBeanList", rawJson) as? List<*>
                        ?: return@hookSafe chain.proceed()
                    val result = ArrayList<Any>(minOf(parsed.size, MAX_UNLOCKED_CLIPBOARD_ITEMS))
                    for (item in parsed) {
                        if (item == null) continue
                        val content = ReflectHelper.invokeMethod(item, "getContent") as? String
                        if (TextUtils.isEmpty(content)) continue
                        result.add(item)
                        if (result.size >= MAX_UNLOCKED_CLIPBOARD_ITEMS) break
                    }
                    result
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(
                clipboardMgrCls,
                "addContentListToJsonArray",
                String::class.java,
                Boolean::class.javaPrimitiveType!!,
                List::class.java,
                String::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_clip_merge_list", m) { chain ->
                    if (!config.moduleEnabled || !config.system.utilitiesIme.phraseUnlockClipboardLimits) {
                        return@hookSafe chain.proceed()
                    }
                    val deviceId = chain.getArg(0) as? String
                    val keepTemp = chain.getArg(1) as? Boolean ?: false
                    val incoming = chain.getArg(2) as? List<*> ?: emptyList<Any>()
                    val oldJson = chain.getArg(3) as? String
                    val existing = ReflectHelper.invokeStaticMethod(clipboardMgrCls, "jsonToBeanList", oldJson) as? List<*>
                        ?: emptyList<Any>()

                    val unique = LinkedHashSet<Any>()
                    for (item in incoming) if (item != null) unique.add(item)
                    for (item in existing) if (item != null) unique.add(item)

                    val sorted = unique.sortedByDescending { item ->
                        (ReflectHelper.invokeMethod(item, "getTime") as? Long) ?: 0L
                    }
                    val outArray = JSONArray()
                    for (item in sorted) {
                        val isTemp = (ReflectHelper.invokeMethod(item, "isTemp") as? Boolean) ?: false
                        val itemDev = ReflectHelper.invokeMethod(item, "getDeviceId") as? String
                        if (!keepTemp && isTemp && !TextUtils.isEmpty(deviceId) && deviceId == itemDev) {
                            continue
                        }
                        val obj = ReflectHelper.invokeMethod(item, "toJSONObject") as? JSONObject ?: continue
                        outArray.put(obj)
                        if (outArray.length() >= MAX_UNLOCKED_CLIPBOARD_ITEMS) break
                    }
                    outArray.toString()
                }?.let { handles.add(it) }
            }

            // Bump MAX_CLIP_CONTENT_SIZE (30000 -> 300000) when enabled; restore 30000 when disabled
            ReflectHelper.findMethodExactOrR8(clipboardMgrCls, "init")?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_clip_max_content_size", m) { _, _ ->
                    val targetLimit = if (config.moduleEnabled && config.system.utilitiesIme.phraseUnlockClipboardLimits) {
                        MAX_UNLOCKED_CONTENT_CHARS
                    } else {
                        DEFAULT_CONTENT_CHARS
                    }
                    ReflectHelper.setStaticFieldValue(clipboardMgrCls, "MAX_CLIP_CONTENT_SIZE", targetLimit)
                }?.let { handles.add(it) }
            }

            // Prevent legacy clipboard wipe helpers from clearing existing clipboard entries
            for (clearName in listOf("clearOldClipboard", "clearOldClipboardContent", "clearOldClipboardNew")) {
                ReflectHelper.findMethodExactOrR8(clipboardMgrCls, clearName, Context::class.java)?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_skip_$clearName", m) { chain ->
                        if (config.moduleEnabled && config.system.utilitiesIme.phraseUnlockClipboardLimits) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        // 6. Live popup list cap (`InputMethodClipboardPhrasePopupView#lambda$updateClipboardData$12`)
        if (clipModelCls != null) {
            ReflectHelper.loadClassOrNull(
                classLoader,
                "com.miui.inputmethod.InputMethodClipboardPhrasePopupView"
            )?.let { popupCls ->
                val updateLambda = ReflectHelper.findMethodExactOrR8(
                    popupCls,
                    "lambda\$updateClipboardData\$12",
                    clipModelCls
                ) ?: popupCls.declaredMethods.firstOrNull { m ->
                    m.name.startsWith("lambda\$updateClipboardData\$") &&
                        m.parameterCount == 1 &&
                        m.parameterTypes[0] == clipModelCls
                }?.apply { isAccessible = true }

                if (updateLambda != null) {
                    ReflectHelper.hookSafe(module, "${id}_popup_live_cap", updateLambda) { chain ->
                        if (!config.moduleEnabled || !config.system.utilitiesIme.phraseUnlockClipboardLimits) {
                            return@hookSafe chain.proceed()
                        }
                        val popup = chain.thisObject ?: return@hookSafe chain.proceed()
                        val adapter = ReflectHelper.getFieldValue<Any>(popup, "mInputMethodClipboardAdapter")
                        @Suppress("UNCHECKED_CAST")
                        val adapterList = ReflectHelper.invokeMethod(adapter, "getAdapterList") as? MutableList<Any?>
                        val newModel = chain.getArg(0)
                        val preservedTail = if (adapterList != null &&
                            adapterList.size in 20 until MAX_UNLOCKED_CLIPBOARD_ITEMS
                        ) {
                            adapterList.lastOrNull()
                        } else {
                            null
                        }

                        val res = chain.proceed()
                        if (preservedTail != null &&
                            adapterList != null &&
                            preservedTail != newModel &&
                            adapterList.size < MAX_UNLOCKED_CLIPBOARD_ITEMS &&
                            !adapterList.contains(preservedTail)
                        ) {
                            adapterList.add(preservedTail)
                            ReflectHelper.setFieldValue(popup, "mCurrentImeClipboardList", adapterList)
                        }
                        res
                    }?.let { handles.add(it) }
                }
            }
        }

        // 7. Synergy for `imeUnlockFullScreenBar`: allow active default 3rd-party IME to access InputProvider
        val inputProviderCheck = DexKitCacheManager.getOrFindMethod("phrase_input_provider_whitelist") { bridge ->
            val match = bridge.findMethod {
                matcher {
                    usingStrings("InputProvider", "Invalid caller UID: ")
                    paramCount = 0
                    returnType = "boolean"
                }
            }.firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(match.className, match.methodName, emptyList())
        }?.resolve(classLoader) ?: ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.provider.InputProvider"
        )?.let { ReflectHelper.findMethodExactOrR8(it, "f") }

        if (inputProviderCheck != null) {
            ReflectHelper.hookSafe(module, "${id}_input_provider_active_ime", inputProviderCheck) { chain ->
                val allowed = chain.proceed() as? Boolean ?: false
                if (allowed || !config.moduleEnabled || !config.system.utilitiesIme.imeUnlockFullScreenBar) {
                    return@hookSafe allowed
                }
                val provider = chain.thisObject as? ContentProvider ?: return@hookSafe false
                val ctx = provider.context ?: return@hookSafe false
                val callingUid = Binder.getCallingUid()
                if (callingUid <= 0) return@hookSafe false
                val callerPkg = runCatching { ctx.packageManager.getNameForUid(callingUid) }.getOrNull()
                    ?: return@hookSafe false
                if (callerPkg == ctx.packageName) return@hookSafe true
                val defaultIme = runCatching {
                    Settings.Secure.getString(ctx.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
                }.getOrNull().orEmpty()
                val activeImePkg = defaultIme.substringBefore('/')
                activeImePkg.isNotEmpty() && callerPkg == activeImePkg
            }?.let { handles.add(it) }
        }

        return handles
    }

    companion object {
        private const val MAX_UNLOCKED_CLIPBOARD_ITEMS = 500
        private const val MAX_UNLOCKED_CONTENT_CHARS = 300_000
        private const val DEFAULT_CONTENT_CHARS = 30_000
    }
}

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
