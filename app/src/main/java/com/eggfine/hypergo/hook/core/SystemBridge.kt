package com.eggfine.hypergo.hook.core

import android.content.Context
import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import android.os.Process
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.concurrent.ConcurrentHashMap

/**
 * Private calls to `system_server`, answered by the window service: every process can reach it, and it
 * knows none of these codes itself. The hooked apps leave their [HookReport] there and the app reads them.
 *
 * Codes have to be between `FIRST_CALL_TRANSACTION` and `LAST_CALL_TRANSACTION`, or `libbinder_ndk`
 * refuses to send them.
 */
object SystemBridge {
    private const val SERVICE = "window"
    private const val TX_REPORTS = 0x00484752 // "HGR"
    private const val TX_THERMAL = 0x00484754 // "HGT"
    private const val TOKEN = "com.eggfine.hypergo.reports.v1"
    private const val THERMAL_TOKEN = "com.eggfine.hypergo.thermal.v1"
    private const val SELF_PACKAGE = "com.eggfine.hypergo"
    private const val SYSTEM_UI_PACKAGE = "com.android.systemui"

    private const val OP_PUBLISH = 1
    private const val OP_LIST = 2
    private const val OP_READ = 3
    private const val OP_MAY_START = 4
    private const val OP_RESUME = 5

    private const val THERMAL_OP_PROBE = 1
    private const val THERMAL_OP_READ = 2

    private val serverTempReader by lazy { HardwareTempReader(keepOpen = false) }

    /** A binder reply has to stay well below 1 MB, so reports are read one by one. */
    internal const val MAX_REPORT_CHARS = 48 * 1024
    private const val MAX_REPORTS = 160

    /** Answers a call, or returns `false` to leave it to the window service. */
    fun interface Handler {
        fun handle(windowService: Any, data: Parcel, reply: Parcel): Boolean
    }

    private val handlers = ConcurrentHashMap<Int, Handler>()

    /** By package and process; only used in `system_server`. */
    private val reports = LinkedHashMap<String, String>()

    fun register(code: Int, handler: Handler) {
        handlers[code] = handler
    }

    // ---- What the hooked apps and the app call ----

    fun publish(packageName: String, processName: String, report: String) {
        val text = report.take(MAX_REPORT_CHARS + 1)
        if (text.length > MAX_REPORT_CHARS) return
        if (isSystemServer) {
            store(packageName, processName, text)
        } else {
            call(OP_PUBLISH, { writeString(packageName); writeString(processName); writeString(text) }) { }
        }
    }

    /** Whether [CrashGuard] lets HyperGO into this process. It does when it cannot be asked. */
    fun mayStart(packageName: String, processName: String): Boolean =
        call(OP_MAY_START, { writeString(packageName); writeString(processName) }) { readInt() != 0 } ?: true

    /** The reports of all hooked processes as JSON, or `null` when the system does not answer. */
    fun readReports(): List<String>? {
        val keys = call(OP_LIST, { }) { createStringArrayList() } ?: return null
        return keys.mapNotNull { key -> call(OP_READ, { writeString(key) }) { readString() } }
    }

    /** What [CrashGuard] keeps HyperGO out of, as JSON. */
    fun readPaused(): String? = call(OP_READ, { writeString("") }) { readString() }

    /** Lets HyperGO back into [packageName] the next time it starts. */
    fun resume(packageName: String): Boolean = call(OP_RESUME, { writeString(packageName) }) { true } ?: false

    /** Bitmask of available [BatteryTempSource] codes probed inside `system_server`, or `null` if unavailable. */
    fun probeTempSources(): Int? =
        callTx(TX_THERMAL, THERMAL_TOKEN, THERMAL_OP_PROBE, { }) { readInt() }

    /** Reads one hardware temperature source (℃) via `system_server`, or `null` if unavailable. */
    fun readTempC(sourceCode: Int): Float? =
        callTx(TX_THERMAL, THERMAL_TOKEN, THERMAL_OP_READ, { writeInt(sourceCode) }) {
            readFloat().takeIf { it.isFinite() }
        }

    private val isSystemServer get() = handlers.isNotEmpty()

    private fun <T> call(op: Int, write: Parcel.() -> Unit, read: Parcel.() -> T): T? =
        callTx(TX_REPORTS, TOKEN, op, write, read)

