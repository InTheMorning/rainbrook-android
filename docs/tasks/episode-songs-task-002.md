# Task episode-songs-002: The Song That Plays, Previous And Next

- Status: done
- Date: 2026-12-25
- Owning decisions: Rainbrook ADR 0035 §The sources, §The songs of an episode items 1 to 6 and 8 to 10, and §The
  lock screen. Rainbrook ADR 0058 items 49 and 51. ADR 0014 for the cover.
- Example: `~/build/xcode/rainbrook/docs/tasks/episode-songs-task-002-player.md`
- Depends on: `docs/tasks/episode-songs-task-001.md`
- Binding: musicindex-lib `2864e4769caff99a9c0c8567a989e4eede50f176`. `scripts/build-musicindex-ffi.sh` has the pin.
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

The player, the mini player and the system controls show the song of an episode. **Previous** and **Next** go to the
songs. The song list and the marks of the seek bar (item 7) are not in this task.

## Work

1. `EpisodePlaySongs` gives the shown song, the position for **Previous** and the position for **Next** through
   `shownSong`, `previous` and `next(position, duration)` of the binding. Give the raw player position, because the
   crate adds the tolerance before a start. Give null for an unknown duration. A null **Next** position means the next
   item of the queue. Write no Kotlin rule for the tolerance or the duration.
2. `PlaybackService` uses the songs of the current queue item only. A different current item removes them. A pause, a
   stop and a new start of the same item keep them.
3. The extras of the media item tell that the episode has songs. `transportSource` gives that value to
   `transportOnDemandSource`. With no songs, or before the value read ends, the value is null. Do not use the
   `hasSongs` value of a Library track, because the app does not read the songs of a private feed.
4. `nextQueue` and `previousQueue` of the service act for `PreviousNext.EPISODE_SONGS`:
   - **Previous** seeks to the position of the binding. It does not change the queue.
   - **Next** seeks to the position of the binding, or does the same as **Next** of a track.
5. `MainActivity` and `PlayerScreen` give `EPISODE_SONGS` the same buttons as `QUEUE_TRACKS`. The media session gets
   the commands of `transportLockCommands` and no skip button.
6. The service finds the shown song at each position, each seek, each end of a read and each change of the item. It
   writes the metadata with `replaceMediaItem` only when the shown song changes:
   - With a shown song, the title and the artist are those of the song. A missing artist gives no artist line.
   - The cover is the image of the song with the source index. A song with no image has the cover of the episode.
   - With no shown song, the metadata is that of `queueMediaItem`.
   - The queue identity, the candidates and the versions stay in the extras. The current source does not change.
7. The info menu, the Library state icon, **Up Next**, the playback log and the boost record of the item keep the
   episode. Examine each reader of `mediaMetadata.title` and `shownTrack()` for this.
8. The elapsed time and the duration stay those of the episode.
9. Change `AGENTS.md`: describe the controls and the shown song of an episode with songs. Describe only the present.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Songs of one play | extend | `app/src/main/java/org/rainbrook/rainbrook/boost/EpisodePlaySongs.kt` | It has the crate model. |
| Service | extend | `app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt` | It has the queue controls and the metadata. |
| Transport source | extend | `app/src/main/java/org/rainbrook/rainbrook/player/ScreenValues.kt` | It gives null for the songs. |
| Media item | extend | `app/src/main/java/org/rainbrook/rainbrook/player/MediaItems.kt` | It makes the queue item and its extras. |
| Session player | reuse | `app/src/main/java/org/rainbrook/rainbrook/player/QueuePlayer.kt` | It uses `transportLockCommands`. |
| Activity controls | extend | `app/src/main/java/org/rainbrook/rainbrook/MainActivity.kt` | It ignores `EPISODE_SONGS`. |
| Player screen | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerScreen.kt` | It has no button for `EPISODE_SONGS`. |

## Acceptance criteria

Mechanical. Write the tests before the code:

1. The songs object gives the known song in its payable range. It gives no song between the ranges, for an unknown
   song and before the read ends.
2. **Previous** more than 3 s after the start of a song gives that start. At 3 s or less, it gives the song before.
   In the first song and before it, it gives 0.
3. **Next** gives the start of the next song. In the last song, and for a start at or after the duration, it gives
   null.
4. An item with the songs value has the commands next and previous and no skip command. Without the value, an episode
   has the skips. A music track is a track in each case.
5. **Next** in the last song starts the next queue item. **Previous** in a song does not change the queue.
6. The metadata changes to the song and back to the episode. The media URI and the queue identity stay the same, and
   an equal shown song causes no `replaceMediaItem`.
7. A song with no artist gives no artist. A song with no image keeps the cover and the cover source of the episode.
8. The info menu input has the title and the identity of the episode while a song shows.

Visual, on the emulator with Episode 164 of Homegrown Hits:

1. The player, the mini player and the notification change to each song, and show the episode between the songs.
2. **Next** and **Previous** go to the songs in the player and in the notification.
3. A change of the shown song gives no gap in the sound. A person must examine this item.

## Choices, open for the operator

- The info menu and the Library state icon keep the episode while a song shows.
- After an app start with a stored queue, the episode has the skips and its own title until **Play**.

Operator choices, 2026-12-25:

- A manual boost in the 0.05 s before the start of a song pays the previous song. The binding has this rule.
- A duration of 0 or less is not known. **Next** then goes to the next song. The binding has this rule.

## Defect corrected, 2026-12-25

In the release build, **Next** of the app did nothing for an episode and for a music queue. The notification and the
headset worked. The listener of `QueuePlayer` was a proxy that compared method names, and R8 changes those names. The
activity then got the commands of the source player, which have no next item. `QueueListener` now has each callback,
and `QueuePlayerTest` examines it. Check a change of the player commands with the release APK also.

## Rules for the delegate

- Do not commit. Do not change `../musicindex-lib` or `vendor/`.
- Put each Gradle log in `build/`. Run only the unit tests of the changed classes. The main session runs the gate.
