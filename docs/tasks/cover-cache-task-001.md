# Task cover-cache-001: One Cover Loader With A Memory Cache And A Disk Cache

Date: 2026-12-10. Source: the brief `research_notes/performance/cover-images-phase-1-brief.md` at musicindex-research
commit `f6526f3`, sections "Work In The Two Apps" and "Rainbrook For Android". Owners: musicindex ADR 0021 R-ART-2
(the logo shape), musicindex ADR 0117 R-CORE-4 (platform code), musicindex ADR 0124 R-PRIVATE-3 (private feeds) and
ADR 0002 R-FDROID-2 (dependencies).

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Cover view | extend | app/src/main/java/org/rainbrook/rainbrook/ui/TrackArtwork.kt | Each screen uses it. It gets the shared loader. |
| Session service | extend | app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt | It gives the shared loader to the system controls. |
| Play queue | extend | app/src/main/java/org/rainbrook/rainbrook/page/PageQueue.kt | It carries the source of the covers. |
| Page screen state | extend | app/src/main/java/org/rainbrook/rainbrook/page/PageScreenState.kt | It gives the source to the page views. |
| Cover loader | new | app/src/main/java/org/rainbrook/rainbrook/cover/ | Searched `app/src/main` and `~/build/musicindex-lib`: no image cache. The caches come from the library Coil 3.7.0. |

## The Examination Of Coil

The main session read the sources of Coil 3.7.0 on 2026-12-10.

- Coil, OkHttp 4.12.1 and Okio have the license Apache-2.0 and come from Maven Central. No artifact uses a Google
  service, so ADR 0002 R-FDROID-2 holds. The Coil manifests add no permission.
- The default `CacheStrategy` is not sufficient. It stores 404 and 301 answers, it never asks the host again, and it
  ignores `no-store`.
- `DeDupeConcurrentRequestStrategy` gives one download for each key. The other requests then read the disk cache.
- `NetworkFetcher` writes an entry only when no other snapshot of that entry is open. Thus a new request to the host
  must start after the decode of the old file ended.
- A cancel stops an OkHttp call only before the answer headers. The read of the body does not stop.

## Goal

1. Add `io.coil-kt.coil3:coil-compose` and `io.coil-kt.coil3:coil-network-okhttp`, version 3.7.0.
2. Make the package `org.rainbrook.rainbrook.cover`.
   - `enum class CoverSource { Index, PrivateFeed, Relay }`.
   - `data class Cover(val url: String, val source: CoverSource)`.
   - `enum class CoverUse { Page, Playback }`. A list or page cover is `Page`. The mini player, the player and the
     system controls are `Playback`.
   - The fixed sides are 192, 512 and 1024 pixels. One function gives the smallest side that is not less than the
     view size in pixels. A larger view gets 1024.
   - One function selects the address from the cover, the source and the side. It returns `cover.url` now. Phase 2
     changes only this function.
   - One function makes the Coil `ImageRequest` from a `Cover`, a side and a `CoverUse`: square size, `Scale.FILL`,
     `Precision.INEXACT`, and no crossfade. Each caller uses it.
3. One `ImageLoader` for the process, made from the application context.
   - The memory cache has a maximum of 64 MiB.
   - The disk cache is `cacheDir/covers` with a maximum of 200 MB (200,000,000 bytes).
   - The function that makes the loader has parameters for the folder, the limits and the clock, so that tests can
     use it.
4. A `CacheStrategy` with these rules:
   - It stores only an answer with status 200, with or without `Cache-Control`.
   - It does not store an answer with `no-store`. That cover stays only in the memory cache. The text compare ignores
     case and reads a list of directives.
   - It gives a stored file at any age. A file is stale 7 days after `responseMillis`.
   - For a new request to the host, it sends `If-None-Match` or `If-Modified-Since` when the stored headers have
     `ETag` or `Last-Modified`.
   - An answer 304 keeps the file, joins the headers and sets the new time and the status 200.
5. A stale cover shows immediately. After its load ended, the loader asks the host again one time in the process for
   each address. The request must not read the memory cache, and it writes the new cover to the memory cache.
   - A failed request keeps the old file.
   - An answer 200 with `no-store` removes the old file.
