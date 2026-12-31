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

/**
 * A complete description of how the app should look.
 *
 * Everything here is a plain token - no Android types - so a pack can be described
 * in one place, previewed without inflating a layout, and unit tested on the JVM.
 * The existing single-accent preference is just the [accent] of a pack.
 */
data class ThemeSpec(
        val id: String,
        val name: String,
        val accent: Int,
        val onAccent: Int,
        val background: Int,
        val surface: Int,
        val surfaceVariant: Int,
        val textPrimary: Int,
        val textSecondary: Int,
        val bubbleIn: Int,
        val bubbleOut: Int,
        val onBubbleIn: Int,
        val onBubbleOut: Int,
        val statusBar: Int,
        val navBar: Int,
        val cornerRadius: Float,
        val borderWidth: Float,
        val shadowOffset: Float,
        val dark: Boolean
) {

    /** The five colours a pack exposes for avatars and accents, in a stable order. */
    val palette: List<Int>
        get() = listOf(accent, bubbleOut, bubbleIn, surfaceVariant, textSecondary)

    /** True when the pack's own text colour would be unreadable on [color]. */
    fun needsDarkInk(color: Int): Boolean = contrastRatio(color, textPrimary) < MIN_CONTRAST

    /** [color] when it can be seen on this pack's background, otherwise the pack's own ink. */
    fun readable(color: Int): Int =
            if (contrastRatio(color, background) >= MIN_CONTRAST) color else textPrimary

    companion object {
        /** WCAG AA for large/UI text. Below this we flip the ink colour. */
        const val MIN_CONTRAST = 3.0
    }

}

/**
 * The built-in pack catalogue.
 *
 * All packs are plain data, so adding one is a single entry here. The zine pack
 * matches the P-SMS mockup; Midnight Navy matches the second mockup.
 */
object ThemePacks {

    val ZINE = ThemeSpec(
            id = "zine",
            name = "P-SMS Acid",
            accent = 0xFFC6F100.toInt(),
            onAccent = 0xFF000000.toInt(),
            background = 0xFF000000.toInt(),
            surface = 0xFF0D0D0D.toInt(),
            surfaceVariant = 0xFF1E1E1E.toInt(),
            textPrimary = 0xFFFFFFFF.toInt(),
            textSecondary = 0xFFBDBDBD.toInt(),
            bubbleIn = 0xFF0D0D0D.toInt(),
            bubbleOut = 0xFFC6F100.toInt(),
            onBubbleIn = 0xFFFFFFFF.toInt(),
            onBubbleOut = 0xFF000000.toInt(),
            statusBar = 0xFF000000.toInt(),
            navBar = 0xFF000000.toInt(),
            cornerRadius = 4f,
            borderWidth = 2f,
            shadowOffset = 3f,
            dark = true)

    val MIDNIGHT_NAVY = ThemeSpec(
            id = "midnight_navy",
            name = "Midnight Navy",
            accent = 0xFFC0392B.toInt(),
            onAccent = 0xFFFFFFFF.toInt(),
            background = 0xFF0D0F1A.toInt(),
            surface = 0xFF161A28.toInt(),
            surfaceVariant = 0xFF1F2438.toInt(),
            textPrimary = 0xFFFFFFFF.toInt(),
            textSecondary = 0xFF8A90A6.toInt(),
            bubbleIn = 0xFF1F2438.toInt(),
            bubbleOut = 0xFFC0392B.toInt(),
            onBubbleIn = 0xFFFFFFFF.toInt(),
            onBubbleOut = 0xFFFFFFFF.toInt(),
            statusBar = 0xFF0D0F1A.toInt(),
            navBar = 0xFF0D0F1A.toInt(),
            cornerRadius = 22f,
            borderWidth = 0f,
            shadowOffset = 0f,
            dark = true)

