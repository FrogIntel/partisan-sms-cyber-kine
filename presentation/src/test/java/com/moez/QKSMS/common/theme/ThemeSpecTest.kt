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
package com.moez.QKSMS.common.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeSpecTest {

    @Test
    fun `catalogue has at least 8 packs`() {
        assertTrue(ThemePacks.all.size >= 8)
    }

    @Test
    fun `pack ids are unique`() {
        val ids = ThemePacks.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun `zine and midnight navy are in the catalogue`() {
        assertNotNull(ThemePacks.byId("zine"))
        assertNotNull(ThemePacks.byId("midnight_navy"))
        assertEquals(ThemePacks.ZINE, ThemePacks.byId("zine"))
    }

    @Test
    fun `body text is readable on every pack background`() {
        ThemePacks.all.forEach { pack ->
            val ratio = contrastRatio(pack.textPrimary, pack.background)
            assertTrue("${pack.id} text on background is $ratio", ratio >= 4.5)
        }
    }

    @Test
    fun `secondary text is readable on every pack background`() {
        ThemePacks.all.forEach { pack ->
            val ratio = contrastRatio(pack.textSecondary, pack.background)
            assertTrue("${pack.id} secondary text is $ratio", ratio >= 3.0)
        }
    }

    @Test
    fun `bubble text is readable on its own bubble`() {
        ThemePacks.all.forEach { pack ->
            val inRatio = contrastRatio(pack.onBubbleIn, pack.bubbleIn)
            val outRatio = contrastRatio(pack.onBubbleOut, pack.bubbleOut)
            assertTrue("${pack.id} in-bubble is $inRatio", inRatio >= 4.5)
            assertTrue("${pack.id} out-bubble is $outRatio", outRatio >= 4.5)
        }
    }

    @Test
    fun `accent text is readable on the accent`() {
        ThemePacks.all.forEach { pack ->
            val ratio = contrastRatio(pack.onAccent, pack.accent)
            assertTrue("${pack.id} onAccent is $ratio", ratio >= 4.5)
        }
    }

    @Test
    fun `legacy accent setting maps to the nearest pack`() {
        assertEquals(ThemePacks.ZINE, ThemePacks.closest(ThemePacks.ZINE.accent))
        assertEquals(ThemePacks.ZINE, ThemePacks.closest(0xFFC6F02B.toInt() or 0x000000))
        // An arbitrary colour still resolves to something
        assertNotNull(ThemePacks.closest(0xFF123456.toInt()))
    }

    @Test
    fun `near-white swatches give a light theme`() {
        listOf(0xFFFFEBEE, 0xFFE8F5E9, 0xFFFFFFFF, 0xFFE3F2FD).forEach { accent ->
            assertTrue(!ThemePacks.closest(accent.toInt()).dark)
        }
        // Bright but saturated accents keep their dark packs
        assertTrue(ThemePacks.closest(0xFF00E5FF.toInt()).dark)
    }

    @Test
    fun `dark packs use a dark background`() {
        ThemePacks.all.filter { it.dark }.forEach { pack ->
            assertTrue("${pack.id} should be dark", contrastRatio(pack.background, 0xFF000000.toInt()) < 2.0)
        }
    }

    @Test
    fun `light packs use a light background`() {
        ThemePacks.all.filter { !it.dark }.forEach { pack ->
            assertTrue("${pack.id} should be light", contrastRatio(pack.background, 0xFFFFFFFF.toInt()) < 2.0)
        }
    }

}
