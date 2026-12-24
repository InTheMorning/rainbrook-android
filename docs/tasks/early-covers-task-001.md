# Task early-covers-001: Load The Covers Of The Next Rows Early

Date: 2026-12-24. Owner of the rule: musicindex ADR 0161 R-COVER-11 item 11 and check 16
(`~/build/musicindex/docs/adr/0161-the-cover-runner-and-the-copies-of-the-covers.md`). Source:
`~/build/musicindex-research/research_notes/performance/cover-images-plan.md` §Phase 3. Also read
[ADR 0014](../adr/0014-covers-stay-visible-and-animated-covers-move.md). Its rules stay.

An **early load** gets the copy of a cover before its row is visible. It is a project term. A **copy** and an
**original** have the meaning of musicindex ADR 0161.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Cover loader | extend | app/src/main/java/org/rainbrook/rainbrook/cover/CoverLoader.kt | The one Coil loader. An early load uses it. |
| Copy interceptor | extend | app/src/main/java/org/rainbrook/rainbrook/cover/CoverCopies.kt | An early load stops after the copy. |
| Network client | extend | app/src/main/java/org/rainbrook/rainbrook/cover/CoverNetworkClient.kt | The limit of 6 downloads gets a sequence. |
| Cover request | reuse | app/src/main/java/org/rainbrook/rainbrook/cover/Cover.kt | `coverRequest` gives the same cache keys to each request. |
| System settings | extend | app/src/main/java/org/rainbrook/rainbrook/ui/AnimationSettings.kt | `MotionSettings` has the pattern of a system setting as a flow. |
| Early load of a list | new | app/src/main/java/org/rainbrook/rainbrook/ui/EarlyCovers.kt | Searched `app/src/main` and `../musicindex-lib`: no code starts a load for a row that is not visible. |

## Rules For The Delegate

- Do not commit. The main session reads the diff, runs the gate and commits.
- Write comments in Simplified Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
- Put large temporary files in `build/`, not in `/tmp`.
- Do not change an ADR, `AGENTS.md`, `docs/`, `vendor/` or a different repository.
- If this design does not work, stop and report. Do not make an architecture decision.

## Work

### 1. The loader

1. Add the extra `earlyLoadKey` in `Cover.kt` with the class `EarlyLoad`. It has `@Volatile var started = false`.
   A request with this extra is an early load.
2. `CoverCopyInterceptor`, for an early load (the check of `refreshKey` stays first):
   - With no copy address (a different source, or no image cache), throw an `IOException`. Do not call `proceed`.
   - Skip the lookup of the original in memory.
   - Try the copy as a row does, also with `cacheOnly` when `allows` is false. Give the result of the copy, also when
     it is an error. Never load the original.
   - A 404 and a connection error go to `CoverCopies` as before.
3. Replace the `Semaphore(6)` of `CoverNetworkClient` with a small class `CoverPermits`. It gives 6 permits. When a
   permit becomes free, a waiting row gets it before each waiting early load. In each group, the sequence is first in,
   first out. A cancel of a waiter removes it. A permit that goes to a canceled waiter must go to the next waiter
   (use the `onCancellation` parameter of `resume`). Set `started` of the early load when it gets its permit.

### 2. The list

1. In `ui/EarlyCovers.kt`, write the pure function
   `earlyRows(visible: IntRange?, count: Int, backward: Boolean, atStart: Boolean): List<Int>`. It gives a maximum of
   `EARLY_ROWS = 10` indexes, the nearest row first: after the last visible row, or before the first visible row when
   `backward` is true. With no visible row, it gives the first 10 rows when `atStart` is true, else none.
2. Write `EarlyRow(key: Any, size: Dp = 48.dp, covers: () -> List<Cover?>)`: the key of the lazy item and the covers of
   the item, each with the size of its `TrackArtwork`. Evaluate `covers` a maximum of one time for each row, and only
   for a visible row or a row of the window. If the covers of one row can have different sizes, change this shape.
3. Write a class with no Compose code (for example `EarlyCoverLoads(context, loader)`), with
   `update(visible, early, animate)` and `clear()`. It keeps one entry for each cover and side:
   - It ignores each cover with a source other than `CoverSource.Index`.
   - It starts a request for each new cover of the window that is not a cover of a visible row. The request is
     `coverRequest(context, cover, side, CoverUse.Page, animate)` with a new `EarlyLoad` and no `finishDownloadKey`.
     The side is `coverSide(pixels of the size)`, as in `TrackArtwork`. A request starts one time while its cover stays
     in the window, also when it fails.
   - When a cover becomes visible: if its early load has not started, cancel it, because the download of the row waits
     behind the same address. If it has started, let it continue and forget the entry, so that nothing cancels it.
   - When a cover is not in the window and not visible, cancel its early load.
   - `clear()` cancels all entries.
