# Corrections Task 002: The Library, The Pages And The Private Items

Owner: musicindex ADR 0124, ADR 0153, ADR 0128 and ADR 0082, ADR 0009 R-PRIVATE-2 and Rainbrook ADR 0046 item 26.

Source: a message from the orchestrator session on 2026-12-22, items 4, 10, 11, 14, 16 and 20 of the audit.

Status: complete on 2026-12-22.

## Files

- Read: the owner records in `~/build/musicindex/docs/adr/`, `~/build/xcode/rainbrook/docs/adr/` and `docs/adr/`.
  Read `~/build/xcode/rainbrook/Rainbrook/` for the example behavior, and the binding in
  `~/build/musicindex-lib/ffi/src/` at the commit of `scripts/build-musicindex-ffi.sh`.
- Change, below `app/src/main/java/org/rainbrook/rainbrook/`: `library/`, `MainActivity.kt`,
  `RainbrookApplication.kt`, `player/PlaybackCenter.kt`, `ui/ArtistNameScreen.kt`, `ui/PageScreen.kt`,
  `ui/TrackRows.kt`, `ui/LibraryRoot.kt`, `ui/SearchRow.kt`, `ui/PersonalPlaylists.kt`, `ui/UpNextSheet.kt`,
  `ui/BoostRoutes.kt` and `res/values/strings.xml`. Also change the tests of these files.
- Do not change other files. A different delegate changes the player, the stations and the downloads.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Library of the process | reuse | app/src/main/java/org/rainbrook/rainbrook/RainbrookApplication.kt | `libraryContent` stays when the activity ends. |
| Library events and downloads | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | It runs the removal and the undo. |
| Private mark | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/PageScreen.kt | Use the present mark of a private release row. |

## Design

1. **The Library tracks after the activity.** `PlaybackCenter.libraryTracks` reads `libraryContent` of the
   application. `MainActivity` does not set it and does not clear it (musicindex ADR 0124 R-PRIVATE-4 item 6).
2. **Remove Downloads stops a transfer.** `MarkForDeletion` in `library/LibraryContent.kt` also stops a transfer that
   waits or runs for the removed item (musicindex ADR 0153 R-GROUPDL-1 item 3). Use the events of the binding
   `DownloadModel`. After **Undo**, the item continues or starts its transfer again, if the binding gives an event
   for that. If the binding has no such event, stop and report it.
3. **The artist page has each saved track.** The download states of `ui/ArtistNameScreen.kt` include the tracks that
   the listener saved without their release (R-GROUPDL-1 items 3 and 7).
4. **A private track with no saved release.** The page of its release shows the stored tracks of the feed that
   remain. If no stored data can fill the page, the row does not open a page (ADR 0009 R-PRIVATE-2).
5. **The missing items of the filter.** The Library uses `lists.missing` and the search uses `searchMissing` as
   musicindex ADR 0128 R-QUERY-27 item 5 tells. Take the text from the binding. If no text is in the binding, use
   the text of the iPhone app.
6. **The matched track.** A release row of the Library shows `matchedTrack` as Rainbrook ADR 0046 item 26 tells.
7. **The mark "Private".** Each row of a private item in a personal playlist and in **Up Next** shows the mark
   (musicindex ADR 0124 R-PRIVATE-4 item 5).
8. **The custom record of a destination.** The payment routes show the custom key and the custom value of
   musicindex ADR 0082 R-ROUTES-5 item 4, with the words of that rule.
9. **A long playlist name.** The name of a playlist in a Library row and tile, and in a menu, has a maximum of two
   lines and ends with an ellipsis. Its page header follows the present rule of a page title.

## Acceptance Criteria

Mechanical, each with a unit test or a Robolectric test at the layer that owns the rule:

1. The Library tracks stay available after the activity ends.
2. A removal during a transfer cancels the work of that item, and the undo gives the transfer back.
3. A saved track with no saved release is in the download states of its artist page.
4. A remaining private track opens a page with rows, or does not open a page.
5. The view with a missing item shows the text of the rule. The matched track shows in the row.
6. The mark shows for a private key in the two lists, and does not show for an index key.
7. The routes show the custom key and the custom value, and show neither row when the destination has none.
8. A playlist name of 300 characters has a maximum of two lines.

Visual: none. The TalkBack text of each new mark is part of the test.
