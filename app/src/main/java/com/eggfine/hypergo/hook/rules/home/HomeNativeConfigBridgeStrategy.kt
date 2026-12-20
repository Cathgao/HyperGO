package com.eggfine.hypergo.hook.rules.home

import android.content.Context
import android.os.Binder
import android.os.Parcel
import android.os.Process
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Lightweight `system_server` Binder configuration bridge for HyperOS 4 zero-DEX Rust+Flutter
 * `com.miui.home` native prototype (`libhypergo_native.so`).
 *
 * Why this exists:
 * - On Xiaomi 17 Pro (`OS4.0.6.0.XBLCNXM`, Android 17), `com.miui.home` (`isRustPackage=true`,
 *   0 `.dex` files) is spawned by `zygote_next` -> native `usap64` without ART/JVM, so it cannot
 *   call `XposedModule.getRemotePreferences()`.
 * - This strategy hooks `com.android.server.wm.WindowManagerService.onTransact(int, Parcel, Parcel, int)`
 *   for a single private transaction code (`0x00484731`, `"HG1"`, strictly within
 *   `IBinder.FIRST_CALL_TRANSACTION..LAST_CALL_TRANSACTION`).
 * - All other WMS Binder transactions short-circuit on a single integer inequality check directly to
 *   `chain.proceed()` with near-zero overhead.
 */
class HomeNativeConfigBridgeStrategy : HookStrategy {
    override val id: String = "home_native_config_bridge"
    override val targetPackage: String = "system"
    override val isSystemServer: Boolean = true

    private val nativeFuseTripped = AtomicBoolean(false)
    private val queryCount = AtomicLong(0L)
    private val reportCount = AtomicLong(0L)

    @Volatile
    private var lastNativeStatus: String = "unreported"

    @Volatile
    private var lastNativeReportEpochMs: Long = 0L

    @Volatile
    private var cachedHomeUid: Int = -1

    @Volatile
    private var cachedSelfUid: Int = -1

