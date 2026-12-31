package com.moez.QKSMS.common.util

/**
 * Removes marketing and tracking parameters from links before they are opened,
 * so following a link from a message doesn't hand the sender an advertising id.
 *
 * Deliberately free of android.* dependencies so it can be unit tested on the JVM.
 * The query string is filtered token by token without decoding, so values keep
 * their original percent-encoding.
 */
object UrlCleaner {

    /** Shown on the link tracker screen and sent by its test. */
    val SAMPLES = listOf(
            "https://example.com/sale?utm_source=sms&utm_medium=sms&utm_campaign=winter&id=42",
            "https://shop.example.org/item?fbclid=IwAR0abc123&color=red",
            "https://news.example.net/story?gclid=Cj0KCQ&mc_eid=9f8e7d&page=2",
            "https://video.example.com/watch?v=abc123&si=trackingtoken")
    val TEST_MESSAGE = "P-SMS tracker test:\n" + SAMPLES.joinToString("\n")


    // Matched case-insensitively, as a prefix, so utm_source, utm_medium etc. all go
    private val trackingPrefixes = listOf(
            "utm_", "fbclid", "gclid", "dclid", "gbraid", "wbraid", "msclkid", "yclid",
            "mc_cid", "mc_eid", "igshid", "twclid", "mkt_tok", "_ga", "_gl",
            "ref_src", "ref_url", "_hsenc", "_hsmi", "vero_id", "oly_anon_id", "wickedid",
            "cmpid", "campaign_id", "ad_id", "adset_id", "adgroup_id")

    // Exact names only: matching these as prefixes would strip unrelated params
    // (e.g. "si" would eat "sitemap", "ref" would eat "refresh").
    private val trackingNames = setOf("si", "spm", "ref", "referrer", "source")

    private const val HOST = "(?:[\\p{L}\\p{N}](?:[\\p{L}\\p{N}-]*[\\p{L}\\p{N}])?\\.)+\\p{L}{2,}(?::\\d+)?"
    private val schemeRegex = Regex("^([a-zA-Z][a-zA-Z0-9+.-]*)://")
    private val bareHostRegex = Regex("^" + HOST + "(?=[/?#]|$)")

    // A link with a query, with or without a scheme; links without one have nothing to clean
    private val linkRegex = Regex("(?<![\\p{L}\\p{N}@._/-])(?:[hH][tT][tT][pP][sS]?://[^\\s?#<>\"]+|" + HOST + "(?:/[^\\s?#<>\"]*)?)\\?[^\\s<>\"]+")
    private const val TRAILING = ".,;:!?)]}'*\u2026\u2019\u201d"

    /**
     * Cleans every link in a message and leaves the rest of the text exactly as it was.
     * Only tracking parameters go: the link itself always stays.
     */
    fun cleanText(text: String): String {
        if ('?' !in text) return text
        return linkRegex.replace(text) { match ->
            val link = match.value.trimEnd { it in TRAILING }
            clean(link) + match.value.substring(link.length)
        }
    }

    /** Names of the tracking parameters [cleanText] takes out, in order. */
    fun trackersIn(text: String): List<String> = linkRegex.findAll(text).flatMap { match ->
        match.value.substringAfter('?').substringBefore('#').split('&').asSequence()
                .map { it.substringBefore('=') }.filter { it.isNotEmpty() && isTracking(it) }
    }.distinct().toList()

    /**
     * Returns the URL without tracking parameters. Links written without a scheme
     * (www.example.com/a) are cleaned too; other schemes are returned untouched, and a URL whose parameters are all tracking is reduced to its base.
     */
    fun clean(url: String): String {
        val scheme = schemeRegex.find(url)?.groupValues?.get(1)?.lowercase()
        if (scheme == null && !bareHostRegex.containsMatchIn(url)) return url
        if (scheme != null && scheme != "http" && scheme != "https") return url

        // Keep the fragment out of the way while filtering the query
        val hashIndex = url.indexOf('#')
        val beforeFragment = if (hashIndex >= 0) url.substring(0, hashIndex) else url
        val fragment = if (hashIndex >= 0) url.substring(hashIndex) else ""

        val queryIndex = beforeFragment.indexOf('?')
        if (queryIndex < 0) return url

        val base = beforeFragment.substring(0, queryIndex)
        val query = beforeFragment.substring(queryIndex + 1)
        if (query.isEmpty()) return url

        val kept = query.split('&').filter { token ->
            token.isNotEmpty() && !isTracking(token.substringBefore('='))
        }

        return if (kept.isEmpty()) base + fragment else base + "?" + kept.joinToString("&") + fragment
    }

    fun isTracking(name: String): Boolean {
        val lower = name.lowercase()
        return trackingNames.contains(lower) || trackingPrefixes.any { lower.startsWith(it) }
    }
}
