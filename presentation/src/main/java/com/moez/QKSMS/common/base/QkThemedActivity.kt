/*
 * Copyright (C) 2017 Moez Bhatti <moez.bhatti@gmail.com>
 *
 * This file is part of QKSMS.
 *
 * QKSMS is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * QKSMS is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with QKSMS.  If not, see <http://www.gnu.org/licenses/>.
 */
package com.moez.QKSMS.common.base

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.core.view.iterator
import androidx.lifecycle.Lifecycle
import com.moez.QKSMS.R
import com.moez.QKSMS.common.theme.ThemeSwitchGuard
import com.moez.QKSMS.common.util.Colors
import com.moez.QKSMS.common.util.extensions.resolveThemeBoolean
import com.moez.QKSMS.common.util.extensions.resolveThemeColor
import com.moez.QKSMS.common.util.extensions.setBackgroundTint
import com.moez.QKSMS.extensions.Optional
import com.moez.QKSMS.extensions.asObservable
import com.moez.QKSMS.extensions.mapNotNull
import com.moez.QKSMS.injection.AppComponentManager
import com.moez.QKSMS.repository.ConversationRepository
import com.moez.QKSMS.repository.MessageRepository
import com.moez.QKSMS.util.PhoneNumberUtils
import com.moez.QKSMS.util.Preferences
import com.uber.autodispose.android.lifecycle.scope
import com.uber.autodispose.autoDisposable
import io.reactivex.Observable
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.rxkotlin.Observables
import io.reactivex.subjects.BehaviorSubject
import io.reactivex.subjects.Subject
import kotlinx.android.synthetic.main.toolbar.*
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * Base activity that automatically applies any necessary theme theme settings and colors
 *
 * In most cases, this should be used instead of the base QkActivity, except for when
 * an activity does not depend on the theme
 */
abstract class QkThemedActivity : QkActivity() {

    @Inject lateinit var colors: Colors
    @Inject lateinit var conversationRepo: ConversationRepository
    @Inject lateinit var messageRepo: MessageRepository
    @Inject lateinit var phoneNumberUtils: PhoneNumberUtils
    @Inject lateinit var prefs: Preferences

    /**
     * In case the activity should be themed for a specific conversation, the selected conversation
     * can be changed by pushing the threadId to this subject
     */
    val threadId: Subject<Long> = BehaviorSubject.createDefault(0)

    /**
     * Switch the theme if the threadId changes
     * Set it based on the latest message in the conversation
     */
    val theme: Observable<Colors.Theme> = threadId
            .distinctUntilChanged()
            .switchMap { threadId ->
                val conversation = conversationRepo.getConversation(threadId)
                when {
                    conversation == null -> Observable.just(Optional(null))

                    conversation.recipients.size == 1 -> Observable.just(Optional(conversation.recipients.first()))

                    else -> messageRepo.getLastIncomingMessage(conversation.id)
                            .asObservable()
                            .mapNotNull { messages -> messages.firstOrNull() }
                            .distinctUntilChanged { message -> message.address }
                            .mapNotNull { message ->
                                conversation.recipients.find { recipient ->
                                    phoneNumberUtils.compare(recipient.address, message.address)
                                }
                            }
                            .map { recipient -> Optional(recipient) }
                            .startWith(Optional(conversation.recipients.firstOrNull()))
                            .distinctUntilChanged()
                }
            }
            .switchMap { colors.themeObservable(it.value) }

    @SuppressLint("InlinedApi")
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(getActivityThemeRes(prefs.black.get()))
        super.onCreate(savedInstanceState)

