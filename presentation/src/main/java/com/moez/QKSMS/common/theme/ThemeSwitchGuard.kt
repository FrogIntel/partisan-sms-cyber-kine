package com.moez.QKSMS.common.theme

/**
 * While the theme picker is on screen, theme changes are painted in place instead of recreating
 * the activity. Recreating takes seconds on slower phones and destroys the window, so a quick
 * next tap (for example white theme, the one to its left, white again) was delayed or cancelled
 * and the screen went black or ended on the wrong theme.
 */
object ThemeSwitchGuard {
    @Volatile var pickerVisible = false
    /** Set when a change while the picker was open needs a real recreate once it closes. */
    @Volatile var recreateWhenPickerCloses = false
    /** Picture of the screen just before the rebuild after the theme picker, faded out on the new screen. */
    @Volatile var snapshotBeforeRecreate: android.graphics.Bitmap? = null
    @Volatile var snapshotAt = 0L
    /** Screen the picture belongs to, so another screen that is rebuilt at the same time cannot take it. */
    @Volatile var snapshotOwner: String? = null
}
