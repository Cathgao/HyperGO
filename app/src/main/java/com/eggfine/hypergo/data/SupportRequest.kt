package com.eggfine.hypergo.data

/**
 * When the home page may ask for a star or a donation: only those who have come back on several days, and
 * [MAX_TIMES] times at most. Days are counted from 1970 on.
 */
data class SupportRequest(
    val daysUsed: Int = 0,
    val lastDay: Long = 0,
    val notBefore: Long = 0,
    val timesAnswered: Int = 0
) {
    fun usedOn(day: Long): SupportRequest = if (day == lastDay) this else copy(daysUsed = daysUsed + 1, lastDay = day)

    fun isDue(day: Long): Boolean = timesAnswered < MAX_TIMES && daysUsed >= DAYS_OF_USE && day >= notBefore

    fun later(day: Long): SupportRequest = copy(timesAnswered = timesAnswered + 1, notBefore = day + DAYS_UNTIL_AGAIN)

    fun never(): SupportRequest = copy(timesAnswered = MAX_TIMES)

    fun encode(): String = "$daysUsed $lastDay $notBefore $timesAnswered"

    companion object {
        const val DAYS_OF_USE = 5
        const val DAYS_UNTIL_AGAIN = 60
        const val MAX_TIMES = 2

        fun decode(text: String?): SupportRequest {
            val parts = text.orEmpty().split(' ').mapNotNull { it.toLongOrNull() }
            return if (parts.size == 4) SupportRequest(parts[0].toInt(), parts[1], parts[2], parts[3].toInt()) else SupportRequest()
        }
    }
}
