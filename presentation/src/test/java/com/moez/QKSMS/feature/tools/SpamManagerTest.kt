package com.moez.QKSMS.feature.tools

import com.moez.QKSMS.common.util.TopicRules.Topic
import com.moez.QKSMS.repository.BlockingRepository
import com.moez.QKSMS.repository.ConversationRepository
import com.moez.QKSMS.util.Preferences
import org.junit.Assert.assertEquals
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoMoreInteractions

class SpamManagerTest {

    private val conversations = mock(ConversationRepository::class.java)
    private val blocking = mock(BlockingRepository::class.java)
    private val spam = mutableSetOf<Long>()
    private val notSpam = mutableSetOf<Long>()
    private val marks = object : SpamMarks {
        override fun markSpam(ids: Collection<Long>) { spam += ids; notSpam -= ids }
        override fun markNotSpam(ids: Collection<Long>) { notSpam += ids; spam -= ids }
    }
    private val manager = SpamManager(conversations, blocking, marks) { listOf() }

    private fun row(id: Long, vararg addresses: String) =
            SpamRow(id, addresses.joinToString(), addresses.toList(), "casino", Topic.SPAM)

    @Test fun `block hides the conversations and adds each sender to the block list once`() {
        val added = manager.block(listOf(row(1, "+447700900142"), row(2, "+447700900177"), row(3, "+447700900142")))

        assertEquals(2, added)
        verify(conversations).markBlocked(listOf(1L, 2L, 3L), Preferences.BLOCKING_MANAGER_QKSMS, "Spam")
        verify(blocking).blockNumber("+447700900142", "+447700900177")
    }

    @Test fun `blocking a group leaves its members off the block list`() {
        assertEquals(0, manager.block(listOf(row(4, "+447700900101", "+447700900102"))))
        verify(conversations).markBlocked(listOf(4L), Preferences.BLOCKING_MANAGER_QKSMS, "Spam")
        verifyNoMoreInteractions(blocking)
    }

    @Test fun `marks replace each other`() {
        manager.markSpam(listOf(5L))
        manager.markNotSpam(listOf(5L))
        assertEquals(setOf(5L), notSpam)
        assertEquals(emptySet<Long>(), spam)
    }

    @Test fun `purge deletes exactly the chosen conversations`() {
        manager.purge(listOf(6L, 7L))
        verify(conversations).deleteConversations(6L, 7L)
    }

    @Test fun `empty selections do nothing`() {
        manager.block(listOf())
        manager.purge(listOf())
        verifyNoMoreInteractions(conversations, blocking)
    }
}
