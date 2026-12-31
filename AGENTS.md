# AGENTS.md — working notes for Partisan-SMS

Notes for any AI agent (or human) picking this project up. Read this before changing code.

## What this is

Partisan-SMS ("P-SMS") is a fork of QKSMS 4.0 — an SMS/MMS app for Android.
`/workspace` holds the working copy at `Partisan-SMS/`, plus `UPGRADE_PLAN.md`
(the authoritative plan) and `assets/` (design mockups).

## Build

Never call `./gradlew` directly — the sandbox needs an `LD_PRELOAD` shim and a
qemu-wrapped `aapt2`, both of which `scripts/setup-env.sh` sets up.

```sh
cd /workspace/Partisan-SMS
./scripts/build-debug.sh                                  # -> debug APK
./scripts/build-debug.sh :presentation:testNoAnalyticsDebugUnitTest --tests '*UrlCleanerTest*'
```

- **JDK 11** is required. Gradle 6.7.1 / AGP 3.5.4 fail on JDK 17+.
- The APK lands in `presentation/build/outputs/apk/noAnalytics/debug/`.

### Don't build after every small edit

Batch a whole workstream (several files), then compile once. Build after a group of
changes, not after each file. Compile errors that only the compiler can catch (a renamed
class, a deprecated `minBy`) are the reason a build is still worth running at the end of
each step — not a reason to build constantly.

## Git

**The repo is the record of progress — keep it updated.**

- Commit at the end of **every plan step**, not once at the end of the session.
- One commit per logical change; the message says *why*, not just *what*.
- Never commit build output (`build/`, `*.apk`), `.gradle/`, or `local.properties`.
- `git status` should be clean when a step is reported as done.

### Which git (pitfall)

`/workspace/.git` is **not** a git repository — it is the dev app's own commit store
(`commits/`, `local_commits.json`). `git_commit` writes there and does **not** move the
real repo's `HEAD`.

The real repo is `/workspace/Partisan-SMS/.git` (clone of
`github.com/wrwrabbit/Partisan-SMS`, branch `master`). Commit there from the terminal,
with an identity passed explicitly since the sandbox has none configured:

### Object store (pitfall)

This sandbox uses a **symlink-backed git object store**: loose objects are symlinks to
`.l2s.tmp_obj_*` files (e.g. `.git/objects/01/aa29ee... -> .git/objects/01/.l2s.tmp_obj_FHr4pX0001`).
- **Never delete files matching `.l2s.tmp_obj*`** — they are the real object contents; deleting
  them breaks the loose objects they back.
- **Avoid `git gc` / `git prune`** here: a failed gc (e.g. interrupted by OOM) can repack and
  drop objects, leaving `git fsck` full of `unable to mmap ... No such file` errors.
- If you must recover: the full object pack is also on disk in the source zip
  (`uploads/partisan-sms-cyberzine-source.zip` → `partisan-sms-app/.git/objects/pack/`).
- `git fsck` may list `dangling commit`/`bad sha1` entries for unreachable objects — harmless.
  Reachability is what matters: `git cat-file --batch-check` on the output of
  `git rev-list --all --objects` (first column only) must show no `missing`.

```sh
cd /workspace/Partisan-SMS
git add <paths>
git -c user.name="Local User" -c user.email="local@polydev" commit -m "why, not what"
```

## Guardrails

- **The encryption AAR is closed source** (`libs/P-SMS-lib-*.aar`). Never change its API,
  never try to rebuild it, and never copy ciphertext — only plaintext.
- **Never re-scaffold.** Build inside the existing modules and stack.
- **Preserve every layout id.** Kotlin Android Extensions (synthetics) bind views by id;
  renaming or removing one breaks compilation elsewhere.
- **Never claim a build or test result without running it.**

## Project shape

| Module | Holds |
|---|---|
| `presentation` | UI, controllers, activities, adapters, themes |
| `domain` | interactors, repository interfaces, `Preferences` |
| `data` | repository impls, Realm models, blocking clients |
| `common` | shared utilities |
| `android-smsmms` | bundled AOSP MMS stack |

## Where things live

- Theme tokens and the pack catalogue: `presentation/.../common/theme/ThemeSpec.kt`
- Active theme resolution: `presentation/.../common/util/Colors.kt`
- Theme picker: `presentation/.../feature/themepicker/`
- Link cleaning: `presentation/.../common/util/UrlCleaner.kt`
- Message list rendering: `presentation/.../feature/compose/MessagesAdapter.kt`
- Deletion policy (provider-first): `data/.../repository/MessageDeletion.kt`
- MMS download policy: `data/.../util/MmsDownloadPolicy.kt`
- MMS policy → engine bridge: `data/.../util/MmsAutoDownloadSync.kt`
- Internet-messaging scope (RCS is not possible): `docs/INTERNET_MESSAGING.md`
- Off-grid transport scope (SMS needs a tower): `docs/OFF_GRID_MESSAGING.md`

## Conventions that bite

- `ComposeActivity` imports each synthetic **by name** (`kotlinx.android.synthetic.main.
  compose_activity.foo`), not the wildcard. A new view in `compose_activity.xml` needs a
  matching import or it won't resolve.
- `Colors.Theme` carries only the accent colour; the full token set comes from
  `ThemeSpec` via `packForAccent()`. Packs drive accent, bubbles and bubble text — window
  background and settings surfaces still come from the XML theme.
- Changing the theme pack recreates activities through the trigger list in
  `QkThemedActivity.onCreate`; add any new theme-affecting preference there.
