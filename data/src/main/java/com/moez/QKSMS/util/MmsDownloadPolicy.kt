package com.moez.QKSMS.util

/**
 * Decides whether an incoming MMS may be downloaded right now.
 *
 * Deliberately free of android.* dependencies: the caller passes in what it observed
 * from ConnectivityManager, so the rules can be unit tested on the JVM. The rules are
 * the whole point of the feature - a user on a metered connection who chose
 * "Wi-Fi only" must never have their data spent without asking.
 */
object MmsDownloadPolicy {

    /** What the caller should do with the message. */
    enum class Decision {
        /** Download immediately. */
        DOWNLOAD,

        /** Hold the message and offer a manual download action instead. */
        DEFER,

        /** Never auto-download; only an explicit user action downloads. */
        MANUAL
    }

    /**
     * @param policy one of Preferences.MMS_DOWNLOAD_ALWAYS / _WIFI_ONLY / _NEVER
     * @param isWifi true when the active network is Wi-Fi
     * @param isMetered true when the active network is metered (a hotspot can be Wi-Fi
     *        and metered at the same time, which is why this is separate from isWifi)
     * @param isRoaming true when the device is roaming
     */
    fun decide(
            policy: Int,
            isWifi: Boolean,
            isMetered: Boolean,
            isRoaming: Boolean
    ): Decision {
        // "Never" means never automatic, whatever the network is.
        if (policy == Preferences.MMS_DOWNLOAD_NEVER) return Decision.MANUAL

        // Roaming is always treated as expensive: ask rather than spend.
        if (isRoaming) return Decision.DEFER

        return when (policy) {
            Preferences.MMS_DOWNLOAD_WIFI_ONLY ->
                // A metered Wi-Fi hotspot is not the "free" network the user meant.
                if (isWifi && !isMetered) Decision.DOWNLOAD else Decision.DEFER

            else ->
                // "Always": still avoid spending data on a metered link without asking,
                // but a normal (unmetered) connection downloads straight away.
                if (isMetered) Decision.DEFER else Decision.DOWNLOAD
        }
    }
}