        // When certain preferences change, we need to recreate the activity.
        // themePack belongs here: a pack changes bubble colours, surfaces and text colours,
        // which are applied at bind time, so without a recreate the old pack stays on screen.
        val triggers = listOf(
                prefs.nightMode,
                prefs.night,
                prefs.black,
                prefs.textSize,
                prefs.systemFont)
        // Watch the pack that is really in effect, not just the stored id: picking a plain
        // accent clears the id and switches to the closest pack, which can flip dark to light.
        val packChanges = colors.themePackObservable().map { it.id }.distinctUntilChanged().skip(1)
        Observable.merge(triggers.map { it.asObservable().skip(1).map { Unit } } + packChanges.map { Unit })
                .debounce(150, TimeUnit.MILLISECONDS)
                .observeOn(AndroidSchedulers.mainThread())
                .autoDisposable(scope())
                .subscribe {
                    // In the theme picker: repaint now, recreate (for XML resources) when it closes
                    if (ThemeSwitchGuard.pickerVisible && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                        ThemeSwitchGuard.recreateWhenPickerCloses = true
                        applyPackSurfaces()
                    } else {
                        recreate()
                    }
                }

        // We can only set light nav bar on API 27 in attrs, but we can do it in API 26 here
        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.O) {
            val night = !resolveThemeBoolean(R.attr.isLightTheme)
            window.decorView.systemUiVisibility = if (night) 0 else
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }

        // Some devices don't let you modify android.R.attr.navigationBarColor
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            window.navigationBarColor = resolveThemeColor(android.R.attr.windowBackground)
        }

        // Set the color for the recent apps title
        val toolbarColor = resolveThemeColor(R.attr.colorPrimary)
        val icon = BitmapFactory.decodeResource(resources, R.mipmap.ic_launcher)
        val taskDesc = ActivityManager.TaskDescription(getString(R.string.app_name), icon, toolbarColor)
        setTaskDescription(taskDesc)
    }

    override fun onStart() {
        super.onStart()
        // Clipboard timer: clear the app's copied text if its time has passed
        com.moez.QKSMS.common.util.ClipboardUtils.clearIfDue(this)
        if (prefs.showInTaskSwitcher.get() && !prefs.demoMode.get()) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        } else {
            window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE);
        }
    }

    /** The light/dark style this activity was inflated with. */
    private var inflatedLight = false
    /** Colours this activity painted for earlier packs, so a repaint can replace them again. */
    private val paintedBackgrounds = HashSet<Int>()
    private val paintedSurfaces = HashSet<Int>()
    private val paintedInk = HashSet<Int>()

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        fadeInAfterThemePickerRecreate()
        // Funky draggable scrollbar on every long list, including the blocking list
        if (::colors.isInitialized) com.moez.QKSMS.common.widget.ZineScrollBar.install(this, colors)
        inflatedLight = resolveThemeBoolean(R.attr.isLightTheme)
        applyPackSurfaces()

        // Set the color for the overflow and navigation icon
        val textSecondary = resolveThemeColor(android.R.attr.textColorSecondary)
        toolbar?.overflowIcon = toolbar?.overflowIcon?.apply { setTint(textSecondary) }

        // Title plates follow the accent on every screen, not just Settings
        toolbarTitle?.takeIf { it.background != null }?.let { plate ->
            plate.setBackgroundResource(R.drawable.cz_9_slab_tintable)
            theme.autoDisposable(scope(Lifecycle.Event.ON_DESTROY)).subscribe { accent ->
                plate.setBackgroundTint(accent.theme)
                plate.setTextColor(accent.textPrimary)
            }
        }

        // Update the colours of the menu items
        Observables.combineLatest(menu, theme) { menu, theme ->
            val untinted = getUntintedMenuItems()
            menu.iterator().forEach { menuItem ->
                if (menuItem.itemId in untinted) return@forEach
                val tint = when (menuItem.itemId) {
                    in getColoredMenuItems() -> colors.themePack().readable(theme.theme)
                    else -> textSecondary
                }

                menuItem.icon = menuItem.icon?.apply { setTint(tint) }
            }
        }.autoDisposable(scope(Lifecycle.Event.ON_DESTROY)).subscribe()
    }

    /**
     * Paint the active pack's own background/surface over the static XML surfaces.
     * The XML themes only know "dark" (#000) and "light" (cream); tinted packs such as
     * Vaporwave, Sunset or Forest and light packs like Bubblegum each have their own
     * background, so we swap any view whose solid background is the theme's zineBackground /
     * zineCard for the pack's colour, and keep doing so as views are added (lists, controllers).
     */
    /**
     * Called when the theme picker closes. Changes made while it was open were painted in place;
     * if they switched between light and dark, or changed pack resources, rebuild the screen once.
     */
    fun recreateIfThemeChangedWhilePickerOpen() {
        if (!ThemeSwitchGuard.recreateWhenPickerCloses) return
        ThemeSwitchGuard.recreateWhenPickerCloses = false
        // Keep a picture of the faded-in settings so the rebuilt screen can fade in from it
        // instead of flashing (recreate() swaps the window with no transition). The picture also
        // covers the rebuilt list until it has laid out and restored its scroll position.
        ThemeSwitchGuard.snapshotBeforeRecreate = captureWindow()
        ThemeSwitchGuard.snapshotAt = android.os.SystemClock.uptimeMillis()
        ThemeSwitchGuard.snapshotOwner = javaClass.name
        recreate()
        overridePendingTransition(0, 0)
    }

    private fun captureWindow(): android.graphics.Bitmap? = runCatching {
        val decor = window.decorView
        if (decor.width <= 0 || decor.height <= 0) return null
        val bitmap = android.graphics.Bitmap.createBitmap(decor.width, decor.height, android.graphics.Bitmap.Config.ARGB_8888)
        decor.draw(android.graphics.Canvas(bitmap))
        bitmap
    }.getOrNull()

    /** After the rebuild that follows the theme picker, fade from the old picture to the new screen. */
    private fun fadeInAfterThemePickerRecreate() {
        if (ThemeSwitchGuard.snapshotOwner != javaClass.name) return
        val bitmap = ThemeSwitchGuard.snapshotBeforeRecreate ?: return
        ThemeSwitchGuard.snapshotBeforeRecreate = null
        if (android.os.SystemClock.uptimeMillis() - ThemeSwitchGuard.snapshotAt > 3000) {
            bitmap.recycle()
            return
        }
        val decor = window.decorView as? android.view.ViewGroup ?: return
        val overlay = android.widget.ImageView(this).apply {
            setImageBitmap(bitmap)
            scaleType = android.widget.ImageView.ScaleType.FIT_XY
            // Only a picture: taps must always reach the screen below it
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        decor.addView(overlay, android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT))
        // Frame clock + real time, so this fade also plays when the animator duration scale is 0
        val ease = android.view.animation.DecelerateInterpolator()
        val holdMs = 120L
        val fadeMs = 280L
        var removed = false
        fun removeOverlay() {
            if (removed) return
            removed = true
            decor.removeView(overlay)
            overlay.setImageDrawable(null)
            bitmap.recycle()
        }
        // The clock starts at the first drawn frame. Started here, a slow first layout used up the
        // whole fade before anything was drawn, and the picture vanished in one frame.
        var start = 0L
        val tick = object : Runnable {
            override fun run() {
                if (removed) return
                if (start == 0L) start = android.os.SystemClock.elapsedRealtime()
                val t = ((android.os.SystemClock.elapsedRealtime() - start - holdMs).toFloat() / fadeMs).coerceIn(0f, 1f)
                overlay.alpha = 1f - ease.getInterpolation(t)
                if (t < 1f) {
                    overlay.postOnAnimation(this)
                } else {
                    removeOverlay()
                }
            }
        }
        overlay.postOnAnimation(tick)
        // If frames stop (screen off, app in the background) the picture still goes away
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ removeOverlay() }, 2500)
    }

    internal fun applyPackSurfaces() {
        val spec = runCatching { colors.themePack() }.getOrNull() ?: return
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(spec.background))
        window.statusBarColor = spec.statusBar
        window.navigationBarColor = spec.navBar
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            var flags = window.decorView.systemUiVisibility
            flags = if (!spec.dark) flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                    else flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                flags = if (!spec.dark) flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
                        else flags and View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv()
            }
            window.decorView.systemUiVisibility = flags
        }
        val bgFroms = setOf(resolveThemeColor(R.attr.zineBackground), resolveThemeColor(android.R.attr.windowBackground),
                0xFF000000.toInt(), 0xFFF4F1E8.toInt()) + paintedBackgrounds +
                com.moez.QKSMS.common.theme.ThemePacks.all.map { it.background }
        val cardFroms = setOf(resolveThemeColor(R.attr.zineCard), 0xFF0D0D0D.toInt(), 0xFFFFFDF6.toInt()) + paintedSurfaces +
                com.moez.QKSMS.common.theme.ThemePacks.all.map { it.surface }
        // Ink that would vanish on this pack: white/cream on light packs, near-black on dark ones
        val badInk = (if (spec.dark) setOf(0xFF1C1C1C.toInt(), 0xFF000000.toInt(), 0xFF111111.toInt())
                     else setOf(0xFFFFFFFF.toInt(), 0xFFF2F0E6.toInt(), 0xFFB0B0B0.toInt())) +
                // ink painted for an earlier pack of the other kind
                paintedInk.filter { com.moez.QKSMS.common.theme.contrastRatio(it, spec.background) < 3.0 } +
                com.moez.QKSMS.common.theme.ThemePacks.all.filter { it.dark != spec.dark }.map { it.textPrimary }
        val root = window.decorView
        fun onPlainSurface(v: View): Boolean {
            var p: View? = v
            while (p != null) {
                val bg = p.background
                // Ripples / state selectors (selectableItemBackground rows in Settings,
                // Blocking and the drawer) are transparent at rest: look through them.
                val seeThrough = bg is android.graphics.drawable.RippleDrawable ||
                        bg is android.graphics.drawable.StateListDrawable
                if (bg != null && !seeThrough && bg !is android.graphics.drawable.ColorDrawable) return false
                if (bg is android.graphics.drawable.ColorDrawable && bg.alpha > 0) return true
                p = p.parent as? View
            }
            return true
        }
        fun recolor(v: View) {
            (v.background as? android.graphics.drawable.ColorDrawable)?.let { d ->
                when (d.color) {
                    in bgFroms -> if (d.color != spec.background) v.setBackgroundColor(spec.background)
                    in cardFroms -> if (d.color != spec.surface) v.setBackgroundColor(spec.surface)
                }
            }
            if (v is android.widget.TextView && v.currentTextColor in badInk && onPlainSurface(v)) {
                v.setTextColor(if (v.currentTextColor == 0xFFB0B0B0.toInt()) spec.textSecondary else spec.textPrimary)
            }
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) recolor(v.getChildAt(i))
        }
        recolor(root)
        paintedBackgrounds += spec.background
        paintedSurfaces += spec.surface
        paintedInk += spec.textPrimary
        toolbar?.navigationIcon?.mutate()?.setTint(spec.textPrimary)
        // The layout listener always repaints with the latest pack. It used to keep the
        // first call's colours, so a theme picked while the picker was open was painted
        // and then put back to the old colour on the next layout.
        packLayoutRepaint = {
            recolor(root)
            toolbar?.navigationIcon?.mutate()?.setTint(spec.textPrimary)
        }
        // One listener per activity: repaints while the picker is open must not stack more
        if (!packLayoutListenerAdded) {
            packLayoutListenerAdded = true
            root.viewTreeObserver.addOnGlobalLayoutListener { packLayoutRepaint?.invoke() }
        }
    }

    private var packLayoutListenerAdded = false
    /** Repaint of the pack that is active now, used by the layout listener. */
    private var packLayoutRepaint: (() -> Unit)? = null

    /** Menu items that draw their own multi-layer zine icon and should not be flat-tinted. */
    open fun getUntintedMenuItems(): List<Int> = emptyList()

    open fun getColoredMenuItems(): List<Int> {
        return listOf()
    }

    /**
     * This can be overridden in case an activity does not want to use the default themes.
     *
     * The theme follows the active pack's [ThemeSpec.dark] flag, not just the OLED setting:
     * a light pack (Paper Terminal, Bubblegum) must get a light window, otherwise the app
     * paints dark text on a black background. [black] still selects the true-black dark
     * style for the dark packs.
     */
    open fun getActivityThemeRes(black: Boolean): Int {
        return when {
            AppComponentManager.isLightTheme(this) -> R.style.AppTheme_Light
            black -> R.style.AppTheme_Black
            else -> R.style.AppTheme
        }
    }

}