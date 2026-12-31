package com.moez.QKSMS.util

import android.content.Context
import com.moez.QKSMS.model.Message
import com.moez.QKSMS.repository.MessageDeletion
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Messages the user deleted in P-SMS whose row Android refused to remove from the shared
 * SMS/MMS store. Syncs skip these, so a deleted message never comes back into the app.
 */
@Singleton
class HiddenMessages @Inject constructor(context: Context) {

    private val prefs = context.getSharedPreferences("hidden_messages", Context.MODE_PRIVATE)

    private fun key(message: Message) =
            MessageDeletion.rowKey(message.type, message.contentId, message.body, message.date)

    @Synchronized
    fun hide(messages: Collection<Message>) {
        val keys = messages.filter { it.contentId > 0 }.map(::key)
        if (keys.isEmpty()) return
        prefs.edit().putStringSet("rows", HashSet(rows()).apply { addAll(keys) }).apply()
    }

    /** Snapshot for a full sync, so the set isn't read again for every message. */
    fun rows(): Set<String> = prefs.getStringSet("rows", emptySet()) ?: emptySet()

    fun isHidden(message: Message, rows: Set<String> = rows()): Boolean =
            rows.isNotEmpty() && key(message) in rows

    /** Drops rows that no longer exist in the shared store. */
    @Synchronized
    fun forget(keys: Collection<String>) {
        if (keys.isEmpty()) return
        prefs.edit().putStringSet("rows", HashSet(rows()).apply { removeAll(keys) }).apply()
    }

}
