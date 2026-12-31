package com.moez.QKSMS.feature.tools

import androidx.core.content.res.ResourcesCompat
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.preference.PreferenceManager
import android.telephony.PhoneNumberUtils
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import android.text.InputType
import android.view.View
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.moez.QKSMS.R
import com.moez.QKSMS.common.base.QkThemedActivity
import com.moez.QKSMS.common.util.MissedCalls
import com.moez.QKSMS.common.util.TopicRules
import com.moez.QKSMS.common.util.UrlCleaner
import com.moez.QKSMS.common.util.extensions.dismissKeyboard
import com.moez.QKSMS.common.util.extensions.resolveThemeAttribute
import com.moez.QKSMS.common.util.extensions.setBackgroundTint
import com.moez.QKSMS.common.widget.ZineUi
import com.moez.QKSMS.feature.compose.ComposeActivity
import com.moez.QKSMS.feature.demo.DemoComposeActivity
import com.moez.QKSMS.model.Conversation
import com.moez.QKSMS.manager.PermissionManager
import com.moez.QKSMS.repository.BlockingRepository
import com.moez.QKSMS.repository.ConversationRepository
import com.moez.QKSMS.util.Preferences
import com.uber.autodispose.android.lifecycle.scope
import com.uber.autodispose.autoDisposable
import dagger.android.AndroidInjection
import io.reactivex.Single
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.schedulers.Schedulers
import io.realm.Realm
import kotlinx.android.synthetic.main.container_activity.*
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import javax.inject.Inject

/**
 * P-SMS tools: spam manager, blocked-list backup and the strip-link-trackers test.
 *
 * Realm refuses write transactions on the main thread, so every action goes through [work].
 */
class ToolsActivity : QkThemedActivity() {

    companion object {
        const val EXTRA_MODE = "mode"
        const val MODE_SPAM = "spam"
        const val MODE_BLOCKED = "blocked"
        const val MODE_LINKS = "links"
        private const val REQ_EXPORT = 71
        private const val REQ_IMPORT = 72
        private const val STATE_FILTER = "filter"
        private const val STATE_SELECTED = "selected"
        private const val PREF_OWN_NUMBER = "tracker_test_number"
    }

    @Inject lateinit var conversations: ConversationRepository
    @Inject lateinit var blockingRepo: BlockingRepository
    @Inject lateinit var permissions: PermissionManager

    private val ui by lazy { ZineUi(this, colors) }
    private lateinit var root: LinearLayout
    private val mode by lazy { intent.getStringExtra(EXTRA_MODE) ?: MODE_SPAM }

    override fun onCreate(savedInstanceState: Bundle?) {
        AndroidInjection.inject(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.container_activity)
        toolbarTitle.setBackgroundResource(R.drawable.cz_9_slab_tintable)
        toolbarTitle.setBackgroundTint(colors.theme().theme)
        toolbarTitle.setTextColor(colors.theme().textPrimary)
        toolbarTitle.textSize = 24f
        showBackButton(true)

        root = ui.column().apply { setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(24)) }
        container.addView(ScrollView(this).apply { addView(root) })

