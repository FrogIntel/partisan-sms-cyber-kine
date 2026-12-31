package com.moez.QKSMS.common.widget

import android.app.Activity
import android.app.Application
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckedTextView
import android.widget.EditText
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import com.moez.QKSMS.R
import com.moez.QKSMS.common.util.extensions.zineVibrate
import com.moez.QKSMS.injection.appComponent

/**
 * Gives every popup the zine confirmation style and makes it follow the current theme:
 * cream paper, ink outline and dark ink on light themes; dark card, light outline and light ink
 * on dark themes. The title sits on a stamped accent slab, CANCEL-type buttons are outlined boxes,
 * the action button is a filled accent box.
 *
 * One hook for all popups: every activity window gets its callback wrapped, and when the activity
 * loses focus to a dialog the other windows of this app (dialogs, pickers) are styled. Windows are
 * found through the activity's WindowManager (the DecorView list kept there is read by reflection;
 * if that is ever refused, popups simply keep their old look).
 */
object ZineDialogStyle {

    private const val TAG_STYLED = -0x5a1e
    private const val TAG_TICK = -0x5a1f
    private const val DARK_INK = 0xFF1C1C1C.toInt()
    private const val LIGHT_INK = 0xFFF2F0E6.toInt()

    /** Popup paper of the pack in use. */
    fun paper(): Int = if (appComponent.colors().themePack().dark) 0xFF141414.toInt() else 0xFFFFFDF6.toInt()

    /** The ink that reads on [surface]: dark on light surfaces, light on dark ones. */
    fun inkOn(surface: Int): Int {
        val solid = surface or 0xFF000000.toInt()
        return if (ColorUtils.calculateContrast(DARK_INK, solid) >= ColorUtils.calculateContrast(LIGHT_INK, solid)) DARK_INK
               else LIGHT_INK
    }

    /** Colour painted directly behind [v], or null when it is artwork whose own ink must be kept. */
    private fun surfaceBehind(v: View, root: View, paper: Int): Int? {
        var p: View? = v
        while (p != null && p !== root) {
            val bg = p.background
            val tint = p.backgroundTintList
            when {
                bg == null || bg is android.graphics.drawable.RippleDrawable ||
                        bg is android.graphics.drawable.StateListDrawable -> {}
                bg is ColorDrawable -> if (android.graphics.Color.alpha(bg.color) > 127) return bg.color
                tint != null -> return tint.defaultColor
                bg is GradientDrawable && android.os.Build.VERSION.SDK_INT >= 24 ->
                    bg.color?.defaultColor?.let { if (android.graphics.Color.alpha(it) > 127) return it }
                p is EditText -> {} // input underline or frame, the paper shows through
                else -> return null
            }
            p = p.parent as? View
        }
        return paper
    }

    /** Short tick when a popup button is tapped. zineVibrate honours Settings > Haptic feedback. */
    private fun tickOnTap(v: View) {
        if (v.getTag(TAG_TICK) == true) return
        v.setTag(TAG_TICK, true)
        v.setOnTouchListener { view, event ->
            if (event.actionMasked == android.view.MotionEvent.ACTION_UP && view.isEnabled &&
                    event.x >= 0 && event.y >= 0 && event.x <= view.width && event.y <= view.height) {
                view.context.zineVibrate()
            }
            false // the click listener still handles the tap
        }
    }

    /** Rows of a list reuse the id "title"; only a title outside a list is the popup heading. */
    private fun isInList(v: View): Boolean {
        var p = v.parent as? View
        while (p != null) {
            if (p is androidx.recyclerview.widget.RecyclerView || p is android.widget.AdapterView<*>) return true
            p = p.parent as? View
        }
        return false
    }

