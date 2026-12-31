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
package com.moez.QKSMS.feature.main

import android.Manifest
import android.animation.ObjectAnimator
import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.*
import androidx.appcompat.app.ActionBarDrawerToggle
import androidx.core.app.ActivityCompat
import androidx.core.view.GravityCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProviders
import androidx.recyclerview.widget.ItemTouchHelper
import com.google.android.material.snackbar.Snackbar
import com.jakewharton.rxbinding2.view.clicks
import com.jakewharton.rxbinding2.widget.textChanges
import com.moez.QKSMS.R
import com.moez.QKSMS.common.Navigator
import com.moez.QKSMS.common.androidxcompat.drawerOpen
import com.moez.QKSMS.common.base.QkThemedActivity
import com.moez.QKSMS.common.util.extensions.autoScrollToStart
import com.moez.QKSMS.common.util.extensions.dismissKeyboard
import com.moez.QKSMS.common.util.extensions.getColorCompat
import com.moez.QKSMS.common.util.extensions.crossfadeTo
import com.moez.QKSMS.common.util.extensions.neonRipple
import com.moez.QKSMS.common.util.extensions.zineVibrateTriple
import com.moez.QKSMS.model.Conversation
import android.widget.LinearLayout
import android.widget.TextView
import android.view.ViewGroup
import androidx.core.content.res.ResourcesCompat
import io.realm.Realm
import io.realm.RealmChangeListener
import io.realm.RealmResults
import io.realm.Sort
import com.moez.QKSMS.common.util.extensions.resolveThemeColor
import com.moez.QKSMS.common.util.extensions.scrapViews
import com.moez.QKSMS.common.util.extensions.setBackgroundTint
import com.moez.QKSMS.common.util.extensions.setTint
import com.moez.QKSMS.common.util.extensions.setVisible
import com.moez.QKSMS.common.util.extensions.setZinePressFeedback
import com.moez.QKSMS.common.widget.KeyInputDialog
import com.moez.QKSMS.feature.blocking.BlockingDialog
import com.moez.QKSMS.feature.changelog.ChangelogDialog
import com.moez.QKSMS.feature.conversations.ConversationItemTouchCallback
import com.moez.QKSMS.feature.conversations.ConversationsAdapter
import com.moez.QKSMS.common.util.TopicRules
import com.moez.QKSMS.common.widget.ZineUi
import com.moez.QKSMS.feature.demo.DemoConversationsAdapter
import com.moez.QKSMS.feature.demo.DemoFolder
import com.moez.QKSMS.feature.demo.DemoListActivity
import com.moez.QKSMS.feature.tools.ToolsActivity
import com.moez.QKSMS.manager.ChangelogManager
import com.moez.QKSMS.repository.SyncRepository
import com.uber.autodispose.android.lifecycle.scope
import com.uber.autodispose.autoDisposable
import dagger.android.AndroidInjection
import io.reactivex.Observable
import io.reactivex.disposables.CompositeDisposable
import io.reactivex.subjects.PublishSubject
import io.reactivex.subjects.Subject
import kotlinx.android.synthetic.main.drawer_view.*
import kotlinx.android.synthetic.main.main_activity.*
import kotlinx.android.synthetic.main.main_permission_hint.*
import kotlinx.android.synthetic.main.main_syncing.*
import javax.inject.Inject

class MainActivity : QkThemedActivity(), MainView {

    companion object {
        /** Length of the badge neon ripple (see neonRipple); the icon fade waits for it. */
        private const val RIPPLE_MS = 700L
    }

    @Inject lateinit var blockingDialog: BlockingDialog
    @Inject lateinit var disposables: CompositeDisposable
    @Inject lateinit var navigator: Navigator
    @Inject lateinit var conversationsAdapter: ConversationsAdapter
    @Inject lateinit var drawerBadgesExperiment: DrawerBadgesExperiment
    @Inject lateinit var searchAdapter: SearchAdapter
    @Inject lateinit var demoSearchAdapter: com.moez.QKSMS.feature.demo.DemoSearchAdapter
    @Inject lateinit var itemTouchCallback: ConversationItemTouchCallback
    @Inject lateinit var viewModelFactory: ViewModelProvider.Factory

