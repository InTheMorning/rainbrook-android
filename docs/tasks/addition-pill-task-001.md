# Task addition-pill-001: Undo For An Addition Of More Than One Item

- Status: done (2026-12-28)
- Date: 2026-12-28
- Owning decision: musicindex ADR 0174 R-NOTICE-2, R-NOTICE-4 and R-NOTICE-6, and ADR 0172 R-PUSH-11 item 4
- Library revision: musicindex-lib `71b2a3946e2c87dba4acc56bde505560e95efbe2`. Its commits `fbc7e00`, `6845230` and
  `71b2a39` have the new names.
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`. Read `~/.agents/skills/drunk-user-design/SKILL.md` first.

## Goal

An action that adds more than one item shows one pill with **Undo**. **Undo** takes back only what the action added.
A bell shows no undo pill.

## Base components

| Component | Status | Location | Reason |
|---|---|---|---|
| Pill, kept removal and undo | extend | `app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt` | It owns `PillModel`, the timer and the kept data. |
| Download center | extend | `app/src/main/java/org/rainbrook/rainbrook/download/DownloadCenter.kt` | It sends each event to `DownloadModel`. |
| Row and page actions | extend | `app/src/main/java/org/rainbrook/rainbrook/library/LibraryRowModel.kt` | It reads the pages and adds the tracks. |
| Queue events | extend | `app/src/main/java/org/rainbrook/rainbrook/player/PlaybackCenter.kt` | It gives a new ID to each queue item. |
| Pill rules, texts and batch undo | reuse | `scripts/build-musicindex-ffi.sh` | The pinned binding has `PillModel`, `LibraryModel`, `DownloadModel` and `PlaybackQueue`. |

## Work

### 1. The pin

Set `lib_revision` in `scripts/build-musicindex-ffi.sh` to the revision above and run the script. Read the generated
Kotlin file for the exact names. Do not edit the generated file.

### 2. The ends of an undo

`PillModel.update` gives a list of `UndoEnd` values. `LibraryContent.updatePill` handles each value of the list:

- `PutBack` of a removal: the present work for `kept`, `pendingDownloads` and `stoppedDownloads`.
- `Discard` of a removal: the present end of the removal undo, with `Commit`.
- `PutBack` of an addition: the undo of the addition (section 5). It does not change `kept`, `pendingDownloads` or
  `stoppedDownloads`, because a removal undo can be pending at the same time (R-NOTICE-6 item 11).
- `KeepAddition`: the app removes its kept addition and does nothing more.

Keep the addition in its own field, with its undo number. Select the applicable work by the undo number, not by the
sequence of the calls. `Commit` has no effect in the lib when its tracks have no pending deletion, so the app needs no
check for that.

### 3. One item and more than one item

- One selected item keeps its present events, `LibraryEvent.Add` and `DownloadEvent.Enqueue`, and shows no pill
  (R-NOTICE-2 item 1). One release in **Add to Library** is one item.
- For more than one selected item, the app sends `LibraryEvent.AddBatch`, then `DownloadEvent.EnqueueBatch`, then
  `PillEvent.Added`, each with the same undo number.
- Send `EnqueueBatch` also when the action has no download, with an empty list. The lib then knows the batch.
- `Addition.selected` is the number of items that the person selected. A track in the Library, a track with a download
  and a track that the app could not read also count.
- `Addition.added` is the count of the lib: `LibraryModel.batchCount` for **Add to Library** and
  `DownloadModel.batchCount` for a download. Read it after the events.
- An automatic download after **Add to Library** (the setting **Auto-download**) goes into the same batch. The pill
  keeps the text of the Library.
- An addition with no action of the person shows no pill (R-NOTICE-6 item 14).

### 4. The actions

Each action below gives one batch and one pill. Do not call the action for each track in a loop.

- **Download** in ⋯ of each page with tracks. The pages are the release, show, playlist, private and artist pages, and
  the name-only artist page. The tracks of the page are the selected items.
  `ArtistNameScreen.kt`, `PageScreen.kt` and `FeedPageScreen.kt` have a loop on `rowModel.download` now.
- **Download** of a release from its row, also when the release is in the Library.
- **Add to Library** and **Download** of a page selection and of a Library selection. The Library selection of releases
  or artists downloads tracks, so an item is a track.
- **Add to Library** and **Download** of the queue selection (`LibraryRowModel.runBatch`).
- **Add to Playlist** for more than one track. The undo sends `PlaylistsEvent.Remove` with the new entry IDs only.
- A new playlist with more than one track from the same sheet. **Undo** removes the entries, and the playlist stays.
- **Play Next** and **Add to Queue**. Send `PillEvent.Added` with `AddedTo.UpNext` for one track also. The lib then
  gives the short pill. The undo sends `QueueEvent.RemoveAdded` with the new queue IDs. For the queue selection, the
  IDs are in `QueueResult.Copied`.

Give `EnqueueBatch` and `Enqueue` all the tracks of the action. Do not remove a track for which `canDownload` is false.
The lib starts no second job for it, and the undo of an earlier batch needs the request (R-NOTICE-6 item 9).
`canDownload` continues to control only if the action is active.

`DownloadCenter.send` applies `playableCandidates` to the jobs of `Enqueue`. Apply the same function to the jobs of
`EnqueueBatch`.

### 5. The undo of an addition

For the Library and the downloads, do these steps in this sequence:

1. Read `DownloadModel.laterDownloads(undo)`.
2. Read `LibraryModel.batchKept(undo, laterDownloads)`.
3. Send `LibraryEvent.UndoAddBatch(undo, laterDownloads)`.
4. Send `DownloadEvent.UndoEnqueueBatch(undo, keep, nowMs)` with the result of step 2.

The undo of an addition shows no new pill (R-NOTICE-6 item 12).

### 6. The bell

Remove `keptBell`, `bellChanged`, `bellOff`, `PushCenter.undoBell` and the parameters that carry them. A change of a
bell shows no pill. The message "Notifications are not ready" stays (task live-push-006).

### 7. The tests

Correct each test that uses a removed name. Delete a test that proves only the bell pill. Do not weaken a different
test.

## Do Not Change

`AGENTS.md`, `docs/adr/`, `docs/README.md` and the texts of the strings. The main session changes these documents.
Do not commit. The gate `scripts/check.sh` runs in the main session. Use no emulator.

## Acceptance

Mechanical, with a unit test for each item:

1. A download of 12 tracks, 11 of which have a download, sends all 12 jobs in one `EnqueueBatch`. The pill text gives
   one track.
2. The undo of an earlier download batch keeps a track that a later batch requested again.
3. A download of a track with a pending deletion keeps its file after the end of the removal undo.
4. The undo of **Add to Library** removes only the added tracks and stops their automatic downloads.
5. One selected track and one selected release show no pill.
6. An action that added nothing shows no pill.
7. The undo of **Add to Playlist** keeps an earlier entry of the same track. The undo of a new playlist keeps the
   playlist.
8. The undo of **Add to Queue** removes only the added rows. One track gives the short pill with no **Undo**.
9. A removal undo stays pending while an addition pill shows, and its **Undo** then puts back the removed item. After
   the undo of the addition, the files of the removal are not deleted before the removal undo ends.
10. The app sends `EnqueueBatch` with playable candidates only.
11. A bell that changes to on or to off gives no pill.
12. When the app goes to the background, the addition pill leaves and its items stay.

Visual, for the operator:

1. The addition pill has the form and the position of the undo pill, and it does not cut its text.

## Checks

Use one Gradle build at a time:

```bash
env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew :app:testDebugUnitTest --tests '*LibraryContentTest*' --tests '*DownloadLibraryTest*' --tests '*PillCasesTest*'
```

Report the result of each acceptance item, and each item that you did not prove.
Do not put a file of more than 100 MB in `/tmp`. Stop the Gradle daemon that you started, and delete your temporary
files.

## Result

- A page download is one batch. A track that the app cannot read does not stop the other tracks, and its row shows the
  failure (`LibraryRowModel.downloadTracks`).
- When the node changes, the pill of a Library batch leaves and its items stay. The new model has no record of the
  batch.
- Visual criterion 1 is open. `UndoPillTest` proves that the pill does not cut a playlist name at 360 dp.
