package com.eggfine.hypergo.hook.rules.telecom

import android.content.Context
import android.net.Uri
import android.os.Binder
import android.os.Parcel
import android.os.ParcelFileDescriptor
import android.os.Process
import android.provider.MediaStore
import android.provider.Settings
import android.system.Os
import android.system.OsConstants
import androidx.core.net.toUri
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.SystemBridge
import com.eggfine.hypergo.ring.RingScore
import com.eggfine.hypergo.ring.ToneClock
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.io.InputStream

/**
 * Makes a sound the ringtone or that of notifications. HyperOS keeps several of each, such as one for each SIM card, and
 * an app may not write them, so the system does it.
 */
internal object RingBridge {
    private const val TX = 0x00484753 // "HGS"
    private const val TOKEN = "com.eggfine.hypergo.rings.v1"
    private const val SELF_PACKAGE = "com.eggfine.hypergo"
    private const val SYSTEM_UI = "com.android.systemui"
    private const val OP_CURRENT = 1
    private const val OP_SET = 2
    private const val OP_HEARD = 3

    /** Goes up with every change to what the system does here, which it only learns when the phone restarts. */
    private const val LEVEL = 3

    /** Whether the SIM cards share a ringtone, as in the settings of the phone. */
    private const val SHARED = "ringtone_sound_use_uniform"

    /** Where HyperOS keeps the sounds, and what those of Flyme are called. */
    enum class Kind(val keys: List<String>, val names: List<String>) {
        CALL(listOf(Settings.System.RINGTONE, "ringtone_sound_slot_1", "ringtone_sound_slot_2"), RingScore.NAMES),

        /** As Flyme parts them: messages, mail, the calendar and all others. */
        MESSAGE(listOf("sms_received_sound", "sms_received_sound_slot_1", "sms_received_sound_slot_2"), RingScore.TONES),

        /** HyperOS has no such thing, so `FlymeToneStrategy` sees to it. Without one mail sounds like all others. */
        MAIL(listOf("hypergo_mail_sound"), RingScore.TONES),
        CALENDAR(listOf("calendar_alert"), RingScore.TONES),
        NOTICE(listOf(Settings.System.NOTIFICATION_SOUND), RingScore.TONES);

        /** The name in Flyme of [file], or null when it is none of these. */
        fun nameOf(file: String): String? = RingScore.nameOf(file, names)
    }

    private val KEYS = Kind.entries.flatMap { it.keys }

    /** Those that the system keeps a copy of, for the time before the phone was unlocked. */
    private val COPIED = Kind.CALL.keys + Kind.NOTICE.keys

    /** Whose ringtone it is, as a set of bits for the keys of [Kind.CALL]. */
    enum class Card(val keys: Int) { BOTH(0b111), FIRST(0b010), SECOND(0b100) }

    /** In the order of [Kind.keys]: where the sound is, and the name of its file. */
    class Current(val isShared: Boolean, val uris: List<String?>, val files: List<String?>)

    // ---- In the app ----

    /** `null` while the system has not loaded this version of HyperGO. */
    fun current(kind: Kind): Current? = SystemBridge.callTx(TX, TOKEN, OP_CURRENT, { writeInt(kind.ordinal) }) {
        if (readInt() != LEVEL) null else Current(readInt() != 0, kind.keys.map { readString() }, kind.keys.map { readString() })
    }

    /** [copy] is the sound itself. It rings before the phone was unlocked for the first time. */
    fun set(kind: Kind, keys: Int, uri: String?, copy: ParcelFileDescriptor? = null): Boolean = SystemBridge.callTx(TX, TOKEN, OP_SET, {
        writeInt(kind.ordinal)
        writeInt(keys)
        writeString(uri)
        writeInt(if (copy != null) 1 else 0)
        copy?.writeToParcel(this, 0)
    }) { readInt() != 0 } ?: false

    // ---- In System UI ----

    /** The sound of a notification, [uri], is heard from [zero] on, by the clock that all processes share. */
    fun heard(uri: String, zero: Long) {
        SystemBridge.callTx(TX, TOKEN, OP_HEARD, {
            writeString(uri)
            writeLong(zero)
        }) { }
    }

    // ---- In system_server ----

    private lateinit var module: XposedModule

