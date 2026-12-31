package com.moez.QKSMS.feature.tools

import com.moez.QKSMS.repository.RestoreKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class RestoreKeyTest {
    private val key = RestoreKey.of("+44 7700 900123", 1000L, 1, "hello")

    @Test fun sameMessageMatches() = assertEquals(key, RestoreKey.of("+447700900123", 1000L, 1, "hello"))

    @Test fun missingTextMatchesEmpty() = assertEquals(RestoreKey.of(null, 1L, 1, null), RestoreKey.of("", 1L, 1, ""))

    @Test fun anyOtherFieldDiffers() {
        assertNotEquals(key, RestoreKey.of("+447700900124", 1000L, 1, "hello"))
        assertNotEquals(key, RestoreKey.of("+447700900123", 1001L, 1, "hello"))
        assertNotEquals(key, RestoreKey.of("+447700900123", 1000L, 2, "hello"))
        assertNotEquals(key, RestoreKey.of("+447700900123", 1000L, 1, "hello!"))
    }
}
