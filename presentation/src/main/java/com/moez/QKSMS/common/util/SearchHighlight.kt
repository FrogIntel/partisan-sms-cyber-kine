package com.moez.QKSMS.common.util

import com.moez.QKSMS.extensions.removeAccents
import java.text.Normalizer

/**
 * Finds where a search query appears in a title, as ranges in the ORIGINAL title.
 *
 * Matching ignores case and accents. Accent stripping can change the length of a string
 * (e.g. "\uFB01" becomes "fi", "e\u0301" becomes "e"), so each match is mapped back to the
 * characters of the original title and clamped to its length. A blank query gives no ranges:
 * indexOf("") never moves forward, which used to spin the highlight loop forever.
 */
object SearchHighlight {

    fun ranges(title: CharSequence, query: CharSequence): List<IntRange> {
        val needle = query.toString().removeAccents()
        if (needle.isBlank() || title.isEmpty()) return emptyList()

        // Strip accents one character at a time so every stripped character knows its source index
        val stripped = StringBuilder()
        val sourceStart = ArrayList<Int>()
        val sourceEnd = ArrayList<Int>()
        var i = 0
        while (i < title.length) {
            val cp = Character.codePointAt(title, i)
            val count = Character.charCount(cp)
            val piece = Normalizer.normalize(String(Character.toChars(cp)), Normalizer.Form.NFKD)
                    .replace(Regex("\\p{M}"), "")
            for (c in piece) {
                stripped.append(c)
                sourceStart.add(i)
                sourceEnd.add(i + count)
            }
            i += count
        }

        val haystack = stripped.toString()
        val result = ArrayList<IntRange>()
        var index = haystack.indexOf(needle, 0, ignoreCase = true)
        while (index >= 0) {
            val start = sourceStart[index].coerceIn(0, title.length)
            val end = sourceEnd[index + needle.length - 1].coerceIn(start, title.length)
            // Keep any combining accents that follow the last matched character inside the highlight
            var grown = end
            while (grown < title.length && Character.getType(title[grown]) == Character.NON_SPACING_MARK.toInt()) grown++
            if (grown > start) result.add(start until grown)
            index = haystack.indexOf(needle, index + maxOf(1, needle.length), ignoreCase = true)
        }
        return result
    }
}
