# Task playlist-tiles-001: Tiles In Playlists, And The Kept View Of Each List

- Status: done
- Date: 2026-12-25
- Owning decisions: Rainbrook ADR 0044 items 10, 13 and 14. ADR 0013 R-NAV-13 items 4 and 5.
- Example: `~/build/xcode/rainbrook/Rainbrook/PlaylistsView.swift`, which gives the view to the three sections.
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

The defect: with **Tiles** selected, the segment **Playlists** shows rows. The app also has one view for the four
lists, and it goes back to **Rows** after a cold start.

Operator choice, open for the operator: the first view of each list stays **Rows** (ADR 0013 R-NAV-13 item 5).
The iPhone starts **Releases** and **Playlists** with **Tiles** (Rainbrook ADR 0044 item 10).

## Work

1. `LibraryState` keeps one `LibraryLayout` for each segment that has a list. `view` gives the layout of the current
   segment. `MenuEntry.View` changes only the layout of the current segment.
2. `LibraryViewStore` keeps the layout of each list in the SharedPreferences file `rainbrook`, with one key for each
   list: `rainbrook.library.view.releases`, `.artists`, `.tracks` and `.playlists`. An unknown value gives **Rows**.
   `AppFrame` reads the store for the first state and writes each change. The segment and **Show** are not in the
   store, because the Library opens on **Releases** after a cold start (R-NAV-13 item 2).
3. In **Tiles**, the sections **Your playlists**, **Curators you follow** and **Public playlists** show two columns
   through `libraryLines`, `LibraryTileRow` and `LibraryTile`. The section headings, **New**, the filter note, the
   empty text and the letter headings of the personal playlists stay in the same places.
4. The tile of a personal playlist shows the art of `EntityArtworkInput.personalPlaylist`, the name, the track count,
   the playlist dot and a lock with "Your playlist · on this phone". Use the existing strings.
5. The tile of a curator or a public playlist shows the data of its `EntityRow`, with the same tap.
6. `EarlyCovers` gets the tile keys and the tile sizes for **Playlists** (ADR 0014 R-COVERVIEW-4).
7. Change `AGENTS.md`: the text of the Library root tells that each list keeps its view and that **Playlists** has
   tiles. Describe only the present.

Do not change the rows of the **Rows** view. Do not add a text.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Screen state | extend | `app/src/main/java/org/rainbrook/rainbrook/library/LibraryModel.kt` | It holds `LibraryState`. |
| Library root | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/LibraryRoot.kt` | It makes the lines and the early covers. |
| Tile | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/LibraryTiles.kt` | It draws a tile and a line of two. |
| Personal playlist row | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/PersonalPlaylists.kt` | The Rows view uses it. |
| View store | new | `app/src/main/java/org/rainbrook/rainbrook/library/LibraryViewStore.kt` | Searched `library/`, `search/SavedFilterStore.kt` and `live/LiveSegmentStore`. No store keeps a list view. |

## Acceptance criteria

Mechanical:

1. A choice of **Tiles** in one segment does not change the layout of a different segment (`LibraryModelTest`).
2. The saved screen state gives the same layouts after a decode, and an invalid state gives the defaults.
3. A new store over the same preferences gives the kept layouts. An unknown value gives **Rows**.
4. In **Tiles**, a Robolectric test finds two personal playlists on one line, and a tap on each tile opens its page.
5. In **Tiles**, a curator and a public playlist have tiles, and the filter note is below the public heading.
6. In **Rows**, the present tests of **Playlists** pass with no change of their meaning.
7. The early cover rows of **Playlists** in **Tiles** use the keys of the tile lines.

Visual, on the emulator:

1. The tiles of **Playlists** have two equal columns, in light and dark, and at the largest text size.
2. After a stop and a new start of the app, **Playlists** shows **Tiles** again.

## Rules for the delegate

- Do not commit. Do not change `../musicindex-lib` or `vendor/`.
- Put each Gradle log in `build/`. Run only the unit tests of the changed classes. The main session runs the gate.
