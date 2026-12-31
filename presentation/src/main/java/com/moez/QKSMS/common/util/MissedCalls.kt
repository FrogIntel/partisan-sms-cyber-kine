package com.moez.QKSMS.common.util

/**
 * Missed-call alert texts, such as the ones networks and voicemail services send
 * ("You missed a call from ...", "Missed call from ..."). They can be purged in the spam manager.
 *
 * Everyday messages that mention a missed call ("sorry I missed your call") are not alerts.
 */
object MissedCalls {

    private val alerts = listOf(
            Regex("""\byou(?:'ve| have)? missed (?:a|\d+|some)? ?calls?\b"""),
            Regex("""^\W*missed calls?\b"""),
            Regex("""\bmissed calls? from\b"""),
            Regex("""\bmissed calls? alerts?\b"""),
            Regex("""\b(?:had|have) a missed call\b"""))

    private val senderIds = Regex("""missed.?calls?|call.?alert""")

    /** Personal phrasing that means someone is talking about a call, not an alert. */
    private val personal = Regex("""\b(?:i|sorry|just|why|did you|you) missed (?:your|my) calls?\b|\bsorry i missed\b""")

    fun isMissedCall(sender: String, text: String): Boolean {
        val body = text.lowercase().trim()
        if (personal.containsMatchIn(body)) return false
        if (alerts.any { it.containsMatchIn(body) }) return true
        val id = sender.lowercase().replace(" ", "")
        return senderIds.containsMatchIn(id) && "call" in body
    }
}
