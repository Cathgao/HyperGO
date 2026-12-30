package com.eggfine.hypergo.hook.rules.framework

import android.app.Notification
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.provider.Settings
import android.service.notification.StatusBarNotification
import androidx.core.net.toUri
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.PrefKeys
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.rules.telecom.RingBridge
import com.eggfine.hypergo.ring.RingHaptics
import com.eggfine.hypergo.ring.RingMotor
import com.eggfine.hypergo.ring.RingScore
import com.eggfine.hypergo.ring.ToneClock
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * Lets the phone vibrate the way Flyme does when a notification comes with a sound of Flyme.
 *
 * `NotificationAttentionHelper` decides whether there is a sound and whether to vibrate, first the one and then the other.
 * Where a sound comes along it vibrates from a thread of its own, after the time that music takes to get quiet. That
 * last step is what this takes over, so all that keeps a phone still goes on to do so. As in Flyme this only goes along with
 * a sound that is heard once: a phone that only vibrates, and what rings until it is answered, keep the vibration they have.
 */
class FlymeToneStrategy : HookStrategy {
    override val id = "flyme_tone"
    override val targetPackage = "system"
    override val isSystemServer = true

    /** What became of the last sound: what it was, whether it was handed to System UI, and when. */
    private class Sound(val record: String?, val uri: Uri?, val isHeard: Boolean, val at: Long)

    @Volatile
    private var sound: Sound? = null

    @Volatile
    private var scores: Map<String, RingScore> = emptyMap()

    @Volatile
    private var haptics: RingHaptics? = null

    override fun isEnabled(config: HookConfigStore) = config.moduleEnabled

    override fun install(module: XposedModule, classLoader: ClassLoader, config: HookConfigStore): List<XposedInterface.HookHandle> {
        val helper = ReflectHelper.loadClassOrNull(classLoader, "com.android.server.notification.NotificationAttentionHelper", module) ?: return emptyList()
        val record = ReflectHelper.loadClassOrNull(classLoader, "com.android.server.notification.NotificationRecord", module) ?: return emptyList()
        val boolean = Boolean::class.javaPrimitiveType!!
        val play = ReflectHelper.findMethodExactOrR8(helper, "playSound", record, Uri::class.java) ?: return emptyList()
        val next = ReflectHelper.findMethodExactOrR8(helper, "playVibration", record, VibrationEffect::class.java, boolean) ?: return emptyList()
        val vibrate = ReflectHelper.findMethodExactOrR8(helper, "vibrate", record, VibrationEffect::class.java, boolean) ?: return emptyList()
        val clear = ReflectHelper.findMethodExactOrR8(helper, "clearVibrateLocked") ?: return emptyList()
        for (caller in helper.declaredMethods) if (caller.name.contains("ibrat") || caller.name.startsWith("buzz")) runCatching { module.deoptimize(caller) }
        return listOfNotNull(
            // The ones that stop come first: without them the last one must not be there.
            ReflectHelper.hookBefore(module, "${id}_clear", clear) { haptics?.stop() } ?: return emptyList(),
            ReflectHelper.hookBefore(module, "${id}_next", next) { haptics?.stop() } ?: return emptyList(),
            ReflectHelper.hookSafe(module, "${id}_sound", play) { chain ->
                val at = SystemClock.elapsedRealtime()
                val record = chain.getArg(0)
                val wanted = chain.getArg(1) as? Uri
                val uri = if (config.moduleEnabled) runCatching { mailSound(chain.thisObject!!, record!!, wanted) }.getOrNull() ?: wanted else wanted
                (if (uri === wanted) chain.proceed() else chain.proceed(arrayOf(record, uri))).also { sound = Sound(keyOf(record), uri, it == true, at) }
            },
            ReflectHelper.hookSafe(module, "${id}_vibrate", vibrate) { chain ->
                // Without a delay this runs under the lock of all notifications, where nobody may look for files.
                val isOurs = chain.getArg(2) == true && config.moduleEnabled && runCatching { accompany(module, chain.thisObject!!, chain.getArg(0)!!, config) }
                    .onFailure { HookLogger.warn(module, "flyme_tone", "left to the system", it) }.getOrDefault(false)
                if (isOurs) null else chain.proceed()
            }
        )
    }

    /** Flyme has a sound for mail, and HyperOS has not. An app that brings one of its own keeps it. */
    private fun mailSound(helper: Any, record: Any, wanted: Uri?): Uri? {
        if (wanted != Settings.System.DEFAULT_NOTIFICATION_URI) return null
        val sbn = ReflectHelper.invokeMethod(record, "getSbn") as? StatusBarNotification ?: return null
        if (sbn.packageName != MAIL_APP && sbn.notification.category != Notification.CATEGORY_EMAIL) return null
        val context = ReflectHelper.getFieldValue<Context>(helper, "mContext") ?: return null
        return Settings.System.getString(context.contentResolver, RingBridge.Kind.MAIL.keys.single())?.takeIf { it.isNotEmpty() }?.toUri()
    }

    private fun keyOf(record: Any?) = ReflectHelper.invokeMethod(record, "getKey") as? String

    /** Returns whether the motor is taken care of. */
    private fun accompany(module: XposedModule, helper: Any, record: Any, config: HookConfigStore): Boolean {
        val sound = sound?.takeIf { it.isHeard && it.record == keyOf(record) } ?: return false
        val flags = (ReflectHelper.invokeMethod(record, "getNotification") as? Notification)?.flags ?: return false
        if (flags and Notification.FLAG_INSISTENT != 0) return false
        val context = ReflectHelper.getFieldValue<Context>(helper, "mContext") ?: return false
        // The files of others cannot be told apart from here.
        if (ReflectHelper.invokeMethod(record, "getUserId") as? Int !in OWN_USERS) return false
        val uri = sound.uri ?: return false
        val name = RingBridge.fileOf(context, uri)?.let(RingBridge.Kind.NOTICE::nameOf) ?: return false
        if (name !in scores) scores = config.readRemoteFileBytes(PrefKeys.REMOTE_FILE_TONES)?.let { RingScore.parse(String(it)) }.orEmpty()
        val score = scores[name]?.takeIf { it.events.isNotEmpty() } ?: return false
        val haptics = haptics ?: RingMotor.of(context, VibrationAttributes.USAGE_NOTIFICATION)?.let(::RingHaptics)?.also { haptics = it } ?: return false

        // System UI says when the sound begins. Without that the motor could only be wrong, so the system does it.
        val heard = ToneClock.await(uri.toString(), sound.at, PATIENCE_MS)
        HookLogger.info(module, "flyme_tone", "name=$name after_ms=${if (heard != null) heard.zero - sound.at else -1}")
        if (heard == null) return false
        // Many notifications in a row get quieter, and weaker with it.
        val scale = ReflectHelper.invokeMethod(helper, "getVibrationIntensity", record) as? Float ?: 1f
        haptics.start(score.scaled(scale), silence = 0) {
            (SystemClock.elapsedRealtime() - heard.zero).toInt().takeIf { it < score.length }
        }
        return true
    }

    private companion object {
        /** The one of the system, as in Flyme. Others say themselves that they bring mail. */
        const val MAIL_APP = "com.android.email"

        /** The user of the phone and the second apps, which share the files. */
        val OWN_USERS = setOf(0, 999)

        /** How long System UI may take to load a sound. */
        const val PATIENCE_MS = 500L
    }
}
