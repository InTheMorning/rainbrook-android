# Queue Batch Task 001: A Track That Fails Does Not Stop The Batch

- Owner: musicindex ADR 0171 R-QUEUESELECT-2 item 11 and R-QUEUESELECT-3 items 1 and 5.
- Binding: musicindex-lib `5e8a28a`. The pin is in the working tree, and `vendor/musicindex-ffi` is built.
- Status: done, 2026-12-26. The gate passes.

## Goal

**Add to Playlist**, **Add to Library** and **Download** of the queue continue without a track that the batch cannot use.
The binding selects the pages and the tracks. The app has no rule for a private track in the batch.

## Files to read

- `~/.agents/skills/asd-ste100/SKILL.md` for each comment and test message
- `app/src/main/java/org/rainbrook/rainbrook/library/LibraryRowModel.kt`
- `app/src/test/java/org/rainbrook/rainbrook/library/LibraryRowModelTest.kt`
- `LibraryBatchItem`, `libraryBatchPageOpens` and `libraryBatchTracks` in the generated Kotlin binding of `vendor/musicindex-ffi`

## Files to change

`LibraryRowModel.kt`, `LibraryRowModelTest.kt` and, for the new case type of the binding revision, `LibraryCasesTest.kt`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Batch rules | reuse | vendor/musicindex-ffi | `libraryBatchPageOpens` and `libraryBatchTracks`. |
| Page read | reuse | app/src/main/java/org/rainbrook/rainbrook/page/PageModels.kt | `PageModels.read` with `loaded`. |
| Library addition | reuse | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | `LibraryContent.add`. |
| Batch action | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryRowModel.kt | `runBatch`. |

## Steps

1. In `runBatch`, make one `LibraryBatchItem` for each queue item. `kept` is the stored track with the same feed GUID and
   track GUID in `library.views.value.allTracks`, or null. Share the search with `libraryTracks` in one private function.
2. Read a page for each `FeedPageEvent.Open` of `libraryBatchPageOpens`. Give each page to `libraryBatchTracks`, also a
   page with the state `ListState.Failed`.
3. If `tracks` is empty, do nothing. Do not change `playlistSelection` and do not call `library.add`.
4. For a playlist, set `playlistSelection` to `tracks`. For the two other actions, call `library.add` with
   `LibraryAddTarget.Tracks(tracks)`.
5. Show no message for `unused` (ADR 0171 open point 2). Do not change `playlistFailure`.
6. If `trackPage` of `libraryTracks` then has one value in all calls, keep the parameter only when two values remain.
7. Keep `hasNoPage` for its other callers.

## Acceptance criteria

All criteria are mechanical. `LibraryRowModelTest` proves them.

1. The present test of the private track continues to pass.
2. In a batch of three feeds, the second feed gets an HTTP error. The playlist selection has the tracks of the first
   and the third feed.
3. The same batch with **Add to Library** puts the two good tracks in the Library.
4. A batch in which each page fails does not set `playlistSelection` and adds nothing to the Library.
5. `playlistFailure` stays false in each case.

## Checks

Run this command from the repository root:

```bash
env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches \
  'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' \
  ./gradlew --console=plain --project-cache-dir build/gradle-project-cache :app:testDebugUnitTest --tests '*LibraryRowModelTest'
```

- Do not commit. Do not run `scripts/check.sh`. Do not change a different repository.
- Put temporary files of more than 100 MB in `build/`, not in `/tmp`.

## Results

- The tests and the full gate pass. `LibraryCasesTest` also runs the cases of the type `batch` of the binding revision.
- Not examined: a failed batch on the emulator or on a phone.
