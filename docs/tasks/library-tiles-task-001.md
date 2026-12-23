# Library Tiles Task 001: The Tiles View Of The Library

Owner: ADR 0013 R-NAV-13 items 4 and 6.

Source: a message from the orchestrator session on 2026-12-18. The iPhone tile has a defect: a wide or a tall cover
makes the tile wider than its column. The orchestrator selected option A: Android gets the Tiles view, with a square
cover from the start.

Status: done on 2026-12-18.

Before this task, the View menu had **Tiles**, but the Library root did not read the selection. The rows showed in
each view.

Defect correction, found in this task: R-NAV-13 item 6 puts **Add Private Feed…** at the end of **Releases**. The
Android root showed it as the first row. The row is after the releases and before the note.

## Files

- New: `app/src/main/java/org/rainbrook/rainbrook/ui/LibraryTiles.kt` and
  `app/src/test/java/org/rainbrook/rainbrook/ui/LibraryTileLayoutTest.kt`.
- Change: `app/src/main/java/org/rainbrook/rainbrook/ui/LibraryRoot.kt` and
  `app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Cover view | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/TrackArtwork.kt | `TrackArtwork` loads through `CoverLoader` and crops to a square frame of the given side. The tile gives the column width as the side. |
| Row texts of a private feed | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt | `privateReleaseText`, `privateTrackText` and `segmentArtist` move out of the rows, so that the rows and the tiles show the same crate texts. |
| State icon and its menu | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt | `EntityStateMenu` and `EntityStateIcon` move out of `EntityRow`. A release tile has the same menu as a release row. A track tile uses `TrackStateIcon` and `LibraryItemMore` of the track row. |
| Link marker | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/LinkMarker.kt | The tile shows the dot of the row. |
| Date text | reuse | app/src/main/java/org/rainbrook/rainbrook/page/PageHeaderText.kt | `PageDates.date` formats the release date in the language of the reader. |
| Tile and tile grid | new | app/src/main/java/org/rainbrook/rainbrook/ui/LibraryTiles.kt | Searched `app/src/main/java/` for a grid, `LazyVerticalGrid` and a tile, and found none. The Library list stays one `LazyColumn`, so the letter headings and the list position stay the same in the two views. |

## Design

1. When the View menu has **Tiles**, **Releases**, **Artists** and **Tracks** show two tiles on each line. The
   distance between the columns and between the lines is 16 dp. Each letter section starts a new line. **Playlists** keeps its
   rows, as on the iPhone.
2. The cover of a tile is a square with the width of its column. `TrackArtwork` crops a wide or a tall image to the
   square, so the image cannot change the tile width. The tile does not use the tile dimensions of the iPhone, because
   they have the defect.
3. The tile shows the text of the iPhone tile. The sequence is the title on two lines, the private mark and the second
   line on two lines. Then the tile shows the dot with the type word and the state controls, the date and the play time. From a font scale
   of 1.8, the text wraps with no line limit (Rainbrook ADR 0044 item 51).
4. One tap on a tile opens the page of the row. The state icon and More of a tile have the menus of the row of the
   same item.
5. Android has no selection mode. **Select** does nothing in **Rows** and in **Tiles**. This task does not add one.

## Acceptance Criteria

### Mechanical

1. `LibraryTileLayoutTest` loads a wide cover (1600 × 400) and a tall cover (300 × 1500) through `CoverLoader`. Each
   tile has the width of its column, and each cover frame is a square of that width.
2. When the cover side in `LibraryTile` is a fixed 240 dp, the test fails.
3. `scripts/check.sh` passes.

### Visual

1. Screenshots of **Releases** in **Tiles**, in the light theme and in the dark theme, with a release that has a wide
   cover. The operator examines them. The covers are square, the two columns have the same width, and the text does
   not go into the second column.