    val NEON_ARCADE = ThemeSpec(
            id = "neon_arcade",
            name = "Neon Arcade",
            accent = 0xFF00E5FF.toInt(),
            onAccent = 0xFF04121A.toInt(),
            background = 0xFF080B1F.toInt(),
            surface = 0xFF131A3D.toInt(),
            surfaceVariant = 0xFF1D2654.toInt(),
            textPrimary = 0xFFE8F7FF.toInt(),
            textSecondary = 0xFF8FA6D8.toInt(),
            bubbleIn = 0xFF1D2654.toInt(),
            bubbleOut = 0xFF00E5FF.toInt(),
            onBubbleIn = 0xFFE8F7FF.toInt(),
            onBubbleOut = 0xFF04121A.toInt(),
            statusBar = 0xFF080B1F.toInt(),
            navBar = 0xFF080B1F.toInt(),
            cornerRadius = 8f,
            borderWidth = 1f,
            shadowOffset = 0f,
            dark = true)

    val PAPER_TERMINAL = ThemeSpec(
            id = "paper_terminal",
            name = "Paper Terminal",
            accent = 0xFF2E7D32.toInt(),
            onAccent = 0xFFFFFFFF.toInt(),
            background = 0xFFF4F1E8.toInt(),
            surface = 0xFFFFFDF6.toInt(),
            surfaceVariant = 0xFFE8E3D5.toInt(),
            textPrimary = 0xFF1C1C1C.toInt(),
            textSecondary = 0xFF5C5C5C.toInt(),
            bubbleIn = 0xFFE8E3D5.toInt(),
            bubbleOut = 0xFFD8EFD9.toInt(),
            onBubbleIn = 0xFF1C1C1C.toInt(),
            onBubbleOut = 0xFF12240F.toInt(),
            statusBar = 0xFFF4F1E8.toInt(),
            navBar = 0xFFF4F1E8.toInt(),
            cornerRadius = 2f,
            borderWidth = 1f,
            shadowOffset = 0f,
            dark = false)

    val VAPORWAVE = ThemeSpec(
            id = "vaporwave",
            name = "Vaporwave",
            accent = 0xFFFF6EC7.toInt(),
            onAccent = 0xFF1A0B2E.toInt(),
            background = 0xFF1A0B2E.toInt(),
            surface = 0xFF2B1147.toInt(),
            surfaceVariant = 0xFF3C1A63.toInt(),
            textPrimary = 0xFFFFF0FB.toInt(),
            textSecondary = 0xFFB79BD6.toInt(),
            bubbleIn = 0xFF3C1A63.toInt(),
            bubbleOut = 0xFFFF6EC7.toInt(),
            onBubbleIn = 0xFFFFF0FB.toInt(),
            onBubbleOut = 0xFF1A0B2E.toInt(),
            statusBar = 0xFF1A0B2E.toInt(),
            navBar = 0xFF1A0B2E.toInt(),
            cornerRadius = 16f,
            borderWidth = 0f,
            shadowOffset = 0f,
            dark = true)

    val SUNSET = ThemeSpec(
            id = "sunset",
            name = "Sunset",
            accent = 0xFFFF8A3D.toInt(),
            onAccent = 0xFF2B1204.toInt(),
            background = 0xFF201210.toInt(),
            surface = 0xFF2E1A17.toInt(),
            surfaceVariant = 0xFF3E2420.toInt(),
            textPrimary = 0xFFFFF3EC.toInt(),
            textSecondary = 0xFFD3A695.toInt(),
            bubbleIn = 0xFF3E2420.toInt(),
            bubbleOut = 0xFFFF8A3D.toInt(),
            onBubbleIn = 0xFFFFF3EC.toInt(),
            onBubbleOut = 0xFF2B1204.toInt(),
            statusBar = 0xFF201210.toInt(),
            navBar = 0xFF201210.toInt(),
            cornerRadius = 18f,
            borderWidth = 0f,
            shadowOffset = 0f,
            dark = true)

    val FOREST = ThemeSpec(
            id = "forest",
            name = "Forest",
            accent = 0xFF4CAF50.toInt(),
            onAccent = 0xFF06210A.toInt(),
            background = 0xFF0E1B12.toInt(),
            surface = 0xFF16281C.toInt(),
            surfaceVariant = 0xFF1F3527.toInt(),
            textPrimary = 0xFFEAF5EC.toInt(),
            textSecondary = 0xFF9AB5A3.toInt(),
            bubbleIn = 0xFF1F3527.toInt(),
            bubbleOut = 0xFF4CAF50.toInt(),
            onBubbleIn = 0xFFEAF5EC.toInt(),
            onBubbleOut = 0xFF06210A.toInt(),
            statusBar = 0xFF0E1B12.toInt(),
            navBar = 0xFF0E1B12.toInt(),
            cornerRadius = 14f,
            borderWidth = 0f,
            shadowOffset = 0f,
            dark = true)