    /**
     * Always install once at `system_server` startup so flipping `enableZeroDexNativeHomePatch`
     * or `hideRecentsClearButton` takes effect on launcher restart without rebooting `system_server`.
     * Non-matching transactions exit immediately on `code != TX_CODE_NATIVE_CFG`.
     */
    override fun isEnabled(config: HookConfigStore): Boolean = true

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        val wmsClass = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.server.wm.WindowManagerService",
            module
        ) ?: return handles

        val onTransact = ReflectHelper.findMethodExactOrR8(
            wmsClass,
            "onTransact",
            Int::class.javaPrimitiveType!!,
            Parcel::class.java,
            Parcel::class.java,
            Int::class.javaPrimitiveType!!
        ) ?: return handles

        if (onTransact.returnType != Boolean::class.javaPrimitiveType) {
            return handles
        }

        ReflectHelper.hookSafe(module, "${id}_wms_on_transact", onTransact) { chain ->
            val code = chain.args.getOrNull(0) as? Int ?: return@hookSafe chain.proceed()
            if (code != TX_CODE_NATIVE_CFG) {
                return@hookSafe chain.proceed()
            }

            val data = chain.args.getOrNull(1) as? Parcel ?: return@hookSafe chain.proceed()
            val reply = chain.args.getOrNull(2) as? Parcel ?: return@hookSafe chain.proceed()

            val callingUid = Binder.getCallingUid()
            val isTrustedCaller = isAuthorizedCaller(chain.thisObject, callingUid)
            val isShellCaller = callingUid == Process.SHELL_UID
            if (!isTrustedCaller && !isShellCaller) {
                HookLogger.codedWarn(
                    module = module,
                    code = "LSM-NATIVE-CFG-403",
                    event = "native_cfg_denied",
                    target = "uid=$callingUid",
                    reason = "unauthorized_caller",
                    recover = "proceed"
                )
                return@hookSafe chain.proceed()
            }

            if (!verifyInterfaceToken(data)) {
                HookLogger.codedWarn(
                    module = module,
                    code = "LSM-NATIVE-CFG-400",
                    event = "native_cfg_bad_token",
                    target = "uid=$callingUid",
                    reason = "interface_token_mismatch",
                    recover = "proceed"
                )
                return@hookSafe chain.proceed()
            }

            val reqVersion = if (data.dataAvail() >= 4) data.readInt() else PROTOCOL_VERSION
            val fuseOp = if (data.dataAvail() >= 4) data.readInt() else FUSE_OP_QUERY

            // Shell UID (adb diagnostics) is strictly restricted to read-only status inspection.
            if (!isTrustedCaller && fuseOp != FUSE_OP_READ_STATUS) {
                HookLogger.codedWarn(
                    module = module,
                    code = "LSM-NATIVE-CFG-403",
                    event = "native_cfg_denied",
                    target = "uid=$callingUid op=$fuseOp",
                    reason = "shell_read_status_only",
                    recover = "proceed"
                )
                return@hookSafe chain.proceed()
            }

            val gestureNav = config.system.gestureNav
            val engineering = config.system.engineering

            if (fuseOp == FUSE_OP_READ_STATUS) {
                val ageMs = if (lastNativeReportEpochMs > 0L) {
                    (System.currentTimeMillis() - lastNativeReportEpochMs).coerceAtLeast(0L)
                } else {
                    -1L
                }
                val diag = "bridge hits=${queryCount.get()} reports=${reportCount.get()} ageMs=$ageMs " +
                    "cfg=${if (config.moduleEnabled) 1 else 0}/" +
                    "${if (gestureNav.hideRecentsClearButton) 1 else 0}/" +
                    "${if (gestureNav.enableZeroDexNativeHomePatch) 1 else 0} " +
                    "fuse=${if (engineering.safeModeFuseEnabled) 1 else 0}/${if (nativeFuseTripped.get()) 1 else 0} " +
                    "native=[$lastNativeStatus]"
                reply.writeNoException()
                reply.writeInt(PROTOCOL_VERSION)
                reply.writeString(diag)
                return@hookSafe true
            }

            when (fuseOp) {
                FUSE_OP_MARK_TRIPPED -> {
                    nativeFuseTripped.set(true)
                    HookLogger.warn(
                        module,
                        "native_home_fuse_tripped",
                        "uid=$callingUid reqVersion=$reqVersion"
                    )
                }

                FUSE_OP_RESET -> {
                    nativeFuseTripped.set(false)
                    HookLogger.info(
                        module,
                        "native_home_fuse_reset",
                        "uid=$callingUid reqVersion=$reqVersion"
                    )
                }

                FUSE_OP_REPORT_STATUS -> {
                    val raw = runCatching { data.readString() }.getOrNull().orEmpty().trim()
                    if (raw.isNotEmpty()) {
                        val sanitized = raw.take(MAX_STATUS_LEN).replace('\n', ' ').replace('\r', ' ')
                        lastNativeStatus = sanitized
                        lastNativeReportEpochMs = System.currentTimeMillis()
                        val reports = reportCount.incrementAndGet()
                        HookLogger.info(
                            module,
                            "native_home_status_reported",
                            "uid=$callingUid reports=$reports $sanitized"
                        )
                    }
                    reply.writeNoException()
                    reply.writeInt(PROTOCOL_VERSION)
                    return@hookSafe true
                }
            }

            reply.writeNoException()
            reply.writeInt(PROTOCOL_VERSION)
            reply.writeInt(if (config.moduleEnabled) 1 else 0)
            reply.writeInt(if (gestureNav.hideRecentsClearButton) 1 else 0)
            reply.writeInt(if (gestureNav.enableZeroDexNativeHomePatch) 1 else 0)
            reply.writeInt(if (engineering.safeModeFuseEnabled) 1 else 0)
            reply.writeInt(if (nativeFuseTripped.get()) 1 else 0)
            reply.writeInt(engineering.dexKitCacheEpoch)

            val hits = queryCount.incrementAndGet()
            if (config.debugLogEnabled || hits <= 3L) {
                HookLogger.info(
                    module,
                    "native_home_cfg_served",
                    "uid=$callingUid hits=$hits enabled=${config.moduleEnabled} " +
                        "hideClear=${gestureNav.hideRecentsClearButton} " +
                        "nativePatch=${gestureNav.enableZeroDexNativeHomePatch} " +
                        "fuseEnabled=${engineering.safeModeFuseEnabled} " +
                        "fuseTripped=${nativeFuseTripped.get()}"
                )
            }
            true
        }?.let {
            handles.add(it)
            HookLogger.info(
                module,
                "native_home_cfg_bridge_armed",
                "target=WindowManagerService.onTransact tx=0x00484731"
            )
        }

        return handles
    }

    /**
     * Accepts both:
     * 1. Primary path: NDK `libbinder_ndk` `AIBinder_prepareTransaction` on `android.view.IWindowManager`
     *    followed by `AParcel_writeString("com.eggfine.hypergo.native.cfg")` (checked FIRST to avoid
     *    emitting a `libbinder.Parcel: enforceInterface() expected ...` warning on every poll).
     * 2. Fallback path: Direct Java `Parcel.writeInterfaceToken("com.eggfine.hypergo.native.cfg")`.
     */
    private fun verifyInterfaceToken(data: Parcel): Boolean {
        val startPos = data.dataPosition()

        // Path B (Primary): NDK binder associated with android.view.IWindowManager + explicit token string
        val wmsHeaderOk = runCatching {
            data.enforceInterface(WMS_DESCRIPTOR)
            true
        }.getOrDefault(false)
        if (wmsHeaderOk) {
            val token = runCatching { data.readString() }.getOrNull()
            if (token == INTERFACE_TOKEN) {
                return true
            }
        }

        // Path A (Fallback): Direct custom interface token
        data.setDataPosition(startPos)
        val directMatched = runCatching {
            data.enforceInterface(INTERFACE_TOKEN)
            true
        }.getOrDefault(false)
        if (directMatched) return true

        // Restore cursor before falling back to chain.proceed()
        data.setDataPosition(startPos)
        return false
    }

    private fun isAuthorizedCaller(wmsInstance: Any?, callingUid: Int): Boolean {
        val appId = callingUid % USER_UID_RANGE
        if (callingUid == Process.ROOT_UID || callingUid == Process.SYSTEM_UID) {
            return true
        }
        val cachedHome = cachedHomeUid
        if (cachedHome > 0 && appId == cachedHome) {
            return true
        }
        val cachedSelf = cachedSelfUid
        if (cachedSelf > 0 && appId == cachedSelf) {
            return true
        }

        val context = ReflectHelper.getFieldValue<Context>(wmsInstance, "mContext") ?: return false
        val token = Binder.clearCallingIdentity()
        val packages = try {
            runCatching { context.packageManager?.getPackagesForUid(callingUid) }.getOrNull()
        } finally {
            Binder.restoreCallingIdentity(token)
        } ?: return false

        for (pkg in packages) {
            if (pkg == HOME_PACKAGE) {
                cachedHomeUid = appId
                return true
            }
            if (pkg == SELF_PACKAGE) {
                cachedSelfUid = appId
                return true
            }
        }
        return false
    }

    companion object {
        // Must remain within [IBinder.FIRST_CALL_TRANSACTION (1), IBinder.LAST_CALL_TRANSACTION (0x00FFFFFF)]
        // because Android 17 libbinder_ndk AIBinder_transact rejects codes > 0x00FFFFFF with STATUS_BAD_VALUE.
        const val TX_CODE_NATIVE_CFG: Int = 0x00484731 // "HG1" (4736817)
        const val INTERFACE_TOKEN: String = "com.eggfine.hypergo.native.cfg"
        private const val WMS_DESCRIPTOR: String = "android.view.IWindowManager"
        private const val PROTOCOL_VERSION: Int = 1

        private const val FUSE_OP_QUERY: Int = 0
        private const val FUSE_OP_MARK_TRIPPED: Int = 1
        private const val FUSE_OP_RESET: Int = 2
        private const val FUSE_OP_REPORT_STATUS: Int = 3
        private const val FUSE_OP_READ_STATUS: Int = 4
        private const val MAX_STATUS_LEN: Int = 768

        private const val HOME_PACKAGE: String = "com.miui.home"
        private const val SELF_PACKAGE: String = "com.eggfine.hypergo"
        private const val USER_UID_RANGE: Int = 100_000
    }
}
