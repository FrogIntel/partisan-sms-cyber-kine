package com.moez.QKSMS.util

import com.moez.QKSMS.util.MmsDownloadPolicy.Decision
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The library only understands a boolean, so this mapping is where a wrong answer would
 * quietly spend the user's data. Only an explicit DOWNLOAD may enable auto-download.
 */
class MmsAutoDownloadSyncTest {

    @Test
    fun `download decision enables the library flag`() {
        assertTrue(MmsAutoDownloadSync.autoDownloadFlag(Decision.DOWNLOAD))
    }

    @Test
    fun `defer decision disables the library flag`() {
        assertFalse(MmsAutoDownloadSync.autoDownloadFlag(Decision.DEFER))
    }

    @Test
    fun `manual decision disables the library flag`() {
        assertFalse(MmsAutoDownloadSync.autoDownloadFlag(Decision.MANUAL))
    }

    @Test
    fun `every decision is covered explicitly`() {
        // Guards against a new Decision being added without deciding its mapping.
        val allowed = Decision.values().filter { MmsAutoDownloadSync.autoDownloadFlag(it) }
        assertTrue(allowed == listOf(Decision.DOWNLOAD))
    }

    @Test
    fun `key matches the one the bundled engine reads`() {
        // NotificationTransaction.allowAutoDownload reads exactly this key.
        assertTrue(MmsAutoDownloadSync.AUTO_DOWNLOAD_KEY == "auto_download_mms")
    }
}