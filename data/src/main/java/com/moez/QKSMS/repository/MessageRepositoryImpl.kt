/*
 * Copyright (C) 2017 Moez Bhatti <moez.bhatti@gmail.com>
 *
 * This file is part of QKSMS.
 *
 * QKSMS is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * QKSMS is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with QKSMS.  If not, see <http://www.gnu.org/licenses/>.
 */
package com.moez.QKSMS.repository

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.role.RoleManager
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Telephony
import android.provider.Telephony.Mms
import android.provider.Telephony.Sms
import android.telephony.SmsManager
import android.util.Base64
import android.webkit.MimeTypeMap
import androidx.core.content.contentValuesOf
import by.cyberpartisan.psms.PSmsEncryptor
import com.google.android.mms.ContentType
import com.google.android.mms.MMSPart
import com.google.android.mms.pdu_alt.MultimediaMessagePdu
import com.google.android.mms.pdu_alt.PduPersister
import com.google.android.mms.pdu_alt.PduBody
import com.google.android.mms.pdu_alt.PduPart
import com.google.android.mms.pdu_alt.SendReq
import com.klinker.android.send_message.SmsManagerFactory
import com.klinker.android.send_message.StripAccents
import com.klinker.android.send_message.Transaction
import com.moez.QKSMS.common.util.extensions.now
import com.moez.QKSMS.compat.TelephonyCompat
import com.moez.QKSMS.extensions.anyOf
import com.moez.QKSMS.interactor.ResetSettings
import com.moez.QKSMS.manager.ActiveConversationManager
import com.moez.QKSMS.manager.PermissionManager
import com.moez.QKSMS.manager.KeyManager
import com.moez.QKSMS.model.Attachment
import com.moez.QKSMS.model.Conversation
import com.moez.QKSMS.model.Message
import com.moez.QKSMS.model.MmsPart
import com.moez.QKSMS.receiver.DeleteMessagesReceiver
import com.moez.QKSMS.receiver.SendSmsReceiver
import com.moez.QKSMS.receiver.SmsDeliveredReceiver
import com.moez.QKSMS.receiver.SmsSentReceiver
import com.moez.QKSMS.util.ImageUtils
import com.moez.QKSMS.util.PhoneNumberUtils
import com.moez.QKSMS.util.HiddenMessages
import com.moez.QKSMS.util.Preferences
import com.moez.QKSMS.util.tryOrNull
import io.realm.Case
import io.realm.Realm
import io.realm.RealmResults
import io.realm.Sort
import timber.log.Timber
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.collections.ArrayList
import kotlin.math.sqrt

