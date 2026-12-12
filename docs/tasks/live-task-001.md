# Task live-001: The Stations On The Crate Station List

Date: 2026-12-11. Source: the orchestrator session, parity step 4, work items 3, 4 and the stream part of item 5.
Do [live-002](live-task-002.md) after this task.

Owners: [ADR 0008](../adr/0008-the-live-tab-has-three-segments-and-stations-from-a-feed.md) R-LIVE-3 items 2 to 7,
R-LIVE-4 and R-LIVE-5. musicindex ADR 0140 R-STATION-1 to R-STATION-4. [ADR 0007](../adr/0007-a-removal-shows-the-undo-pill.md)
gives the undo pill. musicindex ADR 0117 R-CORE-1: write no Kotlin rule that the crate owns.

The example is the iPhone app at `~/build/xcode/rainbrook`, commit `fcd9c51`. Read these files first:
`Rainbrook/StationsModel.swift`, `Rainbrook/StationsSection.swift`, `Rainbrook/StationEditorView.swift`,
`Rainbrook/Core/StationStore.swift`, `Rainbrook/UndoCenter.swift` (the case `.station`) and
`Tests/RainbrookCoreTests/StationAdapterTests.swift`. Read the musicindex-lib task
`~/build/musicindex-lib/docs/tasks/api-task-027.md`, section "The station list". The binding is in
`vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt`: `StationList`, `StationEvent`,
`StationResult`, `StationListView`, `StationRow`, `StationState`, `StationPlay`, `StationDeletion`, `StationError`
and `stationErrorText`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Effect runner | extend | app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt | Add a `ListBinding` for `StationList`, as `SearchListBinding` and `LibraryBinding` do. |
| Undo state and texts | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | `Kept` gets a station case. `PutBack` calls a restore callback, as `Kept.UpNext` does. |
| Undo pill | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/UndoPill.kt | No change. |
| Small settings store | reuse | app/src/main/java/org/rainbrook/rainbrook/player/QueueSettingsStore.kt | Use its SharedPreferences file `rainbrook` for the station keys. |
| Navigation pages | extend | app/src/main/java/org/rainbrook/rainbrook/navigation/NavState.kt | Add `Page.StationEditor(id: String?)` in the Live stack. |
| Live root | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LiveRoot.kt | It shows the rows of `StationListView`, not `Station.all`. |
| Station playback | extend | app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt | The station media item comes from `StationPlay`, not from `Station.byId`. |
| Station media item | extend | app/src/main/java/org/rainbrook/rainbrook/player/MediaItems.kt | `stationMediaItem` takes the play result. |
| Station model and store | new | app/src/main/java/org/rainbrook/rainbrook/station/ | Searched app/src/main and the binding on 2026-12-11. The app has only the fixed `Station.kt`. |

## Goal

1. The app keeps its stations in the crate station list. `Station.kt` and `Station.all` go out.
2. The two stations that the code fixed become typed stations in the crate store, with no loss.
3. The Live root shows the station list rows, **Add Station**, the station editor, **Edit** and **Delete Station** with
   the undo pill.
4. A station plays the first stream of the crate play result. A typed station gets its relay event from `trackInfo`. A
   station from a feed starts its display session with no relay event.

## Design

### The store: `station/StationStore.kt`

- It uses the SharedPreferences file `rainbrook` with the keys `rainbrook.stations` (the text of `toJson()`) and
  `rainbrook.selectedStationID`. Give it a small interface for the tests, as `SavedFilterStore` has `TextStore`.
- `load(baseUrl)` gives a `StationList`. With a stored text, it calls `StationList.read(baseUrl, text, selected)`. A
  `StationReadException` gives an empty list and writes to the log. It does not delete the stored text.
- With no stored text, it makes a new `StationList(baseUrl)`. It sends `AddTyped` for each of the two earlier stations,
  then `Select` with the first id, and writes the result. Keep the two earlier stations as one constant
  `EarlierStations` in this file, with the values of `Station.kt` today:
  - id `heycitizen`, name `HeyCitizen`, stream `https://bastone.heycitizen.xyz/stream`, live value address
    `https://api.musicindex.org/v1/liveitems/DFnUwDM1mzcljaF4pI9Q6w`.
  - id `heycitizens-test-radio`, name `HeyCitizen Test Radio`, stream
    `https://radio.heycitizen.xyz/hls/heycitizens_test_radio/live.m3u8`, live value address
    `https://api.musicindex.org/v1/liveitems/Nx7Pcae5FVqzwZtMDZiXFw`.
  The alternate stream is empty. Keep the comment of `Station.kt` that the second station has the segment frame.
