# Task quality-001: The Group Quality Of The Source Menu

- Status: done. The visual checks are open for the operator.
- Date: 2026-12-24
- Owning decisions: musicindex ADR 0165 R-SELECT-7, R-SELECT-1, R-SELECT-3 and R-SELECT-5, ADR 0140 R-STATION-3 item 5
  and ADR 0150 R-SOURCEORDER-2 item 6. All are in musicindex `76eb599`.
- The binding is musicindex-lib `be8b444`. Its packet is `docs/tasks/media-source-task-004.md` of that repository.
- Prose rules: `/home/citizen/.agents/skills/asd-ste100/SKILL.md`

The binding gives the entries, the labels, the URL and the maximum bitrate. The app reads the playlist, plays the URL
and draws the menu. The app has no rule for the selection of a variant.

Paths without a prefix are below `app/src/main/java/org/rainbrook/rainbrook/`. The generated binding is in
`build/musicindex-ffi/`. Read `Quality`, `newQuality`, `QualityMenu`, `QualityEntry`, `HlsPlayback`, `HlsVariant`,
`SourceSelection`, `SourceInput.TrySameSource` and `StationEvent.SelectQuality` there before you write code.

## Facts From Media3 1.11.1

- `setMaxAudioBitrate` limits only audio tracks, and `setMaxVideoBitrate` limits only video tracks. A stream with a
  picture thus needs the two limits (`TrackSelectionParameters.java`, `DefaultTrackSelector.java`).
- A track with no bitrate value is in the limits. A separate audio rendition can thus play.
- When no track is in the limits, the selector can exceed them. This is the default.

## Work

### Part 1: The stream

1. `StreamResolver.resolve(url, masterText, quality: Quality?)` replaces the parameter `maximumBandwidth`. It calls
   `quality.playback(url, variants)` for each source, with an empty list when the source has no variants.
   - With a result, `PlaybackStream` gets its `url` and its `maximumBitrate`.
   - With no result, the behavior does not change: the URL as it is, with the maximum of the usual quality.
   - `PlaybackStream` also gets `variants`.
2. `quality.playback` changes the state. Call `resolve` only on the main thread. Only `MasterPlaylistReader.read` runs
   on `resolver`.
3. One function in `PlaybackService` sets the maximum audio bitrate and the maximum video bitrate of a
   `PlaybackStream`. It replaces the five copies of `setMaxAudioBitrate`. With no maximum, it removes the two limits. A
   queue item also gets no limits.

### Part 2: The state of one play

1. Each new play of a station or a live item makes one `Quality` with `newQuality(item, storedBandwidth,
   StreamResolver.MEDIUM_MAXIMUM_BANDWIDTH)`. The new plays are `onAddMediaItems`, `playStation` and
   `reloadStationOnPlay`. A new source of the same play keeps its `Quality`.
2. The item kind is `LIVE_ITEM` for a media ID with the prefix `live:`, `FEED_STATION` for a station from a feed, and
   `TYPED_STATION` for each other station. `updatePlayingSources` uses the same function.
3. `stationMediaItem` puts `StationPlay.selectedBandwidth` in the extras of the item, and one function reads it.
   `StationRow` does not have this value. For a typed station, `reloadStationOnPlay` thus gets its `StationPlay` from
   `StationsModel.shared.play`. For a station from a feed, `reloadStationOnPlay` keeps its present path.
4. `PlayingSource` gets the optional `QualityMenu`, and `selection` gives it to `sourceSelection`. The `Quality` is made
   before the player changes its item. `PlayingSources` thus holds it with its media ID until `start` of that item.
5. A selection changes the state in the `Quality` object, and the object stays the same. Add a counter to
   `PlayingSource`, so that the flow gives a new value and the menu shows the new check mark.
6. When the trial goes to a different URL, the variants are empty until the playlist of that URL is read.

### Part 3: The selection and a failure

1. `PlayingSources.selectQuality(play, entry, language)` checks the play and the entry, as `select` does. An entry with
   the check mark does nothing. Then it calls `select` of the `Quality`.
2. `PlaybackService.chooseQuality` then does these steps:
   - For a typed station, it sends `StationEvent.SelectQuality` with the bandwidth of the variant, or null for the usual
     quality.
   - It sends `SourceInput.TrySameSource` to the trial and plays the result with `playSource`. With no trial, it makes a
     trial of the current candidates.
   - The recovery starts again, as in `chooseSource`. The play is not a new play of the item, and it continues at the
     live position.
3. `nextSource` and `recoverySource` first call `failed()` of the `Quality`. When it gives true, they send
   `TrySameSource`. When it gives false, they do the present steps. A track has no `Quality`.