    internal fun <T> callTx(
        txCode: Int,
        token: String,
        op: Int,
        write: Parcel.() -> Unit,
        read: Parcel.() -> T
    ): T? {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            val binder = windowBinder() ?: return null
            data.writeInterfaceToken(token)
            data.writeInt(op)
            data.write()
            if (!binder.transact(txCode, data, reply, 0) || reply.dataSize() == 0) return null
            reply.readException()
            reply.read()
        } catch (_: Throwable) {
            null
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    /** The same without waiting for an answer, for the middle of a touch. */
    internal fun send(txCode: Int, token: String, op: Int, write: Parcel.() -> Unit) {
        val data = Parcel.obtain()
        try {
            data.writeInterfaceToken(token)
            data.writeInt(op)
            data.write()
            windowBinder()?.transact(txCode, data, null, IBinder.FLAG_ONEWAY)
        } catch (_: Throwable) {
        } finally {
            data.recycle()
        }
    }

    private fun windowBinder(): IBinder? = runCatching {
        Class.forName("android.os.ServiceManager").getDeclaredMethod("getService", String::class.java)
            .apply { isAccessible = true }
            .invoke(null, SERVICE) as? IBinder
    }.getOrNull()

    // ---- In system_server ----

    private fun store(packageName: String, processName: String, report: String) = synchronized(reports) {
        val key = "$packageName|$processName"
        reports.remove(key)
        reports[key] = report
        while (reports.size > MAX_REPORTS) reports.remove(reports.keys.first())
    }

    private fun answer(windowService: Any, data: Parcel, reply: Parcel): Boolean {
        val uid = Binder.getCallingUid()
        val context = ReflectHelper.getFieldValue<Context>(windowService, "mContext") ?: return false
        data.enforceInterface(TOKEN)
        val op = data.readInt()
        val identity = Binder.clearCallingIdentity()
        try {
            val packages = context.packageManager.getPackagesForUid(uid).orEmpty()
            // The shell may read, which helps to find a problem over adb.
            val isApp = SELF_PACKAGE in packages || uid == Process.ROOT_UID
            when (op) {
                OP_PUBLISH, OP_MAY_START -> {
                    val packageName = data.readString().orEmpty()
                    val processName = data.readString().orEmpty()
                    if (packageName !in packages || packageName !in scopes) return false
                    if (op == OP_PUBLISH) {
                        val report = data.readString().orEmpty()
                        if (report.length <= MAX_REPORT_CHARS) store(packageName, processName, report)
                        reply.writeNoException()
                    } else {
                        val mayStart = CrashGuard.mayStart(context, packageName, processName, uid)
                        reply.writeNoException()
                        reply.writeInt(if (mayStart) 1 else 0)
                    }
                }
                OP_LIST, OP_READ -> {
                    if (!isApp && uid != Process.SHELL_UID) return false
                    if (op == OP_LIST) {
                        val keys = synchronized(reports) { ArrayList(reports.keys) }
                        reply.writeNoException()
                        reply.writeStringList(keys)
                    } else {
                        val key = data.readString().orEmpty()
                        val text = if (key.isEmpty()) CrashGuard.paused() else synchronized(reports) { reports[key] }
                        reply.writeNoException()
                        reply.writeString(text)
                    }
                }
                OP_RESUME -> {
                    if (!isApp) return false
                    CrashGuard.resume(data.readString().orEmpty())
                    reply.writeNoException()
                }
                else -> return false
            }
        } finally {
            Binder.restoreCallingIdentity(identity)
        }
        return true
    }

    private fun answerThermal(windowService: Any, data: Parcel, reply: Parcel): Boolean {
        val uid = Binder.getCallingUid()
        val context = ReflectHelper.getFieldValue<Context>(windowService, "mContext") ?: return false
        data.enforceInterface(THERMAL_TOKEN)
        val op = data.readInt()
        val identity = Binder.clearCallingIdentity()
        try {
            val packages = context.packageManager.getPackagesForUid(uid).orEmpty()
            val allowed = SELF_PACKAGE in packages || SYSTEM_UI_PACKAGE in packages ||
                uid == Process.ROOT_UID || uid == Process.SHELL_UID
            if (!allowed) return false
            when (op) {
                THERMAL_OP_PROBE -> {
                    val mask = serverTempReader.probeAvailableMask()
                    reply.writeNoException()
                    reply.writeInt(mask)
                }
                THERMAL_OP_READ -> {
                    val sourceCode = data.readInt()
                    val tempC = serverTempReader.readTempC(sourceCode) ?: Float.NaN
                    reply.writeNoException()
                    reply.writeFloat(tempC)
                }
                else -> return false
            }
        } finally {
            Binder.restoreCallingIdentity(identity)
        }
        return true
    }

    private val scopes by lazy { SystemModuleCatalog.declaredScopes.mapTo(HashSet()) { it.first } }

    /**
     * The one hook on the window service that all private calls share. It is in the way of everything the
     * apps ask of the window service, so anything else has to pass through at once.
     */
    class Strategy : HookStrategy {
        override val id = "system_bridge"
        override val targetPackage = "system"
        override val isSystemServer = true

        override fun install(module: XposedModule, classLoader: ClassLoader, config: HookConfigStore): List<XposedInterface.HookHandle> {
            val service = ReflectHelper.loadClassOrNull(classLoader, "com.android.server.wm.WindowManagerService", module)
                ?: return emptyList()
            val int = Int::class.javaPrimitiveType!!
            val onTransact = ReflectHelper.findMethodExactOrR8(service, "onTransact", int, Parcel::class.java, Parcel::class.java, int)
                ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType } ?: return emptyList()
            register(TX_REPORTS, ::answer)
            register(TX_THERMAL, ::answerThermal)
            return listOfNotNull(
                ReflectHelper.hookSafe(module, "${id}_on_transact", onTransact) { chain ->
                    val handler = handlers[chain.getArg(0) as Int] ?: return@hookSafe chain.proceed()
                    val data = chain.getArg(1) as Parcel
                    val reply = chain.getArg(2) as? Parcel ?: return@hookSafe chain.proceed()
                    val start = data.dataPosition()
                    val isHandled = try {
                        handler.handle(chain.thisObject!!, data, reply)
                    } catch (t: Throwable) {
                        // A caller that sends nonsense must not be able to turn the bridge off for everybody.
                        HookLogger.warn(module, "bridge_call_failed", "code=${chain.getArg(0)} uid=${Binder.getCallingUid()}", t)
                        reply.setDataSize(0)
                        false
                    }
                    if (isHandled) return@hookSafe true
                    data.setDataPosition(start)
                    chain.proceed()
                }
            )
        }
    }
}
