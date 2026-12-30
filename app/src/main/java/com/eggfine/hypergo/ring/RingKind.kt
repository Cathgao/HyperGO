package com.eggfine.hypergo.ring

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.provider.MediaStore
import android.provider.Settings
import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.FlymePack
import com.eggfine.hypergo.hook.rules.telecom.RingBridge

/** What Flyme has sounds for, in its order, and how each is kept and played. */
internal enum class RingKind(
    val pack: FlymePack,
    val place: RingBridge.Kind,
    @StringRes val title: Int,
    /** The one that Flyme comes with. */
    val standard: String
) {
    CALL(FlymePack.RINGS, RingBridge.Kind.CALL, R.string.fly_rings, "001_Coming_call"),
    MESSAGE(FlymePack.TONES, RingBridge.Kind.MESSAGE, R.string.fly_tone_message, "002_Celesta"),
    MAIL(FlymePack.TONES, RingBridge.Kind.MAIL, R.string.fly_tone_mail, "02_Reminder"),
    CALENDAR(FlymePack.TONES, RingBridge.Kind.CALENDAR, R.string.fly_tone_calendar, "03_Doorbell"),
    NOTICE(FlymePack.TONES, RingBridge.Kind.NOTICE, R.string.fly_tone_other, "02_Reminder");

    private val isCall get() = this == CALL

    @get:ArrayRes
    val titles get() = if (isCall) R.array.fly_ring_titles else R.array.fly_tone_titles

    /** Where the phone looks for them, and what they count as there. */
    val folder get() = if (isCall) "Ringtones/" else "Notifications/"
    val column get() = if (isCall) MediaStore.Audio.AudioColumns.IS_RINGTONE else MediaStore.Audio.AudioColumns.IS_NOTIFICATION
    val usage get() = if (isCall) AudioAttributes.USAGE_NOTIFICATION_RINGTONE else AudioAttributes.USAGE_NOTIFICATION
    val stream get() = if (isCall) AudioManager.STREAM_RING else AudioManager.STREAM_NOTIFICATION

    @get:StringRes
    val fetchTitle get() = if (isCall) R.string.fly_fetch_rings_title else R.string.fly_fetch_tones_title

    @get:StringRes
    val fetchText get() = if (isCall) R.string.fly_fetch_rings_text else R.string.fly_fetch_tones_text

    /** Above the list, and the same while the system does not know this version of HyperGO yet. */
    @get:StringRes
    val tap get() = if (isCall) R.string.fly_rings_tap else R.string.fly_tones_tap

    @get:StringRes
    val reboot get() = if (isCall) R.string.fly_rings_reboot else R.string.fly_tones_reboot

    @get:StringRes
    val still get() = if (isCall) R.string.fly_rings_still else R.string.fly_tones_still

    @get:StringRes
    val stillHint get() = if (isCall) R.string.fly_rings_still_hint else R.string.fly_tones_still_hint

    /** Whether the phone vibrates along with these, as it is set now. */
    fun vibrates(context: Context): Boolean {
        val mode = context.getSystemService(AudioManager::class.java).ringerMode
        if (mode != AudioManager.RINGER_MODE_NORMAL) return mode == AudioManager.RINGER_MODE_VIBRATE
        fun isOn(name: String) = Settings.System.getInt(context.contentResolver, name, 1) != 0
        return if (isCall) isOn(Settings.System.VIBRATE_WHEN_RINGING) else isOn("vibrate_on") && isOn("notification_vibration_intensity")
    }

    companion object {
        /** All but the calls, as they stand in the settings of Flyme. */
        val TONES = entries - CALL
    }
}
