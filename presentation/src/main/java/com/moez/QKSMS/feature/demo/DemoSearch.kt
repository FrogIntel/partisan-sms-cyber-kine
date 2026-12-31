package com.moez.QKSMS.feature.demo

import com.moez.QKSMS.extensions.removeAccents

/** One Demo Mode search hit. [messages] is 0 for a name match, otherwise how many demo messages match. */
data class DemoSearchResult(
    val query: String,
    val conversation: DemoConversation,
    val messages: Int
)

/**
 * Search over the invented Demo Mode conversations only, shaped like the real search:
 * conversations whose name (or sender id) matches first, then conversations with matching
 * messages, most matches first. Real threads are never read.
 */
object DemoSearch {

    fun search(query: CharSequence, conversations: List<DemoConversation> = DemoData.inFolder(DemoFolder.INBOX) +
            DemoData.inFolder(DemoFolder.ARCHIVED) + DemoData.inFolder(DemoFolder.LOCKED)):
            List<DemoSearchResult> {
        val q = query.toString().trim().removeAccents()
        if (q.isEmpty()) return emptyList()

        fun contains(text: String) = text.removeAccents().contains(q, ignoreCase = true)

        val byName = conversations
                .filter { c -> contains(c.name) || contains(c.address) }
                .map { c -> DemoSearchResult(q, c, 0) }

        val byMessage = conversations
                .map { c -> c to c.messages.count { m -> contains(m.text) } }
                .filter { (_, count) -> count > 0 }
                .sortedByDescending { (_, count) -> count }
                .map { (c, count) -> DemoSearchResult(q, c, count) }

        return byName + byMessage
    }
}
