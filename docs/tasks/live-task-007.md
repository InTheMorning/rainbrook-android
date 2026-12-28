# Live Task 007: The Live Row Of The Feed Page

Owner: musicindex ADR 0140 R-LIVEROW-1 (musicindex commit `d7621ec`). The lib part is in musicindex-lib `f567ba0`,
`docs/tasks/feed-live-row-task-001.md`.

Status: done. Visual criterion 1 is open for a person.

## Goal

The release page and the show page show one live row below the action row and above the description. The row has the
state, the title of the live item and one button that starts or stops the live stream.

## Rules For The Delegate

- Read `/home/citizen/.agents/skills/asd-ste100/SKILL.md` first. Write each comment in Simplified Technical English.
- Do not commit. Do not change `AGENTS.md`, `docs/`, `scripts/` or `vendor/`. The main session changes them.
- `/tmp` uses memory. Put large files in `build/`. Delete your temporary files at the end.
- Change only the lines that the task needs.
- The pin and the vendored binding are already at `f567ba0`. If the build says that a type is missing, stop and report.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Feed page binding | extend | `app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt` | `FeedPageBinding` gives the Unix time to three events. |
| Page header | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/PageHeader.kt` | `PageHeaderContent` has the slot `below` at the correct location. |
| Live now label and minute clock | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/LiveRoot.kt` | `LiveNowLabel`, `LiveDot` and `minuteClock` give the look and the time. |
| Round Play button | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/LivePodcastRow.kt` | `PodcastPlayButton` gets the Stop state. |
| Card surface | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/CardRows.kt` | The row uses the card color and shape. |
| Playback of a live item | reuse | `app/src/main/java/org/rainbrook/rainbrook/player/MediaItems.kt` | `liveRowMediaItem` makes the media item from a `LiveTabRow`. |
| Playable candidates | reuse | `app/src/main/java/org/rainbrook/rainbrook/player/SourceOrder.kt` | `playableCandidates` decides if the player can play. |
| Live row of the page | new | `app/src/main/java/org/rainbrook/rainbrook/ui/FeedLiveRowView.kt` | Searched `ui/LiveRoot.kt`, `ui/LivePodcastRow.kt` and musicindex-lib. Each existing row has a cover, a link or a tap on the full row. |

## Change 1: The Current Time

`FeedPageEvent.Response`, `Clock` and `AppResumed` have the new last value `unixSecs`. Give `FeedPageBinding` an
argument `unixSeconds: () -> Long = { System.currentTimeMillis() / 1000 }`, as `LibraryBinding` has. The lib gives the
wake effect, so add no timer. `FeedPageModel.close()` already sends `Closed`.

## Change 2: The Row

Add the composable `FeedLiveRowView` and show it from `FeedPageScreen` in the slot `below` when
`state.source?.liveRow` has a value.

- The label is above the title. The first line that applies gives the label:
  1. The stream plays: the icon `equalizer_default` (14 dp) and `R.string.station_playing`, in the color
     `onPrimaryContainer`. The contrast is 6.67 in dark and 6.78 in light.
  2. `StationRowState.LiveNow`: the live dot and `stationLiveNowText(language_tag)`.
  3. `StationRowState.Next`: `stationNextText(PageDates.startTime(...), language_tag)`, with `minuteClock()`.
- For the other states, show no row.
- The title can use more than one line. No text is cut at a font scale of 2.0 and a width of 360 dp.
- The button is the filled round button of `LivePodcastRow` with a 48 dp target. It shows only with a stream that has a
  playable candidate, or while the stream plays. It shows **Play**, or **Stop** (`stop_fill1`) while the stream plays.
- TalkBack reads `R.string.play_named` or a new string `stop_named`: "Stop, %1$s", in French "Arrêter, %1$s".
- A tap outside the button does nothing. The row has no click action.
- The row stays when the player plays the live item and the page has the state **Next** or no stream. It then shows
  **Playing** and **Stop**.

## Change 3: The Player

- Add a pure function `playsLiveItem`. It gives true only while the player gives sound (`playbackIsPlaying`). One of
  these conditions must also be true:
  - The source is the live item with the media ID `"live:" + liveItemGuid` and the same feed GUID.
  - The source is a station from a feed. Its `StationRow` has the kind `Feed` with the same feed GUID and the same
    `liveItemGuid`. A start in **My Stations** gives this condition.
- **Play** makes a `LiveTabRow` from the row and the page header, and calls the existing `onLiveRow` path of `AppFrame`.
  The ID is `liveItemGuid`, the feed title is the page title, and the group is the group of the page. The stream URL
  is the first source of the playable candidates.
- **Stop** calls a new callback of `AppFrame`. `MainActivity` gives it `onMainAction(MainControl.STOP)`. A live item
  with a seek window then also stops and does not pause.
- The large **Play** keeps its action.

## Change 4: The Tests

- Update `ListRunnerTest` (`live_row`, `unix_secs`) and `StartTimeTest` (`"live_now"`) for the new case files.
- Add `FeedLiveRowTest` for the criteria.

## Mechanical Acceptance Criteria

1. The feed page cases and the start time cases of the pinned lib pass, with a comparison of `live_row`.
2. `playsLiveItem` is true for the two sources above. It is false with no sound, for a different live item, for the
   same GUID in a different feed and for a typed station.
3. The row model of **Live now** with a playable stream has **Play**. With no stream, or with no playable candidate, it
   has no button. **Next** has no button.
4. While the stream plays, the button has the spoken label "Stop, TITLE", and its tap calls the stop callback.
5. A tap on the row outside the button calls no callback.
6. The order in the header is the action row, the live row, the description.
7. At 360 dp and font scale 2.0, no text of the row is cut, in `en`, `fr` and `fr-CA`.
8. The `LiveTabRow` of **Play** has the live item GUID, the feed GUID, the group, the page title and the candidates.

## Visual Acceptance Criteria

1. musicindex ADR 0140 visual check 8: the row agrees with the accepted mockup
   `musicindex-research/research_notes/ui-design/mockups/show-page-live/iphone.png`, in dark and light.

## Session Choices, Open For The Operator

- The button shows the main control of the player. `docs/tasks/live-task-009.md` replaces the fixed **Stop** of this task.
- **Playing** shows only while the player gives sound, as in **My Stations**.
- The bell keeps its source `hasLiveItem`. `docs/tasks/live-task-008.md` adds it to the release page.
- A page in the back stack stays open, so its read each 60 s continues while the app is in the foreground.

## Checks

The emulator walk of 2026-12-28 used the live node. It showed **Live now**, **Playing**, **Next** and no row on show
pages, in dark and light and at font scale 2.0. A start in **My Stations** gave **Playing** on the page. The walk of
`docs/tasks/live-task-008.md` showed the row on a release page.
