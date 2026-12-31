package com.moez.QKSMS.common.widget

import android.app.Activity
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.annotation.FontRes
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import com.moez.QKSMS.R
import com.moez.QKSMS.common.util.Colors
import com.moez.QKSMS.common.util.extensions.resolveThemeAttribute
import com.moez.QKSMS.common.util.extensions.setZinePressFeedback

/** Torn-paper building blocks for screens and popups that are laid out in code. */
class ZineUi(private val activity: Activity, private val colors: Colors) {

    val spec get() = colors.themePack()

    fun dp(value: Int) = (value * activity.resources.displayMetrics.density).toInt()

    fun text(value: CharSequence, size: Float = 15f, color: Int = spec.textPrimary,
             @FontRes font: Int = R.font.zine_body) = TextView(activity).apply {
        text = value
        textSize = size
        setTextColor(color)
        typeface = ResourcesCompat.getFont(activity, font)
    }

    fun heading(value: CharSequence) = text(value, 20f, font = R.font.zine_display).apply { letterSpacing = 0.04f }

    /** Torn accent slab, or an outlined paper slab when [primary] is false. */
    fun button(value: String, primary: Boolean = true, onClick: () -> Unit) =
            text(value, 17f, font = R.font.zine_display).apply {
                gravity = Gravity.CENTER
                letterSpacing = 0.04f
                if (primary) {
                    accentFill(this)
                } else {
                    setBackgroundResource(activity.resolveThemeAttribute(R.attr.czCardBox))
                }
                setPadding(dp(8), dp(10), dp(8), dp(10))
                minHeight = dp(48)
                isClickable = true
                isFocusable = true
                setOnClickListener { onClick() }
                setZinePressFeedback()
            }

    fun chip(value: String, active: Boolean, onClick: () -> Unit) =
            text(value, 12f, font = R.font.zine_label).apply {
                gravity = Gravity.CENTER
                letterSpacing = 0.05f
                styleChip(this, active)
                setPadding(dp(10), dp(9), dp(10), dp(9))
                setOnClickListener { onClick() }
                setZinePressFeedback()
            }

    /** Accent slab. An accent too close to the page colour also gets an ink outline, so it can't vanish. */
    fun accentFill(view: View) {
        val accent = colors.theme().theme
        if (ColorUtils.calculateContrast(accent, spec.background) < 1.5) {
            view.background = GradientDrawable().apply {
                setColor(accent)
                setStroke(dp(3), spec.textPrimary)
                cornerRadius = dp(2).toFloat()
            }
            view.backgroundTintList = null
        } else {
            view.setBackgroundResource(R.drawable.cz_9_slab_tintable)
            view.backgroundTintList = ColorStateList.valueOf(accent)
        }
        if (view is TextView) view.setTextColor(colors.theme().textPrimary)
    }

    fun styleChip(chip: TextView, active: Boolean) {
        if (active) {
            accentFill(chip)
        } else {
            // Explicit pack colours: surface fill, pack-ink border and text (>10:1 on every pack)
            chip.background = GradientDrawable().apply {
                setColor(spec.surface)
                setStroke(dp(2), spec.textPrimary)
                cornerRadius = dp(2).toFloat()
            }
            chip.backgroundTintList = null
            chip.setTextColor(spec.textPrimary)
        }
    }

    /** Square tick box; the state is drawn, so it stays visible on every pack. */
    fun tick(on: Boolean) = text(if (on) "✓" else "", 16f, font = R.font.zine_label).apply { styleTick(this, on) }

    fun styleTick(view: TextView, on: Boolean) {
        view.text = if (on) "✓" else ""
        view.gravity = Gravity.CENTER
        view.includeFontPadding = false
        view.setTextColor(colors.theme().textPrimary)
        view.background = GradientDrawable().apply {
            setColor(if (on) this@ZineUi.colors.theme().theme else spec.surface)
            setStroke(dp(2), spec.textPrimary)
        }
        view.layoutParams = LinearLayout.LayoutParams(dp(28), dp(28))
    }

    fun card(vararg views: View) = column(*views).apply {
        setBackgroundResource(activity.resolveThemeAttribute(R.attr.czCardBox))
        setPadding(dp(14), dp(12), dp(14), dp(12))
    }

    fun column(vararg views: View) = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        views.forEach { addView(it, block()) }
    }

    /** Lays views side by side with equal widths. */
    fun row(vararg views: View) = LinearLayout(activity).apply {
        orientation = LinearLayout.HORIZONTAL
        views.forEachIndexed { i, view ->
            addView(view, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    .apply { if (i > 0) marginStart = dp(8) })
        }
    }

    fun block(top: Int = 0) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(top) }

    /** A torn-paper popup window. [build] fills it and gets the dialog so it can close it. */
    fun popup(title: String, build: LinearLayout.(Dialog) -> Unit): Dialog {
        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val content = card()
        content.addView(text(title, 22f, colors.theme().textPrimary, R.font.zine_display).apply {
            setBackgroundResource(R.drawable.cz_9_slab_tintable)
            backgroundTintList = ColorStateList.valueOf(colors.theme().theme)
            setPadding(dp(14), dp(4), dp(14), dp(4))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        content.build(dialog)
        dialog.setContentView(ScrollView(activity).apply { addView(content) })
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout((activity.resources.displayMetrics.widthPixels * 0.92f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        dialog.show()
        return dialog
    }

    fun confirm(title: String, message: String, action: String, onConfirm: () -> Unit) = popup(title) { dialog ->
        addView(text(message, 16f), block(12))
        addView(row(
                button("CANCEL", primary = false) { dialog.dismiss() },
                button(action) { dialog.dismiss(); onConfirm() }), block(14))
    }
}
