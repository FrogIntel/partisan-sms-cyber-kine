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
package com.moez.QKSMS.feature.changelog

import android.view.LayoutInflater
import androidx.appcompat.app.AlertDialog
import com.moez.QKSMS.BuildConfig
import com.moez.QKSMS.R
import com.moez.QKSMS.common.widget.ZineDialogStyle
import com.moez.QKSMS.feature.main.MainActivity
import com.moez.QKSMS.manager.ChangelogManager
import io.reactivex.subjects.PublishSubject
import io.reactivex.subjects.Subject
import kotlinx.android.synthetic.main.changelog_dialog.view.*

class ChangelogDialog(activity: MainActivity) {

    val moreClicks: Subject<Unit> = PublishSubject.create()

    private val dialog: AlertDialog
    private val layout: android.view.View = LayoutInflater.from(activity).inflate(R.layout.changelog_dialog, null)
    private val scroll: android.view.View = layout.findViewById(R.id.changelogScroll)
    private val reveal: android.widget.TextView = layout.findViewById(R.id.changelogReveal)

    /** The popup follows the theme, so its ink is chosen from the paper it sits on. */
    private val ink: Int get() = ZineDialogStyle.inkOn(ZineDialogStyle.paper())

    init {
        dialog = AlertDialog.Builder(activity)
                .setCancelable(true)
                .setView(layout)
                .create()

        layout.version.text = activity.getString(R.string.changelog_version, BuildConfig.VERSION_NAME)
        layout.changelogIntro.text = activity.getString(R.string.changelog_intro, BuildConfig.VERSION_NAME)
        layout.dismiss.setOnClickListener { dialog.dismiss() }
        reveal.setOnClickListener { setRevealed(scroll.visibility != android.view.View.VISIBLE) }
    }

    private fun setRevealed(show: Boolean) {
        scroll.visibility = if (show) android.view.View.VISIBLE else android.view.View.GONE
        scroll.scrollTo(0, 0)
        reveal.setText(if (show) R.string.changelog_hide else R.string.changelog_reveal)
    }

    fun show(changelog: ChangelogManager.CumulativeChangelog) {
        // Each showing starts with the list hidden behind the short message
        setRevealed(false)
        val ink = ink
        listOf(layout.version, layout.changelogIntro, reveal).forEach { it.setTextColor(ink) }
        run {
            val list = layout.changelogList
            list.removeAllViews()
            val ctx = list.context
            fun add(text: String, header: Boolean) {
                val tv = com.moez.QKSMS.common.widget.QkTextView(ctx)
                tv.text = text
                tv.setTextColor(ink)
                tv.textSize = if (header) 15f else 16f
                val pad = (4 * ctx.resources.displayMetrics.density).toInt()
                if (header) {
                    tv.setTypeface(tv.typeface, android.graphics.Typeface.BOLD)
                    tv.setPadding(0, pad * 2, 0, pad)
                } else {
                    tv.setPadding(pad, pad / 2, 0, pad / 2)
                }
                list.addView(tv, android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams.WRAP_CONTENT))
            }
            fun section(title: Int, items: List<String>) {
                if (items.isEmpty()) return
                add(ctx.getString(title).uppercase(), true)
                items.distinct().forEach { add("•  $it", false) }
            }
            section(R.string.changelog_added, changelog.added)
            section(R.string.changelog_improved, changelog.improved)
            section(R.string.changelog_fixed, changelog.fixed)
            if (list.childCount == 0) add(ctx.getString(R.string.changelog_version, BuildConfig.VERSION_NAME), false)
        }
        dialog.show()
    }

}
