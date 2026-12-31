package com.moez.QKSMS.common.util

/**
 * Chooses the hand-drawn Cyber-Zine portrait for a contact or sender that has no photo.
 *
 * The portrait matches the kind of sender (delivery, banking, finance, junk/spam, shop adverts,
 * otherwise a person), and within that kind the sender's name/address picks one of the kind's
 * portraits through a mixed hash, so each portrait of a kind is used about equally often.
 * The same sender always gets the same portrait.
 *
 * Before 4107 most senders fell into an "everyone" list of 13 portraits, and the other portraits
 * only appeared for the few senders whose name matched a topic word, so some portraits were used
 * constantly and others almost never.
 */
object PortraitPicker {

    enum class Kind { DELIVERY, BANKING, FINANCE, JUNK, ADVERT, PEOPLE }

    /** Every portrait still in the app. 10 and 21 were removed at the user's request. */
    val ALL = listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 22, 23, 24, 25, 26, 27, 28, 29)

    /** Portraits taken out of the app, and the portrait shown in their place. */
    private val removedPortraits = mapOf(10 to 9, 21 to 22)

    private val groups = mapOf(
            // Delivery truck, courier in a helmet, parcel, delivery scooter
            Kind.DELIVERY to listOf(4, 12, 13, 14),
            // Bank vault door
            Kind.BANKING to listOf(15),
            // Card payment terminal, padlock with key
            Kind.FINANCE to listOf(17, 16),
            // Skull with envelopes, masked figure
            Kind.JUNK to listOf(22, 23),
            // Megaphone, shopping bag
            Kind.ADVERT to listOf(18, 19),
            // Faces
            Kind.PEOPLE to listOf(1, 2, 3, 5, 6, 7, 8, 9, 11, 20, 24, 25, 26, 27, 28, 29))

    fun portraitsFor(kind: Kind): List<Int> = groups.getValue(kind)

    // Short keys must be whole words, or "pin" picks a bank for anyone called Pink
    private fun words(vararg keys: String) = Regex("(?<![a-z])(?:" + keys.joinToString("|") {
        Regex.escape(it) + (if (it.length <= 4) "(?![a-z])" else "")
    } + ")")

    private val deliveryWords = words("deliver", "delivery", "parcel", "parcels", "courier", "royal mail", "royalmail",
            "evri", "dpd", "hermes", "ups", "fedex", "dhl", "inpost", "shipment", "shipped", "tracking", "dispatch",
            "yodel", "locker", "post office", "postoffice")
    private val bankWords = words("bank", "banking", "hsbc", "barclays", "lloyds", "natwest", "monzo", "santander",
            "halifax", "nationwide", "starling", "tsb", "rbs", "metro bank", "pin", "otp", "passcode", "verification",
            "verify code", "secure code", "one-time")
    private val financeWords = words("credit", "loan", "loans", "lend", "lending", "finance", "financial", "financ",
            "money", "cash", "capital", "fund", "funds", "funding", "payday", "payment", "payments", "pay", "paypal",
            "invest", "insurance", "mortgage", "pension", "tax", "hmrc", "card", "account", "wallet", "klarna", "clearpay")
    private val junkWords = words("winner", "prize", "claim", "casino", "spam", "bet", "bets", "spin",
            "spins", "bingo", "lotto", "jackpot", "crypto", "bitcoin", "offer winner")
    private val advertWords = words("offer", "offers", "sale", "deal", "deals", "discount", "% off", "promo", "shop",
            "store", "voucher", "rewards")

    /** Glued sender ids such as "CreditShark", "GarrisonBET", "FreezeSpins", "QuickLoans". */
    private val junkGlued = Regex("""^.{2,}(?:bets?|betting|spins?|casino|slots?|bingo|lotto|jackpot|vegas|prizes?|winners?)$|^(?:bet|spin)\d.*$""")
    private val financeGlued = Regex("""credit|loans?|lend|cash|financ|funds?|money|capital|payday""")

    /**
     * Brand sender ids with the brand glued to other letters or digits: "DPDGroup", "RoyalMail",
     * "EvriUK", "HSBCUK", "BarclaysUK", "PayPalUK". Short brands (DPD, DHL, UPS, TSB, RBS) only count
     * at the start of a sender word, so ordinary names are not caught.
     */
    private val deliveryBrands = listOf("dpd", "royalmail", "evri", "hermes", "parcelforce", "inpost", "yodel",
            "fedex", "dhl", "ups", "myhermes", "collectplus", "amazonlogistics", "amzl", "dhlexpress", "tuffnells",
            "dxdelivery", "apc", "gls", "postnl", "correos", "anpost", "parcel", "courier", "delivery", "deliver",
            "shipment", "shipping", "postoffice", "locker")
    private val deliveryBrandShort = setOf("dpd", "dhl", "ups", "gls", "apc")
    private val bankBrands = listOf("hsbc", "barclays", "lloyds", "natwest", "monzo", "santander", "halifax",
            "nationwide", "starling", "tsb", "rbs", "metrobank", "virginmoney", "firstdirect", "chase", "revolut",
            "bankofscotland", "coutts", "bank")
    private val bankBrandShort = setOf("tsb", "rbs")
    private val financeBrands = listOf("paypal", "klarna", "clearpay", "visa", "mastercard", "amex", "americanexpress",
            "capitalone", "barclaycard", "mbna", "vanquis", "aqua", "zopa", "fundingcircle", "money", "credit",
            "loan", "finance", "cash", "pay", "hmrc", "tax")
    private val financeBrandShort = setOf("pay", "tax", "aqua")
    private val junkBrands = listOf("casino", "prize", "winner", "jackpot", "crypto", "bitcoin", "lottery", "lotto",
            "bingo", "gambl", "spam", "freespins", "betting")
    private val advertBrands = listOf("offers", "sale", "discount", "promo", "voucher", "deals", "rewards")

    private fun compact(text: String) = text.lowercase().replace(Regex("[^a-z0-9]"), "")

    /** Brand found anywhere in the joined sender, or a short brand at the start of one sender word. */
    private fun hasBrand(text: String, brands: List<String>, short: Set<String> = emptySet()): Boolean {
        val joined = compact(text)
        val words = senderWords(text)
        return brands.any { brand ->
            if (brand in short) words.any { it.startsWith(brand) && (it.length == brand.length || !it[brand.length].isDigit() || true) }
            else brand in joined
        }
    }

    /**
     * Saved contacts are people even when their name contains a brand-like word ("Evri Smith" is a
     * person), unless the address itself is a sender id.
     */
    private fun looksLikeSenderId(address: String?): Boolean {
        val a = address?.trim().orEmpty()
        return a.any { it.isLetter() } && !Regex("""^\+?[\d\s\-().]+$""").matches(a)
    }

    private fun senderWords(text: String) = text.lowercase().split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }

    /**
     * The kind of sender, from the contact name and the sender address together.
     * Junk is also decided by the app's spam rules when the caller knows them ([spam]).
     */
    fun kindOf(name: String?, address: String?, spam: Boolean = false): Kind {
        if (spam) return Kind.JUNK
        val text = listOfNotNull(name, address).joinToString(" ").lowercase()
        val glued = senderWords(text)
        // A saved person's name must not be read as a brand: only match brands loosely when the
        // address is an alphanumeric sender id, or when there is no separate name.
        val loose = looksLikeSenderId(address) || name.isNullOrBlank() || compact(name) == compact(address ?: "")
        if (junkWords.containsMatchIn(text) || glued.any { junkGlued.matches(it) } ||
                (loose && hasBrand(address ?: text, junkBrands))) return Kind.JUNK
        if (deliveryWords.containsMatchIn(text) || (loose && hasBrand(listOfNotNull(name, address).joinToString(""), deliveryBrands, deliveryBrandShort))) return Kind.DELIVERY
        if (bankWords.containsMatchIn(text) || (loose && hasBrand(listOfNotNull(name, address).joinToString(""), bankBrands, bankBrandShort))) return Kind.BANKING
        if (financeWords.containsMatchIn(text) || glued.any { financeGlued.containsMatchIn(it) } ||
                (loose && hasBrand(listOfNotNull(name, address).joinToString(""), financeBrands, financeBrandShort))) return Kind.FINANCE
        if (advertWords.containsMatchIn(text) || (loose && hasBrand(listOfNotNull(name, address).joinToString(""), advertBrands))) return Kind.ADVERT
        return Kind.PEOPLE
    }

    private val financeContent = Regex("(?<![a-z])(?:loan|loans|credit|payment|payments|repay|repayment|debt|balance|" +
            "invoice|refund|statement|direct debit|overdraft|interest|apr|mortgage|insurance|tax refund)")
    private val bankContent = Regex("(?<![a-z])(?:your bank|banking|account ending|card ending|transaction|bank transfer)")

    /**
     * The kind of sender, also reading the latest message [content] when the sender's own name and
     * address say nothing (an ordinary phone number, or a sender id without a topic word).
     * Saved contacts stay people whatever they write. The sender's own kind always wins.
     */
    fun kindOf(name: String?, address: String?, spam: Boolean = false, content: String? = null): Kind {
        val base = kindOf(name, address, spam)
        if (base != Kind.PEOPLE || content.isNullOrBlank() || !name.isNullOrBlank()) return base
        val sender = address.orEmpty()
        val rules = runCatching { TopicRules.classify(sender, content) }.getOrDefault(TopicRules.Topic.OTHER)
        val text = content.lowercase()
        return when {
            rules == TopicRules.Topic.SPAM -> Kind.JUNK
            rules == TopicRules.Topic.DELIVERY -> Kind.DELIVERY
            rules == TopicRules.Topic.PINCODE -> Kind.BANKING
            bankContent.containsMatchIn(text) -> Kind.BANKING
            financeContent.containsMatchIn(text) -> Kind.FINANCE
            rules == TopicRules.Topic.ADVERT -> Kind.ADVERT
            else -> Kind.PEOPLE
        }
    }

    /** Portrait number (1..29, never 10 or 21) for this sender, optionally reading the latest message. */
    fun portraitFor(name: String?, address: String?, spam: Boolean = false, content: String? = null): Int {
        val seed = name?.takeIf { it.isNotBlank() } ?: address ?: ""
        val group = portraitsFor(kindOf(name, address, spam, content))
        val n = group[mixed(seed) % group.size]
        return removedPortraits[n] ?: n
    }

    /** Drawable name of the portrait, e.g. "avatar_zine_07". */
    fun drawableName(portrait: Int): String = "avatar_zine_%02d".format(removedPortraits[portrait] ?: portrait)

    /**
     * Spreads neighbouring seeds (phone numbers, numbered sender ids) over the group.
     * Returns a non-negative value; uses Long maths so it is the same on every device.
     */
    fun mixed(seed: String): Int {
        var h = seed.lowercase().hashCode().toLong() and 0xffffffffL
        h = h xor (h ushr 16)
        h = (h * 0x7feb352dL) and 0xffffffffL
        h = h xor (h ushr 15)
        h = (h * 0x846ca68bL) and 0xffffffffL
        h = h xor (h ushr 16)
        return (h and 0x7fffffffL).toInt()
    }
}
