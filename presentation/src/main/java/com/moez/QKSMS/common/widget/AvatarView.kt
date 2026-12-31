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
import android.widget.FrameLayout
import com.moez.QKSMS.R
import com.moez.QKSMS.common.Navigator
import com.moez.QKSMS.common.util.Colors
import com.moez.QKSMS.common.util.PortraitPicker
import com.moez.QKSMS.common.util.CustomPortraits
import com.moez.QKSMS.common.util.extensions.setBackgroundTint
import com.moez.QKSMS.common.util.extensions.setTint
import com.moez.QKSMS.injection.appComponent
import com.moez.QKSMS.model.Recipient
import com.moez.QKSMS.util.GlideApp
import kotlinx.android.synthetic.main.avatar_view.view.*
import javax.inject.Inject

class AvatarView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    @Inject lateinit var colors: Colors
    @Inject lateinit var navigator: Navigator

    private var lookupKey: String? = null
    private var fullName: String? = null
    private var photoUri: String? = null
    private var lastUpdated: Long? = null
    private var address: String? = null
    private var content: String? = null
    private var contactNumbers: List<String> = emptyList()
    private var groupPortrait: Int? = null
    private var pickerKeys: List<String> = emptyList()

    private val portraitListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) refreshPortrait()
        else post { refreshPortrait() }
    }
    private val demoListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null || key == "demoMode") post { refreshPortrait() }
    }

    var onBeforePortraitPicker: ((View) -> Boolean)? = null
    private var pickingEnabled = false
    private var pickerGroup = false
    private var pickerThread = 0L
    private var theme: Colors.Theme

    /** Drawable of a portrait number from [PortraitPicker]; 0 if it is missing. */
    private fun portraitDrawable(n: Int): Int =
            context.resources.getIdentifier(PortraitPicker.drawableName(n), "drawable", context.packageName)

    init {
        if (!isInEditMode) {
            appComponent.inject(this)
        }

        theme = colors.theme()

        View.inflate(context, R.layout.avatar_view, this)
        setBackgroundResource(R.drawable.circle)
        clipToOutline = true
    }

    /**
     * Use the [contact] information to display the avatar.
     */
    fun setRecipient(recipient: Recipient?) = setRecipient(recipient, null)

    /** As [setRecipient], also reading the latest message [content] to pick the kind of portrait. */
    fun setRecipient(recipient: Recipient?, content: String?) {
        this.content = content
        lookupKey = recipient?.contact?.lookupKey
        fullName = recipient?.contact?.name
        photoUri = recipient?.contact?.photoUri
        lastUpdated = recipient?.contact?.lastUpdate
        address = recipient?.address
        contactNumbers = recipient?.contact?.numbers?.map { it.address }.orEmpty()
        theme = colors.theme(recipient)
        updatePickerBinding()
        updateView()
    }

    fun setGroupPortrait(portrait: Int?) {
        groupPortrait = portrait
    }

    /** Let a tap on this avatar choose a portrait. Group threads store their own icon. */
    fun enablePortraitPicker(threadId: Long = 0) {
        pickingEnabled = true
        pickerGroup = threadId != 0L
        pickerThread = threadId
        updatePickerBinding()
    }

    fun disablePortraitPicker() {
        pickingEnabled = false
        updatePickerBinding()
    }

    private fun updatePickerBinding() {
        pickerKeys = if (pickingEnabled) CustomPortraits.keys(address, contactNumbers, if (pickerGroup) pickerThread else 0L) else emptyList()
        if (!isInEditMode && pickerKeys.isNotEmpty() && !CustomPortraits.isDemo(context)) {
            setOnClickListener { v ->
                if (onBeforePortraitPicker?.invoke(v) != true) PortraitChooser.show(context, pickerKeys)
            }
            contentDescription = "Choose profile icon"
        } else if (pickingEnabled || hasOnClickListeners()) {
            setOnClickListener(null)
            isClickable = false
            contentDescription = null
        }
    }

    private fun refreshPortrait() {
        updatePickerBinding()
        val parentGroup = parent?.parent as? GroupAvatarView
        if (parentGroup != null) parentGroup.refreshPortraits() else updateView()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!isInEditMode) {
            CustomPortraits.store(context).registerOnSharedPreferenceChangeListener(portraitListener)
            CustomPortraits.defaultPrefs(context).registerOnSharedPreferenceChangeListener(demoListener)
            val currentGroup = parent?.parent as? GroupAvatarView
            if (currentGroup == null) {
                updatePickerBinding()
                updateView()
            } else {
                currentGroup.refreshPortraits()
            }
        }
    }

    override fun onDetachedFromWindow() {
        if (!isInEditMode) {
            CustomPortraits.store(context).unregisterOnSharedPreferenceChangeListener(portraitListener)
            CustomPortraits.defaultPrefs(context).unregisterOnSharedPreferenceChangeListener(demoListener)
        }
        super.onDetachedFromWindow()
    }

    override fun onFinishInflate() {
        super.onFinishInflate()

        if (!isInEditMode) {
            updateView()
        }
    }

    private fun updateView() {
        val custom = if (isInEditMode || CustomPortraits.isDemo(context)) null
            else groupPortrait ?: if (address != null) CustomPortraits.forAddress(context, address, contactNumbers) else null
        val currentPhotoUri = if (custom != null) null else photoUri

        photo.setImageDrawable(null)
        if (currentPhotoUri != null) {
            background = null
            backgroundTintList = null
            initial.visibility = GONE
            icon.visibility = GONE
            portrait.visibility = GONE
            photo.visibility = VISIBLE
            GlideApp.with(photo)
                    .load(currentPhotoUri)
                    .into(photo)
        } else {
            // Cyber-Zine Pop: crisp untinted manga/zine circular avatar from sprite sheet
            background = null
            backgroundTintList = null
            initial.visibility = GONE
            icon.visibility = GONE
            photo.visibility = GONE
            portrait.clearColorFilter()
            portrait.imageTintList = null
            // Kind of sender (delivery, banking, finance, junk, people...) picks the portrait group,
            // and the name/address picks evenly within that group. Stable per sender.
            val chosen = portraitDrawable(custom ?: PortraitPicker.portraitFor(fullName, address, content = content))
            // A missing portrait (0) must not crash the row: fall back to the first portrait
            portrait.setImageResource(if (chosen != 0) chosen else portraitDrawable(1))
            portrait.visibility = VISIBLE
        }
    }
}
