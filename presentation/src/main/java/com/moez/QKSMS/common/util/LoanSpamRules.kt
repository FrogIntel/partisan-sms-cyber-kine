package com.moez.QKSMS.common.util

/**
 * On-device scoring for UK loan / lending spam. No network.
 *
 * Loan spam rarely says just "loan": it talks about lending, borrowing, credit, funds, APR,
 * being "pre-approved" and so on, and often disguises the words (l o a n, l0an, Cyrillic look-alikes).
 * A single everyday word such as "lend" or "borrow" is never enough on its own: the message needs
 * several lending signals, or one lending word together with the wording spam texts use
 * (approved, apply now, amounts of money, a link, opt-out text...).
 */
object LoanSpamRules {

    /** Score at or above this counts as loan spam. */
    const val THRESHOLD = 4

    private val lookalikes = mapOf(
            '0' to 'o', '1' to 'l', '3' to 'e', '4' to 'a', '5' to 's', '7' to 't', '@' to 'a', '$' to 's',
            '|' to 'l', '!' to 'i',
            // Cyrillic and Greek letters that look like Latin ones
            '\u0430' to 'a', '\u0435' to 'e', '\u043E' to 'o', '\u0440' to 'p', '\u0441' to 'c', '\u0443' to 'y',
            '\u0445' to 'x', '\u0456' to 'i', '\u0501' to 'd', '\u04BB' to 'h', '\u0458' to 'j', '\u0455' to 's',
            '\u03BF' to 'o', '\u03B1' to 'a')

    private val invisible = Regex("""[​-‏⁠﻿­]""")
    /** "l o a n", "l.o.a.n", "l-o-a-n", "l*o*a*n": single letters separated one by one. */
    private val spacedLetters = Regex("""(?<![a-z0-9])[a-z](?:[ .\-_*·•]+[a-z](?![a-z]))+""")
    private val digitRun = Regex("""\d[\d,.]*""")

    /** Lower-case and undo look-alike characters and split-up letters. */
    private fun fold(text: String): String {
        var t = invisible.replace(text, "")
        t = t.map { lookalikes[it] ?: it }.joinToString("")
        return spacedLetters.replace(t) { m ->
            val joined = m.value.replace(Regex("""[ .\-_*·•]+"""), "")
            // "a l o a n": the article "a" is a single letter too; keep it as its own word
            if (joined.length > 3 && joined[0] == 'a' && joined[1] in "lb") "a " + joined.substring(1) else joined
        }
    }

