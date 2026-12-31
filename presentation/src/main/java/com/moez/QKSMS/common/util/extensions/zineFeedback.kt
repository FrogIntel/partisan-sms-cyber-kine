/*
 * This file is part of P-SMS (Partisan SMS), a fork of QKSMS.
 *
 * P-SMS is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package com.moez.QKSMS.common.util.extensions

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator
import androidx.core.view.isVisible
import com.moez.QKSMS.injection.appComponent

/**
 * Haptics are a user preference (Settings › Haptic feedback) and are also suppressed when
 * the system "touch feedback" setting is off. Read once per call — it is a SharedPreferences
 * lookup, cheap enough for a tap, and keeps the toggle working without a restart.
 */
private fun hapticsEnabled(): Boolean =
        runCatching { appComponent.preferences().haptics.get() }.getOrDefault(true)

/**
 * Fires a short vibration directly through [Vibrator]. performHapticFeedback() is silently
 * dropped when the system "touch feedback" setting is off or the view opts out, which is the
 * default on many GrapheneOS / AOSP builds, so the in-app toggle has to drive the motor itself.
 */
fun Context.zineVibrate(longPress: Boolean = false) {
    if (!hapticsEnabled()) return
    val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
    if (!vibrator.hasVibrator()) return
    val ms = if (longPress) 35L else 18L
    runCatching {
        if (Build.VERSION.SDK_INT >= 26) {
            vibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(ms)
        }
    }
}

/**
 * Chalky "sticker press" feedback: squash on touch-down, bounce back on release,
 * with a haptic tick. Only transform is animated so the press stays on the
 * render thread.
 */
fun View.setZinePressFeedback(hapticOnClick: Boolean = true) {
    val bounce = OvershootInterpolator(3.5f)

    setOnTouchListener { view, event ->
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                view.animate().cancel()
                view.animate().scaleX(0.96f).scaleY(0.96f).setDuration(70).start()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                view.animate().cancel()
                view.animate().scaleX(1f).scaleY(1f).setDuration(180)
                        .setInterpolator(bounce).start()
                if (event.actionMasked == MotionEvent.ACTION_UP && hapticOnClick) {
                    view.context.zineVibrate()
                }
            }
        }
        false // let the existing click listener handle the tap
    }
}

/** Light tick for selection, toggles and navigation. */
fun View.zineHaptic(constant: Int = HapticFeedbackConstants.VIRTUAL_KEY) {
    context.zineVibrate(longPress = constant == HapticFeedbackConstants.LONG_PRESS)
}

/** A sticker-style badge that pops once when it appears. */
fun View.pulseOnce() {
    if (!isVisible) return
    scaleX = 0.6f
    scaleY = 0.6f
    animate().scaleX(1f).scaleY(1f).setDuration(220)
            .setInterpolator(OvershootInterpolator(2.5f)).start()
}

/** Three quick vibration pulses (shield button). Honours Settings > Haptic feedback. */
fun Context.zineVibrateTriple() {
    if (!hapticsEnabled()) return
    val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
    if (!vibrator.hasVibrator()) return
    // off, pulse, gap, pulse, gap, pulse
    val timings = longArrayOf(0, 30, 60, 30, 60, 30)
    runCatching {
        if (Build.VERSION.SDK_INT >= 26) {
            vibrator.vibrate(VibrationEffect.createWaveform(timings, -1))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(timings, -1)
        }
    }
}

/**
 * Neon ripple that spreads outward from [source] across the window, in [color]
 * (the theme accent): a bright core ring plus two softer glow rings.
 */
