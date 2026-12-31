package com.moez.QKSMS.common.util

import android.content.Context
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.moez.QKSMS.R
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FontProvider @Inject constructor(context: Context) {

    private var bodyFont: Typeface? = null

    init {
        bodyFont = try {
            ResourcesCompat.getFont(context, R.font.zine_body)
        } catch (e: Exception) {
            Timber.w(e, "Failed to load bundled zine_body font")
            null
        }
    }

    fun getLato(callback: (Typeface) -> Unit) {
        bodyFont?.run(callback)
    }
}
