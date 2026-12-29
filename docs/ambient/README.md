# Ambient on Android

Ambient streams over the internet. Open **Ambient** to play a soundscape, tap its expand button to enter full screen, or tap individual sounds to build a mix. In the mixer, tap a thumbnail to mute its layer without losing its volume. Use **Save** for a named mix. The menu beside a saved mix offers **Edit mix**, **Rename**, **Duplicate** and **Delete**. Edits affect the live mix. **Update** writes them to the saved entry.

**Explore All Sounds** supports text search, category and favorite filters, and tempo filters for beats with known BPM. Turning off **Remember recent mixes** clears the recent list and stops persisting the last session. Named mixes and explicit favorites remain. A restored session starts paused. Sleep timers use elapsed time and fade over the last ten seconds. Pausing ends the timer.

Tap the radio icon beside Play in the mini-player to open **Sound Mixer** from any tab. When the mix is empty, the drawer opens directly to **Add sounds**. Swipe the mini-player horizontally to change songs. The full player also has Next and Previous controls.

**Song volume** adjusts regular local music independently of **Master volume**, which controls the Ambient layers. Song volume starts at 100% and stays in effect while the mix is selected, including when paused. Clearing the mix or removing its last layer restores full song volume. The setting is temporary and does not change phone volume. The slider is hidden during Cast and active bit-perfect output.

## Streaming collection

The seven collections contain **250 sounds** and about 6 hours 21 minutes of audio before repeats. All 250 recordings, 219 images and three silent films are hosted in AKMusic’s public Supabase Storage bucket. The APK includes titles, mix settings, credits and identifiers. The 15 noise designs are drawn on the device.

| Collection | Sounds | Examples |
|---|---:|---|
| Nature | 60 | Rain on Leaves, Forest Owls, Bamboo Grove, Pebble Beach |
| Lo-Fi Beats | 50 | Studio Apartment, Tokyo Sunset, First Snow |
| Soundtracks | 30 | Quiet Village, Night Driving, Morning Light |
| Instruments | 40 | Soft Piano, Handpan, Sitar, Jazz Guitar |
| Background Sounds | 30 | Train Carriage, Reading Room, Café |
| Sleep and Meditation | 25 | Lullabies, meditation loops, chimes, quiet landscapes |
| Noise | 15 | Filtered noise, fans, cassette hiss and room tone |

Tap a beat or soundtrack to repeat it. Use **Shuffle** to play the selected shelf without repeating a track until the selection has played through. Search and tempo filters narrow the selection when you start shuffle. **Next track** preserves the other layers, channel levels, mute state and timer. Tapping Shuffle again keeps the current track on repeat. A new track selection ends the shuffle order. The queue is temporary.

The 24 presets combine these files. There are ten featured mixes, eight places and six sleep or meditation scenes. The eight mood destinations reuse relevant scenes. Recommendations select a lead scene once per browsing session. The artwork includes 124 new public-domain print and painting covers, 71 original stills, 21 extra portrait crops, three film posters and 15 native designs. The three silent H.264 loops are **By the Fire** (9 s), **Evening Tide** (12 s) and **Black Sand Beach** (9 s). They run at 24 fps. Only the settled leading featured film or the active full-screen film can run. A static poster remains underneath. The film view releases its decoder on disposal, activity pause or battery saver, and observes the app's artwork and animation settings.

## Attribution and release review

See **Ambient → Artwork and Audio Credits**. Preserve the license and source links with any redistributed adaptations, including when reusing images visible in the screenshots.

