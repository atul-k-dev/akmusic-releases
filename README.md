# AKMUSIC for Android

**[Download AKMUSIC 1.21.2](https://github.com/atul-k-dev/akmusic-releases/releases/download/v1.21.2/AKMUSIC-1.21.2-universal.apk)** · [All releases](https://github.com/atul-k-dev/akmusic-releases/releases) · [Website](https://music.akworld.site/)

AKMUSIC brings music discovery, personal queues, ambient mixes and shared listening to Android. Version 1.21.2 is build 50 and requires Android 8.0 or newer.

When you sign in, **Top Picks for You** starts with six animated cards in Radio order. My Supermix, Discover Mix, New Release Mix, Replay Mix, Archive Mix and Liked Music appear before artist and mood recommendations. If a mix is unavailable, your current queue keeps playing.

| Download | Choose this if |
| --- | --- |
| [Universal APK](https://github.com/atul-k-dev/akmusic-releases/releases/download/v1.21.2/AKMUSIC-1.21.2-universal.apk) | You are unsure which processor your phone uses. |
| [ARM64 APK](https://github.com/atul-k-dev/akmusic-releases/releases/download/v1.21.2/AKMUSIC-1.21.2-arm64-v8a.apk) | Your phone supports arm64-v8a and you want the smaller download. |
| [SHA-256 checksums](https://github.com/atul-k-dev/akmusic-releases/releases/download/v1.21.2/SHA256SUMS.txt) | You want to verify a download. |

Install one APK. Both use the same package, `com.music.aksong`, and signing certificate. Android can update an earlier installation in place when the signatures match. The 1.21.2 production builds use the existing Android Debug certificate for compatibility with earlier local installs. Debugging is disabled in these builds.

## Updates

From 1.12.1, open **Settings → AKMUSIC Updates → Check for updates**. Select **View update** on the 1.21.2 card, then **Download Now**. On unmetered Wi-Fi the download may already have started. Choose **Install Now** when verification finishes and confirm the update in Android. The separate **Download APK** button opens the download in your browser.

If you are using 1.12, install the latest APK manually once to enable the updater. From 1.12.1 onward, updates are checked on launch and periodically while the app is open. Select **Mark as read** to dismiss a content update or an installed version’s notes. You can still find them in the timeline.

## Listen Together

Sign in and open **Settings → Listen Together → Create a party**. Send the link or six-character code to friends. They can open the link or choose **Join existing**. Leave the custom server field blank to use AKMUSIC's built-in server. Each participant needs access to the track on their device.

## Build from source

The [v1.21.2 source archive](https://github.com/atul-k-dev/akmusic-releases/archive/refs/tags/v1.21.2.zip) contains the Android client and build scripts. Use JDK 17 and Android SDK platform 37. Set the SDK location in `local.properties` or `ANDROID_HOME`.

```sh
./gradlew :app:assembleDevDebug
./gradlew :app:assembleProdRelease
```

On Windows, use `gradlew.bat`. The production APKs appear in `app/build/outputs/apk/prod/release/`. Supply your own signing configuration using `keystore.properties.example` for signed builds. The published signing key stays private.

## Credits and license

AKMUSIC is an independent Android project by [Atul Kumar](https://akworld.site/), based on [BitChord v1.12](https://github.com/TeamBitChord/BitChord/tree/v1.12) by TeamBitChord and its contributors. The AKMUSIC changes in this release include the app identity, navigation, Ambient, recommendations, and Listen Together integration. This modified version was released on December 29, 2026.

The application source is distributed under the [GNU General Public License v3](LICENSE). See [third-party notices](licenses/) for included components.
