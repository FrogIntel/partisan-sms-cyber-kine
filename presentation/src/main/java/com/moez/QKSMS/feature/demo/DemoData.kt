package com.moez.QKSMS.feature.demo

import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import com.moez.QKSMS.R

data class DemoMessage(
    val text: String,
    val isMe: Boolean,
    val timestamp: String = "",
    @DrawableRes val imageRes: Int? = null
)

data class DemoConversation(
    val id: Int,
    val name: String,
    val snippet: String,
    val time: String,
    val unread: Boolean,
    @DrawableRes val avatarRes: Int,
    @ColorRes val plateColorRes: Int,
    val messages: MutableList<DemoMessage>,
    /** Invented sender id or a number from the range Ofcom reserves for fiction. */
    val address: String = name,
    val folder: DemoFolder = DemoFolder.INBOX
)

enum class DemoFolder { INBOX, ARCHIVED, LOCKED, BLOCKED, SCHEDULED }

/** Invented chaff for Demo Mode. It lives in memory only, so every change resets with the app. */
object DemoData {

    private val store: MutableList<DemoConversation> by lazy { (starters() + chaff()).toMutableList() }

    val markedSpam = mutableSetOf<Long>()
    val notSpam = mutableSetOf<Long>()

    fun inFolder(folder: DemoFolder): List<DemoConversation> = synchronized(store) { store.filter { it.folder == folder } }

    fun byId(id: Int): DemoConversation = synchronized(store) { store.find { it.id == id } ?: store.first() }

    fun move(id: Int, folder: DemoFolder) = synchronized(store) {
        val index = store.indexOfFirst { it.id == id }
        if (index >= 0) store[index] = store[index].copy(folder = folder)
    }

    fun remove(id: Int) { synchronized(store) { if (store.size > 1) store.removeAll { it.id == id } } }

