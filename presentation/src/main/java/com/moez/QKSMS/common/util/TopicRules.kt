package com.moez.QKSMS.common.util

import android.content.Context
import android.preference.PreferenceManager

/**
 * On-device keyword/heuristic rules used by the advanced inbox filters and the spam manager.
 * No network, no API keys.
 */
object TopicRules {

    enum class Topic { DELIVERY, PINCODE, ADVERT, SPAM, MISSED_CALL, OTHER }

    private val delivery = listOf("deliver", "parcel", "courier", "royal mail", "evri", "dpd", "hermes",
            "inpost", "yodel", "shipment", "shipped", "out for delivery", "tracking", "dispatch", "your order", "package")
    private val advert = listOf("% off", "sale", "offer", "deal", "discount", "promo", "voucher", "save £",
            "shop now", "limited time", "exclusive", "free delivery", "unsubscribe", "reply stop", "txt stop", "text stop")
    private val spamWords = listOf("winner", "you have won", "prize", "claim now", "congrat",
            "crypto", "bitcoin", "urgent", "suspended", "verify your account", "parcel is waiting", "click here",
            "free gift", "risk free", "act now", "compensation")
    private val pinRegex = Regex("(?i)\\b(code|otp|pin|passcode|verification|one[- ]time)\\b")
    private val digits = Regex("\\b\\d{4,8}\\b")
    private val url = Regex("(?i)(https?://|www\\.|\\b[a-z0-9-]+\\.(com|net|co|uk|ly|xyz|top|info)\\b)")

    /** Matches a phrase at the start of a word, so "deal" doesn't fire on "ideal". */
    private fun phrases(list: List<String>) =
            Regex("(?<![a-z0-9])(?:" + list.joinToString("|") { Regex.escape(it) } + ")")

    private val deliveryRegex = phrases(delivery)
    private val advertRegex = phrases(advert)
    private val spamRegex = phrases(spamWords)

    val ALL_RULES = setOf("keywords", "links")

    /** [rules] switches the two spam checks on or off; the other topics always apply. */
    fun classify(sender: String, text: String, rules: Set<String> = ALL_RULES): Topic {
        // The link tracker test the user texts to themselves is full of links by design
        if (text == UrlCleaner.TEST_MESSAGE) return Topic.OTHER
        val t = (sender + " " + text).lowercase()
        if (pinRegex.containsMatchIn(text) && digits.containsMatchIn(text)) return Topic.PINCODE
        // "loan" is judged by LoanSpamRules below, so "can you loan me your bike" is not spam
        if ("keywords" in rules && spamRegex.containsMatchIn(t)) return Topic.SPAM
        // Loan / lending spam: scored, and it also reads disguised spellings (l o a n, l0an)
        if ("keywords" in rules && LoanSpamRules.isLoanSpam(sender, text)) return Topic.SPAM
        // Gambling spam: scored the same way
        if ("keywords" in rules && GamblingSpamRules.isGamblingSpam(sender, text)) return Topic.SPAM
        // A link from a bare number (not a saved contact or a named sender)
        if ("links" in rules && sender.none { it.isLetter() } && url.containsMatchIn(text)) return Topic.SPAM
        // Registered alphanumeric sender ids such as lender or gambling brands, whatever the text says
        if ("keywords" in rules && SenderNameSpam.isSpamSenderLabel(sender)) return Topic.SPAM
        // Missed-call alert texts from the network or voicemail
        if (MissedCalls.isMissedCall(sender, text)) return Topic.MISSED_CALL
        if (deliveryRegex.containsMatchIn(t)) return Topic.DELIVERY
        if (advertRegex.containsMatchIn(t)) return Topic.ADVERT
        return Topic.OTHER
    }

    /**
     * The sender the spam rules see: the conversation title plus the senders' addresses. A saved
     * contact name can hide a brand sender id such as "GarrisonBET", so the addresses are added.
     */
    fun senderLabel(title: String, addresses: Iterable<String>): String =
            (listOf(title) + addresses.filter { it.isNotBlank() && it != title }).distinct().joinToString(" ")

    /** The user's own spam / not-spam marks always win over the rules. */
    fun topicOf(id: Long, sender: String, text: String, marked: Set<Long>, notSpam: Set<Long>, rules: Set<String>): Topic {
        if (id in marked) return Topic.SPAM
        val topic = classify(sender, text, rules)
        return if (topic == Topic.SPAM && id in notSpam) classify(sender, text, emptySet()) else topic
    }

    fun isSpam(sender: String, text: String): Boolean = classify(sender, text) == Topic.SPAM

    // ---- user overrides, stored in default SharedPreferences as string sets of thread ids ----
    private const val NOT_SPAM = "not_spam_threads"
    private const val MARKED_SPAM = "marked_spam_threads"

    private fun ids(context: Context, key: String): MutableSet<String> =
            HashSet(PreferenceManager.getDefaultSharedPreferences(context).getStringSet(key, emptySet()) ?: emptySet())

    private fun save(context: Context, key: String, set: Set<String>) =
            PreferenceManager.getDefaultSharedPreferences(context).edit().putStringSet(key, set).apply()

    fun notSpam(context: Context): Set<Long> = ids(context, NOT_SPAM).mapNotNull { it.toLongOrNull() }.toSet()
    fun markedSpam(context: Context): Set<Long> = ids(context, MARKED_SPAM).mapNotNull { it.toLongOrNull() }.toSet()

    fun markNotSpam(context: Context, threads: Collection<Long>) {
        save(context, NOT_SPAM, ids(context, NOT_SPAM) + threads.map { it.toString() })
        save(context, MARKED_SPAM, ids(context, MARKED_SPAM) - threads.map { it.toString() }.toSet())
    }

    fun markSpam(context: Context, threads: Collection<Long>) {
        save(context, MARKED_SPAM, ids(context, MARKED_SPAM) + threads.map { it.toString() })
        save(context, NOT_SPAM, ids(context, NOT_SPAM) - threads.map { it.toString() }.toSet())
    }

    fun enabledSpamRules(context: Context): Set<String> =
            PreferenceManager.getDefaultSharedPreferences(context).getStringSet("spam_rules", ALL_RULES) ?: ALL_RULES

    fun setSpamRule(context: Context, rule: String, on: Boolean) = save(context, "spam_rules",
            enabledSpamRules(context).let { if (on) it + rule else it - rule })
}
