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
package com.moez.QKSMS.manager

import android.content.Context
import com.moez.QKSMS.common.util.extensions.versionCode
import com.moez.QKSMS.util.Preferences
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import io.reactivex.Single
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.schedulers.Schedulers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import java.io.IOException
import javax.inject.Inject

class ChangelogManagerImpl @Inject constructor(
    private val context: Context,
    private val moshi: Moshi,
    private val prefs: Preferences
) : ChangelogManager {

    override fun didUpdate(): Boolean = prefs.changelogVersion.get() != context.versionCode

    override suspend fun getChangelog(): ChangelogManager.CumulativeChangelog {
        val listType = Types.newParameterizedType(List::class.java, Changeset::class.java)
        val adapter = moshi.adapter<List<Changeset>>(listType)

        return withContext(Dispatchers.IO) {
            val all = context.assets.open("changelog.json").bufferedReader().use { it.readText() }
                    .let(adapter::fromJson)
                    .orEmpty()
                    .sortedBy { changelog -> changelog.versionCode }
            val seen = prefs.changelogVersion.get()
            var changelogs = all.filter { changelog ->
                changelog.versionCode in seen.inc()..context.versionCode
            }
            // The dialog shown after updating to 4107 listed nothing (its list had no height), but it
            // was still marked as seen. Include 4107 again in the first dialog after that.
            if (seen == 4107) changelogs = all.filter { it.versionCode == 4107 } + changelogs
            // The 4108 dialog drew its notes in white ink on the cream box, so they could not be
            // seen. If that empty dialog was dismissed (seen == 4108), show 4107 and 4108 again.
            if (seen == 4108) changelogs = all.filter { it.versionCode in 4107..4108 } + changelogs
            // The 4109 dialog showed its notes washed out and hard to read. If it was dismissed
            // (seen == 4109), show the 4107 to 4109 entries again.
            if (seen == 4109) changelogs = all.filter { it.versionCode in 4107..4109 } + changelogs

            // 4111 and 4112 shipped without notes, so their dialog had nothing to show
            if (seen in 4111..4112) changelogs = all.filter { it.versionCode in 4111..seen } + changelogs
            // 4115 revision 1 was built before 4115 was added to changelog.json; always show current build notes if empty
            if (changelogs.isEmpty()) {
                changelogs = all.filter { it.versionCode == context.versionCode }
                        .ifEmpty { listOfNotNull(all.lastOrNull()) }
            }

            ChangelogManager.CumulativeChangelog(
                    added = changelogs.fold(listOf()) { acc, changelog -> acc + changelog.added.orEmpty()},
                    improved = changelogs.fold(listOf()) { acc, changelog -> acc + changelog.improved.orEmpty()},
                    fixed = changelogs.fold(listOf()) { acc, changelog -> acc + changelog.fixed.orEmpty()})
        }
    }

    override fun markChangelogSeen() {
        prefs.changelogVersion.set(context.versionCode)
    }

    @JsonClass(generateAdapter = true)
    data class Changeset(
        @Json(name = "added") val added: List<String>?,
        @Json(name = "improved") val improved: List<String>?,
        @Json(name = "fixed") val fixed: List<String>?,
        @Json(name = "versionName") val versionName: String,
        @Json(name = "versionCode") val versionCode: Int
    )

}