    fun install(app: Application) {
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = wrap(activity)
            override fun onActivityResumed(activity: Activity) = wrap(activity)
            override fun onActivityStarted(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }

    private fun wrap(activity: Activity) {
        val window = activity.window ?: return
        val current = window.callback ?: return
        if (current is Callback) return
        window.callback = Callback(current, activity)
    }

    private class Callback(private val base: android.view.Window.Callback, private val activity: Activity) :
            android.view.Window.Callback by base {
        override fun onWindowFocusChanged(hasFocus: Boolean) {
            base.onWindowFocusChanged(hasFocus)
            if (!hasFocus) {
                val decor = activity.window?.decorView ?: return
                decor.post { styleOtherWindows(activity) }
                decor.postDelayed({ styleOtherWindows(activity) }, 120)
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun appWindowViews(activity: Activity): List<View> = runCatching {
        var wm: Any = activity.windowManager
        // WindowManagerImpl holds the WindowManagerGlobal that keeps the list of window roots
        runCatching {
            val parent = wm.javaClass.getDeclaredField("mGlobal").apply { isAccessible = true }.get(wm)
            if (parent != null) wm = parent
        }
        val field = wm.javaClass.getDeclaredField("mViews").apply { isAccessible = true }
        val views = field.get(wm)
        when (views) {
            is List<*> -> views.filterIsInstance<View>()
            is Array<*> -> views.filterIsInstance<View>()
            else -> emptyList()
        }
    }.getOrDefault(emptyList())

    fun styleOtherWindows(activity: Activity) {
        val own = activity.window?.decorView
        for (root in appWindowViews(activity)) {
            if (root === own || !root.isShown) continue
            if (root.getTag(TAG_STYLED) == true) continue
            // The list also holds the windows of the app's other screens. Only dialogs
            // (TYPE_APPLICATION) are popups: styling a screen gave it an outline and painted
            // light ink over its cream tape and lime plates.
            val type = (root.layoutParams as? android.view.WindowManager.LayoutParams)?.type
            if (type != android.view.WindowManager.LayoutParams.TYPE_APPLICATION) {
                // Toolbar overflow menus are panel windows (item 2): give them the zine popup look
                if (type == android.view.WindowManager.LayoutParams.TYPE_APPLICATION_PANEL && containsMenuItem(root)) {
                    runCatching { styleOverflowMenu(activity, root) }
                }
                continue
            }
            runCatching { style(activity, root) }
        }
    }

    private fun containsMenuItem(v: View): Boolean {
        if (v.javaClass.name.endsWith("ListMenuItemView")) return true
        if (v is ViewGroup) for (i in 0 until v.childCount) if (containsMenuItem(v.getChildAt(i))) return true
        return false
    }

    /** Overflow menu: outlined paper of the pack, zine font, ink chosen from that paper. */
    private fun styleOverflowMenu(activity: Activity, root: View) {
        val dark = appComponent.colors().themePack().dark
        val paper = if (dark) 0xFF141414.toInt() else 0xFFFFFDF6.toInt()
        val ink = if (dark) 0xFFF2F0E6.toInt() else 0xFF1C1C1C.toInt()
        val line = if (dark) 0xFFF2F0E6.toInt() else 0xFF111111.toInt()
        val display = runCatching { ResourcesCompat.getFont(activity, R.font.zine_display) }.getOrNull()
        root.background = GradientDrawable().apply {
            setColor(paper)
            setStroke(dp(root, 3), line)
            cornerRadius = dp(root, 2).toFloat()
        }
        root.setTag(TAG_STYLED, true)
        fun walk(v: View) {
            if (v is TextView) {
                v.setTextColor(ink)
                display?.let { v.typeface = Typeface.create(it, Typeface.NORMAL) }
            }
            if (v is android.widget.ImageView) v.setColorFilter(ink)
            val bg = v.background
            if (v !== root && bg is ColorDrawable) v.setBackgroundColor(paper)
            if (v is ViewGroup) {
                if (v !== root && v.background != null && v !is android.widget.ListView) v.setBackgroundColor(paper)
                for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
        }
        walk(root)
        (root as? ViewGroup)?.let { g -> for (i in 0 until g.childCount) g.getChildAt(i).setBackgroundColor(paper) }
    }

    private fun dp(v: View, n: Int) = (n * v.resources.displayMetrics.density).toInt()

    private fun style(activity: Activity, root: View) {
        val colors = appComponent.colors()
        val spec = colors.themePack()
        val dark = spec.dark
        val paper = if (dark) 0xFF141414.toInt() else 0xFFFFFDF6.toInt()
        val ink = if (dark) 0xFFF2F0E6.toInt() else 0xFF1C1C1C.toInt()
        val line = if (dark) 0xFFF2F0E6.toInt() else 0xFF111111.toInt()
        val accent = colors.theme().theme
        val onAccent = if (ColorUtils.calculateContrast(ink, accent) >= 3.0) ink
                       else if (ColorUtils.calculateContrast(0xFF111111.toInt(), accent) >= ColorUtils.calculateContrast(0xFFFFFFFF.toInt(), accent)) 0xFF111111.toInt() else 0xFFFFFFFF.toInt()
        val display = runCatching { ResourcesCompat.getFont(activity, R.font.zine_display) }.getOrNull()

        fun outline(fill: Int, stroke: Int, width: Int) = GradientDrawable().apply {
            setColor(fill)
            setStroke(dp(root, width), stroke)
            cornerRadius = dp(root, 2).toFloat()
        }

        // Window background: paper with an ink outline
        root.background = outline(paper, line, 3)
        root.setTag(TAG_STYLED, true)

        val alertTitle = root.findViewById<TextView>(androidx.appcompat.R.id.alertTitle)
                ?: root.findViewById<TextView>(android.R.id.title)
        val customTitle = root.findViewById<TextView>(R.id.title)?.takeIf { !isInList(it) }
        val titles = listOfNotNull(alertTitle, customTitle).distinct()
        for (t in titles) {
            if (t.text.isNullOrBlank()) continue
            t.background = GradientDrawable().apply {
                setColor(accent)
                if (ColorUtils.calculateContrast(accent, paper) < 1.5) setStroke(dp(root, 2), line)
            }
            t.setTextColor(onAccent)
            t.isAllCaps = true
            t.textSize = 22f
            display?.let { t.typeface = Typeface.create(it, Typeface.NORMAL) }
            t.setPadding(dp(t, 12), dp(t, 3), dp(t, 12), dp(t, 3))
            (t.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                lp.width = ViewGroup.LayoutParams.WRAP_CONTENT
                // Without a start constraint a wrap-content title jumps to the popup's edge
                (lp as? androidx.constraintlayout.widget.ConstraintLayout.LayoutParams)?.startToStart =
                        androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID
                t.layoutParams = lp
            }
        }

        // Buttons
        fun box(b: TextView, filled: Boolean) {
            b.background = if (filled) outline(accent, if (ColorUtils.calculateContrast(accent, paper) < 1.5) line else accent, 2)
                           else outline(paper, line, 2)
            b.backgroundTintList = null
            b.setTextColor(if (filled) onAccent else ink)
            b.isAllCaps = true
            display?.let { b.typeface = Typeface.create(it, Typeface.NORMAL) }
            // 44dp + margins + bar padding fits the platform's own button bar, so no edge is cut off
            b.minHeight = dp(b, 44)
            b.minimumHeight = dp(b, 44)
            b.stateListAnimator = null
            tickOnTap(b)
            b.setPadding(dp(b, 10), dp(b, 6), dp(b, 10), dp(b, 6))
            b.gravity = android.view.Gravity.CENTER
            (b.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                lp.marginStart = dp(b, 4); lp.marginEnd = dp(b, 4)
                lp.topMargin = dp(b, 2); lp.bottomMargin = dp(b, 2)
                b.layoutParams = lp
            }
        }
        val positive = root.findViewById<TextView>(android.R.id.button1)
        val negative = root.findViewById<TextView>(android.R.id.button2)
        val neutral = root.findViewById<TextView>(android.R.id.button3)
        positive?.let { box(it, true) }
        negative?.let { box(it, false) }
        neutral?.let { box(it, false) }
        // Spread boxed buttons across the bar like the proposal
        (positive?.parent as? ViewGroup)?.let { bar ->
            if (bar is android.widget.LinearLayout) {
                (bar as? androidx.appcompat.widget.ButtonBarLayout)?.setAllowStacking(false)
                bar.isBaselineAligned = false
                // The spacer pushed CANCEL away from the other two
                for (i in 0 until bar.childCount) bar.getChildAt(i).let { if (it !is Button) it.visibility = View.GONE }
                for (b in listOfNotNull(neutral, negative, positive)) {
                    (b.layoutParams as? android.widget.LinearLayout.LayoutParams)?.let { lp ->
                        lp.width = 0; lp.weight = 1f; b.layoutParams = lp
                    }
                }
            }
            bar.setPadding(dp(bar, 10), dp(bar, 2), dp(bar, 10), dp(bar, 6))
        }
        // Custom QkDialog / changelog buttons
        root.findViewById<TextView>(R.id.positiveButton)?.let { box(it, true) }
        root.findViewById<TextView>(R.id.negativeButton)?.let { box(it, false) }
        root.findViewById<TextView>(R.id.changelogReveal)?.let { box(it, false) }
        root.findViewById<TextView>(R.id.dismiss)?.let { box(it, true) }

        // Text, lists, inputs: ink that reads on this paper
        fun walk(v: View) {
            if (v is EditText) {
                val c = surfaceBehind(v, root, paper)?.let(::inkOn) ?: ink
                if (v.currentTextColor != c) v.setTextColor(c)
                v.setHintTextColor(ColorUtils.setAlphaComponent(c, 0x99))
            } else if (v is CheckedTextView) {
                v.setTextColor(ink)
                v.checkMarkTintList = ColorStateList.valueOf(accent)
            } else if (v is TextView && v !in titles && v !== positive && v !== negative && v !== neutral &&
                    v.id != R.id.positiveButton && v.id != R.id.negativeButton &&
                    v.id != R.id.changelogReveal && v.id != R.id.dismiss) {
                if (v !is Button) surfaceBehind(v, root, paper)?.let(::inkOn)?.let { c ->
                    if (v.currentTextColor != c) v.setTextColor(c)
                }
            }
            if (v is android.widget.RadioButton) v.buttonTintList = ColorStateList.valueOf(ink)
            if (v is Button && v.isClickable) tickOnTap(v)
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        // Custom layouts paint their own cream; repaint them with the theme paper
        recolorBackgrounds(root, paper)
        // Let the window grow to the restyled content
        runCatching { activity.windowManager.updateViewLayout(root, root.layoutParams) }
        // Lists added later (changelog reveal) keep the ink
        root.viewTreeObserver.addOnGlobalLayoutListener {
            if (root.isShown) runCatching { walk(root); recolorBackgrounds(root, paper) }
        }
    }

    /** Solid cream/dark fills painted by custom dialog layouts follow the theme paper. */
    private fun recolorBackgrounds(v: View, paper: Int) {
        val bg = v.background
        if (bg is ColorDrawable) {
            val c = bg.color or 0xFF000000.toInt()
            if (c == 0xFFFFFDF6.toInt() || c == 0xFFF4F1E8.toInt() || c == 0xFF0D0D0D.toInt() ||
                    c == 0xFF000000.toInt() || c == 0xFF141414.toInt()) {
                if (c != paper) v.setBackgroundColor(paper)
            }
        }
        if (v is ViewGroup) for (i in 0 until v.childCount) recolorBackgrounds(v.getChildAt(i), paper)
    }
}
