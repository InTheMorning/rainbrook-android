# Library Select Task 002: The Selection Of Tracks On A Page

Owner: Rainbrook ADR 0044 items 17 to 24 (the selection and the bar). musicindex ADR 0142 R-PAGEHEADER-1 item 3 puts
Select in ⋯. ADR 0013 R-NAV-8 item 3 gives the back action, and ADR 0006 gives the icon source.

Source: a message from the orchestrator session on 2026-12-18. It asks for item 17 on a page as parity work of an
accepted ADR. On 2026-12-18 the orchestrator also selected **Select** in ⋯, as the iPhone and the crate do. Rainbrook
ADR 0044 item 17 names the heading row of **Tracks**. The orchestrator asks the Rainbrook session to correct
that text.

The iPhone code: `Rainbrook/BrowserPages.swift` (`menuAction` case `.select`, the `SelectionBar` of a public page),
`Rainbrook/PersonalPlaylistPage.swift` (`selectionBar`, `removesFromPlaylist`), `Rainbrook/PrivateReleasePage.swift`
(`isLibrary: true`) and `Rainbrook/SelectionBar.swift`.

Status: done on 2026-12-18. The visual check by a person is open.

## Files

- New: the drawable `do_not_disturb_on_default.xml` (Material Symbols "do_not_disturb_on", the minus circle),
  `ui/PageSelection.kt` and `app/src/test/java/org/rainbrook/rainbrook/ui/PageSelectionUiTest.kt`.
- Change: `page/PageHeaderText.kt`, `ui/PageHeader.kt`, `ui/LibrarySelectionBar.kt`, `ui/TrackRows.kt`,
  `ui/FeedPageScreen.kt`, `ui/PageScreen.kt`, `ui/PersonalPlaylists.kt`, `ui/LibraryRoot.kt`,
  `library/LibraryContent.kt`, `library/LibraryRowModel.kt`, `strings.xml`,
  `AGENTS.md`, and the tests of the changed functions.

All paths of `app/src/main/java/` start with `org/rainbrook/rainbrook/`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Selection state | reuse | app/src/main/java/org/rainbrook/rainbrook/library/LibrarySelection.kt | `start`, `toggle`, `toggleAll`, `allSelected` and `end` are the same on a page. |
| Selectable row | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/LibrarySelectionBar.kt | `SelectableRow`, `ItemSelect` and `LocalSelecting` give the circle, the check box semantics and one TalkBack stop. |
| Selection bar | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LibrarySelectionBar.kt | The bar gets an optional **Add to Library** icon and a variant with **Remove from Playlist**, as the iPhone `SelectionBar` has `isLibrary` and `removesFromPlaylist`. |
| Page scaffold | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PageHeader.kt | `PageScaffold` gets a slot for the top bar action in the selection and a slot for a bar at the bottom. |
| Page menu items | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PageHeader.kt | `PageMenuItems` gets `onSelect`. `PageMenu.supported` in `page/PageHeaderText.kt` gets `SELECT`. |
| Release track row | extend | app/src/main/java/org/rainbrook/rainbrook/ui/TrackRows.kt | `ReleaseTrackRow` reads `LocalSelecting`, as `PlaylistTrackRow` does. |
| Library add | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | `add` takes a list of targets and sends them in one runner step. The page becomes optional for `LibraryAddTarget.Tracks`, because `libraryAddItems` takes an optional page. |
| Library removal, downloads | reuse | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | `removeSelection`, `removeSelectedDownloads` and `downloadTracks` take a list and give one pill. |
| Playlist removal | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | `removePlaylistEntry` takes a list of entries and gives one pill with the count, as the iPhone `.removeFromPlaylist` does. |
| Count text | reuse | vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt | `boostCountText` gives "2 tracks". |

## Design

