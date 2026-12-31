package com.moez.QKSMS.feature.tools

import android.content.Context
import com.moez.QKSMS.common.util.TopicRules
import com.moez.QKSMS.feature.demo.DemoData
import com.moez.QKSMS.feature.demo.DemoFolder
import com.moez.QKSMS.model.Conversation
import com.moez.QKSMS.repository.BlockingRepository
import com.moez.QKSMS.repository.ConversationRepository
import com.moez.QKSMS.util.Preferences
import io.realm.Realm

/** One conversation as the spam manager shows it. */
data class SpamRow(
    val id: Long,
    val sender: String,
    val addresses: List<String>,
    val snippet: String,
    val topic: TopicRules.Topic,
    val notSpam: Boolean = false
)

/** The user's spam / not-spam marks, separate from storage so the actions can be tested. */
interface SpamMarks {
    fun markSpam(ids: Collection<Long>)
    fun markNotSpam(ids: Collection<Long>)
}

/** What the spam manager screen can do. Everything here must run off the main thread. */
interface SpamActions {
    fun rows(): List<SpamRow>
    /** Blocks the conversations and adds their senders to the block list; returns the senders added. */
    fun block(rows: List<SpamRow>): Int
    fun markSpam(ids: Collection<Long>)
    fun markNotSpam(ids: Collection<Long>)
    fun purge(ids: Collection<Long>)
}

/** The real thing: acts on the phone's conversations through the app's own repositories. */
class SpamManager(
    private val conversations: ConversationRepository,
    private val blocking: BlockingRepository,
    private val marks: SpamMarks,
    private val load: () -> List<SpamRow>
) : SpamActions {

    override fun rows() = load()

    override fun block(rows: List<SpamRow>): Int {
        if (rows.isEmpty()) return 0
        conversations.markBlocked(rows.map { it.id }, Preferences.BLOCKING_MANAGER_QKSMS, "Spam")
        // A group is blocked as a conversation; its members' numbers stay unblocked
        val senders = rows.filter { it.addresses.size == 1 }.flatMap { it.addresses }
                .filter { it.isNotBlank() }.distinct()
        if (senders.isNotEmpty()) blocking.blockNumber(*senders.toTypedArray())
        return senders.size
    }

    override fun markSpam(ids: Collection<Long>) = marks.markSpam(ids)

    override fun markNotSpam(ids: Collection<Long>) = marks.markNotSpam(ids)

    override fun purge(ids: Collection<Long>) {
        if (ids.isNotEmpty()) conversations.deleteConversations(*ids.toLongArray())
    }

    companion object {

        fun create(context: Context, conversations: ConversationRepository, blocking: BlockingRepository) =
                SpamManager(conversations, blocking, object : SpamMarks {
                    override fun markSpam(ids: Collection<Long>) = TopicRules.markSpam(context, ids)
                    override fun markNotSpam(ids: Collection<Long>) = TopicRules.markNotSpam(context, ids)
                }) { loadRows(context) }

        private fun loadRows(context: Context): List<SpamRow> {
            val notSpam = TopicRules.notSpam(context)
            val marked = TopicRules.markedSpam(context)
            val rules = TopicRules.enabledSpamRules(context)
            return Realm.getDefaultInstance().use { realm ->
                realm.refresh()
                realm.where(Conversation::class.java)
                        .equalTo("blocked", false)
                        .isNotNull("lastMessage")
                        .sort("lastMessage.date", io.realm.Sort.DESCENDING)
                        .findAll()
                        .map { c ->
                            val addresses = c.recipients.map { it.address }
                            val text = c.snippet ?: ""
                            SpamRow(c.id, c.getTitle(), addresses, text,
                                    TopicRules.topicOf(c.id, TopicRules.senderLabel(c.getTitle(), addresses), text, marked, notSpam, rules),
                                    c.id in notSpam)
                        }
            }
        }
    }
}

/** Demo Mode: same screen and rules on invented conversations, nothing on the phone is touched. */
class DemoSpamActions(private val context: Context) : SpamActions {

    override fun rows() = DemoData.inFolder(DemoFolder.INBOX).map { c ->
        SpamRow(c.id.toLong(), c.name, listOf(c.address), c.snippet,
                TopicRules.topicOf(c.id.toLong(), TopicRules.senderLabel(c.name, listOf(c.address)), c.snippet, DemoData.markedSpam, DemoData.notSpam,
                        TopicRules.enabledSpamRules(context)),
                c.id.toLong() in DemoData.notSpam)
    }

    override fun block(rows: List<SpamRow>): Int {
        rows.forEach { row -> DemoData.move(row.id.toInt(), DemoFolder.BLOCKED) }
        return rows.size
    }

    override fun markSpam(ids: Collection<Long>) {
        DemoData.markedSpam += ids
        DemoData.notSpam -= ids
    }

    override fun markNotSpam(ids: Collection<Long>) {
        DemoData.notSpam += ids
        DemoData.markedSpam -= ids
    }

    override fun purge(ids: Collection<Long>) = ids.forEach { id -> DemoData.remove(id.toInt()) }
}
