# ADR 0014: Covers Stay Visible And Animated Covers Move

- Status: accepted
- Date: 2026-12-20
- Owner: operator
- Class: situational. Supersede this record when the cover formats, the places of an animation or the cache rules of
  a view change.
- Bar: opposite choice by mistake. An agent can animate a cover in the system controls, ignore **Remove animations**
  or Battery Saver, or cancel a download with its view.
- Uses: musicindex ADR 0021 R-ART-2 (the logo shape), musicindex ADR 0117 R-CORE-4 (platform code), musicindex ADR
  0124 R-PRIVATE-3 (private feeds), and ADR 0002 R-FDROID-2 of this app.
- Source: the brief `research_notes/performance/cover-display-app-brief.md` in `~/build/musicindex-research` at
  commit `d980e2d`, and the plan `cover-display-plan.md` steps 1 and 4.
- Same rule as: Rainbrook (iPhone) ADR 0015 §Display, and the record of the iPhone app that supersedes it for the new
  places. The iPhone rule of `animationImages` does not apply to Android.
- Operator choice, 2026-12-20: an animated cover moves in the large player, the page header and the visible list rows
  and grid cells.
- Revised: 2026-12-23. Operator choice: a still copy of a heavy animated cover is accepted in the list rows, the grid
  cells and the page header (R-COVERVIEW-3 item 1).
- Revised: 2026-12-24. R-COVERVIEW-4 is new. It applies musicindex ADR 0161 R-COVER-11 item 11.
- Tasks: [cover-display-001](../tasks/cover-display-task-001.md),
  [early-covers-001](../tasks/early-covers-task-001.md),
  [early-covers-002](../tasks/early-covers-task-002.md)

## Context

The task cover-cache-001 gave the app one Coil loader with a memory cache and a disk cache. Two faults stayed.

1. A list row that comes back into view is a new composition. `TrackArtwork` started with no image and read the cache
   in an effect, after the first frame. Thus the placeholder showed for one frame or more, also for a cover in memory.
2. When a row went out of view, its effect stopped the request. The download of the cover stopped with it, and the
   disk cache got no file. A fast scroll thus loaded the same covers again and again.

Some covers are animated GIF images. The iPhone app animates them in the player since its ADR 0015. The Android app
showed only the first frame in each place.

## Decision

### R-COVERVIEW-1: A cover in memory shows in the first frame

1. A view with a cover in the memory cache shows that cover in its first composition. The placeholder does not show
   before it.
2. A view keeps its last image while its size or its request changes, until the new image is available.
3. The memory key of a cover is its address and its fixed side (`coverRequest`). Views of the same side share one
   entry.

### R-COVERVIEW-2: A download continues after its view goes away

1. When the last view of a cover goes away before the image is available, the download continues into the disk cache.
   Only the decode stops.
2. The limit of 6 page downloads at the same time stays (`CoverNetworkClient`). A playback cover does not wait for
   them.
3. The byte limit, the cache strategy, the source of each cover and the private feed rule of task cover-cache-001 do
   not change.

### R-COVERVIEW-3: Animated covers

1. An animated cover moves in the page header, and in each visible list row and grid cell, where its copy is animated.
   A still copy from the cover runner (musicindex ADR 0161 R-COVER-2 item 6) stays still there. The app does not load
   the original to replace a still copy in these places. The large player loads the original, so the cover moves
   there. An animated cover that loads with no copy, for example from a private feed, moves in each of these places.
2. The decoder finds the animation from the bytes, not from the address or the header. Thus an animated WebP copy can
   replace the initial GIF in a subsequent phase with no change of the view.
3. Each place decodes the frames at the fixed side of its view. The platform decoder keeps one frame in memory at a
   time, so the app has no frame plan of its own.
4. When **Remove animations** is on (an animator duration scale of 0) or Battery Saver is on, the view shows the first
   frame and does not move. A change of the setting takes effect in the visible views.
5. The mini player, the lock screen and the system controls show the first frame (`CoverBitmapLoader`).
6. The library is `io.coil-kt.coil3:coil-gif` at the Coil version of the build. It has the license Apache-2.0 and
   comes from Maven Central, so ADR 0002 R-FDROID-2 holds.

### R-COVERVIEW-4: Covers load early in a list

musicindex ADR 0161 R-COVER-11 item 11 owns the rule. An **early load** gets the copy of a cover before its row is
visible. These items tell how this app applies the rule.

1. Each list and grid with covers uses `EarlyCovers`. A line of tiles is one row. A heading is not a row.
2. The loader refuses to load an original for an early load, so no view can start one by mistake.
3. The request of an early load has the same memory key as the request of its row (R-COVERVIEW-1 item 3).
4. A row gets a free download permit before each early load that waits. An early load in progress keeps its permit.
5. R-COVERVIEW-2 item 1 does not apply to an early load. When its row is no longer near, the download stops.
   The check of a copy older than 7 days that this early load started also stops. A later load starts the check again.
6. When Data Saver is on, there is no early load. This is also the rule when the user permits unrestricted data for
   the app. When Data Saver comes on, the early loads and their checks stop as in item 5.
7. The direction comes from the range of visible rows. It is down until the range moves up. Thus a jump of the
   letter rail also changes the direction. The range stays when no row shows for a time.
8. A 404 of an early load starts the wait of one hour for that copy. A connection error of an early load counts for
   the pause of five minutes only when its row is visible at the time of the error.
9. An early load has no limit of 2 seconds, because R-COVER-11 item 5 does not apply to it. When a view or the player
   waits for the same copy, the limit starts at that time. After the limit, the view loads the original.

## Alternatives Considered

- **Let Compose make the next 10 rows before they are visible.** Those rows use the usual request, which loads an
  original after a failed copy. The limit of the source and the sequence of the downloads also do not apply.
- **Read the memory cache with a key of the app.** The memory key of Coil includes the size. A key of the app is a
  second rule for the same entry, and it can go out of step with Coil.
- **Continue the full request after the view goes away.** The decode then uses time and memory for an image that no
  view shows.
- **Decode all frames into bitmaps, as the iPhone app does.** The platform decoder of Android plays the frames with
  one frame in memory, so a frame plan gives no gain.
- **Animate only in the player, as the iPhone ADR 0015 does.** The operator selected all visible places on
  2026-12-20.

## Consequences

- A long list keeps its covers when it scrolls back, and a new start shows the covers from the disk cache.
- A visible animated cover uses decode time for each frame. Many animated covers on one screen use more battery.
  Battery Saver stops them.
- The mini player shows a still cover, so the bar at the bottom does not move on each screen.

## How This Decision Is Checked

### Mechanical

- `TrackArtworkTest` proves R-COVERVIEW-1 item 1 and R-COVERVIEW-3 items 1 and 4.
- `CoverLoaderTest` proves R-COVERVIEW-2 items 1 and 2 and R-COVERVIEW-3 items 2 and 5.
- `EarlyCoversTest` proves R-COVERVIEW-4 and the app tests of musicindex ADR 0161 check 16.
- `scripts/check.sh` passes.

### Visual

A person must examine these items on a device. Report each item as open until a person completes that check.

1. Scroll down a long list and back. No cover goes away.
2. Start the app again and open the same list. The covers show with no visible delay.
3. A release with an animated GIF cover moves in the player. It also moves in its row and the page header
   when its copy is animated.
4. Scroll a long list at a usual speed. The covers show with no visible delay (musicindex ADR 0161, visual check 1).
