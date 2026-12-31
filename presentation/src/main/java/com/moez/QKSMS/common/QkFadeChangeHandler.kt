package com.moez.QKSMS.common

import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import com.bluelinelabs.conductor.ControllerChangeHandler

/**
 * Fade used when going back from theme selection to settings.
 *
 * Not an AnimatorChangeHandler any more: ObjectAnimator/ValueAnimator follow the system
 * "Animator duration scale". When that is off (Developer options, battery saver, or an
 * accessibility setting) every animator ends in its first frame, so the 4110/4111 fades and the
 * old sideways slide all became an instant cut, and the settings list was then rebuilt by the
 * recreate that follows the picker (the visible jump). This handler drives the fade from the
 * frame clock with elapsed real time, the same way the badge ripple does, so it plays either way.
 *
 * On a pop, Conductor puts the screen being revealed (settings) back into the container *below*
 * the screen being popped (the theme picker), so the picker on top fades out and shows settings.
 *
 * Keep this constructor without parameters. Conductor looks up a no-argument constructor by
 * reflection and throws when it is missing. With a default parameter R8 removed that constructor
 * from release builds (4112, 4113), so tapping Theme failed and took the row clicks with it.
 */
class QkFadeChangeHandler : ControllerChangeHandler() {

    private val durationMs = 320L

    private var cancelled = false
    private var finished = false
    private var fromView: View? = null
    private var listener: ControllerChangeCompletedListener? = null

    override fun performChange(
        container: ViewGroup,
        from: View?,
        to: View?,
        isPush: Boolean,
        changeListener: ControllerChangeCompletedListener
    ) {
        listener = changeListener
        val toAdded = to != null && to.parent == null
        if (toAdded && to != null) {
            if (isPush || from == null) {
                container.addView(to)
            } else {
                container.addView(to, container.indexOfChild(from).coerceAtLeast(0))
            }
        }
        from?.translationX = 0f
        to?.translationX = 0f
        to?.alpha = 1f

        if (isPush) {
            // Opening the picker keeps the usual slide-free behaviour of a plain swap for pushes
            from?.alpha = 1f
            finish(container, from, isPush)
            return
        }
        if (from == null) {
            finish(container, from, isPush)
            return
        }
        fromView = from
        from.alpha = 1f
        val ease = DecelerateInterpolator()
        // Starts at the first frame, so a slow layout of settings does not eat the fade
        var start = 0L
        val tick = object : Runnable {
            override fun run() {
                if (cancelled || finished) return
                if (start == 0L) start = SystemClock.elapsedRealtime()
                val t = ((SystemClock.elapsedRealtime() - start).toFloat() / durationMs).coerceIn(0f, 1f)
                from.alpha = 1f - ease.getInterpolation(t)
                if (t < 1f) from.postOnAnimation(this) else finish(container, from, isPush)
            }
        }
        // Wait for the revealed settings to be laid out before the first faded frame
        from.postOnAnimation(tick)
        // Conductor blocks every tap until the change completes, so it must complete even if frames stop
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            if (!cancelled && !finished) finish(container, from, isPush)
        }, durationMs + 1500)
    }

    private fun finish(container: ViewGroup, from: View?, isPush: Boolean) {
        if (finished) return
        finished = true
        if (from != null && (!isPush || removesFromViewOnPush())) {
            (from.parent as? ViewGroup)?.removeView(from)
        }
        from?.alpha = 1f
        listener?.onChangeCompleted()
        listener = null
    }

    override fun completeImmediately() {
        cancelled = true
        val from = fromView
        if (from != null) {
            (from.parent as? ViewGroup)?.removeView(from)
            from.alpha = 1f
        }
        if (!finished) {
            finished = true
            listener?.onChangeCompleted()
            listener = null
        }
    }

    override fun copy(): ControllerChangeHandler = QkFadeChangeHandler()
}
