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
package com.moez.QKSMS.feature.settings.about

import android.view.View
import com.jakewharton.rxbinding2.view.clicks
import com.moez.QKSMS.BuildConfig
import com.moez.QKSMS.R
import com.moez.QKSMS.common.base.QkController
import com.moez.QKSMS.common.widget.PreferenceView
import com.moez.QKSMS.injection.appComponent
import io.reactivex.Observable
import kotlinx.android.synthetic.main.about_controller.*
import javax.inject.Inject

class AboutController : QkController<AboutView, Unit, AboutPresenter>(), AboutView {

    @Inject override lateinit var presenter: AboutPresenter

    init {
        appComponent.inject(this)
        layoutRes = R.layout.about_controller
    }

    override fun onViewCreated() {
        version.summary = "P-SMS " + BuildConfig.VERSION_NAME + " (build " + BuildConfig.VERSION_CODE + ")"
    }

    override fun onAttach(view: View) {
        super.onAttach(view)
        presenter.bindIntents(this)
        setTitle(R.string.about_title)
        showBackButton(true)
    }

    override fun preferenceClicks(): Observable<PreferenceView> = (0 until preferences.childCount)
            .map { index -> preferences.getChildAt(index) }
            .mapNotNull { view -> view as? PreferenceView }
            .map { preference -> preference.clicks().map { preference } }
            .let { preferences -> Observable.merge(preferences) }

    override fun render(state: Unit) {
        // No special rendering required
    }


    /** Full changelog of every build, shown inside the app in the current pack's colours. */
    override fun showFullChangelog() {
        val activity = activity ?: return
        val entries = try {
            org.json.JSONArray(activity.assets.open("changelog.json").bufferedReader().use { it.readText() })
        } catch (e: Exception) {
            org.json.JSONArray()
        }
        val list = (0 until entries.length()).map { entries.getJSONObject(it) }
                .sortedByDescending { it.optString("versionCode").toIntOrNull() ?: 0 }
        val colors = (activity as com.moez.QKSMS.common.base.QkThemedActivity).colors
        val dark = colors.themePack().dark
        val paper = if (dark) 0xFF141414.toInt() else 0xFFFFFDF6.toInt()
        val ink = if (dark) 0xFFF2F0E6.toInt() else 0xFF1C1C1C.toInt()
        val accent = colors.theme().theme
        val d = resources!!.displayMetrics.density
        fun dp(n: Int) = (n * d).toInt()

        val column = android.widget.LinearLayout(activity).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(8))
            setBackgroundColor(paper)
        }
        fun line(text: String, header: Boolean) {
            column.addView(android.widget.TextView(activity).apply {
                this.text = text
                setTextColor(ink)
                textSize = if (header) 18f else 15f
                if (header) setTypeface(typeface, android.graphics.Typeface.BOLD)
                setPadding(0, dp(if (header) 12 else 2), 0, dp(2))
            })
        }
        for (entry in list) {
            line(entry.optString("versionName") + " (" + entry.optString("versionCode") + ")", true)
            for ((key, label) in listOf("added" to "Added", "improved" to "Improved", "fixed" to "Fixed")) {
                val items = entry.optJSONArray(key) ?: continue
                if (items.length() == 0) continue
                line(label, false)
                for (i in 0 until items.length()) line("•  " + items.getString(i), false)
            }
        }
        if (list.isEmpty()) line("No changelog entries", false)
        val scroll = android.widget.ScrollView(activity).apply {
            setBackgroundColor(paper)
            addView(column)
        }
        android.app.AlertDialog.Builder(activity)
                .setTitle("Changelog")
                .setView(scroll)
                .setPositiveButton(android.R.string.ok, null)
                .show()
    }
}