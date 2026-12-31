package com.moez.QKSMS.repository

import com.moez.QKSMS.repository.MessageDeletion.Policy
import com.moez.QKSMS.repository.MessageDeletion.SystemDelete
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the rule that a message is only forgotten locally once its system copy is
 * really gone. A regression here is what makes deleted messages reappear after a sync.
 */
class MessageRepositoryDeleteTest {

    @Test
    fun `strict policy keeps the local row when the system delete failed`() {
        assertFalse(MessageDeletion.shouldDropLocalRow(SystemDelete.FAILED, Policy.STRICT))
    }

    @Test
    fun `strict policy keeps the local row when the provider refused`() {
        assertFalse(MessageDeletion.shouldDropLocalRow(SystemDelete.NOT_PERMITTED, Policy.STRICT))
    }

    @Test
    fun `strict policy drops the local row once the system row is gone`() {
        assertTrue(MessageDeletion.shouldDropLocalRow(SystemDelete.DELETED, Policy.STRICT))
    }

    @Test
    fun `reclaim policy drops the local row when the provider refused`() {
        assertTrue(MessageDeletion.shouldDropLocalRow(SystemDelete.NOT_PERMITTED, Policy.RECLAIM))
    }

    @Test
    fun `reclaim policy still keeps the local row on a real failure`() {
        assertFalse(MessageDeletion.shouldDropLocalRow(SystemDelete.FAILED, Policy.RECLAIM))
    }

    @Test
    fun `partition only removes messages whose system row is gone`() {
        val outcomes = mapOf(
                "sms:1" to SystemDelete.DELETED,
                "sms:2" to SystemDelete.FAILED,
                "mms:3" to SystemDelete.NOT_PERMITTED)

        val result = MessageDeletion.partition(
                messages = outcomes.keys.toList(),
                key = { uri -> uri },
                delete = { uri -> outcomes.getValue(uri) },
                policy = Policy.STRICT)

        assertEquals(listOf("sms:1"), result.removed)
        assertEquals(listOf("sms:2", "mms:3"), result.failed)
        assertFalse(result.succeeded)
    }

    @Test
    fun `reclaim partition also removes messages the provider refused`() {
        val outcomes = mapOf(
                "sms:1" to SystemDelete.DELETED,
                "sms:2" to SystemDelete.FAILED,
                "mms:3" to SystemDelete.NOT_PERMITTED)

        val result = MessageDeletion.partition(
                messages = outcomes.keys.toList(),
                key = { uri -> uri },
                delete = { uri -> outcomes.getValue(uri) },
                policy = Policy.RECLAIM)

        assertEquals(listOf("sms:1", "mms:3"), result.removed)
        assertEquals(listOf("sms:2"), result.failed)
    }

    @Test
    fun `hide policy always drops the local row and reports surviving system copies`() {
        val outcomes = mapOf(
                "sms:1" to SystemDelete.DELETED,
                "sms:2" to SystemDelete.FAILED,
                "mms:3" to SystemDelete.NOT_PERMITTED)

        val result = MessageDeletion.partition(
                messages = outcomes.keys.toList(),
                key = { uri -> uri },
                delete = { uri -> outcomes.getValue(uri) },
                policy = Policy.HIDE)

        assertEquals(listOf("sms:1", "sms:2", "mms:3"), result.removed)
        assertEquals(listOf("sms:2", "mms:3"), result.survived)
        assertTrue(result.succeeded)
    }

    @Test
    fun `deleteRow treats a silent zero as failure while the row exists`() {
        assertEquals(SystemDelete.FAILED, MessageDeletion.deleteRow(listOf({ 0 }, { 0 })) { true })
    }

    @Test
    fun `deleteRow falls through to the second attempt`() {
        assertEquals(SystemDelete.DELETED, MessageDeletion.deleteRow(listOf({ 0 }, { 1 })) { true })
    }

    @Test
    fun `deleteRow believes the provider state over an exception`() {
        assertEquals(SystemDelete.DELETED,
                MessageDeletion.deleteRow(listOf<() -> Int>({ throw IllegalArgumentException() })) { false })
        assertEquals(SystemDelete.NOT_PERMITTED,
                MessageDeletion.deleteRow(listOf<() -> Int>({ throw SecurityException() })) { true })
    }

    @Test
    fun `deleteRow does not claim success when the provider cannot be asked`() {
        assertEquals(SystemDelete.FAILED, MessageDeletion.deleteRow(listOf({ 0 })) { null })
    }

    @Test
    fun `row keys tell messages apart even if an id is reused`() {
        assertEquals(MessageDeletion.rowKey("sms", 4, "ok", 5000), MessageDeletion.rowKey("sms", 4, "ok", 5000))
        assertFalse(MessageDeletion.rowKey("sms", 4, "ok", 5000) == MessageDeletion.rowKey("sms", 4, "hello", 5000))
        assertFalse(MessageDeletion.rowKey("sms", 4, "", 5000) == MessageDeletion.rowKey("mms", 4, "", 5000))
        // An MMS id reused by a different message must not match
        assertFalse(MessageDeletion.rowKey("mms", 4, "", 5000) == MessageDeletion.rowKey("mms", 4, "", 9000))
    }

    @Test
    fun `partition reports success when every system delete succeeded`() {
        val result = MessageDeletion.partition(
                messages = listOf("sms:1", "sms:2"),
                key = { uri -> uri },
                delete = { SystemDelete.DELETED },
                policy = Policy.STRICT)

        assertEquals(listOf("sms:1", "sms:2"), result.removed)
        assertTrue(result.succeeded)
    }
}
