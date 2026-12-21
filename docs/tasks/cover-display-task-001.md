# Task cover-display-001: Covers Stay Visible And Animated Covers Move

Date: 2026-12-20. Source: `~/build/musicindex-research/research_notes/performance/cover-display-app-brief.md` at
research commit `d980e2d`, parts A and B. Owner: [ADR 0014](../adr/0014-covers-stay-visible-and-animated-covers-move.md).
Read ADR 0014 first. It gives the rules R-COVERVIEW-1 to R-COVERVIEW-3.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Cover view | extend | app/src/main/java/org/rainbrook/rainbrook/ui/TrackArtwork.kt | Each screen uses it. Keep its parameters and callers. |
| Cover loader | extend | app/src/main/java/org/rainbrook/rainbrook/cover/CoverLoader.kt | The one Coil loader of the process. Add the GIF decoder here. |
| Cover request | extend | app/src/main/java/org/rainbrook/rainbrook/cover/Cover.kt | `coverRequest` makes each request. |
| System control covers | reuse | app/src/main/java/org/rainbrook/rainbrook/cover/CoverBitmapLoader.kt | It must keep a still bitmap. |
| Reduce motion read | extend | app/src/main/java/org/rainbrook/rainbrook/ui/AutoBoostHeart.kt | It reads `ANIMATOR_DURATION_SCALE` with an observer. Move that read into one shared composable function and use it in the heart and in `TrackArtwork`. Do not copy it. |

## Rules For The Delegate

- Do not commit. The main session reads the diff, runs the gate and commits.
- Write comments in Simplified Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
- Put big temporary files in `build/`, not in `/tmp`.
- Do not change an ADR, `AGENTS.md` or `docs/README.md`. If a rule of ADR 0014 cannot be done, stop and report.

## Work

### Part A: The first frame (R-COVERVIEW-1 and R-COVERVIEW-2)

1. `TrackArtwork` now uses `produceState(null)` and `loader.execute`, so the first composition has no image. Change it
   so that a cover in the Coil memory cache shows in the first composition. Coil 3.7.0 documents that
   `rememberAsyncImagePainter` (and `AsyncImage`) read the memory cache synchronously when the request has a fixed
   size. `coverRequest` gives a fixed size. Use that with the shared loader, or a different way that a test proves.
   Do not make a memory key of the app.
2. Keep the `placeholder` parameter: it shows while there is no image and after an error. Keep `colorFilter`, `shape`,
   `side` and `ContentScale.Crop`.
3. When the request changes (a new cover or side), keep the last image until the new image is available.
4. When the view goes away before its image is available, the download must continue into the disk cache. Only the
   decode stops. One way: in `onDispose`, if the load did not end, enqueue on the loader a request with the same
   address and `diskCacheKey`, `memoryCachePolicy(DISABLED)`, no target, and a decoder factory that reads no bytes and
   returns a small image. Keep the `useKey` extra, so the limit of 6 page downloads in `CoverNetworkClient` stays.

### Part B: Animated covers (R-COVERVIEW-3)

1. Add `io.coil-kt.coil3:coil-gif` with `version.ref = "coil"` to `gradle/libs.versions.toml` and `app/build.gradle.kts`.
   Coil has the license Apache-2.0, and the license table already has it.
2. In `createCoverLoader`, add `AnimatedImageDecoder.Factory()` on API 28 and up, else `GifDecoder.Factory()`. Both
   find the animation from the bytes.
3. `TrackArtwork` draws an animated image and starts the animation. A still image draws as before.
4. `TrackArtwork` gets a parameter `animate: Boolean = true`. When `animate` is false, or Remove Animations is on, or
   `PowerManager.isPowerSaveMode` is true, the request gives a still first frame. For example, use
   `decoderFactory(BitmapFactoryDecoder.Factory())` for that request. A change of the setting or of Battery Saver
   (`ACTION_POWER_SAVE_MODE_CHANGED`) takes effect in the visible views.
5. `MiniPlayer.kt` passes `animate = false`. The player screen, the page header (`FeedPageScreen.kt` and
   `PageHeader.kt`) and each list row and grid cell keep the default.
6. `CoverBitmapLoader` keeps a still bitmap for the system controls. Make its request still in the same way, and keep
   `allowHardware(false)`.

## Tests