    override val onNewIntentIntent: Subject<Intent> = PublishSubject.create()
    override val activityResumedIntent: Subject<Boolean> = PublishSubject.create()
    override val showGenerateKeyIntent: Subject<Boolean> = PublishSubject.create()
    override val queryChangedIntent by lazy { toolbarSearch.textChanges() }
    override val composeIntent by lazy { compose.clicks() }
    override val drawerOpenIntent: Observable<Boolean> by lazy {
        drawerLayout
                .drawerOpen(Gravity.START)
                .doOnNext { dismissKeyboard() }
    }
    override val homeIntent: Subject<Unit> = PublishSubject.create()
    override val navigationIntent: Observable<NavItem> by lazy {
        Observable.merge(listOf(
                backPressedSubject,
                inbox.clicks().map { NavItem.INBOX },
                archived.clicks().map { NavItem.ARCHIVED },
                drafts.clicks().map { NavItem.DRAFTS },
                tabInbox.clicks().map { NavItem.INBOX },
                tabArchive.clicks().map { NavItem.ARCHIVED },
                tabLocked.clicks().map { NavItem.LOCKED },
                tabBlocking.clicks().filter { !openDemo(DemoFolder.BLOCKED) }.map { NavItem.BLOCKED_MESSAGES },
                backup.clicks().map { NavItem.BACKUP },
                scheduled.clicks().filter { !openDemo(DemoFolder.SCHEDULED) }.map { NavItem.SCHEDULED },
                blocking.clicks().filter { !openDemo(DemoFolder.BLOCKED) }.map { NavItem.BLOCKING },
                settings.clicks().map { NavItem.SETTINGS },
                plus.clicks().map { NavItem.PLUS },
                help.clicks().map { NavItem.HELP },
                invite.clicks().map { NavItem.INVITE }))
    }
    override val optionsItemIntent: Subject<Int> = PublishSubject.create()
    override val plusBannerIntent by lazy { plusBanner.clicks() }
    override val dismissRatingIntent by lazy { rateDismiss.clicks() }
    override val rateIntent by lazy { rateOkay.clicks() }
    override val conversationsSelectedIntent by lazy { conversationsAdapter.selectionChanges }
    override val confirmDeleteIntent: Subject<List<Long>> = PublishSubject.create()
    override val swipeConversationIntent by lazy { itemTouchCallback.swipes }
    override val changelogMoreIntent by lazy { changelogDialog.moreClicks }
    override val undoArchiveIntent: Subject<Unit> = PublishSubject.create()
    override val snackbarButtonIntent: Subject<Unit> = PublishSubject.create()

    private val viewModel by lazy { ViewModelProviders.of(this, viewModelFactory)[MainViewModel::class.java] }
    private val demoConversationsAdapter by lazy { DemoConversationsAdapter(this) }
    private val toggle by lazy { ActionBarDrawerToggle(this, drawerLayout, toolbar, R.string.main_drawer_open_cd, 0) }
    private val itemTouchHelper by lazy { ItemTouchHelper(itemTouchCallback) }
    private val progressAnimator by lazy { ObjectAnimator.ofInt(syncingProgress, "progress", 0, 0) }
    private val changelogDialog by lazy { ChangelogDialog(this) }
    private val snackbar by lazy { findViewById<View>(R.id.snackbar) }
    private val syncing by lazy { findViewById<View>(R.id.syncing) }
    private val backPressedSubject: Subject<NavItem> = PublishSubject.create()

    override fun onCreate(savedInstanceState: Bundle?) {
        AndroidInjection.inject(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.main_activity)
        viewModel.bindView(this)
        onNewIntentIntent.onNext(intent)

        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE);

        (snackbar as? ViewStub)?.setOnInflateListener { _, _ ->
            snackbarButton.clicks()
                    .autoDisposable(scope(Lifecycle.Event.ON_DESTROY))
                    .subscribe(snackbarButtonIntent)
        }

        (syncing as? ViewStub)?.setOnInflateListener { _, _ ->
            syncingProgress?.progressTintList = ColorStateList.valueOf(theme.blockingFirst().theme)
            syncingProgress?.indeterminateTintList = ColorStateList.valueOf(theme.blockingFirst().theme)
        }

        compose.setZinePressFeedback()
        tabInbox.setZinePressFeedback()
        tabArchive.setZinePressFeedback()
        tabLocked.setZinePressFeedback()
        tabBlocking.setZinePressFeedback()
        listOf(inbox, archived, backup, scheduled, blocking, settings, help, invite).forEach { it.setZinePressFeedback() }
        setupFilters()
        setupUnreadBadge()
        zineUi.accentFill(lockedEmptyAction)
        lockedEmptyAction.setPadding(zineUi.dp(20), zineUi.dp(12), zineUi.dp(20), zineUi.dp(12))
        lockedEmptyAction.setZinePressFeedback()
        // The conversation list is drawn above the LOCKED empty state and swallows touches,
        // so the button never received taps. Keep the empty state on top (it is gone otherwise).
        lockedEmpty.bringToFront()
        lockedEmptyAction.clicks()
                .autoDisposable(scope(Lifecycle.Event.ON_DESTROY))
                .subscribe { showGenerateKeyDialog() }
        prefs.demoMode.asObservable()
                .autoDisposable(scope())
                .subscribe { demo ->
                    if (demo) {
                        if (recyclerView.adapter !== demoConversationsAdapter) recyclerView.adapter = demoConversationsAdapter
                        empty.isVisible = false
                    } else if (recyclerView.adapter === demoConversationsAdapter) {
                        recyclerView.adapter = conversationsAdapter
                    }
                }