@Singleton
class MessageRepositoryImpl @Inject constructor(
    private val activeConversationManager: ActiveConversationManager,
    private val context: Context,
    private val messageIds: KeyManager,
    private val phoneNumberUtils: PhoneNumberUtils,
    private val prefs: Preferences,
    private val syncRepository: SyncRepository,
    private val conversationRepository: ConversationRepository,
    private val resetSettings: ResetSettings,
    private val permissionManager: PermissionManager,
    private val hiddenMessages: HiddenMessages
) : MessageRepository {

    companion object {
        // Our own timestamp and the provider's are taken moments apart when a row is inserted
        private const val LOCATE_WINDOW_MS = 60_000L
    }

    init {
        syncRepository.syncedMessage
                .doOnNext { message -> if (message.isMe()) checkSentMessage(message) else checkReceivedMessage(message) }
                .subscribe()
    }

    override fun getMessages(threadId: Long, query: String): RealmResults<Message> {
        return Realm.getDefaultInstance()
                .where(Message::class.java)
                .equalTo("threadId", threadId)
                .let {
                    when (query.isEmpty()) {
                        true -> it
                        false -> it
                                .beginGroup()
                                .contains("body", query, Case.INSENSITIVE)
                                .or()
                                .contains("parts.text", query, Case.INSENSITIVE)
                                .endGroup()
                    }
                }
                .sort("date")
                .findAllAsync()
    }

    override fun getMessage(id: Long): Message? {
        return Realm.getDefaultInstance()
                .also { realm -> realm.refresh() }
                .where(Message::class.java)
                .equalTo("id", id)
                .findFirst()
    }

    override fun getMessageForPart(id: Long): Message? {
        return Realm.getDefaultInstance()
                .where(Message::class.java)
                .equalTo("parts.id", id)
                .findFirst()
    }

    override fun getLastIncomingMessage(threadId: Long): RealmResults<Message> {
        return Realm.getDefaultInstance()
                .where(Message::class.java)
                .equalTo("threadId", threadId)
                .beginGroup()
                .beginGroup()
                .equalTo("type", "sms")
                .`in`("boxId", arrayOf(Sms.MESSAGE_TYPE_INBOX, Sms.MESSAGE_TYPE_ALL))
                .endGroup()
                .or()
                .beginGroup()
                .equalTo("type", "mms")
                .`in`("boxId", arrayOf(Mms.MESSAGE_BOX_INBOX, Mms.MESSAGE_BOX_ALL))
                .endGroup()
                .endGroup()
                .sort("date", Sort.DESCENDING)
                .findAll()
    }

    override fun getUnreadCount(): Long {
        return Realm.getDefaultInstance().use { realm ->
            realm.refresh()
            realm.where(Conversation::class.java)
                    .equalTo("archived", false)
                    .equalTo("blocked", false)
                    .equalTo("lastMessage.read", false)
                    .count()
        }
    }

    override fun getPart(id: Long): MmsPart? {
        return Realm.getDefaultInstance()
                .where(MmsPart::class.java)
                .equalTo("id", id)
                .findFirst()
    }

    override fun getPartsForConversation(threadId: Long): RealmResults<MmsPart> {
        return Realm.getDefaultInstance()
                .where(MmsPart::class.java)
                .equalTo("messages.threadId", threadId)
                .beginGroup()
                .contains("type", "image/")
                .or()
                .contains("type", "video/")
                .endGroup()
                .sort("id", Sort.DESCENDING)
                .findAllAsync()
    }

    override fun savePart(id: Long): File? {
        val part = getPart(id) ?: return null

        val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(part.type) ?: return null
        val date = part.messages?.first()?.date
        val dir = File(Environment.getExternalStorageDirectory(), "QKSMS/Media").apply { mkdirs() }
        val fileName = part.name?.takeIf { name -> name.endsWith(extension) }
                ?: "${part.type.split("/").last()}_$date.$extension"
        var file: File
        var index = 0
        do {
            file = File(dir, if (index == 0) fileName else fileName.replace(".$extension", " ($index).$extension"))
            index++
        } while (file.exists())

        try {
            FileOutputStream(file).use { outputStream ->
                context.contentResolver.openInputStream(part.getUri())?.use { inputStream ->
                    inputStream.copyTo(outputStream, 1024)
                }
            }
        } catch (e: FileNotFoundException) {
            e.printStackTrace()
        } catch (e: IOException) {
            e.printStackTrace()
        }

        MediaScannerConnection.scanFile(context, arrayOf(file.path), null, null)

        return file.takeIf { it.exists() }
    }

    /**
     * Retrieves the list of messages which should be shown in the notification
     * for a given conversation
     */
    override fun getUnreadUnseenMessages(threadId: Long): RealmResults<Message> {
        return Realm.getDefaultInstance()
                .also { it.refresh() }
                .where(Message::class.java)
                .equalTo("seen", false)
                .equalTo("read", false)
                .equalTo("threadId", threadId)
                .sort("date")
                .findAll()
    }

    override fun getUnreadMessages(threadId: Long): RealmResults<Message> {
        return Realm.getDefaultInstance()
                .where(Message::class.java)
                .equalTo("read", false)
                .equalTo("threadId", threadId)
                .sort("date")
                .findAll()
    }

    override fun markAllSeen() {
        val realm = Realm.getDefaultInstance()
        val messages = realm.where(Message::class.java).equalTo("seen", false).findAll()
        realm.executeTransaction { messages.forEach { message -> message.seen = true } }
        realm.close()
    }

    override fun markSeen(threadId: Long) {
        val realm = Realm.getDefaultInstance()
        val messages = realm.where(Message::class.java)
                .equalTo("threadId", threadId)
                .equalTo("seen", false)
                .findAll()

        realm.executeTransaction {
            messages.forEach { message ->
                message.seen = true
            }
        }
        realm.close()
    }

    override fun markRead(vararg threadIds: Long) {
        Realm.getDefaultInstance()?.use { realm ->
            val messages = realm.where(Message::class.java)
                    .anyOf("threadId", threadIds)
                    .beginGroup()
                    .equalTo("read", false)
                    .or()
                    .equalTo("seen", false)
                    .endGroup()
                    .findAll()

            realm.executeTransaction {
                messages.forEach { message ->
                    message.seen = true
                    message.read = true
                }
            }
        }

        val values = ContentValues()
        values.put(Sms.SEEN, true)
        values.put(Sms.READ, true)

        threadIds.forEach { threadId ->
            try {
                val uri = ContentUris.withAppendedId(Telephony.MmsSms.CONTENT_CONVERSATIONS_URI, threadId)
                context.contentResolver.update(uri, values, "${Sms.READ} = 0", null)
            } catch (exception: Exception) {
                Timber.w(exception)
            }
        }
    }

    override fun markUnread(vararg threadIds: Long) {
        Realm.getDefaultInstance()?.use { realm ->
            val conversations = realm.where(Conversation::class.java)
                    .anyOf("id", threadIds)
                    .equalTo("lastMessage.read", true)
                    .findAll()

            realm.executeTransaction {
                conversations.forEach { conversation ->
                    conversation.lastMessage?.read = false
                }
            }
        }
    }

    private fun deleteMessageWithDelay(message: Message, delay: Long) {
        Realm.getDefaultInstance().use { realm ->
            realm.refresh()

            val messages = realm.where(Message::class.java)
                    .equalTo("id", message.id)
                    .findAll()
            val uris = messages.map { it.getUri() }
            uris.forEach { uri -> context.contentResolver.delete(uri, null, null) }
        }

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val sendTime = System.currentTimeMillis() + delay
        val intent = getIntentForMessageDeletion(message.threadId, message.id)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, sendTime, intent)
        } else {
            alarmManager.setExact(AlarmManager.RTC_WAKEUP, sendTime, intent)
        }
    }

    private fun deleteMessageAfterIdToMillis(id: Int): Long {
        val seconds = when(id) {
            1 -> 5
            2 -> 15
            3 -> 30
            4 -> 60
            5 -> 3 * 60
            6 -> 5 * 60
            7 -> 15 * 60
            8 -> 30 * 60
            9 -> 60 * 60
            else -> 0
        }
        return seconds * 1000L
    }

    override fun sendMessage(
        subId: Int,
        threadId: Long,
        addresses: List<String>,
        body: String,
        attachments: List<Attachment>,
        delay: Int
    ) {
        val signedBody = when {
            prefs.signature.get().isEmpty() -> body
            body.isNotEmpty() -> body + '\n' + prefs.signature.get()
            else -> prefs.signature.get()
        }

        val smsManager = subId.takeIf { it != -1 }
                ?.let(SmsManagerFactory::createSmsManager)
                ?: SmsManager.getDefault()

        // We only care about stripping SMS
        val strippedBody = when (prefs.unicode.get()) {
            true -> StripAccents.stripAccents(signedBody)
            false -> signedBody
        }

        val parts = smsManager.divideMessage(strippedBody).orEmpty()
        val forceMms = prefs.longAsMms.get() && parts.size > 1

        if (addresses.size == 1 && attachments.isEmpty() && !forceMms) { // SMS
            if (delay > 0) { // With delay
                val sendTime = System.currentTimeMillis() + delay
                val message = insertSentSms(subId, threadId, addresses.first(), strippedBody, sendTime)

                val intent = getIntentForDelayedSms(message.id)

                val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, sendTime, intent)
                } else {
                    alarmManager.setExact(AlarmManager.RTC_WAKEUP, sendTime, intent)
                }

            } else { // No delay
                val message = insertSentSms(subId, threadId, addresses.first(), strippedBody, now())
                sendSms(message)
            }
        } else { // MMS
            val parts = arrayListOf<MMSPart>()

            val maxWidth = smsManager.carrierConfigValues.getInt(SmsManager.MMS_CONFIG_MAX_IMAGE_WIDTH)
                    .takeIf { prefs.mmsSize.get() == -1 } ?: Int.MAX_VALUE

            val maxHeight = smsManager.carrierConfigValues.getInt(SmsManager.MMS_CONFIG_MAX_IMAGE_HEIGHT)
                    .takeIf { prefs.mmsSize.get() == -1 } ?: Int.MAX_VALUE

            var remainingBytes = when (prefs.mmsSize.get()) {
                -1 -> smsManager.carrierConfigValues.getInt(SmsManager.MMS_CONFIG_MAX_MESSAGE_SIZE)
                0 -> Int.MAX_VALUE
                else -> prefs.mmsSize.get() * 1024
            } * 0.9 // Ugly, but buys us a bit of wiggle room

            signedBody.takeIf { it.isNotEmpty() }?.toByteArray()?.let { bytes ->
                remainingBytes -= bytes.size
                parts += MMSPart("text", ContentType.TEXT_PLAIN, bytes)
            }

            // Attach contacts
            parts += attachments
                    .mapNotNull { attachment -> attachment as? Attachment.Contact }
                    .map { attachment -> attachment.vCard.toByteArray() }
                    .map { vCard ->
                        remainingBytes -= vCard.size
                        MMSPart("contact", ContentType.TEXT_VCARD, vCard)
                    }

            val imageBytesByAttachment = attachments
                    .mapNotNull { attachment -> attachment as? Attachment.Image }
                    .associateWith { attachment ->
                        val uri = attachment.getUri() ?: return@associateWith byteArrayOf()
                        when (attachment.isGif(context)) {
                            true -> ImageUtils.getScaledGif(context, uri, maxWidth, maxHeight)
                            false -> ImageUtils.getScaledImage(context, uri, maxWidth, maxHeight)
                        }
                    }
                    .toMutableMap()

            val imageByteCount = imageBytesByAttachment.values.sumBy { byteArray -> byteArray.size }
            if (imageByteCount > remainingBytes) {
                imageBytesByAttachment.forEach { (attachment, originalBytes) ->
                    val uri = attachment.getUri() ?: return@forEach
                    val maxBytes = originalBytes.size / imageByteCount.toFloat() * remainingBytes

                    // Get the image dimensions
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeStream(context.contentResolver.openInputStream(uri), null, options)
                    val width = options.outWidth
                    val height = options.outHeight
                    val aspectRatio = width.toFloat() / height.toFloat()

                    var attempts = 0
                    var scaledBytes = originalBytes

                    while (scaledBytes.size > maxBytes) {
                        // Estimate how much we need to scale the image down by. If it's still too big, we'll need to
                        // try smaller and smaller values
                        val scale = maxBytes / originalBytes.size * (0.9 - attempts * 0.2)
                        if (scale <= 0) {
                            Timber.w("Failed to compress ${originalBytes.size / 1024}Kb to ${maxBytes.toInt() / 1024}Kb")
                            return@forEach
                        }

                        val newArea = scale * width * height
                        val newWidth = sqrt(newArea * aspectRatio).toInt()
                        val newHeight = (newWidth / aspectRatio).toInt()

                        attempts++
                        scaledBytes = when (attachment.isGif(context)) {
                            true -> ImageUtils.getScaledGif(context, uri, newWidth, newHeight, 80)
                            false -> ImageUtils.getScaledImage(context, uri, newWidth, newHeight, 80)
                        }

                        Timber.d("Compression attempt $attempts: ${scaledBytes.size / 1024}/${maxBytes.toInt() / 1024}Kb ($width*$height -> $newWidth*$newHeight)")
                    }

                    Timber.v("Compressed ${originalBytes.size / 1024}Kb to ${scaledBytes.size / 1024}Kb with a target size of ${maxBytes.toInt() / 1024}Kb in $attempts attempts")
                    imageBytesByAttachment[attachment] = scaledBytes
                }
            }

            imageBytesByAttachment.forEach { (attachment, bytes) ->
                parts += when (attachment.isGif(context)) {
                    true -> MMSPart("image", ContentType.IMAGE_GIF, bytes)
                    false -> MMSPart("image", ContentType.IMAGE_JPEG, bytes)
                }
            }

            // We need to strip the separators from outgoing MMS, or else they'll appear to have sent and not go through
            val recipients = addresses.map(phoneNumberUtils::normalizeNumber)
            if (delay > 0) {
                // Send delay for MMS (S7): store it in the outbox now, dated at the send time so
                // the chat offers Cancel, and send it from the alarm through resendMms.
                try {
                    val sendTime = System.currentTimeMillis() + delay
                    val pdu = buildDelayedMms(recipients, parts)
                    val uri = PduPersister.getPduPersister(context)
                            .persist(pdu, Uri.parse("content://mms/outbox"), threadId, true, true, null)
                    context.contentResolver.update(uri, ContentValues().apply {
                        put(Telephony.Mms.DATE, sendTime / 1000)
                    }, null, null)
                    val stored = syncRepository.syncMessage(uri)
                    if (stored != null) {
                        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                        val intent = getIntentForDelayedSms(stored.id)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, sendTime, intent)
                        } else {
                            alarmManager.setExact(AlarmManager.RTC_WAKEUP, sendTime, intent)
                        }
                    } else {
                        Transaction(context).sendNewMessage(subId, threadId, recipients, parts, null, uri)
                    }
                } catch (e: Exception) {
                    Timber.w(e, "Could not delay the MMS, sending it now")
                    Transaction(context).sendNewMessage(subId, threadId, recipients, parts, null, null)
                }
            } else {
                val transaction = Transaction(context)
                transaction.sendNewMessage(subId, threadId, recipients, parts, null, null)
            }
        }
    }

    /** Same PDU the MMS engine builds for a new message, kept in the outbox until the delay ends. */
    private fun buildDelayedMms(recipients: List<String>, parts: List<MMSPart>): SendReq {
        val req = SendReq()
        recipients.map { com.google.android.mms.pdu_alt.EncodedStringValue(it) }.forEach { req.addTo(it) }
        req.date = System.currentTimeMillis() / 1000
        val body = PduBody()
        parts.forEach { part ->
            body.addPart(PduPart().apply {
                setContentType(part.mimeType.toByteArray())
                setName(part.name.toByteArray())
                setContentLocation(part.name.toByteArray())
                data = part.data
            })
        }
        req.body = body
        return req
    }

    override fun sendSms(message: Message) {
        val subId = message.subId
        val smsManager = subId.takeIf { it != -1 }
                ?.let(SmsManagerFactory::createSmsManager)
                ?: SmsManager.getDefault()

        val parts = smsManager
                .divideMessage(if (prefs.unicode.get()) StripAccents.stripAccents(message.body) else message.body)
                ?: arrayListOf()

        Timber.d("Sending SMS id=%s subId=%s parts=%s", message.id, subId, parts.size)

        // Each part needs its own request code. Sharing one meant FLAG_UPDATE_CURRENT made
        // every part overwrite the previous PendingIntent, so only the last part ever
        // reported back and a failed send could stay "sending" forever with nothing logged.
        val sentIntents = parts.mapIndexed { index, _ ->
            val intent = Intent(context, SmsSentReceiver::class.java)
                    .putExtra("id", message.id)
                    .putExtra("part", index)
                    .putExtra("parts", parts.size)
            PendingIntent.getBroadcast(context, requestCodeFor(message.id, index), intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        val deliveredIntents = parts.mapIndexed { index, _ ->
            val intent = Intent(context, SmsDeliveredReceiver::class.java).putExtra("id", message.id)
            val pendingIntent = PendingIntent.getBroadcast(context, requestCodeFor(message.id, index), intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            if (prefs.delivery.get()) pendingIntent else null
        }

        try {
            smsManager.sendMultipartTextMessage(
                    message.address,
                    null,
                    parts,
                    ArrayList(sentIntents),
                    ArrayList(deliveredIntents)
            )
        } catch (e: Exception) {
            // Previously only IllegalArgumentException was caught, so a SecurityException (for
            // example when the app is not the default SMS app, or the chosen subscription is
            // not active) crashed instead of surfacing a failed message.
            Timber.e(e, "Failed to send SMS id=%s subId=%s", message.id, subId)
            markFailed(message.id, Telephony.MmsSms.ERR_TYPE_GENERIC)
        }
    }

    /**
     * Distinct request code per (message, part). PendingIntents are matched on request code
     * alone, so reusing the message id for every part made each one replace the last.
     */
    private fun requestCodeFor(messageId: Long, partIndex: Int): Int {
        // 1024 slots per message, so parts of neighbouring messages never share a code (S4)
        return (messageId * 1024 + (partIndex and 1023)).toInt()
    }

    override fun resendMms(message: Message) {
        val subId = message.subId
        val threadId = message.threadId
        val pdu = tryOrNull {
            PduPersister.getPduPersister(context).load(message.getUri()) as MultimediaMessagePdu
        } ?: return

        val addresses = pdu.to.map { it.string }.filter { it.isNotBlank() }
        val parts = message.parts.mapNotNull { part ->
            val bytes = tryOrNull(false) {
                context.contentResolver.openInputStream(part.getUri())?.use { inputStream -> inputStream.readBytes() }
            } ?: return@mapNotNull null

            MMSPart(part.name.orEmpty(), part.type, bytes)
        }

        Transaction(context).sendNewMessage(subId, threadId, addresses, parts, message.subject, message.getUri())
    }

    override fun cancelDelayedSms(id: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(getIntentForDelayedSms(id))
    }

    private fun getIntentForDelayedSms(id: Long): PendingIntent {
        val intent = Intent(context, SendSmsReceiver::class.java).putExtra("id", id)
        return PendingIntent.getBroadcast(context, id.toInt(), intent, PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun getIntentForMessageDeletion(threadId: Long, id: Long): PendingIntent {
        val intent = Intent(context, DeleteMessagesReceiver::class.java)
        intent.putExtra("threadId", threadId)
        intent.putExtra("messageIds", longArrayOf(id))
        return PendingIntent.getBroadcast(context, id.toInt(), intent, PendingIntent.FLAG_UPDATE_CURRENT)
    }

    override fun insertSentSms(subId: Int, threadId: Long, address: String, body: String, date: Long): Message {

        // Insert the message to Realm
        val message = Message().apply {
            this.threadId = threadId
            this.address = address
            this.body = body
            this.date = date
            this.subId = subId

            id = messageIds.newId()
            boxId = Sms.MESSAGE_TYPE_OUTBOX
            type = "sms"
            read = true
            seen = true
        }
        val realm = Realm.getDefaultInstance()
        var managedMessage: Message? = null
        realm.executeTransaction { managedMessage = realm.copyToRealmOrUpdate(message) }

        // Insert the message to the native content provider
        val values = contentValuesOf(
                Sms.ADDRESS to address,
                Sms.BODY to body,
                Sms.DATE to System.currentTimeMillis(),
                Sms.READ to true,
                Sms.SEEN to true,
                Sms.TYPE to Sms.MESSAGE_TYPE_OUTBOX,
                Sms.THREAD_ID to threadId
        )

        if (prefs.canUseSubId.get()) {
            values.put(Sms.SUBSCRIPTION_ID, message.subId)
        }

        val uri = context.contentResolver.insert(Sms.CONTENT_URI, values)

        // Update the contentId after the message has been inserted to the content provider
        // The message might have been deleted by now, so only proceed if it's valid
        //
        // We do this after inserting the message because it might be slow, and we want the message
        // to be inserted into Realm immediately. We don't need to do this after receiving one
        uri?.lastPathSegment?.toLong()?.let { id ->
            realm.executeTransaction { managedMessage?.takeIf { it.isValid }?.contentId = id }
        }
        realm.close()

        // On some devices, we can't obtain a threadId until after the first message is sent in a
        // conversation. In this case, we need to update the message's threadId after it gets added
        // to the native ContentProvider
        if (threadId == 0L) {
            uri?.let(syncRepository::syncMessage)
        }

        checkSentMessage(message)

        return message
    }

    private fun checkSentMessage(message: Message) {
        val conversation = conversationRepository.getConversation(message.threadId)
        if (conversation != null && (isMessageEncrypted(message, conversation.encryptionKey) && conversation.deleteEncryptedAfter > 0 || conversation.deleteSentAfter > 0)) {
            var minTimeoutId = conversation.deleteSentAfter
            if (minTimeoutId == 0 || conversation.encryptionKey.isNotEmpty() && conversation.deleteEncryptedAfter > 0 && conversation.deleteEncryptedAfter < minTimeoutId) {
                minTimeoutId = conversation.deleteEncryptedAfter
            }
            deleteMessageWithDelay(message, deleteMessageAfterIdToMillis(minTimeoutId))
        } else if (isMessageEncrypted(message, prefs.globalEncryptionKey.get()) && prefs.deleteEncryptedAfter.get() > 0) {
            deleteMessageWithDelay(message, deleteMessageAfterIdToMillis(prefs.deleteEncryptedAfter.get()))
        }
    }

    private fun isMessageEncrypted(message: Message, encryptionKey: String): Boolean {
        if (encryptionKey.isEmpty()) {
            return false
        }
        return PSmsEncryptor().isEncrypted(message.getText(), Base64.decode(encryptionKey, Base64.DEFAULT))
    }

    override fun insertReceivedSms(subId: Int, address: String, body: String, sentTime: Long): Message {

        // Insert the message to Realm
        val message = Message().apply {
            this.address = address
            this.body = body
            this.dateSent = sentTime
            this.date = System.currentTimeMillis()
            this.subId = subId

            id = messageIds.newId()
            threadId = TelephonyCompat.getOrCreateThreadId(context, address)
            boxId = Sms.MESSAGE_TYPE_INBOX
            type = "sms"
            read = activeConversationManager.getActiveConversation() == threadId
        }
        val realm = Realm.getDefaultInstance()
        var managedMessage: Message? = null
        realm.executeTransaction { managedMessage = realm.copyToRealmOrUpdate(message) }

        // Insert the message to the native content provider
        val values = contentValuesOf(
                Sms.ADDRESS to address,
                Sms.BODY to body,
                Sms.DATE_SENT to sentTime
        )

        if (prefs.canUseSubId.get()) {
            values.put(Sms.SUBSCRIPTION_ID, message.subId)
        }

        context.contentResolver.insert(Sms.Inbox.CONTENT_URI, values)?.lastPathSegment?.toLong()?.let { id ->
            // Update the contentId after the message has been inserted to the content provider
            realm.executeTransaction { managedMessage?.contentId = id }
        }

        realm.close()

        checkReceivedMessage(message)

        return message
    }

    private fun checkReceivedMessage(message: Message) {
        val conversation = conversationRepository.getConversation(message.threadId)
        val isEncryptedByConversationKey = conversation != null && conversation.encryptionKey.isNotEmpty()
                && PSmsEncryptor().isEncrypted(message.getText(), Base64.decode(conversation.encryptionKey, Base64.DEFAULT))

        val messageText = if (conversation?.encryptionKey?.isNotEmpty() == true) {
            PSmsEncryptor().tryDecode(message.getText(), Base64.decode(conversation.encryptionKey, Base64.DEFAULT)).text
        } else if (prefs.globalEncryptionKey.get().isNotEmpty()) {
            PSmsEncryptor().tryDecode(message.getText(), Base64.decode(prefs.globalEncryptionKey.get(), Base64.DEFAULT)).text
        } else {
            message.getText()
        }
        if (prefs.smsForReset.get().isNotEmpty() && prefs.smsForReset.get() == messageText) {
            resetSettings.execute(ResetSettings.Params())
            deleteMessageWithDelay(message, 0)
        } else if (conversation != null && (isEncryptedByConversationKey && conversation.deleteEncryptedAfter > 0 || conversation.deleteReceivedAfter > 0)) {
            var minTimeoutId = conversation.deleteReceivedAfter
            if (minTimeoutId == 0 || isEncryptedByConversationKey && conversation.deleteEncryptedAfter > 0 && conversation.deleteEncryptedAfter < minTimeoutId) {
                minTimeoutId = conversation.deleteEncryptedAfter
            }
            deleteMessageWithDelay(message, deleteMessageAfterIdToMillis(minTimeoutId))
        } else if (prefs.globalEncryptionKey.get().isNotEmpty() && prefs.deleteEncryptedAfter.get() > 0
                && PSmsEncryptor().isEncrypted(message.getText(), Base64.decode(prefs.globalEncryptionKey.get(), Base64.DEFAULT))) {
            deleteMessageWithDelay(message, deleteMessageAfterIdToMillis(prefs.deleteEncryptedAfter.get()))
        }
    }

    /**
     * Marks the message as sending, in case we need to retry sending it
     */
    override fun markSending(id: Long) {
        Realm.getDefaultInstance().use { realm ->
            realm.refresh()

            val message = realm.where(Message::class.java).equalTo("id", id).findFirst()
            message?.let {
                // Update the message in realm
                realm.executeTransaction {
                    message.boxId = when (message.isSms()) {
                        true -> Sms.MESSAGE_TYPE_OUTBOX
                        false -> Mms.MESSAGE_BOX_OUTBOX
                    }
                }

                // Update the message in the native ContentProvider
                val values = when (message.isSms()) {
                    true -> contentValuesOf(Sms.TYPE to Sms.MESSAGE_TYPE_OUTBOX)
                    false -> contentValuesOf(Mms.MESSAGE_BOX to Mms.MESSAGE_BOX_OUTBOX)
                }
                context.contentResolver.update(message.getUri(), values, null, null)
            }
        }
    }

    override fun markSent(id: Long) {
        Realm.getDefaultInstance().use { realm ->
            realm.refresh()

            val message = realm.where(Message::class.java).equalTo("id", id).findFirst()
            message?.let {
                // Update the message in realm
                realm.executeTransaction {
                    message.boxId = Sms.MESSAGE_TYPE_SENT
                }

                // Update the message in the native ContentProvider
                val values = ContentValues()
                values.put(Sms.TYPE, Sms.MESSAGE_TYPE_SENT)
                context.contentResolver.update(message.getUri(), values, null, null)
            }
        }
    }

    override fun markFailed(id: Long, resultCode: Int) {
        Realm.getDefaultInstance().use { realm ->
            realm.refresh()

            val message = realm.where(Message::class.java).equalTo("id", id).findFirst()
            message?.let {
                // Update the message in realm
                realm.executeTransaction {
                    message.boxId = Sms.MESSAGE_TYPE_FAILED
                    message.errorCode = resultCode
                }

                // Update the message in the native ContentProvider
                val values = ContentValues()
                values.put(Sms.TYPE, Sms.MESSAGE_TYPE_FAILED)
                values.put(Sms.ERROR_CODE, resultCode)
                context.contentResolver.update(message.getUri(), values, null, null)
            }
        }
    }

    override fun markDelivered(id: Long) {
        Realm.getDefaultInstance().use { realm ->
            realm.refresh()

            val message = realm.where(Message::class.java).equalTo("id", id).findFirst()
            message?.let {
                // Update the message in realm
                realm.executeTransaction {
                    message.deliveryStatus = Sms.STATUS_COMPLETE
                    message.dateSent = System.currentTimeMillis()
                    message.read = true
                }

                // Update the message in the native ContentProvider
                val values = ContentValues()
                values.put(Sms.STATUS, Sms.STATUS_COMPLETE)
                values.put(Sms.DATE_SENT, System.currentTimeMillis())
                values.put(Sms.READ, true)
                context.contentResolver.update(message.getUri(), values, null, null)
            }
        }
    }

    override fun markDeliveryFailed(id: Long, resultCode: Int) {
        Realm.getDefaultInstance().use { realm ->
            realm.refresh()

            val message = realm.where(Message::class.java).equalTo("id", id).findFirst()
            message?.let {
                // Update the message in realm
                realm.executeTransaction {
                    message.deliveryStatus = Sms.STATUS_FAILED
                    message.dateSent = System.currentTimeMillis()
                    message.read = true
                    message.errorCode = resultCode
                }

                // Update the message in the native ContentProvider
                val values = ContentValues()
                values.put(Sms.STATUS, Sms.STATUS_FAILED)
                values.put(Sms.DATE_SENT, System.currentTimeMillis())
                values.put(Sms.READ, true)
                values.put(Sms.ERROR_CODE, resultCode)
                context.contentResolver.update(message.getUri(), values, null, null)
            }
        }
    }

    override fun deleteMessages(vararg messageIds: Long): MessageDeletion.Result<Message> {
        Realm.getDefaultInstance().use { realm ->
            realm.refresh()

            val messages = realm.where(Message::class.java)
                    .anyOf("id", messageIds)
                    .findAll()

            // The message always leaves the chat, as it does upstream. If Android keeps its
            // own copy we hide that row from future syncs and report it to the caller.
            val result = MessageDeletion.partition(
                    messages = messages.toList(),
                    key = { message -> message },
                    delete = { message -> deleteFromSystem(message) },
                    policy = MessageDeletion.Policy.HIDE)

            if (result.survived.isNotEmpty()) {
                Timber.w("System kept %d deleted message(s); write_sms app-op allowed: %b",
                        result.survived.size, permissionManager.canWriteSms())
                hiddenMessages.hide(result.survived)
            }

            realm.executeTransaction {
                result.removed.forEach { message -> message.deleteFromRealm() }
            }

            return result
        }
    }

    /** True/false if the provider answered, null if it could not be asked. */
    private fun providerHas(uri: Uri): Boolean? = try {
        context.contentResolver.query(uri, arrayOf("_id"), null, null, null)?.use { it.count > 0 }
    } catch (e: Exception) {
        Timber.w(e, "Could not query %s", uri)
        null
    }

    /**
     * Finds the provider row that holds [message] when its stored contentId is stale (0, or
     * pointing at a row that no longer exists). Two messages can share the same text, so the
     * row must also be close in time; otherwise we'd delete a different message.
     */
    private fun locateInProvider(message: Message): Long? = try {
        val sms = message.isSms()
        val cursor = if (sms) {
            context.contentResolver.query(Sms.CONTENT_URI, arrayOf("_id", "date"),
                    "thread_id=? AND body=?", arrayOf(message.threadId.toString(), message.body), null)
        } else {
            context.contentResolver.query(Mms.CONTENT_URI, arrayOf("_id", "date"),
                    "thread_id=? AND date=?", arrayOf(message.threadId.toString(), (message.date / 1000).toString()), null)
        }
        cursor?.use {
            var best: Pair<Long, Long>? = null
            while (it.moveToNext()) {
                val distance = Math.abs((if (sms) it.getLong(1) else it.getLong(1) * 1000) - message.date)
                if (distance <= LOCATE_WINDOW_MS && distance < best?.second ?: Long.MAX_VALUE) {
                    best = it.getLong(0) to distance
                }
            }
            best?.first
        }
    } catch (e: Exception) {
        Timber.w(e, "Could not look up message in the system database")
        null
    }

    private fun deleteFromSystem(message: Message): MessageDeletion.SystemDelete {
        // A stale id points at nothing; find the row that really holds this message
        if (message.contentId <= 0 || providerHas(message.getUri()) == false) {
            val realId = locateInProvider(message) ?: return MessageDeletion.SystemDelete.DELETED
            Realm.getDefaultInstance().use { realm -> realm.executeTransaction { message.contentId = realId } }
        }

        if (!permissionManager.isDefaultSms()) return MessageDeletion.SystemDelete.NOT_PERMITTED

        val uri = message.getUri()
        val base = if (message.isMms()) Mms.CONTENT_URI else Sms.CONTENT_URI
        val resolver = context.contentResolver
        val outcome = MessageDeletion.deleteRow(
                attempts = listOf(
                        { resolver.delete(uri, null, null) },
                        { resolver.delete(base, "_id=?", arrayOf(message.contentId.toString())) }),
                exists = { providerHas(uri) })

        // Holding the role without the app-op means Android silently ignores our writes
        return if (outcome == MessageDeletion.SystemDelete.FAILED && !permissionManager.canWriteSms()) {
            MessageDeletion.SystemDelete.NOT_PERMITTED
        } else {
            outcome
        }
    }

    override fun getOldMessageCounts(maxAgeDays: Int): Map<Long, Int> {
        return Realm.getDefaultInstance().use { realm ->
            realm.where(Message::class.java)
                    .lessThan("date", now() - TimeUnit.DAYS.toMillis(maxAgeDays.toLong()))
                    .findAll()
                    .groupingBy { message -> message.threadId }
                    .eachCount()
        }
    }

    override fun removeKeptSystemCopies(): Int {
        val keys = hiddenMessages.rows()
        if (keys.isEmpty() || !permissionManager.isDefaultSms() || !permissionManager.canWriteSms()) return 0

        val resolver = context.contentResolver
        var removed = 0
        val done = keys.filter { key ->
            val (type, id) = key.split(":")
            val sms = type == "sms"
            val uri = ContentUris.withAppendedId(if (sms) Sms.CONTENT_URI else Mms.CONTENT_URI, id.toLong())
            try {
                // Check it is still the same message before removing anything
                val found = resolver.query(uri, arrayOf(if (sms) "body" else "date"), null, null, null)?.use {
                    if (!it.moveToFirst()) null
                    else if (sms) MessageDeletion.rowKey(type, id.toLong(), it.getString(0) ?: "", 0)
                    else MessageDeletion.rowKey(type, id.toLong(), "", it.getLong(0) * 1000)
                }
                if (found == key) (resolver.delete(uri, null, null) > 0).also { if (it) removed++ } else true
            } catch (e: Exception) {
                Timber.w(e, "Could not finish deleting %s", uri)
                false
            }
        }
        hiddenMessages.forget(done)
        return removed
    }

    override fun deleteOldMessages(maxAgeDays: Int) {
        return Realm.getDefaultInstance().use { realm ->
            val messages = realm.where(Message::class.java)
                    .lessThan("date", now() - TimeUnit.DAYS.toMillis(maxAgeDays.toLong()))
                    .findAll()

            // Ask the system provider first. Dropping our rows before that is what made
            // old messages reappear after the next sync, so a row is only removed locally
            // once the provider has actually given it up - or when it can never be given
            // up because this app is not the default SMS app (otherwise old MMS would
            // never be cleaned up at all).
            val removable = mutableListOf<Long>()
            var failed = 0

            messages.forEach { message ->
                val uri = message.getUri()
                val isMms = uri.authority == "mms" || uri.authority == "mms-sms"

                if (isMms && Telephony.Sms.getDefaultSmsPackage(context) != context.packageName) {
                    // Not ours to delete; reclaim the local copy so cleanup still works.
                    removable += message.id
                    return@forEach
                }

                try {
                    if (context.contentResolver.delete(uri, null, null) == 0) {
                        // Refused without an error; keep the row from syncing back in
                        hiddenMessages.hide(listOf(message))
                    }
                    removable += message.id
                } catch (e: Exception) {
                    failed++
                    Timber.e(e, "Could not delete old message %s from the system database", uri)
                }
            }

            if (failed > 0) {
                Timber.w("Could not delete %d old message(s) from the system database", failed)
            }

            if (removable.isNotEmpty()) {
                realm.executeTransaction {
                    removable.forEach { id ->
                        realm.where(Message::class.java)
                                .equalTo("id", id)
                                .findFirst()
                                ?.deleteFromRealm()
                    }
                }
            }
        }
    }
}
