# Partisan SMS Cyber-Zine

![P-SMS Cyber-Zine Pop Edition by Frog Intel](github-page/assets/banner.png)

<p align="center">
  <a href="https://github.com/FrogIntel/partisan-sms-cyber-zine/releases/tag/v4.1.0_Cyber-Zine-4115-r4"><img alt="Latest release" src="https://img.shields.io/github/v/release/FrogIntel/partisan-sms-cyber-zine?include_prereleases&amp;label=release&amp;style=for-the-badge"></a>
  <a href="https://github.com/FrogIntel/partisan-sms-cyber-zine/releases"><img alt="Total downloads" src="https://img.shields.io/github/downloads/FrogIntel/partisan-sms-cyber-zine/total?include_prereleases&amp;label=downloads&amp;style=for-the-badge"></a>
  <a href="https://github.com/FrogIntel/partisan-sms-cyber-zine/releases/download/v4.1.0_Cyber-Zine-4115-r4/partisan-sms-cyberzine-arm-release.apk"><img alt="Download ARM APK" src="https://img.shields.io/badge/download-ARM%20APK-39a86b?style=for-the-badge"></a>
</p>

**Private texts. Loud design.** Partisan SMS Cyber-Zine is the Frog Intel-maintained edition of Partisan-SMS, based on the open-source SMS app QKSMS. It handles regular SMS/MMS and offers optional shared-key encryption, privacy controls, and a cut-paper Cyber-Zine look.

**Note** Currently aware of the Cyber Kine typo in app, this will all be fixed back to Cyber Zine in a weeks time

## Interactive showcase

<p align="center">
👉 Open the live P-SMS showcase 👈
  https://psms400.155172662727.workers.dev/ 
  https://frogintel.github.io/partisan-sms-cyber-zine/ </p>

GitHub repository pages cannot embed an external iframe in this README; the actual site under `github-page/docs/` has the embedded preview.

## Screenshots

These screenshots were extracted from the supplied showcase HTML and grouped by feature on the Pages site. Conversation names and messages are invented demo content; some captures may differ from the current revision.

| Inbox | Chat | Key exchange | Theme packs |
|---|---|---|---|
| ![Cyber-Zine inbox](github-page/docs/assets/showcase/app-01.webp) | ![Chat screen](github-page/docs/assets/showcase/app-02.webp) | ![Encryption key screen](github-page/docs/assets/showcase/updates-11.webp) | ![Neon Arcade theme](github-page/docs/assets/showcase/themes-03.webp) |
| Inbox filters | Link cleanup | Spam manager | Demo Mode |
| ![Inbox filters](github-page/docs/assets/showcase/filters-06.webp) | ![Link cleanup](github-page/docs/assets/showcase/links-05.webp) | ![Spam manager](github-page/docs/assets/showcase/spam-05.webp) | ![Demo conversation](github-page/docs/assets/showcase/demo-01.webp) |

## Features

- **Encrypted SMS:** exchange encryption keys by QR code and send encrypted text messages.
- **Nine theme packs:** light and dark Cyber-Zine palettes with bold type and cut-paper styling.
- **Demo Mode:** display invented conversations while hiding real chats from notifications, quick replies, shortcuts, sharing, and the recent-apps preview.
- **Messaging tools:** schedule SMS/MMS by holding Send, keep drafts, filter conversations, and manage spam and blocked senders.
- **MMS downloads:** choose Always, Wi-Fi only, or Never, with a manual download option.
- **Link cleanup:** remove common tracking parameters without breaking the link.
- **Ad-free build:** the distributed APK uses the `noAnalytics` build variant and has no ads.
- **Per-chat controls:** adjust notifications, message previews, and other conversation settings.
- **Custom portraits and home widget:** personalize conversation icons and launch chats from the home screen.
- **Clipboard timer:** clear copied text after 1, 4, or 10 minutes; copied keys are marked sensitive.
- **Selective backup:** choose what to restore; backups are not encrypted and never include encryption keys.
- **Data protection:** app logs stay in app-private storage and Android cloud backup is disabled.

## Install and set up

1. Download the [ARM APK from Releases](https://github.com/FrogIntel/partisan-sms-cyber-zine/releases/download/v4.1.0_Cyber-Zine-4115-r4/partisan-sms-cyberzine-arm-release.apk). It supports arm64-v8a and armeabi-v7a devices running Android 5.0 or later.
2. Open the APK and allow your browser or file manager to install apps if Android asks.
3. Open P-SMS, grant the requested SMS and contacts permissions, then set it as the default SMS app.
4. To use encrypted messaging, create a global key or a key for one conversation, share its QR code in person or over another secure channel, and scan the other person's key. Never send a key over ordinary SMS. Both people need P-SMS or a compatible app using the same encryption format.

Only someone with the matching key can read an encrypted message; anyone else sees scrambled text. Keep a safe copy of your keys: backups do not include them.

**Reset-phrase caution:** the supplied product notes say a matching reset-phrase SMS can remove keys regardless of sender. Treat reset phrases as sensitive and verify this behavior before using the feature.

## Current build highlights

Build 4115 revision 4 adds selective backups and merge-based restore that skips messages already on the phone. Backup files are **not encrypted**; encryption keys, reset phrases, and device-specific temporary data are excluded.

SMS/MMS uses your carrier and requires cellular service; carrier rates may apply. This APK is a pre-release signed with the Android Debug certificate. It only updates installs signed with that same certificate.

## Build from source

Requires JDK 11, Android SDK platform 29, and Android build tools:

```sh
git clone https://github.com/FrogIntel/partisan-sms-cyber-zine.git
cd partisan-sms-cyber-zine
echo "sdk.dir=$ANDROID_HOME" > local.properties
./gradlew :presentation:assembleNoAnalyticsDebug
```

The debug APK is written to `presentation/build/outputs/apk/noAnalytics/debug/`.

## GitHub Pages

The website files are ready in `github-page/docs/`, but GitHub Pages is not enabled yet, so the public website is not live. To publish it, open **Settings → Pages**, choose **GitHub Actions** as the deployment source, then run **Actions → Deploy GitHub Pages → Run workflow**. GitHub will publish the site, including the showcase, screenshots, and setup guide.

## Contact and support

Maintained by Frog Intel. Contact: [t.me/frogintel](https://t.me/frogintel). For bugs, include reproduction steps, the app version, and your Android device/OS.

## License

The app is distributed under the **GNU General Public License v3.0 (GPLv3)**. See `LICENSE` and source notices in the repository.
