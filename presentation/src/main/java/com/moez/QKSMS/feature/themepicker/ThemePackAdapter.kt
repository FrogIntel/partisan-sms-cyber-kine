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
package com.moez.QKSMS.feature.themepicker

import android.content.Context
import android.view.LayoutInflater
import android.view.ViewGroup
import com.moez.QKSMS.R
import com.moez.QKSMS.common.base.QkAdapter
import com.moez.QKSMS.common.base.QkViewHolder
import com.moez.QKSMS.common.theme.ThemeSpec
import com.moez.QKSMS.common.util.extensions.setBackgroundTint
import com.moez.QKSMS.common.util.extensions.resolveThemeColor
import com.moez.QKSMS.common.util.extensions.setTint
import com.moez.QKSMS.common.util.extensions.setVisible
import com.moez.QKSMS.common.util.extensions.zineHaptic
import io.reactivex.subjects.PublishSubject
import io.reactivex.subjects.Subject
import kotlinx.android.synthetic.main.theme_pack_list_item.view.*
import javax.inject.Inject

/**
 * Horizontal carousel of the built-in theme packs.
 *
 * Each item is a tiny live preview drawn from the pack's own tokens (background, incoming
 * and outgoing bubble), so a pack can be judged before it is applied.
 */
class ThemePackAdapter @Inject constructor(
    private val context: Context
) : QkAdapter<ThemeSpec>() {

    /** Emits the pack id that was tapped. */
    val packSelected: Subject<String> = PublishSubject.create()

    /** The currently applied pack id, or "" when the accent is a custom colour. */
    var selectedPackId: String = ""
        set(value) {
            val oldPosition = data.indexOfFirst { it.id == field }
            val newPosition = data.indexOfFirst { it.id == value }

            field = value
            oldPosition.takeIf { it != -1 }?.let { notifyItemChanged(it) }
            newPosition.takeIf { it != -1 }?.let { notifyItemChanged(it) }
        }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): QkViewHolder {
        val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.theme_pack_list_item, parent, false)
        return QkViewHolder(view)
    }

    override fun onBindViewHolder(holder: QkViewHolder, position: Int) {
        val pack = getItem(position)
        val view = holder.itemView

        // Paint the pack's own background explicitly; a tint can be dropped on rebind/recycle
        view.preview.background = android.graphics.drawable.GradientDrawable().apply {
            setColor(pack.background)
            cornerRadius = 22f * view.resources.displayMetrics.density
            setStroke((1 * view.resources.displayMetrics.density).toInt(), pack.surfaceVariant)
        }
        view.preview.backgroundTintList = null
        view.bubbleIn.setBackgroundTint(pack.bubbleIn)
        view.bubbleOut.setBackgroundTint(pack.bubbleOut)

        view.name.text = pack.name
        view.name.setTextColor(view.context.resolveThemeColor(R.attr.zineInk))

        val selected = pack.id == selectedPackId
        view.check.setVisible(selected)
        view.check.setTint(pack.onBubbleOut)

        view.setOnClickListener {
            it.zineHaptic()
            packSelected.onNext(pack.id)
            // Every QkThemedActivity watches the active pack and repaints itself
        }
    }

}
