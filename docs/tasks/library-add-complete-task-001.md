# Task library-add-complete-001: Add Only A Complete Release

Date: 2026-12-10. Source: the orchestrator session. This task corrects an open item of
[batch-track-read-001](batch-track-read-task-001.md). musicindex-lib commit `574e15a` (api task 017) gives the rule.
Owners: musicindex ADR 0125 R-API-1 and R-VIEW-1, and musicindex ADR 0117 R-CORE-1. This is a defect correction, so it
has no decision record.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Binding build | extend | scripts/build-musicindex-ffi.sh | The pin moves to `574e15a`. |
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

The check did not open Remove for a saved track on a Failed page. That behavior comes only from the code.
The screenshots are in `/home/citizen/build/musicindex-research/check-apks/rainbrook-android-library-add-shots/`.
The operator must judge the two visual criteria.

Open item, for musicindex-lib: a partial release can go into the Library after failed track requests.

- When the node has no `track_batch` capability, the page reads each track with a single request. In
  `api/src/feed_page.rs`, `response` ends a track after each failure that is not a pause. The row is then not
  pending, the page becomes `Idle` and `can_add_release` is true.
- In the check, 16 of 18 track requests had status 503. The page had no failure text, and the release add was
  available. `library.json` then had `trackCount` 18 and two tracks.
- The app does not correct this, because the rule is in the crate (musicindex ADR 0117 R-CORE-1).
