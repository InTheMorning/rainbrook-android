# Task live-002: The Segments Of The Live Tab

Date: 2026-12-11. Source: the orchestrator session, parity step 4, work items 1, 2 and the stream part of item 5.
Do this task after [live-001](live-task-001.md). It uses `StationsModel` of that task.

Owners: [ADR 0008](../adr/0008-the-live-tab-has-three-segments-and-stations-from-a-feed.md) R-LIVE-1, R-LIVE-2,
R-LIVE-3 item 1 and R-LIVE-4 item 3. musicindex ADR 0140 R-LIVETAB-1 to R-LIVETAB-3. musicindex ADR 0117 R-CORE-1:
write no Kotlin rule that the crate owns. The live value of a row is not in this task. Do not write a Kotlin copy of
`LiveItemEvent` or `LiveSourceSelection` of the iPhone app.

The example is the iPhone app at `~/build/xcode/rainbrook`. Read these files first: `Rainbrook/LiveView.swift`,
`Rainbrook/FollowsModel.swift`, `Rainbrook/SegmentedControl.swift`, `Rainbrook/Core/ListPreferences.swift` (the
live segment) and `Rainbrook/Core/SearchListRunner.swift` (the `LiveTabList` part). The binding is in
`vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt`: `LiveTabList`, `LiveTabEvent`, `LiveTabView`,
`LiveSegment`, `LiveSegmentView`, `LiveTabRow` and `LiveTabSection`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Effect runner | extend | app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt | Add a `ListBinding` for `LiveTabList`, as `RecentFeedsBinding` does. |
| Small settings store | reuse | app/src/main/java/org/rainbrook/rainbrook/player/QueueSettingsStore.kt | Use its SharedPreferences file `rainbrook` for the segment key. |
| Segmented control | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/LibraryRoot.kt | Use `SingleChoiceSegmentedButtonRow` as the Library root does. |
| List rows | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt | Use `EntityRow` and `EntityRowContent` for a live row. |
| Feed rows | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/RecentFeedItems.kt | Use it for **Recently live** and **New from your artists**. |
| Live dot | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/LiveRoot.kt | Use the live dot of the station rows of task live-001. |
| Live root | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LiveRoot.kt | Add the segments around the station list of task live-001. |
| Library follows | reuse | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | `LibraryView.followedFeeds` and `follows` give the followed feeds and artist keys. |
| Station media item | extend | app/src/main/java/org/rainbrook/rainbrook/player/MediaItems.kt | Add a live row item with no relay event. |
| Live tab model | new | app/src/main/java/org/rainbrook/rainbrook/live/ | Searched app/src/main and the binding on 2026-12-11. The app has no `LiveTabList` user. |

## Goal

1. The Live root has the segments **My Stations**, **Music** and **Podcasts** of the crate. The app stores the last
   segment.
2. **Music** and **Podcasts** show their rows with **Play**, **Add** and **Added**.
3. **My Stations** shows the station list of task live-001, then the followed sections.
4. **Play** of a live row plays its stream with no relay event.

## Design

### The model: `live/LiveModel.kt`

- One model for the app process, as `StationsModel`. It keeps one `LiveTabList(baseUrl)` with the base URL that
  `StationsModel` uses, and runs its effects through `ListRunner` with a new `LiveTabBinding`. The binding gives the
  time in each event that has a time.
- It publishes `StateFlow<LiveTabView>`.
- `LiveSegmentStore` keeps the key `rainbrook.live.segment` with the values `myStations`, `music` and `podcasts`, as
  `ListPreferences.swift` does. Give it a small interface for the tests.
- When the Live root shows the first time, the model sends `Segment` with the stored segment, if one is stored, then
  `Open` with the followed feeds and artist keys of `LibraryView`. It sends no `Segment` when no segment is stored.
- A change of the segment by the person sends `Segment` and stores the segment.
- Each change of `LibraryView.followedFeeds` or `LibraryView.follows` sends `Follows`.
- Each change of `StationListView.feedGuids` sends `Stations`.
- It sends `AppPaused` and `AppResumed` from `ProcessLifecycleOwner`, as `SearchModel` does. It sends `Closed` when
  the app process stops the model, if a place for that exists. If none exists, report it.
- A timer sends `Clock` at the time that the crate effects ask for. Use the timer effect of `ListRunner`. Do not add a
  timer of your own.

### The screen

- `LiveRoot` shows a segmented control with `LiveTabView.segments`, in their sequence, with the selected
  `LiveTabView.segment`. The labels are **My Stations**, **Music** and **Podcasts**.
- **Music** shows `LiveTabView.music`, and **Podcasts** shows `LiveTabView.podcasts`. Each shows **Live now** with
  `liveNow`, then **Starting soon** with `startingSoon`. A section with no row does not show. With no row in the two
  sections, the segment shows "Nothing is live or starting soon.". It shows the filter note of the segment `filter`
  and the failure text of the segment `state`, as Search does. Use the same texts and functions as Search.
- A live row shows the image, the title, the feed title and, for **Starting soon**, the start time of
  `scheduledStart`, as `LiveView.swift` does. It shows the live dot only when `showsLiveDot` is true.
