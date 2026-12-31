package com.moez.QKSMS.common.widget

import android.content.Context
import android.util.AttributeSet
import android.widget.ScrollView

/**
 * ScrollView that never grows past [maxHeightPx]. A dialog's custom view is measured with the
 * space left by the title and buttons, but a plain wrap_content ScrollView can still be laid out
 * taller than that and get clipped; capping it keeps long content (the key instructions) scrollable.
 */
class MaxHeightScrollView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : ScrollView(context, attrs, defStyleAttr) {

    var maxHeightPx: Int = Int.MAX_VALUE
        set(value) {
            field = value
            requestLayout()
        }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        var spec = heightMeasureSpec
        if (maxHeightPx != Int.MAX_VALUE) {
            val mode = MeasureSpec.getMode(heightMeasureSpec)
            val size = MeasureSpec.getSize(heightMeasureSpec)
            spec = when (mode) {
                MeasureSpec.UNSPECIFIED -> MeasureSpec.makeMeasureSpec(maxHeightPx, MeasureSpec.AT_MOST)
                else -> MeasureSpec.makeMeasureSpec(minOf(size, maxHeightPx), MeasureSpec.AT_MOST)
            }
        }
        super.onMeasure(widthMeasureSpec, spec)
    }
}
