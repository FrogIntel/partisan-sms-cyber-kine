package com.moez.QKSMS.util

import android.content.Context
import android.content.Intent
import com.android.mms.transaction.TransactionService
import timber.log.Timber

/**
 * Asks the bundled MMS engine to fetch messages that were held back by
 * [MmsDownloadPolicy] (deferred because of a metered link, roaming, or a
 * "Wi-Fi only" / "never" setting).
 *
 * Uses ACTION_ENABLE_AUTO_RETRIEVE: the service rescans pending messages and starts a
 * retrieve transaction for them. That path deliberately does not consult the
 * auto-download flag, which is exactly what an explicit user action needs.
 */
object MmsDownloadTrigger {

    /**
     * Starts a retrieve for any pending MMS.
     *
     * @return true when the service was asked; false when the intent could not be built.
     */
    fun downloadPending(context: Context): Boolean {
        return try {
            val intent = Intent(context, TransactionService::class.java)
                    .setAction(TransactionService.ACTION_ENABLE_AUTO_RETRIEVE)
            context.startService(intent)
            Timber.v("Requested download of pending MMS")
            true
        } catch (e: Exception) {
            // A background-start restriction is the realistic failure here; the user can
            // retry from the notification or by reopening the thread.
            Timber.e(e, "Could not start the MMS transaction service")
            false
        }
    }
}