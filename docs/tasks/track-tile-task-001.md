# Track Tile Task 001: A Track Tile With No Visible Controls

Owner: Rainbrook ADR 0044 item 13 (the iPhone repository, `~/build/xcode/rainbrook/docs/adr/0044-*.md`). Operator choice
of 2026-12-20, option C of the mockup `/home/citizen/build/musicindex-research/check-apks/tile-mockups/tiles.png`.

Source: the orchestrator session, 2026-12-20.

The rule (ADR 0044 item 13): a track tile has no ⋯ button and no state icons, and its artwork fills the column. It
shows the title on a maximum of 2 lines, "artist · release" on 1 line and the type line: the dot, a lock for a private
track, then "Track · duration". A long press on a track tile opens the menu of ⋯, and the screen reader gives the
same items as custom actions. The row view does not change.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Library tile | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LibraryTiles.kt | `LibraryTile` draws all tiles. The track tile gets the new text lines and the long press. |
| Track tile | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LibraryTiles.kt | `LibraryTrackTile` removes `TrackStateIcon` and `LibraryItemMore`. |
| Track row actions | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt | `trackRowControls` gives the `trackRowActions` of the binding for the Library track row (`LibraryTracksSegmentRow`). |
| Track menu | extend | app/src/main/java/org/rainbrook/rainbrook/ui/FeedPageScreen.kt | `LibraryTrackMenu` draws the menu of `TrackRowActions`. Let it open from a long press with no visible button, or move its `DropdownMenu` part into one function that both use. |
| Slide custom actions | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/TrackRowSlide.kt | `TrackRowSlide` already gives the actions as TalkBack custom actions. Use the same code for the tile menu items. |
| Private track text | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt | `privateTrackText` and `segmentArtist` give the title, the artist and the private mark. |

## Steps

1. `LibraryTrackTile` uses the controls of `LibraryTracksSegmentRow` (`trackRowControls(item, playable, playlist = ...)`).
2. The tile shows no state icon and no ⋯ button. The cover fills the column, as on an artist tile.
3. The text of the tile:
   - The title, 2 lines at most.
   - One subtitle line, 1 line with an ellipsis: "artist · release" (the artist of `segmentArtist` and
     `row.releaseTitle`). Use the separator " · " that the rows use. If the artist is empty, show only the release.
   - The type line: the type dot, then a small lock icon for a private track (in place of the private mark line, with
     the content description of the private mark), then "Track · duration" (the type word of the row and the
     duration of `row.durationSeconds` in the format of `RowDuration`). No release date line and no separate duration
     line.
4. A long press on the tile opens the menu of `TrackRowActions` (the same items and colors as ⋯ of the row) at the
   tile. A tap still calls `onClick`. During selection, the long press does nothing.
5. TalkBack: the tile has one custom action for each menu item, with the label of the item. It runs the same action.
6. The row view does not change. Release tiles and artist tiles do not change.
7. Tests in `app/src/test/java/org/rainbrook/rainbrook/ui/` (read `LibraryTileLayoutTest.kt` and `ui/SemanticsHarness.kt`
   first):
   - A track tile has no node with the content description "More, TITLE" and no state icon.
   - The track tile shows the subtitle "artist · release" and the type line "Track · duration".
   - A private track tile shows the lock with its content description and no private mark text line.
   - A long press opens the menu with the item labels of `trackRowActions`.
   - The tile has the custom actions with the same labels.
   - Update existing tests that assert the old track tile, only where they test the old layout.

## Acceptance criteria

Mechanical:

1. Each point of step 7 has a test that passes.
2. `scripts/check.sh` passes. Do not run it. The main session runs it. Run only the tests that you add or change.

Visual (a person checks):

1. Library **Tracks** in **Tiles** looks like panel C of the mockup.

## Rules for the delegate

- Write prose in Simplified Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
- Do not commit. Leave the change in the working tree.
- Use `build/` for temporary files, not `/tmp`.

Main session correction, 2026-12-20: the type word of the tile comes from `itemTypeWord(row.medium)` of the binding.
The `typeWord` of the row gives the release type, for example "Album", and not "Track".
