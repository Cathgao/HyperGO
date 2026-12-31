package com.eggfine.hypergo.hook.rules.systemui.statusbar

/** When the alarm icon shows if it is only wanted shortly before the alarm rings. */
internal object AlarmIconRule {
    /** [nextLookAt] is when time alone changes the answer, or null if it never does. */
    data class Answer(val isShown: Boolean, val nextLookAt: Long? = null)

    /** [isSet] is what the system shows by itself. Without a known time in [ringsAt] it stays that way. */
    fun at(now: Long, isSet: Boolean, ringsAt: Long?, hoursBefore: Int): Answer {
        if (!isSet || hoursBefore <= 0 || ringsAt == null) return Answer(isSet)
        val showsFrom = ringsAt - hoursBefore * 3_600_000L
        return if (now >= showsFrom) Answer(true) else Answer(false, showsFrom)
    }
}
