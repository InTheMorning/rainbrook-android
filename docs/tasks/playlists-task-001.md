# Task playlists-001: Personal Playlists From The Crate

Date: 2026-12-11. Source: the orchestrator session, parity step 3, work items 1, 3 and 4 (the playlist part).

Owners: [ADR 0009](../adr/0009-personal-playlists-and-private-feeds-come-from-the-crate.md) R-PLAYLIST-1 to
R-PLAYLIST-4. Rainbrook ADR 0044 (`~/build/xcode/rainbrook/docs/adr/0044-the-library-holds-items-downloads-and-personal-playlists.md`).
musicindex ADR 0117 R-CORE-1: write no Kotlin rule that the crate owns. musicindex ADR 0121 R-IO-1 and R-IO-2: the
app reads and writes the file, and gives each identifier and the time.

The main session moved the pin to musicindex-lib `bd7c753` (api task 028). Read
`~/build/musicindex-lib/docs/tasks/api-task-028.md`, sections Result and Review.

The example is the iPhone app at `~/build/xcode/rainbrook/Rainbrook`: `PlaylistsView.swift`,
`PersonalPlaylistPage.swift`, `PlaylistSheets.swift`, `PersonalPlaylistsModel.swift`, `UndoCenter.swift` (line 82),
and the **Add to Playlist…** calls in `LibraryView.swift` (about line 133) and `BrowserPages.swift` (about line 496).

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Library owner | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | It owns the `LibraryModel`, the `PillModel` and the kept views of an undo. Add the `PlaylistsModel` and the playlist snapshot of an undo. |
| Library files | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryFiles.kt | Add the read and the atomic write of `playlists.json`. |
| Atomic file write | reuse | app/src/main/java/org/rainbrook/rainbrook/library/AtomicFiles.kt | The same atomic write as `library.json`. |
| Library root | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LibraryRoot.kt | The **Playlists** segment uses `playlistsSections`. Delete the Kotlin section filter. |
| Navigation pages | extend | app/src/main/java/org/rainbrook/rainbrook/navigation/NavState.kt | Add a page for a personal playlist, with its save and restore. |
| Page screen | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PageScreen.kt | The **New Playlist** page gets its form. The personal playlist page gets its content. |
| Page menus | extend | app/src/main/java/org/rainbrook/rainbrook/ui/FeedPageScreen.kt | Add **Add to Playlist…** after **Add to Queue** in `LibraryTrackMenu` and the page menus. |
| Row menus | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt | Add **Add to Playlist…** after **Add to Queue** in the shared row menu. |
| Build script of the binding | extend | scripts/build-musicindex-ffi.sh | Copy the two iPhone fixture files into `vendor/musicindex-ffi/cases/`. |
| Test case paths | extend | app/build.gradle.kts | Give the fixture paths to the JVM tests, as for `iphone-queue.json`. |

## Goal

1. **Playlists** of the Library shows the sections and rows of `playlistsSections`. **Your playlists** shows the
   personal playlists.
2. The listener makes a playlist, adds tracks from the Library and from a page, reorders, removes with **Undo**, and
   deletes with **Undo**.
3. The app stores `playlists.json` from `SavePlaylists`.

## Design

### The model

- `LibraryContent` owns one `PlaylistsModel`. At start it sends `PlaylistsEvent.Load` with the bytes of
  `playlists.json`, or null when the file is missing. Load on the same thread and at the same time as
  `library.json`.
- One function sends an event: it takes the snapshot, calls `update`, writes each `SavePlaylists` effect through
  `LibraryFiles`, and publishes the new `view()` and `snapshot()` as Compose state. If a write fails, send `Load`
  with the stored bytes again and show "The playlists could not be saved. Try again." as the iPhone does
  (`PersonalPlaylistsModel.swift` line 60). Catch `LibraryBindingException` of `update` the same way.
- Identifiers: `UUID.randomUUID().toString()` for a new playlist and for each new entry. Time:
  `System.currentTimeMillis().toULong()` for `Create`.
