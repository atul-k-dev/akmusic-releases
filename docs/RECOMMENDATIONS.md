# Android song recommendations

YouTube Music supplies Home shelves and radio candidates. The native app scores the available songs locally. It does not upload a new recommendation event stream. Existing YouTube history and account rating behavior continues to apply.

## What changes for a listener

- **Picked for you** appears when Home has at least 16 distinct eligible list tracks and a song like or artist signal is available. The app redistributes up to 12 of these tracks and keeps the remaining tracks under their original headings. Recents retains its original order.
- **Don’t recommend this song** works without signing in. The same menu offers **Allow this song again**. Open the song from search to undo a hide after the menu closes. This preference is independent of a YouTube dislike. Both must be cleared for the song to qualify.
- Signed-in **Top Picks for You** starts with My Supermix, Discover Mix, New Release Mix, Replay Mix, Archive Mix and Liked Music. Artist, mood and release recommendations follow. Radio and Home use the same playlist identities. The app retries missing IDs on tap and preserves current playback if the account has no matching mix.
- Signed-out Personal and Discovery stations choose up to three eligible seeds from recent history and local favourites. Discovery can return a short list if filtering removes most of the mix. When nothing qualifies the player keeps the current queue.
- Radio and autoplay rank new candidates before applying existing recording and artist limits. A quick forward skip can change the next automatic suggestion. Active crossfades, shuffle, repeat, drag, queue undo and shared parties guard against unsafe live edits. A manual queue entry, an album sequence or the currently playing song never moves as a result of this live update.

## Scoring and storage

The account and channel identify a local profile. Guest use has its own profile. Existing device-wide Replay statistics are kept separate. Each profile stores up to 1,500 recent playback and playlist signals in private app preferences. Ranking ignores events older than 90 days. Older events are pruned on the next append. Hides and confirmed dislikes persist separately until undone.

The timeline measures audible elapsed time. A pause stops the timer, and a seek does not add time. A forward change after at least one second and before ten seconds, with less than 30% played, counts as a skip. Unknown duration uses elapsed time. Failures and profile changes discard the interval. A play counts more at 60% and 90% completion. Search selections receive a bonus and passive listening has reduced weight. A later positive listen clears a recent skip penalty.

The ranker uses provider position as a relevance signal. Track, artist, available genre tags, similar listening hours and the last eight events within 45 minutes adjust the ordering. The last seven days carry extra weight. Artist spacing and exploration use the available pool. An exclusion uses the source video ID, so a separate upload may need its own exclusion.

## Verification

Run the focused tests from the native project directory.

```powershell
.\gradlew.bat :shared:jvmTest --tests "*RecommendationProfileTest" --tests "*TopPicksTest" :app:testDevDebugUnitTest --tests "*RecommendationPlaybackTest" --tests "*QueueBuilderTest" --tests "*QueueCoordinatorTest" --tests "*AutoplayFallbackTest" --tests "*PartyAutoplayTest" --tests "*HomeVideoFilterTest"
```

For a device check, open a track menu by long press and by overflow in both themes with dynamic blur enabled and disabled. Inspect the artwork preview and action panel over a text-heavy shelf. Toggle the local recommendation control twice and verify the track returns. Repeat after restarting and switching profiles. Check the audio/video switch against the output control with both dark and bright artwork.

For playback, queue two tracks by hand, then skip an automatic suggestion early. Verify manual order, uninterrupted playback and the next suggestions. Repeat with an album, a shared queue and a failed stream.

A ranking test does not measure listener satisfaction. For a future comparison, separate Home and autoplay starts, compare deliberate skips before ten seconds, 60% completions and saves per start, and check artist variety and empty stations. Keep failures and interrupted plays separate from deliberate skips.