- `android-smsmms` (compileSdk 25) does **not** depend on `:data`/`:domain`, so it cannot
  call `MmsDownloadPolicy`. It gates auto-download on the plain `auto_download_mms` boolean
  in the *default* SharedPreferences (`NotificationTransaction.allowAutoDownload`). The app
  keeps that flag in sync via `MmsAutoDownloadSync` instead of patching vendored code.
  When the flag is false the engine persists the notification as `STATE_UNSTARTED` and
  answers `STATUS_DEFERRED`, so the message is held, not dropped.
- A manual fetch uses `ACTION_ENABLE_AUTO_RETRIEVE` (`MmsDownloadTrigger`): that path
  rescans pending messages and does not re-check the auto-download flag.
- SMS send path: `ComposeViewModel` gates `sendIntent` on `isDefaultSms()` and
  `hasSendSms()`; both now log when they block, because they used to swallow the tap
  silently. `MessageRepositoryImpl.sendSms` catches `Exception` (not just
  `IllegalArgumentException`) so a `SecurityException` marks the message failed instead of
  crashing. `subId` falls back to the first active subscription, never straight to `-1`
  (which means "system default SIM" and sends from the wrong SIM on dual-SIM).
- `SmsManagerFactory` logs every fallback to the default `SmsManager` — silence there is
  how dual-SIM misroutes went unnoticed.

## Known gaps (tracked in `/workspace/NEXT_VERSION_PLAN.md`)

- **Haptics are gated on `prefs.haptics`** (`zineFeedback.kt`) and work on the compose
  button tap (`setZinePressFeedback`) and long presses in adapters (`zineHaptic`). If haptics
  feel missing on some taps, that element doesn't call `zineHaptic()` / `setZinePressFeedback()`
  yet — add it there. `hapticsEnabled()` reads `appComponent.preferences().haptics.get()`;
  `appComponent` must be initialized by `QKApplication.onCreate()` before any View calls it,
  otherwise `runCatching` falls back to `true` (haptics on).

## Fixes applied this session

- **Light themes** — Added `zineBackground`, `zineCard`, `zineDivider`, `zineInk`,
  `zineInkSecondary` theme attrs; `AppLightBaseTheme` / `AppTheme.Light` /
  `AppThemeDialog.Light` / `PopupTheme.Light`. `QkThemedActivity.getActivityThemeRes()`
  now consults `ThemeSpec.dark` via `AppComponentManager.isLightTheme()`. Layouts that
  hardcoded `@color/zine_bg` / `@color/zine_card` / `@color/zine_divider` / `@color/zine_white`
  / `@color/zine_muted` now use `?attr/zine*` so light packs actually recolor windows.
  `values-night` variants keep light styles pointing at the dark base so system night mode wins.
- **LOCKED tab** — No longer opens Blocking. Lists encrypted conversations
  (`encryptionKey.isNotEmpty()`) via `ConversationRepository.getEncryptedConversations()`.
  Empty state shows `lockedEmpty` with title/body/action; action opens `showGenerateKeyDialog()`.
- **Message delete** — Switched to `MessageDeletion.Policy.RECLAIM`: when P-SMS is not the
  default SMS app the system provider refuses, but the local row is still dropped so the
  message visibly leaves the chat. Removed the `isDefaultSms()` pre-check in
  `ComposeViewModel` that silently blocked the delete.
- **SMS for Reset** — Tap now shows the "How it works" dialog (`sms_for_reset_how_title` /
  `sms_for_reset_how_message`) with Cancel / Set buttons; Set opens the input dialog.
- **Duplicate "Strip link trackers"** — Removed the second identical `cleanLinks` row from
  `settings_controller.xml`.
- **APK** — Copied to `releases/P-SMS-v4.0.0-noAnalytics-debug.apk` (hash verified against
  build output; contains `locked_empty_title`, `isLightTheme`, `AppTheme.Light`,
  `zineBackground`).


## 4.1.0 (4103) — commit 49a66b3

- **Version:** versionName `4.1.0`, versionCode `4103` (`presentation/build.gradle`).
- **Home badge button** (`feature/main/MainActivity.kt`, `common/util/extensions/zineFeedback.kt`): the top-right badge (`newBurst`) is the shield when nothing is unread and opens the Global Encryption Key screen; it is the NEW starburst when something is unread and opens the newest unread conversation. Each tap plays `neonRipple()` (theme colour, kept within ~1.9x the badge radius) and `zineVibrateTriple()` (honours Settings › Haptic feedback). The tap action runs 520 ms later so the ripple is seen first. Icon changes go through `crossfadeTo()` (450 ms, `BadgeCrossfadeDrawable`); if a ripple just played the fade waits for it, and if the inbox is paused the fade waits for `onResume()`. The ENCRYPTED! stamp is not a button.
- **Notification vibration** (`NotificationManagerImpl.kt`, `NotificationPrefsActivity.kt`): the Vibration row is always shown. On Android 8+ vibration is part of the channel, so the channel id carries the setting: vibration on keeps the original ids, off uses `<id>_novib`. Note `setVibrationPattern()` with a non-null pattern turns vibration back on, so set the pattern *before* `enableVibration(false)`. The `_novibration` channels from an earlier test build had vibration on and are left unused.
- **Scheduled recipient picker** (`feature/contacts/`): Contacts and Messages tabs; the Messages tab lists conversations and tapping one selects its number.
- **Theme picker rapid switching** (`common/theme/ThemeSwitchGuard.kt`, `QkThemedActivity`): while the picker is open, pack changes repaint in place instead of recreating the activity; one recreate happens when the picker closes.
- **Spam:** `LoanSpamRules.kt` and `GamblingSpamRules.kt`, hooked in from `TopicRules.kt`; tests `LoanSpamRulesTest`, `GamblingSpamRulesTest`.
- **Key screens:** LOCKED empty-state Set encryption key button, "contact" wording in the key dialog, copy key button, styled How it works (`KeyHowTo.kt`), redesigned scanner (`ZineCaptureActivity.kt`, `ZineScannerOverlay.kt`).
- **Custom colours:** choosing a Material/P-SMS+ colour clears the stored pack id, so the pack (and its background) is derived with `ThemePacks.closest(accent)`. A colour that is not pale can land on a dark pack.
- **Build notes:** the unit test task for `:data` is `:data:testNoAnalyticsDebugUnitTest` (there is no `testDebugUnitTest`). Release signing only reads the keystore when `CI=true`; with no P-SMS keystore, `keystore` = a copy of `~/.android/debug.keystore` (password `android`, alias `androiddebugkey`) with `CI=true` signs the release with the debug certificate. Do not commit `keystore`.
- **Delivered APKs** are ARM-only: strip `lib/x86` and `lib/x86_64`, `zipalign -p 4`, sign with `apksigner` and the debug keystore.