- An entry holds a `LibraryTrack`. Make it from the Library track, or from a page row with the same function that
  the Library add of a page uses now. Do not write a new Kotlin conversion if the binding or the existing code has
  one. If no conversion exists for a page row, stop and report.

### The sections

- Replace the `LibrarySegment.Playlists` branch of `LibraryRoot.kt`. Call
  `playlistsSections(snapshot, libraryView, sort)` with the sort of the Library. For each section in `sections`,
  show the heading `playlistsSectionTitle(section)`. **Your playlists** has **New** at the end of its heading, as now.
- `YOURS` shows `personal`. Each row shows the cover of the first entry, the name, the entry count and
  "Your playlist · on this phone", with the lock icon (ADR 0004 R-NAV-13 item 7). When `personal` is empty, show
  "Make a playlist with + New." as the iPhone does.
- `CURATORS` shows `curators`, and `PUBLIC_LIST` shows `publicRows`, with the row form of now.
- Delete the local enum `PlaylistSection` and the `FollowKind` filter if no other code uses them.

### The pages

- **New Playlist** page: the field **Name**, and **Create**. **Create** is disabled while the trimmed name is empty
  (the iPhone sheet). It sends `Create` with the entries that the page got (empty from **New**), then goes back.
- **Add to Playlist…**: a `ModalBottomSheet` with **New Playlist** and one row for each personal playlist. A tap on a
  playlist sends `Add` with new entry identifiers, closes the sheet and shows the short pill of the binding if the
  `PillModel` has a text for it. **New Playlist** opens the **New Playlist** page with the selected tracks.
- Personal playlist page: a new `Page.PersonalPlaylist(id, name)` with its save and restore in `NavState`. It shows
  the entries in sequence. Each row has the drag handle and a menu with **Play**, **Play Next**, **Add to Queue**,
  **Move Up**, **Move Down** and **Remove from Playlist**. The top bar menu has **Delete Playlist**. A drag sends
  `Move(playlistId, listOf(from), to)`, with the indexes as in the iPhone page (`PersonalPlaylistPage.swift` line 146).
  When the playlist is gone, the page shows "This playlist was deleted."
- **Play** on the page plays the entries from that row, with the queue path that the Library tracks use now.

### Undo

- A removal and a deletion take the snapshot before the change. The pill shows the removal text of the `PillModel`.
  **Undo** sends the snapshot to `restore` and writes its effects. Extend the kept state of `LibraryContent` for this.
  Use the existing `PillModel` events. Do not write a second pill.

## Files

- Read: the files of the Base components table, the Swift files above, and the binding
  `vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt` (search for `PlaylistsModel`,
  `PlaylistsEvent`, `PlaylistsEffect`, `playlistsSections`, `PlaylistsSectionsView` and `PersonalPlaylist`).
- Change: the files of the Base components table, `app/src/main/res/values/strings.xml`, new test files and new UI
  files when a file gets too long.
- Do not change `AGENTS.md`, `docs/adr/` or `docs/README.md`. The main session changes them.
- Do not touch the private feed code. A second task does it.

## Checks

Mechanical:

1. `PlaylistsFilesTest`: `iphone-playlists-current.json` of the vendored cases goes through `Load`, then `Add` of
   one entry. The JSON value of the `SavePlaylists` bytes, with the new entry removed, equals the JSON value of the
   fixture. Compare with `org.json` values, not with bytes.
2. A test: `Remove` then `restore(snapshot)` gives the view from before the removal, and a `SavePlaylists` effect.
3. `LibraryFiles` test: the playlist write and read give the same bytes.
4. `git grep -n "FollowKind.CURATOR }" app/src/main` gives no line.
5. `env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 1500 scripts/check.sh` exits 0.
   If `scripts/check.sh` does not build the binding again after you change `scripts/build-musicindex-ffi.sh`, run
   that script first.

Visual, for a person with an Android phone or the emulator:

1. **Your playlists** with a personal playlist row, its lock icon and its note.
2. A playlist page, and a reorder with the drag handle and with **Move Up**.
3. A removal from a playlist, and **Undo** in the pill.
4. **Add to Playlist…** from a Library track.

## Rules For The Delegate

