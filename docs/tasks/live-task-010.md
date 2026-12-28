# Live Task 010: Corrections After The Review Of The Live Rows

- Status: complete. The visual criterion is open.
- Owner: musicindex ADR 0140 R-STATION-5, R-LIVEROW-1 and R-LIVETAB-5, and musicindex ADR 0172 R-PUSH-11
- Prose rules: `/home/citizen/.agents/skills/asd-ste100/SKILL.md`. Read it first.
- Limits: do not commit. Do not start an emulator. Put no large file in `/tmp`, and delete your temporary files. Do not
  change `docs/`, `AGENTS.md`, `scripts/` or `vendor/`. The main session does that.

## Goal

The review of `201898b^..fe04b44` found faults in the live rows and the bell. This task corrects them.
A musicindex-lib change will correct the tap on an upcoming **Music** row (finding 5), so this task does not.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Candidates of the media item | reuse | app/src/main/java/org/rainbrook/rainbrook/player/SourceOrder.kt | `itemCandidates` and `playableCandidates` give the two lists to compare. |
| Cancel of a station read | reuse | app/src/main/java/org/rainbrook/rainbrook/station/StationsModel.kt | `cancelPlay` ends the wait of a Play. |
| Page read | reuse | app/src/main/java/org/rainbrook/rainbrook/page/FeedPageModel.kt | `retry` reads the page again. |
| Player state | extend | app/src/main/java/org/rainbrook/rainbrook/PlaybackState.kt | It gets the test for sound. |
| Undo pill | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | It gets the end of a bell pill. |

## Rules

1. **The item that plays.** A station from a feed can play live item A when a new read selects item B.
   - `playsLiveItem` gets the candidates of the media item that plays (`itemCandidates`). For a station of the feed, the
     row plays in one of these cases:
     - The candidates agree with `playableCandidates(row.stream.candidates)`, and the list is not empty.
     - `station.liveItemGuid` agrees with the row, and the candidates agree with `playableCandidates(station.candidates)`.
   - `MainActivity` gives the candidates to `AppFrame`. It calculates them only when the `MediaItem` instance changes,
     because `update` runs each second.
   - The rule for a `live:` media item stays.
   - `refreshStationItem` keeps the live values of the item when the station is from a feed and its playable candidates
     do not agree with the item. The name continues to change. A typed station keeps its present behavior.
2. **A later play wins.** `MainActivity` calls `StationsModel.shared.cancelPlay()` before `playLiveRow`, `playQueueItem`
   and each action of `onMainAction` use the player. The call is after the check for a controller, and before a call of
   `StationsModel.shared.play`.
3. **A page that opens from a notification.** When `openLiveShow` goes back to a page that is open, the app reads that
   page again. It does not do this when the page shows a live row with the state `LiveNow`. `PageModels` gets one
   function for this. It does nothing for a page with no model, because a new page reads its feed.
4. **Playing is sound.** `PlaybackState.kt` gets an internal function that is true only when `playbackState` gives
   `Playing` and `playbackSuppressionReason` is `PLAYBACK_SUPPRESSION_REASON_NONE`. `MainActivity` uses it for
   `playbackIsPlaying`. `playbackState` does not change.
5. **The pill of a bell ends with the bell.** `LibraryContent` keeps the feed GUID with the undo of a bell. When the bell
   of that feed changes to off, the pill leaves and the stored choice does not change again. A covered pill of a
   removal comes back. A bell of a different feed changes nothing. This applies to `LiveFeedBell` and to **Remove** in
   `NotificationsScreen`. To end the pill, send `PillEvent.Undo` with the number of the bell, and do not run its
   `putBack`. The binding has no other event for this.
6. **The show name is a link.** `PodcastShowLink` has no `Role.Button`. Its semantics text is an `AnnotatedString` with a
   `LinkAnnotation.Clickable` on the full name, so TalkBack gets a `ClickableSpan`. The link action opens the show. The
   row keeps one focus stop, its tap and its target of 48 dp.
7. **An empty feed title.** A null or blank `feedTitle` of a `LiveTabRow` gives the item title. Write one extension for
   it, and use it in `LivePodcastRow`, `LiveRoot` (two locations) and `LiveModel`.

## Mechanical criteria

1. `FeedLiveRowTest`: a station that plays the candidates of A does not play the row of B, also when the station has the
   GUID of B. It plays the row of A before and after the station changes to B. It plays B when A and B have the same candidates.
2. `StationMediaItemTest`: with changed candidates, a feed station keeps its live values and gets the new name. With the
   same candidates, it gets the new live values. A typed station gets the new values in the two cases.
3. `StationsModelTest`: a late response after `cancelPlay` starts no playback. The test
   `cancelledPlayDoesNotStartAfterItsRead` proves this.
4. A page model test: the new function sends a request for a loaded page with no live row, and sends no request for a
   page with a `LiveNow` row or for a page with no model.
5. `PlaybackStateTest`: a player with a suppression reason is not a player with sound. `onlyPlayingShowsThePlayingStation`
   uses the new function and does not repeat its condition.
6. `LibraryContentTest`: on, then off, removes the pill, does not call `putBack`, and shows a covered removal pill again.
   Off for a different feed keeps the pill.
7. `LivePodcastRowTest`: the show name has no role, and its accessibility node text has one `ClickableSpan` on the full
   name. An empty feed title shows the item title in the link.
8. `LivePodcastRowTest`: with a `LocalPushPermission` provider, a tap on the bell changes the stored choice. The two taps
   in the corners of the bell give the correct state. `PageSelectionUiTest` has an example of a provider.
9. `PageSelectionUiTest.kt`, near line 190: the last part sets `episode = false` and finds one bell before **Select**. No
   bell shows after **Select**.

## Visual criteria

1. TalkBack reads the show name of a **Podcasts** row as a link. This check needs a person.

## Test command

Run only one Gradle build at a time. Use this environment. A different one stops in `compileDebugKotlin`:

```bash
env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew :app:testDebugUnitTest --tests '*FeedLiveRowTest' --tests '*StationMediaItemTest' --tests '*StationsModelTest' --tests '*PlaybackStateTest' --tests '*LibraryContentTest' --tests '*LivePodcastRowTest' --tests '*PageSelectionUiTest' --tests '*LivePushUiTest' --tests '*page*'
```

Do not run `scripts/check.sh`. The main session runs it.
