package com.eggfine.hypergo.hook.rules.theme

import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.Parcel
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.UserHandle
import android.system.Os
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.SystemBridge
import io.github.libxposed.api.XposedModule
import java.io.File
import kotlin.concurrent.thread

/**
 * Hands an icon package to the system, which is the only one that may write into the folder of the themes. Then it
 * tells everybody that the icons changed, the same way as Theme Store does.
 */
internal object IconBridge {
    private const val TX = 0x00484749 // "HGI"
    private const val TOKEN = "com.eggfine.hypergo.icons.v1"
    private const val SELF_PACKAGE = "com.eggfine.hypergo"
    private const val OP_CURRENT = 1
    private const val OP_PUT = 2
    private const val OP_CLEAR = 3
    private const val OP_LEVEL = 4

    /** Goes up with every change to what the system does here, which it only learns when the phone restarts. */
    private const val LEVEL = 2

    private const val FOLDER = "/data/system/theme"
    private const val ICONS_CHANGED = 0x8L
    /** The page that asked gets its answer before all pages start anew. */
    private const val REFRESH_AFTER_MS = 250L

    // ---- In the app ----

    /** The mark of the icons in use, empty where the icons are not from here, `null` without an answer. */
    fun current(): String? = SystemBridge.callTx(TX, TOKEN, OP_CURRENT, { }) { readString() }

    /** Whether the system already runs this version of its part. */
    fun isReady(): Boolean = SystemBridge.callTx(TX, TOKEN, OP_LEVEL, { }) { readInt() } == LEVEL

    fun put(pack: File): Boolean = ParcelFileDescriptor.open(pack, ParcelFileDescriptor.MODE_READ_ONLY).use { file ->
        SystemBridge.callTx(TX, TOKEN, OP_PUT, { file.writeToParcel(this, 0) }) { readInt() != 0 } ?: false
    }

    fun clear(): Boolean = SystemBridge.callTx(TX, TOKEN, OP_CLEAR, { }) { readInt() != 0 } ?: false

    // ---- In system_server ----

    private lateinit var module: XposedModule

    fun register(module: XposedModule) {
        this.module = module
        SystemBridge.register(TX, ::answer)
    }

    private val shelf by lazy { IconShelf(File(FOLDER)) { Os.chmod(it.path, 0b111_111_111) } }

    private fun answer(windowService: Any, data: Parcel, reply: Parcel): Boolean {
        val uid = Binder.getCallingUid()
        val context = ReflectHelper.getFieldValue<Context>(windowService, "mContext") ?: return false
        data.enforceInterface(TOKEN)
        val op = data.readInt()
        val pack = if (op == OP_PUT) ParcelFileDescriptor.CREATOR.createFromParcel(data) else null
        val identity = Binder.clearCallingIdentity()
        try {
            val isApp = SELF_PACKAGE in context.packageManager.getPackagesForUid(uid).orEmpty()
            if (!isApp && (op != OP_CURRENT || uid != Process.SHELL_UID)) return false
            when (op) {
                OP_CURRENT -> {
                    val current = synchronized(this) { shelf.current() }
                    reply.writeNoException()
                    reply.writeString(current)
                }
                OP_LEVEL -> {
                    reply.writeNoException()
                    reply.writeInt(LEVEL)
                }
                OP_PUT, OP_CLEAR -> {
                    val isDone = synchronized(this) {
                        if (pack == null) shelf.clear() else ParcelFileDescriptor.AutoCloseInputStream(pack).use(shelf::put)
                    }
                    if (isDone) thread(name = "HyperGO-Icons") { refresh(context) }
                    HookLogger.info(module, "flyme_icons", "op=$op done=$isDone now=${shelf.current()}")
                    reply.writeNoException()
                    reply.writeInt(if (isDone) 1 else 0)
                }
                else -> return false
            }
        } finally {
            Binder.restoreCallingIdentity(identity)
            pack?.close()
        }
        return true
    }

    private fun refresh(context: Context) {
        Thread.sleep(REFRESH_AFTER_MS)
        runCatching {
            Class.forName("miui.content.res.IconCustomizer").getMethod("clearCustomizedIcons", String::class.java).invoke(null, null)
        }.onFailure { HookLogger.warn(module, "flyme_icons_cache", "kept", it) }
        runCatching {
            Class.forName("android.content.res.MiuiConfiguration")
                .getMethod("sendThemeConfigurationChangeMsg", Long::class.javaPrimitiveType).invoke(null, ICONS_CHANGED)
            context.sendBroadcastAsUser(Intent("miui.intent.action.ACTION_THEME_CHANGED"), UserHandle.getUserHandleForUid(Process.SYSTEM_UID))
        }.onFailure { HookLogger.warn(module, "flyme_icons_refresh", "failed", it) }
    }
}
