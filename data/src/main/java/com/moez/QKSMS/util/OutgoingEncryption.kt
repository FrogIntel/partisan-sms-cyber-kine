package com.moez.QKSMS.util

import android.util.Base64
import by.cyberpartisan.psms.PSmsEncryptor
import by.cyberpartisan.psms.Message as PSmsMessage
import com.moez.QKSMS.model.Conversation
import com.moez.QKSMS.repository.ConversationRepository
import javax.inject.Inject

/**
 * Encrypts a reply sent from outside the chat screen (notification reply, quick-reply popup,
 * respond-via-message), using the same rules as the chat's send button (T1).
 */
class OutgoingEncryption @Inject constructor(
    private val conversationRepo: ConversationRepository,
    private val prefs: Preferences
) {

    sealed class Result {
        data class Ready(val body: String) : Result()
        /** Encryption is on for this chat but no key is set: the reply must not go out in plain text. */
        object NoKey : Result()
    }

    fun encryptForThread(threadId: Long, body: String): Result {
        val conversation = conversationRepo.getConversation(threadId)?.takeIf { it.isValid }
        val globalKey = prefs.globalEncryptionKey.get()
        val enabled = conversation?.encryptionEnabled ?: globalKey.isNotBlank()
        if (!enabled || body.isEmpty()) return Result.Ready(body)

        val key = conversation?.encryptionKey?.takeIf { it.isNotBlank() } ?: globalKey
        if (key.isBlank()) return Result.NoKey

        val scheme = conversation?.encodingSchemeId?.takeIf { it != Conversation.SCHEME_NOT_DEF }
                ?: prefs.encodingScheme.get()
        val legacy = conversation?.legacyEncryptionEnabled ?: prefs.legacyEncryptionEnabled.get()
        val keyBytes = Base64.decode(key, Base64.DEFAULT)
        val encrypted = if (legacy) {
            PSmsEncryptor().encodeLegacy(message = PSmsMessage(body), key = keyBytes, encryptionSchemeId = scheme)
        } else {
            PSmsEncryptor().encode(message = PSmsMessage(body), key = keyBytes, encryptionSchemeId = scheme)
        }
        return Result.Ready(encrypted)
    }
}