* [Photographs, illustrations and films](../../app/src/main/assets/ambient/art.json) include the original title, creator, source page, license, attribution, publication and download dates, original dimensions and changes. Sources are [Wikimedia Commons](https://commons.wikimedia.org/wiki/Commons:Reusing_content_outside_Wikimedia), including older Unsplash photographs, museum material and traditional art. A file's individual license governs its use. CC BY and CC BY-SA files retain their source licenses. The film creators are BrillLyle, Joe Mabel and Alexander Grebenkov.
* [Native graphics](../../app/src/main/assets/ambient/graphics.json) are drawn at view size in `SoundArt`. There are no downloaded images in the noise collection.
* [Audio credits and technical metadata](../../app/src/main/assets/ambient/audio.json) identify the source, creator, license, edits and checksum of each bundled recording. The 204 version 2 entries comprise 88 CC0 selections from Free Music Archive by [HoliznaCC0](https://freemusicarchive.org/music/holiznacc0/) and [TRG Banks](https://freemusicarchive.org/music/TRG_Banks/) and 116 CC0 [Freesound](https://freesound.org/people/Anya_Media/sounds/523391/) recordings. The app uses mastered copies of the music files and Freesound high-quality MP3 previews. The seven longer meditation pieces are presented as looped excerpts. See each source page for the original work.
* These 204 files replace all 15 previously identified AI-generated loops and add 189 sounds. Replacements keep the old saved-mix identifiers and default levels. The music selections had the Free Music Archive AI flag set to false. Freesound selections were screened using the descriptions and recording credits. Uploader statements are the basis for provenance.
* The remaining 46 recordings are unchanged. They include 20 field recordings from Freesound, Commons and [Blanket](https://github.com/rafaelmardojai/blanket/blob/master/SOUNDS_LICENSING.md) under public domain, CC0, CC BY or CC BY-SA terms. Preserve attribution and applicable share-alike licenses.
* The other 26 are the project's original six beats, twelve instrumental phrases and eight noise textures. See [score.py](../../tools/ambient/score.py) and [samples.json](../../tools/ambient/samples.json) for these programmatic arrangements and their CC0 samples from [VCSL](https://github.com/sgossner/VCSL/blob/master/LICENSE) and [VSCO 2 Community Edition](https://github.com/sgossner/VSCO-2-CE/blob/master/LICENSE).

## Playback and maintenance

Ambient runs a separate foreground service. Beats, soundtracks and the twelve music items in Sleep and Meditation share one Ambient lead channel. Songs from the regular queue can play alongside that lead and the other layers. Start either player first and pause or resume each independently. The regular music service manages audio focus while both are playing. Calls and headphone disconnection still interrupt playback.

Each active layer streams through Media3 ExoPlayer and OkHttp. The audio and silent film players share an on-demand cache with a 24 MiB eviction limit. Replays can reuse cached bytes. Coil handles artwork in the app’s existing image cache. Playback of uncached media needs an internet connection. Mixes accept up to eight simultaneous layers. Switching lead tracks can briefly use another decoder for the fade. Layers keep independent clocks. The ≈ symbol marks tempo estimates for imported beats. The six original beats use the tempo and key from the score.

[master.py](../../tools/ambient/master.py) trims, levels and encodes local source files. The new stereo Opus recordings use 48 kHz with variable bitrate and nominal targets of 96 kbps for tracks and 80 kbps for layers. The script measures decoded loudness, peak and duration. Crossfaded loops record their source offset and overlap in the audio manifest. The library ranges from −32.98 to −21.97 LUFS with a maximum measured sample peak of −3.63 dBFS. A shared gain ramp accounts for the number and levels of unmuted layers. These measurements do not establish device-specific true peak or listening quality.

### Publishing media

[AmbientCatalog.kt](../../app/src/main/java/com/music/bitchord/ambient/AmbientCatalog.kt) preserves the enum names used by saved mixes. [AmbientStreams.kt](../../app/src/main/java/com/music/bitchord/ambient/AmbientStreams.kt) builds public object URLs from those IDs. The two media manifests store the same URLs under `downloadUrl`. Each original source link is kept separately for attribution. [Published credits](https://zxnemprmiumfahvuzyux.supabase.co/storage/v1/object/public/akmusic-ambient/v1/credits.json) cover the audio, images and films.

The local originals for this release are under `ambient-library/v1/{audio,art,motion}` in the native project. That directory is ignored by Git and excluded from Android builds. Preserve this backup. Any new release should have a new version prefix in the URLs, the publishing script configuration and the checks. Leave published paths in place for installed app versions.

From the native project, `node tools/ambient/publish.mjs` validates the local copy without writing to the host. The upload command is `node --env-file=../server/.env tools/ambient/publish.mjs --publish`. It uses only server-side credentials, checks the project and local hashes, and refuses to overwrite an existing object. Anonymous users can read published objects by URL. Monitor storage and transfer usage in the Supabase dashboard.

## Verification

Run these from the native project root.

```powershell
node tools/ambient/verify.mjs
node tools/ambient/verify.mjs --online
.\gradlew.bat :app:assembleDevDebug :app:assembleDevDebugAndroidTest
python tools/ambient/verify_apk.py app/build/outputs/apk/dev/debug/app-dev-arm64-v8a-debug.apk
.\gradlew.bat :app:testDevDebugUnitTest --tests 'com.music.bitchord.ambient.*'
.\gradlew.bat :sharedUi:jvmTest --tests 'com.music.bitchord.ui.player.DockMotionTest'
.\gradlew.bat :app:testDevDebugUnitTest :sharedUi:jvmTest --continue
.\gradlew.bat :app:connectedDevDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.music.bitchord.ambient.AmbientAssetsTest
.\gradlew.bat :app:connectedDevDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.music.bitchord.ambient.AmbientCoPlaybackTest
```

### Verified streaming build

The ARM64 development APK is 105,853,819 bytes, down from 382,078,741 bytes with all media bundled. Its SHA-256 is `86c1afd0afa9f73866afeab0dc9f9c5edea105cb77ae8d8c2172f6f3a587253b`. The three compressed manifests occupy 76,851 bytes. No Ambient audio, video or covers were packaged.

All 16 Ambient JVM tests passed. The app and Android test APKs compiled. The online verifier confirmed anonymous access, matching content lengths and ETags, expected MIME types and byte-range support for all 472 media objects. Public range requests for a recording, image and clip returned HTTP 206.

### Infinix X6816C streaming test, Android 11

The in-place update of AKSong Dev matched the ARM64 APK checksum above. The Ambient preferences checksum was unchanged immediately after installation. The initial streaming build passed both catalog tests. They checked all 250 entries and confirmed advancing playheads for Rain, Paper Planes and Studio Apartment with muted output.

The mixer shortcut build passed the 16 Ambient unit tests and nine dock gesture tests. The simultaneous playback instrumentation test ran with an isolated song player and test preferences. It verified three active Android audio players for a song, soundtrack and rain. Pausing the song left two players running. Resuming the song restored three, pausing the mix left one, and resuming the mix restored three. The live app also played a regular song alongside a soundtrack and two nature sounds. The same regular song player stayed active when the Ambient lead changed.

The first launcher wait reached Android’s 10-second timeout. The app subsequently displayed Home and opened Ambient. The restored mix started three audio players. Adding Rain brought the total to four. Lo-fi shuffle and skip replaced the lead player while the same three accompanying players continued. The one-minute timer released all four players and the foreground service. A soundtrack then played alongside three layers. Covers loaded and the Evening Tide film changed between captures. These checks covered playback state and visual output. Speaker quality and playback of every individual track were outside the device test.

## Historical tests and screenshots for the 61-sound library

The following results predate the 250-sound expansion. The device playback results and package sizes apply to that earlier build.

### Development build checked on 28 December 2026

| Artifact | Bytes |
|---|---:|
| [ARM64 development APK](../../app/build/outputs/apk/dev/debug/app-dev-arm64-v8a-debug.apk) | 128,547,890 |
| [Universal development APK](../../app/build/outputs/apk/dev/debug/app-dev-universal-debug.apk) | 168,812,486 |
| [x86-64 emulator APK](../../app/build/outputs/apk/dev/debug/app-dev-x86_64-debug.apk) | 131,012,390 |

The ARM64 package is 122.59 MiB. It grew 15.58 MiB from the pre-existing 112,214,307-byte development APK in this working tree. This is an observed build difference. The entire bundled Ambient media and metadata set accounts for 17.95 MiB of the current archive. The ARM64 SHA-256 is `945865c43895ba1593eb57e574e74aaf2a00f74bb1a23290596cb36ab5a0bef3`.

* All 11 Ambient unit tests passed. The full app run had 1,848 passes, one skip and 19 failures. All failures were in `LocaleStringsTest`. Their messages matched the pre-existing report for the 19 locale files missing 53 keys. All 154 shared UI tests passed. New Ambient resources have English text and are ready for translation.
* Three Android instrumentation tests passed on the API 34 x86-64 emulator with Wi-Fi and mobile data disabled. The tests checked resource and credit mappings, decoded posters, verified silent AVC streams, and started all 61 loops individually with muted output. Each playhead advanced. The local verifier checked checksums and metadata. FFprobe confirmed the movie frame rates, durations and stream types.
* Manual emulator checks across the development builds covered the tab, collections, search, favorites, an edited and duplicated mix, rename and deletion, save and restore, mute, volume, beat swaps, timer, background playback and cleanup. A one-minute timer stopped the foreground service. Clearing a live mix left no active Ambient players. A simulated incoming cellular call paused the mix.
* A regular local test file paused at 12.662 s when Golden Hour started. A background media play command resumed the same item at that position. The same three environmental player IDs remained active, with stream, birds and wind levels unchanged. The file called Orbit in the mini-player screenshots is a copy of an original procedural texture used as the ordinary queue item.
* The three motion scenes were opened on the emulator. Switching off Android animations, entering battery saver and backgrounding the app each released the film decoder while audio continued. The player screens, mini-player, floating navigation, lyrics and queue UI were left unchanged. No pixel comparison across all player designs was performed.
* The emulator ran headless without speaker output. Check audible loop seams, distortion, Bluetooth and wired unplug behavior, OEM power management, TalkBack, RTL and sustained performance on physical hardware before release. The subsequent device checks are described below.

### Infinix X6816C follow-up

The updated ARM64 dev build was installed in place over wireless ADB on an Android 11 phone at 720 × 1640, 320 dpi and 0.85 font scale. The installed APK checksum matched the local build. The temporary instrumentation package was removed after testing.

- The revised cards share the New page artwork surface. The mixer shortcut shares the Home and New tab action surface. It keeps the Tune symbol to open the mixer directly. The sheet uses pill-shaped action buttons, 16 dp layer bars and 24 dp song and master bars. Each slider retains a 48 dp touch target.
- The song volume build passed 250 focused JVM tests covering Ambient, loudness and audio processing. Tests measured the gain with normalization off, on both crossfade decks and through a smooth mute and recovery. The phone capture `.debug/ambient-phone/volume-mix-test.png` shows Song volume at 21% above Master volume at 99% with the regular audio track and two Ambient layers playing. Physical speaker output was not measured.
- On the physical phone, switching between Last Train and Golden Hour kept the same three active environmental players and levels. Black Sand Beach rendered changing video frames. Clearing the mix released playback. The final update restored the existing four layers. The new sheet, mute toggle, master slider and sound picker were checked on screen.
- All 11 Ambient unit tests and three phone instrumentation tests passed. The first device run failed the startup assertion on Rain in less than the configured timeout. The revised test waits for both playback state and two increasing playhead readings. All 61 files passed it. The earlier full regression results above predate the visual changes.
- Android's final app-wide debug rendering sample reported 124 janky frames out of 2,259 (5.49%) and 18 ms at the 95th percentile. This includes other screens and is not a dedicated Ambient benchmark. Monitoring audio player state does not verify audible quality.
- Physical phone screenshots are kept locally under `.debug/ambient-phone/` to avoid publishing the phone's personal queue. A gray rectangle in the latest captures masks another app's floating window.

### Android screenshots

These Android 14 emulator captures predate the card outline, header and mixer revisions. The [artwork manifest](../../app/src/main/assets/ambient/art.json) lists the artists, sources, modifications and license links for all works shown. The still from Black Sand Beach is by Alexander Grebenkov, Evening Tide by Joe Mabel, and By the Fire by BrillLyle. The poster and clip edits retain the credited licenses.

- [Home](screenshots/home.png)
- [Saved mix](screenshots/saved.png)
- [Nature and beats](screenshots/sounds.png)
- [Moods and instruments](screenshots/moments.png)
- [Places and backgrounds](screenshots/places.png)
- [Sleep and noise](screenshots/sleep.png)
- [Four-layer mixer](screenshots/mixer.png)
- [Search and filters](screenshots/library.png)
- [Attribution](screenshots/credits.png)
- [Forest Morning](screenshots/immersive.png)
- [Black Sand Beach](screenshots/beach.png)
- [Evening Tide](screenshots/tide.png)
- [Battery saver poster](screenshots/poster.png)
- [By the Fire](screenshots/fire.png)
- [320 dp and 140% text](screenshots/large-type.png)
- [Short landscape](screenshots/landscape.png)
- [Tablet](screenshots/tablet.png)
