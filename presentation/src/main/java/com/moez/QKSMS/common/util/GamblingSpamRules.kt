package com.moez.QKSMS.common.util

/**
 * On-device scoring for gambling spam: casinos, slots, betting, poker, bingo, lotteries.
 * Disguised spellings are undone with the same normalisation as loan spam (c a s i n o, cas1no...).
 *
 * Everyday words such as "bet", "poker", "bingo" or "lottery" are never enough on their own:
 * the message also needs the wording gambling spam uses (free spins, bonus, deposit, claim,
 * jackpot, sign up, a link, opt-out text...).
 */
object GamblingSpamRules {

    const val THRESHOLD = 4

    // Games and gambling words
    private val gambling = Regex("""(?<![a-z])(?:casino|slots?\b|betting|bets?\b|jackpot|poker|roulette|bingo|wager|gambl|bookmaker|bookie|lotter|lotto|baccarat|blackjack|spin)""")
    // Words that are gambling by themselves only in combination; "bet" and "odds" are very common
    private val weakOnly = setOf("bet", "bets", "odds", "spin")
    // Offers typical of gambling spam
    private val offer = Regex("""(?<![a-z])(?:free (?:\w+ )?spins?|bonus|deposit|no deposit|free bet|odds boost|cashback|cash back|welcome offer|jackpot|prize|winnings| spins)""")
    private val callToAction = Regex("""(?<![a-z])(?:claim|sign ?up|register|join|play now|spin now|get your|click|tap|download|unlock|activate|deposit now|bet now)""")
    private val optOut = Regex("""(?<![a-z])(?:stop|opt ?out|unsubscribe|unsub|t(?:&| and)cs|18\+|gambleaware|begambleaware)""")
    // Also "1000 G.BP", "1000 G BP": pounds written with the letters split up
    private val money = Regex("""(?:\u00A3|\bgbp ?|\$|\u20AC)\s?\d[\d,.]*|\b\d[\d,.]*\s?(?:k\b|grand|pounds|gbp|g[.\s_-]?bp\b)|\b\d+\s?(?:free )?spins\b|\bg[.\s_-]?bp\s?\d""")
    private val link = Regex("""(?:https?://|www\.|\b[a-z0-9-]+\.(?:com|net|co\.uk|uk|ly|xyz|top|info|casino|bet|win|games)\b)""")
    private val shortCodeSender = Regex("""^\+?\d{4,6}$""")
    private val gamblingSender = Regex("""casino|slot|bet|spin|poker|bingo|lotto|jackpot|vegas|gambl|win""")
    /**
     * Brand sender ids that glue the gambling word on: "GarrisonBET", "FreezeSpins", "Bet365".
     * The word lists only match at the start of a word, so these were never seen before.
     * Matched per sender word, at its end (or "bet"/"spin" followed by digits), so "Elizabeth" is not a brand.
     */
    private val brandWord = Regex("""^(?:.{2,}(?:bets?|betting|spins?|casino|slots?|bingo|poker|lotto|jackpot|vegas)|(?:bet|spin)\d.*)$""")

    fun isGamblingBrandSender(sender: String): Boolean =
            LoanSpamRules.normalise(sender).split(Regex("""[^a-z0-9]+""")).any { brandWord.matches(it) }

    private val amount = """(?:(?:£|gbp|g[.\s_-]?bp|€)\s?\d[\d,.]*|\d[\d,.]*\s?(?:£|gbp|g[.\s_-]?bp|pounds|k\b))"""
    /**
     * Bonus offers that never name a game: "One more night of over 1000 G.BP in BONUSES - Click to start",
     * "Begin with 1000 G BP or more. Tonight and limited until Midnight."
     */
    private val bonusOffers = listOf(
            Regex("(?:" + amount + ")\\s*(?:or more\\s+)?(?:in|of|worth of)\\s+(?:\\w+\\s+)?bonus"),
            Regex("\\bbegin with\\s+(?:over\\s+)?(?:" + amount + ")"),
            Regex("""\bbonus(?:es)?\b.{0,40}?\b(?:click|tap) to (?:start|claim|play|begin)"""),
            Regex("""\b(?:free|welcome|deposit|sign[- ]?up|no[- ]deposit) bonus(?:es)?\b"""))

    fun isBonusOffer(text: String): Boolean {
        // Raw lower-case text: normalise() turns the digits of amounts into letters
        val body = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFKC).lowercase()
        return bonusOffers.any { it.containsMatchIn(body) }
    }

    /** Friendly talk: betting with a friend, a poker / bingo night, lottery syndicate at work. */
    private val personal = listOf(
            Regex("""\b(?:want|wanna|do you want|fancy) (?:to|a) bet\b"""),
            Regex("""\b(?:i|we|you) bet\b"""),
            Regex("""\bbet (?:you|ya)\b"""),
            Regex("""\b(?:poker|bingo|casino|roulette) (?:night|evening|game|tournament)\b.*\b(?:mine|my|our|your|at|on|friday|saturday|sunday|tonight|tomorrow|monday|tuesday|wednesday|thursday)\b"""),
            Regex("""\b(?:our|the|work|office) (?:lottery|lotto) (?:syndicate|group)\b"""),
            Regex("""\bmy bet is\b"""))

    fun score(sender: String, text: String): Int =
            LoanSpamRules.normalisations(sender + " " + text).indices.maxOf { i -> scoreWith(sender, text, i) } ?: 0

    private fun scoreWith(sender: String, text: String, variant: Int): Int {
        val raw = java.text.Normalizer.normalize(sender + " " + text, java.text.Normalizer.Form.NFKC).lowercase()
        val t = LoanSpamRules.normalisations(sender + " " + text).let { it.getOrElse(variant) { _ -> it.first() } }
        val body = LoanSpamRules.normalisations(text).let { it.getOrElse(variant) { _ -> it.first() } }
        // Friendly talk is spared unless it also has spam wording such as bonus, claim or deposit
        if (personal.any { it.containsMatchIn(body) } && !link.containsMatchIn(raw) &&
                !offer.containsMatchIn(body) && !callToAction.containsMatchIn(body)) return 0

        val hits = gambling.findAll(t).map { it.value.trim() }.toSet()
        val brand = isGamblingBrandSender(sender)
        if (hits.isEmpty() && !brand) return 0
        val strongHits = hits.count { it !in weakOnly }

        var score = 0
        score += if (strongHits > 0 || brand) 2 else 1
        if (hits.size > 1) score += 1
        if (offer.containsMatchIn(t)) score += 2
        if (callToAction.containsMatchIn(t)) score += 1
        if (money.containsMatchIn(raw) || money.containsMatchIn(t)) score += 1
        if (link.containsMatchIn(raw)) score += 1
        if (optOut.containsMatchIn(body)) score += 1
        if (shortCodeSender.matches(sender.trim())) score += 1
        if (gamblingSender.containsMatchIn(LoanSpamRules.normalise(sender))) score += 1
        return score
    }

    fun isGamblingSpam(sender: String, text: String): Boolean = score(sender, text) >= THRESHOLD || isBonusOffer(text)
}
