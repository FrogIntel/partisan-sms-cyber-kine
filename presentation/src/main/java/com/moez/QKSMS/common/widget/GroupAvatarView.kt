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
package com.moez.QKSMS.common.widget

import android.content.Context
import android.util.AttributeSet
import android.view.View
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import com.moez.QKSMS.R
import com.moez.QKSMS.common.util.extensions.getColorCompat
import com.moez.QKSMS.common.util.extensions.resolveThemeColor
import com.moez.QKSMS.common.util.extensions.setBackgroundTint
import com.moez.QKSMS.model.Recipient
import kotlinx.android.synthetic.main.group_avatar_view.view.*

class GroupAvatarView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : ConstraintLayout(context, attrs) {

    /** Latest message text of the conversation, used to match the portrait to the content. */
    var content: String? = null

    /** Thread of a group chat, whose own icon can be chosen as a whole. */
    private var groupThreadId: Long = 0

    var recipients: List<Recipient> = ArrayList()
        set(value) {
            field = value.sortedWith(compareByDescending { contact -> contact.contact?.lookupKey })
            updateView()
        }

    init {
        View.inflate(context, R.layout.group_avatar_view, this)
    }

    fun bindThread(threadId: Long, group: Boolean) {
        groupThreadId = if (group) threadId else 0L
    }

    fun refreshPortraits() {
        if (!isInEditMode && avatar1 != null && avatar2 != null) updateView()
    }

    fun enablePortraitPicker(row: View? = null, inSelection: () -> Boolean = { false }) {
        val targets = listOf(avatar1, avatar2)
        targets.forEach { avatar ->
            avatar.onBeforePortraitPicker = {
                if (inSelection()) {
                    row?.performClick()
                    true
                } else false
            }
            if (row != null) avatar.setOnLongClickListener { row.performLongClick() }
        }
        if (groupThreadId != 0L) {
            avatar1.enablePortraitPicker(groupThreadId)
            avatar2.enablePortraitPicker(groupThreadId)
            setOnClickListener {
                if (inSelection()) row?.performClick()
                else com.moez.QKSMS.common.util.CustomPortraits.keys(null, threadId = groupThreadId).let {
                    PortraitChooser.show(context, it)
                }
            }
        } else {
            targets.forEach { it.enablePortraitPicker() }
            setOnClickListener(null)
            isClickable = false
        }
        if (row != null) setOnLongClickListener { row.performLongClick() }
    }

    override fun onFinishInflate() {
        super.onFinishInflate()

        if (!isInEditMode) {
            updateView()
        }
    }

    private fun updateView() {
        avatar1Frame.setBackgroundTint(when (recipients.size > 1) {
            true -> context.resolveThemeColor(android.R.attr.windowBackground)
            false -> context.getColorCompat(android.R.color.transparent)
        })
        avatar1Frame.updateLayoutParams<LayoutParams> {
            matchConstraintPercentWidth = if (recipients.size > 1) 0.75f else 1.0f
        }
        val groupPortrait = if (isInEditMode) null else com.moez.QKSMS.common.util.CustomPortraits.forThread(context, groupThreadId)
        avatar1.setGroupPortrait(groupPortrait)
        avatar2.setGroupPortrait(null)
        avatar2.isVisible = recipients.size > 1 && groupPortrait == null
        if (groupPortrait != null) {
            avatar1Frame.updateLayoutParams<LayoutParams> { matchConstraintPercentWidth = 1f }
            avatar1Frame.setBackgroundTint(context.getColorCompat(android.R.color.transparent))
        }

        avatar1.setRecipient(recipients.getOrNull(0), content)
        avatar2.setRecipient(recipients.getOrNull(1), content)
    }

}
