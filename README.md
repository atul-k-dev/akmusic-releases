# AKMUSIC for Android

**[Download AKMUSIC 1.12.1](https://github.com/atul-k-dev/akmusic-releases/releases/download/v1.12.1/AKMUSIC-1.12.1-universal.apk)** · [All releases](https://github.com/atul-k-dev/akmusic-releases/releases) · [Website](https://music.akworld.site/)

AKMUSIC brings music discovery, personal queues, ambient mixes and shared listening to Android. Version 1.12.1 is build 49 and requires Android 8.0 or newer.

| Download | Choose this if |
| --- | --- |
| [Universal APK](https://github.com/atul-k-dev/akmusic-releases/releases/download/v1.12.1/AKMUSIC-1.12.1-universal.apk) | You are unsure which processor your phone uses. |
| [ARM64 APK](https://github.com/atul-k-dev/akmusic-releases/releases/download/v1.12.1/AKMUSIC-1.12.1-arm64-v8a.apk) | Your phone supports arm64-v8a and you want the smaller download. |
| [SHA-256 checksums](https://github.com/atul-k-dev/akmusic-releases/releases/download/v1.12.1/SHA256SUMS.txt) | You want to verify a download. |

Install one APK. Both use the same package, `com.music.aksong`, and signing certificate. Android can update an earlier installation in place when the signatures match. The 1.12.1 production builds use the existing Android Debug certificate for compatibility with earlier local installs. Debugging is disabled in these builds.

## Updates

Open **Settings → AKMUSIC Updates** for dated release notes, APK downloads and a manual check. When a new version is available, tap the update icon at the right of the Home header. Downloads start automatically on unmetered Wi-Fi unless you disable that option. Android asks before installing the verified APK.

If you are using 1.12, install 1.12.1 manually once to enable the updater. From 1.12.1 onward, updates are checked on launch and periodically while the app is open. Select **Mark as read** to dismiss a content update or an installed version’s notes. You can still find them in the timeline.

## Listen Together

Sign in and open **Settings → Listen Together → Create a party**. Send the link or six-character code to friends. They can open the link or choose **Join existing**. Leave the custom server field blank to use AKMUSIC's built-in server. Each participant needs access to the track on their device.

## Build from source

The [v1.12.1 source archive](https://github.com/atul-k-dev/akmusic-releases/archive/refs/tags/v1.12.1.zip) contains the Android client and build scripts. Use JDK 17 and Android SDK platform 37. Set the SDK location in `local.properties` or `ANDROID_HOME`.

```sh
./gradlew :app:assembleDevDebug
./gradlew :app:assembleProdRelease
```

On Windows, use `gradlew.bat`. The production APKs appear in `app/build/outputs/apk/prod/release/`. Supply your own signing configuration using `keystore.properties.example` for signed builds. The published signing key stays private.

## Credits and license

AKMUSIC is an independent Android project by [Atul Kumar](https://akworld.site/), based on [BitChord v1.12](https://github.com/TeamBitChord/BitChord/tree/v1.12) by TeamBitChord and its contributors. The AKMUSIC changes in this release include the app identity, navigation, Ambient, recommendations, and Listen Together integration. This modified version was released on December 29, 2026.

The application source is distributed under the [GNU General Public License v3](LICENSE). See [third-party notices](licenses/) for included components.
