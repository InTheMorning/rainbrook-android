# Mosaic Task 001: The Mosaic Artwork Of An Artist And A Personal Playlist

Owner: musicindex ADR 0021 R-ART-3 item 2 (an artist shows its own image, then a mosaic of the covers of its albums,
then the placeholder) and musicindex ADR 0040 (a playlist with no image shows a mosaic). R-ART-4 gives the shape of
art. The crate function is `entityArtwork` of musicindex-lib 14cc4a2 (`api/src/artwork.rs`).

Source: the orchestrator session, 2026-12-20.

The binding is at musicindex-lib `14cc4a21853c0976fbe5f1cb79e0393777cb9edb` and is already built in
`vendor/musicindex-ffi`. Do not change `vendor/`, `scripts/build-musicindex-ffi.sh` or `AGENTS.md`.

Binding API:

- `entityArtwork(ownImage: String?, covers: List<String?>): EntityArtwork`
- `EntityArtwork.Image(url)`, `EntityArtwork.Mosaic(cells: List<String>)` (always 4 URLs, left to right in each row),
  `EntityArtwork.Placeholder`. The crate cleans each URL, so a cell URL can differ from the input text.

The example is the iPhone app:

- `~/build/xcode/rainbrook/Rainbrook/Core/EntityArtworkInput.swift` gives the inputs of each place and maps each
  cell URL back to its `Cover` with its source (index or private feed).
- `~/build/xcode/rainbrook/Rainbrook/Artwork.swift` (`EntityArtworkView`) draws the mosaic.
- `~/build/xcode/rainbrook/Rainbrook/LibraryView.swift` lines 193 to 197 and 370 to 380 give the Library artist row.
- `~/build/xcode/rainbrook/Rainbrook/BrowserPages.swift` lines 389 to 400 give the two artist pages.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Cover and cover source | reuse | app/src/main/java/org/rainbrook/rainbrook/cover/Cover.kt | `Cover`, `CoverSource` and `coverSide` select the address and the pixel side. |
| Cover loader | reuse | app/src/main/java/org/rainbrook/rainbrook/cover/CoverLoader.kt | The one cover loader with its memory and disk cache. |
| One cover image | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/TrackArtwork.kt | `TrackArtwork` draws one cover through `CoverLoader`. `MarkPlaceholder` is the placeholder. |
| Page header art | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PageHeader.kt | `PageHeaderArtwork` (line 372) gets the mosaic case. |
| Library tile | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LibraryTiles.kt | `LibraryTile` gets the mosaic case for its cover. |
| Entity row | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt | `EntityRow` gets the mosaic case for its art. |
| Private key test | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt | `keyCoverSource(feedGuid)` gives the cover source of a track. |
| Entity artwork input | new | app/src/main/java/org/rainbrook/rainbrook/cover/EntityArtworkInput.kt | Searched `cover/`, `ui/` and musicindex-lib: no Kotlin code calls `entityArtwork` and no code maps a cleaned URL back to its cover source. Port `EntityArtworkInput.swift`. |

## Steps

1. Add `cover/EntityArtworkInput.kt`: a port of `EntityArtworkInput.swift`. It gives a resolved Kotlin value, for
   example `sealed interface EntityCoverArt { Image(cover: Cover), Mosaic(cells: List<Cover?>), Placeholder }`.
   It has the four constructors:
   - `publisherArtist(ownImage, works: PageWorks?)`: the `imageUrl` of `works.listed` then `works.claims`, source index.
   - `namedArtist(images: List<String?>)`: the release images of a name-only artist page, source index.
   - `libraryArtist(row: LibraryArtistRow, releasesById: Map<String, LibraryRelease>)`: own image `row.artworkUrl`,
     then the `artworkUrl` of each release in `row.releaseIds`. The map holds the releases of the group music by
     their id. Find the field of `LibraryRelease` that `releaseIds` names (the iPhone uses `$0.id`). The source is the
     private feed for a private release (`keyCoverSource(feedGuid)`), else the index.
   - `personalPlaylist(playlist: PersonalPlaylist)`: no own image, the `artworkUrl` of each entry track, with
     `keyCoverSource(track.feedGuid)`.
2. Add one composable that draws `EntityCoverArt` in a square of a given size and shape:
   - `Image`: the one cover as now (`TrackArtwork` or the code of the place).
   - `Mosaic`: four quadrants in a 2 x 2 grid, left to right in each row, with no gap. Clip the full square to the
     shape of the place (the art corners of R-ART-4). Each quadrant loads its cover through `CoverLoader` with the
     pixel side of the quadrant (half the edge), not of the full square. A quadrant with no cover shows the entity
     color at low opacity, as `MarkPlaceholder` does. The mosaic has no content description of its own.
   - `Placeholder`: the placeholder of the place as now.
3. Use it in these places. Each place gets the art from the input of step 1:
   - The feed artist page header (`ui/PageScreen.kt` about line 291, `Page.ArtistPublisher`): `publisherArtist` with
     `header.imageUrl` and `view.works`. Keep the circle for an own image. The mosaic uses the art corners.
   - The name-only artist page header (`ui/ArtistNameScreen.kt` about line 64): `namedArtist` with the image URL of
     each release row of the page model (`ArtistNamePageModel`, rows of `RecentFeedRow.imageUrl`).
   - The Library artist row and the Library artist tile (`ui/LibraryRoot.kt` about lines 235 and 239):
     `libraryArtist` with `releasesById` from `LibraryView.releases`.
   - The personal playlist page header (`ui/PersonalPlaylists.kt` about line 194) and the personal playlist row in
     Library Playlists (`ui/PersonalPlaylists.kt` about line 107): `personalPlaylist`. Today they show the cover of the
     first entry. There is no personal playlist tile. Do not add one.
   - Browse and Search artist rows do not change.
4. Tests in `app/src/test/java/org/rainbrook/rainbrook/`:
   - Unit tests of `EntityArtworkInput`: an own image gives `Image` with source index; two release covers give a
     mosaic of 4 cells with the crate sequence A, B, B, A; a private release cover gets `CoverSource.PrivateFeed`;
     no cover gives `Placeholder`.
   - One test for each place of step 3 (feed artist page, name-only artist page, Library artist row, Library artist
     tile, personal playlist page, personal playlist row). Each test proves that the place gets the mosaic from its
     data, for example with a test tag on the mosaic and on its four cells. If a screen is difficult to render, test
     the function that builds the input of that place.

## Acceptance criteria

Mechanical:

1. The six places of step 3 call `entityArtwork` through `EntityArtworkInput`. A test proves each place.
2. The mosaic has four cells in the crate sequence, and each cell has the source of its release. A test proves this.
3. Browse and Search artist rows do not change.
4. `scripts/check.sh` passes. Do not run it. The main session runs it. Run only the tests that you add or change.

Visual (a person checks):

1. A name-only artist tile in Library Artists shows four quadrants in one square with the art corners.
2. A personal playlist with no image shows the mosaic in its header and in its row.

## Rules for the delegate

- Write prose in Simplified Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
- Do not commit. Leave the change in the working tree.
- Use `build/` for temporary files, not `/tmp`.
- If a step needs an architecture decision that this file does not give, stop and report it.
