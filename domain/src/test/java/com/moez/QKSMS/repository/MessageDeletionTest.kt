package com.moez.QKSMS.repository

import com.moez.QKSMS.repository.MessageDeletion.Policy
import com.moez.QKSMS.repository.MessageDeletion.SystemDelete
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Covers the rule that decides whether a message may be dropped from our local database:
 * only once its system copy is really gone. Getting this wrong is what made deleted
 * messages reappear after a sync.
 */
class MessageDeletionTest {

    @Test
    fun `a deleted system row lets the local copy go`() {
        assertTrue(MessageDeletion.shouldDropLocalRow(SystemDelete.DELETED, Policy.STRICT))
    }

    @Test
    fun `a failed delete keeps the local copy`() {
        // ContentResolver.delete returned 0 rows: the system copy survives, so dropping our
        // row would let the next sync resurrect the message.
        assertFalse(MessageDeletion.shouldDropLocalRow(SystemDelete.FAILED, Policy.STRICT))
    }

    @Test
    fun `a refused delete keeps the local copy for user-initiated deletes`() {
        assertFalse(MessageDeletion.shouldDropLocalRow(SystemDelete.NOT_PERMITTED, Policy.STRICT))
    }

    @Test
    fun `age-based reclaim still drops rows we can never delete`() {
        // Without the default-SMS role the provider copy can never be removed, so keeping
        // our row forever would mean old messages are never cleaned up.
        assertTrue(MessageDeletion.shouldDropLocalRow(SystemDelete.NOT_PERMITTED, Policy.RECLAIM))
    }

    @Test
    fun `age-based reclaim still respects a real failure`() {
        assertFalse(MessageDeletion.shouldDropLocalRow(SystemDelete.FAILED, Policy.RECLAIM))
    }

    @Test
    fun `partition splits messages by whether the system copy went away`() {
        val outcomes = mapOf(
                "gone" to SystemDelete.DELETED,
                "stale" to SystemDelete.FAILED,
                "refused" to SystemDelete.NOT_PERMITTED)

        val result = MessageDeletion.partition(
                messages = outcomes.keys.toList(),
                key = { it },
                delete = { key -> outcomes.getValue(key) },
                policy = Policy.STRICT)

        assertEquals(listOf("gone"), result.removed)
        assertEquals(listOf("stale", "refused"), result.failed)
        assertFalse(result.succeeded)
    }

    @Test
    fun `partition reports success when every system row is gone`() {
        val result = MessageDeletion.partition(
                messages = listOf(1L, 2L),
                key = { it },
                delete = { SystemDelete.DELETED },
                policy = Policy.STRICT)

        assertEquals(listOf(1L, 2L), result.removed)
        assertTrue(result.failed.isEmpty())
        assertTrue(result.succeeded)
    }
}
