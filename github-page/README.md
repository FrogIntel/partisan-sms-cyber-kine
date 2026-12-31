![P-SMS Cyber-Zine Pop Edition by Frog Intel](assets/banner.png)

# P-SMS Cyber-Zine Pop

**Private texts. Loud design.** The Frog Intel-maintained Cyber-Zine edition of an Android SMS app with encrypted messaging.

Version 4.1.0_CyberKine · build 4115 (revision 4)

## Interactive showcase

[Open the interactive P-SMS showcase](https://psms400.155172662727.workers.dev/).

[![Latest release](https://img.shields.io/github/v/release/FrogIntel/partisan-sms-cyber-kine?include_prereleases=true&label=release)](https://github.com/FrogIntel/partisan-sms-cyber-kine/releases)
[![Total downloads](https://img.shields.io/github/downloads/FrogIntel/partisan-sms-cyber-kine/total?label=downloads)](https://github.com/FrogIntel/partisan-sms-cyber-kine/releases)

## Screenshots

Existing showcase screenshots from an earlier build, using invented demo data.

<table>
  <tr>
    <td align="center"><img src="assets/existing-01.webp" width="220" alt="Demo chat (earlier build)"><br><b>Demo chat (earlier build)</b></td>
    <td align="center"><img src="assets/existing-02.webp" width="220" alt="About (earlier build)"><br><b>About (earlier build)</b></td>
    <td align="center"><img src="assets/existing-03.webp" width="220" alt="About (earlier build)"><br><b>About (earlier build)</b></td>
    <td align="center"><img src="assets/existing-04.webp" width="220" alt="Launcher (earlier build)"><br><b>Launcher (earlier build)</b></td>
  </tr>
</table>

## Features

- **Encrypted SMS:** End-to-end encrypted messaging from Partisan SMS, with key exchange by QR code.
- **9 theme packs:** Dark and light Cyber-Zine packs with cut-paper labels, bold type and hard shadows.
- **Demo Mode privacy:** Show invented chats in the app and its widget without revealing real conversations.
- **Clipboard timer:** Clear copied text after 1, 4 or 10 minutes, or turn the timer off. Copied keys are marked sensitive.
- **Custom portraits:** Tap a profile icon to choose from 27 Cyber-Zine portraits, or reset to the automatic icon.
- **Home-screen widget:** Open chats and start new messages from the home screen, in colours that match your theme.
- **Filters and scheduling:** Filter conversations, schedule messages, manage blocked senders and control per-chat notifications.
- **Your data stays yours:** Keep logs in the app's private folder, with Android cloud backup of app data turned off.

## Install

1. Download the [ARM release APK](https://github.com/FrogIntel/partisan-sms-cyber-kine/releases/download/v4.1.0_CyberKine-4115-r4/partisan-sms-cyberzine-arm-release.apk). It supports arm64-v8a and armeabi-v7a phones running Android 5.0 or later.
2. Open the APK on your phone and allow your browser or file manager to install apps if Android asks.
3. Install it over an earlier Cyber-Zine build signed with the same certificate, then open P-SMS and make it your default SMS app.

## Build from source

Unzip `partisan-sms-cyberzine-source.zip`, then run:


```sh
# Requires JDK 11, Android SDK platform 29 and build tools
cd partisan-sms-cyberzine
echo "sdk.dir=$ANDROID_HOME" > local.properties

./gradlew :presentation:assembleNoAnalyticsDebug
./gradlew :presentation:assembleNoAnalyticsRelease

# Run unit tests
./gradlew :domain:testDebugUnitTest :data:testNoAnalyticsDebugUnitTest :presentation:testNoAnalyticsDebugUnitTest
```

APKs are written to `presentation/build/outputs/apk/noAnalytics/`. The release APK must be signed before it can be installed.

## Publish this page with GitHub Pages

The site files are in `github-page/docs/`. In the repository, open **Settings → Pages**, choose **GitHub Actions** as the build and deployment source, then push to `main` or run the **Deploy GitHub Pages** workflow manually. The site will be published at `https://frogintel.github.io/partisan-sms-cyber-kine/`.

## Maintainer and contact

Maintained by Frog Intel: [t.me/frogintel](https://t.me/frogintel).

## License

GNU General Public License v3.0 (GPL-3.0). See [the license text](https://www.gnu.org/licenses/gpl-3.0.html).