## 4.1.0_CyberKine (4104) — commit bf9de5f

- **Version:** versionName `4.1.0_CyberKine` again (was `4.1.0` in 4103), versionCode `4104`. About copyright: `© 2014–2026 · P-SMS 4.1.0_CyberKine, GPL v3.0`.
- **Theme picker background stayed old until going back:** the 4103 rapid-switch fix added one `OnGlobalLayoutListener` per activity, but that listener captured the `recolor` closure and `spec` of the *first* `applyPackSurfaces()` call. A theme picked while the picker was open was painted in place, then the next layout pass ran the stale listener and painted the old pack's colours back. Fix: the listener calls `packLayoutRepaint`, which every `applyPackSurfaces()` call replaces with the current pack's repaint (`QkThemedActivity.kt`). Still no recreate on each tap while the picker is open; the one recreate on close is unchanged.
- **ADVANCED popup delay:** `showAdvancedFilters()` counted four topics on the main thread before `dialog.show()`, and each count scanned all conversations through `TopicRules.topicOf`. Now the popup shows with the names only, and the counts are filled in after two `decorView.post`s (after the first draw). `countTopics()` classifies each conversation once for all topics, with the same result as before.
- **Release build:** needs `CI=true keystore_password=android key_alias=androiddebugkey key_password=android` with `keystore` = copy of `~/.android/debug.keystore`.
- **Packaging:** `zip` is not installed on the box; strip `lib/x86*` and old `META-INF` signatures with Python `zipfile`, then `zipalign -p 4` and `apksigner` (build-tools 29.0.3).

## 4.1.0_CyberKine (4105) — commit d714f2c

- **Version:** versionName `4.1.0_CyberKine`, versionCode `4105`.
- **Loan offers without a lending word** (`LoanSpamRules.isLoanOfferWithoutLendingWord`): "need £500 ... apply/payout", "approved your £300" / "approved for £...", "fast payout". These run on the raw lower-case text, because `normalise()` turns the digits of amounts into letters ("£300" -> "£eoo").
- **Gambling brand senders and bonus offers** (`GamblingSpamRules.isGamblingBrandSender`, `isBonusOffer`): sender words ending in bet/spins/casino etc. count as gambling; "G.BP"/"G BP" count as money; bonus offers that name no game are caught. Bonus checks also use raw lower-case text.
- **Sender label:** the spam rules get `TopicRules.senderLabel(title, addresses)` (title plus addresses), because a saved contact name hides the sender id.
- **Portraits:** `avatar_zine_10.png` and `avatar_zine_21.png` were removed at the user's request (religious dress). `AvatarView.removedPortraits` maps 10 -> 9 and 21 -> 22; do not add them back.
- **Tests:** 94 unit tests (was 90).

## 4.1.0_CyberKine (4106) — commit a3a29c1

- **Version:** versionName `4.1.0_CyberKine`, versionCode `4106`.
- **Search freeze:** a query of only spaces passed the `length >= 2` check and was then trimmed to `""`. `SearchAdapter` looped forever on `indexOf("")`. Highlighting now goes through `common/util/SearchHighlight.ranges(title, query)`, which returns nothing for a blank query, advances by at least 1, and maps matches from the accent-stripped title back to the original title with clamped bounds. Keep using it for any search highlight.
- **Blank search input:** `MainViewModel.queryChangedIntent` returns to the inbox when the text is blank and filters out an empty trimmed query.
- **Demo Mode search:** `MainViewModel` skips `searchConversations` (returns an empty list) while `prefs.demoMode` is on. `MainActivity` shows `feature/demo/DemoSearchAdapter` on the Searching page in Demo Mode, with results from `DemoSearch.search` over `DemoData`. Tapping a result opens `DemoComposeActivity`. Real search is unchanged when Demo Mode is off.
- **Tests:** 103 unit tests (`:data` 28, `:presentation` 75).

## 4.1.0_CyberKine (4107) — commit 6336646

- **Version:** versionName 4.1.0_CyberKine, versionCode 4107.
- **Profile icons:** portrait choice moved from `AvatarView` to `common/util/PortraitPicker.kt` (pure Kotlin, tested). `PortraitPicker.kindOf(name, address)` sorts the sender into DELIVERY (4, 12, 13, 14), BANKING (15 vault), FINANCE (17 payment terminal, 16 padlock), JUNK (22 skull with envelopes, 23 masked figure), ADVERT (18 megaphone, 19 shopping bag) or PEOPLE (the 16 faces: 1, 2, 3, 5, 6, 7, 8, 9, 11, 20, 24, 25, 26, 27, 28, 29). Within the kind, `mixed(seed) % group.size` picks the portrait, where seed is the contact name or else the address, so it is stable. Before, most senders fell into an "everyone" list of 13 portraits and the other 14 only appeared for rare topic words. Portraits 10 and 21 stay removed (`drawableName` maps them to 9 and 22). Notifications use the same picker.
- **Notification profile icons:** `NotificationManagerImpl.profileBitmap` uses the contact photo, else the sender's portrait, for the MessagingStyle person icon and the large icon.
- **Missed calls:** `MissedCalls.isMissedCall`; `TopicRules.Topic.MISSED_CALL`. The spam manager has a MISSED CALLS chip; PURGE deletes the selected conversations as before. Demo Mode has one invented missed-call alert (id 30).
- **Sender-name spam:** `SenderNameSpam.isSpamSenderLabel` runs in `TopicRules.classify` when the keywords rule is on. It only judges labels with no phone number or short code (3+ digit numeric piece), so saved contact names with phone numbers are not judged. "Not spam" marks still win.
- **Tests:** 121 unit tests (`:data` 28, `:domain` 7, `:presentation` 86).

