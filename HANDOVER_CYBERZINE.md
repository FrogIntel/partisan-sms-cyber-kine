
Everything a person or agent needs to take over this project, in one place.

## 1. What this is

**P-SMS (Partisan SMS)** is a fork of **QKSMS** (a Material Design SMS/MMS app).
It has been rebranded to `org.cpartisans.psms` and adds end-to-end encryption
(`by.cyberpartisan.psms.PSmsEncryptor`).

- **Version:** 4.1.0_Cyber-Zine (versionCode 4115, revision 3)
- **SDK:** minSdk 21, targetSdk 29, compileSdk 29
- **Package:** `org.cpartisans.psms` (noAnalytics flavour)
- **Current commit:** the build 4115 (revision 3) commit at the end of the git history. The latest round is at the end of this document.

## 2. Repository layout

Multi-module Gradle + Kotlin project. Five modules:

| Module | Role |
|---|---|
| `:presentation` | UI: activities, view models, adapters, compose screen, settings |
| `:domain` | Pure Kotlin: models, interactors (use cases), repositories interfaces |
| `:data` | Realm persistence, SMS/MMS repository implementation, policy + receivers |
| `:common` | Shared UI/theme/util code |
| `:android-smsmms` | Vendored library (compileSdk 25): `android-smsmms` + `send_message` |
| `:tools` | Sprite-slicing scripts (assets) |

The app is **Realm-based** (not Room/ContentProvider-backed for its own DB).
Messages, conversations, parts and recipients are Realm objects.

## 3. Build & test

```sh
# Full debug APK (noAnalytics flavour)
./scripts/build-debug.sh

# Compile a module
./scripts/build-debug.sh :presentation:compileNoAnalyticsDebugKotlin

# Unit tests
./scripts/build-debug.sh :data:testNoAnalyticsDebugUnitTest :presentation:testNoAnalyticsDebugUnitTest

# Production build (needs signing config — not in the repo)
./scripts/build-debug.sh :presentation:assembleNoAnalyticsRelease
```

- Debug APK output: `presentation/build/outputs/apk/noAnalytics/debug/P-SMS-v4.1.0_Cyber-Zine-noAnalytics-debug.apk`
- 80 unit tests pass (28 data, 52 presentation).
- The latest round was also checked on an Android 11 x86_64 emulator with invented data. MMS and dual SIM still need a real phone.

## 4. What changed this session (commits)

| Commit | What |
|---|---|
| `2665e04` | Enforce MMS download policy end-to-end; blocked-thread banner; theme-pack reload; internet-messaging RFC |
| `ddb981a` | Make SMS send failures visible; fix dual-SIM routing |
| `389f042` | **Fix MMS download + dual-SIM SMS send** (root causes from device log) |

### 4.1 MMS download policy
- `MmsDownloadPolicy` (`data/.../util`) decides Always / Wi-Fi-only / Never.
- `MmsAutoDownloadSync` bridges the policy to the engine's `auto_download_mms` flag
  (the vendored `android-smsmms` cannot see `:data`).
- `MmsDownloadPolicyReceiver` re-evaluates on connectivity change; `QKApplication` seeds at startup.
- Manual **Download message** action in the compose menu (`MmsDownloadTrigger`) uses
  `ACTION_ENABLE_AUTO_RETRIEVE`.

### 4.2 The two bugs fixed by `389f042` (from the device log)
Both were found by reading the actual logcat:

1. **MMS never downloaded.** The manifest declared `RECEIVE_MMS` but **not**
   `RECEIVE_WAP_PUSH`. Android logged
   `lost android:receive_wap_push: (no permission to fix)` and tore down the
   default-SMS role, so `TransactionService` exited (`not default app, so exiting`).
   **Fix:** added `RECEIVE_WAP_PUSH` to the manifest.
   Also `Utils.isDefaultSmsApp()` used the deprecated `Telephony.Sms.getDefaultSmsPackage()`
   (returns null on Android 10+); it now asks `RoleManager` via reflection (the module
   compiles against SDK 25) with the old check as fallback.

2. **SMS never sent (silent).** The log showed the same message id sent 3× with no
   exception and no sent-callback. **Fix:** each SMS part now gets its own
   `PendingIntent` request code (they previously shared one, so `FLAG_UPDATE_CURRENT`
   made each part overwrite the last). `SmsSentReceiver` now logs the result code.

### 4.3 "Needs download" state
- The cursor mapper stamps `AttachmentType.NOT_LOADED` on **every** MMS and never updates it.
- So `ComposeState.hasUndownloadedMms` is keyed on **absent parts**, not on the enum.
- Undownloaded MMS render **"MMS not downloaded — tap ⋮ › Download message"** instead of an empty bubble.

## 5. Open items (not done)

- **On-device verification** of the MMS and dual-SIM fixes (needs a real SIM).
- **Settings UI** for the MMS policy (Always / Wi-Fi-only / Never) — currently only reachable via `Preferences.mmsDownloadPolicy`.
- **Notification action** for deferred MMS (currently only the in-thread menu action).
- **Internet messaging** — design only, see `INTERNET_MESSAGING.md`.
- **Release signing** — the APK is debug-signed; a release build needs a signing config.

## 6. Gotchas

- `android-smsmms` compiles against **SDK 25** — no `RoleManager` in its SDK, so reflection is used.
- The **merged manifest** is the source of truth for permissions; verify `RECEIVE_WAP_PUSH`
  is present after any manifest change.
- Debug variants use `com.moez.QKSMS` as the namespace in some places, but the shipped
  applicationId is `org.cpartisans.psms` — check the merged manifest, not the module one.
- `RECEIVE_WAP_PUSH` is required to hold the default-SMS role; without it the role is torn down.


---

## 7. Cyber-Zine fix round — commit `126941f`