6. A `NetworkClient` around the OkHttp client:
   - A maximum of 6 downloads with the use `Page` run at the same time, until the end of the body. `Playback` has no
     part in this limit. A disk hit or a memory hit does not use the limit.
   - It reads the body in parts and examines the cancel of the coroutine before each part.
   - It stops an image larger than 40 MiB (41,943,040 bytes), also by `Content-Length`. The load then fails and the
     disk cache keeps no file. The number is from Rainbrook ADR 0015.
7. `DeDupeConcurrentRequestStrategy` is active. When a view stops its request, a different view that waits continues.
8. `TrackArtwork` receives `cover: Cover?` in place of `url`, the `CoverUse`, and an optional side in pixels. The
   source has no default value. The other parameters stay. The placeholder stays below the cover, as now. Only the
   shared loader loads a cover.
9. The glow (`HeaderGlow`) uses the side 192.
10. The source goes through the full path:
    - `PageScreenState` and `PageQueue` get a `coverSource` with no default value.
    - `FeedPageView.screenState(coverSource)` receives it. `FeedPageScreen` uses it for the header, the glow and the
      rows.
    - `MainActivity.playQueue` writes it into the metadata extras, and `update` reads it into `ShownTrack`. Put the
      write and the read of the extras in one small file, so that a test can do both.
    - A relay state has the source `Relay`. The search, Library and public page models give `Index`.
    - When the extras have no source, the read gives `PrivateFeed`. Thus an error cannot send a private cover to the
      index copies of phase 2.
11. `PlaybackService` gives a Media3 `BitmapLoader` to `MediaSession.Builder.setBitmapLoader`. It loads through the
    shared loader with the side 512, the use `Playback`, and `allowHardware(false)`.
    - It overrides `loadBitmapFromMetadata` to read the source from the extras. Embedded `artworkData` still uses the
      Media3 decoder, as now. `decodeBitmap` and `supportsMimeType` go to the Media3 loader.
    - Media3 1.11.1 always puts a `SizeLimitedBitmapLoader` and a `CacheBitmapLoader` around the loader of the app
      (`MediaSession.BuilderBase.ensureBitmapLoaderIsSizeLimited`). The last cover thus stays for the same address,
      and the app needs no second cache here. The main session read the bytecode on 2026-12-10.
    - The Media3 cache also keeps a failed load until the address changes. This is the behavior before this task, so
      A7 does not apply to the system controls.
    - The Media3 cache does not compare the source. A match makes no request, so it sends no private cover.
    - The result future must fail when the cover does not load. A cancel of the future must stop the load.

Choices of the main session on 2026-12-10, open for the operator:

- The side 1024 is the maximum for the large player. Rainbrook also uses 1,024 pixels for a still cover.
- Two views at the same time cause two downloads when the host sends `no-store`, because no file exists to share.
- The app had no byte limit before. The limit of 40 MiB is new, because the disk cache needs one.
- The app shows a still image for an animated cover, also in the large player, as before. Animation is not in this task.

## Rules For The Delegate

