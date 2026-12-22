# Task cover-copies-001: Load Cover Copies From The Image Cache

Date: 2026-12-21. Source: `~/build/musicindex-research/research_notes/performance/cover-copies-app-brief.md` at
research commit `668dcf9`. Owner of the rules: musicindex ADR 0161 R-COVER-11
(`~/build/musicindex/docs/adr/0161-the-cover-runner-and-the-copies-of-the-covers.md`). Also read
[ADR 0014](../adr/0014-covers-stay-visible-and-animated-covers-move.md). Its rules stay.

A **copy** is a small WebP file of a cover on an image cache. The **original** is the file at the cover URL.
A **copy address** is the address that the binding function `uniffi.musicindex_ffi.coverAddress` gives.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Copy address | reuse | ../musicindex-lib/ffi/src/feed.rs | `coverAddress` and `CoverSide` of the binding. The app has no hash code. |
| Node services | reuse | app/src/main/java/org/rainbrook/rainbrook/node/NodeCenter.kt | `services.value.imageCache` has the node value with the override. |
| Cover request | extend | app/src/main/java/org/rainbrook/rainbrook/cover/Cover.kt | `coverRequest` makes each request. |
| Cover loader | extend | app/src/main/java/org/rainbrook/rainbrook/cover/CoverLoader.kt | The one Coil loader. Add the copy interceptor here. |
| Network client | extend | app/src/main/java/org/rainbrook/rainbrook/cover/CoverNetworkClient.kt | It gets the time limit and the results of a copy download. |
| Cover view | extend | app/src/main/java/org/rainbrook/rainbrook/ui/TrackArtwork.kt | The large player shows the copy, then the original. |
| Key source | reuse | app/src/main/java/org/rainbrook/rainbrook/cover/Cover.kt | `keyCoverSource` finds a private feed. |
| Copy rules | new | app/src/main/java/org/rainbrook/rainbrook/cover/CoverCopies.kt | Searched `app/src/main` and `../musicindex-lib`: no code keeps the results of copy requests. |

## Rules For The Delegate

- Do not commit. The main session reads the diff, runs the gate and commits.
- Write comments in Simplified Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
- Put large temporary files in `build/`, not in `/tmp`.
- Do not change an ADR, `AGENTS.md`, `docs/README.md`, `vendor/` or a different repository.
- Write no fixed service host in `app/src/main`. A guard in `scripts/check.sh` finds one.
- If this design does not work, stop and report. Do not make an architecture decision.

## Work

### 1. The address

1. Replace `coverAddress(cover, side)` in `Cover.kt` with a pure function
   `coverCopyAddress(cover: Cover, side: Int, imageCache: String?): String?`.
   - It gives null for a source other than `CoverSource.Index`, for a null or empty `imageCache`, and for a
     `CoverAddressException`.
   - The copy side is 192 for `side <= 192`, else 512.
   - The text for the hash is `cover.url` with no change.
2. `Cover.url` holds the exact text of the index. `coverRequest` uses `cover.url.trim()` as the data of the original.
   `EntityArtworkInput` now changes the text: it uses `artwork.url` for an own image and `candidate.url.trim()` for a
   candidate. Keep the raw text in the two locations. Correct the test that expects the trimmed text.
3. `coverRequest` keeps its parameters and its original address. It puts the `Cover` and the side in an extra, so
   that the interceptor of the loader can make the copy request. The views do not know the image cache.

### 2. The loader

1. `createCoverLoader` gets the parameter `imageCache: () -> String? = { null }`. It reads the value at each request,
   so a change of the node applies with no restart. `CoverLoader.get` gives
   `(context.applicationContext as? RainbrookApplication)?.node?.services?.value?.imageCache`.
   Add an internal test override to `CoverLoader`, so that a unit test never sends a request to a public host.
   Use it in each test that shows a cover through `CoverLoader.get`.
2. Write the class `CoverCopies` (clock as a parameter, safe for more than one thread). It holds:
   - the copy addresses with a 404 and their time. `allows(address)` is false for one hour after the 404.
   - the count of connection errors in sequence. After three, `allows` is false for each copy for five minutes. An
     HTTP answer of any status sets the count to 0.
   - the last result of each copy address in this process: the copy loaded, or the original loaded.
