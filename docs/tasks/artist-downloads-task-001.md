# Artist Downloads Task 001: Download All On An Artist Page And The Undo Word Of A Pill

Owner: musicindex ADR 0153 R-GROUPDL-1 item 7 and R-GROUPDL-3 item 3, at musicindex `5cae4bb`. The lib side is
musicindex-lib `dcc8248` (`docs/tasks/api-task-071.md` in `~/build/musicindex-lib`). Read that task file first.

Source: the orchestrator session, 2026-12-20, operator answers of 2026-12-20.

The binding is already built at `dcc8248` in `vendor/musicindex-ffi`. Do not run `scripts/build-musicindex-ffi.sh`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Page menu items | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/PageHeader.kt | `PageMenuItems` already shows Download and Remove Downloads with the crate words. |
| Page downloads | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | `pageDownloads` gives the states. `removePageDownloads` gets the removal kind. |
| Publisher artist page | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PageScreen.kt | `PublisherPageScreen` calls `pageActions` with the downloads of the listed releases. |
| Name-only artist page | extend | app/src/main/java/org/rainbrook/rainbrook/ui/ArtistNameScreen.kt | It calls `pageActions(PageKind.ARTIST, ...)` with a release count as the track count. |
| Release and playlist pages | extend | app/src/main/java/org/rainbrook/rainbrook/ui/FeedPageScreen.kt | Remove All Downloads sends the new removal kind. |
| Undo pill | extend | app/src/main/java/org/rainbrook/rainbrook/ui/UndoPill.kt | The button shows `Pill.undoWord`. |

## Steps

1. The undo pill: the button of `UndoPill.kt` shows `pill.undoWord` in place of `stringResource(R.string.undo)`.
   An undo pill always has an `undoWord`. Keep the string resource only if another place uses it. A pill with an
   empty `text` shows only the button, with no empty text line.
2. `LibraryContent.removePageDownloads(trackGuids, title, all: Boolean)`: when `all` is true, the removal is
   `Removal(RemovedItem.ALL_DOWNLOADS, title, count)`. When it is false, the removal stays `RemovedItem.DOWNLOAD`.
   The callers give `all = trackCount != 1u`, where `trackCount` is the track count that they give to `pageActions`.
   So **Remove All Downloads** sends `ALL_DOWNLOADS` on each page, and **Remove Download** of a page with one track
   keeps the pill of today. Each other removal of a download (a row, a selection) does not change.
3. The publisher artist page (`PublisherPageScreen` for `Page.ArtistPublisher`) and the name-only artist page
   (`ArtistNameScreen`): call `pageActions(PageKind.ARTIST, canPlay, hasFunding, trackCount, downloads)` in the app.
   - For each listed release (`works.listed` on the publisher page, `view.rows` on the name-only page), find the
     release in the Library by its feed GUID (`library.tracks(LibraryItem.Release(...))` or the Library view).
   - `trackCount` is the sum of the track counts of the listed releases that are in the Library with their tracks.
   - `downloads = library.pageDownloads(tracks, complete)`. `complete` is true only when each listed release is in
     the Library with its full track list and the list has no more pages. Else `complete` is false, and the crate
     then gives the two entries (R-GROUPDL-2).
   - Keep the other entries of the menu, the Play and the Up Next entries as they are. The publisher page keeps its
     funding links. Use the menu of this call in place of `header.actions.menu` for the artist page only. A curator
     page does not change.
4. **Download All** on an artist page: read the items of the listed releases with the same function as Play
   (`playItems`), then download each track. Use the same download path as the public playlist page in
   `FeedPageScreen.kt` (`rowModel.download(LibraryItem.Track(...))` for each item), or `library.add(Tracks,
   download = true)` if that path needs a row model that the artist page does not have. Show the same progress as
   Play while the read runs.
5. **Remove All Downloads** on an artist page: `library.removePageDownloads(guids, title, all = trackCount != 1u)`,
   with the track GUIDs of the listed releases in the Library. The title is the artist name.
6. Tests in `app/src/test/java/org/rainbrook/rainbrook/` (read `ui/SemanticsHarness.kt` and the tests of
   `PageMenuItems` and of the undo pill first):
   - The artist page menu (ADR 0153): with two listed releases in the Library, some tracks downloaded and some not,
     the menu shows **Download All** and **Remove All Downloads**. With each track downloaded, it shows only
     **Remove All Downloads**. With a listed release that is not in the Library, it shows the two entries.
   - `removePageDownloads` with `all = true` gives a pill with the empty text and the button word
     "Undo remove all". With `all = false` and one track, the pill keeps the text of today and the word "Undo".
   - The undo pill shows the `undoWord` of the pill on its button.

## Rules

- Do not change the crate, the binding or `vendor/`.
- Write each comment in Simplified Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
- Do not commit. The main session reads the diff, runs the gate and commits.
- `/tmp` is a RAM disk. Use `build/` for temporary files.

## Checks

- `./gradlew testDebugUnitTest` passes.

## Acceptance

Mechanical:

1. The artist page menu test passes for the three cases of step 6.
2. The pill tests find "Undo remove all" with the empty text, and "Undo" for one track.

Visual, for the operator (open until a person looks):

1. The ⋯ menu of an artist page shows **Download All** and **Remove All Downloads** (ADR 0153 visual step 4).
2. After **Remove All Downloads**, the pill shows only the button "Undo remove all" (ADR 0153 visual step 5).
3. A partly downloaded release shows the count below the header ring (already in commit dbe535f).