    private fun chaff(): List<DemoConversation> = listOf(
        DemoConversation(6, "PARCEL FOX", "Your parcel is out for delivery, 2 stops away.", "9:05 AM", true,
                R.drawable.avatar_zine_12, R.color.zine_orange, mutableListOf(
                DemoMessage("Order received. We'll text when it ships.", false, "MONDAY"),
                DemoMessage("Your parcel has shipped. Tracking: FOX-0000-DEMO", false, "TUESDAY"),
                DemoMessage("Your parcel is out for delivery, 2 stops away.", false, "9:05 AM")),
                address = "PARCELFOX", folder = DemoFolder.INBOX),
        DemoConversation(7, "Locker 88", "Parcel ready in locker 88. Collect within 3 days.", "YESTERDAY", false,
                R.drawable.avatar_zine_13, R.color.zine_orange, mutableListOf(
                DemoMessage("Parcel ready in locker 88. Collect within 3 days.", false, "YESTERDAY")),
                address = "LOCKER88", folder = DemoFolder.INBOX),
        DemoConversation(8, "NOODLE CAT", "Rider Kenji is on the way with your order.", "SUNDAY", false,
                R.drawable.avatar_zine_14, R.color.zine_lime, mutableListOf(
                DemoMessage("Your order is in the kitchen.", false, "SUNDAY"),
                DemoMessage("Rider Kenji is on the way with your order.", false, "SUNDAY")),
                address = "NOODLECAT", folder = DemoFolder.INBOX),
        DemoConversation(9, "VAULT 9", "Your one-time code is 000123. Never share it.", "8:58 AM", true,
                R.drawable.avatar_zine_15, R.color.zine_lime, mutableListOf(
                DemoMessage("Your one-time code is 000123. Never share it.", false, "8:58 AM")),
                address = "VAULT9", folder = DemoFolder.INBOX),
        DemoConversation(10, "PixelPass", "PixelPass verification code: 445566", "YESTERDAY", false,
                R.drawable.avatar_zine_17, R.color.zine_pink, mutableListOf(
                DemoMessage("PixelPass verification code: 112233", false, "MONDAY"),
                DemoMessage("PixelPass verification code: 445566", false, "YESTERDAY")),
                address = "PIXELPASS", folder = DemoFolder.INBOX),
        DemoConversation(11, "NEON MART", "Midnight sale: 30% off all lamps. Reply STOP to end.", "8:30 AM", false,
                R.drawable.avatar_zine_19, R.color.zine_orange, mutableListOf(
                DemoMessage("Midnight sale: 30% off all lamps. Reply STOP to end.", false, "8:30 AM")),
                address = "NEONMART", folder = DemoFolder.INBOX),
        DemoConversation(12, "RAMEN BAR", "2-for-1 voucher this Friday only.", "TUESDAY", false,
                R.drawable.avatar_zine_18, R.color.zine_pink, mutableListOf(
                DemoMessage("2-for-1 voucher this Friday only.", false, "TUESDAY")),
                address = "RAMENBAR", folder = DemoFolder.INBOX),
        DemoConversation(13, "+44 7700 900142", "WINNER! Claim now: prize.example.com/win", "8:12 AM", true,
                R.drawable.avatar_zine_22, R.color.zine_pink, mutableListOf(
                DemoMessage("WINNER! Claim now: prize.example.com/win", false, "8:12 AM")),
                address = "+44 7700 900142", folder = DemoFolder.INBOX),
        DemoConversation(14, "+44 7700 900177", "Unpaid parcel fee. Pay at fee.example.net/pay", "7:49 AM", true,
                R.drawable.avatar_zine_22, R.color.zine_orange, mutableListOf(
                DemoMessage("Unpaid parcel fee. Pay at fee.example.net/pay", false, "7:49 AM")),
                address = "+44 7700 900177", folder = DemoFolder.INBOX),
        DemoConversation(15, "+44 7700 900188", "Crypto bot made 900% today. Risk free!", "MONDAY", false,
                R.drawable.avatar_zine_23, R.color.zine_lime, mutableListOf(
                DemoMessage("Crypto bot made 900% today. Risk free!", false, "MONDAY")),
                address = "+44 7700 900188", folder = DemoFolder.INBOX),
        DemoConversation(16, "Mum (demo)", "Bring a coat, it's freezing x", "TUESDAY", false,
                R.drawable.avatar_zine_24, R.color.zine_pink, mutableListOf(
                DemoMessage("Bring a coat, it's freezing x", false, "TUESDAY"),
                DemoMessage("Already wearing two", true, "TUESDAY")),
                address = "+44 7700 900111", folder = DemoFolder.INBOX),
        DemoConversation(17, "Band Chat", "Rehearsal moved to the basement.", "12 NOV", false,
                R.drawable.avatar_zine_29, R.color.zine_pink, mutableListOf(
                DemoMessage("Who has the spare amp?", false, "12 NOV"),
                DemoMessage("Me. It hums a bit.", true, "12 NOV"),
                DemoMessage("Rehearsal moved to the basement.", false, "12 NOV")),
                address = "demo-band", folder = DemoFolder.ARCHIVED),
        DemoConversation(18, "Flat Viewing", "Keys are with the caretaker, floor 3.", "3 NOV", false,
                R.drawable.avatar_zine_25, R.color.zine_orange, mutableListOf(
                DemoMessage("Is the flat still available?", true, "3 NOV"),
                DemoMessage("Keys are with the caretaker, floor 3.", false, "3 NOV")),
                address = "+44 7700 900121", folder = DemoFolder.ARCHIVED),
        DemoConversation(19, "Dentist Desk", "Reminder: check-up Tuesday 10:15.", "28 OCT", false,
                R.drawable.avatar_zine_27, R.color.zine_lime, mutableListOf(
                DemoMessage("Reminder: check-up Tuesday 10:15.", false, "28 OCT")),
                address = "DENTISTDESK", folder = DemoFolder.ARCHIVED),
        DemoConversation(20, "Kit Returns", "Your return was delivered. Thanks!", "20 OCT", false,
                R.drawable.avatar_zine_13, R.color.zine_orange, mutableListOf(
                DemoMessage("Your return was delivered. Thanks!", false, "20 OCT")),
                address = "KITRETURNS", folder = DemoFolder.ARCHIVED),
        DemoConversation(21, "Raven", "Key verified. Safe to talk.", "9:31 AM", true,
                R.drawable.avatar_zine_09, R.color.zine_lime, mutableListOf(
                DemoMessage("Read me the last four of your key.", false, "9:28 AM"),
                DemoMessage("K7-Q2", true, "9:29 AM"),
                DemoMessage("Key verified. Safe to talk.", false, "9:31 AM")),
                address = "demo-raven", folder = DemoFolder.LOCKED),
        DemoConversation(22, "Night Desk", "Drop point changed. Same time.", "YESTERDAY", false,
                R.drawable.avatar_zine_28, R.color.zine_pink, mutableListOf(
                DemoMessage("Drop point changed. Same time.", false, "YESTERDAY"),
                DemoMessage("Understood.", true, "YESTERDAY")),
                address = "demo-night", folder = DemoFolder.LOCKED),
        DemoConversation(23, "Archive Zero", "Files wiped on both ends.", "MONDAY", false,
                R.drawable.avatar_zine_16, R.color.zine_orange, mutableListOf(
                DemoMessage("Files wiped on both ends.", false, "MONDAY")),
                address = "demo-zero", folder = DemoFolder.LOCKED),
        DemoConversation(24, "+44 7700 900150", "Your loan is approved. Act now!", "SUNDAY", false,
                R.drawable.avatar_zine_22, R.color.zine_orange, mutableListOf(
                DemoMessage("Your loan is approved. Act now!", false, "SUNDAY")),
                address = "+44 7700 900150", folder = DemoFolder.BLOCKED),
        DemoConversation(25, "LUCKY SPIN", "50 free casino spins inside", "SATURDAY", false,
                R.drawable.avatar_zine_22, R.color.zine_pink, mutableListOf(
                DemoMessage("50 free casino spins inside", false, "SATURDAY")),
                address = "LUCKYSPIN", folder = DemoFolder.BLOCKED),
        DemoConversation(26, "+44 7700 900166", "Your account is suspended. Verify your account.", "FRIDAY", false,
                R.drawable.avatar_zine_23, R.color.zine_lime, mutableListOf(
                DemoMessage("Your account is suspended. Verify your account.", false, "FRIDAY")),
                address = "+44 7700 900166", folder = DemoFolder.BLOCKED),
        DemoConversation(27, "Maya K", "Happy birthday!! Cake at 8", "SAT 09:00", false,
                R.drawable.avatar_zine_02, R.color.zine_pink, mutableListOf(
                DemoMessage("Happy birthday!! Cake at 8", true, "SAT 09:00")),
                address = "demo-maya", folder = DemoFolder.SCHEDULED),
        DemoConversation(28, "Dentist Desk", "Can I move my slot to the afternoon?", "MON 08:30", false,
                R.drawable.avatar_zine_27, R.color.zine_lime, mutableListOf(
                DemoMessage("Can I move my slot to the afternoon?", true, "MON 08:30")),
                address = "DENTISTDESK", folder = DemoFolder.SCHEDULED),
        DemoConversation(29, "Band Chat", "Van leaves at six. Don't be late.", "FRI 17:00", false,
                R.drawable.avatar_zine_29, R.color.zine_orange, mutableListOf(
                DemoMessage("Van leaves at six. Don't be late.", true, "FRI 17:00")),
                address = "demo-band", folder = DemoFolder.SCHEDULED),
        DemoConversation(30, "CALL ALERT", "You missed a call from +44 7700 900321 at 18:42.", "18:43", false,
                R.drawable.avatar_zine_06, R.color.zine_lime, mutableListOf(
                DemoMessage("You missed a call from +44 7700 900321 at 18:42.", false, "18:43")),
                address = "CALLALERT"),
    )

