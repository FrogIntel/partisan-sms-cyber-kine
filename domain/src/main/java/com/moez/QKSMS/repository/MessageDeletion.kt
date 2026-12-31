package com.moez.QKSMS.repository

/**
 * Decision logic for deleting messages, kept free of Realm and ContentResolver so it
 * can be exercised by plain JVM unit tests.
 *
 * A message the user deletes always leaves the chat (as in upstream QKSMS and Partisan-SMS).
 * If its copy in the system SMS/MMS provider survives, the repository also remembers that
 * row as hidden, so the next sync cannot bring the message back.
 */
object MessageDeletion {

    /** What happened when we asked the system provider to delete a message. */
    enum class SystemDelete {
        /** The row is gone from the provider. */
        DELETED,
        /** The provider refused because we are not the default SMS app. */
        NOT_PERMITTED,
        /** The delete threw or otherwise did not take effect. */
        FAILED
    }

    /**
     * How much we care about a surviving system copy.
     *
     * [STRICT] is for user-initiated deletes: if the system copy survives, the message
     * would come straight back on the next sync, so we keep our row too.
     *
     * [RECLAIM] is for automatic age-based cleanup: when the provider refuses only
     * because we lack the default-SMS role, the message can never be removed from the
     * phone, so holding our copy forever would mean old MMS is never cleaned up. A real
     * failure still keeps the row.
     *
     * [HIDE] is for user-initiated deletes in a chat: our copy always goes, and any message
     * whose system row survived is reported in [Result.survived] so it can be hidden from
     * later syncs and the user can be told the truth about the system copy.
     */
    enum class Policy { STRICT, RECLAIM, HIDE }

    /** True when our local copy may be removed. */
    fun shouldDropLocalRow(result: SystemDelete, policy: Policy): Boolean = when (result) {
        SystemDelete.DELETED -> true
        SystemDelete.NOT_PERMITTED -> policy != Policy.STRICT
        SystemDelete.FAILED -> policy == Policy.HIDE
    }

    /** Messages split by whether their local copy may now be dropped. */
    data class Result<T>(
            val removed: List<T>,
            val failed: List<T>,
            /** Dropped locally, but the system provider still holds a copy. */
            val survived: List<T> = emptyList()
    ) {
        val succeeded: Boolean get() = failed.isEmpty()
    }

    /**
     * Deletes each message's system copy via [delete] and partitions the messages by
     * the outcome. [key] maps a message to the handle the deleter works on (a content
     * URI in production, anything comparable in tests).
     */
    fun <T, K> partition(
            messages: List<T>,
            key: (T) -> K,
            delete: (K) -> SystemDelete,
            policy: Policy
    ): Result<T> {
        val removed = ArrayList<T>(messages.size)
        val failed = ArrayList<T>()
        val survived = ArrayList<T>()

        messages.forEach { message ->
            val outcome = delete(key(message))
            if (shouldDropLocalRow(outcome, policy)) {
                removed += message
                if (outcome != SystemDelete.DELETED) survived += message
            } else {
                failed += message
            }
        }

        return Result(removed, failed, survived)
    }

    /**
     * Runs [attempts] until the row is gone, judging by the state of the provider and not
     * by the returned count alone.
     *
     * Android's ContentProvider returns 0 from delete(), without throwing, whenever the
     * caller lacks the WRITE_SMS app-op, even if it holds the SMS role. The provider can
     * also throw after the row was already removed (thread bookkeeping runs after the
     * delete, outside a transaction). [exists] settles both: true/false, or null if the
     * provider could not be asked.
     */
    fun deleteRow(attempts: List<() -> Int>, exists: () -> Boolean?): SystemDelete {
        var refused = false
        attempts.forEach { attempt ->
            try {
                if (attempt() > 0) return SystemDelete.DELETED
            } catch (e: SecurityException) {
                refused = true
            } catch (e: Exception) {
                // Judged by exists() below
            }
            if (exists() == false) return SystemDelete.DELETED
        }
        return if (refused) SystemDelete.NOT_PERMITTED else SystemDelete.FAILED
    }

    /** Stable key for a provider row, used to keep a surviving row out of later syncs. */
    fun rowKey(type: String, contentId: Long, body: String, date: Long): String =
            type + ":" + contentId + ":" + (if (type == "sms") body.hashCode().toLong() else date / 1000)
}
