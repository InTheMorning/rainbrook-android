# Page Downloads Task 001: The Download Entries Of A Page Menu

Owner: musicindex ADR 0153 R-GROUPDL-1 to R-GROUPDL-4 (musicindex commit a1ee175). The crate rules are in
`~/build/musicindex-lib/docs/tasks/api-task-068.md`. The words and the rule of no confirmation are open for the
operator. The app shows the words of the crate, so a change of a word needs no app change.

Source: the orchestrator session, 2026-12-20.

The binding is at musicindex-lib `c6a4f62e050ae2f11887a17bf1c6038d63f83f95` and is already built in
`vendor/musicindex-ffi`. Do not change `vendor/`, `scripts/build-musicindex-ffi.sh` or `AGENTS.md`.

Binding API:

- `pageActions(kind, canPlay, hasFunding, trackCount, downloads: PageDownloads? = null): PageActions`
- `PageDownloads(complete: Boolean, states: List<LibraryItemState?>)`
- `PageActions.downloadWord: String?` and `PageActions.removeDownloadsWord: String?`
- `PageMenuItem.REMOVE_DOWNLOADS` is new.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Item state of a track | reuse | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | `itemState(LibraryItem.Track(...))` gives the `LibraryItemState` of each track. |
| Download removal with the undo pill | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | The private `removeDownloads(guids, title, count)` shows the pill of musicindex ADR 0139. Add one public function for the tracks of a page. |
| Download revision | reuse | app/src/main/java/org/rainbrook/rainbrook/download/DownloadCenter.kt | `revision` is a StateFlow that changes at each download change. |
| Page menu items | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PageHeader.kt | `PageMenuItems` draws ⋯. It gets the two crate words and the remove action. |
| Shown menu items | extend | app/src/main/java/org/rainbrook/rainbrook/page/PageHeaderText.kt | `PageMenu.supported` gets `REMOVE_DOWNLOADS`. |

## Steps

1. In `LibraryContent`, add a function that gives `PageDownloads` for a list of tracks of a page, for example
   `pageDownloads(tracks: List<LibraryItem.Track>, complete: Boolean): PageDownloads?`.
   - Each state comes from `itemState`. If the download center is not ready, give `null` for each state (the crate then
     keeps both entries).
   - `complete` is true only when the page has read each of its tracks.
2. In `LibraryContent`, add a public function that removes the downloads of the tracks of a page, for example
   `removePageDownloads(trackGuids: List<String>, title: String)`. It keeps only the guids with a download
   (`hasDownload`), as `removeSelectedDownloads` does. It uses the private `removeDownloads`, so it shows one undo pill
   with the count of the removed tracks. It asks for no confirmation.
3. Give the downloads to each call of `pageActions` for a page with tracks. Compute the value again when the download
   revision or the Library view changes (collect `downloads.revision` and `views`, or use an existing state that
   changes with them).
   - `ui/PageScreen.kt`: the release page (about line 108) and the private release page (about line 185).
   - `ui/PersonalPlaylists.kt` line 163: the personal playlist.
   - `ui/FeedPageScreen.kt`: the public release page and the public playlist page. They use `state.menu` of the
     `FeedPage` view, which has no downloads. Call `pageActions` with the states of `state.rows` and use its menu.
     `complete` is true only when each row has its item (`it.item != null`) and the page has all tracks.
     Keep the other arguments the same as the view gives (kind, can play, funding, track count).
   - `ui/ArtistNameScreen.kt` (artist page) has no tracks. Do not change it.
4. In `PageMenuItems` (`ui/PageHeader.kt`), add the parameters `downloadWord: String?` and `removeDownloadsWord: String?`
   and `onRemoveDownloads: (() -> Unit)?`.
   - `DOWNLOAD` shows `downloadWord` (fall back to `R.string.download` only when the word is null).
   - `REMOVE_DOWNLOADS` shows `removeDownloadsWord` and calls `onRemoveDownloads`. It shows only when
     `onRemoveDownloads` is not null.
   - Each page gives its remove action with the track guids of the page.
   - On the public playlist page, keep the current Download behavior. Give Remove Downloads.
5. Add `PageMenuItem.REMOVE_DOWNLOADS` to `PageMenu.supported` in `page/PageHeaderText.kt`. Handle the new enum value
   in each Kotlin `when` that needs it.
6. Tests in `app/src/test/java/org/rainbrook/rainbrook/`:
   - One test for each place that calls `pageActions` with downloads: the release page, the private release page, the
     personal playlist page and the feed page (public release and public playlist). Each test gives a set of states
     and proves the menu items and the words. Example: two `Downloaded` and one `InLibrary` give "Download All" and
     "Remove All Downloads". Each `Downloaded` gives only "Remove All Downloads".
     If a screen is difficult to render, extract the code that builds `PageDownloads` and calls `pageActions` into one
     internal function for each page, and test that function.
   - One test proves that the remove action of a page removes the downloads of each downloaded track and shows one
     undo pill with the count. Read the existing tests of `removeSelectedDownloads` first.
   - Update the existing tests that call `pageActions` (`PageSelectionUiTest`, `PageQueueTest`, `PageScreenStateTest`,
     `PageHeaderTextTest`) only if they do not compile.

## Acceptance criteria

Mechanical:

1. Each page with tracks calls `pageActions` with `PageDownloads` from the track states. A test proves this for each
   call place.
2. `PageMenuItems` shows `downloadWord` for Download and `removeDownloadsWord` for Remove Downloads. A test proves the
   two words.
3. The remove action removes the downloads of the page tracks and shows one undo pill. No confirmation dialog. A test
   proves this.
4. `scripts/check.sh` passes. Do not run it. The main session runs it.

Visual (a person checks):

1. On a partly downloaded release, ⋯ shows "Download All" and "Remove All Downloads".

## Rules for the delegate

- Write prose in Simplified Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
- Do not commit. Leave the change in the working tree.
- Use `build/` for temporary files, not `/tmp`.
