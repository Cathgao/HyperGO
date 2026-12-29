package com.eggfine.hypergo.hook.rules.misc

import android.content.ContentValues
import android.database.Cursor
import com.eggfine.hypergo.hook.core.DexKitCacheManager
import com.eggfine.hypergo.hook.core.DexMethodDescriptor
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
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