    private fun starters(): List<DemoConversation> = listOf(
        DemoConversation(
            id = 0,
            name = "Alex M",
            snippet = "Hey, did you get the files?",
            time = "9:40 AM",
            unread = true,
            avatarRes = R.drawable.avatar_zine_01,
            plateColorRes = R.color.zine_lime,
            messages = mutableListOf(
                DemoMessage("Drop is live. Verified SHA-256 on both archives.", false, "9:38 AM"),
                DemoMessage("Hey, did you get the files?", false, "9:40 AM"),
                DemoMessage("Got them — decrypted cleanly on the first pass.", true, "9:41 AM")
            )
        ),
        DemoConversation(
            id = 1,
            name = "Maya K",
            snippet = "Meet at 7? Usual spot.",
            time = "9:22 AM",
            unread = true,
            avatarRes = R.drawable.avatar_zine_02,
            plateColorRes = R.color.zine_pink,
            messages = mutableListOf(
                DemoMessage("Are we still on for the usual spot tonight?", false, "9:22 AM"),
                DemoMessage("Yeah, see you there at 7!", true, ""),
                DemoMessage("", true, "", imageRes = R.drawable.cz_demo_alley),
                DemoMessage("Perfect, can't wait!", false, "9:23 AM")
            )
        ),
        DemoConversation(
            id = 2,
            name = "Sam R",
            snippet = "Dude, you're not gonna believe this...",
            time = "YESTERDAY",
            unread = false,
            avatarRes = R.drawable.avatar_zine_03,
            plateColorRes = R.color.zine_lime,
            messages = mutableListOf(
                DemoMessage("Dude, you're not gonna believe this...", false, "YESTERDAY"),
                DemoMessage("Spill it — what happened?", true, "YESTERDAY")
            )
        ),
        DemoConversation(
            id = 3,
            name = "Delivery",
            snippet = "Your package is on the way.",
            time = "YESTERDAY",
            unread = false,
            avatarRes = R.drawable.avatar_zine_04,
            plateColorRes = R.color.zine_orange,
            messages = mutableListOf(
                DemoMessage("Your package is on the way. Drop box #14 unlocked.", false, "YESTERDAY")
            )
        ),
        DemoConversation(
            id = 4,
            name = "Chris",
            snippet = "Call when you can. Need to talk.",
            time = "YESTERDAY",
            unread = false,
            avatarRes = R.drawable.avatar_zine_05,
            plateColorRes = R.color.zine_lime,
            messages = mutableListOf(
                DemoMessage("Call when you can. Need to talk.", false, "YESTERDAY"),
                DemoMessage("Give me 10 mins, switching off the grid first.", true, "YESTERDAY")
            )
        ),
        DemoConversation(
            id = 5,
            name = "Elena",
            snippet = "Thanks! You're a lifesaver.",
            time = "MONDAY",
            unread = false,
            avatarRes = R.drawable.avatar_zine_02,
            plateColorRes = R.color.zine_pink,
            messages = mutableListOf(
                DemoMessage("Thanks! You're a lifesaver.", false, "MONDAY"),
                DemoMessage("Anytime — stay sharp.", true, "MONDAY")
            )
        )
    )
}