        toggle.syncState()
        toolbar.setNavigationOnClickListener {
            dismissKeyboard()
            homeIntent.onNext(Unit)
        }

        itemTouchCallback.adapter = conversationsAdapter
        conversationsAdapter.autoScrollToStart(recyclerView)

        // Don't allow clicks to pass through the drawer layout
        drawer.clicks().autoDisposable(scope()).subscribe()

        prefs.autoColor.asObservable().skip(1).autoDisposable(scope()).subscribe { conversationsAdapter.notifyDataSetChanged() }

        // Cyber-Zine Pop: bind primary accent slabs dynamically to active theme color (defaults to acid-lime #C6F100)
        theme
                .autoDisposable(scope())
                .subscribe { t ->
                    syncingProgress?.progressTintList = ColorStateList.valueOf(t.theme)
                    syncingProgress?.indeterminateTintList = ColorStateList.valueOf(t.theme)
                    zineHeaderBrand.setBackgroundTint(t.theme)
                    zineHeaderTitle.setTextColor(t.textPrimary)
                    zineHeaderLock.setTint(t.textPrimary)
                    drawerHeaderBrand.setBackgroundTint(t.theme)
                    drawerHeaderTitle.setTextColor(t.textPrimary)
                    drawerHeaderLock.setTint(t.textPrimary)
                    zineUi.accentFill(compose)
                    composeLabel.setTextColor(t.textPrimary)
                    composeIcon.setTint(t.textPrimary)
                    conversationsAdapter.notifyDataSetChanged()
                    listOf(tabInbox, tabArchive, tabLocked, tabBlocking).forEach { tab ->
                        if (tab.isActivated) {
                            zineUi.accentFill(tab)
                        }
                    }
                    if (inbox.isActivated) {
                        zineUi.accentFill(inbox)
                        inboxLabel.setTextColor(t.textPrimary)
                    }
                    if (archived.isActivated) {
                        zineUi.accentFill(archived)
                        archivedLabel.setTextColor(t.textPrimary)
                    }
                }

