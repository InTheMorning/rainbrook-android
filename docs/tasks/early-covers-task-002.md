# Task early-covers-002: Correct Three Points Of The Early Cover Loads

- Status: done on 2026-12-24
- Date: 2026-12-24
- Owning decision: [ADR 0014](../adr/0014-covers-stay-visible-and-animated-covers-move.md) R-COVERVIEW-4, and musicindex
  ADR 0161 R-COVER-11 item 11
- Example: Rainbrook `ff962a4` (`~/build/xcode/rainbrook`, ADR 0049 items 27 to 32)
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

A delegate does not commit. It does not run `scripts/check.sh`. It does not change an ADR or `AGENTS.md`.

## Goal

The early loads of this app get the behavior of the iPhone app at three points. Do not change other behavior.

### 1. The scroll direction stays when no row shows

`EarlyDirection.update(null)` removes the last range. After rows 50 to 55, no row, then rows 20 to 25, the direction is
incorrect. An empty range must keep the last range. `rowsChanged()` continues to remove it.

### 2. An early load has no limit of 2 seconds

The limit of 2 seconds is in musicindex ADR 0161 R-COVER-11 item 5. That item does not apply to an early load. Now
`CoverNetworkClient.download` sets the call timeout for each copy.

- A copy download with an `earlyLoadKey` gets no call timeout at its start.
- When a request of a view or of the player waits for the same copy address, the limit starts at that time. When the
  copy does not arrive in `copyTimeoutMillis` after that, the call stops, and the view then loads the original.
- `CoverCopies` holds the number of waiting views for each copy address, for example in a `MutableStateFlow`.
  `CoverCopyInterceptor` adds one before the network attempt of a request that is not early, and removes it in
  `finally`. The early download waits for a count above zero, then for `copyTimeoutMillis`, then cancels its call.
- A stop from this limit counts as a connection error in the same way as now (`rowVisible`).
- A download with no `earlyLoadKey` keeps its call timeout.

### 3. The check of an old copy stops with its early load

`StaleCoverInterceptor` starts a check of a copy that is older than 7 days. The check that an early load starts
continues when Data Saver comes on or when the row is no longer near.

- `EarlyLoad` keeps the `Disposable` of its check. A synchronized `stop()` disposes the check and refuses a check that
  starts later.
- `EarlyCoverLoads` calls `stop()` for each entry that is not near, and in `clear()`. For a row that becomes visible it
  does not call `stop()`, because the visible row uses that copy.
- When a check is canceled or refused, its address leaves the set `refreshed`, so that a later load can check it. Use the
  completion of the job of the `Disposable`, because a listener gets no call when the job stops before it starts.

## Files

- `app/src/main/java/org/rainbrook/rainbrook/ui/EarlyCovers.kt`
- `app/src/main/java/org/rainbrook/rainbrook/cover/Cover.kt`
- `app/src/main/java/org/rainbrook/rainbrook/cover/CoverCopies.kt`
- `app/src/main/java/org/rainbrook/rainbrook/cover/CoverLoader.kt`
- `app/src/main/java/org/rainbrook/rainbrook/cover/CoverNetworkClient.kt`
- `app/src/test/java/org/rainbrook/rainbrook/ui/EarlyCoversTest.kt`

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Early loads of a list | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/EarlyCovers.kt` | The direction and the stop are here. |
| Copy state | extend | `app/src/main/java/org/rainbrook/rainbrook/cover/CoverCopies.kt` | It has the state of each copy address. |
| Cover download | extend | `app/src/main/java/org/rainbrook/rainbrook/cover/CoverNetworkClient.kt` | It has the call and its limit. |

## Acceptance criteria

All criteria are mechanical. `EarlyCoversTest` proves each one with a new test:

1. Rows 50 to 55, then no row, then rows 20 to 25 give the direction up.
2. An early load that gets its copy after `copyTimeoutMillis` succeeds, and the row then gets it from the memory cache.
   The original server gets no request.
3. A view that waits for the copy of an early load gets the original after `copyTimeoutMillis`, when the copy does not
   arrive.
4. A view that waits for an early load that is canceled sends its own copy request and gets the copy.
5. A check that waits for a permit sends no request after `EarlyCoverLoads.clear()`, and a later load of that old copy
   starts the check again.
6. A canceled early load that waits for a permit sends no request. The current tests can already prove this. Then add no
   test.

Change the current tests that use the limit of 2 seconds for an early load: `onlyAConnectionErrorOfAVisibleRowCountsForThePause`
and `anHttpErrorAConnectionErrorAndATimeoutDoNotLoadTheOriginal`. Use a connection that the server closes with no answer.

## Checks

Run only the classes `EarlyCoversTest`, `CoverCopiesTest` and `CoverLoaderTest`, one time after the last edit:

```sh
env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --project-cache-dir build/gradle-home/project-cache :app:testDebugUnitTest --tests '*EarlyCoversTest' --tests '*CoverCopiesTest' --tests '*CoverLoaderTest'
```

If Gradle does not start in the sandbox, say so in the report. The main session then runs the tests.
