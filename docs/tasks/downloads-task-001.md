# Task downloads-001: Download Library Tracks And Play Them With No Network

Date: 2026-12-12. Owner: Rainbrook ADR 0044 items 25 to 33. The items also bind this app. The file is
`~/build/xcode/rainbrook/docs/adr/0044-the-library-holds-items-downloads-and-personal-playlists.md`. The platform part
is [ADR 0010](../adr/0010-downloads-run-in-workmanager-and-the-rules-come-from-the-crate.md) of this app (proposed).

The lib work is musicindex-lib `0158b91` (api task 030) in the binding of `aba1ab4`. The orchestrator sent this task
on 2026-12-12 as parity step 5.

Status: accepted by the orchestrator on 2026-12-12. In progress.

## Goal

1. **Download** adds a release or a track to the Library and downloads each of its tracks that can play.
2. The state icon of a track and a release shows the download states of musicindex ADR 0126 R-LIBRARY-2, with the
   ring and its progress.
3. A tap on the icon of a running download stops it. A tap on **Download failed** starts it again.
4. **Remove Download** deletes the files. **Remove from Library** removes the items and deletes their files. The files
   go only when the undo ends (Rainbrook ADR 0044 item 33).
5. **Download what you add** in Settings › Playback is off by default.
6. A track with a file plays from the file, also with no network.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Download queue, tries and host stop | reuse | /home/citizen/build/musicindex-lib/api/src/download/queue.rs | `DownloadModel.update` gives each start, stop and wake as an effect. |
| Item state, tap, word and color role | reuse | /home/citizen/build/musicindex-lib/api/src/download/item_state.rs | `trackState`, `releaseState`, `libraryItemTap`, `libraryItemWord` and `libraryItemColorRole`. |
| File name rule | reuse | /home/citizen/build/musicindex-lib/api/src/download/file_name.rs | `downloadFileName` and `downloadTrackGuid`. |
| Stored forms of queue.json and pending-deletions.json | reuse | /home/citizen/build/musicindex-lib/api/src/download/stored.rs | The model reads them in `Launch` and gives `SaveQueue` and `SavePendingDeletions`. |
| File before the stream | reuse | /home/citizen/build/musicindex-lib/api/src/download/playback.rs | `playbackSource`. |
| Download model | reuse | /home/citizen/build/musicindex-lib/api/src/download/model.rs | The pending deletions, the match of a result with its task, the progress step and `mayStore`. |
| Download job of a Library track | reuse | /home/citizen/build/musicindex-lib/ffi/src/download.rs | `downloadJob`. |
| Atomic file write | reuse | app/src/main/java/org/rainbrook/rainbrook/library/AtomicFiles.kt | It writes the two JSON files. |
| HTTP client | extend | app/src/main/java/org/rainbrook/rainbrook/library/PrivateFeedHttp.kt | Move the connection setup into one helper that the private feed GET and the worker share. Write no second copy of the setup. |
| Settings store | extend | app/src/main/java/org/rainbrook/rainbrook/player/QueueSettingsStore.kt | The shared preferences `rainbrook` get the setting of `downloadWhatYouAddKey`. |
| State icon | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LibraryStateIcon.kt | It takes the binding `LibraryItemState` and the tap of the lib. |
| Library actions and undo pill | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | A removal sends `MarkForDeletion`. The end of the undo sends `Commit`. **Undo** sends `Keep`. |
| Media item of a queue item | extend | app/src/main/java/org/rainbrook/rainbrook/player/MediaItems.kt | `queueMediaItem` takes the source of `playbackSource`. |
| Download center and worker | new | app/src/main/java/org/rainbrook/rainbrook/download/ | Searched `app/src/main/java` and `~/build/musicindex-lib` on 2026-12-12: the app has no download code, and the lib holds no platform work (R-IO-1). |

## Files

- Read: ADR 0010, Rainbrook ADR 0044 items 25 to 33, musicindex ADR 0126, `ffi/src/download.rs` of musicindex-lib,
  and `Rainbrook/DownloadModel.swift` at Rainbrook `9336a97` as the example.
- New: `download/DownloadCenter.kt`, `download/DownloadWorker.kt`, `download/DownloadFiles.kt` and their tests in
  `app/src/test/java/org/rainbrook/rainbrook/download/`.
- Change: `library/LibraryItemState.kt` (the app state type goes out), `library/LibraryContent.kt`,
  `ui/LibraryStateIcon.kt`, `ui/TrackRows.kt`, `ui/SearchRow.kt`, `ui/FeedPageScreen.kt`, `ui/PageHeader.kt`,
  `ui/PageScreen.kt`, `ui/LibraryRoot.kt`, `ui/SettingsScreens.kt`, `player/MediaItems.kt`, the caller of
  `queueMediaItem`, `res/values/strings.xml`, `AndroidManifest.xml`, `app/build.gradle.kts`,
  `gradle/libs.versions.toml`, `library/PrivateFeedHttp.kt`, and `AGENTS.md`.

## Operator choices

- Orchestrator choice on 2026-12-12: the accessibility label of a state comes from `libraryItemWord`.
  The app strings `library_in`, `library_not_in`, `library_queued`, `library_downloading`, `library_partly`,
  `library_downloaded` and `library_download_failed` go out. Without this choice, the app keeps a copy of the words
  of R-LIBRARY-3. The app has no translation, so no text changes on the screen.
- App session choice: the **Download** and **Remove Download** items go into the menus that have **Add to Library**
  or **Remove from Library** now: the ⋯ menu of a release page, the menu of a track row and the menu of a Search or
  Library row. The orchestrator accepted Download in the ⋯ menu on 2026-12-12.

## Acceptance Criteria

Mechanical, each with a test:

1. The download center gives each lib effect to the platform: a `StartDownload` makes a request and sends
   `TaskStarted`, a `ResumeTask` enqueues it, a `CancelTask` cancels it, a `DeleteFiles` deletes the files and the
   two save effects write the bytes. The test uses a fake task runner and a temporary folder.
2. At the start, the center sends `Launch` with the stored bytes and the GUIDs of the files, then `Recovered` with
   the requests of the tag `download`.
3. The worker gives `Stored` for a 200 answer and stores the file only after `mayStore`. It gives `Failed` with the
   status and the `Retry-After` value for a 429 answer, and deletes the temporary file. A local test server gives the
   answers.
4. An audio URL that is not HTTP or HTTPS gives `TaskStarted` and a failed `Completed` with no request.
5. A queue item with a file gets a `file:` URI. A queue item with no file gets its audio URL.
6. A removal sends `MarkForDeletion`, **Undo** sends `Keep`, and the end of the undo sends `Commit`.
7. **Download what you add** reads `false` when no value is stored.
8. The constraint of a request is `NetworkType.UNMETERED` when Data Saver is on, and `NetworkType.CONNECTED` in the
   other cases (ADR 0010 R-DOWNLOAD-2 item 3).
9. When the system stops the worker, the center sends `Completed` with a failure (R-DOWNLOAD-2 item 6).
10. The tap of each state goes to the action that `libraryItemTap` gives.
11. The gate passes.

Visual, by the main session on the emulator first, and then by the operator, in Light and Dark:

1. A track that downloads shows the ring with its progress in its row and in the release page header.
2. A tap on the ring stops the download. The row shows **In Library**.
3. A download that fails shows **Download failed** in the warning color. A tap on it starts the download again.
4. With the emulator network off, a downloaded track plays from its file.
5. A release with some files shows the partly downloaded state with its count.