        // These theme attributes don't apply themselves on API 21
        if (Build.VERSION.SDK_INT <= 22) {
            toolbarSearch.setBackgroundTint(resolveThemeColor(R.attr.bubbleColor))
        }
        if (prefs.globalEncryptionKey.get().isEmpty() && !conversationRepo.hasConversationEncryptionKey()) {
            Snackbar.make(drawerLayout, R.string.global_key_isnt_set, Snackbar.LENGTH_LONG)
                .setAction(R.string.global_key_set) { navigator.showGlobalKeysSettings() }
                .show()
        }
    }

    /** In Demo Mode, shows the invented version of a screen; returns false when demo is off. */
    private fun openDemo(folder: DemoFolder): Boolean {
        if (!prefs.demoMode.get()) return false
        startActivity(Intent(this, DemoListActivity::class.java).putExtra(DemoListActivity.EXTRA_FOLDER, folder.name))
        return true
    }

    /** Puts the invented list for this page on screen; returns false when demo is off. */
    private fun showDemo(folder: DemoFolder): Boolean {
        if (!prefs.demoMode.get()) return false
        demoConversationsAdapter.show(folder, if (folder == DemoFolder.LOCKED) "DEFAULT" else listFilter.topic?.name ?: listFilter.name)
        if (recyclerView.adapter !== demoConversationsAdapter) recyclerView.adapter = demoConversationsAdapter
        empty.isVisible = false
        return true
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent?.run(onNewIntentIntent::onNext)
    }

    // ---- Message list filters (DEFAULT keeps the stock layout and order) ----
    enum class ListFilter(val label: Int, val topic: TopicRules.Topic? = null) {
        DEFAULT(R.string.zine_filter_default), UNREAD(R.string.zine_filter_unread),
        ENCRYPTED(R.string.zine_filter_encrypted), CONTACTS(R.string.zine_filter_contacts),
        UNKNOWN(R.string.zine_filter_unknown),
        DELIVERIES(0, TopicRules.Topic.DELIVERY), PINCODES(0, TopicRules.Topic.PINCODE),
        ADVERTS(0, TopicRules.Topic.ADVERT), SPAM(0, TopicRules.Topic.SPAM)
    }

    private var listFilter = ListFilter.DEFAULT
    private var lastState: MainState? = null
    private val filterChips = mutableMapOf<ListFilter, TextView>()
    private var unreadResults: RealmResults<Conversation>? = null

    private val zineUi by lazy { ZineUi(this, colors) }
    private var advancedButton: TextView? = null

    private fun setupFilters() {
        fun add(chip: TextView) = zineFilterRow.addView(chip,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                        .apply { marginEnd = zineUi.dp(6) })

        // The topic filters live in their own popup window, not in this row
        advancedButton = zineUi.chip("ADVANCED", false) { showAdvancedFilters() }.also(::add)
        ListFilter.values().filter { it.topic == null }.forEach { f ->
            filterChips[f] = zineUi.chip(getString(f.label), false) { selectFilter(f) }.also(::add)
        }
        styleFilters()
        theme.autoDisposable(scope()).subscribe { styleFilters() }
    }

    private fun showAdvancedFilters() {
        // Counting each topic scans every conversation through the spam/topic rules, so the popup
        // opens straight away with the names only and the counts are filled in just after.
        val topicButtons = mutableListOf<Pair<ListFilter, TextView>>()
        val popup = zineUi.popup("ADVANCED FILTERS") { dialog ->
        addView(zineUi.text("Show only one kind of message.", 14f, zineUi.spec.textSecondary), zineUi.block(10))
        ListFilter.values().filter { it.topic != null }.forEach { f ->
            val button = zineUi.button(f.name, primary = f == listFilter) {
                dialog.dismiss()
                selectFilter(f)
            }
            topicButtons += f to button
            addView(button, zineUi.block(8))
        }
        addView(zineUi.row(
                zineUi.chip("SHOW ALL", false) { dialog.dismiss(); selectFilter(ListFilter.DEFAULT) },
                zineUi.chip("SPAM MANAGER", false) {
                    dialog.dismiss()
                    startActivity(Intent(this@MainActivity, ToolsActivity::class.java)
                            .putExtra(ToolsActivity.EXTRA_MODE, ToolsActivity.MODE_SPAM))
                },
                zineUi.chip("CLOSE", false) { dialog.dismiss() }), zineUi.block(14))
        }
        val fillCounts = Runnable {
            if (!popup.isShowing) return@Runnable
            val counts = countTopics()
            topicButtons.forEach { (f, button) -> button.text = f.name + "  (" + counts[f.topic!!] + ")" }
        }
        // Two posts: the first runs before the popup's first draw, the second after it
        val decor = popup.window?.decorView
        if (decor != null) decor.post { decor.post(fillCounts) } else fillCounts.run()
    }

    /**
     * Counts every topic in one pass over the conversations (each conversation is classified
     * once, not once per topic). Same result as counting each topic separately.
     */
    private fun countTopics(): Map<TopicRules.Topic, Int> {
        val topics = ListFilter.values().mapNotNull { it.topic }
        val counts = topics.associateWith { 0 }.toMutableMap()
        if (prefs.demoMode.get()) {
            topics.forEach { counts[it] = demoConversationsAdapter.count(it) }
            return counts
        }
        val page = lastState?.page
        val data = (page as? Inbox)?.data ?: (page as? Archived)?.data
        val loaded = data?.takeIf { it.isValid && it.isLoaded } ?: return counts
        val marked = TopicRules.markedSpam(this)
        val notSpam = TopicRules.notSpam(this)
        val rules = TopicRules.enabledSpamRules(this)
        loaded.forEach { c ->
            val topic = TopicRules.topicOf(c.id, TopicRules.senderLabel(c.getTitle(), c.recipients.map { it.address }), c.snippet ?: "", marked, notSpam, rules)
            if (topic in counts) counts[topic] = counts[topic]!! + 1
        }
        return counts
    }


    private fun topicMatcher(topic: TopicRules.Topic): (Conversation) -> Boolean {
        val marked = TopicRules.markedSpam(this)
        val notSpam = TopicRules.notSpam(this)
        val rules = TopicRules.enabledSpamRules(this)
        return { c -> TopicRules.topicOf(c.id, TopicRules.senderLabel(c.getTitle(), c.recipients.map { it.address }), c.snippet ?: "", marked, notSpam, rules) == topic }
    }

    private fun selectFilter(f: ListFilter) {
        if (f == listFilter) return
        listFilter = f
        styleFilters()
        demoConversationsAdapter.show(filter = f.topic?.name ?: f.name)
        lastState?.let { render(it) }
    }

    private fun styleFilters() {
        val topicActive = listFilter.topic != null
        advancedButton?.let { button ->
            button.text = if (topicActive) "ADVANCED: " + listFilter.name else "ADVANCED"
            zineUi.styleChip(button, topicActive)
        }
        filterChips.forEach { (f, chip) -> zineUi.styleChip(chip, f == listFilter) }
        // Swapping a chip's background resets its padding
        (filterChips.values + listOfNotNull(advancedButton)).forEach { chip ->
            chip.setPadding(zineUi.dp(10), zineUi.dp(9), zineUi.dp(10), zineUi.dp(9))
        }
    }

    private var filterSource: RealmResults<Conversation>? = null
    private val filterSourceListener = RealmChangeListener<RealmResults<Conversation>> {
        if (listFilter != ListFilter.DEFAULT) lastState?.let(::render)
    }

    /** Re-applies the filter when the page finishes loading or a message arrives. */
    private fun watchFilterSource(data: RealmResults<Conversation>?) {
        if (filterSource === data) return
        filterSource?.takeIf { it.isValid }?.removeChangeListener(filterSourceListener)
        filterSource = data?.takeIf { it.isValid }?.apply { addChangeListener(filterSourceListener) }
    }

    private fun filtered(data: RealmResults<Conversation>?): RealmResults<Conversation>? {
        watchFilterSource(data)
        if (data == null || listFilter == ListFilter.DEFAULT) return data
        // Page data comes from findAllAsync(): querying it before it has loaded, or after it
        // was invalidated by a tab switch, throws inside render() and kills the view's
        // subscriptions (every tab/drawer button goes dead). Never let a filter do that.
        if (!data.isValid || !data.isLoaded) return null // the listener above filters it once loaded
        return try {
            val matchesTopic = listFilter.topic?.let(::topicMatcher)
            val ids: Array<Long> = data.filter { c ->
                when (listFilter) {
                    ListFilter.UNREAD -> c.unread
                    ListFilter.ENCRYPTED -> c.encryptionKey.isNotEmpty()
                    ListFilter.CONTACTS -> c.recipients.any { it.contact != null }
                    ListFilter.UNKNOWN -> c.recipients.none { it.contact != null }
                    else -> matchesTopic?.invoke(c) ?: true
                }
            }.map { it.id }.toTypedArray()
            if (ids.isEmpty()) data.where().equalTo("id", -1L).findAll()
            else data.where().`in`("id", ids)
                    .sort(arrayOf("pinned", "draft", "lastMessage.date"),
                            arrayOf(Sort.DESCENDING, Sort.DESCENDING, Sort.DESCENDING)).findAll()
        } catch (e: Throwable) {
            data
        }
    }

    /** NEW starburst only when something is actually unread; otherwise a calm shield stamp. */
    private fun setupUnreadBadge() {
        // The top-right badge is a button, with a small neon ripple in the theme colour and
        // three quick vibration pulses:
        //  - shield (nothing unread): opens the Global Encryption Key screen
        //  - NEW starburst (unread threads): opens the first (oldest) unread conversation
        newBurst.isClickable = true
        newBurst.setOnClickListener {
            it.neonRipple(newBurst, colors.theme().theme)
            badgeRippleAt = android.os.SystemClock.elapsedRealtime()
            zineVibrateTriple()
            it.postDelayed({
                if (newBurst.tag == true) openMostRecentUnread() else navigator.showGlobalKeysSettings()
            }, 520)
        }
        unreadResults = Realm.getDefaultInstance().where(Conversation::class.java)
                .equalTo("archived", false)
                .equalTo("blocked", false)
                .equalTo("lastMessage.read", false)
                .findAllAsync()
        unreadResults?.addChangeListener { _ -> updateUnreadBadge() }
        prefs.demoMode.asObservable().autoDisposable(scope()).subscribe { updateUnreadBadge() }
    }

    /** Opens the oldest unread inbox conversation (the first new message), using the same screens as tapping it in the inbox. */
    private fun openMostRecentUnread() {
        if (prefs.demoMode.get()) {
            val demo = com.moez.QKSMS.feature.demo.DemoData.inFolder(com.moez.QKSMS.feature.demo.DemoFolder.INBOX)
                    .lastOrNull { it.unread } ?: return
            startActivity(Intent(this, com.moez.QKSMS.feature.demo.DemoComposeActivity::class.java)
                    .putExtra(com.moez.QKSMS.feature.demo.DemoComposeActivity.EXTRA_CONVO_ID, demo.id))
            return
        }
        val newest = unreadResults?.takeIf { it.isValid }
                ?.where()?.sort("lastMessage.date", Sort.ASCENDING)?.findFirst()
        if (newest != null && newest.isValid) navigator.showConversation(newest.id)
    }

    /** Logical unread state (what a tap does), independent of the icon currently shown. */
    private var badgeUnread: Boolean? = null
    /** Icon currently shown on the badge (or being faded to). */
    private var badgeShownUnread: Boolean? = null
    private var badgeRippleAt = 0L
    private var badgeResumed = false
    private val badgeFadeRunnable = Runnable { applyBadgeFade() }

    private fun updateUnreadBadge() {
        if (!prefs.demoMode.get() && unreadResults?.isLoaded != true) return
        val hasUnread = if (prefs.demoMode.get()) demoConversationsAdapter.hasUnread()
                        else (unreadResults?.takeIf { it.isValid && it.isLoaded }?.size ?: 0) > 0
        if (badgeUnread == hasUnread) return
        val first = badgeUnread == null
        badgeUnread = hasUnread
        newBurst.tag = hasUnread
        newBurst.contentDescription = getString(
                if (hasUnread) R.string.shield_button_unread_desc else R.string.shield_button_desc)
        newBurst.isClickable = true
        if (first) {
            // First layout: show the right icon straight away, no fade.
            badgeShownUnread = hasUnread
            newBurst.setImageResource(if (hasUnread) R.drawable.cz_badge_new_burst else R.drawable.cz_ic_shield_lock)
            return
        }
        scheduleBadgeFade()
    }

    /**
     * Staggered change between the NEW starburst and the shield: if a tap ripple just played,
     * the crossfade waits until the ripple has finished; if the inbox is not on screen, the
     * fade waits until the user comes back to it.
     */
    private fun scheduleBadgeFade() {
        newBurst.removeCallbacks(badgeFadeRunnable)
        if (!badgeResumed) return
        val sinceRipple = android.os.SystemClock.elapsedRealtime() - badgeRippleAt
        val wait = if (sinceRipple in 0..RIPPLE_MS) RIPPLE_MS - sinceRipple + 60 else 0L
        newBurst.postDelayed(badgeFadeRunnable, wait)
    }

    private fun applyBadgeFade() {
        val target = badgeUnread ?: return
        if (!badgeResumed || badgeShownUnread == target) return
        badgeShownUnread = target
        newBurst.crossfadeTo(if (target) R.drawable.cz_badge_new_burst else R.drawable.cz_ic_shield_lock)
    }

    override fun render(state: MainState) {
        lastState = state
        if (state.hasError) {
            finish()
            return
        }

        val addContact = when (state.page) {
            is Inbox -> state.page.addContact
            is Archived -> state.page.addContact
            is Drafts -> state.page.addContact
            else -> false
        }

        val markPinned = when (state.page) {
            is Inbox -> state.page.markPinned
            is Archived -> state.page.markPinned
            is Drafts -> state.page.markPinned
            else -> true
        }

        val markRead = when (state.page) {
            is Inbox -> state.page.markRead
            is Archived -> state.page.markRead
            is Drafts -> state.page.markRead
            else -> true
        }

        val selectedConversations = when (state.page) {
            is Inbox -> state.page.selected
            is Archived -> state.page.selected
            is Drafts -> state.page.selected
            else -> 0
        }

        toolbarSearch.setVisible(state.page is Inbox && state.page.selected == 0 || state.page is Searching)
        toolbarTitle.setVisible(toolbarSearch.visibility != View.VISIBLE)

        toolbar.menu.findItem(R.id.archive)?.isVisible = state.page is Inbox && selectedConversations != 0
        toolbar.menu.findItem(R.id.unarchive)?.isVisible = state.page is Archived && selectedConversations != 0
        toolbar.menu.findItem(R.id.delete)?.isVisible = selectedConversations != 0
        toolbar.menu.findItem(R.id.add)?.isVisible = addContact && selectedConversations != 0
        toolbar.menu.findItem(R.id.pin)?.isVisible = markPinned && selectedConversations != 0
        toolbar.menu.findItem(R.id.unpin)?.isVisible = !markPinned && selectedConversations != 0
        toolbar.menu.findItem(R.id.read)?.isVisible = markRead && selectedConversations != 0
        toolbar.menu.findItem(R.id.unread)?.isVisible = !markRead && selectedConversations != 0
        toolbar.menu.findItem(R.id.block)?.isVisible = selectedConversations != 0

        listOf(plusBadge1, plusBadge2).forEach { badge ->
            badge.isVisible = drawerBadgesExperiment.variant && !state.upgraded
        }
        plus.isVisible = false
        plusBanner.isVisible = false
        rateLayout.setVisible(state.showRating)

        compose.setVisible(state.page is Inbox || state.page is Archived || state.page is Drafts)
        // The drafts list needs no message filters
        zineFilters.setVisible(state.page !is Drafts)
        // The LOCKED tab gets a real explanation + action instead of a bare "nothing here" line.
        // Lists load asynchronously, so the adapter shows its empty view once it knows. Demo rows
        // replace the real list, whose empty state must then stay out of the way.
        val demoOn = prefs.demoMode.get()
        val listEmptyView = if (state.page is Locked) lockedEmpty else empty
        listOf(lockedEmpty, empty).filter { it !== listEmptyView || demoOn }.forEach { it.isVisible = false }
        conversationsAdapter.emptyView = listEmptyView.takeIf { !demoOn && state.page !is Searching }
        searchAdapter.emptyView = empty.takeIf { state.page is Searching }
        demoSearchAdapter.emptyView = empty.takeIf { state.page is Searching }

        when (state.page) {
            is Inbox -> {
                showBackButton(state.page.selected > 0)
                title = getString(R.string.main_title_selected, state.page.selected)
                val demo = showDemo(DemoFolder.INBOX)
                if (!demo && recyclerView.adapter !== conversationsAdapter) recyclerView.adapter = conversationsAdapter
                conversationsAdapter.updateData(filtered(state.page.data))
                // Swipes act on the real inbox, so they must be off while demo rows are showing
                itemTouchHelper.attachToRecyclerView(if (demo) null else recyclerView)
                empty.setText(if (listFilter == ListFilter.DEFAULT) R.string.inbox_empty_text else R.string.zine_filter_empty)
                if (demo) empty.isVisible = demoConversationsAdapter.itemCount == 0
            }

            is Searching -> {
                showBackButton(true)
                if (demoOn) {
                    // Demo Mode: search the invented conversations only, never the real database
                    if (recyclerView.adapter !== demoSearchAdapter) recyclerView.adapter = demoSearchAdapter
                    demoSearchAdapter.data = if (state.page.loading) listOf()
                            else com.moez.QKSMS.feature.demo.DemoSearch.search(toolbarSearch.text?.toString().orEmpty())
                } else {
                    if (recyclerView.adapter !== searchAdapter) recyclerView.adapter = searchAdapter
                    searchAdapter.data = state.page.data ?: listOf()
                }
                itemTouchHelper.attachToRecyclerView(null)
                empty.setText(R.string.inbox_search_empty_text)
            }

            is Archived -> {
                showBackButton(state.page.selected > 0)
                title = when (state.page.selected != 0) {
                    true -> getString(R.string.main_title_selected, state.page.selected)
                    false -> getString(R.string.title_archived)
                }
                val demo = showDemo(DemoFolder.ARCHIVED)
                if (!demo && recyclerView.adapter !== conversationsAdapter) recyclerView.adapter = conversationsAdapter
                conversationsAdapter.updateData(filtered(state.page.data))
                itemTouchHelper.attachToRecyclerView(null)
                empty.setText(if (listFilter == ListFilter.DEFAULT) R.string.archived_empty_text else R.string.zine_filter_empty)
                if (demo) empty.isVisible = demoConversationsAdapter.itemCount == 0
            }

            is Drafts -> {
                showBackButton(true)
                title = when (state.page.selected != 0) {
                    true -> getString(R.string.main_title_selected, state.page.selected)
                    false -> getString(R.string.drawer_drafts)
                }
                // Demo mode never shows the phone's own drafts
                val demo = prefs.demoMode.get()
                if (recyclerView.adapter !== conversationsAdapter) recyclerView.adapter = conversationsAdapter
                conversationsAdapter.updateData(if (demo) null else state.page.data)
                itemTouchHelper.attachToRecyclerView(null)
                empty.setText(R.string.drafts_empty_text)
                empty.isVisible = demo || state.page.data?.isEmpty() != false
            }

            is Locked -> {
                showBackButton(state.page.selected > 0)
                title = when (state.page.selected != 0) {
                    true -> getString(R.string.main_title_selected, state.page.selected)
                    false -> getString(R.string.zine_tab_locked)
                }
                if (!showDemo(DemoFolder.LOCKED) && recyclerView.adapter !== conversationsAdapter) recyclerView.adapter = conversationsAdapter
                conversationsAdapter.updateData(state.page.data)
                itemTouchHelper.attachToRecyclerView(null)
                empty.setText(R.string.locked_empty_text)
            }
        }

        val inboxActive = state.page is Inbox
        val archivedActive = state.page is Archived
        inbox.isActivated = inboxActive
        archived.isActivated = archivedActive
        val draftsActive = state.page is Drafts
        drafts.isActivated = draftsActive
        val drawerTheme = colors.theme()
        if (inboxActive) zineUi.accentFill(inbox) else inbox.setBackgroundResource(0)
        inboxLabel.setTextColor(if (inboxActive) drawerTheme.textPrimary else colors.themePack().textPrimary)
        if (archivedActive) zineUi.accentFill(archived) else archived.setBackgroundResource(0)
        archivedLabel.setTextColor(if (archivedActive) drawerTheme.textPrimary else colors.themePack().textPrimary)
        if (draftsActive) zineUi.accentFill(drafts) else drafts.setBackgroundResource(0)
        draftsLabel.setTextColor(if (draftsActive) drawerTheme.textPrimary else colors.themePack().textPrimary)
        if (!colors.themePack().dark) {
            // Pale icons get an ink outline on light packs
            blockingIcon.setImageResource(R.drawable.cz_ic_skull_outlined)
            settingsIcon.setImageResource(R.drawable.cz_ic_bolt_outlined)
        }
        inboxIcon.setImageResource(if (inboxActive || !colors.themePack().dark) R.drawable.cz_ic_lock_black else R.drawable.cz_ic_lock_lime)

        // Zine tab row: the selected tab gets the acid plate, the others stay plain
        val inactiveColor = colors.themePack().textPrimary
        tabInbox.isActivated = state.page is Inbox
        tabArchive.isActivated = state.page is Archived
        tabLocked.isActivated = state.page is Locked
        tabBlocking.isActivated = false
        listOf(tabInbox, tabArchive, tabLocked, tabBlocking).forEach { tab ->
            if (tab.isActivated) {
                zineUi.accentFill(tab)
            } else {
                tab.setBackgroundResource(0)
                tab.setTextColor(inactiveColor)
            }
        }

        if (drawerLayout.isDrawerOpen(GravityCompat.START) && !state.drawerOpen) {
            drawerLayout.closeDrawer(GravityCompat.START)
        } else if (!drawerLayout.isDrawerVisible(GravityCompat.START) && state.drawerOpen) {
            drawerLayout.openDrawer(GravityCompat.START)
        }

        when (state.syncing) {
            is SyncRepository.SyncProgress.Idle -> {
                syncing.isVisible = false
                snackbar.isVisible = !state.defaultSms || !state.smsPermission || !state.contactPermission
            }

            is SyncRepository.SyncProgress.Running -> {
                syncing.isVisible = true
                syncingProgress.max = state.syncing.max
                progressAnimator.apply { setIntValues(syncingProgress.progress, state.syncing.progress) }.start()
                syncingProgress.isIndeterminate = state.syncing.indeterminate
                snackbar.isVisible = false
            }
        }

        when {
            !state.defaultSms -> {
                snackbarTitle?.setText(R.string.main_default_sms_title)
                snackbarMessage?.setText(R.string.main_default_sms_message)
                snackbarButton?.setText(R.string.main_default_sms_change)
            }

            !state.smsPermission -> {
                snackbarTitle?.setText(R.string.main_permission_required)
                snackbarMessage?.setText(R.string.main_permission_sms)
                snackbarButton?.setText(R.string.main_permission_allow)
            }

            !state.contactPermission -> {
                snackbarTitle?.setText(R.string.main_permission_required)
                snackbarMessage?.setText(R.string.main_permission_contacts)
                snackbarButton?.setText(R.string.main_permission_allow)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        activityResumedIntent.onNext(true)
        badgeResumed = true
        // Came back to the inbox: if the badge state changed while away, fade to the new icon.
        if (badgeUnread != null) scheduleBadgeFade()
    }

    override fun onPause() {
        super.onPause()
        activityResumedIntent.onNext(false)
        badgeResumed = false
        newBurst.removeCallbacks(badgeFadeRunnable)
    }

    override fun onDestroy() {
        unreadResults?.removeAllChangeListeners()
        watchFilterSource(null)
        super.onDestroy()
        disposables.dispose()
    }

    override fun showBackButton(show: Boolean) {
        toggle.onDrawerSlide(drawer, if (show) 1f else 0f)
        toggle.drawerArrowDrawable.color = when (show) {
            true -> resolveThemeColor(android.R.attr.textColorSecondary)
            false -> resolveThemeColor(android.R.attr.textColorPrimary)
        }
    }

    override fun showGenerateKeyDialog() {
        KeyInputDialog(this, getString(R.string.conversation_encryption_key_title)) {
            prefs.globalEncryptionKey.set(it)
        }.show()
    }

    override fun requestDefaultSms() {
        navigator.showDefaultSmsDialog(this)
    }

    override fun requestPermissions() {
        ActivityCompat.requestPermissions(this, arrayOf(
                Manifest.permission.READ_SMS,
                Manifest.permission.SEND_SMS,
                Manifest.permission.READ_CONTACTS), 0)
    }

    override fun clearSearch() {
        dismissKeyboard()
        toolbarSearch.text = null
    }

    override fun clearSelection() {
        conversationsAdapter.clearSelection()
    }

    override fun themeChanged() {
        recyclerView.scrapViews()
    }

    override fun showBlockingDialog(conversations: List<Long>, block: Boolean) {
        blockingDialog.show(this, conversations, block)
    }

    override fun showDeleteDialog(conversations: List<Long>) {
        val count = conversations.size
        AlertDialog.Builder(this)
                .setTitle(R.string.dialog_delete_title)
                .setMessage(resources.getQuantityString(R.plurals.dialog_delete_message, count, count))
                .setPositiveButton(R.string.button_delete) { _, _ -> confirmDeleteIntent.onNext(conversations) }
                .setNegativeButton(R.string.button_cancel, null)
                .show()
    }

    override fun showChangelog(changelog: ChangelogManager.CumulativeChangelog) {
        changelogDialog.show(changelog)
    }

    override fun showSystemCopyKept() {
        android.widget.Toast.makeText(this, R.string.compose_delete_kept, android.widget.Toast.LENGTH_LONG).show()
    }

    override fun showArchivedSnackbar() {
        Snackbar.make(drawerLayout, R.string.toast_archived, Snackbar.LENGTH_LONG).apply {
            setAction(R.string.button_undo) { undoArchiveIntent.onNext(Unit) }
            setActionTextColor(colors.theme().theme)
            show()
        }
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.main, menu)
        return super.onCreateOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        optionsItemIntent.onNext(item.itemId)
        return true
    }

    override fun onBackPressed() {
        backPressedSubject.onNext(NavItem.BACK)
    }

}
