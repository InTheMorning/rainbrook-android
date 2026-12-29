# Task glyph-004: The Symbols Of The Removals

- Status: done. The gate passed on 2026-12-29. A person did not do the visual check.
- Date: 2026-12-29
- Owning decision: musicindex ADR 0154 R-SLIDEICON-1 and R-SLIDEICON-2
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

Operator choice, 2026-12-29: the symbol of a place with a slash means "out of that place". The base is the symbol that
the app shows for that place.

| Removal | Symbol | Base |
| --- | --- | --- |
| Remove from Playlist | `playlist_off.xml` | Music list, Material `queue_music` |
| Remove from Queue | `queue_off.xml` | Queue button of the player, `format_list_bulleted_default.xml` |
| Remove from Library | `library_off.xml` | Library tab, `library_music_default.xml` |
| Remove Download | `file_download_off_default.xml` | `download_default.xml` |
| Remove from Library of a private release or show | Text only | |
| Delete Playlist, Delete Station | Text only | |

The three new drawables have the slash of the Material Symbol `file_download_off`, so the four symbols agree.

## Files to read

- `app/src/main/java/org/rainbrook/rainbrook/ui/TrackRowSlide.kt`, `TrackRowAction.glyph()`
- `app/src/main/java/org/rainbrook/rainbrook/ui/LibrarySelectionBar.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt`: `EntityStateMenu`, `LibraryItemActions`, `DownloadMenuItems`
- `app/src/main/java/org/rainbrook/rainbrook/ui/TrackRows.kt`: `TrackStateIcon` and the caller of `LibraryItemActions`
- `app/src/main/java/org/rainbrook/rainbrook/ui/PageHeader.kt`: `ReleaseStateButton`, `menuGlyph`
- `app/src/main/java/org/rainbrook/rainbrook/ui/FeedPageScreen.kt`: `UpNextMenuItems`, `TrackActionMenu`
- `app/src/main/java/org/rainbrook/rainbrook/ui/PersonalPlaylists.kt`: the row **Delete Playlist**

## Work

1. Add a file `ui/RemovalSymbol.kt` with an enum `Removal`: `PLAYLIST`, `QUEUE`, `LIBRARY`, `PRIVATE_RELEASE`, `DOWNLOAD`,
   `DELETE_PLAYLIST` and `DELETE_STATION`. One function gives the drawable of a removal, or null for text only. A
   second function gives `LIBRARY` or `PRIVATE_RELEASE` for a `LibraryItem`. A release with a private feed key
   (`keyCoverSource(feedGuid) == CoverSource.PrivateFeed`) is `PRIVATE_RELEASE`. A track is always `LIBRARY`.
2. `TrackRowAction.glyph()` and `LibrarySelectionBar` get each removal drawable from that function. The colors do not
   change. No other file names one of the four removal drawables.
3. The menus of the state icon and of the Library button of a release show the glyph beside each word: Play
   (`play_arrow_default`), Play Next, Add to Queue, Add to Playlist, Download, Remove Download and Remove from Library.
   The drawables come from `TrackRowAction.glyph()` and from the function of item 1. The icon has no accessible name and
   the text color of the menu, as in `TrackActionMenu`. `PRIVATE_RELEASE` has no icon.
4. **Delete Playlist** in ⋯ of a personal playlist has no icon. **Delete Station** does not change.
5. Delete `remove_default.xml` and `delete_default.xml` when no code uses them.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Glyph of an action | extend | app/src/main/java/org/rainbrook/rainbrook/ui/TrackRowSlide.kt | Each track surface reads the drawable from this function. |
| Selection bar | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LibrarySelectionBar.kt | It draws the removals of a selection. |
| Symbol of a removal | new | app/src/main/java/org/rainbrook/rainbrook/ui/RemovalSymbol.kt | Searched app/src/main/java and musicindex-lib. `TrackRowAction.glyph()` has no deletion and no private release. |

## Mechanical criteria

1. `RemovalSymbolTest` checks the drawable or null of each `Removal`, the private release rule, and that the four track
   removals of `TrackRowAction.glyph()` agree with it. The failure message names musicindex ADR 0154 R-SLIDEICON-1.
2. A Compose test proves that `EntityStateMenu` shows an icon beside **Remove from Library** of a public release and none
   for a private release. Extend an existing harness.
3. The gate passes.

## Visual criteria

1. In a slide, in ⋯ and in the selection bar, a person can tell the four symbols apart.
2. Each symbol is the visible opposite of the symbol of its place, in the light and the dark appearance.

## Limits

- Do not commit. Do not run Gradle or `scripts/check.sh`. The main session does that.
- Do not change `AGENTS.md`, a different task file, the drawables that exist or a different repository.
- Do not put a file of more than 100 MB in `/tmp`.
- At the end, report the changed files and each gap.

## Session choices, open for the operator

- The menus of the state icon and of the Library button show a glyph beside each word. Before, they had text only.
- The selection bar keeps the Library symbol when a private release is selected, because the bar has only icon buttons.
- **Remove from Library** of a private track keeps the symbol. Only a private release or show has text only.