- Write prose and comments in Simplified Technical English: `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- Do not commit. Leave the change in the working tree. The main session reads the diff and commits.
- Do not make an architecture decision. If the design of this file does not work, stop and report.
- Do not change `docs/adr/`, `AGENTS.md`, the binding or a different repository.
- Add no dependency other than the two Coil artifacts, and Robolectric with its Android jar for tests.

## The Test Setup

The gate has only JVM tests. Use Robolectric 4.18.1 (MIT) as `testImplementation`, with `@GraphicsMode(NATIVE)` for real
decodes. The Android jar must come through Gradle, not through a download in the test: put
`org.robolectric:android-all-instrumented` in its own Gradle configuration, copy it into a build folder, and set
`robolectric.offline` and `robolectric.dependency.dir`. Use one SDK level that Robolectric 4.18.1 supports, with the
jar version that its `DefaultSdkProvider` names. Existing tests do not change to Robolectric. The proxy settings for
Gradle are in `~/.gradle/gradle.properties`. If Robolectric does not run on the JDK of this machine, stop and report.

The tests use a local `com.sun.net.httpserver.HttpServer` that counts the requests, as `HttpUrlConnectionTransportTest`.

## Acceptance Criteria

Mechanical. Each criterion is a test of the loader with the local server:

1. A1: after the first loader is shut down, a second loader on the same folder loads the cover with no request.
2. A2: a cover with no `Cache-Control` goes into the disk cache. A cover with `no-store` does not, and a second load
   in the same loader comes from memory.
3. A3: a PNG of 1400 x 1400 pixels for a view of 48 dp at density 2.625 gives a bitmap with sides of 192 pixels.
   A test of the side function covers 1, 192, 193, 512, 513 and 2000.
4. A4: two requests at the same time give one download, also with two different sides.
5. A5: after more files than a small limit can hold, the disk cache size is not larger than the limit, and the oldest
   used file is gone.
6. A6: a page state with `PrivateFeed` gives that source to its queue, through the metadata extras, and to the
   `ShownTrack`. Missing extras give `PrivateFeed`. A relay state gives `Relay`.
7. A7: status 404 and status 500 give an error, and the subsequent request asks the host again and succeeds.
8. The stale rule, with a test clock: at 8 days the old cover comes back first and one request with `If-None-Match`
   follows. Status 304 sets the new time. Status 200 replaces the file. Status 500 keeps the old file.
9. The limit: with 8 different `Page` covers on a server that holds its answers, 6 requests arrive. A `Playback`
   cover then still arrives. A cancel of a waiting `Page` load frees its place.
10. A body that is too large gives an error and no file, with and without `Content-Length`. Use a small limit.
11. A8: the gate passes.

Visual. The main session does these checks:

1. V1: the search list, a release page with its glow and the player look as before, in the light and dark themes.
2. V3: an animated cover shows as a still image in the player, as before.
3. V2: a fast scroll through a long list is smooth. A person examines this on a phone.

## Checks

```sh
env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 1500 scripts/check.sh
```

## Result

Status on 2026-12-10: complete, except V2. ChatGPT wrote the first version. The main session read the diff, corrected
it and ran each check below.

Corrections of the main session:

- `CoverNetworkClient` writes the body directly to the disk cache. The first version kept each full body in memory.
- The stale check runs only after a load from the disk. The first version also opened the disk file after a memory hit.
- An independent ChatGPT review found two defects in the 304 path. An answer 304 for a file that the cache removed now
  makes no empty entry. An answer 304 with `no-store` now removes the file. A test covers both.

Mechanical criteria:

| Criterion | Result | Test in `CoverLoaderTest` |
| --- | --- | --- |
| A1, A3 | Pass | `diskSurvivesLoaderRestartAndDecodeUsesSelectedSide` |
| A2 | Pass | `noStoreUsesOnlyMemoryAndDirectiveComparisonIgnoresCase`, `diskSurvivesLoaderRestartAndDecodeUsesSelectedSide` |
| A4 | Pass | `concurrentSizesShareOneDownload`, `canceledLeaderDoesNotCancelWaitingView` |
| A5 | Pass | `diskEvictsLeastRecentlyUsedFile` |
| A6 | Pass | `privateSourcePassesPageQueueMetadataAndShownTrack`, and `TrackDisplayModelTest` for `Relay` |
| A7 | Pass | `failuresAreNotCached` |
| Stale rule | Pass | The four tests with `stale` or `304` in the name |
| Limit of 6 | Pass | `pageLimitLeavesPlaybackFreeAndCancellationReleasesPermit` |
| Byte limit | Pass | `byteLimitRejectsFixedAndChunkedBodiesWithoutDiskEntry` |
| A8 | Pass | `scripts/check.sh`, 166 tests |

Visual criteria, on the Android emulator with the old and the new APK:

- V1: pass. Search, the release page with its glow, the mini player, the player and the notification look as before. The
  release page and Search look as before in the dark theme also.
- V3: pass. "Disco Swag" and "How Bout You?" have a GIF cover. Both APKs show it as a still image in the player. The
  file of "How Bout You?" has 33,220,813 bytes.
- V2: open. A person must scroll through a long list on a phone.

Load time of the release page "Childish Songs LP" from the tap to the last screen change, one run for each value:

| Open | Before | After |
| --- | --- | --- |
| First | 3.0 s | 1.1 s |
| Second | 2.9 s | 0.7 s |
| After a restart of the app | 3.8 s | 1.1 s |

Known limits, open for the operator:

- A cover that stays in the memory cache for more than 7 days gets no new request until the disk file loads again.
- A second open decode of a stale file can prevent the write of its new version. The next process tries again.
- A playback cover waits for the page limit when a page view already waits for the same address.