4. Write the composable `EarlyCovers(state: LazyListState, rows: List<EarlyRow>)`. It observes
   `state.layoutInfo.visibleItemsInfo`, finds the row indexes by key, and calls `update` when the visible rows, the
   direction or `rows` change. The direction is `state.lastScrolledBackward`. It must not recompose for each scroll
   frame (use `snapshotFlow` with `distinctUntilChanged`). It calls `clear()` when it goes away.
   With Data Saver on, it calls `clear()` and starts no load. A change of Data Saver takes effect immediately.
5. Add the Data Saver state to `MotionSettings` in the same pattern, with `rememberDataSaver()`. Data Saver is on when
   `ConnectivityManager.restrictBackgroundStatus` is not `RESTRICT_BACKGROUND_STATUS_DISABLED`. The broadcast is
   `ConnectivityManager.ACTION_RESTRICT_BACKGROUND_CHANGED`. Change the name of the object if the name is now wrong.
6. The `animate` value of the early request and of the row must be the same (`canAnimate` in `TrackArtwork`), because
   it is part of the memory key. Use one shared composable for the calculation.
7. An `EntityCoverArt` gives its covers with one shared function: the image with the full size, or the four cells of
   the mosaic with the half size. Do not load `next` early.

### 3. The places

Put `EarlyCovers` at each `LazyColumn` with cover rows. Give `remember` to each row list, with the data as keys.

- `BrowseTabs.kt`: Releases, Podcasts, Tracks, Artists and Backstage.
- `SearchRoot.kt`: the result rows, also the Library rows of **All**.
- `LibraryRoot.kt`: each segment, in **Rows** and in **Tiles**. A line of two tiles is one row. The size of a tile
  cover is the width that `LibraryTile` gives to its cover. Use one shared calculation or constant for the padding, so
  the early side is always the side of the tile.
- `LiveRoot.kt`: the feed stations and the live rows.
- `PageScaffold` in `PageHeader.kt` gets a parameter for the rows. Use it in `FeedPageScreen`, `PublisherPageScreen`,
  `ArtistNameScreen`, `LibraryShowScreen` and `PersonalPlaylistScreen`. `PrivateReleaseScreen` has only private covers,
  so it gets no rows. A release page has covers with 44 dp. Read each row composable for its size.
- `UpNextSheet.kt`: give keys to the current item, the context rows and the history rows, such as `"context:$index"`.
  Two rows can have the same track, so do not use only the track as the key.

Each cover has the same `CoverSource` as in its row. The key of an `EarlyRow` is exactly the key of its lazy item. Use
one function or constant for the two when the key is not a plain ID.

## Acceptance Criteria: Mechanical

Use `CoverTestServer` as `CoverCopiesTest` does. Put the tests in `EarlyCoversTest.kt` in the `cover` or `ui` test folder.

- E1. `earlyRows` gives a maximum of 10 rows in the scroll direction, the nearest first, and stops at each end.
- E2. An early load asks only for the copy of the row size: one request to the image cache, none to the original.
- E3. A 404, an error, a timeout and a missing image cache cause no request for the original.
- E4. After a failed early load, the row loads the original.
- E5. A private feed cover and a relay cover cause no request to a server.
- E6. The early request and the row request have the same memory cache key. After an early load, `TrackArtwork` shows the
  image in its first composition. The row sends no request.
- E7. With 6 downloads in progress and early loads in the queue, a new row gets the next permit before them.
- E8. A cover that leaves the window has its early load canceled, in the queue and during a download. A maximum of 6
  downloads operate at the same time.
- E9. A row that becomes visible while its early load waits in the queue does not wait behind the other early loads.
- E10. With Data Saver on, a list starts no early load. When Data Saver goes on, the loads stop. When it goes off, they
  start.
- E11. A `LazyColumn` test with `EarlyCovers` proves the window after a scroll down and a scroll up, and with a heading
  between the rows.

## Acceptance Criteria: Visual

- V1. A long list shows its covers with no visible delay during a usual scroll (musicindex ADR 0161, visual check 1).

## Checks

Run `GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches ./gradlew --no-daemon testDebugUnitTest --tests '*Cover*' --tests '*TrackArtwork*' --tests '*EntityArtwork*' --tests '*LibraryTile*'`
with the environment `ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process`. Report the result and each
criterion that has no test. The main session runs `scripts/check.sh`.