## 4.1.0_CyberKine (4108) — commit fb6f74d

- **Version:** versionName 4.1.0_CyberKine, versionCode 4108.
- **New in P-SMS dialog:** the list was a RecyclerView with wrap_content height inside a ConstraintLayout chain, and it showed nothing. `changelog_dialog.xml` now uses a ScrollView with a LinearLayout (`changelogList`) that `ChangelogDialog` fills directly. The MORE button (it opened the GitHub releases page) is gone; DISMISS stays. `ChangelogManagerImpl` adds the 4107 entries again when the last seen version is 4107, because that dialog was empty but marked as seen.
- **Profile icons:** `PortraitPicker` also matches brand names glued to other letters (DPDGroup, RoyalMail, EvriUK, HSBCUK, PayPalUK...). Short brands (DPD, DHL, UPS, TSB, RBS) count at the start of a sender word. Loose brand matching only applies when the address is an alphanumeric sender id, or there is no separate contact name, so saved people keep people portraits.
- **Recipient picker:** `ContactsViewModel` no longer finishes on a tap. A tap ticks or unticks the recipients in `ContactsState.picked`. `ContactsActivity` shows them in a bar at the top with DONE; DONE returns all of them. `ComposeItemAdapter` highlights and ticks picked rows. Used for new, group and scheduled messages, which all open this picker.
- **Hold send:** `ComposeActivity.setUpSendHold`. After the long-press timeout the send icon becomes `ic_av_timer`; on release it calls `schedule.performClick()`, which opens the scheduled-message time picker. A short tap sends.
- **Scrollbar:** `common/widget/ZineScrollBar.kt`, installed from `QkThemedActivity.onPostCreate` on every RecyclerView (lists added later are picked up on layout). Lists in a LinearLayout or FrameLayout are wrapped in a FrameLayout. Horizontal lists are skipped.
- **Tests:** 122 unit tests (`:data` 28, `:domain` 7, `:presentation` 87).

## 4.1.0_CyberKine (4109) — commit 989e8d2

- **Version:** versionName 4.1.0_CyberKine, versionCode 4109.
- **New in P-SMS dialog:** the notes were white (dark-theme text colour) on the cream dialog. `ChangelogDialog` sets dark ink on title, version, notes and DISMISS, and fills `changelogList` on its own layout. If the last seen version is 4108, `ChangelogManagerImpl` adds the 4107 and 4108 entries again.
- **Drafts:** side menu DRAFTS -> `MainPage.Drafts`, data from `ConversationRepository.getDraftConversations()`. `saveDraftForAddresses` keeps drafts of new messages that have no conversation yet. Demo Mode shows no real drafts.
- **Hold send:** release after a hold calls `openSchedulePicker()` -> `requestDatePicker()` (calendar, then clock) directly.
- **Scrollbar:** `ZineScrollBar` is 32dp wide, elevated and brought to front; a hidden bar passes touches to the list. It skips lists inside a ViewPager/ViewPager2, because wrapping them removes the pager page (theme screen went blank).
- **Profile icons:** `PortraitPicker.kindOf(name, address, spam, content)` reads the latest message when the sender alone gives PEOPLE and there is no saved contact name. `AvatarView.setRecipient(recipient, content)` and `GroupAvatarView.content` pass it.
- **Tests:** 123 unit tests pass.

## 4.1.0_CyberKine (4110) — commit 1dd5ae9

