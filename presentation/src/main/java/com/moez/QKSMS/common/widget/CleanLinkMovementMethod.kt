package com.moez.QKSMS.common.widget

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.text.Layout
import android.text.Spannable
import android.text.method.LinkMovementMethod
import android.text.method.MovementMethod
import android.text.style.ClickableSpan
import android.text.style.URLSpan
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.TextView
import com.moez.QKSMS.common.util.UrlCleaner
import com.moez.QKSMS.injection.appComponent

/**
 * A MovementMethod that opens links with their tracking parameters stripped.
 * Everything that isn't a link falls back to the normal LinkMovementMethod behavior.
 */
class CleanLinkMovementMethod : LinkMovementMethod() {

    override fun onTouchEvent(widget: TextView, buffer: Spannable, event: MotionEvent): Boolean {
        val action = event.action

        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_DOWN) {
            var x = event.x.toInt()
            var y = event.y.toInt()
            x -= widget.totalPaddingLeft
            y -= widget.totalPaddingTop
            x += widget.scrollX
            y += widget.scrollY

            val layout: Layout = widget.layout
            val line = layout.getLineForVertical(y)
            val offset = layout.getOffsetForHorizontal(line, x.toFloat())

            val links = buffer.getSpans(offset, offset, ClickableSpan::class.java)
            if (links.isNotEmpty()) {
                val link = links[0]
                // A long press selects the message; letting go must not open the link as well
                val longPress = event.eventTime - event.downTime >= ViewConfiguration.getLongPressTimeout()
                if (action == MotionEvent.ACTION_UP && !longPress) {
                    if (link is URLSpan) {
                        openCleaned(widget, link.url)
                    } else {
                        link.onClick(widget)
                    }
                }
                return true
            }
        }

        return super.onTouchEvent(widget, buffer, event)
    }

    private fun openCleaned(widget: TextView, url: String) {
        // Users can switch tracker stripping off in Settings › Strip link trackers
        val stripTrackers = runCatching { appComponent.preferences().cleanLinks.get() }.getOrDefault(true)
        val target = if (stripTrackers) UrlCleaner.clean(url) else url
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(target))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        try {
            widget.context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            // No app can open this link; do nothing rather than crash the chat
        }
    }

    companion object {
        private val instance: CleanLinkMovementMethod by lazy { CleanLinkMovementMethod() }

        fun getInstance(): MovementMethod = instance
    }
}