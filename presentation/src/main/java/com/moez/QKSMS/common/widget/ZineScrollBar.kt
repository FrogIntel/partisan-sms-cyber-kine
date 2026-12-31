package com.moez.QKSMS.common.widget

import android.app.Activity
import android.app.Application
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.moez.QKSMS.common.util.Colors
import kotlin.math.max

/**
 * Funky Cyber-Zine scrollbar for long lists, including the blocking list.
 *
 * A slanted accent thumb with an ink outline sits over the right edge of a RecyclerView.
 * It appears while the list scrolls, hides itself when the list is idle, and can be dragged
 * to move quickly through the list. Short lists that fit on screen never show it.
 */
class ZineScrollBar(context: Context, private val list: RecyclerView, private val accent: () -> Int) : View(context) {

    private val density = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = 0xFF111111.toInt()
    }
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33111111 }
    private val thumb = RectF()
    private var dragging = false
    private var dragOffset = 0f
    private val hide = Runnable { if (!dragging) animate().alpha(0f).setDuration(350).start() }

    init {
        alpha = 0f
        isClickable = true
    }

    private fun scrollable(): Boolean =
            list.computeVerticalScrollRange() > list.computeVerticalScrollExtent() + 2

    private fun thumbHeight(): Float = max(48f * density, height * list.computeVerticalScrollExtent().toFloat() /
            max(1, list.computeVerticalScrollRange()))

    private fun thumbTop(): Float {
        val range = list.computeVerticalScrollRange() - list.computeVerticalScrollExtent()
        if (range <= 0) return 0f
        val fraction = list.computeVerticalScrollOffset().toFloat() / range
        return (height - thumbHeight()) * fraction.coerceIn(0f, 1f)
    }

    override fun onDraw(canvas: Canvas) {
        if (!scrollable() || height == 0) return
        val w = width.toFloat()
        val slant = 5f * density
        canvas.drawRect(w * 0.45f, 0f, w * 0.6f, height.toFloat(), track)
        val top = thumbTop()
        val bottom = top + thumbHeight()
        val left = 3f * density
        val right = w - 3f * density
        val path = android.graphics.Path().apply {
            moveTo(left + slant, top)
            lineTo(right, top + slant * 0.6f)
            lineTo(right - slant, bottom)
            lineTo(left, bottom - slant * 0.6f)
            close()
        }
        fill.color = accent()
        // ink shadow, then the accent thumb with an ink outline
        canvas.save()
        canvas.translate(2f * density, 2f * density)
        fill.color = 0xFF111111.toInt()
        canvas.drawPath(path, fill)
        canvas.restore()
        fill.color = if (dragging) 0xFFFFFFFF.toInt() else accent()
        canvas.drawPath(path, fill)
        canvas.drawPath(path, ink)
        // grip lines
        val mid = (top + bottom) / 2
        for (i in -1..1) canvas.drawLine(left + 5f * density, mid + i * 5f * density, right - 5f * density, mid + i * 5f * density, ink)
    }

    fun appear() {
        if (!scrollable()) return
        animate().cancel()
        alpha = 1f
        invalidate()
        removeCallbacks(hide)
        postDelayed(hide, 1200)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        // A hidden bar lets the touch through to the list, so a swipe near the edge scrolls normally.
        // Once the bar is showing, a touch anywhere on it grabs the thumb and drags it.
        if (!scrollable()) return false
        if (event.actionMasked == MotionEvent.ACTION_DOWN && alpha < 0.5f && !dragging) return false
        val top = thumbTop()
        val bottom = top + thumbHeight()
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragging = true
                dragOffset = if (event.y in top..bottom) event.y - top else thumbHeight() / 2
                parent?.requestDisallowInterceptTouchEvent(true)
                scrollToThumb(event.y)
                appear()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (dragging) scrollToThumb(event.y)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
                invalidate()
                appear()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun scrollToThumb(y: Float) {
        val travel = height - thumbHeight()
        if (travel <= 0) return
        val fraction = ((y - dragOffset) / travel).coerceIn(0f, 1f)
        val range = list.computeVerticalScrollRange() - list.computeVerticalScrollExtent()
        val target = (fraction * range).toInt()
        list.scrollBy(0, target - list.computeVerticalScrollOffset())
        invalidate()
    }

    companion object {
        private const val TAG_ATTACHED = 0x7f5b5c01

        /** Adds the scrollbar over every RecyclerView in [root], including ones added later. */
        fun install(activity: Activity, colors: Colors) {
            val root = activity.window.decorView as? ViewGroup ?: return
            root.viewTreeObserver.addOnGlobalLayoutListener { attachAll(root, colors) }
        }

        private fun attachAll(view: View, colors: Colors) {
            if (view is RecyclerView) attach(view, colors)
            if (view is ViewGroup) for (i in 0 until view.childCount) attachAll(view.getChildAt(i), colors)
        }

        private fun attach(list: RecyclerView, colors: Colors) {
            if (list.getTag(TAG_ATTACHED) == true) return
            val parent = list.parent as? ViewGroup ?: return
            // Pages declared inside a ViewPager must stay its direct children, or the pager
            // cannot show them (the theme screen's colour list went blank when it was wrapped)
            // Conductor controller roots must also stay direct children of ChangeHandlerFrameLayout,
            // or removing them triggers Conductor detach and disposes the presenter subscription.
            if (parent is androidx.viewpager.widget.ViewPager || parent is androidx.viewpager2.widget.ViewPager2 || parent is com.bluelinelabs.conductor.ChangeHandlerFrameLayout) return
            // Horizontal rows (attachments, tabs) keep their own scrolling
            if ((list.layoutManager as? androidx.recyclerview.widget.LinearLayoutManager)?.orientation == RecyclerView.HORIZONTAL) return
            list.setTag(TAG_ATTACHED, true)
            val bar = ZineScrollBar(list.context, list) { colors.theme().theme }
            val width = (32 * list.resources.displayMetrics.density).toInt()
            bar.elevation = 24f * list.resources.displayMetrics.density
            if (parent is androidx.constraintlayout.widget.ConstraintLayout) {
                if (list.id == View.NO_ID) list.id = View.generateViewId()
                val lp = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams(width, 0)
                lp.topToTop = list.id
                lp.bottomToBottom = list.id
                lp.endToEnd = list.id
                parent.addView(bar, lp)
            } else {
                // FrameLayout, LinearLayout and others: wrap the list in a frame so the bar can sit over it
                val index = parent.indexOfChild(list)
                val lp = list.layoutParams
                parent.removeViewAt(index)
                val frame = android.widget.FrameLayout(list.context)
                frame.id = View.NO_ID
                parent.addView(frame, index, lp)
                frame.addView(list, android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                frame.addView(bar, android.widget.FrameLayout.LayoutParams(width, ViewGroup.LayoutParams.MATCH_PARENT, android.view.Gravity.END))
            }
            bar.bringToFront()
            list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    bar.appear()
                }
            })
        }
    }
}
