package com.moez.QKSMS.util

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.preference.PreferenceManager
import android.telephony.TelephonyManager
import androidx.core.content.getSystemService
import timber.log.Timber

/**
 * Bridges [MmsDownloadPolicy] to the bundled MMS engine.
 *
 * `android-smsmms` decides whether to auto-download from a single `auto_download_mms`
 * boolean in the *default* SharedPreferences (NotificationTransaction.allowAutoDownload).
 * That module has its own dependency graph and cannot see this one, so rather than patch
 * vendored library code we keep that flag in sync with the user's policy.
 *
 * When the flag is false the library still persists the notification as STATE_UNSTARTED
 * and answers the MMSC with STATUS_DEFERRED, so the message is held for a manual
 * download instead of being dropped.
 */
object MmsAutoDownloadSync {

    /** Key read by android-smsmms. Do not rename without changing the library too. */
    const val AUTO_DOWNLOAD_KEY = "auto_download_mms"

    /** What the network looked like when the decision was made. */
    data class NetworkSnapshot(val isWifi: Boolean, val isMetered: Boolean, val isRoaming: Boolean)

    /**
     * Maps a policy decision onto the library's boolean.
     * Only an explicit DOWNLOAD allows the engine to spend data on its own.
     */
    fun autoDownloadFlag(decision: MmsDownloadPolicy.Decision): Boolean {
        return decision == MmsDownloadPolicy.Decision.DOWNLOAD
    }

    /**
     * Recomputes the flag for the current network and stores it.
     *
     * @return the decision that was applied, or null when connectivity could not be read.
     */
    fun apply(context: Context, policy: Int): MmsDownloadPolicy.Decision? {
        val snapshot = snapshot(context) ?: return null
        val decision = MmsDownloadPolicy.decide(
                policy = policy,
                isWifi = snapshot.isWifi,
                isMetered = snapshot.isMetered,
                isRoaming = snapshot.isRoaming
        )

        prefs(context).edit()
                .putBoolean(AUTO_DOWNLOAD_KEY, autoDownloadFlag(decision))
                .apply()

        Timber.v("MMS auto-download: policy=%d wifi=%b metered=%b roaming=%b -> %s",
                policy, snapshot.isWifi, snapshot.isMetered, snapshot.isRoaming, decision)

        return decision
    }

    fun prefs(context: Context): SharedPreferences {
        return PreferenceManager.getDefaultSharedPreferences(context)
    }

    /**
     * Reads the active network. Returns null when there is no active network at all,
     * in which case the caller should leave the flag alone rather than guess.
     */
    fun snapshot(context: Context): NetworkSnapshot? {
        val connectivity = context.getSystemService<ConnectivityManager>() ?: return null

        val capabilities: NetworkCapabilities? = if (Build.VERSION.SDK_INT >= 23) {
            val active = connectivity.activeNetwork ?: return null
            connectivity.getNetworkCapabilities(active)
        } else {
            null
        }

        val isRoaming = try {
            val telephony = context.getSystemService<TelephonyManager>()
            telephony?.isNetworkRoaming ?: false
        } catch (e: SecurityException) {
            // READ_PHONE_STATE is not granted; assume not roaming rather than block downloads.
            false
        }

        if (capabilities == null) {
            // Pre-23 (or no capabilities): fall back to the legacy type and treat
            // anything that is not Wi-Fi as potentially metered.
            @Suppress("DEPRECATION")
            val networkInfo = connectivity.activeNetworkInfo ?: return null
            @Suppress("DEPRECATION")
            val isWifi = networkInfo.type == ConnectivityManager.TYPE_WIFI
            @Suppress("DEPRECATION")
            val isMetered = connectivity.isActiveNetworkMetered
            return NetworkSnapshot(isWifi = isWifi, isMetered = isMetered, isRoaming = isRoaming)
        }

        val isWifi = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        // A Wi-Fi hotspot can still be metered, which is why the policy takes both flags.
        val isMetered = !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)

        return NetworkSnapshot(isWifi = isWifi, isMetered = isMetered, isRoaming = isRoaming)
    }
}