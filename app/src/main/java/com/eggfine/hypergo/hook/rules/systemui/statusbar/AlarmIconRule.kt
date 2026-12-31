package com.eggfine.hypergo.hook.rules.systemui.statusbar

/** When the alarm icon shows if it is only wanted shortly before the alarm rings. */
internal object AlarmIconRule {
    /** [nextLookAt] is when time alone changes the answer, or null if it never does. */
    data class Answer(val isShown: Boolean, val nextLookAt: Long? = null)

    /**
     * [isSet] is what the system shows by itself. If [isTimeKnown], no time in [ringsAt] means that the last alarm is gone
     * and the system is about to take the icon away; otherwise the icon stays as the system has it.
     */
    fun at(now: Long, isSet: Boolean, ringsAt: Long?, hoursBefore: Int, isTimeKnown: Boolean = true): Answer {
        if (!isSet || hoursBefore <= 0) return Answer(isSet)
        if (ringsAt == null) return Answer(!isTimeKnown)
        val showsFrom = ringsAt - hoursBefore * 3_600_000L
        return if (now >= showsFrom) Answer(true) else Answer(false, showsFrom)
    }
}
