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
package com.moez.QKSMS.receiver

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.moez.QKSMS.interactor.MarkFailed
import com.moez.QKSMS.interactor.MarkSent
import dagger.android.AndroidInjection
import timber.log.Timber
import javax.inject.Inject

class SmsSentReceiver : BroadcastReceiver() {

    companion object {
        private val partResults = HashMap<Long, Int>()
        private val failedMessages = HashSet<Long>()
    }

    @Inject lateinit var markSent: MarkSent
    @Inject lateinit var markFailed: MarkFailed

    override fun onReceive(context: Context, intent: Intent) {
        AndroidInjection.inject(this, context)

        val id = intent.getLongExtra("id", 0L)
        val part = intent.getIntExtra("part", 0)
        val parts = intent.getIntExtra("parts", 1)

        // Without this the send result was invisible in logcat: a message could be handed to
        // the radio and never report back, leaving no trace of why it stayed unsent.
        Timber.d("SMS result id=%s part=%s/%s resultCode=%s", id, part + 1, parts, resultCode)

        // Multipart SMS (S3): mark sent only once every part succeeded, and keep a failure
        // even if a later part reports success.
        val key = id
        val allPartsOk: Boolean
        synchronized(partResults) {
            if (resultCode != Activity.RESULT_OK) failedMessages.add(key)
            val done = (partResults[key] ?: 0) + 1
            if (done >= parts) partResults.remove(key) else partResults[key] = done
            allPartsOk = done >= parts && key !in failedMessages
            if (done >= parts) failedMessages.remove(key)
        }

        when {
            resultCode != Activity.RESULT_OK -> {
                val pendingResult = goAsync()
                markFailed.execute(MarkFailed.Params(id, resultCode)) { pendingResult.finish() }
            }

            allPartsOk -> {
                val pendingResult = goAsync()
                markSent.execute(id) { pendingResult.finish() }
            }
        }
    }

}
