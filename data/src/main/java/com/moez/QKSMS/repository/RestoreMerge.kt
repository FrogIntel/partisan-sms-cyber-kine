package com.moez.QKSMS.repository

/**
 * Pure rules for merging a backup into the messages already on the phone.
 * A restored message is a duplicate when the same sender, date, box and body are already there,
 * and it belongs to the thread of its recipients, never to a new copy of that chat.
 */
object RestoreMerge {

    /** Sections a backup can hold. Encryption keys are never backed up. */
    const val MESSAGES = "messages"
    const val DRAFTS = "drafts"
    const val SCHEDULED = "scheduled"
    const val PORTRAITS = "portraits"
    const val SETTINGS = "settings"
    const val BLOCKED = "blocked"
    const val CONVERSATIONS = "conversations"

    val ALL_SECTIONS = listOf(MESSAGES, DRAFTS, SCHEDULED, CONVERSATIONS, PORTRAITS, SETTINGS, BLOCKED)

    /** Old backup files have no section list and only ever held messages. */
    fun sectionsInFile(sections: List<String>?): Set<String> =
            sections?.toSet() ?: setOf(MESSAGES)

    fun normalizeAddress(address: String?): String =
            address.orEmpty().filterNot { it.isWhitespace() || it in "-()" }.lowercase()

    data class MessageKey(val address: String, val date: Long, val box: Int, val body: String)

    fun messageKey(address: String?, date: Long, box: Int, body: String?, mms: Boolean) =
            MessageKey(normalizeAddress(address), date, box, body.orEmpty())

    /** Recipient set of a thread, order and number formatting ignored. */
    fun threadKey(addresses: Collection<String>): String =
            addresses.map(::normalizeAddress).filter { it.isNotEmpty() }.toSortedSet().joinToString(",")

    /**
     * The thread a restored message goes into: the thread already on the phone for these
     * recipients when there is one, otherwise the system thread for them.
     */
    fun threadFor(recipients: List<String>, existingThreads: Map<String, Long>, systemThread: (List<String>) -> Long): Long {
        existingThreads[threadKey(recipients)]?.let { return it }
        return systemThread(recipients)
    }

    data class Incoming(val key: MessageKey, val recipients: List<String>)

    data class Plan(val toInsert: List<Incoming>, val skipped: Int)

    /** Messages to insert, leaving out those already on the phone or repeated inside the backup. */
    fun plan(existing: Set<MessageKey>, incoming: List<Incoming>): Plan {
        val seen = HashSet(existing)
        val insert = ArrayList<Incoming>()
        var skipped = 0
        for (m in incoming) {
            if (!seen.add(m.key)) skipped++ else insert += m
        }
        return Plan(insert, skipped)
    }

    /** Settings that must never be written to or read from a backup. */
    fun isSecretSetting(key: String): Boolean {
        val k = key.lowercase()
        return k.contains("encryptionkey") || k.contains("smsforreset")
    }

    /**
     * Default-preference keys that belong to one chat, named by its thread id or recipient id.
     * They are stored in the conversation-state section, keyed by recipients, because ids differ
     * between phones.
     */
    private val threadPref = Regex("^(notifications_|notification_previews_|wake_|ringtone_|vibration)(\\d+)$")
    private val recipientPref = Regex("^theme_(pack_)?(\\d+)$")

    fun threadPrefId(key: String): Long? = threadPref.matchEntire(key)?.groupValues?.get(2)?.toLongOrNull()
    fun recipientPrefId(key: String): Long? = recipientPref.matchEntire(key)?.groupValues?.get(2)?.toLongOrNull()

    fun isThreadIdSet(key: String): Boolean = key == "not_spam_threads" || key == "marked_spam_threads"

    /** True when a default-preference key must not be restored as-is by the settings section. */
    fun isPerChatSetting(key: String): Boolean =
            threadPrefId(key) != null || recipientPrefId(key) != null || isThreadIdSet(key)

    /** Stable stand-in for a group portrait key "t:<threadId>". */
    fun portraitThreadKey(recipients: Collection<String>): String = "r:" + threadKey(recipients)
}
