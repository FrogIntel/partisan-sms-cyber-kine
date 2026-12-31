package com.moez.QKSMS.common.util

import android.content.Context
import android.content.SharedPreferences

/** Local custom portrait choices, per sender address or per group thread. */
object CustomPortraits {
    fun store(context: Context): SharedPreferences =
            context.applicationContext.getSharedPreferences("custom_portraits", Context.MODE_PRIVATE)

    fun defaultPrefs(context: Context): SharedPreferences =
            android.preference.PreferenceManager.getDefaultSharedPreferences(context.applicationContext)

    fun isDemo(context: Context): Boolean = defaultPrefs(context).getBoolean("demoMode", false)

    fun addressKey(address: String): String {
        val a = address.trim()
        val phone = a.any { it.isDigit() } && a.all { it.isDigit() || it in "+-(). " }
        return if (phone) "p:" + a.filter { it.isDigit() } else "a:" + a.lowercase()
    }

    fun sameAddress(a: String, b: String): Boolean {
        if (a == b) return true
        if (!a.startsWith("p:") || !b.startsWith("p:")) return false
        val x = a.substring(2)
        val y = b.substring(2)
        // Local and international forms of the same full number
        return x.length >= 9 && y.length >= 9 && x.takeLast(9) == y.takeLast(9)
    }

    fun keys(address: String?, contactNumbers: List<String> = emptyList(), threadId: Long = 0): List<String> {
        if (threadId != 0L) return listOf("t:$threadId")
        return (listOf(address.orEmpty()) + contactNumbers)
                .filter { it.isNotBlank() }
                .map(::addressKey)
                .distinct()
    }

    private fun matching(context: Context, key: String): List<String> {
        val all = store(context).all.keys
        if (key.startsWith("t:")) return if (key in all) listOf(key) else emptyList()
        return all.filter { it == key } + all.filter { it != key && !it.startsWith("t:") && sameAddress(it, key) }
    }

    fun drawable(context: Context, n: Int): Int =
            if (n in PortraitPicker.ALL) context.resources.getIdentifier(PortraitPicker.drawableName(n), "drawable", context.packageName) else 0

    fun get(context: Context, key: List<String>): Int? {
        if (isDemo(context)) return null
        val prefs = store(context)
        if (prefs.all.isEmpty()) return null
        for (k in key) {
            for (m in matching(context, k)) {
                val n = prefs.getInt(m, 0)
                if (n in PortraitPicker.ALL && drawable(context, n) != 0) return n
            }
        }
        return null
    }

    fun forAddress(context: Context, address: String?, contactNumbers: List<String> = emptyList()): Int? =
            get(context, keys(address, contactNumbers))

    fun forThread(context: Context, threadId: Long): Int? =
            if (threadId == 0L) null else get(context, listOf("t:$threadId"))

    fun save(context: Context, keys: List<String>, portrait: Int?) {
        if (keys.isEmpty() || isDemo(context)) return
        if (portrait != null && (portrait !in PortraitPicker.ALL || drawable(context, portrait) == 0)) return
        val edit = store(context).edit()
        keys.forEach { k -> matching(context, k).forEach { edit.remove(it) } }
        if (portrait != null) keys.forEach { edit.putInt(it, portrait) }
        edit.apply()
        runCatching {
            val manager = android.appwidget.AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(android.content.ComponentName(context, com.moez.QKSMS.feature.widget.WidgetProvider::class.java))
            if (ids.isNotEmpty()) manager.notifyAppWidgetViewDataChanged(ids, com.moez.QKSMS.R.id.conversations)
        }
    }
}
