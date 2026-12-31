package com.moez.QKSMS.feature.keysettings

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator

/**
 * Cyber-Zine Pop viewfinder: a dimmed mask with a square window, torn-paper corner brackets in
 * acid lime and hot magenta, and a moving scan line. Purely decorative; zxing does the decoding.
 */
class ZineScannerOverlay @JvmOverloads constructor(
        context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    var bracketA: Int = 0xFFC6F100.toInt()
    var bracketB: Int = 0xFFF0288C.toInt()
    var scanColor: Int = 0xFFF47E14.toInt()

    private val d = resources.displayMetrics.density
    private val mask = Paint().apply { color = 0xB3000000.toInt() }
    private val bracket = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 7f * d
        strokeCap = Paint.Cap.SQUARE
    }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 3f * d }
    private val window = RectF()
    private var phase = 0f
    private var animator: ValueAnimator? = null

    fun windowRect(): RectF = RectF(window)

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val side = minOf(w * 0.72f, h * 0.46f)
        val cx = w / 2f
        val cy = h * 0.47f
        window.set(cx - side / 2, cy - side / 2, cx + side / 2, cy + side / 2)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 2200
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { phase = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val path = Path().apply {
            fillType = Path.FillType.EVEN_ODD
            addRect(0f, 0f, w, h, Path.Direction.CW)
            addRect(window, Path.Direction.CW)
        }
        canvas.drawPath(path, mask)

        val arm = window.width() * 0.18f
        val o = 6f * d
        val l = window.left - o; val t = window.top - o
        val r = window.right + o; val b = window.bottom + o
        fun corner(x: Float, y: Float, dx: Float, dy: Float, color: Int) {
            bracket.color = color
            canvas.drawLine(x, y, x + arm * dx, y, bracket)
            canvas.drawLine(x, y, x, y + arm * dy, bracket)
        }
        corner(l, t, 1f, 1f, bracketA)
        corner(r, t, -1f, 1f, bracketB)
        corner(l, b, 1f, -1f, bracketB)
        corner(r, b, -1f, -1f, bracketA)

        val y = window.top + 8f * d + phase * (window.height() - 16f * d)
        line.color = scanColor
        line.alpha = 220
        canvas.drawLine(window.left + 10f * d, y, window.right - 10f * d, y, line)
        line.alpha = 60
        line.strokeWidth = 12f * d
        canvas.drawLine(window.left + 10f * d, y, window.right - 10f * d, y, line)
        line.strokeWidth = 3f * d
    }
}