3. A new interceptor, before `StaleCoverInterceptor`, does these steps for a request with a copy address. A request
   with `refreshKey` and a request with no copy address go on with no change.
   1. If the last result was the original, try the original from the memory cache only. A hit is the result. This
      keeps ADR 0014 R-COVERVIEW-1 item 1.
   2. If `allows` is true, try the copy. If `allows` is false, try the copy from the memory cache and the disk cache
      only. Thus a copy on the phone shows during a pause and with no network (Rainbrook ADR 0049 item 24).
   3. If there is no success, load the original.
   4. A cancel of the view stops the steps. It does not start a request for the original.
   The code before the first memory lookup must not suspend.
4. The copy and the original have different data, so they have different cache entries. The copy request uses the
   copy side as its size and as its `coverSide` memory key. The original keeps the side of the view (192, 512, 1024).
   Each request keeps the settings of the caller: use, `animate`, `finishDownloadKey` and `allowHardware`.
5. In `CoverNetworkClient`, for a copy download:
   - Examine `allows` again after the permit and before the call. Two views can wait for one address. If it is false,
     fail with an `IOException` and send no request.
   - The time limit is 2 seconds from the start of the call to the end of the body. Use the call timeout of OkHttp.
     The download runs in `NonCancellable`, so a coroutine timeout around it does not work. The wait for a permit is
     not part of the limit. The limit is a parameter of `createCoverLoader`, so that a test can use a shorter one.
   - A 404 goes to `CoverCopies`. An `IOException` before the answer headers, also a timeout, is a connection error.
     A cancel by the view is not a connection error. A slow body is not a connection error.
   - The refresh of `StaleCoverInterceptor` for a copy uses the same rules.
6. A copy can be a still or an animated WebP. Do not add a decoder without a test that proves the need.

### 3. The large player

1. `TrackArtwork` gets the parameter `thenOriginal: Boolean = false`. The two `TrackArtwork` calls of `PlayerScreen`
   set it to true. No other view sets it.
2. With `thenOriginal`, the view shows the result of the usual request first. After that success, it loads the
   original and keeps the first image until the original is available. If the original fails, the first image stays.
   The placeholder does not show again. A new cover starts at the first step.

### 4. The source of queue covers

`queueMediaItem` in `player/MediaItems.kt` and `QueueItemRow` in `ui/UpNextSheet.kt` give `CoverSource.Index` for each
item. A queue can hold tracks of a private feed. Use `keyCoverSource(item.feedGuid)` in the two locations. Also use the
GUID of the row for a `LiveTabRow` (`liveRowMediaItem` and `LiveRoot`) and for `StationKind.Feed` in `LiveRoot`.

## Acceptance Criteria: Mechanical

Use `CoverTestServer` for the originals and a second one for the image cache. Put the loader tests in a new file
`app/src/test/java/org/rainbrook/rainbrook/cover/CoverCopiesTest.kt`.

- M1. An index cover gives one request to the image cache, at the path of `coverAddress`, and none to the original.
- M2. A private feed cover and a relay cover give no request to the image cache, also through `CoverBitmapLoader`.
  A queue item and an **Up Next** row of a private feed have the source `PrivateFeed`.
- M3. The copy side is 192 for 1 and 192 pixels, and 512 for 193, 512, 513 and 2000 pixels.
- M4. A 404 gives a request for the original. A second load asks for no copy until one hour is over, then it asks again.
- M5. A copy that does not arrive in the limit gives the original, with and without `finishDownloadKey`. Test a server
  that sends no headers, and a server that stops in the body.
- M6. Three connection errors in sequence give only original requests for five minutes, then a copy request again. An
  HTTP answer between the errors starts the count again.
- M7. With no image cache, the original loads. A change of the image cache value applies to the next request.
- M8. A still WebP gives an image. An animated WebP gives an `AnimatedImageDrawable`. With `animate = false` it gives a
  still first frame. Python with PIL can make the small test files. Put them in the test as Base64 text.
- M9. The text for the hash is equal to the index text for a URL with a space at the end, a space in the path and a
  non-ASCII character. Also test this through `EntityArtworkInput` and `queueMediaItem`.