- Write prose in Simplified Technical English. Read `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- Read `/home/citizen/.agents/skills/drunk-user-design/SKILL.md` before the screen work.
- Do not commit. Leave the change in the working tree and report it.
- Do not make an architecture decision. If the design does not fit the code, stop and report.
- Write the result below: what changed, the checks and their output, each new shown word, and each difference from
  the iPhone.

## Result

Implemented the personal playlist flow through the Kotlin binding.

Extended components:

- `LibraryContent` owns `PlaylistsModel`, its view, its snapshot, and the playlist state for the existing undo pill.
- `LibraryFiles` reads and writes `playlists.json` through `AtomicFiles`.
- `LibraryRoot` shows the sections, titles, rows, and sort sequence from `playlistsSections`.
- `NavState` saves and restores `Page.PersonalPlaylist`.
- `PageScreen` opens the name form. `AppFrame` opens the personal playlist page and the playlist picker.
- The page menus and shared row menus have **Add to Playlist…** after **Add to Queue**.
- `LibraryRowModel` uses `PageModels.readRelease` and `libraryAddTracks` for page tracks. It shows request progress and failure.
- The binding build script copies `iphone-playlists-current.json` and `iphone-library-private.json`.
- The Gradle test configuration supplies the two fixture paths.

New components:

- `ui/PersonalPlaylists.kt` contains the name form, playlist picker, personal row, and personal playlist page.
- `drawable/lock_default.xml` supplies the lock icon.
- `PlaylistsFilesTest` checks the iPhone JSON value, snapshot restoration, and unchanged file bytes.

The code reuses `AtomicFiles`, `PillModel`, `EntityRowContent`, `CoverLoader`, the queue callbacks, and the binding track conversion.
The component search also examined `PageModels`, `LibraryRowModel`, `PageQueue`, `PlaybackCenter`, and the drag handle of `UpNextSheet`.
The app sends playlist changes on the Library event dispatcher. A save failure reloads the stored bytes and shows the required error.

New shown text:

- "Name" and "Create".
- "Add to Playlist…", "Delete Playlist", and "Remove from Playlist".
- "Make a playlist with + New." and "This playlist was deleted."
- "Your playlist · on this phone".
- The track count uses "1 track" or "N tracks".
- "The playlists could not be saved. Try again."

Section titles come from `playlistsSectionTitle`. **Move up**, **Move down**, and **Reorder** reuse the existing strings.
The glossary at `~/build/musicindex/docs/glossary.md` covers the playlist actions, track count, and phone wording.
These changes introduce no new word for feed data or value data.

Differences from the iPhone:

- **New Playlist** opens a navigation page. **Add to Playlist…** opens an Android bottom sheet.
- Personal playlist rows say "on this phone".
- Deletion keeps the page open with "This playlist was deleted." **Undo** restores its content on that page.
- A long press on the drag handle starts a move. The row menu also has **Move up** and **Move down**.
- The page has no selection mode or download actions. This task does not include these actions.

Visual checks remain open for a person. The test emulator ended before the screen checks completed.
No visual result is claimed.

Checks:

- The last gate command exited 0: `env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 1500 scripts/check.sh`.
- Gate output: `BUILD SUCCESSFUL in 51s` and `==> All checks passed`.
- The test reports contain 227 tests, with no failures, errors, or skipped tests.
- The tests compare the iPhone JSON value and file bytes. They check restoration after removal and deletion, and navigation restoration.
- The Library owner tests check playlist undo, invalid track recovery, and a disk write error.
- The section filter search gave no line: `git grep -n "FollowKind.CURATOR }" app/src/main`.
- `git diff --check` passed.
- `check_base_components.py docs/tasks/playlists-task-001.md` exited 0.
- The STE checker ran on this task and the added strings. It reported existing prose, technical terms, and required button labels.
  Confirmed defects in the added prose were corrected. No full standard compliance is claimed.
- Earlier runs found an incorrect fixture path, duplicate move strings, and unused section strings. These defects were corrected.

No commit was made. No Git metadata was changed. No documentation folder was created, and no documentation file was moved.
