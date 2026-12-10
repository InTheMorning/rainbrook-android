# Task library-add-complete-001: Add Only A Complete Release

Date: 2026-12-10. Source: the orchestrator session. This task corrects an open item of
[batch-track-read-001](batch-track-read-task-001.md). musicindex-lib commit `574e15a` (api task 017) gives the rule.
Commit `434cd84` (api task 018) makes a page Failed after a failed single track request.
Owners: musicindex ADR 0125 R-API-1 and R-VIEW-1, and musicindex ADR 0117 R-CORE-1. This is a defect correction, so it
has no decision record.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Binding build | extend | scripts/build-musicindex-ffi.sh | The pin moves to `434cd84`. |
| Page screen state | extend | app/src/main/java/org/rainbrook/rainbrook/page/PageScreenState.kt | It gets `canAddRelease` from the binding, and `canAddTrack`. |
| Page screen | extend | app/src/main/java/org/rainbrook/rainbrook/ui/FeedPageScreen.kt | The two add actions use these values. |
| Library case runner | extend | app/src/test/java/org/rainbrook/rainbrook/library/LibraryCasesTest.kt | It reads the two new script keys. |

## Goal

1. The release add button uses `FeedPageView.canAddRelease`. Play continues to use `canPlay`.
2. The track add in the menu of a row is not available on a Failed page, because the binding refuses it there.
   It stays available while the page loads.
3. Remove stays available in each page state.
4. The case runner reads `end_state` and `replace_state_with_idle` of `library-read-add-cases.json`.

`canAddTrack` is one state comparison in Kotlin, because the view of the binding has no field for it.
The binding continues to make the result of each add.

## Acceptance Criteria

Mechanical:

1. `PageScreenState.canAddRelease` is false for a Loading, Paused or Failed page, also when Play is available.
   It is true when the binding gives true.
2. `ListRunnerTest` compares `can_add_release` in each view of `feed-page-cases.json`. These cases include pending rows.
3. `PageScreenState.canAddTrack` is false only for a Failed page.
4. `LibraryCasesTest` passes all the add cases of the pinned revision.
5. The gate passes.

Visual:

1. The disabled Add to Library button is clear in the dark and light themes.
2. The disabled menu item of a row is clear in the dark and light themes.

## Result

The main session made the change and ran the gate. The gate passed with 151 tests and no failures.

The agent did the visual check on an emulator, in the dark and light themes. A scratch copy of the app used a local
test server with the live data. The release was "Disco Swag - The Album".

- Loading page: Play was available. The release add was disabled, and the track add of a loaded row was available.
- Failed page: the server gave 120 entries, and the second group had status 503. The release add and the track add were
  disabled.
- Complete page: the release add was available, and the release went into the Library.
- Failed page with the release in the Library: the In Library button stayed available.
- The crash log had no lines.

The screenshots are in `/home/citizen/build/musicindex-research/check-apks/rainbrook-android-library-add-shots/`.
The operator must judge the two visual criteria.

### Failed Single Track Requests

This check used the pin `434cd84`, the same release and the same two themes. The test server did not give the
`track_batch` capability. It gave status 503 from the third track until the retry.

- The page stopped at the third track and sent no subsequent track request.
- The page had the failure text and Try Again. The pending rows on the screen (tracks 3 to 7) had no
  loading sign. The same rule applies to the other 11 pending rows, which the check did not show.
- The release add was disabled. A tap on it put no release in `library.json`.
- The menu of a saved track had Remove from Library. Remove deleted the track from `library.json`.
  The menu then had a disabled Add to Library item.
- After Try Again, the page sent the third track again and then the other 15 tracks. It did not send the first two again.
- The release add was then available. `library.json` got one release with `trackCount` 18 and 18 tracks.
- The crash log had no lines.

The screenshots are in the subfolder `pin-434cd84` of the folder above.
