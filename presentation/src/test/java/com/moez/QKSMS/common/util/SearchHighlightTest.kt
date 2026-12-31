package com.moez.QKSMS.common.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchHighlightTest {

    private fun hits(title: String, query: String) =
            SearchHighlight.ranges(title, query).map { title.substring(it) }

    @Test fun `a blank query gives no highlights and returns`() {
        assertTrue(SearchHighlight.ranges("Anyone", "").isEmpty())
        assertTrue(SearchHighlight.ranges("Anyone", "   ").isEmpty())
        assertTrue(SearchHighlight.ranges("", "an").isEmpty())
    }

    @Test fun `every match is highlighted, ignoring case`() {
        assertEquals(listOf("an", "an", "An"), hits("banana An", "an"))
        assertEquals(listOf(1..2, 3..4), SearchHighlight.ranges("banana", "an"))
    }

    @Test fun `accents are ignored and ranges stay on the original characters`() {
        assertEquals(listOf("\u00c9l\u00e9"), hits("\u00c9l\u00e9onore", "ele"))
        assertEquals(listOf("e\u0301"), hits("e\u0301clair", "e").take(1))
    }

    @Test fun `a stripped title longer than the original stays in bounds`() {
        // fi ligature strips to two characters
        val title = "\uFB01sh"
        val ranges = SearchHighlight.ranges(title, "fish")
        assertEquals(listOf(0 until 3), ranges)
        ranges.forEach { assertTrue(it.last < title.length) }
        SearchHighlight.ranges(title, "sh").forEach { assertTrue(it.first >= 0 && it.last < title.length) }
    }

    @Test fun `overlapping and repeated matches always move forward`() {
        assertEquals(listOf("aa", "aa"), hits("aaaa", "aa"))
        assertEquals(listOf("aaa"), hits("aaa", "aaa"))
    }
}
