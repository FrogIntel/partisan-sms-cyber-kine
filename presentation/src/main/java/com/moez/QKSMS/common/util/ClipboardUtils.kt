package com.moez.QKSMS.common.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import com.moez.QKSMS.receiver.ClipboardClearReceiver

/**
 * Copies text for the app and remembers it, so it can be cleared later if it is still the
 * clip the app copied. Settings > Clear copied text chooses the delay: off, 1, 4 or 10 minutes.
 */
object ClipboardUtils {

    private const val STORE = "clipboard_clear"
    private const val KEY_TEXT = "text"
    private const val KEY_AT = "at"
    private const val REQUEST = 4155

    /** Minutes for each choice index: Off, 1, 4, 10. */
    val CHOICES = intArrayOf(0, 1, 4, 10)
    const val DEFAULT_CHOICE = 2

    fun copy(context: Context, string: String) = copy(context, "SMS", string, sensitive = false)

    /** Keys are marked sensitive so keyboards hide the preview and skip clipboard history. */
    fun copyKey(context: Context, label: String, key: String) = copy(context, label, key, sensitive = true)

    private fun copy(context: Context, label: String, string: String, sensitive: Boolean) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(label, string)
        if (sensitive) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean("android.content.extra.IS_SENSITIVE", true)
                // Same key as ClipDescription.EXTRA_IS_SENSITIVE (API 33); this app compiles against API 29
                putBoolean("android.content.extra.IS_SENSITIVE", true)
            }
        }
        clipboard.setPrimaryClip(clip)
        context.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit()
                .putString(KEY_TEXT, string)
                .putLong(KEY_AT, System.currentTimeMillis())
                .apply()
        schedule(context)
    }

    private fun choiceMinutes(context: Context): Int {
        val choice = android.preference.PreferenceManager.getDefaultSharedPreferences(context)
                .getInt("clipboardClearChoice", DEFAULT_CHOICE)
        return CHOICES.getOrElse(choice) { CHOICES[DEFAULT_CHOICE] }
    }

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, ClipboardClearReceiver::class.java)
        return PendingIntent.getBroadcast(context, REQUEST, intent, PendingIntent.FLAG_UPDATE_CURRENT)
    }

    fun schedule(context: Context) {
        val store = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
        val at = store.getLong(KEY_AT, 0L)
        val minutes = choiceMinutes(context)
        if (at == 0L || minutes <= 0) return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val trigger = at + minutes * 60_000L
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pendingIntent(context))
            } else {
                alarmManager.set(AlarmManager.RTC_WAKEUP, trigger, pendingIntent(context))
            }
        } catch (e: Exception) {
            // Cleared the next time the app comes to the foreground instead
        }
    }

    /**
     * Clears the clipboard if it still holds what the app copied and the chosen delay has passed.
     * Android 10 and later only let the focused app read the clipboard, so in the background this
     * usually cannot check and leaves the clip for the next time the app is opened.
     */
    fun clearIfDue(context: Context) {
        val store = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
        val text = store.getString(KEY_TEXT, null) ?: return
        val at = store.getLong(KEY_AT, 0L)
        val minutes = choiceMinutes(context)
        if (minutes <= 0 || System.currentTimeMillis() < at + minutes * 60_000L) return
        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = clipboard.primaryClip ?: run { forget(context); return }
            val current = clip.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString() ?: return
            if (current == text) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) clipboard.clearPrimaryClip()
                else clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
            }
            forget(context)
        } catch (e: Exception) {
            // Clipboard not readable right now; try again later
        }
    }

    private fun forget(context: Context) {
        context.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