- `save(list)` writes `toJson()` and the selected id of `list.view().selected`.
- The base URL is the node base URL that `SearchModel` and `LibraryContent` use. Use the same source.

### The model: `station/StationsModel.kt`

- One model for the app process, with `initialize(context)`, as `PlaybackCenter` has. `PlaybackService` and the screens
  use the same object.
- It runs the effects of the station list through `ListRunner` with a new `StationListBinding`. The binding gives the
  time in `Open`, `Play` and `Clock`. `Response` and `NetworkFailed` come from the runner.
- It publishes `StateFlow<StationListView>`.
- After each result with `changed` true, it saves through the store.
- A result with `error` publishes the text of `stationErrorText(error, "Rainbrook")` to the screen that sent the event.
- A result with `deletion` gives the deletion to `LibraryContent` for the pill (below).
- A result with `play` gives the `StationPlay` to the player (§Playback). A `Play` of a station from a feed gives the
  play result later, in the result of its `Response`. Keep one pending play callback. A new `Play` replaces it.
- `selected` gives the selected row of the view.

### The undo pill

- `LibraryContent` gets `removedStation(deletion: StationDeletion)`. It sends
  `PillEvent.Removed(number, Removal(RemovedItem.STATION, name, 1u), ...)` as `removedFromUpNext` does, and keeps
  `Kept.Station(deletion)`. The name is the typed name or the feed title of `deletion.station.source`.
- `PutBack` of a station calls a restore callback that sends `StationEvent.Restore(deletion)` to `StationsModel`. Give
  the callback in the factory, as `restoreUpNext` is given.

### The screens

- `LiveRoot` shows the section **Stations** with the rows of `StationListView.rows`, in their order:
  - A row shows the name. A typed station (`StationKind` typed) also shows the host of its first stream, through
    `java.net.URI`. A station from a feed also shows its image through `CoverLoader`, the live dot of the app when
    `showsLiveDot` is true, **Off air** for `StationState.OffAir`, and the text of `StationState.Failed`.
  - The selected row has the selected mark of today (the radio button).
  - A tap on a row with `canPlay` sends `Select` and `Play`. A row with the state `OffAir` has no play, and its tap
    does nothing.
  - A more button with the content description **More** opens a menu. A typed station has **Edit** and **Delete
    Station**. A station from a feed has only **Delete Station**.
- After the rows, a row **Add Station** opens `Page.StationEditor(null)`. When `isFull` is true, the row stays, and
  the editor shows the `ListFull` text of the crate on **Save**.
- When the Live root shows, it sends `Open` to the station list.
- The station editor page `ui/StationEditorScreen.kt` has the fields of `StationEditorView.swift`: **Station name**,
  the stream, the alternate stream and the live value address, with the labels and help texts of the iPhone. **Save**
  sends `AddTyped` or `UpdateTyped` with a new id (`UUID.randomUUID().toString()`) or the id of the page. An error
  shows its crate text under the fields, and the page stays. With no error, the page closes. **Edit** fills the fields
  of the row: the name, the first stream, the second stream and `trackInfo`, as `StationEditorView.swift` does.
- Each new shown word needs a glossary row in `~/build/musicindex/docs/glossary.md` (musicindex ADR 0087 R-WORD-13).
  "Station", "Add Station", "Station name" and "Off air" have rows. Use the labels and help texts of the iPhone editor
  for the other fields. musicindex `010b7cb` has the rows "Live value address", "Alternate stream" and "Edit
  Station, Delete Station". Do not stop for these three words. Do
  not change the glossary.

### Playback

- `PlaybackCenter.station` goes out. The selected station is `StationsModel.selected`.
- `stationMediaItem(play: StationPlay, name: String)` makes the media item: media ID `play.id`, the URI of the first
  stream, the title from the name, and the `trackInfo` in the extras of the media metadata. Mark the item as a station
  item in the extras, so that the service does not need `Station.byId`.
- `PlaybackService.onAddMediaItems` resolves the stream of a station item from its URI with `MasterPlaylistReader` and
  `StreamResolver`, as today.
- `QueueResult.PlayStation` (the end action **Play selected station**) sends `Play` of the selected station, and plays
  the result.
