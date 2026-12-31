package com.moez.QKSMS.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.moez.QKSMS.common.util.ClipboardUtils

/** Alarm set when the app copies text: clears it if it is still the app's clip. */
class ClipboardClearReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ClipboardUtils.clearIfDue(context)
    }
}
