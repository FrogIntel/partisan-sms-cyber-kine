package com.moez.QKSMS.feature.demo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoSearchTest {

    private fun convo(id: Int, name: String, vararg texts: String) = DemoConversation(
            id = id, name = name, snippet = texts.firstOrNull() ?: "", time = "", unread = false,
            avatarRes = 0, plateColorRes = 0,
            messages = texts.map { DemoMessage(it, false) }.toMutableList())

    private val demo = listOf(
            convo(1, "Elena", "Thanks! You're a lifesaver.", "See you at the parcel office"),
            convo(2, "PARCEL FOX", "Your parcel is out for delivery"),
            convo(3, "Kai", "Lunch tomorrow?"))

    @Test fun `a blank query finds nothing`() {
        assertTrue(DemoSearch.search("", demo).isEmpty())
        assertTrue(DemoSearch.search("   ", demo).isEmpty())
    }

    @Test fun `name matches come first, then message matches`() {
        val results = DemoSearch.search("parcel", demo)
        // PARCEL FOX matches by name and by its message, like the real search lists both
        assertEquals(listOf(2, 1, 2), results.map { it.conversation.id })
        assertEquals(listOf(0, 1, 1), results.map { it.messages })
    }

    @Test fun `matching ignores case and accents`() {
        assertEquals(listOf(1), DemoSearch.search("EL\u00c9NA", demo).map { it.conversation.id })
    }

    @Test fun `only the given demo conversations are searched`() {
        assertTrue(DemoSearch.search("lunch", demo).all { it.conversation in demo })
        assertTrue(DemoSearch.search("zzz", demo).isEmpty())
    }
}