4. `chooseSource` calls `sourceChanged()` after a successful selection.
5. Two quick selections: only the last playlist read changes the player.
6. After a failure of the selected quality, the next Play of a typed station uses the stored value again.
   `stationNeedsReload` gets this condition: a typed station stopped after `failed()` was called in this play.

### Part 4: The menu

1. `ui/PlayerSourceLine.kt` shows the group `qualityTitle` with `qualityEntries` below the other groups. It shows only
   when it has entries. Use the same composable for the title and the row of each group.
2. A tap gives the entry through `PlayerScreen`, `AppFrame` and `PlaybackCenter`, on the path of `onSelectSource`.
3. The line can show with no entry in **Formats** and **Versions**. It then shows `qualityTitle`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Stream resolver | extend | `app/src/main/java/org/rainbrook/rainbrook/StreamResolver.kt` | It reads the variants of a master playlist. |
| Source state of a play | extend | `app/src/main/java/org/rainbrook/rainbrook/player/PlayingSources.kt` | It holds the play and the entries. |
| Source trial | extend | `app/src/main/java/org/rainbrook/rainbrook/player/SourceOrder.kt` | It needs the input for the same source. |
| Station media item | extend | `app/src/main/java/org/rainbrook/rainbrook/player/MediaItems.kt` | It keeps the facts of a station in extras. |
| Source menu | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerSourceLine.kt` | It draws the groups. |

## Acceptance criteria (mechanical)

1. `StreamResolver` gives the master URL and the maximum bitrate for a variant with a separate audio playlist, for the
   usual quality and for a stored bandwidth. For the other cases of `hls-cases.json`, the result does not change.
2. A stored bandwidth of a typed station selects its variant. A station from a feed and a live item use the usual
   quality.
3. After a selection, the check mark moves, and the flow gives a new value. A track has no group.
4. A selected quality fails: the trial gives the same URL with the usual quality, then the next source. This is true
   before and after the first audio.
5. The extras of the station item keep the selected bandwidth. An item with no value gives null.
6. The menu shows the title and the entries of the group, and a tap gives the entry.
7. `stationNeedsReload` is true for a stopped typed station after a failed quality.

## Acceptance criteria (visual)

For the operator: ADR 0165 visual check 10.

## Results Of The Emulator Walk

- A typed station showed the groups **Formats** and **Quality**. A selection moved the check mark and played. The
  selection stayed after a restart of the app.
- A public Apple test stream has video variants with a separate audio playlist. With **Usual quality** and with a selected
  variant, the picture showed and Android had an active audio track. No person listened to the sound.
- That stream is a recording, not a live stream.
- With the master playlist, the player plays the selected variant, also on a slow network. The orchestrator selected this
  on 2026-12-24, and it is open for the operator.
- The Tears of Steel test stream of Unified Streaming has eight video variants, with H.264 and HEVC. Its picture shows the
  name of the variant. For each of the six entries in the walk, the picture agreed with the check mark.
- A maximum bitrate with `setForceHighestSupportedBitrate` is not sufficient. Media3 compares the picture size and the
  codec before the bitrate. The entry **750p · 2,469 kbps** then played 3360 x 1500, because that variant has a lower bitrate.
- On the Apple stream, **1080p · 4,805 kbps** plays 768 x 432 on the emulator. The log refuses 1080p at 60 fps on the two
  H.264 decoders, and each 60 fps size on the first decoder. No physical phone was available.
- With 480 kbps for a variant of 2,469 kbps, the player waited for data many times and kept the variant.
- With almost no network, the app tried the usual quality after approximately 70 seconds, then showed the error.
- Play after that error first kept the usual quality. The media session calls `prepare()` before `play()`, so the
  condition of Part 3 step 6 did not find a stopped station. `QueuePlayer` now keeps the stopped state. After the
  correction, Play used the stored quality.
- A station with one variant shows no group **Quality**.
- After Stop, a selection does not start the station. The next Play uses the selection.
- Not examined on a screen: the three groups at the same time, a live item and a station from a feed.

## Checks

Run focused tests with `bash /tmp/claude-1000/f.sh :app:testDebugUnitTest --tests '*Name'`. The log is
`build/pm-focus.log`. If the script does not run in your sandbox, report that. Do not run `scripts/check.sh` or the
emulator. Do not change `build/musicindex-ffi/`, `AGENTS.md` or `docs/`. Do not run the binding script. Put temporary
files of more than 100 MB in `build/`, not in `/tmp`. Write comments in Simplified Technical English. Do not commit.