- **Version:** versionName 4.1.0_CyberKine, versionCode 4110.
- **New in P-SMS dialog:** opens with a short message and a SHOW CHANGES button (`changelogIntro`, `changelogReveal` in `changelog_dialog.xml`); the list (`changelogScroll`) is hidden until tapped, and the button then reads HIDE CHANGES. The dialog content and window are painted cream (#FFFDF6) and all text dark ink (#111111), set again on show. No MORE button. If the last seen version is 4109, `ChangelogManagerImpl` adds the 4107 to 4109 entries again, because the 4109 list was washed out.
- **Compose freeze (Drafts and inbox):** 4109 changed draft saving on pause to `conversation.blockingFirst(null)`. A new message opens the contact picker straight away, which pauses compose before any conversation exists, so the main thread waited forever (ANR, seen by the user as a crash). It now reads the current value without blocking (`listOfNotNull(...)`, because RxJava map cannot return null).
- **Drafts filters:** `MainActivity.render` hides `zineFilters` on the Drafts page.
- **Theme back:** the theme picker opened from Settings pops with `QkFadeChangeHandler` (fade) instead of the sideways slide.
- **Scrollbar and profile icons:** unchanged from 4109.
- **Tests:** 123 unit tests pass. On the emulator, COMPOSE from the inbox and from Drafts opened NEW MESSAGE without freezing, Drafts showed no filters, and the dialog showed the message, then the readable list.

## 4.1.0_CyberKine (4111) — theme back fade

- **Version:** versionName 4.1.0_CyberKine, versionCode 4111.
- **Theme back glitch (phone test of 4110):** on a pop, Conductor 2.1.5 adds the screen being revealed (Settings) *below* the screen being popped (theme picker). The 4110 `QkFadeChangeHandler` faded Settings in from alpha 0 while the opaque picker stayed on top, so nothing changed on screen; when the animation ended the picker was removed and Settings appeared in one step. Now on a pop the handler keeps Settings opaque and fades the picker (on top) out from 1 to 0 over 320 ms.
- **Rebuild after the picker:** if the theme changed while the picker was open, `ThemePickerController.onDetach` calls `recreateIfThemeChangedWhilePickerOpen()`, which runs `recreate()` when the picker view is removed at the end of the pop. That swap had no transition. It now stores a picture of the window (`ThemeSwitchGuard.snapshotBeforeRecreate`, `captureWindow()`), calls `overridePendingTransition(0, 0)`, and the rebuilt activity puts that picture over the new screen in `onPostCreate` and fades it out over 260 ms (`fadeInAfterThemePickerRecreate`). The picture is dropped if it is older than 3 s.
- **Showcase HTML:** the zoom dialog now slides between the screenshots of the same album (swipe, drag, ‹ › buttons, arrow keys), with a counter and a close button.
- **Tests:** 123 unit tests pass (domain 7, data 28, presentation 88).

## 4.1.0_CyberKine (4112) — theme back, zine popups, NEW badge, showcase comparison

- **Version:** versionName 4.1.0_CyberKine, versionCode 4112.
- **Theme back (phone recording of 4111):** frames showed the theme picker cut straight to Settings with no blended frames, then, after the rebuild that follows a theme change, one frame of Settings scrolled to the top with an unpainted GENERAL header before the list jumped back to its place. The 4110/4111 fades and the rebuild overlay all used Android animators (`ObjectAnimator`, `View.animate()`), which follow the system animator duration scale; with that scale at 0 they end in their first frame. The app already works around this for the badge ripple (`zineFeedback.kt`). `QkFadeChangeHandler` is now a plain `ControllerChangeHandler` that fades the picker (on top) out over 320 ms using `postOnAnimation` and elapsed real time, then removes it and completes the change. The rebuild overlay (`fadeInAfterThemePickerRecreate`) is also frame-clock driven: it holds the picture of the faded-in Settings for 120 ms, covering the rebuilt list until it has laid out and restored its scroll position, then fades it out over 280 ms.
- **Popups:** `common/widget/ZineDialogStyle.kt`, installed from `QKApplication.onCreate`. Each activity window's callback is wrapped; when the activity loses focus, the app's other window roots (dialogs, date/time pickers) are styled. The roots come from the activity `WindowManager`'s `mGlobal`/`mViews` fields via reflection; if that fails, popups keep their old look. Style: paper box with a 3dp ink outline, title on a stamped accent slab in the display font, positive button filled with the accent, negative/neutral outlined boxes, custom `QkDialog` and changelog buttons boxed too. Light/dark follows the active pack (`colors.themePack().dark`): light = cream #FFFDF6 paper and #1C1C1C ink with #111 outline; dark = #141414 paper and #F2F0E6 ink and outline. Button labels and actions are unchanged. The changelog dialog, which was always cream, now follows the theme too.
- **NEW badge:** before, `openMostRecentUnread()` opened the unread inbox conversation with the newest `lastMessage.date` (descending), and in Demo Mode the first unread demo chat in list order. Now it sorts ascending and opens the oldest unread one; Demo Mode takes the last unread demo chat in list order.
- **Showcase HTML:** new COMPARE section, a side-by-side table of Partisan SMS 4.0.0 (`/workspace/partisan-sms-app`, versionCode 4007) and 4.1.0_CyberKine 4112, based on a source diff. Encryption section and image swipe unchanged.
- **Tests:** 123 unit tests pass.

## 4.1.0_CyberKine (4113) — phone fixes, release only

- **Version:** versionName 4.1.0_CyberKine, versionCode 4113. Only the release APK was built. Not checked on a phone or emulator.
- **Light text on cream tape and lime plates:** `ZineDialogStyle` styled every window in the app's window list, including other activities, so New message, Settings and others were painted as popups (light ink, 3dp outline). It now styles only `TYPE_APPLICATION` windows (dialogs). Never remove that check.
- **Contrast rule:** ink follows the colour directly behind the text, not the app theme. In popups use `ZineDialogStyle.inkOn(surface)`; artwork without a known colour keeps its own ink. On screens, text on cream tape stays `@color/zine_ink`.
- **Popup titles:** list rows reuse the id `title`, so only a title outside a RecyclerView/AdapterView is stamped.
- **Settings taps:** the picture laid over rebuilt Settings is not clickable and is removed after 2.5 s at the latest. `QkFadeChangeHandler` also completes on a timer, because Conductor blocks touches until a change completes. Settings text dialogs are built for each showing, because the controller outlives `recreate()`.
- **Theme back:** both fades start their clock at the first frame. Keep them on the frame clock, not on animators.
- **Changelog:** add an entry to `data/src/main/assets/changelog.json` for every versionCode, or SHOW CHANGES has nothing to list.
- **Restore:** `RestoreKey` (address, date, type, body) skips messages already on the phone. MMS keys come from Realm, since backups store MMS as plain rows.
- **Release signing:** pass `-Pandroid.injected.signing.store.file/.store.password/.key.alias/.key.password` for the Android debug keystore; without them `validateSigningNoAnalyticsRelease` fails.
- **Tests:** 126 unit tests pass.

## 4.1.0_CyberKine (4114) — Theme row and settings taps, real cause

- **Version:** versionName 4.1.0_CyberKine, versionCode 4114. Release and debug APKs built. Not tried on a phone.
- **Cause:** `QkFadeChangeHandler` had `durationMs` as a default constructor parameter from 4112. R8 removed the unused no-argument constructor in release builds, and Conductor throws when a change handler has none. Tapping Theme therefore failed inside the settings click handler, which also ends the shared click subscription for every row. Debug builds keep the constructor, so they never showed it. The 4113 fixes were kept, but they were not the cause.
- **Rule:** change handlers have a constructor without parameters, and `proguard-rules.pro` keeps it. After changing one, check the release dex, not only debug: `dexdump` must list `<init>` with type `()V`.
- **Demo Mode switch:** all switches share the id `checkbox`, so restored view state gives each one the last row's value. `render()` corrects the others. Demo Mode is set in `onAttach`, after the restore.
- **Known, not changed:** `progressAnimator` in `SettingsController` is lazy, so after a rebuild the Sync progress bar may not move, although the sync runs.
- **Tests:** 126 unit tests pass.

## 4.1.0_CyberKine (4115) — bug sweep fixes

- **Version:** versionCode 4115, versionName 4.1.0_CyberKine, code commit `c18ff30`, notes commit `d9fd292`. 126 unit tests pass. Not tried on a phone.
- **Demo Mode privacy:** `prefs.demoMode` is now also read by the widget (`WidgetAdapter`, `WidgetProvider`), `NotificationManagerImpl`, `QkReplyActivity`, `ShortcutManagerImpl`, `QkChooserTargetService`, `ComposeActivity` (redirects to MainActivity) and the FLAG_SECURE checks. The Demo Mode switch in `SettingsPresenter` refreshes the widget and shortcuts and clears notifications when turned on. Widget rows in demo mode send `screen=demo`.
- **Encryption outside the chat:** `data/.../util/OutgoingEncryption.kt` encrypts notification, quick-reply and respond-via-message replies.
- **Clipboard:** `ClipboardUtils` records copied text and schedules `ClipboardClearReceiver`; the choice is `clipboardClearChoice` in default SharedPreferences (0 off, 1, 2 = 4 min default, 3 = 10 min).
- **allowBackup** is false; FileProvider paths limited to `QKSMS/`.
- **Left as is:** item 5 incoming avatars, F7 reset phrase. **Deferred:** F8 encrypted backups.

| # | Issue | Cause | Fix | Status |
|---|---|---|---|---|
| 1 | Chat details button (first three dots) did nothing; cause unknown | Tap could be dropped while waiting for the chat stream; if the details screen closed itself it gave no reason | Hardened: uses the chat id the screen shows (ComposeViewModel), distinct sliders icon, toast if details can't open or closes because the chat can't be loaded | Fixed (hardened), phone test |
| 2 | Chat top bar icons not zine style; details and overflow both three dots; stock overflow menu | Material icons; overflow popup skipped by zine popup styling | Zine icons for call, lock, open lock, details (sliders) and overflow (stacked dashes); overflow menu gets outlined zine paper, light or dark by the pack's dark flag | Fixed, phone test |
| 3 | Notification stayed after tap or Reply | Only cancelled inside update() when nothing is unread/unseen | Chat's notification (and failed one) cancelled directly when the chat is visible, after a notification reply and in quick reply | Fixed, phone test |
| 4 | Demo chat search and three-dots icons did nothing | No ids or handlers | Both show 'Not available in Demo Mode' | Fixed |
| 5 | Incoming messages never show a profile icon | Hidden on purpose upstream (baseline) | Left as is | Left |
| 6 | Release shrinking (R8) checks | No problem in 4114 | No change needed; 4115 release dex still keeps no-arg constructors of QkFadeChangeHandler, QkChangeHandler, ConversationInfoController, SettingsController and AboutController | Checked, no change |
| 7 | Other first-pass checks (subscriptions, QkSwitch, send-hold) | Nothing found | No change needed | Checked, no change |
| S1 | MMS auto-download policy only applied at app start | Manifest CONNECTIVITY_CHANGE receiver not delivered on Android 7+ | Network callback in the application reapplies the policy and fetches held-back MMS when downloads become allowed | Fixed, phone test |
| S2 | Download message fetched only one waiting MMS | Library loop broke after the first | Loop continues for the explicit download action | Fixed, phone test |
| S3 | Multipart SMS marked sent if any part succeeded | Each part result overwrote the status | Sent only when all parts succeeded; a failure stays | Fixed |
| S4 | Part request codes could collide for texts over 31 parts | messageId*31+part | messageId*1024+part | Fixed |
| S5 | Clearing a new-message draft left it in DRAFTS | saveDraftForAddresses returned on blank | Blank draft clears the saved draft for those recipients | Fixed, phone test |
| S6 | Scheduled message dropped contact cards | Only images stored | Contact cards stored as vcard entries and restored as contacts | Fixed, phone test |
| S7 | Send delay ignored for MMS | Delay only in SMS branch | MMS stored in outbox dated at send time and sent by alarm; Cancel works | Fixed, phone test |
| T1 | Notification, quick-reply and respond-via-message replies went out unencrypted | Encryption only in chat send | Shared OutgoingEncryption applies the chat's encryption; no key means not sent | Fixed, phone test |
| T2 | Encryption on with no key could send the word null | null turned into string | Send stopped with a toast asking for a key | Fixed, phone test |
| T3 | Forwarding an encrypted message forwarded ciphertext | No decryption | Decrypted with the chat's key before forwarding | Fixed |
| T4 | Contact rows lost card background | Unpicked rows set background null | Card restored; picked rows draw highlight over the card | Fixed, phone test |
| T5 | Inbox Draft label invisible | Drawn in the same accent as the plate | Drawn in the plate's ink | Fixed, phone test |
| T6 | Widget ignored theme pack | Used old night/black settings | Widget uses the theme pack colours | Fixed, phone test |
| T7 | Per-chat notification settings opened wrong channel with vibration off | Ignored _novib channel | Opens the active channel | Fixed |
| T8 | Block list restore skipped blocked groups; export could leave old data | Only first recipient exported/matched | All recipients exported and groups matched exactly; file truncated on export | Fixed |
| T9 | Picking a chat in recipient picker could use another number | Used contact default number | Uses the picked chat's own recipient addresses | Fixed |
| T10 | Encrypted MMS showed no lock | Checked empty MMS body | Checks the displayed text | Fixed |
| T11 | Recipient picker MESSAGES tab showed ciphertext | Snippet shown raw | Decrypted like the inbox | Fixed |
| F1 | Widget showed real chats in Demo Mode; taps opened real chats | Widget never read demoMode | Widget lists demo chats, taps open demo chats, compose button opens demo inbox, widget refreshes when Demo Mode changes | Fixed, phone test |
| F2 | Notifications showed real names and text in Demo Mode | No demo check | No real notification while Demo Mode is on; existing ones removed when it is turned on | Fixed, phone test |
| F3 | Quick-reply popup showed real chat in Demo Mode | No demo check | Popup not started and closes itself in Demo Mode | Fixed, phone test |
| F4 | App shortcuts and share-sheet targets showed real contacts in Demo Mode | No demo check | Dynamic shortcuts removed and no share targets in Demo Mode; refreshed on change | Fixed, phone test |
| F5 | Share into app or sms: link opened real compose in Demo Mode | No demo check | Compose redirects to the demo inbox | Fixed, phone test |
| F6 | Recents thumbnail could show real screens in Demo Mode | FLAG_SECURE only followed task switcher setting | Screens hidden in recents while Demo Mode is on | Fixed, phone test |
| F7 | Reset-SMS phrase wipes all keys whoever sends it | Partisan remote-wipe design | Left as is, documented | Left |
| F8 | Backups are plain JSON in shared storage | No encryption | Deferred: password encryption needs a password prompt on backup and restore and careful handling of old plain backups; restore of old backups unchanged | Deferred |
| F9 | Android backup allowed | allowBackup true | allowBackup false | Fixed |
| F10 | FileProvider covered all shared storage | path '.' | Limited to QKSMS/ folder | Fixed, phone test saving/opening an attachment |
| F11 | Optional log files in shared storage | Wrote to /QKSMS/Logs | Writes to app-private folder | Fixed |
| F12 | Scheduled messages not reset after app update or force-stop | Only BOOT_COMPLETED | Also MY_PACKAGE_REPLACED, and alarms reset at app start | Fixed, phone test |
| N1 | Clipboard timer setting | Copied text never cleared | Settings > Clear copied text: Off / 1 / 4 (default) / 10 minutes; clears only if still the app's clip; alarm plus check when app returns to foreground; keys marked sensitive | Fixed, phone test |
| N2 | About > Changelog opened external URL | Navigator opened GitHub releases | Full changelog of every build shown in the app, themed light/dark by pack | Fixed, phone test |
| N3 | About credits | No Frog Intel credit | Added Cyber Kine developer: Frog Intel, github.com/frogintel, note Frog Intel has no contact; originals kept | Fixed |

## Future ideas (not built)

Saved in `/workspace/psms-work/future-ideas.md` on 31 Dec 2026, not scheduled. None of these are built in 4115.

- Set 1: key check by QR code plus a short spoken verification code; app lock with fingerprint or PIN and re-lock after a chosen time; hidden notification text ("New message" only); encrypted backups with a password (deferred in 4115, see F8); disguised app icon; screenshot block on by default for key screens and encrypted chats. Suggested order: hidden notification text, encrypted backups, app lock, after checking what Partisan already has.
- Set 2: duress PIN that opens Demo Mode or wipes keys; per-chat self-destruct timer after reading; key expiry reminder; link previews off by default; clear on lock (close open chat and clear copied text when the phone locks); panic button shortcut or widget that jumps to Demo Mode.

## Build 4115 (revision 2) — 31 Dec 2026

Same `versionCode 4115` and `versionName "4.1.0_CyberKine"` (reinstallable over 4115 revision 1). Fixes every issue reported from the 4115 phone test:

| # | Issue | Root cause | Fix |
|---|---|---|---|
| R2-1 | **Critical data loss:** clearing a blank draft in a new message deleted/hid the whole chat | `ComposeViewModel` accessed a main-thread Realm `Conversation` on `Schedulers.io()`; clearing a draft could leave a chat hidden when `lastMessage` was unlinked | Extract `threadId` and recipient addresses on the main thread before `.observeOn(Schedulers.io())`; `saveDraft` and `saveDraftForAddresses` only clear `draft`, never delete conversations or messages, and re-link `lastMessage` from Realm `Message` rows if null. Added `DraftClearingTest`. |
| R2-2 | Chat Details (`ConversationInfo`) screen opened blank and black | `conversation_info_controller.xml` had `RecyclerView` as its root view directly inside Conductor's `ChangeHandlerFrameLayout`; `ZineScrollBar` detached it to wrap it in a `FrameLayout`, triggering Conductor detach and disposing AutoDispose before Realm emitted data | `ZineScrollBar` skips wrapping direct children of `ChangeHandlerFrameLayout`; `conversation_info_controller.xml` wraps `RecyclerView` in a `FrameLayout`. |
| R2-3 | Settings Theme colour swatch blended into background on light and dark packs | Plain filled circle with no outline | `GradientDrawable` oval with a 2dp contrasting stroke ring (light ring on dark packs, dark ring on light packs). |
| R2-4 | Chat top bar icons were plain grey/dark line icons, not zine-styled | `QkThemedActivity` flat-tinted menu icons with `textSecondary` | Added `getUntintedMenuItems()` opt-out and styled `call`, `encrypted`, `raw`, `info`, `search`, `add`, and overflow icons as Cyber-Zine sticker badges with bold borders, hard offset drop shadows, and active light/dark pack colours. |
| R2-5 | Settings > About > Changelog missing 4115 | 4115 rev 1 APK was built before 4115 was added to `changelog.json` | Updated `data/src/main/assets/changelog.json` with 4115 + Revision 2 before building; `AboutController` sorts descending by `versionCode`. |
| R2-6 | NEW IN P-SMS dialog SHOW CHANGES showed only "Version 4.1.0_CyberKine" | `assets/changelog.json` inside 4115 rev 1 APK lacked 4115, and `ChangelogManagerImpl` returned empty when `seen == versionCode` | Compiled 4115 into `assets/changelog.json` and added fallback in `ChangelogManagerImpl` to show the current build's notes whenever `changelogs` would be empty. |
| R2-7 | About credits order and formatting | Shared lines, originals first | Each credit on its own line, Frog Intel first across Developer, Source code, and Contact. |
| R2-8 | Widget: Demo Mode compose button did nothing; normal mode row tap did not open chat | All 3 `PendingIntent`s shared `requestCode = 0` and `MainActivity` without distinct actions or Android 12+ `FLAG_MUTABLE` on `setPendingIntentTemplate` | Distinct `requestCode` (`appWidgetId * 10 + 1/2/3`) and actions, `FLAG_IMMUTABLE` for header/compose, `FLAG_MUTABLE` for row template, `demo_compose` opens demo chat via `MainViewModel`, `MainActivity.onNewIntent` calls `setIntent(intent)`. |
| R2-9 | Attachment open/share with narrowed FileProvider | `provider_paths.xml` narrowed to `QKSMS/` | Verified `savePart` writes to `QKSMS/Media` and `viewFile`/`shareFile` only use `savePart` files; added app-private `cache-path` and `files-path` entries while keeping external storage strictly under `QKSMS/`. |

### Verification (4115 revision 2)
- 254 unit tests pass, 0 failures, 0 errors (including new `DraftClearingTest`).
- ARM-only (`arm64-v8a`, `armeabi-v7a`), zipaligned debug and release APKs signed with certificate SHA-256 `0c591d7d91bcde24de5bec1c3fbfd13b5775cabce5709be55d7097ece57b2788`, verified with `apksigner` (v1+v2+v3) and `aapt`.
- Verified `assets/changelog.json` inside both APKs contains 4115 and all Revision 2 notes.

## Build 4115 (revision 3) — 31 Dec 2026

Same versionCode 4115 and versionName "4.1.0_CyberKine"; installs over 4115 (revision 2).

| # | Issue or request | Root cause | Fix |
|---|---|---|---|
| R3-1 | About credits still ran together on one line | Android collapses literal line breaks in strings.xml. The compiled 4115 (revision 2) strings contained spaces between the credits; PreferenceView itself did not flatten them. | Developer, Source code and Contact now use explicit escaped newlines. Frog Intel remains first. |
| R3-2 | Choose a custom profile icon | Portraits were only assigned automatically, or the contact photo was used. | Tapping a profile icon in the chat list, search results, Chat Details or a message avatar opens a zine-themed picker of the 27 portraits in PortraitPicker.ALL (10 and 21 excluded). "Reset to automatic" restores the contact photo or automatic portrait. Choices are stored in private SharedPreferences (custom_portraits) per contact address and per group thread. AvatarView, GroupAvatarView, notifications and the widget use the choice. Demo Mode is unchanged. |

Incoming message avatars remain intentionally hidden, as before. The main entry points are the chat list and Chat Details.

Verification: 131 unit tests pass, 0 failures. ARM-only zipaligned debug and release APKs signed with certificate SHA-256 0c591d7d91bcde24de5bec1c3fbfd13b5775cabce5709be55d7097ece57b2788. See TEST_CHECKLIST_4115_R3.md.


## Build 4115 (revision 4) — 31 Dec 2026

Same versionCode 4115 and versionName "4.1.0_CyberKine"; installs over 4115 (revision 3). Only the release APK was built for this revision.

- **Selective backup:** the backup button opens a themed sheet with seven ticks, all ticked at first: Messages (SMS/MMS), Drafts, Scheduled messages, Chat pins, archive, names & per-chat settings, Custom portraits/icons, Settings & theme, Block list. A small line says encryption keys are not included because backups are not encrypted.
- **Coverage:** Settings & theme stores every default SharedPreferences value except encryption keys, the reset phrase, Demo Mode, and per-chat keys. Per-chat keys (notifications, previews, wake, vibration, ringtone, per-recipient theme and theme pack, spam marks) are stored in the chat-state section by recipient, because thread and recipient ids differ between phones. Portraits store group keys by recipients. Hidden-message markers and the temporary clipboard-clear store are not backed up, because they point at device-specific rows or hold copied text.
- **File format:** the JSON records "sections". Older files have no section list and restore messages only.
- **Restore merge:** messages are skipped when the same address, date, box and body are already on the phone (MMS included). Each restored message gets the thread id of the existing chat for its recipients (conversation match, otherwise getOrCreateThreadId). Drafts, scheduled messages, blocked numbers, portraits and chat state are applied to that same chat and are not duplicated. Restoring the same file twice adds nothing.
- **Code:** RestoreMerge.kt holds the pure rules; BackupRepositoryImpl.kt does the backup and restore.

Verification: 142 unit tests pass, 0 failures (131 existing + 11 new RestoreMerge tests). ARM-only zipaligned release APK signed with certificate SHA-256 0c591d7d91bcde24de5bec1c3fbfd13b5775cabce5709be55d7097ece57b2788. See TEST_CHECKLIST_4115_R4.md.
