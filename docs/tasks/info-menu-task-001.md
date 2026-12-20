# Info Menu Task 001: The Player Shows The Info Menu Of The Lib

Owner: Rainbrook ADR 0048 items 39 and 49 to 51 own the menu. musicindex ADR 0117 R-CORE-1 owns the rule that the
app only draws the menu. The lib task is `docs/tasks/api-task-059.md` of musicindex-lib at
`1a47079cf30ff74266c4848422f1b790f67158ef`.

Source: messages from the orchestrator session on 2026-12-20. The Android goal is parity with the iPhone app.

Status: done on 2026-12-20, with the open points below.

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

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Menu groups, entries and song | reuse | build/musicindex-ffi/gen/uniffi/musicindex_ffi/musicindex_ffi.kt | `infoMenuState` and `trackSongSelect` of the lib give all menu rules. |
| Feed read of a play | extend | app/src/main/java/org/rainbrook/rainbrook/boost/AutoBoostModel.kt | The auto-boost read of the play keeps its `PlayFeed` for the menu, so the app makes no second read. |
| Feed page of a song | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt | `libraryReleasePage` gives the page of a feed GUID in its group. |
| First stream source | reuse | app/src/main/java/org/rainbrook/rainbrook/player/SourceOrder.kt | `firstSource` gives the first source of the station candidates. |
| Copy and open link | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/BoostRoutes.kt | The same `LocalClipboard` and `ClipEntry` call, and `LocalUriHandler` as in `PageHeader.kt`. |
| Station editor | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/StationEditorScreen.kt | **Edit Station** opens `Page.StationEditor` with the ID of the station that plays. |
| Info button and menu | new | app/src/main/java/org/rainbrook/rainbrook/ui/PlayerInfoMenu.kt | Searched `app/src/main` for an info menu, an Info button and the menu labels. None exists. The page menu of `PageHeader.kt` draws page links, not groups of the lib. |

## Design

1. `AutoBoostModel.playInfo` gives the inputs of the play: the song, the feed GUID, the `PlayFeed` and the support
   links. A queue play gives its item and the feed read of the play. The read stays after the boost decision, until
   the play ends. A station gives the relay track that plays, the payload of a manual boost and the funding links.
2. `PlayInfo.menu(trackTitle, station)` calls `infoMenuState`. The track title is the shown title, or the station
   name when no track shows. The station is the station row that plays, with its kind and its first stream source.
3. `PlayerInfoMenu` draws the groups and the entries in the sequence of the lib. The button is disabled when `active`
   is false. A copy shows "Copied" below the button for 2 seconds, and TalkBack reads it as the button state.
4. The actions: **OpenUrl** opens the link and **CopyText** writes the clipboard. **OpenRelease** closes the player
   and opens the feed page. **EditStation** closes the player and opens the station editor.

## Acceptance Criteria

Mechanical:

1. `infoMenuInputGivesTheFeedLinksOfA200AnswerAndNoneOfA404`: a 200 answer gives the website, the npub and the RSS
   URL in `playInfo`, and the lib gives the groups Song and Now playing with five entries. A 404 answer gives no
   `PlayFeed`, and only the listing row.
2. `infoMenuStationGroupComesLastAndNoPlayGivesNoInfo`: the group Station comes after Now playing, with **Copy Stream
   URL** and **Edit Station**. A model with no play gives `PlayInfo.NONE`.
3. `stationInfoGivesTheSongOfThePayloadAndTheLinksUntilTheValueEnds`: a station track gives the song of its payload
   and its funding links. An ended value gives no links.
4. `scripts/check.sh` passes.

Visual, for the last walk series:

1. The Info button shows before the Boost heart in the player row.
2. The menu opens with the group titles and the entries of the play.
3. Each action does its work: a link opens, a copy shows "Copied", **Open Release** opens the feed page and **Edit
   Station** opens the station editor.

## Open Points

1. A live item gets no feed read. The iPhone app reads the feed of a live item for the group Now playing. The media
   item of a live row has no feed GUID and no group now.
2. Two rules of the iPhone `TrackActions` stay in the app: a queue play gives no support links, and an ended value
   gives no support links. They are inputs of the menu, not menu rules. A lib call can own them later.
3. The player row has no route control and no Library state control. ADR 0048 item 39 puts the Info button after
   the route control and before the Library state control.
4. After the auto-boost decision of a queue play, the model removes its play record, so the manual target ends for
   the rest of the play. This task does not change that. The visual item 3 of wallet task 011 examines it.

## Result

- Pin musicindex-lib `1a47079cf30ff74266c4848422f1b790f67158ef` for `infoMenuState` and `trackSongSelect`.
- The icon meaning "information" uses the Material Symbol `info`, without fill.