    val BUBBLEGUM = ThemeSpec(
            id = "bubblegum",
            name = "Bubblegum",
            accent = 0xFFD81B60.toInt(),
            onAccent = 0xFFFFFFFF.toInt(),
            background = 0xFFFFF5FA.toInt(),
            surface = 0xFFFFFFFF.toInt(),
            surfaceVariant = 0xFFFCE4EF.toInt(),
            textPrimary = 0xFF2A0A18.toInt(),
            textSecondary = 0xFF8A5B70.toInt(),
            bubbleIn = 0xFFFCE4EF.toInt(),
            bubbleOut = 0xFFFFC1DD.toInt(),
            onBubbleIn = 0xFF2A0A18.toInt(),
            onBubbleOut = 0xFF2A0A18.toInt(),
            statusBar = 0xFFFFF5FA.toInt(),
            navBar = 0xFFFFF5FA.toInt(),
            cornerRadius = 20f,
            borderWidth = 0f,
            shadowOffset = 0f,
            dark = false)

    val MONOCHROME = ThemeSpec(
            id = "monochrome",
            name = "Monochrome",
            accent = 0xFF424242.toInt(),
            onAccent = 0xFFFFFFFF.toInt(),
            background = 0xFF000000.toInt(),
            surface = 0xFF121212.toInt(),
            surfaceVariant = 0xFF1E1E1E.toInt(),
            textPrimary = 0xFFEDEDED.toInt(),
            textSecondary = 0xFF9E9E9E.toInt(),
            bubbleIn = 0xFF1E1E1E.toInt(),
            bubbleOut = 0xFF424242.toInt(),
            onBubbleIn = 0xFFEDEDED.toInt(),
            onBubbleOut = 0xFFEDEDED.toInt(),
            statusBar = 0xFF000000.toInt(),
            navBar = 0xFF000000.toInt(),
            cornerRadius = 6f,
            borderWidth = 0f,
            shadowOffset = 0f,
            dark = true)

    /** Every pack, in the order the picker shows them. */
    val all: List<ThemeSpec> = listOf(
            ZINE, MIDNIGHT_NAVY, NEON_ARCADE, PAPER_TERMINAL,
            VAPORWAVE, SUNSET, FOREST, BUBBLEGUM, MONOCHROME)

    fun byId(id: String): ThemeSpec? = all.find { it.id == id }

    /**
     * Picks the pack that best matches an arbitrary accent colour, which is what the
     * old single-colour preference stores. Returns the closest pack, never null.
     */
    fun closest(accent: Int): ThemeSpec {
        // Near-white swatches are what users mean by a light theme; without this they landed
        // on whichever dark pack had the brightest accent.
        val pale = minOf((accent shr 16) and 0xFF, (accent shr 8) and 0xFF, accent and 0xFF) >= 0xB0
        val candidates = if (pale) all.filter { !it.dark } else all
        return candidates.minByOrNull { colorDistance(it.accent, accent) }!!
    }

}

/** Squared RGB distance between two colours. */
fun colorDistance(a: Int, b: Int): Int {
    val dr = ((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)
    val dg = ((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)
    val db = (a and 0xFF) - (b and 0xFF)
    return dr * dr + dg * dg + db * db
}

/**
 * WCAG contrast ratio between two opaque colours, from 1.0 to 21.0.
 */
fun contrastRatio(a: Int, b: Int): Double {
    val la = relativeLuminance(a)
    val lb = relativeLuminance(b)
    val lighter = maxOf(la, lb)
    val darker = minOf(la, lb)
    return (lighter + 0.05) / (darker + 0.05)
}

private fun relativeLuminance(color: Int): Double {
    fun channel(c: Int): Double {
        val s = c / 255.0
        return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4)
    }
    val r = channel((color shr 16) and 0xFF)
    val g = channel((color shr 8) and 0xFF)
    val b = channel(color and 0xFF)
    return 0.2126 * r + 0.7152 * g + 0.0722 * b
}