    /**
     * Normalised text for word matching. Digits that are part of a number ("5000", "18.9") are kept,
     * digits glued to letters ("l0an", "ca$h" is handled by look-alikes) are read as leetspeak.
     */
    fun normalisations(text: String): List<String> {
        val lower = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFKC).lowercase()
        // Leetspeak digits glued to letters become letters first ("l0an" -> "loan"), so the
        // split-letter joining below sees whole words; digits in numbers stay as they are.
        val chars = lower.toCharArray()
        for (m in digitRun.findAll(lower)) {
            val before = m.range.first > 0 && lower[m.range.first - 1].isLetter()
            val after = m.range.last + 1 < lower.length && lower[m.range.last + 1].isLetter()
            if (before || after) for (i in m.range) chars[i] = lookalikes[chars[i]] ?: chars[i]
        }
        val text1 = fold(String(chars))
        // "1" can stand for l or i ("cas1no"): offer the i reading too when it differs
        if ('1' !in lower) return listOf(text1)
        val altChars = lower.toCharArray()
        for (m in digitRun.findAll(lower)) {
            val before = m.range.first > 0 && lower[m.range.first - 1].isLetter()
            val after = m.range.last + 1 < lower.length && lower[m.range.last + 1].isLetter()
            if (before || after) for (i in m.range) altChars[i] = if (altChars[i] == '1') 'i' else lookalikes[altChars[i]] ?: altChars[i]
        }
        val alt = String(altChars)
        return listOf(text1, fold(alt)).distinct()
    }

    fun normalise(text: String): String = normalisations(text).first()


    // Lending vocabulary (weak on its own)
    private val lending = Regex("""(?<![a-z])(?:loan|lend|lent|borrow)""")
    // Money / credit talk used by lenders (also weak on its own)
    private val creditTalk = Regex("""(?<![a-z])(?:credit|apr|funds?|funding|financ|payday|repay|guarantor|cash|pay ?outs?)""")
    // Lender wording
    private val offer = Regex("""(?<![a-z])(?:pre[ -]?approved|approved|eligible|qualif|offer|apply|application|instant|guarantee|no credit check|bad credit|poor credit|ccjs?|selected|accept|available|decision|quote|no fees|low rate|low apr)""")
    private val callToAction = Regex("""(?<![a-z])(?:apply now|apply today|apply online|click|tap|claim|reply|text yes|call|get (?:your|started)|act now|limited|expires?|hurry|don'?t miss|now)""")
    private val optOut = Regex("""(?<![a-z])(?:stop|opt ?out|unsubscribe|unsub)""")
    private val money = Regex("""(?:£|\bgbp ?|\$|€)\s?\d[\d,.]*|\b\d[\d,.]*\s?(?:k\b|grand|pounds|gbp)|\b\d+(?:\.\d+)?\s?%|\bapr\b""")
    private val link = Regex("""(?:https?://|www\.|\b[a-z0-9-]+\.(?:com|net|co\.uk|uk|ly|xyz|top|info|loan|credit|finance|money)\b)""")
    private val shortCodeSender = Regex("""^\+?\d{4,6}$""")
    private val lenderSender = Regex("""loan|lend|credit|cash|fund|financ|money|capital""")

    /** Everyday talk that uses lending words: asking a friend, owing someone. */
    private val personal = listOf(
            Regex("""\b(?:can|could|may|would|will) (?:i|we) (?:please )?(?:borrow|lend)"""),
            Regex("""\b(?:can|could|would|will) (?:you|u|ya) (?:please )?(?:lend|loan|borrow)"""),
            Regex("""\b(?:lend|loan|borrow) (?:me|us|you|him|her|them) (?:your|ur|the|a|my|some|that|this)\b"""),
            Regex("""\b(?:borrow|lend|loan) (?:your|ur|my)\b"""),
            Regex("""\b(?:borrowed|lent) (?:you|me|him|her|us|them)\b"""),
            Regex("""\bowe (?:you|u|me)\b"""),
            Regex("""\b(?:mum|dad|friend|mate|bank|mortgage)\b.*\b(?:lent|loaned|borrow)"""))

    private val amount = """(?:(?:£|gbp|g[.\s_-]?bp|€)\s?\d[\d,.]*|\d[\d,.]*\s?(?:£|gbp|g[.\s_-]?bp|pounds))"""
    /** "Need £500 today? Apply with Pay Penguin. Fast payout": asking for an amount, plus lender wording. */
    private val needAmount = Regex("\\bneed\\s+(?:" + amount + ")")
    private val lenderPush = Regex("""\b(?:apply|application|pay\s?outs?|paid out|approved|eligible|offer|funds|instant|click|visit|review our terms|limited|short[- ]term|repay)\b|https?://|www\.""")
    /** "...have approved your £300. To review our terms visit..." */
    private val approvedAmount = Regex("\\b(?:approved|accepted|authorised|authorized|pre-approved|preapproved)\\s+(?:you\\s+)?(?:for|your)\\s+(?:" + amount + ")")
    private val payoutOffer = listOf(
            Regex("""\b(?:fast|instant|quick|same[- ]day|rapid)\s+pay\s?outs?\b"""),
            Regex("""\bapply\s+(?:with|at|via|through|now|today|online)\b.{0,40}?\bpay\s?outs?\b"""))
    private val payoutContext = Regex("(?:" + amount + ")|\\b(?:apply|approved|need|funds|loan|lend|borrow|credit)\\b|https?://")

    /** True for loan offers written without any lending word. */
    fun isLoanOfferWithoutLendingWord(text: String): Boolean {
        // Raw lower-case text: normalise() turns the digits of "£300" into letters ("£eoo")
        val body = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFKC).lowercase()
        if (personal.any { it.containsMatchIn(body) }) return false
        if (needAmount.containsMatchIn(body) && lenderPush.containsMatchIn(body)) return true
        if (approvedAmount.containsMatchIn(body)) return true
        return payoutOffer.any { it.containsMatchIn(body) } && payoutContext.containsMatchIn(body)
    }

    /** Score of a message as loan spam. Personal requests score 0. */
    fun score(sender: String, text: String): Int =
            normalisations(sender + " " + text).indices.maxOf { i -> scoreWith(sender, text, i) }

    private fun scoreWith(sender: String, text: String, variant: Int): Int {
        val raw = java.text.Normalizer.normalize(sender + " " + text, java.text.Normalizer.Form.NFKC).lowercase()
        val t = normalisations(sender + " " + text).let { it.getOrElse(variant) { _ -> it.first() } }
        val body = normalisations(text).let { it.getOrElse(variant) { _ -> it.first() } }
        if (personal.any { it.containsMatchIn(body) }) return 0

        val lendingHits = lending.findAll(t).map { it.value }.toSet().size
        val creditHits = creditTalk.findAll(t).map { it.value }.toSet().size
        if (lendingHits == 0 && creditHits == 0) return 0

        var score = 0
        if (lendingHits > 0) score += 2
        if (lendingHits > 1) score += 1
        if (creditHits > 0) score += 1
        if (creditHits > 1) score += 1
        if (offer.containsMatchIn(t)) score += 2
        if (callToAction.containsMatchIn(t)) score += 1
        if (money.containsMatchIn(raw) || money.containsMatchIn(t)) score += 2
        if (link.containsMatchIn(raw)) score += 1
        if (optOut.containsMatchIn(body)) score += 1
        if (shortCodeSender.matches(sender.trim())) score += 1
        if (lenderSender.containsMatchIn(normalise(sender))) score += 1
        return score
    }

    fun isLoanSpam(sender: String, text: String): Boolean =
            score(sender, text) >= THRESHOLD || isLoanOfferWithoutLendingWord(text)
}
