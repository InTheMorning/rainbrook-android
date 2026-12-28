# Live Task 006: The States Of A Station Row And The Bell Of A Show Page

- Status: done on 2026-12-28. The visual criteria are open for a person.
- Date: 2026-12-28
- Owner: musicindex ADR 0140 R-STATION-5 items 3 to 9 and R-STATION-2 item 2. For the bell: musicindex ADR 0172
  R-PUSH-11 items 1, 4 and 11 (musicindex `d134cf1`)
- Binding: musicindex-lib `d86e8b9`. The files are in `vendor/musicindex-ffi`, and they are already built.
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`. Read `~/.agents/skills/drunk-user-design/SKILL.md` first.
- Limits: do not commit. Do not start an emulator. Put no file of more than 100 MB in `/tmp`, and delete your temporary
  files. Do not change ADRs, `docs/`, `AGENTS.md`, `scripts/` or `vendor/`. The main session does that.

This is part 2 of `docs/tasks/live-task-005.md`.

## Goal

A station row shows each state of the crate: **Live now**, "Next:" with the start time, **Stream** and **Off air**. The top
bar of a show page has the bell when the feed of the show has a live item.

## Files to read

- `app/src/main/java/org/rainbrook/rainbrook/station/StationsModel.kt`
- `app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt`: `StationListBinding` and `LiveTabBinding`
- `app/src/main/java/org/rainbrook/rainbrook/ui/`: `LiveRoot.kt`, `LiveBell.kt`, `LivePodcastRow.kt`, `ReportContent.kt`,
  `PageHeader.kt`, `FeedPageScreen.kt`, `AppFrame.kt`, `AccentIconButton.kt`

## Files to change

- The files above, except `LivePodcastRow.kt` and `AccentIconButton.kt`
- Tests in `app/src/test/java/org/rainbrook/rainbrook/`: `station/StationsModelTest`, `ui/StationRowTest`,
  `ui/ReportContentTest`, `ui/PageSelectionUiTest`, and each test that no longer compiles

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Station list | extend | app/src/main/java/org/rainbrook/rainbrook/station/StationsModel.kt | It sends the events of the crate. |
| Unix time of a list | reuse | app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt | `LiveTabBinding` gets `unixSeconds` as an argument. |
| Station row | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LiveRoot.kt | `StationListRow` keeps its name. |
| Minute clock | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LiveRoot.kt | `UpcomingStart` has it in its body. |
| Start time values | reuse | app/src/main/java/org/rainbrook/rainbrook/page/PageHeaderText.kt | `PageDates.startTime` gives them. |
| Bell | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LiveBell.kt | It has the state, the permission question and the pill. |
| Top bar of a page | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PageHeader.kt | `PageScaffold` has the Information button. |

## Rules

1. `StationEvent.Open`, `Play` and `Clock` get the Unix time in seconds. `StationsModel` gets it from a new constructor
   argument `unixSeconds: () -> Long`, with the system clock as the default and as the last argument. `StationListBinding`
   gives the time of the moment that it sends the event, as it does for the other time.
2. The second line of a row shows **Playing** first, as now. Then `rowState` selects the line:
   `LiveNow` gives `LiveNowLabel`. `Next` gives `stationNextText`. `Stream` gives `stationStreamText`. `OffAir` gives
   `R.string.off_air`. No value gives no line. The row reads neither `state` nor `showsLiveDot`.
3. Move the minute clock of `UpcomingStart` into one private composable that the two callers use. It runs only while a
   row shows a start time. Do not make a second copy.
4. The name is gray (`onSurfaceVariant`) only for `OffAir`, and only when the station does not play.
5. `StationsModel` reads `state` only to end the wait of a play. Do not change that code, or the code with `shown`.
6. `StationRow.reportSubject` reads `liveItemGuid` of the row and not `state`.
7. `PageScaffold` gets an optional composable that it shows directly before the Information button. In the Select mode,
   it does not show.
8. `FeedPageScreen` gets `push: PushCenter? = null` and `onNotifications: () -> Unit = {}` as its last arguments. It gives
   `LiveFeedBell` to `PageScaffold` only when each of these conditions is true:
   - `podcast` is true and `episode` is false.
   - `push`, `feedGuid` and the header are not null.
   - `state.source?.hasLiveItem` is true.

   The title is the header title, the group is `PODCAST`, and `library::bellOn` shows the pill.
9. In the top bar, the bell that is off has the accent color, as the other glyphs of the bar. In a live row it keeps
   `onSurfaceVariant`. Add one color argument to `LiveBell` and `LiveFeedBell` for this.
10. `AppFrame` gives `app.push` and the navigation to **Notifications** to the page `Page.Podcast` only.
11. Add no string. Add no bell to a release page, an artist page or a station row. Add no live row to the show page.

## Mechanical criteria

1. `StationRowTest`: each `rowState`, no `rowState` and **Playing** give the correct second line. For `Next`, use a start
   on the next day, and compare with the text of the binding.
2. `StationRowTest`: a row with `state` `Loading` or `Failed` and a `rowState` keeps its line and shows no error text.
3. `StationRowTest`: a row with `Next` and `canPlay` false is not enabled, and it shows the start.
4. `ReportContentTest`: a feed station with `state` `Loading` or `Failed` and a `liveItemGuid` reports that GUID.
5. `StationsModelTest`: while the list shows, the feed gets a new read after 60 s. After `leave()`, it gets no more reads.
6. `StationsModelTest`: a play that waits when the list leaves the screen still starts. After it starts, no more reads
   come in the next 5 minutes.
7. `StationsModelTest`: a feed with a start in the future gives `Next`. When the time passes the start, the row changes
   with the next clock event.
8. `PageSelectionUiTest`: a show page with `hasLiveItem` has one switch, at the left of **Information**, with the spoken
   name of the binding. A show page without a live item, an episode page and a release page have no switch. Use
   `withLiveRowPush`.
9. These commands pass, with the environment
   `GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches`:
   `./gradlew --offline -Pkotlin.compiler.execution.strategy=in-process :app:testDebugUnitTest` with `--tests` for each
   changed test. The main session runs the full gate.

## Visual criteria

A person judges these items in dark, in light and at a font scale of 2.0:

1. The rows with "Next:", **Stream** and **Off air** agree with the frame `iphone-a.png` of part 1.
2. The bell of the show page agrees with the third frame, in the off state and in the on state.
