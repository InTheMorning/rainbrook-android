# Task addition-pill-002: Pin The Batch That Refreshes A Saved Release

- Status: done (2026-12-28)
- Date: 2026-12-28
- Owning decision: musicindex ADR 0174 R-NOTICE-6 item 7
- Library revision: musicindex-lib `b482d7dff06a93b2c53af594b245b4dd3b37ed16`. Read
  `docs/tasks/addition-pill-task-004.md` of that commit with `git -C ../musicindex-lib show`.
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

## Goal

`AddBatch` now replaces a release that is in the Library, as `AddRelease` does. `UndoAddBatch` puts the earlier release
and the replaced single tracks back. `LibraryContent.addResolved` sends only `AddBatch` for more than one selected item,
so the addition code does not change. Only the node change needs a correction (section "Node change"). The main session
already changed the pin in `scripts/build-musicindex-ffi.sh` and in `AGENTS.md`, and it built the binding. This task
adds the tests that the app does not have.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Library content test | extend | `app/src/test/java/org/rainbrook/rainbrook/library/LibraryContentTest.kt` | It has `withAdditionLibrary` and the undo tests of an addition. |

## Test

Add one test to `LibraryContentTest`. Use `LibraryContent.add` with a release target, so the test goes through
`libraryAddItems` and `addResolved`. Find a present test that makes a `FeedPageView` with tracks and use the same
method. Do not send `AddBatch` to the model directly.

1. The Library has a release. One track of the new content is a single track in the Library before the batch.
2. The page gives the same release with a different title and more tracks. One batch adds this release and one new
   item, so the pill shows.
3. After the batch, the saved release has the new title and the new tracks. The single track is no longer in
   `singleTracks`. The pill count has only the new item.
4. After **Undo**, `releases` and `singleTracks` are equal to the values before the batch, and the new item is not in
   the Library.

If the public API cannot put the release and the new item in one batch, stop and report the calls that you examined.

## Limits

- Do not commit. Change only the test file, and `LibraryContent.kt` for the section "Node change".
  Do not change the pin, `AGENTS.md` or this file.
- Do not run `scripts/check.sh`. Run one Gradle build at a time with this command:
  `env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew :app:testDebugUnitTest --tests '*LibraryContentTest*'`
- Put temporary files in `build/`, not in `/tmp`. Delete them at the end.
- Report the test result, the changed file and each point that you did in a different way.

## Node change

`batchCount` does not count a refreshed release. A download of a saved release can thus have the Library count 0 and a
changed Library. At a node change, `LibraryContent` then keeps the pill, and **Undo** in the new model removes only the
downloads. Rainbrook commit `7fb9d8d` has the correction.

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Library content | extend | `app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt` | It keeps the data of an addition. |

1. Write the test first, and keep its failure output for the report. The batch is a download of a saved release with
   new content (`download = true`), with a `DownloadCenter` as in `DownloadCenterTest`. The pill shows, and
   the Library count is 0. After a node change, the pill leaves, a late `undo` call changes nothing, and the release
   keeps the new content.
2. Add a second test: the same batch with content equal to the saved release. The pill stays at a node change, and
   **Undo** removes the downloads. This test passes before and after the correction.
3. Make `KeptAddition.Batch` a data class with `changedLibrary`. `addResolved` sets it from the two views that
   `runner.send` gives to its second function: `releases` or `singleTracks` is different. At a node change, use this
   value in place of `model.batchCount(...) > 0u`. Correct each use of `KeptAddition.Batch` and the comment.

## Result

- Before the correction, `nodeChangeEndsTheUndoOfADownloadThatRefreshedARelease` failed: `expected null, but
  was:<Pill(number=1, text=Added 3 tracks to downloads, ...)>`. The test does not read the Library count, because
  `LibraryContent` does not give its model to a test.
- The other `batchCount` call, in `addResolved`, stays. It gives the number in the pill text, and a refreshed release
  does not count (R-NOTICE-6 items 3 and 7).
- When each track of a saved release has a download, a further download can refresh the release with a count of 0. No
  pill shows (R-NOTICE-6 item 4), so this refresh has no **Undo**. This comes from the code. No test covers it.
- No check on a device or an emulator was done.
