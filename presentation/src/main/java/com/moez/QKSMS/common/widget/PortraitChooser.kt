package com.moez.QKSMS.common.widget

import android.app.AlertDialog
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.moez.QKSMS.R
import com.moez.QKSMS.common.util.CustomPortraits
import com.moez.QKSMS.common.util.PortraitPicker
import com.moez.QKSMS.injection.appComponent

object PortraitChooser {
    fun show(context: Context, keys: List<String>) {
        if (keys.isEmpty() || CustomPortraits.isDemo(context)) return
        val colors = appComponent.colors()
        val pack = colors.themePack()
        val paper = if (pack.dark) 0xFF141414.toInt() else 0xFFFFFDF6.toInt()
        val ink = if (pack.dark) 0xFFF2F0E6.toInt() else 0xFF1C1C1C.toInt()
        val accent = colors.theme().theme
        val d = context.resources.displayMetrics.density
        fun dp(n: Int) = (n * d).toInt()

        var dialog: AlertDialog? = null
        val current = CustomPortraits.get(context, keys)
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(16), dp(12), dp(8))
            setBackgroundColor(paper)
        }
        column.addView(TextView(context).apply {
            text = "CHOOSE A PROFILE ICON"
            setTextColor(ink)
            textSize = 20f
            typeface = ResourcesCompat.getFont(context, R.font.zine_label) ?: Typeface.DEFAULT_BOLD
            setPadding(dp(4), 0, dp(4), dp(12))
        })

        val available = PortraitPicker.ALL.filter { it != 10 && it != 21 && CustomPortraits.drawable(context, it) != 0 }
        available.chunked(4).forEach { numbers ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            for (i in 0 until 4) {
                val cell = android.widget.FrameLayout(context)
                row.addView(cell, LinearLayout.LayoutParams(0, dp(68), 1f))
                val n = numbers.getOrNull(i) ?: continue
                val selected = n == current
                val image = ImageView(context).apply {
                    setImageResource(CustomPortraits.drawable(context, n))
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    contentDescription = "Portrait $n" + if (selected) ", selected" else ""
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 4 * d
                        setColor(if (selected) accent else paper)
                        setStroke(dp(if (selected) 4 else 2), if (selected) accent else ink)
                    }
                    setPadding(dp(4), dp(4), dp(4), dp(4))
                    clipToOutline = true
                    outlineProvider = ViewOutlineProvider.BACKGROUND
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        CustomPortraits.save(context, keys, n)
                        dialog?.dismiss()
                    }
                }
                cell.addView(image, android.widget.FrameLayout.LayoutParams(dp(58), dp(58), Gravity.CENTER))
            }
            column.addView(row)
        }

        column.addView(TextView(context).apply {
            text = "Reset to automatic"
            gravity = Gravity.CENTER
            textSize = 16f
            setTextColor(ZineDialogStyle.inkOn(accent))
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = 4 * d
                setColor(accent)
                setStroke(dp(2), ink)
            }
            isClickable = true
            isFocusable = true
            setOnClickListener {
                CustomPortraits.save(context, keys, null)
                dialog?.dismiss()
            }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            setMargins(dp(4), dp(12), dp(4), dp(4))
        })

        val maxHeight = (context.resources.displayMetrics.heightPixels * 0.72f).toInt()
        val scroll = object : ScrollView(context) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                super.onMeasure(widthMeasureSpec, View.MeasureSpec.makeMeasureSpec(maxHeight, View.MeasureSpec.AT_MOST))
            }
        }.apply {
            setBackgroundColor(paper)
            addView(column)
        }
        dialog = AlertDialog.Builder(context)
                .setView(scroll)
                .setNegativeButton("Cancel", null)
                .create()
        dialog?.show()
    }
}
