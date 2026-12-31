package com.moez.QKSMS.common.util

import org.junit.Assert.*
import org.junit.Test

class CustomPortraitsTest {
    @Test fun sameNumberMatchesAcrossFormats() {
        val a = CustomPortraits.addressKey("07700 900123")
        val b = CustomPortraits.addressKey("+44 7700-900-123")
        assertTrue(CustomPortraits.sameAddress(a, b))
        assertEquals(CustomPortraits.addressKey("DELIVERY"), CustomPortraits.addressKey(" delivery "))
    }

    @Test fun differentSendersAndThreadsStaySeparate() {
        assertFalse(CustomPortraits.sameAddress(CustomPortraits.addressKey("900123"), CustomPortraits.addressKey("+447700900123")))
        assertFalse(CustomPortraits.sameAddress(CustomPortraits.addressKey("07700900123"), CustomPortraits.addressKey("07700900124")))
        assertEquals(listOf("t:42"), CustomPortraits.keys("07700900123", threadId = 42))
        assertTrue(CustomPortraits.keys("").isEmpty())
    }

    @Test fun removedPortraitsAreUnavailable() {
        assertFalse(10 in PortraitPicker.ALL)
        assertFalse(21 in PortraitPicker.ALL)
        assertEquals(27, PortraitPicker.ALL.size)
    }
}
