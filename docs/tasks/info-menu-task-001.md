# Info Menu Task 001: The Player Shows The Info Menu Of The Lib

Owner: Rainbrook ADR 0048 items 39 and 49 to 51 own the menu. musicindex ADR 0117 R-CORE-1 owns the rule that the
app only draws the menu. The lib tasks are `docs/tasks/api-task-059.md` of musicindex-lib at
`1a47079cf30ff74266c4848422f1b790f67158ef` and `docs/tasks/api-task-060.md` at
`71aa083242a2cd7848caca1347b3a28e396df9e9`.

Source: messages from the orchestrator session on 2026-12-20. The Android goal is parity with the iPhone app.

Status: done on 2026-12-20. All open points are closed.

Orchestrator choice, 2026-12-20: the menu has no **Open Live Page** row and no **Website** row in the group
Station. No iPhone code sets their values (api task 059 decision 2).

## Files

- Read: `~/build/xcode/rainbrook/Rainbrook/Core/InfoMenu.swift`, `~/build/xcode/rainbrook/Rainbrook/Core/TrackActions.swift`,
  `~/build/xcode/rainbrook/Rainbrook/TrackInfoModel.swift` and `~/build/xcode/rainbrook/Rainbrook/PlayerView.swift`.
- Change: `app/src/main/java/org/rainbrook/rainbrook/boost/AutoBoostModel.kt`,
  `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerScreen.kt`, `app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt`,
  `app/src/main/res/values/strings.xml`, `app/src/test/java/org/rainbrook/rainbrook/boost/AutoBoostModelTest.kt`,
  `AGENTS.md` and `scripts/build-musicindex-ffi.sh`.
- New: `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerInfoMenu.kt` and
  `app/src/main/res/drawable/info_default.xml`.
- Change for the player row: `gradle/libs.versions.toml` and `app/build.gradle.kts`.
- New for the player row: `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerRowControls.kt` and
  `app/src/main/res/drawable/media_output_default.xml`.
- Change for the feed of a live item: `app/src/main/java/org/rainbrook/rainbrook/player/MediaItems.kt`,
  `app/src/main/java/org/rainbrook/rainbrook/boost/BoostShowSource.kt` and
  `app/src/test/java/org/rainbrook/rainbrook/player/StationMediaItemTest.kt`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Menu groups, entries and song | reuse | build/musicindex-ffi/gen/uniffi/musicindex_ffi/musicindex_ffi.kt | `infoMenuState`, `trackSongSelect` and `infoMenuSupportLinks` of the lib give all menu rules. |
| Feed read of a play | extend | app/src/main/java/org/rainbrook/rainbrook/boost/AutoBoostModel.kt | The auto-boost read of the play keeps its `PlayFeed` for the menu, so the app makes no second read. A live item uses the same `playFeed` function. |
| Show source of the play | extend | app/src/main/java/org/rainbrook/rainbrook/boost/BoostShowSource.kt | `PlayingShowSource` gets the feed GUID and the group of the lib Live row from the media item. |
| Feed page of a song | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt | `libraryReleasePage` gives the page of a feed GUID in its group. |
| First stream source | reuse | app/src/main/java/org/rainbrook/rainbrook/player/SourceOrder.kt | `firstSource` gives the first source of the station candidates. |
| Copy and open link | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/BoostRoutes.kt | The same `LocalClipboard` and `ClipEntry` call, and `LocalUriHandler` as in `PageHeader.kt`. |
| Station editor | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/StationEditorScreen.kt | **Edit Station** opens `Page.StationEditor` with the ID of the station that plays. |
| Library state control | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/TrackRows.kt | `TrackStateIcon` gives the state, the tap and the menu of a track row. With no song, `LibraryStateIcon` shows Not in Library with no tap. |
| Route control | new | app/src/main/java/org/rainbrook/rainbrook/ui/PlayerRowControls.kt | Searched `app/src/main` and the Gradle catalog for a route button and an output switcher call. None exists. The button calls `SystemOutputSwitcherDialogController` of AndroidX MediaRouter 1.9.1. |
| Info button and menu | new | app/src/main/java/org/rainbrook/rainbrook/ui/PlayerInfoMenu.kt | Searched `app/src/main` for an info menu, an Info button and the menu labels. None exists. The page menu of `PageHeader.kt` draws page links, not groups of the lib. |

## Design

1. `AutoBoostModel.playInfo` gives the inputs of the play: the song, the feed GUID, the `PlayFeed` and the support
   links. A queue play gives its item and the feed read of the play. The read stays after the boost decision, until
   the play ends. A station gives the relay track that plays and the payload of a manual boost. The lib call
   `infoMenuSupportLinks(play != null, currentTrack, currentValueEnded)` selects the support links.
2. `PlayInfo.menu(trackTitle, station)` calls `infoMenuState`. The track title is the shown title, or the station
   name when no track shows. The station is the station row that plays, with its kind and its first stream source.
3. `PlayerInfoMenu` draws the groups and the entries in the sequence of the lib. The button is disabled when `active`
   is false. A copy shows "Copied" below the button for 2 seconds, and TalkBack reads it as the button state.
4. The actions: **OpenUrl** opens the link and **CopyText** writes the clipboard. **OpenRelease** closes the player
   and opens the feed page. **EditStation** closes the player and opens the station editor.
5. The player row has the sequence of ADR 0048 item 39: route, Info, Library state and Boost heart.
   `PlayInfo.libraryItem` gives the Library item of the song of the menu (item 51).
6. The route control calls `SystemOutputSwitcherDialogController.showDialog`, the output switcher of the system. On
   Android 10 and older, that call opens nothing on a phone, so the route control does not show there.
