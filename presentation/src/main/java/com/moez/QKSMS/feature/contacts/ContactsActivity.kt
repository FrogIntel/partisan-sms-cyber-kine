/*
 * Copyright (C) 2019 Moez Bhatti <moez.bhatti@gmail.com>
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
package com.moez.QKSMS.feature.contacts

import android.app.Activity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.core.view.isVisible
import androidx.lifecycle.ViewModelProviders
import com.jakewharton.rxbinding2.view.clicks
import com.jakewharton.rxbinding2.widget.editorActions
import com.jakewharton.rxbinding2.widget.textChanges
import com.moez.QKSMS.R
import com.moez.QKSMS.common.ViewModelFactory
import com.moez.QKSMS.common.base.QkThemedActivity
import com.moez.QKSMS.common.util.extensions.hideKeyboard
import com.moez.QKSMS.common.util.extensions.resolveThemeColor
import com.moez.QKSMS.common.util.extensions.setBackgroundTint
import com.moez.QKSMS.common.util.extensions.showKeyboard
import com.moez.QKSMS.common.widget.QkDialog
import com.moez.QKSMS.extensions.Optional
import com.moez.QKSMS.feature.compose.editing.ComposeItem
import com.moez.QKSMS.feature.compose.editing.ComposeItemAdapter
import com.moez.QKSMS.feature.compose.editing.PhoneNumberAction
import com.moez.QKSMS.feature.compose.editing.PhoneNumberPickerAdapter
import dagger.android.AndroidInjection
import io.reactivex.Observable
import io.reactivex.subjects.PublishSubject
import io.reactivex.subjects.Subject
import kotlinx.android.synthetic.main.contacts_activity.*
import javax.inject.Inject

class ContactsActivity : QkThemedActivity(), ContactsContract {

    companion object {
        const val SharingKey = "sharing"
        const val ChipsKey = "chips"
    }

    @Inject lateinit var contactsAdapter: ComposeItemAdapter
    @Inject lateinit var phoneNumberAdapter: PhoneNumberPickerAdapter
    @Inject lateinit var viewModelFactory: ViewModelFactory

    override val queryChangedIntent: Observable<CharSequence> by lazy { search.textChanges() }
    override val queryClearedIntent: Observable<*> by lazy { cancel.clicks() }
    override val queryEditorActionIntent: Observable<Int> by lazy { search.editorActions() }
    override val composeItemPressedIntent: Subject<ComposeItem> by lazy { contactsAdapter.clicks }
    override val composeItemLongPressedIntent: Subject<ComposeItem> by lazy { contactsAdapter.longClicks }
    override val phoneNumberSelectedIntent: Subject<Optional<Long>> by lazy { phoneNumberAdapter.selectedItemChanges }
    override val phoneNumberActionIntent: Subject<PhoneNumberAction> = PublishSubject.create()
    private val tabSelectedSubject: Subject<Boolean> = PublishSubject.create()
    override val tabSelectedIntent: Observable<Boolean> get() = tabSelectedSubject
    private val doneSubject: Subject<Unit> = PublishSubject.create()
    override val doneIntent: Observable<*> get() = doneSubject
    private val pickedRemovedSubject: Subject<String> = PublishSubject.create()
    override val pickedRemovedIntent: Observable<String> get() = pickedRemovedSubject
    private var pickedAddresses: Set<String> = emptySet()
    private lateinit var pickedBar: LinearLayout
    private lateinit var pickedList: LinearLayout
    private lateinit var pickedTitle: TextView
    private lateinit var doneButton: TextView
    private val zineUi by lazy { com.moez.QKSMS.common.widget.ZineUi(this, colors) }

    private val viewModel by lazy { ViewModelProviders.of(this, viewModelFactory)[ContactsViewModel::class.java] }

    private val phoneNumberDialog by lazy {
        QkDialog(this).apply {
            titleRes = R.string.compose_number_picker_title
            adapter = phoneNumberAdapter
            positiveButton = R.string.compose_number_picker_always
            positiveButtonListener = { phoneNumberActionIntent.onNext(PhoneNumberAction.ALWAYS) }
            negativeButton = R.string.compose_number_picker_once
            negativeButtonListener = { phoneNumberActionIntent.onNext(PhoneNumberAction.JUST_ONCE) }
            cancelListener = { phoneNumberActionIntent.onNext(PhoneNumberAction.CANCEL) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        AndroidInjection.inject(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.contacts_activity)
        showBackButton(true)
        viewModel.bindView(this)

        contacts.adapter = contactsAdapter
        setUpPickedBar()

        pickerTabContacts.setOnClickListener { tabSelectedSubject.onNext(false) }
        pickerTabMessages.setOnClickListener { tabSelectedSubject.onNext(true) }

        // These theme attributes don't apply themselves on API 21
        if (Build.VERSION.SDK_INT <= 22) {
            search.setBackgroundTint(resolveThemeColor(R.attr.bubbleColor))
        }
    }

    override fun render(state: ContactsState) {
        cancel.isVisible = state.query.length > 1

        contactsAdapter.showSnippets = state.messagesTab
        contactsAdapter.data = state.composeItems
        showPicked(state.picked)

        // Tabs styled like the inbox tab row: the selected one gets the accent plate
        val inactiveColor = colors.themePack().textPrimary
        listOf(pickerTabContacts to !state.messagesTab, pickerTabMessages to state.messagesTab).forEach { (tab, active) ->
            if (active) {
                zineUi.accentFill(tab)
            } else {
                tab.setBackgroundResource(0)
                tab.setTextColor(inactiveColor)
            }
        }

        if (state.selectedContact != null && !phoneNumberDialog.isShowing) {
            phoneNumberAdapter.data = state.selectedContact.numbers
            phoneNumberDialog.subtitle = state.selectedContact.name
            phoneNumberDialog.show()
        } else if (state.selectedContact == null && phoneNumberDialog.isShowing) {
            phoneNumberDialog.dismiss()
        }
    }

    /** List of ticked recipients at the top, with a DONE button. */
    private fun setUpPickedBar() {
        val parent = pickerTabs.parent as androidx.constraintlayout.widget.ConstraintLayout
        pickedList = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        pickedTitle = zineUi.text("", 13f, zineUi.spec.textSecondary)
        doneButton = zineUi.button("DONE") { doneSubject.onNext(Unit) }
        pickedBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(zineUi.dp(12), zineUi.dp(6), zineUi.dp(12), zineUi.dp(6))
            addView(LinearLayout(this@ContactsActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                addView(pickedTitle, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                addView(doneButton)
            })
            addView(HorizontalScrollView(this@ContactsActivity).apply {
                isHorizontalScrollBarEnabled = false
                addView(pickedList)
            })
        }
        val lp = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams(0, androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.WRAP_CONTENT).apply {
            topToBottom = pickerTabs.id
            startToStart = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID
            endToEnd = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID
        }
        pickedBar.id = View.generateViewId()
        parent.addView(pickedBar, lp)
        (contacts.layoutParams as androidx.constraintlayout.widget.ConstraintLayout.LayoutParams).topToBottom = pickedBar.id
        contacts.requestLayout()
    }

    private fun showPicked(picked: List<PickedRecipient>) {
        pickedAddresses = picked.map { it.address }.toSet()
        contactsAdapter.pickedAddresses = pickedAddresses
        contactsAdapter.pickedLookupKeys = picked.mapNotNull { it.lookupKey }.toSet()
        pickedBar.visibility = if (picked.isEmpty()) View.GONE else View.VISIBLE
        pickedTitle.text = picked.size.toString() + " selected. Tap a row to tick or untick it."
        pickedList.removeAllViews()
        picked.forEach { p ->
            pickedList.addView(zineUi.chip(p.label + "  ✕", true) { pickedRemovedSubject.onNext(p.address) }.apply {
                contentDescription = "Remove " + p.label
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { marginEnd = zineUi.dp(6); topMargin = zineUi.dp(6) })
        }
    }

    override fun clearQuery() {
        search.text = null
    }

    override fun openKeyboard() {
        search.postDelayed({
            search.showKeyboard()
        }, 200)
    }

    override fun finish(result: HashMap<String, String?>) {
        search.hideKeyboard()
        val intent = Intent().putExtra(ChipsKey, result)
        setResult(Activity.RESULT_OK, intent)
        finish()
    }

}
