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

import android.content.Context
import android.os.Environment
import android.provider.Telephony
import androidx.core.content.contentValuesOf
import com.moez.QKSMS.model.BackupFile
import com.moez.QKSMS.model.Message
import com.moez.QKSMS.model.Conversation
import com.moez.QKSMS.model.ScheduledMessage
import com.moez.QKSMS.model.BlockedNumber
import com.moez.QKSMS.compat.TelephonyCompat
import com.moez.QKSMS.util.Preferences
import com.moez.QKSMS.util.QkFileObserver
import com.moez.QKSMS.util.tryOrNull
import com.squareup.moshi.Moshi
import io.reactivex.Observable
import io.reactivex.schedulers.Schedulers
import io.reactivex.subjects.BehaviorSubject
import io.reactivex.subjects.Subject
import io.realm.Realm
import okio.buffer
import okio.source
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.concurrent.schedule

@Singleton
class BackupRepositoryImpl @Inject constructor(
    private val context: Context,
    private val moshi: Moshi,
    private val prefs: Preferences,
    private val syncRepo: SyncRepository,
    private val conversationRepo: ConversationRepository,
    private val scheduledRepo: ScheduledMessageRepository,
    private val blockingRepo: BlockingRepository,
    private val alarmManager: com.moez.QKSMS.manager.AlarmManager
) : BackupRepository {

    companion object {
        private val BACKUP_DIRECTORY = Environment.getExternalStorageDirectory().toString() + "/QKSMS/Backups"
    }

    data class Backup(
        val messageCount: Int = 0,
        val messages: List<BackupMessage> = listOf(),
        // Added in 4115 revision 4. Missing in older files, which only hold messages.
        val sections: List<String>? = null,
        val drafts: List<BackupDraft>? = null,
        val scheduled: List<BackupScheduled>? = null,
        val portraits: Map<String, Int>? = null,
        val settings: BackupSettings? = null,
        val blockedNumbers: List<String>? = null,
        val blockedThreads: List<BackupDraft>? = null,
        val conversations: List<BackupConversation>? = null
    )

    data class BackupConversation(
        val recipients: List<String> = listOf(),
        val archived: Boolean = false,
        val pinned: Boolean = false,
        val blocked: Boolean = false,
        val name: String = "",
        val threadPrefs: BackupSettings? = null,
        val recipientPrefs: Map<String, BackupSettings>? = null,
        val groupPortrait: Int? = null,
        val markedSpam: Boolean = false,
        val notSpam: Boolean = false
    )

    data class BackupDraft(val recipients: List<String> = listOf(), val text: String = "")

    data class BackupScheduled(
        val date: Long = 0,
        val subId: Int = -1,
        val recipients: List<String> = listOf(),
        val sendAsGroup: Boolean = true,
        val body: String = "",
        val attachments: List<String> = listOf()
    )

    data class BackupSettings(
        val booleans: Map<String, Boolean> = mapOf(),
        val ints: Map<String, Int> = mapOf(),
        val longs: Map<String, Long> = mapOf(),
        val floats: Map<String, Float> = mapOf(),
        val strings: Map<String, String> = mapOf(),
        val sets: Map<String, List<String>> = mapOf()
    )

    /**
     * Simpler version of [Backup] which allows us to read certain fields from the backup without
     * needing to parse the entire file
     */
    data class BackupMetadata(
        val messageCount: Int = 0
    )

    data class BackupMessage(
        val type: Int,
        val address: String,
        val date: Long,
        val dateSent: Long,
        val read: Boolean,
        val status: Int,
        val body: String,
        val protocol: Int,
        val serviceCenter: String?,
        val locked: Boolean,
        val subId: Int,
        // Addresses of the chat this message belongs to, so a group message goes back to its group
        val recipients: List<String>? = null,
        val mms: Boolean = false,
        val subject: String = ""
    )

    // Subjects to emit our progress events to
    private val backupProgress: Subject<BackupRepository.Progress> =
            BehaviorSubject.createDefault(BackupRepository.Progress.Idle())
    private val restoreProgress: Subject<BackupRepository.Progress> =
            BehaviorSubject.createDefault(BackupRepository.Progress.Idle())

    @Volatile private var stopFlag: Boolean = false

    override fun performBackup() = performBackup(RestoreMerge.ALL_SECTIONS)

    override fun performBackup(sections: Collection<String>) {
        // If a backup or restore is already running, don't do anything
        if (isBackupOrRestoreRunning()) return
        val chosen = sections.filter { it in RestoreMerge.ALL_SECTIONS }

        var messageCount = 0

        // Map all the messages into our object we'll use for the Json mapping
        val backupMessages = if (RestoreMerge.MESSAGES !in chosen) listOf() else Realm.getDefaultInstance().use { realm ->
            // Get the messages from realm
            val messages = realm.where(Message::class.java).sort("date").findAll().createSnapshot()
            messageCount = messages.size
            val recipientsByThread = realm.where(Conversation::class.java).findAll()
                    .associate { c -> c.id to c.recipients.map { it.address } }

            // Map the messages to the new format
            messages.mapIndexed { index, message ->
                // Update the progress
                backupProgress.onNext(BackupRepository.Progress.Running(messageCount, index))
                messageToBackupMessage(message).copy(
                        recipients = recipientsByThread[message.threadId]?.takeIf { it.isNotEmpty() }
                                ?: listOf(message.address))
            }
        }

        val drafts = if (RestoreMerge.DRAFTS !in chosen) null else Realm.getDefaultInstance().use { realm ->
            realm.where(Conversation::class.java).isNotEmpty("draft").findAll()
                    .map { BackupDraft(it.recipients.map { r -> r.address }, it.draft) }
                    .filter { it.recipients.isNotEmpty() }
        }
        val scheduled = if (RestoreMerge.SCHEDULED !in chosen) null else Realm.getDefaultInstance().use { realm ->
            realm.where(ScheduledMessage::class.java).findAll().map {
                BackupScheduled(it.date, it.subId, it.recipients.toList(), it.sendAsGroup, it.body, it.attachments.toList())
            }
        }
        val portraits = if (RestoreMerge.PORTRAITS !in chosen) null else portraitBackup()
        val conversations = if (RestoreMerge.CONVERSATIONS !in chosen) null else conversationBackup()
        val settings = if (RestoreMerge.SETTINGS !in chosen) null else readSettings()
        val blockedNumbers = if (RestoreMerge.BLOCKED !in chosen) null else Realm.getDefaultInstance().use { realm ->
            realm.where(BlockedNumber::class.java).findAll().map { it.address }
        }
        val blockedThreads = if (RestoreMerge.BLOCKED !in chosen) null else Realm.getDefaultInstance().use { realm ->
            realm.where(Conversation::class.java).equalTo("blocked", true).findAll()
                    .map { BackupDraft(it.recipients.map { r -> r.address }, "") }
                    .filter { it.recipients.isNotEmpty() }
        }

        // Update the status, and set the progress to be indeterminate since we can no longer calculate progress
        backupProgress.onNext(BackupRepository.Progress.Saving())

        // Convert the data to json
        val adapter = moshi.adapter(Backup::class.java).indent("\t")
        val json = adapter.toJson(Backup(messageCount, backupMessages, chosen, drafts, scheduled,
                portraits, settings, blockedNumbers, blockedThreads, conversations)).toByteArray()

        try {
            // Create the directory and file
            val dir = File(BACKUP_DIRECTORY).apply { mkdirs() }
            val timestamp = SimpleDateFormat("yyyyMMddHHmmss", Locale.getDefault()).format(System.currentTimeMillis())
            val file = File(dir, "backup-$timestamp.json")

            // Write the log to the file
            FileOutputStream(file, true).use { fileOutputStream -> fileOutputStream.write(json) }
        } catch (e: Exception) {
            Timber.w(e)
        }

        // Mark the task finished, and set it as Idle a second later
        backupProgress.onNext(BackupRepository.Progress.Finished())
        Timer().schedule(1000) { backupProgress.onNext(BackupRepository.Progress.Idle()) }
    }

    private fun messageToBackupMessage(message: Message): BackupMessage = BackupMessage(
            type = message.boxId,
            address = message.address,
            date = message.date,
            dateSent = message.dateSent,
            read = message.read,
            status = message.deliveryStatus,
            body = message.body,
            protocol = 0,
            serviceCenter = null,
            locked = message.locked,
            subId = message.subId,
            mms = message.isMms(),
            subject = message.subject
    )

    override fun getBackupProgress(): Observable<BackupRepository.Progress> = backupProgress

    override fun getBackups(): Observable<List<BackupFile>> = QkFileObserver(BACKUP_DIRECTORY).observable
            .map { File(BACKUP_DIRECTORY).listFiles() ?: arrayOf() }
            .subscribeOn(Schedulers.io())
            .observeOn(Schedulers.computation())
            .map { files ->
                files.mapNotNull { file ->
                    val adapter = moshi.adapter(BackupMetadata::class.java)
                    val backup = tryOrNull(false) {
                        file.source().buffer().use(adapter::fromJson)
                    } ?: return@mapNotNull null

                    val path = file.path
                    val date = file.lastModified()
                    val messages = backup.messageCount
                    val size = file.length()
                    BackupFile(path, date, messages, size)
                }
            }
            .map { files -> files.sortedByDescending { file -> file.date } }

    override fun performRestore(filePath: String) {
        // If a backupFile or restore is already running, don't do anything
        if (isBackupOrRestoreRunning()) return

        restoreProgress.onNext(BackupRepository.Progress.Parsing())

        val file = File(filePath)
        val backup = file.source().buffer().use { source ->
            moshi.adapter(Backup::class.java).fromJson(source)
        }

        val messageCount = backup?.messages?.size ?: 0
        var errorCount = 0
        val sections = RestoreMerge.sectionsInFile(backup?.sections)

        // Without the list of messages already on the phone a restore would duplicate them, so
        // don't write anything if it can't be read
        val existing = try {
            existingMessageKeys()
        } catch (e: Exception) {
            Timber.w(e)
            restoreProgress.onNext(BackupRepository.Progress.Idle())
            return
        }

        val existingThreads = existingThreadsByRecipients()

        if (RestoreMerge.MESSAGES in sections) backup?.messages?.forEachIndexed { index, message ->
            if (stopFlag) {
                stopFlag = false
                restoreProgress.onNext(BackupRepository.Progress.Idle())
                return
            }

            // Update the progress
            restoreProgress.onNext(BackupRepository.Progress.Running(messageCount, index))

            // Already on the phone (or earlier in this backup)
            val key = RestoreMerge.messageKey(message.address, message.date, message.type, message.body, false)
            if (key in existing) return@forEachIndexed

            try {
                val values = contentValuesOf(
                        Telephony.Sms.TYPE to message.type,
                        Telephony.Sms.ADDRESS to message.address,
                        Telephony.Sms.DATE to message.date,
                        Telephony.Sms.DATE_SENT to message.dateSent,
                        Telephony.Sms.READ to message.read,
                        Telephony.Sms.SEEN to 1,
                        Telephony.Sms.STATUS to message.status,
                        Telephony.Sms.BODY to message.body,
                        Telephony.Sms.PROTOCOL to message.protocol,
                        Telephony.Sms.SERVICE_CENTER to message.serviceCenter,
                        Telephony.Sms.LOCKED to message.locked
                )

                if (prefs.canUseSubId.get()) {
                    values.put(Telephony.Sms.SUBSCRIPTION_ID, message.subId)
                }

                // Merge into the chat that already exists for these recipients
                val recipients = message.recipients?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }
                        ?: listOf(message.address)
                val threadId = RestoreMerge.threadFor(recipients, existingThreads) { r ->
                    threadForRecipients(r) ?: 0L
                }
                if (threadId > 0) values.put(Telephony.Sms.THREAD_ID, threadId)

                if (context.contentResolver.insert(Telephony.Sms.CONTENT_URI, values) != null) existing += key
            } catch (e: Exception) {
                Timber.w(e)
                errorCount++
            }
        }

        if (errorCount > 0) {
            Timber.w(Exception("Failed to backup $errorCount/$messageCount messages"))
        }

        // Sync the messages
        restoreProgress.onNext(BackupRepository.Progress.Syncing())
        syncRepo.syncMessages()

        try {
            if (RestoreMerge.DRAFTS in sections) restoreDrafts(backup?.drafts.orEmpty())
            if (RestoreMerge.SCHEDULED in sections) restoreScheduled(backup?.scheduled.orEmpty())
            if (RestoreMerge.PORTRAITS in sections) restorePortraits(backup?.portraits.orEmpty())
            if (RestoreMerge.SETTINGS in sections) backup?.settings?.let(::writeSettings)
            if (RestoreMerge.BLOCKED in sections) restoreBlocked(backup?.blockedNumbers.orEmpty(), backup?.blockedThreads.orEmpty())
            if (RestoreMerge.CONVERSATIONS in sections) restoreConversations(backup?.conversations.orEmpty())
        } catch (e: Exception) {
            Timber.w(e)
        }

        // Mark the task finished, and set it as Idle a second later
        restoreProgress.onNext(BackupRepository.Progress.Finished())
        Timer().schedule(1000) { restoreProgress.onNext(BackupRepository.Progress.Idle()) }
    }

    /**
     * Keys of every message already on the phone. Backups are written from Realm and include MMS as
     * plain rows (their body is empty), so MMS are taken from Realm in the same form.
     */
    private fun existingMessageKeys(): MutableSet<RestoreMerge.MessageKey> {
        val keys = HashSet<RestoreMerge.MessageKey>()
        val projection = arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.DATE, Telephony.Sms.TYPE, Telephony.Sms.BODY)
        val cursor = context.contentResolver.query(Telephony.Sms.CONTENT_URI, projection, null, null, null)
                ?: throw IllegalStateException("Could not read existing messages")
        cursor.use {
            while (it.moveToNext()) {
                keys += RestoreMerge.messageKey(it.getString(0), it.getLong(1), it.getInt(2), it.getString(3), false)
            }
        }
        Realm.getDefaultInstance().use { realm ->
            realm.where(Message::class.java).equalTo("type", "mms").findAll().forEach { message ->
                keys += RestoreMerge.messageKey(message.address, message.date, message.boxId, message.body, false)
            }
        }
        return keys
    }

    /** Threads already on the phone, keyed by their recipient set. */
    private fun existingThreadsByRecipients(): Map<String, Long> =
            Realm.getDefaultInstance().use { realm ->
                realm.refresh()
                realm.where(Conversation::class.java).findAll()
                        .filter { it.recipients.isNotEmpty() }
                        .associate { RestoreMerge.threadKey(it.recipients.map { r -> r.address }) to it.id }
            }

    private fun threadForRecipients(recipients: List<String>): Long? {
        if (recipients.isEmpty()) return null
        val existing = conversationRepo.getThreadId(recipients)?.takeIf { it > 0 }
        return existing ?: tryOrNull { TelephonyCompat.getOrCreateThreadId(context, recipients.toSet()) }?.takeIf { it > 0 }
    }

    private fun restoreDrafts(drafts: List<BackupDraft>) {
        drafts.forEach { d ->
            val threadId = threadForRecipients(d.recipients) ?: return@forEach
            conversationRepo.getOrCreateConversation(threadId)
            val current = conversationRepo.getConversation(threadId)?.draft.orEmpty()
            // Never overwrite a draft the user is writing now
            if (current.isEmpty() && d.text.isNotEmpty()) conversationRepo.saveDraft(threadId, d.text)
        }
    }

    private fun restoreScheduled(items: List<BackupScheduled>) {
        if (items.isEmpty()) return
        val present = scheduledRepo.getScheduledMessages().map {
            Triple(it.date, RestoreMerge.threadKey(it.recipients), it.body)
        }.toHashSet()
        items.forEach { m ->
            val k = Triple(m.date, RestoreMerge.threadKey(m.recipients), m.body)
            if (!present.add(k)) return@forEach
            scheduledRepo.saveScheduledMessage(m.date, m.subId, m.recipients, m.sendAsGroup, m.body, m.attachments)
        }
        scheduledRepo.getScheduledMessages().filter { it.date > System.currentTimeMillis() }.forEach {
            alarmManager.setAlarm(it.date, alarmManager.getScheduledMessageIntent(it.id))
        }
    }

    private fun restorePortraits(portraits: Map<String, Int>) {
        if (portraits.isEmpty()) return
        val store = context.getSharedPreferences("custom_portraits", Context.MODE_PRIVATE)
        val edit = store.edit()
        // Keep choices already made on this phone
        portraits.forEach { (k, v) ->
            val key = when {
                k.startsWith("r:") -> threadForKey(k.removePrefix("r:"))?.let { "t:$it" } ?: return@forEach
                k.startsWith("t:") -> return@forEach
                else -> k
            }
            if (!store.contains(key)) edit.putInt(key, v)
        }
        edit.apply()
    }

    private fun defaultPrefs() = android.preference.PreferenceManager.getDefaultSharedPreferences(context)

    private fun readSettings(): BackupSettings {
        val b = HashMap<String, Boolean>(); val i = HashMap<String, Int>(); val l = HashMap<String, Long>()
        val f = HashMap<String, Float>(); val st = HashMap<String, String>(); val se = HashMap<String, List<String>>()
        defaultPrefs().all.forEach { (k, v) ->
            if (RestoreMerge.isSecretSetting(k) || k == "demoMode" || RestoreMerge.isPerChatSetting(k)) return@forEach
            when (v) {
                is Boolean -> b[k] = v
                is Int -> i[k] = v
                is Long -> l[k] = v
                is Float -> f[k] = v
                is String -> st[k] = v
                is Set<*> -> se[k] = v.map { it.toString() }
            }
        }
        return BackupSettings(b, i, l, f, st, se)
    }

    private fun writeSettings(s: BackupSettings) {
        val edit = defaultPrefs().edit()
        s.booleans.forEach { (k, v) -> if (!RestoreMerge.isSecretSetting(k) && k != "demoMode" && !RestoreMerge.isPerChatSetting(k)) edit.putBoolean(k, v) }
        s.ints.forEach { (k, v) -> if (!RestoreMerge.isSecretSetting(k) && !RestoreMerge.isPerChatSetting(k)) edit.putInt(k, v) }
        s.longs.forEach { (k, v) -> if (!RestoreMerge.isSecretSetting(k) && !RestoreMerge.isPerChatSetting(k)) edit.putLong(k, v) }
        s.floats.forEach { (k, v) -> if (!RestoreMerge.isSecretSetting(k) && !RestoreMerge.isPerChatSetting(k)) edit.putFloat(k, v) }
        s.strings.forEach { (k, v) -> if (!RestoreMerge.isSecretSetting(k) && !RestoreMerge.isPerChatSetting(k)) edit.putString(k, v) }
        s.sets.forEach { (k, v) -> if (!RestoreMerge.isSecretSetting(k) && !RestoreMerge.isPerChatSetting(k)) edit.putStringSet(k, v.toSet()) }
        edit.apply()
    }

    private fun restoreBlocked(numbers: List<String>, threads: List<BackupDraft>) {
        val blocked = blockingRepo.getBlockedNumbers().map { RestoreMerge.normalizeAddress(it.address) }.toHashSet()
        numbers.filter { blocked.add(RestoreMerge.normalizeAddress(it)) }.forEach { blockingRepo.blockNumber(it) }
        threads.forEach { t ->
            val threadId = conversationRepo.getThreadId(t.recipients) ?: return@forEach
            if (conversationRepo.getConversation(threadId)?.blocked != true) conversationRepo.markBlocked(listOf(threadId), Preferences.BLOCKING_MANAGER_QKSMS, null)
        }
    }

    private fun portraitStore() = context.getSharedPreferences("custom_portraits", Context.MODE_PRIVATE)

    private fun portraitBackup(): Map<String, Int> {
        val byThread = Realm.getDefaultInstance().use { realm ->
            realm.where(Conversation::class.java).findAll()
                    .associate { it.id to it.recipients.map { r -> r.address } }
        }
        val out = LinkedHashMap<String, Int>()
        portraitStore().all.forEach { (k, v) ->
            val n = v as? Int ?: return@forEach
            if (k.startsWith("t:")) {
                val recipients = byThread[k.removePrefix("t:").toLongOrNull()] ?: return@forEach
                if (recipients.isNotEmpty()) out[RestoreMerge.portraitThreadKey(recipients)] = n
            } else out[k] = n
        }
        return out
    }

    private fun threadForKey(key: String): Long? {
        if (key.isEmpty()) return null
        val found = Realm.getDefaultInstance().use { realm ->
            realm.refresh()
            realm.where(Conversation::class.java).findAll()
                    .firstOrNull { RestoreMerge.threadKey(it.recipients.map { r -> r.address }) == key }?.id
        }
        return found ?: threadForRecipients(key.split(","))
    }

    private fun conversationBackup(): List<BackupConversation> {
        val prefs = defaultPrefs().all
        val spam = (prefs["marked_spam_threads"] as? Set<*>)?.map { it.toString() }?.toSet() ?: emptySet()
        val notSpam = (prefs["not_spam_threads"] as? Set<*>)?.map { it.toString() }?.toSet() ?: emptySet()
        val portraits = portraitStore().all
        return Realm.getDefaultInstance().use { realm ->
            realm.where(Conversation::class.java).findAll().mapNotNull { c ->
                val recipients = c.recipients.map { it.address }
                if (recipients.isEmpty()) return@mapNotNull null
                val threadPrefs = HashMap<String, Any?>()
                prefs.forEach { (k, v) -> if (RestoreMerge.threadPrefId(k) == c.id) threadPrefs[k.removeSuffix(c.id.toString())] = v }
                val recipientPrefs = HashMap<String, BackupSettings>()
                c.recipients.forEach { r ->
                    val m = HashMap<String, Any?>()
                    prefs.forEach { (k, v) ->
                        if (RestoreMerge.recipientPrefId(k) == r.id) m[k.removeSuffix(r.id.toString())] = v
                    }
                    if (m.isNotEmpty()) recipientPrefs[RestoreMerge.normalizeAddress(r.address)] = typed(m)
                }
                BackupConversation(
                        recipients = recipients,
                        archived = c.archived,
                        pinned = c.pinned,
                        blocked = c.blocked,
                        name = c.name,
                        threadPrefs = typed(threadPrefs),
                        recipientPrefs = recipientPrefs,
                        groupPortrait = portraits["t:" + c.id] as? Int,
                        markedSpam = c.id.toString() in spam,
                        notSpam = c.id.toString() in notSpam
                )
            }
        }
    }

    private fun typed(values: Map<String, Any?>): BackupSettings {
        val b = HashMap<String, Boolean>(); val i = HashMap<String, Int>(); val l = HashMap<String, Long>()
        val f = HashMap<String, Float>(); val st = HashMap<String, String>(); val se = HashMap<String, List<String>>()
        values.forEach { (k, v) ->
            when (v) {
                is Boolean -> b[k] = v
                is Int -> i[k] = v
                is Long -> l[k] = v
                is Float -> f[k] = v
                is String -> st[k] = v
                is Set<*> -> se[k] = v.map { it.toString() }
            }
        }
        return BackupSettings(b, i, l, f, st, se)
    }

    private fun putTyped(edit: android.content.SharedPreferences.Editor, s: BackupSettings, rename: (String) -> String) {
        s.booleans.forEach { (k, v) -> if (!RestoreMerge.isSecretSetting(k)) edit.putBoolean(rename(k), v) }
        s.ints.forEach { (k, v) -> if (!RestoreMerge.isSecretSetting(k)) edit.putInt(rename(k), v) }
        s.longs.forEach { (k, v) -> if (!RestoreMerge.isSecretSetting(k)) edit.putLong(rename(k), v) }
        s.floats.forEach { (k, v) -> if (!RestoreMerge.isSecretSetting(k)) edit.putFloat(rename(k), v) }
        s.strings.forEach { (k, v) -> if (!RestoreMerge.isSecretSetting(k)) edit.putString(rename(k), v) }
        s.sets.forEach { (k, v) -> if (!RestoreMerge.isSecretSetting(k)) edit.putStringSet(rename(k), v.toSet()) }
    }

    private fun restoreConversations(items: List<BackupConversation>) {
        if (items.isEmpty()) return
        val prefs = defaultPrefs()
        val edit = prefs.edit()
        val spam = HashSet(prefs.getStringSet("marked_spam_threads", emptySet()) ?: emptySet())
        val notSpam = HashSet(prefs.getStringSet("not_spam_threads", emptySet()) ?: emptySet())
        val portraits = portraitStore()
        val portraitEdit = portraits.edit()
        items.forEach { item ->
            val threadId = threadForRecipients(item.recipients) ?: return@forEach
            val conversation = conversationRepo.getOrCreateConversation(threadId) ?: return@forEach
            if (item.archived && !conversation.archived) conversationRepo.markArchived(threadId)
            if (item.pinned && !conversation.pinned) conversationRepo.markPinned(threadId)
            if (item.blocked && !conversation.blocked) conversationRepo.markBlocked(listOf(threadId), Preferences.BLOCKING_MANAGER_QKSMS, null)
            if (item.name.isNotEmpty() && conversation.name.isEmpty()) conversationRepo.setConversationName(threadId, item.name)
            item.threadPrefs?.let { values -> putTyped(edit, values) { k -> k + threadId } }
            item.recipientPrefs?.forEach { (address, values) ->
                val recipient = conversation.recipients.firstOrNull { RestoreMerge.normalizeAddress(it.address) == address }
                        ?: conversation.recipients.takeIf { it.size == 1 }?.firstOrNull()
                if (recipient != null) putTyped(edit, values) { k -> k + recipient.id }
            }
            item.groupPortrait?.let { if (!portraits.contains("t:" + threadId)) portraitEdit.putInt("t:" + threadId, it) }
            if (item.markedSpam) spam += threadId.toString()
            if (item.notSpam) notSpam += threadId.toString()
        }
        edit.putStringSet("marked_spam_threads", spam).putStringSet("not_spam_threads", notSpam).apply()
        portraitEdit.apply()
    }

    override fun stopRestore() {
        stopFlag = true
    }

    override fun getRestoreProgress(): Observable<BackupRepository.Progress> = restoreProgress

    private fun isBackupOrRestoreRunning(): Boolean {
        return backupProgress.blockingFirst().running || restoreProgress.blockingFirst().running
    }

}