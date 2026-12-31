package com.moez.QKSMS.common.util

/**
 * Spam judged from the registered alphanumeric sender name a network puts on a text
 * (for example an invented lender brand such as "CreditShark"), even when the message text is ordinary.
 *
 * Only sender ids count: a sender id has letters and is not a phone number. The conversation title is
 * only checked when it is itself a sender id, or when the sender's address is a sender id (then the
 * title can only be that id or a contact name saved for it). A saved person whose name contains a
 * word like "Cash" and whose address is a phone number is not flagged.
 */
object SenderNameSpam {

    // Lender / credit / prize / crypto brand words inside a sender id
    private val brandWords = Regex("""credit|loans?|lending|lender|payday|casino|prizes?|winner|jackpot|crypto|bitcoin|claims?""")
    // Glued gambling brands: "GarrisonBET", "FreezeSpins", "Bet365"
    private val gamblingGlued = Regex("""^.{2,}(?:bets?|betting|spins?|casino|slots?|bingo|lotto|jackpot|vegas)$|^(?:bet|spin)\d.*$""")
    // Glued lender brands: "QuickLoans", "Cash4U", "MoneyNow"
    private val lenderGlued = Regex("""loans?|lend|cash|financ|funds|money|capital|payday""")

    private val phoneLike = Regex("""^\+?[\d\s\-().]+$""")

    /** True for an alphanumeric sender id: has a letter and is not a phone number or an email address. */
    fun isSenderId(address: String): Boolean {
        val a = address.trim()
        return a.any { it.isLetter() } && !phoneLike.matches(a) && '@' !in a
    }

    fun isSpamSenderId(address: String): Boolean {
        if (!isSenderId(address)) return false
        val words = LoanSpamRules.normalise(address).split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
        val joined = words.joinToString("")
        if (brandWords.containsMatchIn(joined)) return true
        return words.any { gamblingGlued.matches(it) } || lenderGlued.containsMatchIn(joined)
    }

    /**
     * [label] is [TopicRules.senderLabel]: the conversation title followed by the senders' addresses.
     * Phone numbers in it are split into pieces by their spaces, so the label is judged as a whole:
     * if it holds a phone number (7 or more digits in a row, spaces and dashes ignored), the sender is
     * a phone number and the title is a saved contact name or that number, so nothing is judged.
     * Otherwise the sender is an alphanumeric sender id, and the title is that id or a name saved for it.
     */
    fun isSpamSenderLabel(label: String): Boolean {
        val numericSender = label.split(Regex("""\s+""")).any { t ->
            t.isNotEmpty() && t.none(Char::isLetter) && t.count(Char::isDigit) >= 3
        }
        if (numericSender) return false
        val tokens = label.trim().split(Regex("""\s+""")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return false
        if (tokens.any { isSpamSenderId(it) }) return true
        // A sender id written with a space, e.g. "Credit Shark"
        return tokens.size <= 4 && tokens.all { it.all(Char::isLetter) } && isSpamSenderId(tokens.joinToString(""))
    }
}