    private fun answer(windowService: Any, data: Parcel, reply: Parcel): Boolean {
        val uid = Binder.getCallingUid()
        val context = ReflectHelper.getFieldValue<Context>(windowService, "mContext") ?: return false
        data.enforceInterface(TOKEN)
        val op = data.readInt()
        if (op == OP_HEARD) return heard(context, uid, data, reply)
        val kind = Kind.entries.getOrNull(data.readInt()) ?: return false
        val bits = if (op == OP_SET) data.readInt() else 0
        val uri = if (op == OP_SET) data.readString() else null
        val copy = if (op == OP_SET && data.readInt() != 0) ParcelFileDescriptor.CREATOR.createFromParcel(data) else null
        val identity = Binder.clearCallingIdentity()
        try {
            // Everybody has ringtones of their own, and this only knows those of the first user.
            if (uid / PER_USER != 0) return false
            val isApp = SELF_PACKAGE in context.packageManager.getPackagesForUid(uid).orEmpty()
            if (!isApp && (op != OP_CURRENT || uid != Process.SHELL_UID)) return false
            val resolver = context.contentResolver
            when (op) {
                OP_CURRENT -> {
                    val uris = kind.keys.map { Settings.System.getString(resolver, it) }
                    val files = HashMap<String?, String?>()
                    reply.writeNoException()
                    reply.writeInt(LEVEL)
                    reply.writeInt(Settings.System.getInt(resolver, SHARED, 1))
                    uris.forEach(reply::writeString)
                    uris.forEach { reply.writeString(files.getOrPut(it) { it?.let { uri -> fileOf(context, uri.toUri()) } }) }
                }
                OP_SET -> {
                    val keys = kind.keys.filterIndexed { i, _ -> bits shr i and 1 == 1 }
                    // The settings refuse what is no sound.
                    val isDone = runCatching { keys.all { Settings.System.putString(resolver, it, uri) } }.getOrDefault(false)
                    if (isDone) for (key in keys.filter(COPIED::contains)) runCatching {
                        sound(context, uri, copy)?.use { from ->
                            resolver.openOutputStream("content://settings/system/${key}_cache".toUri(), "wt")?.use { from.copyTo(it, 1 shl 16) }
                        }
                    }.onFailure { HookLogger.warn(module, "flyme_ring_cache", key, it) }
                    HookLogger.info(module, "flyme_ring_set", "keys=$keys done=$isDone uri=$uri")
                    reply.writeNoException()
                    reply.writeInt(if (isDone) 1 else 0)
                }
                else -> return false
            }
        } finally {
            Binder.restoreCallingIdentity(identity)
            copy?.close()
        }
        return true
    }

    private fun heard(context: Context, uid: Int, data: Parcel, reply: Parcel): Boolean {
        val identity = Binder.clearCallingIdentity()
        try {
            if (SYSTEM_UI !in context.packageManager.getPackagesForUid(uid).orEmpty()) return false
        } finally {
            Binder.restoreCallingIdentity(identity)
        }
        ToneClock.heard(data.readString() ?: return false, data.readLong())
        reply.writeNoException()
        return true
    }

    /** Of others only what lies on the system partition, as the system must not hold files on the storage of the user. */
    private fun sound(context: Context, uri: String?, copy: ParcelFileDescriptor?): InputStream? {
        if (copy != null) {
            Os.lseek(copy.fileDescriptor, 0, OsConstants.SEEK_SET)
            return ParcelFileDescriptor.AutoCloseInputStream(copy.dup())
        }
        return uri?.takeIf { it.startsWith("content://media/internal/") }?.let { context.contentResolver.openInputStream(it.toUri()) }
    }

    /** The name of the file behind a ringtone. */
    fun fileOf(context: Context, uri: Uri): String? = when {
        uri.scheme == "file" -> uri.lastPathSegment
        // The one that is set, as almost every call names it.
        uri.scheme == "content" && uri.authority?.substringAfter('@') == Settings.AUTHORITY ->
            uri.lastPathSegment?.takeIf(KEYS::contains)?.let { Settings.System.getString(context.contentResolver, it) }?.toUri()
                ?.takeIf { it.authority?.substringAfter('@') != Settings.AUTHORITY }?.let { fileOf(context, it) }
        uri.scheme == "content" -> runCatching {
            // What HyperOS adds helps to find it again, and is no part of the place.
            context.contentResolver.query(uri.buildUpon().clearQuery().build(), arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()
        else -> null
    }

    /** The files of what rings where nothing else was chosen for a contact, by card where they differ. */
    fun set(context: Context): List<String?> = context.contentResolver.let { resolver ->
        Kind.CALL.keys.let { if (Settings.System.getInt(resolver, SHARED, 1) == 1) it.take(1) else it.drop(1) }
            .map { key -> Settings.System.getString(resolver, key)?.let { fileOf(context, it.toUri()) } }
    }

    private const val PER_USER = 100_000

    /** Lets this answer. It hooks nothing, and stays on without the module so that the old ringtone can always come back. */
    class Strategy : HookStrategy {
        override val id = "flyme_ring_bridge"
        override val targetPackage = "system"
        override val isSystemServer = true
        override val isInternal = true

        override fun isEnabled(config: HookConfigStore) = true

        override fun install(module: XposedModule, classLoader: ClassLoader, config: HookConfigStore): List<XposedInterface.HookHandle> {
            RingBridge.module = module
            SystemBridge.register(TX, ::answer)
            return emptyList()
        }
    }
}