1. `PageMenu.supported` has `SELECT`. ⋯ shows **Select** where the crate gives it: on a release page, a public playlist
   page and a personal playlist page with tracks (`pageActions` of the binding, musicindex-lib
   `api/src/page_header.rs`). The private release page uses the same crate menu, so **Select** is in ⋯ there too.
   Reverse order and Share stay out of ⋯.
2. A tap on **Select** starts the selection. In the selection, the place of ⋯ in the top bar shows **Select all**. When
   each selectable row is selected, it shows **Clear** (items 17 and 18).
3. Each track row shows the circle of `SelectableRow`. A tap on the row changes its selection. A row with no playable
   item (a gray track, `row.item == null`) cannot be selected. In the selection, the state icon, **More** and the drag
   handle of a personal playlist do not show. The TalkBack label is the title of the row, and on a page of many
   releases the title and the artist, joined with ", ".
4. The selection bar is at the bottom of the page, above the mini player. The list has bottom padding of the bar
   height, so the last row stays in view. The bar shows **Done**, the count text "2 tracks", then four icons in this
   sequence (item 19). Each icon always shows and is not available when it does not apply (item 20):
   - **Add to Library** (`add_circle_default`): a selected track is not in the Library and the page can add tracks.
   - **Download** (`download_default`): a selected track can download, by the rule of `LibraryRowModel.canDownload`.
     A track that is not in the Library is added, then downloaded.
   - **Remove Download** (`file_download_off_default`): a selected track has a download.
   - The red icon: **Remove from Library** (`delete_default`) when a selected track is in the Library. On a personal
     playlist page, **Remove from Playlist** (`do_not_disturb_on_default`) when the selection is not empty (item 22).
5. The private release page has no **Add to Library** icon, because each track is in the Library (item 21).
6. Each action ends the selection (item 24). A removal shows one undo pill with the first title and the count.
7. The back action ends the selection (R-NAV-8 item 3). The selection survives a configuration change, as in the
   Library root.

The selection state stays in the app, as the orchestrator accepted for task 001. `rememberPageSelection` in
`ui/PageSelection.kt` keeps the selection of a page and of the Library root through a configuration change.
`LibraryRowModel.addTracks` reads the release page of each track that is not in the Library, so a public playlist
can add and download tracks of many releases.

## Acceptance Criteria

### Mechanical

1. `PageHeaderTextTest` or a new test: `PageMenu.shown` keeps `SELECT` and removes `REVERSE_ORDER` and `SHARE`.
2. `PageSelectionUiTest` on a personal playlist page with two tracks:
   - ⋯ has **Select**. A tap starts the selection, and the top bar shows **Select all**.
   - Each row has a toggleable state and a label with its title. A tap changes the state from off to on.
   - The bar shows "1 track" and the icons with their enabled states. **Remove from Playlist** is enabled.
   - **Remove from Playlist** removes the selected entries, shows one pill with the count, and ends the selection.
3. `PageSelectionUiTest` on a release page or a private release page: a row with no item is not enabled. The private
   release bar has no **Add to Library** icon.
4. A test of `LibraryContent`: `removePlaylistEntry` with two entries gives one pill "Removed 2 tracks", and one undo
   puts the two entries back. `add` with two track targets adds the two tracks.
5. When each row can be selected, a test of criterion 3 fails. The implementer runs this mutation one time and reports
   the result.
6. `scripts/check.sh` passes.

### Visual

The agent shots are in `~/build/musicindex-research/check-apks/library-select-002/`. The script is
`build/emulator/page-select-shot.sh`.

1. A person examines the shots of the selection on a release page and on a personal playlist page on an emulator.

## Open

- Rainbrook ADR 0044 item 17 names the heading row of **Tracks**. musicindex ADR 0142 puts **Select** in ⋯. The
  orchestrator asks the Rainbrook session to correct item 17.
- The new icon meaning "remove from a playlist" gets the Material name `do_not_disturb_on`. It goes to the
  orchestrator (musicindex ADR 0147 R-ASSETS-3 item 6).
- Reverse order is not in this task.