fun View.neonRipple(source: View, color: Int) {
    val root = rootView as? android.view.ViewGroup ?: return
    val rootLoc = IntArray(2).also { root.getLocationOnScreen(it) }
    val srcLoc = IntArray(2).also { source.getLocationOnScreen(it) }
    val cx = (srcLoc[0] - rootLoc[0] + source.width / 2f)
    val cy = (srcLoc[1] - rootLoc[1] + source.height / 2f)
    val density = resources.displayMetrics.density
    // Stay around the badge: start at its edge and expand to ~1.9x its radius
    val badgeR = maxOf(source.width, source.height) / 2f
    val startR = badgeR * 0.9f
    val maxR = badgeR * 1.9f
    val ripple = object : View(context) {
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
        }
        var progress = 0f
        override fun onDraw(canvas: android.graphics.Canvas) {
            val fade = (1f - progress).coerceIn(0f, 1f)
            val r = startR + (maxR - startR) * progress
            // glow
            paint.color = color
            paint.alpha = (90 * fade).toInt()
            paint.strokeWidth = 8f * density * (1f - 0.4f * progress)
            canvas.drawCircle(cx, cy, r, paint)
            // bright core
            paint.alpha = (255 * fade).toInt()
            paint.strokeWidth = 3.5f * density
            canvas.drawCircle(cx, cy, r, paint)
            // trailing ring
            val p2 = (progress - 0.18f)
            if (p2 > 0f) {
                val r2 = startR + (maxR - startR) * p2
                paint.alpha = (170 * (1f - p2)).toInt().coerceIn(0, 255)
                paint.strokeWidth = 2f * density
                canvas.drawCircle(cx, cy, r2, paint)
            }
        }
    }
    root.overlay.add(ripple)
    ripple.layout(0, 0, root.width, root.height)
    // Driven by the frame clock and elapsed real time rather than ValueAnimator, so the
    // ripple still plays when the system animator duration scale is 0 (animations off).
    val startAt = android.os.SystemClock.elapsedRealtime()
    val durationMs = 700L
    val ease = android.view.animation.DecelerateInterpolator(1.6f)
    val tick = object : Runnable {
        override fun run() {
            val t = ((android.os.SystemClock.elapsedRealtime() - startAt).toFloat() / durationMs).coerceIn(0f, 1f)
            ripple.progress = ease.getInterpolation(t)
            ripple.invalidate()
            if (t < 1f) ripple.postOnAnimation(this) else root.overlay.remove(ripple)
        }
    }
    ripple.postOnAnimation(tick)
}

/**
 * Crossfades an ImageView from whatever it shows now to [res]. Frame-clock driven with
 * elapsed real time, so it also plays when system animations are switched off.
 *
 * Both icons are drawn by [BadgeCrossfadeDrawable] itself (the old one fading out while the
 * new one fades in). TransitionDrawable was not used because it ignores level changes on
 * some builds, which made the badge jump straight to the new icon.
 */
fun android.widget.ImageView.crossfadeTo(res: Int, durationMs: Long = 450L) {
    val current = drawable
    val from = (current as? BadgeCrossfadeDrawable)?.let { if (it.progress >= 0.5f) it.to else it.from } ?: current
    val to = androidx.core.content.ContextCompat.getDrawable(context, res)
    if (from == null || to == null) {
        setImageResource(res)
        return
    }
    val fade = BadgeCrossfadeDrawable(from.mutate(), to.mutate())
    setImageDrawable(fade)
    val startAt = android.os.SystemClock.elapsedRealtime()
    val tick = object : Runnable {
        override fun run() {
            if (drawable !== fade) return // superseded by a newer change
            val t = ((android.os.SystemClock.elapsedRealtime() - startAt).toFloat() / durationMs).coerceIn(0f, 1f)
            // smooth ease in/out
            fade.progress = t * t * (3f - 2f * t)
            if (t < 1f) postOnAnimation(this) else setImageResource(res)
        }
    }
    postOnAnimation(tick)
}

/** Draws [from] fading out and [to] fading in, honouring the ImageView tint on both. */
class BadgeCrossfadeDrawable(
        val from: android.graphics.drawable.Drawable,
        val to: android.graphics.drawable.Drawable
) : android.graphics.drawable.Drawable(), android.graphics.drawable.Drawable.Callback {
    var progress = 0f
        set(value) {
            field = value
            invalidateSelf()
        }

    init {
        from.callback = this
        to.callback = this
    }

    override fun draw(canvas: android.graphics.Canvas) {
        val a = (255 * (1f - progress)).toInt().coerceIn(0, 255)
        val b = (255 * progress).toInt().coerceIn(0, 255)
        if (a > 0) { from.alpha = a; from.draw(canvas) }
        if (b > 0) { to.alpha = b; to.draw(canvas) }
    }

    override fun onBoundsChange(bounds: android.graphics.Rect) {
        from.bounds = bounds
        to.bounds = bounds
    }

    override fun setTintList(tint: android.content.res.ColorStateList?) {
        from.setTintList(tint)
        to.setTintList(tint)
    }

    override fun setTintMode(tintMode: android.graphics.PorterDuff.Mode?) {
        from.setTintMode(tintMode)
        to.setTintMode(tintMode)
    }

    override fun isStateful() = from.isStateful || to.isStateful

    override fun onStateChange(state: IntArray): Boolean {
        val a = from.setState(state)
        val b = to.setState(state)
        return a || b
    }

    override fun getIntrinsicWidth() = maxOf(from.intrinsicWidth, to.intrinsicWidth)
    override fun getIntrinsicHeight() = maxOf(from.intrinsicHeight, to.intrinsicHeight)
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT

    override fun invalidateDrawable(who: android.graphics.drawable.Drawable) = invalidateSelf()
    override fun scheduleDrawable(who: android.graphics.drawable.Drawable, what: Runnable, `when`: Long) =
            scheduleSelf(what, `when`)
    override fun unscheduleDrawable(who: android.graphics.drawable.Drawable, what: Runnable) = unscheduleSelf(what)
}