- A live row has **Play** when `canPlay` is true. **Play** plays the row (§Playback).
- A live row has **Add** when `added` is false. **Add** sends `StationEvent.AddFeed` to `StationsModel` with a new id
  (`UUID.randomUUID().toString()`), `feedGuid`, `group`, the `id` of the row as the live item GUID, `title` and
  `imageUrl`. Read the field names of `AddFeed` in the binding, and report a difference. A row with `added` true shows
  **Added**, and the button is not active. The crate sets `added` after the `Stations` event. The app does not set it.
- **My Stations** shows the station list of task live-001 first. Under it, it shows **Live now** and **Starting soon**
  of the top level of `LiveTabView`, then **Recently live** with `recentlyLive`, and **New from your artists** with
  `newReleases`. A section with no row does not show. A tap on a feed row opens the feed page, as the Search rows do.
- Each new shown word needs a glossary row in `~/build/musicindex/docs/glossary.md`. "My Stations", "Music",
  "Podcasts", "Add", "Added", "Live now", "Starting soon", "Recently live" and "New from your artists" have rows. Do
  not change the glossary.

### Playback

- `liveRowMediaItem(row: LiveTabRow)` makes a media item with the media ID `live:` and the row `id`, the URI of
  `streamUrl`, the title and the image of the row. It has no `trackInfo`, so the relay function of task live-001
  gives no relay event, and the lines come from the ICY text.
- **Play** of a live row does not change the selected station.

## Files

- New: `live/LiveModel.kt`, `live/LiveSegmentStore.kt`, and the tests below.
- Change: `ListRunner.kt`, `LiveRoot.kt`, `AppFrame.kt`, `MainActivity.kt`, `player/MediaItems.kt` and
  `res/values/strings.xml`. Change other files only for the wiring, and report each one.
- Do not change `AGENTS.md`, the ADRs or the scripts. Write only `## Result` in this file.

## Acceptance Criteria

### Mechanical

1. A unit test of the model with a fake segment store: a stored segment gives `Segment` before `Open`. No stored
   segment gives no `Segment` (ADR 0008 mechanical criterion 2).
2. A unit test on the crate `LiveTabList`: `Segment` with `MY_STATIONS` before `Open` with followed feeds gives
   `LiveTabView.segment` equal to `MY_STATIONS`. With a 2xx answer of the effects, the followed sections have rows
   (ADR 0008 mechanical criterion 3). Use a fixed answer body in the test resources.
3. A unit test: **Add** on a row sends `AddFeed` to the station list. After `Stations` with the new feed GUIDs, the
   same row has `added` true (ADR 0008 mechanical criterion 4).
4. A unit test: the media item of a live row has no `trackInfo`, and the relay function gives no relay event.
5. `scripts/check.sh` exits 0.

### Visual

The main session checks these in the emulator:

1. The segmented control with the three segments.
2. A row with **Add**, and the same row with **Added** after the tap.
3. A typed station and a station from a feed in **My Stations**, and the followed sections under them.
4. The last segment shows again after a restart of the app.

## Checks

```bash
env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' scripts/check.sh
```

Write prose and comments in ASD-STE100 (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`). A delegate does not
commit. Leave the change in the working tree and report it. If a step needs a design choice that this file and the
iPhone app do not give, stop and report it.

## Result

Implemented the Live segments with `LiveTabList`. The model stores the segment and observes the Library follows and station feed GUIDs.
The screen uses the crate sequence, sections, filter notes and row states. A live row plays with no relay event.
The `AddFeed` fields match this task. **Added** comes from the crate after `Stations`.

Extended components: `ListRunner` with `LiveTabBinding`, the Live root, the station live dot, feed rows and media items.
New components: `LiveModel` and `LiveSegmentStore` in `live/`.
The search found no existing Live model in `app/src/main` or user of `LiveTabList` in the app.

More wiring files:

- `library/LibraryContent.kt` sends `ReadFollowedFeeds` through its existing runner.
- `ui/RecentFeedItems.kt` shares feed rows with **Recently live** and **New from your artists**.
- `player/StationMediaItemTest.kt` checks the live media item and no relay event.

Tests cover stored segment sequence, the default segment, followed sections, follows changes, Add, Added, lifecycle events and crate timer effects.
The store test checks all three stored values and a new store instance. The media item test checks the stream and artwork.
The fixed answer bodies are in `app/src/test/resources/live/`.

The gate passed: 212 tests, no failures, and no Android lint errors.
The required command exited 0 after the last code change.
The four emulator checks remain open for the operator.
Android has no reliable process stop callback here. `LiveModel.close()` sends `Closed` through the binding before release.
No app callback calls it when Android stops the process.

No commit was made. The `.git` folder, ADRs, scripts, `AGENTS.md` and glossary were not changed.
Only this task file has documentation changes. No documentation file was moved, and no documentation folder was created.

### Main Session Review

- The main session read the diff and ran the gate: exit 0, 212 tests.
- musicindex `010b7cb` has no Rainbrook for Android row for "Starting soon", "Recently live" and "New from your
  artists", and no row for "Nothing is live or starting soon.". The main session asked the orchestrator for the rows on
  2026-12-11.