- M10. With the servers stopped, a copy in the disk cache shows while `allows` is false.
- M11. In `TrackArtworkTest`: an original in memory after a 404 shows in the first composition. With `thenOriginal`, the
  copy shows, then the original. With a failed original, the copy stays.

## Acceptance Criteria: Visual

- V1. The lists and the grids show covers with no visible quality loss against the originals.
- V2. A release with an animated cover moves in its row, the page header and the player.
- V3. With only the image cache offline, the covers load from the originals.

## Checks

Run `GRADLE_USER_HOME=$PWD/build/gradle-home ./gradlew --no-daemon testDebugUnitTest --tests '*Cover*' --tests '*TrackArtwork*' --tests '*EntityArtwork*' --tests '*MediaItems*' --tests '*UpNext*'`
with the environment `ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process`. Remove a filter that finds no
test. Report the result and each criterion that has no test. The main session runs `scripts/check.sh`.

## Review Corrections

The independent review of 2026-12-21 (`gpt-6.3-astra`) found these defects. The main session examined each one. Do
each correction and add a test that fails without it.

1. **The limit of two views.** Two views ask for one copy that sends no headers. `DeDupeConcurrentRequestStrategy`
   then runs the two calls in sequence, so the second view waits 4 seconds. `CoverCopies` counts the failed downloads
   of each copy address. The interceptor puts the count at its start in an extra. `CoverNetworkClient` fails before the
   call when the count is now different. Do not use the clock for this comparison, because the tests hold it still.
   A cancel by the view is not a failure.
2. **The last result of each variant.** `lastResult` has the copy address as its key. A still view or a view of a
   different side then replaces the result of the animated row, and the original in memory misses the first frame.
   Use the copy address and `memoryCacheKeyExtras` of the view request as the key.
3. **A 404 at the time of a cancel.** The answer can arrive, and a cancel can close it before the coroutine continues.
   Give the status to `CoverCopies` in the OkHttp callback, before the continuation resumes.
4. **The next image (R-COVER-11 item 4, musicindex ADR 0021 R-ART-3 item 2).** An own image of an artist that does
   not load gives no mosaic. Give `EntityCoverArt.Image` the field `next: EntityCoverArt = Placeholder`.
   `EntityArtworkInput.resolve` sets it to the result with no own image. `TrackArtwork` gets the parameter
   `onFailure: () -> Unit = {}`, and `EntityArtworkView` shows `next` after a failure. A new artwork starts again with
   its own image.
5. **The player side (R-COVER-11 item 1).** With `thenOriginal`, a small player view uses the side of 192. Use a
   minimum side of 512 there.
6. **Tests.**
   - `LibraryTileLayoutTest` shows index covers with no test loader. Set `CoverLoader.testLoader`, as
     `EntityArtworkUiTest` does.
   - M10 keeps the last result in the process, so it does not reach the last disk lookup. Add a case with a new loader
     on the same folder, after a `shutdown` of the first one.
   - M11 examines the pixel of the copy before the error only. Examine it again after the error.

## Open Points

- On Android 8.0 and 8.1 (API 26 and 27), the app has no decoder for an animated WebP. A copy is still there in a row
  and in a page header. The large player loads the original, so a GIF moves there.
- A copy of a heavy animated cover can be still (R-COVER-2 item 6). ADR 0014 R-COVERVIEW-3 item 1 says that an
  animated GIF moves in each visible row. R-COVER-11 item 8 gives this decision to the app ADR. The operator decides.
- The app does not try the album cover when the cover of a track does not load (musicindex ADR 0021 R-ART-3 item 1).
  A track row gets one cover address from the binding.
- An image cache answer with status 200 and invalid data stays in the disk cache. The view shows the original.

## Checks On The Emulator

The checks of 2026-12-22 used the release search `swag` at 320 x 640. They do not replace the visual checks of a person.

- With the image cache, the cover folder had 10 files with 662,204 bytes.
- With an image cache address that does not answer, each cover showed from its original (V3). The cover folder had 12
  files with 17,933,851 bytes.
- "Disco Swag - The Album" by The Doerfels moved in its row, the page header and the player (V2). This check used the
  build before the review corrections.