        savedInstanceState?.let { state ->
            filter = SpamFilter.valueOf(state.getString(STATE_FILTER) ?: SpamFilter.SPAM.name)
            selected += state.getLongArray(STATE_SELECTED)?.toList().orEmpty()
        }
        when (mode) {
            MODE_BLOCKED -> { title = "Block list"; renderBlockedTools() }
            MODE_LINKS -> { title = "Link trackers"; renderLinks() }
            else -> title = "Spam"
        }
    }

    override fun onResume() {
        super.onResume()
        if (mode == MODE_SPAM) loadSpam()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_FILTER, filter.name)
        outState.putLongArray(STATE_SELECTED, selected.toLongArray())
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    /** Runs [job] off the main thread and hands its result back on it. */
    private fun <T : Any> work(job: () -> T, done: (T) -> Unit) {
        Single.fromCallable(job)
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .autoDisposable(scope())
                .subscribe(done, { error ->
                    Timber.e(error)
                    toast("That didn't work: " + (error.message ?: error.javaClass.simpleName))
                })
    }

    // ---------------- Spam ----------------

    private enum class SpamFilter(val label: String, val topic: TopicRules.Topic?) {
        SPAM("SPAM", TopicRules.Topic.SPAM),
        DELIVERIES("DELIVERIES", TopicRules.Topic.DELIVERY),
        PINCODES("PINCODES", TopicRules.Topic.PINCODE),
        ADVERTS("ADVERTS", TopicRules.Topic.ADVERT),
        OTHER("OTHER", TopicRules.Topic.OTHER),
        MISSED_CALLS("MISSED CALLS", TopicRules.Topic.MISSED_CALL),
        NOT_SPAM("MARKED NOT SPAM", null);

        fun matches(row: SpamRow) = when (this) {
            NOT_SPAM -> row.notSpam
            // Also missed-call alerts that the spam rules put under SPAM
            MISSED_CALLS -> row.topic == topic || MissedCalls.isMissedCall(TopicRules.senderLabel(row.sender, row.addresses), row.snippet)
            else -> row.topic == topic
        }
    }

    private val spam: SpamActions by lazy {
        if (prefs.demoMode.get()) DemoSpamActions(applicationContext)
        else SpamManager.create(applicationContext, conversations, blockingRepo)
    }
    private var filter = SpamFilter.SPAM
    private val selected = mutableSetOf<Long>()
    private var allRows = listOf<SpamRow>()

    private fun loadSpam() = work({ spam.rows() }) { rows ->
        allRows = rows
        selected.retainAll(rows.map { it.id })
        renderSpam()
    }

    private fun renderSpam() {
        val rows = allRows.filter(filter::matches)
        root.removeAllViews()

        val rules = TopicRules.enabledSpamRules(this)
        root.addView(ui.card(
                ui.heading("AUTO SPAM RULES"),
                ui.text("Runs on this phone only. Nothing is uploaded.", 13f, ui.spec.textSecondary),
                ruleRow("Spam words (prizes, loans, crypto…)", "keywords", rules),
                ruleRow("Links from unknown numbers", "links", rules)), ui.block())

        val chips = LinearLayout(this)
        SpamFilter.values().forEach { f ->
            chips.addView(ui.chip(f.label + " " + allRows.count(f::matches), f == filter) {
                filter = f
                selected.clear()
                renderSpam()
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { marginEnd = ui.dp(6) })
        }
        root.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(chips)
        }, ui.block(12))

        val everything = rows.isNotEmpty() && rows.all { it.id in selected }
        root.addView(ui.row(
                ui.button("BLOCK") { blockSelected() },
                if (filter == SpamFilter.SPAM) ui.button("NOT SPAM", primary = false) { mark(spam = false) }
                else ui.button("MARK SPAM", primary = false) { mark(spam = true) }), ui.block(12))
        root.addView(ui.row(
                ui.button("PURGE", primary = false) { purgeSelected() },
                ui.button(if (everything) "CLEAR" else "SELECT ALL", primary = false) {
                    if (everything) selected.clear() else selected += rows.map { it.id }
                    renderSpam()
                }), ui.block(8))
        root.addView(ui.text(if (selected.isEmpty()) "Tick conversations, then pick an action." else "${selected.size} selected",
                13f, ui.spec.textSecondary), ui.block(8))

        if (rows.isEmpty()) {
            root.addView(ui.card(ui.heading("ALL CLEAR"), ui.text("Nothing in this list.", 14f)), ui.block(10))
        }
        rows.forEach { row -> root.addView(spamCard(row), ui.block(8)) }
    }

    private fun ruleRow(label: String, rule: String, rules: Set<String>): LinearLayout {
        val on = rule in rules
        return LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, ui.dp(10), 0, 0)
            addView(ui.tick(on).apply { contentDescription = if (on) "On" else "Off" })
            addView(ui.text(label, 15f).apply { setPadding(ui.dp(12), 0, 0, 0) })
            setOnClickListener {
                TopicRules.setSpamRule(this@ToolsActivity, rule, !on)
                loadSpam()
            }
        }
    }

    private fun spamCard(row: SpamRow): LinearLayout {
        val tick = ui.tick(row.id in selected)
        return ui.card().apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(tick)
            addView(ui.column(
                    ui.text(row.sender, 17f, font = R.font.zine_label),
                    ui.text(row.snippet, 14f, ui.spec.textSecondary).apply { maxLines = 2 }
            ).apply { setPadding(ui.dp(12), 0, ui.dp(8), 0) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(ui.chip("OPEN", false) { open(row) })
            setOnClickListener {
                if (!selected.remove(row.id)) selected += row.id
                renderSpam()
            }
        }
    }

    private fun open(row: SpamRow) {
        startActivity(if (prefs.demoMode.get()) {
            Intent(this, DemoComposeActivity::class.java).putExtra(DemoComposeActivity.EXTRA_CONVO_ID, row.id.toInt())
        } else {
            Intent(this, ComposeActivity::class.java).putExtra("threadId", row.id)
        })
    }

    private fun chosen(): List<SpamRow>? = allRows.filter { it.id in selected }
            .ifEmpty { toast("Tick at least one conversation first"); null }

    private fun blockSelected() {
        val rows = chosen() ?: return
        work({ spam.block(rows) }) { senders ->
            toast("Blocked ${rows.size} conversation(s), ${senders} sender(s) on the block list")
            selected.clear()
            loadSpam()
        }
    }

    private fun mark(spam: Boolean) {
        val ids = chosen()?.map { it.id } ?: return
        work({ if (spam) this.spam.markSpam(ids) else this.spam.markNotSpam(ids) }) {
            toast("${ids.size} marked as " + if (spam) "spam" else "not spam")
            selected.clear()
            loadSpam()
        }
    }

    private fun purgeSelected() {
        val ids = chosen()?.map { it.id } ?: return
        ui.confirm("PURGE", "Delete ${ids.size} conversation(s) and every message in them? This can't be undone.", "DELETE") {
            work({ spam.purge(ids) }) {
                if (prefs.demoMode.get() || permissions.canWriteSms()) toast("${ids.size} conversation(s) deleted")
                else toast(getString(R.string.compose_delete_kept))
                selected.clear()
                loadSpam()
            }
        }
    }

    // ---------------- Blocked list backup ----------------

    private fun renderBlockedTools() {
        root.addView(ui.card(
                ui.heading("SAVE YOUR BLOCK LIST"),
                ui.text("Writes blocked numbers and blocked conversations to a file you choose.", 14f).apply { setPadding(0, ui.dp(4), 0, ui.dp(10)) },
                ui.button("EXPORT") {
                    startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "application/json"
                        putExtra(Intent.EXTRA_TITLE, "psms-blocked-list.json")
                    }, REQ_EXPORT)
                }), ui.block())
        root.addView(ui.card(
                ui.heading("BRING IT BACK"),
                ui.text("Adds everything in a saved file to this phone's block list.", 14f).apply { setPadding(0, ui.dp(4), 0, ui.dp(10)) },
                ui.button("IMPORT", primary = false) {
                    startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                    }, REQ_IMPORT)
                }), ui.block(12))
        root.addView(ui.text("Select all, bulk delete and bulk block are in the menu of the Blocked messages screen.", 13f, ui.spec.textSecondary), ui.block(12))
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (resultCode != Activity.RESULT_OK) return
        when (requestCode) {
            REQ_EXPORT -> work({ exportBlocked(uri) }) { toast("Block list exported") }
            REQ_IMPORT -> work({ importBlocked(uri) }) { (numbers, threads) ->
                toast("Restored $numbers number(s) and $threads conversation(s)")
            }
        }
    }

    private fun exportBlocked(uri: Uri) {
        val json = Realm.getDefaultInstance().use { realm ->
            realm.refresh()
            JSONObject()
                    .put("format", "psms-blocked-list-1")
                    .put("numbers", JSONArray(realm.where(com.moez.QKSMS.model.BlockedNumber::class.java).findAll().map { it.address }))
                    .put("blockedConversationAddresses", JSONArray(realm.where(Conversation::class.java)
                            .equalTo("blocked", true).findAll().mapNotNull { it.recipients.firstOrNull()?.address }))
                    // Every recipient of each blocked chat, so blocked groups can be restored (T8)
                    .put("blockedConversations", JSONArray(realm.where(Conversation::class.java)
                            .equalTo("blocked", true).findAll().map { c -> JSONArray(c.recipients.map { it.address }) }))
        }
        // "wt" truncates an older, longer file (T8)
        val stream = contentResolver.openOutputStream(uri, "wt") ?: throw java.io.IOException("Couldn't open that file")
        stream.use { it.write(json.toString(2).toByteArray()) }
    }

    private fun importBlocked(uri: Uri): Pair<Int, Int> {
        val stream = contentResolver.openInputStream(uri) ?: throw java.io.IOException("Couldn't open that file")
        val json = JSONObject(stream.bufferedReader().use { it.readText() })
        fun strings(key: String) = json.optJSONArray(key)?.let { array -> (0 until array.length()).map(array::getString) }.orEmpty()

        val numbers = strings("numbers").filter { it.isNotBlank() }.distinct()
        if (numbers.isNotEmpty()) blockingRepo.blockNumber(*numbers.toTypedArray())

        val wanted = strings("blockedConversationAddresses").toSet()
        val ids = Realm.getDefaultInstance().use { realm ->
            realm.refresh()
            realm.where(Conversation::class.java).findAll()
                    .filter { c -> c.recipients.size == 1 && c.recipients.any { it.address in wanted } }
                    .map { it.id }
        }
        // Blocked groups: match a chat whose recipients are exactly the exported set (T8)
        val groups = json.optJSONArray("blockedConversations")?.let { array ->
            (0 until array.length()).mapNotNull { i ->
                array.optJSONArray(i)?.let { g -> (0 until g.length()).map(g::getString).toSet() }
            }
        }.orEmpty().filter { it.size > 1 }
        val groupIds = if (groups.isEmpty()) emptyList() else Realm.getDefaultInstance().use { realm ->
            realm.refresh()
            realm.where(Conversation::class.java).findAll()
                    .filter { c -> c.recipients.size > 1 && c.recipients.map { it.address }.toSet() in groups }
                    .map { it.id }
        }
        val allIds = (ids + groupIds).distinct()
        if (allIds.isNotEmpty()) conversations.markBlocked(allIds, Preferences.BLOCKING_MANAGER_QKSMS, null)
        return numbers.size to allIds.size
    }

    // ---------------- Link trackers ----------------

    private val samples = UrlCleaner.SAMPLES

    private fun input(hint: String, type: Int) = EditText(this).apply {
        this.hint = hint
        inputType = type
        textSize = 16f
        typeface = ResourcesCompat.getFont(this@ToolsActivity, R.font.zine_body)
        setTextColor(ui.spec.textPrimary)
        setHintTextColor(ui.spec.textSecondary)
        setBackgroundResource(resolveThemeAttribute(R.attr.czCardBox))
        setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12))
    }

    private fun renderLinks() {
        // 1. Instant check, no SMS involved
        val link = input("Paste a link", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI).apply { setText(samples.first()) }
        val result = ui.text("", 15f, font = R.font.zine_label).apply { setTextIsSelectable(true) }
        val removed = ui.text("", 13f, ui.spec.textSecondary)
        fun strip() {
            val before = link.text.toString().trim()
            val after = UrlCleaner.cleanText(before)
            val names = UrlCleaner.trackersIn(before)
            result.visibility = View.VISIBLE
            removed.visibility = View.VISIBLE
            result.text = after
            removed.text = if (after == before) "No trackers found. The link is unchanged." else "Removed: " + names.joinToString(", ")
        }
        root.addView(ui.card(
                ui.heading("TRY IT HERE"),
                ui.text("Takes out only the tracking part. The link itself stays and still works. No message is sent.", 14f, ui.spec.textSecondary).apply { setPadding(0, 0, 0, ui.dp(8)) },
                link,
                ui.button("STRIP TRACKERS") { dismissKeyboard(); strip() },
                result.apply { setPadding(0, ui.dp(10), 0, 0); visibility = View.GONE },
                removed.apply { visibility = View.GONE }), ui.block())

        // 2. Real SMS to the user's own number
        val number = input("Your own mobile number", InputType.TYPE_CLASS_PHONE).apply {
            setText(PreferenceManager.getDefaultSharedPreferences(this@ToolsActivity).getString(PREF_OWN_NUMBER, null) ?: ownNumber() ?: "")
        }
        root.addView(ui.card(
                ui.heading("TEXT YOURSELF"),
                ui.text("Sends the four sample links to your own number. They show up in the chat with only the tracking part gone, and still open. "
                        + "Your network may charge for the text.", 14f, ui.spec.textSecondary).apply { setPadding(0, 0, 0, ui.dp(8)) },
                number,
                ui.button("SEND TEST SMS") { dismissKeyboard(); confirmTest(number.text.toString()) }), ui.block(12))

        // 3. Copy-paste examples
        root.addView(ui.heading("EXAMPLES"), ui.block(16))
        root.addView(ui.text("Tap one to load it into the box above.", 13f, ui.spec.textSecondary))
        samples.forEach { sample ->
            root.addView(ui.card(
                    ui.text("BEFORE", 11f, ui.spec.textSecondary, R.font.zine_label),
                    ui.text(sample, 14f),
                    ui.text("AFTER", 11f, ui.spec.textSecondary, R.font.zine_label).apply { setPadding(0, ui.dp(6), 0, 0) },
                    ui.text(UrlCleaner.clean(sample), 15f, font = R.font.zine_label)).apply {
                setOnClickListener {
                    link.setText(sample)
                    strip()
                    (root.parent as? ScrollView)?.smoothScrollTo(0, 0)
                }
            }, ui.block(8))
        }
    }

    /** Many SIMs don't store their own number, so this is only a starting value for the box. */
    @SuppressLint("MissingPermission", "HardwareIds")
    private fun ownNumber(): String? = try {
        @Suppress("DEPRECATION")
        (getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager).line1Number?.takeIf { it.isNotBlank() }
                ?: SubscriptionManager.from(this).activeSubscriptionInfoList?.mapNotNull { it.number }?.firstOrNull { it.isNotBlank() }
    } catch (e: Exception) {
        null
    }

    private fun confirmTest(raw: String) {
        val number = PhoneNumberUtils.stripSeparators(raw.trim())
        // Full-length numbers only, so a typo can't text a premium short code
        if (!PhoneNumberUtils.isGlobalPhoneNumber(number) || number.count { it.isDigit() } !in 9..15) {
            toast("Enter your full mobile number, for example +44 7…")
            return
        }
        ui.confirm("SEND TEST?", "One text with four sample links goes to $number. Make sure this is your own number.", "SEND") {
            PreferenceManager.getDefaultSharedPreferences(this).edit().putString(PREF_OWN_NUMBER, number).apply()
            try {
                val sms = SmsManager.getDefault()
                sms.sendMultipartTextMessage(number, null, sms.divideMessage(UrlCleaner.TEST_MESSAGE), null, null)
                toast("Test handed to your network. It should arrive in your inbox shortly.")
            } catch (e: Exception) {
                Timber.e(e)
                toast("Could not send the test: " + e.message)
            }
        }
    }
}