7. A live item gives the feed GUID and the group of the lib Live row (musicindex ADR 0149 R-PODSEARCH-5 item 4) to
   `PlayingShowSource`. The model reads its feed with the same `playFeed` function as a queue play. `PlayInfo` gets
   that feed GUID and that feed, as the iPhone `TrackInfoModel.updateInfoFeed` does.

## Acceptance Criteria

Mechanical:

1. `infoMenuInputGivesTheFeedLinksOfA200AnswerAndNoneOfA404`: a 200 answer gives the website, the npub and the RSS
   URL in `playInfo`, and the lib gives the groups Song and Now playing with five entries. A 404 answer gives no
   `PlayFeed`, and only the listing row.
2. `infoMenuStationGroupComesLastAndNoPlayGivesNoInfo`: the group Station comes after Now playing, with **Copy Stream
   URL** and **Edit Station**. A model with no play gives `PlayInfo.NONE`.
3. `stationInfoGivesTheSongOfThePayloadAndTheLinksUntilTheValueEnds`: a station track gives the song of its payload
   and its funding links. An ended value gives no links.
4. `libraryStateControlUsesTheSongOfTheMenu`: a queue play and a station track give the Library item of
   `PlayInfo.song`, with its feed GUID, item GUID and group. No play gives no item.
5. `liveItemInfoReadsTheFeedOfTheLiveRowGroupAsAQueuePlay`: a live item reads the feed URL of its group one time.
   `playInfo` gets the feed GUID and the website of a 200 answer, and no feed for a 404 answer. A station gives
   `PlayInfo.NONE`.
6. `liveRowGivesItsFeedGuidAndGroupToTheShowSource`: the media item of a Live row gives its feed GUID and its group
   to `playingShowSource`. A station gives no feed GUID.
7. `playInfoGivesThePlayTheRelayTrackAndTheValueEndToTheSupportLinkCall`: `playInfo` gives the play, the relay
   track and the end of its value to the support link call, and gives its result to `PlayInfo.supportLinks`.
8. `scripts/check.sh` passes.

Visual, for the last walk series:

1. The player row shows route, Info, Library state and Boost heart, in that sequence.
2. The menu opens with the group titles and the entries of the play.
3. Each action does its work: a link opens, a copy shows "Copied", **Open Release** opens the feed page and **Edit
   Station** opens the station editor.
4. The route control opens the output switcher of the system. The Library state control shows the state of the song
   of the menu, and a tap adds the song.

## Open Points

1. Closed: a live item gets the feed read of a queue play (Design item 7).
2. Closed: the lib call `infoMenuSupportLinks` of api task 060 owns the two support link rules. The app has no
   Kotlin copy of them.
3. Closed: the player row has the route control and the Library state control (Design items 5 and 6).
4. Closed: after the auto-boost decision of a queue play, the model removes its play record, so the manual target
   ends for the rest of the play. The iPhone app at `689cc77` does the same in `BoostModel.onDemandMoment`, and ADR
   0047 makes the decision moment the end of the play. This is not a defect.

## Result

- Pin musicindex-lib `71aa083242a2cd7848caca1347b3a28e396df9e9` for `infoMenuState`, `trackSongSelect` and
  `infoMenuSupportLinks`.
- The icon meaning "information" uses the Material Symbol `info`, without fill.
- Add AndroidX MediaRouter 1.9.1 for the output switcher of the system.
- The icon meaning "audio output" uses the Material Symbol `media_output`, without fill.

## Walk

The main session did the agent walk on 2026-12-20 at `76abb49` on the emulator at 360 x 780 dp. The shots are in
`build/emulator/shots/`.

- Visual 1: met. The row shows route, Info, Library state and the Boost heart. Shot `w17-player`.
- Visual 2: met. A station shows the groups Song and Station (shot `w18-info`). A queue play shows Song and Now
  playing (shot `w49-info-queue`). A live item shows Now playing with the listing, the website and the RSS rows of
  its feed (shot `w53-live-info`).
- Visual 3: partly met. A link opens Chrome (shot `w54-link`). **Edit Station** opens the station editor (shot
  `w22-edit`). **Open Release** of a queue play opens the release page (shot `w50-release`). Two findings:
  - The copy works, but Android shows its clipboard preview over the Info button, so the "Copied" label is not
    visible (shots `w19-copied` and `w50-copied-crop`).
  - **Open Release** of the station song gives "musicindex is not available" (shot `w20-release`). The relay
    payload has the type "music", but musicindex has the feed only in the podcast group: `/v1/feeds/GUID` gives 404,
    and `/podcast/v1/feeds/GUID` gives 200. The lib selects the group and the failure text.
- Visual 4: met. The route control opens the output switcher of the system (shot `w23-route`). A tap on the Library
  state control of a queue play adds the song, and the control reads "In Library" (shot `w48-libstate-add`).
- Fix from the walk: for the station song, the add got the same 404 and the player showed nothing. The player now
  shows the failure text of the add below its row, as a Search row does. Test:
  `PlayerLibraryFailureTest.playerShowsTheFailureOfAFailedLibraryAddBelowTheControls`.
- Fix after the walk: from Android 13 the app shows no "Copied" label, because the system shows its own
  confirmation. See [walk-fixes-001](walk-fixes-task-001.md) §A.
- Fix in the lib: musicindex-lib `4749bd9` reads the payload key "group" (musicindex ADR 0149 R-PODSEARCH-5 item 5).
  For "group": "podcast", **Open Release** and the Library add of a station item read `/podcast/v1`. The app pins
  that revision and needs no code change. The visual check of a podcast item is open for the next walk.
