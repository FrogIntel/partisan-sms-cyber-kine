package com.moez.QKSMS.common.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.res.ResourcesCompat
import com.moez.QKSMS.R
import com.moez.QKSMS.common.util.Colors
import com.moez.QKSMS.common.util.extensions.getColorCompat
import com.moez.QKSMS.injection.appComponent
import com.moez.QKSMS.util.Preferences
import io.reactivex.disposables.Disposable
import javax.inject.Inject

/**
 * Custom Cyber-Zine Pop ON | OFF boxed toggle bound dynamically to the active theme accent:
 * - Checked: accent-filled [ON] box (contrasting ink) + dark [OFF] box (hot-magenta outline & text)
 * - Unchecked: dark [ON] box (accent outline & text) + hot-magenta filled [OFF] box (black text)
 */
class QkSwitch @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : SwitchCompat(context, attrs) {

    @Inject lateinit var colors: Colors
    @Inject lateinit var prefs: Preferences

    private val density = resources.displayMetrics.density
    private val toggleWidth = (96f * density).toInt()
    private val toggleHeight = (36f * density).toInt()

    private var accentColor = context.getColorCompat(R.color.zine_lime)
    private var onAccentColor = context.getColorCompat(R.color.zine_ink)
    private val pinkColor = context.getColorCompat(R.color.zine_pink)
    private val inkColor = context.getColorCompat(R.color.zine_ink)
    private val bgColor = context.getColorCompat(R.color.zine_bg)

    // The half that isn't selected. Neon outlines on black for dark packs; on light packs a
    // black box looked like the selected one, so it is a quiet outline instead.
    private var idleFill = bgColor
    private var idleOnInk = accentColor
    private var idleOffInk = pinkColor

    private var themeDisposable: Disposable? = null

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 15f * density
        isFakeBoldText = true
        typeface = try {
            ResourcesCompat.getFont(context, R.font.zine_label)
        } catch (_: Exception) {
            null
        }
    }

    private val onRect = RectF()
    private val offRect = RectF()
    private val innerRect = RectF()

    init {
        if (!isInEditMode) {
            appComponent.inject(this)
        }
        setWillNotDraw(false)
        background = null
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!isInEditMode) {
            applyTheme(colors.theme())
            themeDisposable?.dispose()
            themeDisposable = colors.themeObservable().subscribe { t ->
                applyTheme(t)
            }
        }
    }

    override fun onDetachedFromWindow() {
        themeDisposable?.dispose()
        themeDisposable = null
        super.onDetachedFromWindow()
    }

    private fun applyTheme(t: Colors.Theme) {
        accentColor = t.theme
        onAccentColor = t.textPrimary
        val pack = colors.themePack()
        if (pack.dark) {
            idleFill = bgColor
            idleOnInk = accentColor
            idleOffInk = pinkColor
        } else {
            idleFill = pack.surface
            idleOnInk = pack.textSecondary
            idleOffInk = pack.textSecondary
            // Pale accents disappear on a pale page, so ON is filled with the ink instead
            if (pack.readable(accentColor) != accentColor) {
                accentColor = pack.textPrimary
                onAccentColor = pack.surface
            }
        }
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(toggleWidth, toggleHeight)
    }

    override fun setChecked(checked: Boolean) {
        super.setChecked(checked)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val half = w / 2f
        val pad = 2f * density
        val radius = 5f * density
        val innerGap = 3f * density

        onRect.set(pad, pad, half - 1.5f * density, h - pad)
        offRect.set(half + 1.5f * density, pad, w - pad, h - pad)

        val fm = textPaint.fontMetrics
        val baseline = h / 2f - (fm.ascent + fm.descent) / 2f

        if (isChecked) {
            fillPaint.color = accentColor
            canvas.drawRoundRect(onRect, radius, radius, fillPaint)
            strokePaint.color = accentColor
            canvas.drawRoundRect(onRect, radius, radius, strokePaint)
            innerRect.set(onRect.left + innerGap, onRect.top + innerGap, onRect.right - innerGap, onRect.bottom - innerGap)
            strokePaint.color = onAccentColor
            canvas.drawRoundRect(innerRect, radius * 0.6f, radius * 0.6f, strokePaint)

            textPaint.color = onAccentColor
            canvas.drawText("ON", onRect.centerX(), baseline, textPaint)

            fillPaint.color = idleFill
            canvas.drawRoundRect(offRect, radius, radius, fillPaint)
            strokePaint.color = idleOffInk
            canvas.drawRoundRect(offRect, radius, radius, strokePaint)

            textPaint.color = idleOffInk
            canvas.drawText("OFF", offRect.centerX(), baseline, textPaint)
        } else {
            fillPaint.color = idleFill
            canvas.drawRoundRect(onRect, radius, radius, fillPaint)
            strokePaint.color = idleOnInk
            canvas.drawRoundRect(onRect, radius, radius, strokePaint)

            textPaint.color = idleOnInk
            canvas.drawText("ON", onRect.centerX(), baseline, textPaint)

            fillPaint.color = pinkColor
            canvas.drawRoundRect(offRect, radius, radius, fillPaint)
            strokePaint.color = pinkColor
            canvas.drawRoundRect(offRect, radius, radius, strokePaint)
            innerRect.set(offRect.left + innerGap, offRect.top + innerGap, offRect.right - innerGap, offRect.bottom - innerGap)
            strokePaint.color = inkColor
            canvas.drawRoundRect(innerRect, radius * 0.6f, radius * 0.6f, strokePaint)

            textPaint.color = inkColor
            canvas.drawText("OFF", offRect.centerX(), baseline, textPaint)
        }
    }
}
