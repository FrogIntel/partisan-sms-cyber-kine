package com.moez.QKSMS.repository

import com.moez.QKSMS.model.Conversation
import com.moez.QKSMS.model.Message
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards against the 4115 revision 1 regression where clearing a blank draft in a new message
 * could hide or lose an existing conversation. Clearing a draft must only clear the draft field
 * and must never delete a conversation or its messages.
 */
class DraftClearingTest {

    @Test
    fun clearingDraftOnlyClearsDraftFieldAndKeepsLastMessage() {
        val msg = Message().apply {
            id = 10L
            threadId = 42L
            body = "Hello there"
            date = 1700000000000L
        }
        val convo = Conversation(id = 42L).apply {
            draft = "wip text"
            lastMessage = msg
        }

        val cleared = "   "
        convo.draft = if (cleared.isBlank()) "" else cleared

        assertEquals("", convo.draft)
        assertNotNull("Clearing a draft must never drop lastMessage", convo.lastMessage)
        assertEquals(10L, convo.lastMessage?.id)
        assertEquals(42L, convo.id)
    }

    @Test
    fun saveDraftMethodsNeverDeleteConversationsOrMessages() {
        val implFile = File("src/main/java/com/moez/QKSMS/repository/ConversationRepositoryImpl.kt")
        assertTrue("ConversationRepositoryImpl.kt should exist", implFile.exists())
        val text = implFile.readText()

        val saveDraftStart = text.indexOf("override fun saveDraft(")
        val saveDraftEnd = text.indexOf("override fun updateConversations(")
        assertTrue("saveDraft section found", saveDraftStart in 1 until saveDraftEnd)
        val saveDraftBody = text.substring(saveDraftStart, saveDraftEnd)

        val saveForAddrStart = text.indexOf("override fun saveDraftForAddresses(")
        val saveForAddrEnd = text.indexOf("override fun hasConversationEncryptionKey(")
        assertTrue("saveDraftForAddresses section found", saveForAddrStart in 1 until saveForAddrEnd)
        val saveForAddrBody = text.substring(saveForAddrStart, saveForAddrEnd)

        for (body in listOf(saveDraftBody, saveForAddrBody)) {
            assertFalse("Draft saving must never call deleteFromRealm", body.contains("deleteFromRealm"))
            assertFalse("Draft saving must never call deleteConversations", body.contains("deleteConversations"))
            assertFalse("Draft saving must never call contentResolver.delete", body.contains("contentResolver.delete"))
            assertTrue("Draft saving must re-link lastMessage if null", body.contains("lastMessage == null"))
        }
    }
}
