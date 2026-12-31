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
package com.moez.QKSMS.common.util

import android.content.Context
import android.graphics.Color
import androidx.core.graphics.ColorUtils
import androidx.core.content.res.getColorOrThrow
import com.moez.QKSMS.R
import com.moez.QKSMS.common.theme.ThemePacks
import com.moez.QKSMS.common.theme.ThemeSpec
import com.moez.QKSMS.common.util.extensions.getColorCompat
import com.moez.QKSMS.model.Recipient
import com.moez.QKSMS.util.PhoneNumberUtils
import com.moez.QKSMS.util.Preferences
import io.reactivex.Observable
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.absoluteValue

@Singleton
class Colors @Inject constructor(
    private val context: Context,
    private val phoneNumberUtils: PhoneNumberUtils,
    private val prefs: Preferences
) {

    data class Theme(val theme: Int, private val colors: Colors) {

        /** The full token set this theme resolves to, so views can read pack colours. */
        val pack: ThemeSpec by lazy { colors.packForAccent(theme) }

        val highlight by lazy { colors.highlightColorForTheme(theme) }
        val textPrimary by lazy { colors.textPrimaryOnThemeForColor(theme) }
        val textSecondary by lazy { colors.textSecondaryOnThemeForColor(theme) }
        val textTertiary by lazy { colors.textTertiaryOnThemeForColor(theme) }

        /** Incoming bubble fill: the pack's bubble colour, falling back to the accent. */
        val bubbleIn by lazy { pack.bubbleIn }
        val bubbleOut by lazy { pack.bubbleOut }
        val onBubbleIn by lazy { pack.onBubbleIn }
        val onBubbleOut by lazy { pack.onBubbleOut }

        /** Text colour that is readable on the bubble this message is drawn in. */
        fun bubbleTextColor(isMe: Boolean): Int = when (isMe) {
            true -> onBubbleOut
            false -> onBubbleIn
        }

    }

    /**
     * The active theme pack. When the user has explicitly chosen a pack we use it as-is;
     * otherwise (the legacy single-accent setting) we derive the closest pack from the
     * accent, so existing installs keep their colour and gain the full token set.
     */
    fun themePack(recipient: Recipient? = null): ThemeSpec {
        val id = prefs.themePack(recipient?.id ?: 0).get()
        return ThemePacks.byId(id) ?: ThemePacks.closest(theme(recipient).theme)
    }

    fun themePackObservable(recipient: Recipient? = null): Observable<ThemeSpec> {
        return Observable.combineLatest(
                prefs.themePack(recipient?.id ?: 0).asObservable(),
                themeObservable(recipient),
                { packId, theme -> ThemePacks.byId(packId) ?: ThemePacks.closest(theme.theme) })
    }

    /** Applies a pack globally (or to one recipient) by storing its id and its accent. */
    fun applyThemePack(pack: ThemeSpec, recipient: Recipient? = null) {
        val id = recipient?.id ?: 0
        prefs.themePack(id).set(pack.id)
        prefs.theme(id, pack.accent).set(pack.accent)
    }

    val materialColors: List<List<Int>> = listOf(
        R.array.material_red,
        R.array.material_pink,
        R.array.material_purple,
        R.array.material_deep_purple,
        R.array.material_indigo,
        R.array.material_blue,
        R.array.material_light_blue,
        R.array.material_cyan,
        R.array.material_teal,
        R.array.material_green,
        R.array.material_light_green,
        R.array.material_lime,
        R.array.material_yellow,
        R.array.material_amber,
        R.array.material_orange,
        R.array.material_deep_orange,
        R.array.material_brown,
        R.array.material_gray,
        R.array.material_blue_gray)
            .map { res -> context.resources.obtainTypedArray(res) }
            .map { typedArray -> (0 until typedArray.length()).map(typedArray::getColorOrThrow) }

    private val randomColors: List<Int> = context.resources.obtainTypedArray(R.array.random_colors)
            .let { typedArray -> (0 until typedArray.length()).map(typedArray::getColorOrThrow) }


    // Cache these values so they don't need to be recalculated

    fun theme(recipient: Recipient? = null): Theme {
        val pref = prefs.theme(recipient?.id ?: 0)
        val color = when {
            recipient == null || !prefs.autoColor.get() || pref.isSet -> pref.get()
            else -> generateColor(recipient)
        }
        return Theme(color, this)
    }

    fun themeObservable(recipient: Recipient? = null): Observable<Theme> {
        return when (recipient) {
            null -> prefs.theme().asObservable().map { color -> Theme(color, this) }
            else -> Observable.combineLatest(
                    prefs.theme().asObservable(),
                    prefs.autoColor.asObservable(),
                    prefs.theme(recipient.id).asObservable(),
                    { _, _, _ -> theme(recipient) }
            ).distinctUntilChanged { t -> t.theme }
        }
    }

    /**
     * Resolves the pack a theme colour belongs to. A [Colors.Theme] only carries the accent,
     * so if the accent matches a pack exactly we use that pack, otherwise the nearest one.
     */
    fun packForAccent(accent: Int): ThemeSpec =
            ThemePacks.all.find { it.accent == accent } ?: ThemePacks.closest(accent)

    fun highlightColorForTheme(theme: Int): Int = FloatArray(3)
            .apply { Color.colorToHSV(theme, this) }
            .let { hsv -> hsv.apply { set(2, 0.75f) } } // 75% value
            .let { hsv -> Color.HSVToColor(85, hsv) } // 33% alpha

    /** White text needs 3:1 against the colour behind it; anything paler gets dark text. */
    private fun needsDarkText(color: Int) =
            ColorUtils.calculateContrast(Color.WHITE, ColorUtils.setAlphaComponent(color, 255)) < 3.0

    fun textPrimaryOnThemeForColor(color: Int): Int = color
            .let { theme -> if (needsDarkText(theme)) R.color.inkOnAccent else R.color.textPrimaryDark }
            .let { res -> context.getColorCompat(res) }

    fun textSecondaryOnThemeForColor(color: Int): Int = color
            .let { theme -> if (needsDarkText(theme)) R.color.textSecondary else R.color.textSecondaryDark }
            .let { res -> context.getColorCompat(res) }

    fun textTertiaryOnThemeForColor(color: Int): Int = color
            .let { theme -> if (needsDarkText(theme)) R.color.textTertiary else R.color.textTertiaryDark }
            .let { res -> context.getColorCompat(res) }

    private fun generateColor(recipient: Recipient): Int {
        val index = recipient.address.hashCode().absoluteValue % randomColors.size
        return randomColors[index]
    }
}
