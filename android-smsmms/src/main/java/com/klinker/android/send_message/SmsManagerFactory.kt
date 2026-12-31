package com.klinker.android.send_message

import android.os.Build
import android.telephony.SmsManager
import android.util.Log

object SmsManagerFactory {

    private const val TAG = "SmsManagerFactory"

    /**
     * Returns an SmsManager bound to [subscriptionId], falling back to the default one.
     *
     * The fallback used to be silent, which made dual-SIM failures impossible to diagnose:
     * a message would go out (or not) on whichever SIM the system considered default with
     * nothing in logcat. Now every fallback is logged.
     */
    fun createSmsManager(subscriptionId: Int): SmsManager {
        var manager: SmsManager? = null

        if (subscriptionId != -1 && Build.VERSION.SDK_INT >= 22) {
            try {
                manager = SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
            } catch (e: Exception) {
                Log.e(TAG, "Could not get SmsManager for subId $subscriptionId, using default", e)
            }
        } else {
            Log.w(TAG, "No valid subscriptionId ($subscriptionId), using default SmsManager")
        }

        return manager ?: SmsManager.getDefault()
    }
}