- `MainActivity.play(station)` becomes the callback of the play result.
- The relay: the service starts the display session for each station item. With a `trackInfo`, it calls
  `parseRelayEvent(trackInfo)` and starts the relay client as today. With no `trackInfo`, it makes
  `DisplaySession(null)` and starts no relay client, so the lines come from the ICY text. Write a small function that
  gives the relay event of a media item, so that a test can call it.
- Each other use of `Station` and `Station.byId` in `MainActivity`, `PlaybackService`, `MiniPlayer`, `PlayerScreen` and
  `AppFrame` moves to the station item or to `StationsModel`.

## Files

- New: `station/StationStore.kt`, `station/StationsModel.kt`, `ui/StationEditorScreen.kt`, and the tests below.
- Change: `ListRunner.kt`, `LibraryContent.kt`, `NavState.kt`, `LiveRoot.kt`, `AppFrame.kt`, `MainActivity.kt`,
  `PlaybackService.kt`, `player/MediaItems.kt`, `player/PlaybackCenter.kt`, `MiniPlayer.kt`, `PlayerScreen.kt`, and
  `res/values/strings.xml`.
- Delete: `Station.kt`.
- Do not change `AGENTS.md`, the ADRs or the scripts. Write only `## Result` in this file.

## Acceptance Criteria

### Mechanical

1. `StationStoreTest`: with no stored text, `load` writes a text. A new store on the same values reads it back into
   the crate station list with two typed stations, in the same order, with the same id, name, stream and live value
   address, and with `heycitizen` selected. A second `load` does not add the stations again (ADR 0008 R-LIVE-5 item 2,
   mechanical criterion 1).
2. A unit test: the relay event function gives the event of a station item with `trackInfo`, and gives no event for a
   station item with no `trackInfo` (ADR 0008 mechanical criterion 5).
3. A unit test of `StationsModel` with a fake runner or a fake HTTP answer: `AddFeed` then `Delete` gives a deletion,
   and `Restore` puts the station back at its position.
4. `git grep -n "Station.all\|Station.byId" app/src` gives no line (ADR 0008 mechanical criterion 6).
5. `scripts/check.sh` exits 0.

### Visual

The main session checks these in the emulator:

1. The Live root shows the two earlier stations after an update of an earlier install.
2. **Add Station**, a save with an error, and a save with no error.
3. **Delete Station**, the undo pill and **Undo**.
4. A tap on a typed station plays it with the relay lines.

## Checks

```bash
env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' scripts/check.sh
git grep -n "Station.all\|Station.byId" app/src
```

Write prose and comments in ASD-STE100 (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`). A delegate does not
commit. Leave the change in the working tree and report it. If a step needs a design choice that this file and the
iPhone app do not give, stop and report it.

## Result

Implemented live-001. No commit was made.

- Added `StationStore` and `StationsModel`. With no stored text, the store adds the two earlier stations and saves the crate JSON and selection.
- Extended `ListRunner` with `StationListBinding` for requests, responses and retry timers.
- Extended `LibraryContent` with station removal and restore through the existing undo pill.
- Extended `NavState` and `LiveRoot` with station rows, menus and the station editor page.
- Added `StationEditorScreen` with the iPhone field texts and crate error texts.
  The editor reads typed source fields from the crate JSON because the binding has no source getter.
- Extended `MediaItems` and `PlaybackService` for `StationPlay` and display sessions with an optional `RelayEvent`.
  Display metadata keeps the station extras.
- Removed `Station.kt`. Search, Library and stations use `NODE_BASE_URL`.
- Extended `EntityColors` with the shared live dot color. The token test checks the light and dark themes.

Checks:

- The required gate exited 0. `assembleDebug`, `lintDebug` and all 203 unit tests passed.
- Tests cover migration, refused stored text, feed deletion and restore, relay selection, pending playback, retry timers and network errors.
- Tests also cover station undo callbacks and saved editor navigation.
- The search for `Station.all` and `Station.byId` in `app/src` returned no lines.
- `check_base_components.py` passed.

The emulator checks remain open for the orchestrator session.

### Main Session Review

- The editor read the typed fields from the JSON of the crate. The main session removed that parser. The editor
  fills its fields from the `StationRow`, as the iPhone editor does. The first text of this task was incorrect.
- The main session removed the help text of **Alternate stream**. The app does not play the alternate stream yet
  (ADR 0008 R-LIVE-4 item 1), so the text was not true.
- `stationRelayEvent` gives no event for an empty address or an address that `parseRelayEvent` refuses. A new test
  covers the two cases.