Add `app/src/test/java/org/rainbrook/rainbrook/ui/TrackArtworkTest.kt` (Robolectric, Compose rule) and extend
`app/src/test/java/org/rainbrook/rainbrook/cover/CoverLoaderTest.kt`. Use the local `HttpServer` of `CoverLoaderTest`.

1. A1, mechanical: put a cover in the memory cache through one request. Then compose a new `TrackArtwork` for the
   same cover and side with the main clock paused. The first composition shows the image, not the placeholder. Give the
   placeholder a test tag, and give the image a test tag or a semantics value that the test can read.
2. A2, mechanical: start a load whose server answer waits. Remove the view. Let the server answer. The disk cache then
   has the file, and the memory cache has no entry for it.
3. A3, mechanical: a GIF with two or more frames gives an animated image (for example `AnimatedImageDrawable` or
   `coil3.gif.MovieDrawable` in the result) for a row side, the header side and the player side.
4. A4, mechanical: with `ANIMATOR_DURATION_SCALE` 0, with Battery Saver on (Robolectric `ShadowPowerManager`), and
   with `animate = false`, the same GIF gives a still image. `CoverBitmapLoader` gives a still bitmap for the GIF.
5. The existing tests of `CoverLoaderTest`, `EntityArtworkUiTest` and `AutoBoostHeartSemanticsTest` pass.

## Checks

Run `GRADLE_USER_HOME=$PWD/build/gradle-home ./gradlew --no-daemon testDebugUnitTest --tests '*Cover*' --tests '*TrackArtwork*' --tests '*EntityArtwork*' --tests '*AutoBoostHeart*'`
with the environment `ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process`. Report the result.
The main session runs `scripts/check.sh`.

## Acceptance Criteria

Mechanical: A1 to A4 above, each with its test. A5: the phase 1 tests and `scripts/check.sh` pass.

Visual (the main session or a person):

- V1. Scroll down a long list and back. No cover goes away.
- V2. Start the app again and open the same list. The covers show with no visible delay.
- V3. A release with an animated GIF cover moves in its row, the page header and the player.

## Review Fix 1

Operator choice line: the main session found this in the review of the first diff.

`rememberReduceMotion()` and `rememberPowerSaveMode()` in `ui/AnimationSettings.kt` register one content observer and
one broadcast receiver for each `TrackArtwork`. A fast scroll thus registers and unregisters them for each row.

1. Make one process object in `ui/AnimationSettings.kt`, for example `object MotionSettings`, with two `StateFlow<Boolean>`
   values: reduce motion and power save mode. It registers the observer and the receiver one time, with the
   application context, at the first read. It does not unregister them.
2. `rememberReduceMotion()` and `rememberPowerSaveMode()` keep their names and collect these flows. They register
   nothing.
3. The tests that change `ANIMATOR_DURATION_SCALE` or the power save mode must still see the change. If the shared
   object needs a reset for tests, give it an `internal` function for that.
4. Run the focused tests of the section Checks again. Do not commit.

## Review Fix 2

Operator choice line: the orchestrator found this in its review of commit `49f88f1`.

In `CoverNetworkClient.executeRequest`, `withContext(NonCancellable)` also covers `pages.withPermit`. Thus the wait
for one of the 6 permits cannot stop. After a fast scroll, each row that went past waits in the queue and downloads
before the rows that show now get a permit.

1. Make only the download non-cancelable. A request with `finishDownloadKey` runs `download(request, block)` in
   `withContext(NonCancellable)` only after it has its permit, that is, inside `pages.withPermit { ... }`. A playback
   request has no permit, so it runs the same non-cancelable download directly. A request that waits for a permit
   stops when its coroutine is canceled.
2. Add a test in `CoverLoaderTest`, after `pageLimitLeavesPlaybackFreeAndCancellationReleasesPermit`, with that test as
   the model: hold the 6 permits with 6 page loads that wait on the server. Start a load of `/waiting` whose request has
   `extras[finishDownloadKey] = true`, wait 200 ms, and cancel it. Start a load of `/next`. Release one permit (cancel
   or release one active load). The server gets `/next`, and it never gets `/waiting`.
3. Run `GRADLE_USER_HOME=$PWD/build/gradle-home ./gradlew --no-daemon testDebugUnitTest --tests '*CoverLoaderTest*' --tests '*TrackArtworkTest*'`
   with `ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process`. Do not commit.
