package com.moez.QKSMS.util

import com.moez.QKSMS.util.MmsDownloadPolicy.Decision
import org.junit.Assert.assertEquals
import org.junit.Test

class MmsDownloadPolicyTest {

    private fun decide(
            policy: Int,
            isWifi: Boolean = false,
            isMetered: Boolean = false,
            isRoaming: Boolean = false
    ) = MmsDownloadPolicy.decide(policy, isWifi, isMetered, isRoaming)

    @Test
    fun `always downloads on an unmetered mobile connection`() {
        assertEquals(
                Decision.DOWNLOAD,
                decide(Preferences.MMS_DOWNLOAD_ALWAYS, isWifi = false, isMetered = false))
    }

    @Test
    fun `always defers on a metered connection rather than spending data`() {
        assertEquals(
                Decision.DEFER,
                decide(Preferences.MMS_DOWNLOAD_ALWAYS, isWifi = false, isMetered = true))
    }

    @Test
    fun `wifi only downloads on unmetered wifi`() {
        assertEquals(
                Decision.DOWNLOAD,
                decide(Preferences.MMS_DOWNLOAD_WIFI_ONLY, isWifi = true, isMetered = false))
    }

    @Test
    fun `wifi only defers on mobile data`() {
        assertEquals(
                Decision.DEFER,
                decide(Preferences.MMS_DOWNLOAD_WIFI_ONLY, isWifi = false, isMetered = true))
    }

    @Test
    fun `wifi only defers on a metered hotspot`() {
        // The user asked for Wi-Fi, but a tethered hotspot bills them; do not spend it.
        assertEquals(
                Decision.DEFER,
                decide(Preferences.MMS_DOWNLOAD_WIFI_ONLY, isWifi = true, isMetered = true))
    }

    @Test
    fun `never is always manual, even on unmetered wifi`() {
        assertEquals(
                Decision.MANUAL,
                decide(Preferences.MMS_DOWNLOAD_NEVER, isWifi = true, isMetered = false))
    }

    @Test
    fun `roaming defers even when the policy is always and the link is unmetered`() {
        assertEquals(
                Decision.DEFER,
                decide(Preferences.MMS_DOWNLOAD_ALWAYS, isWifi = false, isMetered = false, isRoaming = true))
    }

    @Test
    fun `roaming still respects never`() {
        assertEquals(
                Decision.MANUAL,
                decide(Preferences.MMS_DOWNLOAD_NEVER, isWifi = true, isMetered = false, isRoaming = true))
    }

    @Test
    fun `an unknown policy value falls back to always behaviour`() {
        assertEquals(
                Decision.DOWNLOAD,
                decide(policy = 99, isWifi = false, isMetered = false))
    }
}