Repo: `/workspace/partisan-sms-app-v2` (history: 252dd53 → `84def57` import of the user's 389f042 snapshot, because its history bundle was missing commits → `126941f` → `2d1fece`).

1. **Light/tinted packs:** `values-night-v27/themes.xml` gave `AppTheme.Light` the black parent, so the light packs rendered on black in system dark mode. It now uses `AppLightBaseTheme` with light status/nav bars, and `QkThemedActivity.applyPackSurfaces()` paints each pack's background/surface/bar colours.
2. **Haptics:** new `Context.zineVibrate()` in `zineFeedback.kt` drives `Vibrator` directly (18 ms tap / 35 ms long-press), gated only on Settings › Haptic feedback. Attached to Settings rows (`PreferenceView`), drawer rows, tabs, compose, SEND, filter chips, theme packs and conversations.
3. **NEW badge** (`@id/newBurst`): shows only when unread threads exist (or demo unread); tapping it applies the UNREAD filter. Otherwise it shows the shield-lock stamp.
4. **BLOCKING tab:** `NavItem.BLOCKED_MESSAGES` → `Navigator.showBlockedMessages()` → `BlockingActivity` + `EXTRA_BLOCKED_MESSAGES` opens `BlockedMessagesController` directly; the drawer Blocking item still opens the settings.
5. **OFF THE GRID → ON-GRID E2E:** sticker `res/drawable-nodpi/cz_badge_on_grid_e2e.png` in the Inbox footer and drawer; old PNG removed.
6. **Filters** (`@id/zineFilters`): DEFAULT (selected on launch) · UNREAD · ENCRYPTED · CONTACTS · UNKNOWN, on Inbox and Archived and in Demo Mode.

Deliverables: `partisan-sms-cyberzine-arm-debug.apk` (arm64-v8a + armeabi-v7a, zipaligned, debug-signed, verified) and `partisan-sms-cyberzine-source.zip` (repo with .git, no build/.gradle/.idea).

## 8. Contrast & theme-switch follow-up — commit `2d1fece`

- **Root cause:** `AppComponentManager.isLightTheme()` reached into the Dagger component before injection. On the device it fell back to dark, so light packs got the dark XML theme's ink: white text, a white hamburger icon and white `?attr/zineInk` rows. Meanwhile `applyPackSurfaces()` painted the backgrounds cream. Its early return and one-way colour map also let a dark pack keep cream surfaces after switching back.
- **Fix:** `isLightTheme(context)` reads `theme_pack` straight from SharedPreferences (QkThemedActivity + QkReplyActivity). `applyPackSurfaces()` always maps both dark (#000000/#0D0D0D) and light (#F4F1E8/#FFFDF6) surfaces to the active pack, switches text that would vanish on plain surfaces (white/cream on light packs, near-black on dark) to the pack's textPrimary/textSecondary, and tints the toolbar navigation icon.
- **Filter chips:** unselected chips used `zine_ink` (#000) text on the black `cz_9_box_black_white`. They are now a pack-surface fill with a 2dp pack-ink border and pack-ink text. The selected chip keeps the accent slab with theme textPrimary ink. Labels are centred with 6dp vertical padding.
- Unselected tabs and the drawer Inbox/Archived labels use `colors.themePack().textPrimary`.
- Tests: 55/55.

## 9. Filter-crash & drawer/settings ink follow-up — commit `0d96152`

- **Filter + tab switch made the app unresponsive:** `filtered()` ran Realm queries on async page data that was not loaded yet or had been invalidated by the tab switch, plus list-link conditions (`recipients.contact`) Realm can reject. The exception was thrown inside `render()` and killed the view subscriptions. Now: skip when `!isValid || !isLoaded`, filter in Kotlin on real fields (`unread`, `encryptionKey`, `recipients[].contact`), re-query with `in("id", ids)`, and wrap everything in try/catch that falls back to the unfiltered list.
- **White text on cream in drawer and Settings/Blocking rows:** the ink-flip pass in `QkThemedActivity.applyPackSurfaces()` stopped at the rows' ripple/selector background (selectableItemBackground). It now looks through `RippleDrawable` and `StateListDrawable`.
- Tests: 55/55.

## 10. 4.1.0_Cyber-Zine — commit `0dea217`

versionCode 4100, versionName 4.1.0_Cyber-Zine.

- **Icon:** the transparent icon is used for the legacy launcher icon (kept transparent), the adaptive foreground (mipmap-xxxhdpi, inside the safe zone) and a black adaptive background. In-app uses of the launcher icon pick it up automatically.
- **1 Light themes:** new light 9-patches (`cz_9_box_black_white_light`, `cz_9_card_selected_light`) and `cz_card_selector_light`, selected through the theme attrs `czCardBox`/`czCardSelector`. Conversation cards, contact rows, compose/search boxes and drawer boxes use them. Incoming bubbles too. Root cause of black cards: `values-night/themes.xml` forced light packs onto the dark base whenever the system was in night mode. Light packs now stay light at night.
- **2 Presets:** ThemePackAdapter paints each preview with a GradientDrawable of that pack's own background instead of a tint.
- **3 Immediate apply:** tapping a pack recreates the hosting activity after 150 ms; the preference-trigger debounce went from 400 ms to 150 ms.
- **4 Deletion:** if the stored contentId matches no provider row (0 or stale), the row is looked up by thread+body (SMS) or thread+date (MMS), deleted by its real id, and the contentId is repaired. If no provider row exists at all, the local copy is removed. Failure is reported only when a row still exists and could not be deleted.
- **5 Advanced filters:** an ADVANCED ▾ button reveals DELIVERIES, PINCODES, ADVERTS and SPAM chips. DEFAULT stays the default. Rules are in `common/util/TopicRules.kt`.
- **6 Link trackers:** Settings › "Strip link trackers: examples & test" shows 4 before/after samples. Test sends them by SMS to the device's own number (line1Number), or says the number is unavailable. Nothing is sent to anyone else.
- **7 About:** version shows "P-SMS 4.1.0_Cyber-Zine (build 4100)"; developer/copyright text updated for Cyber-Zine.
- **8 Mobile only:** matches mobile labels case-insensitively, including common variants and "Work Mobile", instead of the exact localized "Mobile".
- **9 Blocking:** the Blocked messages menu gains Select all, Delete all blocked, Block all senders (selected or all), and Export/import blocked list (JSON via the system file picker).
- **10 Spam:** Settings › "Spam filter & spam manager" lists conversations by local rules, with Spam/Deliveries/Pincodes/Adverts/All views, rule toggles, select all, Block selected (adds to blocked conversations and the blocked numbers list), Not spam (remembered, never flagged again) and Purge selected.
- **11 Avatars:** 24 new portraits (avatar_zine_06..29). AvatarView picks a topic group from the contact name/address keywords (delivery, bank/code, shop, spam, friends, work, otherwise people) and stays stable per thread via the hash.
- Tests: 55/55. Not verified on a device.

## 11. Phone-test fixes, links, final bug pass — commits `9ff13e0` and `360f3f8`

versionName stays 4.1.0_Cyber-Zine. versionCode goes 4101 → 4102, so it installs over the last build and shows the "New in P-SMS" list once.

"Emulator" below means Android 11, x86_64, invented data only.

| # | Reported | Fix | Emulator check |
|---|---|---|---|
| 1 | White text on light backgrounds in chats | `MessagesAdapter` resolved the bubble from the application context, which has no pack theme, so it got no bubble and white text. It now uses the row's own context and `?attr/zineInk`. The demo chat was still black on light themes; `DemoComposeActivity` is now a `QkThemedActivity`. | Checked, light and dark |
| 2 | BLOCKING icon on light themes | Outlined sprites `cz_ic_skull_outlined` and `cz_ic_bolt_outlined` | Checked |
| 3 | ADVANCED should be a popup | Own popup with counts, SHOW ALL and SPAM MANAGER | Checked |
| 4 | Tracker test said number unavailable; ugly screen | Restyled screen. TRY IT HERE works offline. TEXT YOURSELF lets you type your number, because many SIMs don't store it. Full-length numbers only. | Sent and received |
| 5 | Spam screens off-theme and unproven | Restyled with `ZineUi`; logic in `SpamManager.kt` with tests | Classify, not spam, block, purge and select all checked. A blocked sender's next text stayed out of the inbox. |
| 6 | Wallpaper stayed dark after picking a light theme | Every open `QkThemedActivity` watches the active pack and recreates itself | Picker, Settings and inbox checked in both directions |
| 7 | New sprites didn't match | `avatar_zine_06..29` redrawn as ink manga portraits | Checked |
| 8 | More demo chaff | More inbox chats, plus Archived, Locked, Blocked, Scheduled and spam | Checked |
| 9 | White sprite beside Compose | Dark ink on light themes | Checked |
| 10 | White-on-white highlight | Pink highlight in chats, accent colour in the inbox. Dark themes had a barely visible grey in chats and now use the pink too (`selectionDark`). | Checked, light and dark |
| 11 | Can't delete messages in chats | See below | Checked with write access on and off |

### Deleting messages
- Android has a hidden switch (app-op `WRITE_SMS`) that decides whether an app may change saved messages. It normally follows the default-SMS role. If P-SMS is the default app but the switch is off, Android ignores the delete and returns 0 rows without an error. The old build reported that as "may already be removed".
- **Switch on:** the message leaves the chat and Android's store.
- **Switch off:** the message leaves the chat, a notice explains that Android kept a copy, and FIX opens the default-SMS choice. `HiddenMessages.kt` stops the copy coming back: it stayed gone after Sync messages.
- **Switch back on:** the next sync removes the leftover copy from Android's store.
- Delete is now a trash button in the bar while messages are selected.

### Links: only the tracking part goes
- Chats, inbox previews, notifications and Copy now show links without their tracking parameters. The rest of the link is untouched and tapping opens it. If every parameter was tracking, the base link stays. No code path removes a whole link.
- The stored SMS/MMS is not changed. Forwarding a message still sends the original text.
- Links without http:// (`www.example.com/a?utm_source=x`) are cleaned too.
- Settings › Strip link trackers switches all of this off.
- Code: `UrlCleaner.cleanText()`. Parameter names are listed at the top of that file.
- Checked: self-test text showed `https://example.com/sale?id=42`, and tapping it opened exactly that address. Long-press on a link selects the message and does not open it.

### Found in the final bug pass and fixed
- The app's own tracker test was flagged as spam.
- The demo chat was black on light themes.
- Android-style dialogs had lime buttons on white. Light themes now use `ZineDialog.Light`.
- Leftover "QKSMS" wording in all languages. It stays in the credits, the version line, licence headers and the `/QKSMS/Backups` folder name, which existing backups rely on.
- The "Enjoying P-SMS? Rate us on Google Play" prompt in the side menu is gone. It pointed at the upstream store listing, not this build.

### Tests
80 (28 data, 52 presentation) pass, 0 fail.

### Still needs the GrapheneOS phone
- Deleting messages there. If the notice appears, tap FIX and choose P-SMS again.
- Texting yourself on a real network. Your network may charge for it.
- MMS, dual SIM, haptics and the launcher icon.
- The emulator is slow, so speed and animation were not judged.

### Seen on the emulator, not explained by app code
- "App not responding" several times while opening the inbox. The traces show Android still building the screen on an emulated CPU (about 21 s per cold start). Watch for it on the phone.
- One native crash inside Android's own runtime (ART), during a database update callback. It happened once and did not repeat.

## 12. 4.1.0 (4103) — commit `49a66b3`

versionName 4.1.0, versionCode 4103.

| # | Request | What changed | Checked |
|---|---|---|---|
| 1 | Home badge as a button | Shield (nothing unread) opens Global Encryption Key; NEW (unread) opens the newest unread conversation. Small neon ripple in the theme colour around the badge, three quick vibrations (honours Haptic feedback). Ripple plays first, then a 450 ms crossfade when the badge swaps; if the inbox is not on screen the fade waits until you return. ENCRYPTED! stamp unchanged. | Shield opened the key screen with 3 vibrations (13:16). NEW opened the unread conversation (13:04). Earlier recordings showed the small ripple. **Crossfade at 450 ms not confirmed:** in a 13:05 recording the badge went from NEW to the shield in one step, about 0.6 s after the inbox came back. |
| 2 | Notification vibration optional | Vibration row is shown under Settings › Notifications, on by default. Off posts to a channel whose id ends in `_novib` with vibration disabled. | Row visible and toggles. Off: channel `notifications_14_novib`, vibration disabled, no vibration logged. On again: channel `notifications_14`, vibration logged. |
| 3 | Scheduled recipient picker tabs | Contacts and Messages tabs; tapping a conversation selects its number. | Screenshots from 11:28–11:30 by the previous session. |
| 4 | Rapid theme switching glitch | Theme picker repaints in place while open; one rebuild when it closes. | **Not re-checked in this session.** |
| 5 | Custom colours and wallpaper | See answer below. | From code only. |
| 6 | Loan and gambling spam | `LoanSpamRules`, `GamblingSpamRules`. | Unit tests pass. |
| 7 | Earlier key-screen fixes | LOCKED empty-state button, "contact" wording, copy key, How it works steps, QR scanner. | Kept; not re-checked in this session. |

**Custom colours and the wallpaper:** picking a custom colour (Material swatch, P-SMS+ palette or colour picker) forgets the theme pack you chose and works out a pack from that colour. The pack decides the background. A pale colour only maps to the light packs (Paper Terminal, Bubblegum). Any other colour maps to whichever pack's accent is nearest, which can be a dark pack, so with a white/light theme set, a non-pale custom colour can turn the background dark.

### Tests
90 unit tests pass, 0 fail (`:data:testNoAnalyticsDebugUnitTest`, `:presentation:testNoAnalyticsDebugUnitTest`), including LoanSpamRulesTest 6 and GamblingSpamRulesTest 4.

### APKs
ARM-only (arm64-v8a + armeabi-v7a), zipaligned, signed with the Android debug certificate. versionName 4.1.0, versionCode 4103. They do not install on the x86_64 emulator, so they were not smoke-tested there; the universal debug build of the same code ran on the emulator.

### Not verified
- Badge crossfade at normal speed (see row 1).
- Rapid theme switching after the fix.
- Custom colour behaviour on screen.
- Scheduled picker tabs, key-screen fixes: not re-checked after the last builds.
- The emulator often shows the app as a black screen for 20–40 s after launch or install.

## 13. 4.1.0_Cyber-Zine (4104) — commit `bf9de5f`

Phone-test feedback on 4103 (24 Dec, 13:52): the theme picker kept the old background until you went back a screen, and the ADVANCED filter button opened its popup with a delay. The user also asked for the name 4.1.0_Cyber-Zine back. Everything else was "great".

versionName 4.1.0_Cyber-Zine, versionCode 4104.

| # | Report | Cause | What changed |
|---|---|---|---|
| 1 | Theme picker sticks the old background colour when changing theme on the same screen; it changes after going back | The 4103 fix repaints the screen in place while the picker is open. Its layout listener, which repaints newly added views, kept the colours from the first time the screen was painted. The new background was painted, then the next layout put the old one back. Going back rebuilds the screen, which is why it changed then. | The listener now always repaints with the current theme. The picker still does not rebuild the screen on every tap. |
| 2 | Delay when opening the ADVANCED filter button | The popup counted each of the four topics before it opened, and each count scanned every conversation through the spam/topic rules on the main thread. | The popup opens straight away with the filter names, and the counts appear a moment later. Each conversation is now classified once instead of once per topic. The counts are worked out the same way as before. |
| 3 | Change to 4.1.0_Cyber-Zine | 4103 had shortened the name to 4.1.0. | versionName is 4.1.0_Cyber-Zine again, including the About copyright line and the 4103 changelog entry. versionCode is 4104. |

### Tests
90 unit tests pass, 0 fail (`:data:testNoAnalyticsDebugUnitTest`, `:presentation:testNoAnalyticsDebugUnitTest`, rerun).

### APKs
ARM-only (arm64-v8a + armeabi-v7a), zipaligned, signed with the Android debug certificate (v1, v2 and v3 verified with apksigner 29.0.3). versionName 4.1.0_Cyber-Zine, versionCode 4104.

### Not verified
As the user asked, there was no emulator testing this round. The two fixes were checked by reading the code and compiling only; the user will test them on the phone.

## 14. 4.1.0_Cyber-Zine (4105) — commit `d714f2c`

Phone-test feedback on 4104 (24 Dec): four spam messages still showed in the inbox, and the user asked to remove the portrait of the woman in a veil ("we don't want religion in this app").

versionName 4.1.0_Cyber-Zine, versionCode 4105.

| # | Report | Cause | What changed |
|---|---|---|---|
| 1a | Loan spam "Need £500 today? Apply with Pay Penguin. Fast payout p..." stayed in the inbox | `LoanSpamRules` scored 0 unless the text had a lending word (loan, lend, borrow) or credit talk (credit, funds, cash...). This text has neither. | New check for loan offers that never say loan: "need £500" plus lender wording (apply, payout, approved, a link...), "fast/instant/same-day payout" with an amount or apply, and "payout" now counts as credit talk. |
| 1b | Loan spam "...have approved your £300. To review our terms visit h..." stayed in the inbox | Same: no lending word, so score 0. | New check: "approved your £300", "approved for £1,000", "accepted your 250 pounds" and close variants. |
| 1c | Gambling spam from GarrisonBET, "One more night of over 1000 G.BP in BONUSES - Click to start" | The gambling words only match at the start of a word, so "bet" inside "GarrisonBET" was never seen, and the scoring stops with 0 when no gambling word is found. The text itself names no game. "G.BP" was not read as GBP. | Sender words that end in bet/bets/spins/casino/slots etc. (or "bet"/"spin" followed by digits, as in Bet365) count as a gambling brand, matched per word so "Elizabeth" or "Beth" are not brands. "G.BP", "G BP", "G-BP" count as money. New check for bonus offers that name no game: an amount "in bonuses", "bonuses ... click to start", "begin with <amount>", "free/welcome/deposit bonus". |
| 1d | Gambling spam from FreezeSpins, "Begin with 1000 G BP or more. Tonight and limited until Midnight. F..." | Same sender problem ("spins" glued on), no game named, "G BP" not read as money. | Same changes as 1c. |
| 1e | Sender name | The rules were given the conversation title only (`getTitle()`), which is the saved contact name when the sender is a contact, so a brand sender id could be hidden. | `TopicRules.senderLabel(title, addresses)` joins the title and the addresses. Used by the inbox filters (`MainActivity`), the spam manager (`SpamManager`, real and demo) and the demo inbox filters. |
| 2 | Remove the sprite with the woman in the Muslim veil | `avatar_zine_10` (hijab) was in the "everyone" portrait list; `avatar_zine_21` (face covered except the eyes) was in the spam/winner portrait group. Both were used in demo conversations. | Both PNG files deleted. `AvatarView` maps 10 to 9 and 21 to 22 and a missing portrait falls back to the first portrait instead of crashing. `DemoData` now uses `avatar_zine_09` and `avatar_zine_22`. No new artwork. |

### Tests
94 unit tests pass, 0 fail (`:data` 28, `:presentation` 66), rerun. New tests use the four texts from the phone test, close variants, ordinary messages that must stay out of spam, and invented numbers only.

### APKs
ARM-only (arm64-v8a + armeabi-v7a), zipaligned, signed with the Android debug certificate (v1, v2 and v3 verified with apksigner 29.0.3). versionName 4.1.0_Cyber-Zine, versionCode 4105. Neither removed portrait is in the APKs.

### Not verified
As the user asked, no emulator testing or screen checks this round. The user will test on the phone. Known limits: "need £X" plus a word like "offer" or "apply" is treated as a loan offer, so an ordinary text such as "Need £30 for the tickets? I'll apply for the refund" could be flagged. A message from a brand sender with no promotional wording at all is not flagged on the sender alone.

## 15. 4.1.0_Cyber-Zine (4106) — commit `a3a29c1`

Phone-test feedback on 4105 (24 Dec): "There's a bug in search when searching it bugs the app out".

versionName 4.1.0_Cyber-Zine, versionCode 4106.

| # | Report | Cause | What changed |
|---|---|---|---|
| 1 | Search froze the app (ANR) | `SearchAdapter.onBindViewHolder` highlighted matches in a `while (index >= 0)` loop. `MainViewModel` only searched when the text was at least 2 characters and trimmed *after* that check, so two or more spaces became an empty query. `indexOf("")` always returns the same index, so the loop never ended and kept calling `setSpan` on the main thread. | New `common/util/SearchHighlight.kt` returns the highlight ranges. It gives no ranges for a blank query, always moves forward by at least one character, and keeps every range inside the title. `SearchAdapter` uses it. `MainViewModel` treats blank input (only spaces) like an empty search box and goes back to the inbox, and it never searches for an empty query. |
| 1b | Possible crash on names with accents or special letters | The first match position was found in the accent-stripped title but applied to the original title. Stripping can change the length (e.g. the fi ligature becomes two letters, a letter plus a combining accent becomes one), so the highlight could fall outside the title. | `SearchHighlight` strips the title one character at a time, remembers which original character each stripped character came from, and maps matches back to the original title. Combining accents after a match stay inside the highlight. |
| 2 | In Demo Mode, searching replaced the demo conversations with real conversations | The search always ran `conversationRepo.searchConversations`, which reads the real database, and the results screen always showed `SearchAdapter`. | In Demo Mode the view model does not read the database. `MainActivity` shows the new `DemoSearchAdapter`, filled by `DemoSearch.search`, which looks through the invented demo conversations (inbox, archived and locked) by name, sender id and message text. Name matches come first, then message matches, most matches first, like the real search. A tap opens the demo conversation in `DemoComposeActivity`, the same as tapping a demo row. With Demo Mode off, search is unchanged. |

Also: the in-app changelog has an entry for build 4106.

### Tests
103 unit tests pass, 0 fail (`:data` 28, `:presentation` 75). New: `SearchHighlightTest` (5: blank query, repeated matches, accents and combining marks, a title that grows when stripped, overlapping matches) and `DemoSearchTest` (4: blank query, name before message matches, case and accents, only the given demo conversations).

### APKs
ARM-only (arm64-v8a + armeabi-v7a), zipaligned, signed with the Android debug certificate (verified with apksigner 29.0.3). versionName 4.1.0_Cyber-Zine, versionCode 4106.

### Not verified
As the user asked, no emulator testing or screen checks this round. The fixes were checked by unit tests and compiling only; the user will test on the phone.

## 16. 4.1.0_Cyber-Zine (4107) — commit `6336646`

Phone-test feedback on 4106 (24 Dec): "With sprites some are used loads others appear like once can you improve this?" / "Profile icons I mean"; "And make like finance a financial icon, banking a banking icon, delivery a delivery icon, people you can make people, junk make a spam icon, you get what I mean"; and "And all notes I've said since last version plz" (notification profile icons, missed calls in the spam remover, spam filters checking registered sender names).

versionName 4.1.0_Cyber-Zine, versionCode 4107.

| # | Report | Cause | What changed |
|---|---|---|---|
| 1 | Some profile icons were used loads, others appeared about once | `AvatarView` picked a topic group from words in the contact name or address. Most ordinary contacts matched no topic and fell into the "everyone" list, which held only 13 of the 27 portraits. The other 14 portraits (delivery, bank, shop, spam, family, work groups) only appeared when a topic word matched, which rarely happened. Checked with a simulation of 480 invented names and numbers: all 480 fell into "everyone"; the 13 portraits were used 31 to 46 times each, the other 14 never. | New `common/util/PortraitPicker.kt`. Ordinary contacts now choose from all 16 face portraits, through a mixed hash of the name (or the address when there is no name), so each face is used about equally and the same contact always gets the same icon. |
| 2 | Icons should match the kind of sender: finance, banking, delivery, people, junk | Topic groups existed but were rarely reached, and finance and banking shared one group. | The picker sorts each sender by name and address: **delivery** (delivery truck 04, courier in a helmet 12, parcel 13, delivery scooter 14); **banking** (bank vault door 15); **finance** (card payment terminal 17, padlock with key 16); **junk/spam** (skull with envelopes 22, masked figure 23); **shop adverts** (megaphone 18, shopping bag 19), kept as their own kind so those two portraits are still used and never shown for people; **people** (the 16 faces). Within each kind the portraits are spread evenly. There is only one clearly banking portrait (the vault), so every banking sender gets it. Portraits 10 and 21 stay removed. |
| 3 | Notification messages in the notification bar don't include profile icons | Notifications only loaded the contact photo. Contacts without a photo got no icon, and the app shows a portrait for them instead. | `NotificationManagerImpl` now uses the contact photo if there is one, otherwise the same portrait the conversation shows, both for the icon next to each message and for the notification's large icon. |
| 4 | Missed calls can be purged in the spam remover area | Missed-call alert texts were listed under OTHER or not noticed, and there was no missed-call list. | New `MissedCalls.kt` recognises alert texts such as "You missed a call from ...", "Missed call from ..." and "You've missed 2 calls", but not personal messages like "Sorry I missed your call". New topic MISSED_CALL. The spam manager has a **MISSED CALLS** chip; tick alerts and press PURGE, the same as spam. Demo Mode has one invented missed-call alert. |
| 5 | Spam filters should also check the registered sender name a network sends | The loan and gambling checks gave a sender name only extra points, so a brand sender with ordinary text could stay under the threshold. | New `SenderNameSpam.kt`: an alphanumeric sender id (letters, not a phone number) that contains a lender, credit, prize or crypto brand word, or is a glued gambling or lender brand, is spam whatever the text says. Works when the keywords rule is on, and a "not spam" mark still wins. If the conversation has a phone number or short code, the sender name is not judged, so a saved contact whose name contains a word like "Cash" is not flagged. |

Also: the in-app changelog has an entry for build 4107.

Known limits: profile icons only see the sender's name and address, not the message text, so a junk text from an ordinary-looking number keeps a people icon. Lender-brand sender ids get a finance icon, because their names read as finance. Demo Mode conversations keep their hand-picked portraits.

### Tests
121 unit tests pass, 0 fail (`:data` 28, `:domain` 7, `:presentation` 86). New: `PortraitPickerTest` (4: even use across ordinary contacts, every portrait in exactly one kind, stable choice and no removed portraits, sender kinds) and `SenderNameAndMissedCallTest` (7: brand sender ids with ordinary text, saved name hiding a brand id, gambling brands, saved contacts with phone numbers not judged, not-spam marks, missed-call alerts, personal messages about missed calls).

### APKs
ARM-only (arm64-v8a + armeabi-v7a), zipaligned, signed with the Android debug certificate (v1, v2 and v3 verified with apksigner 29.0.3). versionName 4.1.0_Cyber-Zine, versionCode 4107. Neither removed portrait is in the APKs.

### Not verified
As the user asked, no emulator testing or screen checks this round. The changes were checked by unit tests and compiling only; the user will test on the phone.

## 17. 4.1.0_Cyber-Zine (4108) — commit `fb6f74d`

Notes recorded after 4107 (24 Dec, 15:33 to 15:46): version notes dialog empty and with a URL button; profile icon matching weak (DPDGroup got a person); recipient picker opens the conversation instead of selecting; hold send to schedule; funky draggable scrollbar; update the HTML; deliver the full set. Built after the user said "Go bro" at 15:46.

versionName 4.1.0_Cyber-Zine, versionCode 4108.

| # | Report | Cause | What changed |
|---|---|---|---|
| 1 | "New in P-SMS" dialog showed only MORE and DISMISS, no list of changes | The list was a RecyclerView with wrap_content height inside the dialog's ConstraintLayout. It was most likely measured with no height, so the notes were there but not visible. MORE opened the project's releases page on GitHub. | The list is now a plain vertical list inside a ScrollView, filled directly by the dialog, grouped under ADDED, IMPROVED and FIXED. MORE is removed; DISMISS stays. The 4107 dialog was empty but still counted as seen, so the first dialog after updating from 4107 also shows the 4107 changes, followed by the 4108 changes. |
| 2 | Matching icons to senders is weak; DPDGroup got a person | Short brand words such as "dpd" only matched as whole words, so "DPDGroup" did not match "dpd". | Brand names are now also matched when glued to other letters: DPDGroup, RoyalMail, EvriUK, HermesUK, HSBCUK, BarclaysUK, PayPalUK and similar couriers, banks, finance and spam brands. Short brands (DPD, DHL, UPS, TSB, RBS) count at the start of a sender word. This loose matching only applies when the address is an alphanumeric sender id or there is no separate contact name, so saved people keep people portraits. Even spread within each kind, stable icon per contact, and portraits 10 and 21 removed are unchanged. |
| 3 | In scheduled and group messages, picking from Messages or Contacts opened the conversation | A tap in the recipient picker closed the picker and returned that one choice. With one person chosen, compose showed that person's existing conversation. | A tap now ticks or unticks the row: ticked rows are highlighted and marked with a tick. The ticked people appear as chips in a list at the top, each with an ✕ to remove it, next to a DONE button. DONE returns all ticked people to the message, so a group message can be batched. The same picker is used for new, group and scheduled messages. |
| 4 | Holding send should turn it into a timer and open scheduling on release | Send only reacted to taps. | Press and hold send: after the long-press time the button shows a timer icon and vibrates briefly. Letting go opens the scheduled-message time picker. A normal tap still sends. Sliding off the button cancels the hold. |
| 5 | Funky scrollbar for long lists including the blocking list; draggable, auto hides and appears | Lists used no visible scrollbar. | New `ZineScrollBar`: a slanted accent-coloured thumb with an ink outline and grip lines on the right edge. It appears when the list scrolls, fades out about a second after scrolling stops, and can be dragged to move quickly through the list. It is added to the app's vertical lists, including the blocked messages and blocked numbers lists. Lists that fit on screen do not show it. |

Also: the in-app changelog has an entry for build 4108.

### Tests
122 unit tests pass, 0 fail (`:data` 28, `:domain` 7, `:presentation` 87). New: glued brand sender ids get their kind (DPDGroup, RoyalMail, EvriUK, HSBCUK, PayPalUK, GarrisonBET and others; saved people stay people).

### APKs
ARM-only (arm64-v8a + armeabi-v7a), zipaligned, signed with the Android debug certificate (v1, v2 and v3 verified with apksigner 29.0.3). versionName 4.1.0_Cyber-Zine, versionCode 4108. Neither removed portrait is in the APKs.

### Not verified
No emulator testing or screenshots this round, to save credit. The showcase describes the changes in text cards. The user will test on the phone.

## 18. 4.1.0_Cyber-Zine (4109) — commit `989e8d2`

Phone-test reports on build 4108 (24 Dec, 15:57 to 16:21). versionName 4.1.0_Cyber-Zine, versionCode 4109.

| # | Report | Cause | What changed |
|---|---|---|---|
| 1 | "U forgot the release notes?" The New in P-SMS dialog showed the version, a large empty area and DISMISS. | The 4108 change fixed the list height, but that was not the real cause. The notes were filled in, but the note views created in code took the dark theme's white text colour, and the dialog box is always cream, so the text was white on cream. The title used the same white. | `ChangelogDialog` now finds the list on its own inflated layout and sets dark ink on the title, version, notes and DISMISS. `ChangelogManagerImpl` shows the 4107 and 4108 notes again when the last seen version is 4108, so a dismissed empty 4108 dialog does not lose them. On the emulator, after setting the seen version to 4108, the dialog listed the 4107 and 4108 notes with DISMISS and no MORE. |
| 2 | "There's no drafts section." | Drafts are stored on `Conversation.draft`, and the inbox marks them, but there was no drafts page or menu item. A draft in a new message that had no conversation yet was not saved, because `saveDraft` only updates an existing conversation. | New DRAFTS item in the side menu, under ARCHIVED, opens a Drafts page listing conversations with a non-empty draft (archived included, blocked left out). Back returns to the inbox. Demo Mode shows no real drafts. `saveDraftForAddresses` saves a draft for a new message under its recipients' thread, creating the conversation if needed, so it appears in DRAFTS. |
| 3 | Holding send should open the calendar and clock, not the group / scheduled message screen. | 4108 called `schedule.performClick()` on release, which goes through the attach-panel schedule button and its billing check instead of opening the picker directly. | On release after a hold, send now calls `requestDatePicker()` directly: the calendar, then the clock. A normal tap still sends. |
| 4 | The funky scrollbar can be dragged in the multiple-recipients view of a group message but not in the other lists. | Not reproduced: on the emulator, dragging the inbox scrollbar did move the list. Likely causes are the narrow 22dp touch strip, the bar sitting under later views, or the hidden bar swallowing edge swipes. | The bar is 32dp wide, raised above other views and brought to the front. While hidden it lets touches through to the list; once it is showing, a touch anywhere on it grabs and drags the thumb. |
| 5 | "profile icons are not matching content". | Icons only looked at the sender name and address, so a delivery, bank or junk text from an ordinary number kept a people icon. | When the sender is an unsaved number or sender id whose name and address give no kind, `PortraitPicker` also reads the latest message: spam rules give JUNK, delivery words DELIVERY, verification codes and bank words BANKING, loan/payment/credit words FINANCE, advert words ADVERT. Saved contacts stay people. The sender's own kind still wins. Used in the conversation lists, search, blocked messages, scheduled messages, the message view and notifications. Stable per sender, even spread within a kind, portraits 10 and 21 stay removed. |
| 6 | "some reason the themes didn't load?" Theme pack cards and the MATERIAL / P-SMS+ labels showed, but the area below was blank. | The 4108 scrollbar wraps any vertical list whose parent is not a ConstraintLayout in a FrameLayout. The theme screen's colour list is declared inside the ViewPager, and the pager only shows its direct children, so the wrapped list disappeared. The device log has no exception for this, which fits a layout change rather than a crash. | `ZineScrollBar` no longer touches lists whose parent is a ViewPager or ViewPager2. |

### Tests
123 unit tests pass, 0 fail. New: latest message content matches ordinary numbers to a kind.

### APKs
ARM-only (arm64-v8a + armeabi-v7a), zipaligned, signed with the Android debug certificate SHA-256 0c591d7d91bcde24de5bec1c3fbfd13b5775cabce5709be55d7097ece57b2788. versionName 4.1.0_Cyber-Zine, versionCode 4109. Neither removed portrait is in the APKs.

### Not verified
The drafts list with a saved draft, hold-send, scrollbar dragging on the phone, content-based icons and the theme screen were not checked on a screen in this build. The user will test on the phone.

## 19. 4.1.0_Cyber-Zine (4110) — commits `1dd5ae9`, `3422b64` (AGENTS.md)

Built from the notes recorded after 4109. The user said "all go for next version" at 16:33 UK on 24 Dec 2026.

| # | Note | Cause / finding | Change |
|---|---|---|---|
| 1 | "cannot read changelog... shows a message then a option to unhide and reveal the changes" | The 4109 list was washed out on the phone. | New in P-SMS opens with a short message and a SHOW CHANGES button. Tapping it reveals the list in dark ink (#111111) on a cream box (#FFFDF6); the button then reads HIDE CHANGES. No MORE button. If 4109 was the last seen version, the 4107 to 4109 entries are listed again. |
| 2 | Showcase HTML not understood by the user's mate; make it simple, tidy, to the point, a little more minimalist | The hero led with the design name and many feature chips. | Hero now says "P-SMS is a text messaging app for Android" with six short chips. A short "WHAT IS P-SMS?" section follows, then NEW IN 4110. Older build sections are collapsed and the nav is cut to five links. No new screenshots. |
| 3, 5 | "drafts has compose button > press it app crashes"; "Actually compose button is broken in app?" | 4109 made draft saving on pause call `conversation.blockingFirst(null)`. A new message opens the contact picker straight away, which pauses compose before a conversation exists, so the main thread waited forever. The emulator showed an ANR in `ComposeActivity.onPause` after COMPOSE from both the inbox and Drafts. So compose was broken outside Drafts too. | The current conversation is read without blocking. |
| 4 | "drafts also has filters on, not necessary" | The filter row was shared with the inbox. | The filter row is hidden on the Drafts page. |
| 6 | Slight glitch going back from theme selection; fade back to settings | The back transition was the sideways slide. | Going back from the theme picker to Settings uses a fade (`QkFadeChangeHandler`). |

The scrollbar and profile icons were left as in 4109.

### Tests
123 unit tests pass, 0 fail. On the emulator (universal debug APK): COMPOSE from the inbox and from Drafts opened NEW MESSAGE without freezing or crashing; Drafts showed no filter row; the dialog showed the message on cream, and SHOW CHANGES revealed a readable list. The fade back from theme selection was not checked on a screen.

### APKs
ARM-only (arm64-v8a + armeabi-v7a), zipaligned, signed with the Android debug certificate SHA-256 0c591d7d91bcde24de5bec1c3fbfd13b5775cabce5709be55d7097ece57b2788 (v1, v2 and v3 verified with apksigner 29.0.3). versionName 4.1.0_Cyber-Zine, versionCode 4110.

## 20. 4.1.0_Cyber-Zine (4111) — commits `dfcccc9`, `819e120` (AGENTS.md)

Built from the two notes recorded after 4110. The user said "Website is better thanks and go" at 17:39 UK on 24 Dec 2026.

| # | Note | Cause / finding | Change |
|---|---|---|---|
| 1 | Phone test of 4110: "Theme back doesn't fade smoothly it just glitches back." | On a pop, Conductor puts Settings back into the container *below* the theme picker. The 4110 fade faded Settings in from transparent underneath the opaque picker, so nothing visibly changed, and when the animation ended the picker was removed and Settings appeared at once. Also, if the theme was changed while the picker was open, the activity is rebuilt (`recreate()`) when the picker closes, and that swap has no transition. | Going back, Settings stays opaque and the theme picker on top fades out over 320 ms. After a rebuild, a picture of the screen taken just before `recreate()` is laid over the new screen and faded out over 260 ms. Other screens keep their sideways slide. |
| 2 | Showcase: "each tab with images > when viewing image > can slide left right and view other images in the tab" | The zoom view showed only the tapped image. | When an image is open, swiping left or right (or dragging with a mouse) shows the next or previous image in the same album. There are also ‹ › buttons and left/right arrow keys, a "2 / 9" counter and a close button. It wraps from the last image to the first. Tapping the dark area still closes. |

The showcase keeps the simpler 4110 layout and the end-to-end encryption section (nav ENCRYPTION, chip END-TO-END ENCRYPTION, section id="e2e"). The 4110 line "going back from theme selection to settings now fades smoothly" was corrected to say the phone still jumped back. No new screenshots.

### Tests
123 unit tests pass, 0 fail. The showcase swipe, buttons, arrow keys and close were checked in headless Chrome with touch emulation. The theme back fade was not checked on a screen or emulator; the user will test on the phone.

### APKs
ARM-only (arm64-v8a + armeabi-v7a), zipaligned, signed with the Android debug certificate SHA-256 0c591d7d91bcde24de5bec1c3fbfd13b5775cabce5709be55d7097ece57b2788 (v1, v2 and v3 verified with apksigner 29.0.3). versionName 4.1.0_Cyber-Zine, versionCode 4111.

## 21. 4.1.0_Cyber-Zine (4112) — commit `f4a26dd`

| # | Note | What was found | What changed |
|---|---|---|---|
| 1 | Going back from theme selection to Settings still glitches, not a smooth fade | In the phone recording, both times back was pressed the theme picker cut straight to Settings with no blended frames. Then, because the theme had been changed, the app rebuilt Settings: one frame showed the list scrolled to the top with an unpainted GENERAL header, then it jumped back to its place. The 4110/4111 fades and the rebuild overlay used Android animators, which stop instantly when the system animator duration scale is 0 (animations off). The badge ripple already avoids animators for this reason. | The fade back is now driven by the frame clock and real time (320 ms), so it plays even with animations off. The picture laid over the rebuilt Settings is held for 120 ms, covering the scroll jump, then fades out over 280 ms, also on the frame clock. |
| 2 | All popups should use the proposed zine confirmation style and follow the theme | Popups were plain dialogs. | One shared styler (`ZineDialogStyle`) styles every dialog and picker window when it opens: paper box with ink outline, title on a stamped accent slab, boxed buttons (action filled with the accent). Light theme: cream paper, dark ink. Dark theme: dark paper, light ink. Labels and actions unchanged. The New in P-SMS dialog now follows the theme too. |
| 3 | NEW badge with new messages in several chats | It opened the unread inbox chat with the newest last message. In Demo Mode it opened the first unread demo chat in list order. | It now opens the oldest unread inbox chat. In Demo Mode it opens the last unread demo chat in list order. |
| 4 | Side-by-side comparison in the showcase | | New COMPARE section: a tidy table of Partisan SMS 4.0.0 and Cyber-Zine 4112, from a diff of the two source trees. Encryption section and image swipe unchanged. No new screenshots. |

### Tests
123 unit tests pass, 0 fail. Nothing was checked on a screen or emulator in this build.

### APKs
ARM-only (arm64-v8a + armeabi-v7a), zipaligned, signed with the Android debug certificate, verified with apksigner 29.0.3. versionName 4.1.0_Cyber-Zine, versionCode 4112.

### Not verified
- The theme-back cause (animator duration scale 0) is inferred from the recording and the code, not from the phone's settings.
- The popup styling relies on reading the app's window list by reflection; if Android refuses, popups keep the old look. Popup menus from the toolbar are not dialogs and are not restyled.

## 22. 4.1.0_Cyber-Zine (4113) — commit `4906e27`

Phone-test fixes for 4112. Release build only: there is no 4113 debug APK, and nothing was checked on a phone or emulator.

| # | Problem | Cause in the code | Change |
|---|---|---|---|
| 1 | Settings rows, including Theme, can stop opening | Likely the clickable picture laid over rebuilt Settings. Conductor also blocks taps until the fade completes, and Settings text dialogs could be kept from a destroyed activity. | The picture never takes taps and is removed after 2.5 s at the latest. The fade also completes on a timer. The dialogs are built for each showing. |
| 2 | SHOW CHANGES unreadable, no changes listed | Fixed dark ink on dark paper, and no notes for 4111 or 4112 | Ink follows the paper, simpler layout with a scrolling list, notes added for 4111 to 4113. Coming from 4111 or 4112 shows the missed notes too. |
| 3 | Untidy quit-without-saving buttons | A spacer pushed CANCEL away and the top edges were cut off | Equal boxes with a full outline, sized to fit the button bar. SAVE stays filled. |
| 4, 5 | First option in Font size and Notification previews drawn as a title | List rows reuse the id `title` | Only a title outside a list is stamped. The radio shows the selection. |
| 6, 7 | Light text on cream tape and lime plates | The popup styler also styled the app's other screens | Only dialog windows are styled. Popup ink is chosen from the colour directly behind the text. |
| 8 | Restore duplicated messages | Every message was inserted | Messages with the same address, date, type and text are skipped, MMS included. If the phone's messages can't be read, nothing is restored. |
| 9 | No haptics on popup buttons | Never wired up | Short tick, honouring Settings > Haptic feedback. |
| 10 | Theme back still glitchy | The rebuild fade was timed from before the first layout, so a slow phone could skip it. The popup styler could also repaint the rebuilt screen. | Both fades start at their first frame, and the picture can only be used by the screen it was taken from. |

### Not done
- The four-minute clipboard clear is noted only.
- Duplicates left by earlier restores are not removed.
- The theme-back fade and the settings tap fix need a phone test; their causes come from reading the code.

### Tests and APK
126 unit tests pass, 0 fail. ARM-only (arm64-v8a + armeabi-v7a), zipaligned, signed with the Android debug certificate SHA-256 0c591d7d91bcde24de5bec1c3fbfd13b5775cabce5709be55d7097ece57b2788, verified with apksigner 29.0.3.

The showcase has a NEW IN 4113 section and updated comparison rows, still split into Theme and Mechanics.

## 23. 4.1.0_Cyber-Zine (4114) — commit `e2cde9a`

| Problem | Cause | Change |
|---|---|---|
| Theme does not open, and other settings rows can stop responding | The theme fade handler gained a default constructor parameter in 4112. R8 then removed its no-argument constructor from the release APK, and Conductor throws without it. The error also ends the click subscription that all settings rows share. Confirmed in the 4112 and 4113 release APKs; the debug APK is not affected. | The constructor has no parameters again, and a ProGuard rule keeps it for every change handler. Confirmed present in the 4114 release APK. |
| Demo Mode looks dead after a theme change | The rebuilt screen restored the wrong value to its switch, so a tap changed the setting without a visible change. Reproduced in an automated test. | The switch is set from the saved setting after the restore. |

Section 22 row 1 names the picture over Settings as the likely cause. That was not the main cause. Its changes are kept.

### Checks
- A temporary Robolectric test tapped every visible Settings row on the debug code: fresh, after theme changes, after going to the home screen and back, and after dialogs. All rows responded except Sync, which needs the message database and could not be tested there. The test is not in the repo.
- 126 unit tests pass, 0 fail.
- Release and debug APKs are ARM-only (arm64-v8a + armeabi-v7a), zipaligned, signed with the Android debug certificate SHA-256 0c591d7d91bcde24de5bec1c3fbfd13b5775cabce5709be55d7097ece57b2788, verified with apksigner 29.0.3.

### Open
- The release APK needs a phone test: open Theme, change it, go back, then tap the other rows.
- After a theme change the Sync progress bar may not move, although the sync runs (`progressAnimator` in `SettingsController` keeps the old bar).

## 24. 4.1.0_Cyber-Zine (4115) — code commit `c18ff30`, notes commits `d9fd292`, `9a02d56`

Fixes for every item from the four 4114 bug sweeps and the 31 Dec notes.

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
| N3 | About credits | No Frog Intel credit | Added Cyber-Zine developer: Frog Intel, github.com/frogintel, note Frog Intel has no contact; originals kept | Fixed |

### Notes and limits
- Clipboard timer: an alarm is set when the app copies text. Android 10 and later only let the app in front read the clipboard, so if the alarm fires while the app is in the background it usually cannot check the clip. The check then runs the next time any app screen comes to the front, and clears the clip only if it is still the text the app copied. The copied text is kept in the app's private preferences until then.
- Sensitive keys: the app compiles against Android 10 (API 29), so the sensitive flag is written with the key name "android.content.extra.IS_SENSITIVE", which is the same value as the Android 13 constant ClipDescription.EXTRA_IS_SENSITIVE.
- Demo Mode notifications: while Demo Mode is on, new message notifications are not shown at all.
- Left as is: item 5 (incoming avatars hidden, intentional upstream) and F7 (reset phrase from any sender, Partisan's remote-wipe design). Deferred: F8 encrypted backups.

### Checks
- 126 unit tests pass, 0 fail.
- Release and debug APKs ARM-only (arm64-v8a + armeabi-v7a), zipaligned, signed with certificate SHA-256 0c591d7d91bcde24de5bec1c3fbfd13b5775cabce5709be55d7097ece57b2788, verified with apksigner and aapt from build-tools 29.0.3.
- Release dex keeps the no-arg constructors of the Conductor change handlers and controllers.
- Not tried on a phone. See TEST_CHECKLIST_4115.md.

## Future ideas (not built)

Saved in `/workspace/psms-work/future-ideas.md` on 31 Dec 2026, not scheduled. None of these are built in 4115.

- Set 1: key check by QR code plus a short spoken verification code; app lock with fingerprint or PIN and re-lock after a chosen time; hidden notification text ("New message" only); encrypted backups with a password (deferred in 4115, see F8); disguised app icon; screenshot block on by default for key screens and encrypted chats. Suggested order: hidden notification text, encrypted backups, app lock, after checking what Partisan already has.
- Set 2: duress PIN that opens Demo Mode or wipes keys; per-chat self-destruct timer after reading; key expiry reminder; link previews off by default; clear on lock (close open chat and clear copied text when the phone locks); panic button shortcut or widget that jumps to Demo Mode.

## Build 4115 (revision 2) — 31 Dec 2026

Same `versionCode 4115` and `versionName "4.1.0_Cyber-Zine"` (reinstallable over 4115 revision 1). Fixes every issue reported from the 4115 phone test:

| # | Issue | Root cause | Fix |
|---|---|---|---|
| R2-1 | **Critical data loss:** clearing a blank draft in a new message deleted/hid the whole chat | `ComposeViewModel` accessed a main-thread Realm `Conversation` on `Schedulers.io()`; clearing a draft could leave a chat hidden when `lastMessage` was unlinked | Extract `threadId` and recipient addresses on the main thread before `.observeOn(Schedulers.io())`; `saveDraft` and `saveDraftForAddresses` only clear `draft`, never delete conversations or messages, and re-link `lastMessage` from Realm `Message` rows if null. Added `DraftClearingTest`. |
| R2-2 | Chat Details (`ConversationInfo`) screen opened blank and black | `conversation_info_controller.xml` had `RecyclerView` as its root view directly inside Conductor's `ChangeHandlerFrameLayout`; `ZineScrollBar` detached it to wrap it in a `FrameLayout`, triggering Conductor detach and disposing AutoDispose before Realm emitted data | `ZineScrollBar` skips wrapping direct children of `ChangeHandlerFrameLayout`; `conversation_info_controller.xml` wraps `RecyclerView` in a `FrameLayout`. |
| R2-3 | Settings Theme colour swatch blended into background on light and dark packs | Plain filled circle with no outline | `GradientDrawable` oval with a 2dp contrasting stroke ring (light ring on dark packs, dark ring on light packs). |
| R2-4 | Chat top bar icons were plain grey/dark line icons, not zine-styled | `QkThemedActivity` flat-tinted menu icons with `textSecondary` | Added `getUntintedMenuItems()` opt-out and styled `call`, `encrypted`, `raw`, `info`, `search`, `add`, and overflow icons as Cyber-Zine sticker badges with bold borders, hard offset drop shadows, and active light/dark pack colours. |
| R2-5 | Settings > About > Changelog missing 4115 | 4115 rev 1 APK was built before 4115 was added to `changelog.json` | Updated `data/src/main/assets/changelog.json` with 4115 + Revision 2 before building; `AboutController` sorts descending by `versionCode`. |
| R2-6 | NEW IN P-SMS dialog SHOW CHANGES showed only "Version 4.1.0_Cyber-Zine" | `assets/changelog.json` inside 4115 rev 1 APK lacked 4115, and `ChangelogManagerImpl` returned empty when `seen == versionCode` | Compiled 4115 into `assets/changelog.json` and added fallback in `ChangelogManagerImpl` to show the current build's notes whenever `changelogs` would be empty. |
| R2-7 | About credits order and formatting | Shared lines, originals first | Each credit on its own line, Frog Intel first across Developer, Source code, and Contact. |
| R2-8 | Widget: Demo Mode compose button did nothing; normal mode row tap did not open chat | All 3 `PendingIntent`s shared `requestCode = 0` and `MainActivity` without distinct actions or Android 12+ `FLAG_MUTABLE` on `setPendingIntentTemplate` | Distinct `requestCode` (`appWidgetId * 10 + 1/2/3`) and actions, `FLAG_IMMUTABLE` for header/compose, `FLAG_MUTABLE` for row template, `demo_compose` opens demo chat via `MainViewModel`, `MainActivity.onNewIntent` calls `setIntent(intent)`. |
| R2-9 | Attachment open/share with narrowed FileProvider | `provider_paths.xml` narrowed to `QKSMS/` | Verified `savePart` writes to `QKSMS/Media` and `viewFile`/`shareFile` only use `savePart` files; added app-private `cache-path` and `files-path` entries while keeping external storage strictly under `QKSMS/`. |

### Verification (4115 revision 2)
- 254 unit tests pass, 0 failures, 0 errors (including new `DraftClearingTest`).
- ARM-only (`arm64-v8a`, `armeabi-v7a`), zipaligned debug and release APKs signed with certificate SHA-256 `0c591d7d91bcde24de5bec1c3fbfd13b5775cabce5709be55d7097ece57b2788`, verified with `apksigner` (v1+v2+v3) and `aapt`.
- Verified `assets/changelog.json` inside both APKs contains 4115 and all Revision 2 notes.

## Build 4115 (revision 3) — 31 Dec 2026

Same versionCode 4115 and versionName "4.1.0_Cyber-Zine"; installs over 4115 (revision 2).

| # | Issue or request | Root cause | Fix |
|---|---|---|---|
| R3-1 | About credits still ran together on one line | Android collapses literal line breaks in strings.xml. The compiled 4115 (revision 2) strings contained spaces between the credits; PreferenceView itself did not flatten them. | Developer, Source code and Contact now use explicit escaped newlines. Frog Intel remains first. |
| R3-2 | Choose a custom profile icon | Portraits were only assigned automatically, or the contact photo was used. | Tapping a profile icon in the chat list, search results, Chat Details or a message avatar opens a zine-themed picker of the 27 portraits in PortraitPicker.ALL (10 and 21 excluded). "Reset to automatic" restores the contact photo or automatic portrait. Choices are stored in private SharedPreferences (custom_portraits) per contact address and per group thread. AvatarView, GroupAvatarView, notifications and the widget use the choice. Demo Mode is unchanged. |

Incoming message avatars remain intentionally hidden, as before. The main entry points are the chat list and Chat Details.

Verification: 131 unit tests pass, 0 failures. ARM-only zipaligned debug and release APKs signed with certificate SHA-256 0c591d7d91bcde24de5bec1c3fbfd13b5775cabce5709be55d7097ece57b2788. See TEST_CHECKLIST_4115_R3.md.


## Build 4115 (revision 4) — 31 Dec 2026

Same versionCode 4115 and versionName "4.1.0_Cyber-Zine"; installs over 4115 (revision 3). Only the release APK was built for this revision.

- **Selective backup:** the backup button opens a themed sheet with seven ticks, all ticked at first: Messages (SMS/MMS), Drafts, Scheduled messages, Chat pins, archive, names & per-chat settings, Custom portraits/icons, Settings & theme, Block list. A small line says encryption keys are not included because backups are not encrypted.
- **Coverage:** Settings & theme stores every default SharedPreferences value except encryption keys, the reset phrase, Demo Mode, and per-chat keys. Per-chat keys (notifications, previews, wake, vibration, ringtone, per-recipient theme and theme pack, spam marks) are stored in the chat-state section by recipient, because thread and recipient ids differ between phones. Portraits store group keys by recipients. Hidden-message markers and the temporary clipboard-clear store are not backed up, because they point at device-specific rows or hold copied text.
- **File format:** the JSON records "sections". Older files have no section list and restore messages only.
- **Restore merge:** messages are skipped when the same address, date, box and body are already on the phone (MMS included). Each restored message gets the thread id of the existing chat for its recipients (conversation match, otherwise getOrCreateThreadId). Drafts, scheduled messages, blocked numbers, portraits and chat state are applied to that same chat and are not duplicated. Restoring the same file twice adds nothing.
- **Code:** RestoreMerge.kt holds the pure rules; BackupRepositoryImpl.kt does the backup and restore.

Verification: 142 unit tests pass, 0 failures (131 existing + 11 new RestoreMerge tests). ARM-only zipaligned release APK signed with certificate SHA-256 0c591d7d91bcde24de5bec1c3fbfd13b5775cabce5709be55d7097ece57b2788. See TEST_CHECKLIST_4115_R4.md.
