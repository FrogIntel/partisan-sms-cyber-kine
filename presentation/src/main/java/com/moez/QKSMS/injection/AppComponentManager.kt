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
package com.moez.QKSMS.injection

import com.moez.QKSMS.common.QKApplication
import com.moez.QKSMS.common.util.Colors
import com.moez.QKSMS.util.Preferences

internal lateinit var appComponent: AppComponent
    private set

internal object AppComponentManager {

    fun init(application: QKApplication) {
        appComponent = DaggerAppComponent.builder()
                .appModule(AppModule(application))
                .build()
    }

    /**
     * True when the active theme pack is a light one.
     *
     * Activities need this in onCreate *before* super.onCreate(), because setTheme() has to
     * run before the window is created - but Dagger only injects the activity during
     * super.onCreate(). Reaching into the app component here is what makes the light theme
     * possible without reordering injection. Falls back to the dark theme if anything is
     * not ready yet, so a cold start can never crash.
     */
    fun isLightTheme(context: android.content.Context? = null): Boolean {
        // Read the stored pack id straight from SharedPreferences: this runs before Dagger
        // has injected the activity, and the component lookup could silently fail and fall
        // back to dark, leaving dark XML ink on top of a light pack (white-on-cream).
        if (context != null) {
            val id = android.preference.PreferenceManager.getDefaultSharedPreferences(context)
                    .getString("theme_pack", "") ?: ""
            com.moez.QKSMS.common.theme.ThemePacks.byId(id)?.let { return !it.dark }
        }
        return try {
            !appComponent.colors().themePack().dark
        } catch (e: Throwable) {
            false
        }
    }

}