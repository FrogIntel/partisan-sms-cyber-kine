package com.moez.QKSMS.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Restore must not duplicate messages or chats, including when the same file is restored twice. */
class RestoreMergeTest {

    private fun msg(address: String, date: Long, box: Int, body: String, recipients: List<String> = listOf(address)) =
            RestoreMerge.Incoming(RestoreMerge.messageKey(address, date, box, body, false), recipients)

    @Test
    fun skipsMessagesAlreadyOnThePhone() {
        val existing = setOf(RestoreMerge.messageKey("07700 900001", 1000L, 1, "hello", false))
        val plan = RestoreMerge.plan(existing, listOf(
                msg("07700900001", 1000L, 1, "hello"),
                msg("07700900001", 2000L, 2, "new one")
        ))
        assertEquals(1, plan.toInsert.size)
        assertEquals("new one", plan.toInsert[0].key.body)
        assertEquals(1, plan.skipped)
    }

    @Test
    fun restoringTheSameFileTwiceAddsNothing() {
        val incoming = listOf(
                msg("07700900001", 1000L, 1, "hello"),
                msg("07700900002", 1500L, 2, "reply"),
                msg("07700900001", 1800L, 1, "")
        )
        val phone = HashSet<RestoreMerge.MessageKey>()
        val first = RestoreMerge.plan(phone, incoming)
        first.toInsert.forEach { phone += it.key }
        assertEquals(3, first.toInsert.size)

        val second = RestoreMerge.plan(phone, incoming)
        assertEquals(0, second.toInsert.size)
        assertEquals(3, second.skipped)
    }

    @Test
    fun duplicatesInsideOneBackupAreInsertedOnce() {
        val plan = RestoreMerge.plan(emptySet(), listOf(
                msg("07700900001", 1000L, 1, "same"),
                msg("07700-900001", 1000L, 1, "same")
        ))
        assertEquals(1, plan.toInsert.size)
    }

    @Test
    fun sameTextAtDifferentTimesOrBoxesStaysSeparate() {
        val plan = RestoreMerge.plan(emptySet(), listOf(
                msg("07700900001", 1000L, 1, "ok"),
                msg("07700900001", 2000L, 1, "ok"),
                msg("07700900001", 1000L, 2, "ok")
        ))
        assertEquals(3, plan.toInsert.size)
    }

    @Test
    fun restoredMessagesJoinTheExistingChatForTheSameRecipients() {
        val existing = mapOf(RestoreMerge.threadKey(listOf("07700900001", "07700900002")) to 7L)
        var created = 0
        val thread = RestoreMerge.threadFor(listOf("07700 900002", "07700-900001"), existing) {
            created++
            99L
        }
        assertEquals(7L, thread)
        assertEquals(0, created)
    }

    @Test
    fun unknownRecipientsUseTheSystemThreadInsteadOfANewCopy() {
        var asked: List<String>? = null
        val thread = RestoreMerge.threadFor(listOf("07700900003"), emptyMap()) { r ->
            asked = r
            12L
        }
        assertEquals(12L, thread)
        assertEquals(listOf("07700900003"), asked)
    }

    @Test
    fun doubleRestoreDoesNotCreateASecondThread() {
        val threads = HashMap<String, Long>()
        var nextId = 1L
        fun restore(recipients: List<String>): Long {
            val id = RestoreMerge.threadFor(recipients, threads) { nextId++ }
            threads.putIfAbsent(RestoreMerge.threadKey(recipients), id)
            return id
        }
        val a = restore(listOf("07700900001", "07700900002"))
        val b = restore(listOf("07700900002", "07700900001"))
        assertEquals(a, b)
        assertEquals(1, threads.size)
    }

    @Test
    fun oldBackupFilesRestoreMessagesOnly() {
        assertEquals(setOf(RestoreMerge.MESSAGES), RestoreMerge.sectionsInFile(null))
        assertEquals(setOf("drafts"), RestoreMerge.sectionsInFile(listOf("drafts")))
    }

    @Test
    fun perChatPreferenceKeysAreRecognisedByTheirId() {
        assertEquals(42L, RestoreMerge.threadPrefId("notifications_42"))
        assertEquals(7L, RestoreMerge.threadPrefId("vibration7"))
        assertEquals(9L, RestoreMerge.threadPrefId("ringtone_9"))
        assertEquals(3L, RestoreMerge.recipientPrefId("theme_3"))
        assertEquals(3L, RestoreMerge.recipientPrefId("theme_pack_3"))
        assertEquals(null, RestoreMerge.recipientPrefId("theme_pack"))
        assertEquals(null, RestoreMerge.threadPrefId("notifications"))
        assertTrue(RestoreMerge.isPerChatSetting("not_spam_threads"))
        assertFalse(RestoreMerge.isPerChatSetting("theme"))
        assertFalse(RestoreMerge.isPerChatSetting("clipboardClearChoice"))
    }

    @Test
    fun groupPortraitKeyFollowsRecipientsNotThreadId() {
        assertEquals(RestoreMerge.portraitThreadKey(listOf("07700900002", "07700 900001")),
                RestoreMerge.portraitThreadKey(listOf("07700900001", "07700900002")))
    }

    @Test
    fun encryptionKeysAreTreatedAsSecrets() {
        assertTrue(RestoreMerge.isSecretSetting("globalEncryptionKey"))
        assertTrue(RestoreMerge.isSecretSetting("smsForReset"))
        assertFalse(RestoreMerge.isSecretSetting("theme"))
        assertFalse(RestoreMerge.isSecretSetting("theme_12"))
    }
}
