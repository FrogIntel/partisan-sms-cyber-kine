package com.moez.QKSMS.common.widget

import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.LeadingMarginSpan
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.moez.QKSMS.R

/** Fills the "How it works" area with one numbered step per block, hanging indent, and a note. */
object KeyHowTo {

    fun fill(container: LinearLayout, ink: Int, accent: Int) {
        if (container.childCount > 0) return
        val ctx = container.context
        val d = ctx.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val body = ResourcesCompat.getFont(ctx, R.font.zine_body) ?: Typeface.DEFAULT
        val steps = listOf(R.string.key_step_1, R.string.key_step_2, R.string.key_step_3,
                R.string.key_step_4, R.string.key_step_5, R.string.key_step_6)
        steps.forEachIndexed { i, res ->
            // A step may carry sub-steps on their own lines (separated by \n in the string)
            val lines = ctx.getString(res).split("\n").map { it.trim() }.filter { it.isNotEmpty() }
            lines.forEachIndexed { j, line ->
                val prefix = if (j == 0) (i + 1).toString() + ".\u2002" else ""
                val text = SpannableString(prefix + line)
                // Wrapped lines line up under the text, not under the number
                text.setSpan(LeadingMarginSpan.Standard(0, dp(22)), 0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                val sub = j > 0
                container.addView(TextView(ctx).apply {
                    setText(text)
                    textSize = 14f
                    setTextColor(ink)
                    setLineSpacing(dp(3).toFloat(), 1f)
                    typeface = body
                    if (sub) {
                        // Sub-steps sit indented under their step, marked with a small accent bar
                        val bar = android.graphics.drawable.GradientDrawable().apply { setColor(accent) }
                        bar.setBounds(0, 0, dp(3), dp(14))
                        setCompoundDrawables(bar, null, null, null)
                        compoundDrawablePadding = dp(8)
                    }
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = if (i == 0 && j == 0) dp(2) else if (j == 0) dp(10) else dp(6)
                    if (sub) marginStart = dp(22)
                })
            }
        }
        container.addView(android.view.View(ctx).apply { setBackgroundColor(ink); alpha = 0.25f },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply {
                    topMargin = dp(14)
                    bottomMargin = dp(10)
                })
        container.addView(TextView(ctx).apply {
            setText(R.string.key_how_note)
            textSize = 13f
            setTextColor(ink)
            setLineSpacing(dp(3).toFloat(), 1f)
            setTypeface(body, Typeface.ITALIC)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }
}
