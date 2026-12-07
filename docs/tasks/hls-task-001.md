# Task hls-001: Play An HLS Station With The Shared Variant Selection

Date: 2026-12-07. Source: the brief `research_notes/client-apps/android-hls-brief.md` in
`~/build/musicindex-research` (revision dec9949), and the orchestrator message of 2026-12-07. The operator approved
the brief on 2026-12-07. Owners of the rules: Rainbrook ADR 0017 (station data), ADR 0020 (variant selection and
live offset) and ADR 0030 (the segment frame), and musicindex ADR 0117 R-CORE-6 (no Kotlin copy of a shared rule).
Example app: `~/build/xcode/rainbrook/Rainbrook/RadioPlayer.swift` `resolveStreams` and `startPlayer`.

## Goal

The app has one station list with two stations: the HeyCitizen Icecast stream and the HLS test station. The
operator selects a station on the screen. For an HLS station, the service reads the master playlist, the crate
selects the variant, and the player plays that variant. The relay display of an HLS station follows the segment
frames through `IcySync`, as the Icecast station follows its ICY text.

## Rules For The Delegate

- Write prose and comments in Simplified Technical English: `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- Do not commit. Leave the change in the working tree. The main session reads the diff and commits.
- Do not parse a playlist or select a variant in Kotlin. Give the text to `hlsMasterVariants` and the variants to
  `hlsSelectVariant`.
- Do not make an architecture decision. Stop and report.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| HLS variant selection | reuse | vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt | `hlsMasterVariants` and `hlsSelectVariant` of `stream/src` at d6dc955. |
| Segment frame parse | reuse | app/src/main/java/org/rainbrook/rainbrook/IcyMetadataReader.kt | It gives `segmentFrameParse` of the first TXXX value to `IcySync`. |
| Display sync | reuse | app/src/main/java/org/rainbrook/rainbrook/relay/TrackDisplayModel.kt | No change. A new station gets a new model. |
| Player service | extend | app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt | It resolves the stream of the station and starts the relay of that station. |
| Station data | extend | app/src/main/java/org/rainbrook/rainbrook/Station.kt | One list of stations replaces the one station. |
| Master playlist read | new | app/src/main/java/org/rainbrook/rainbrook/MasterPlaylistReader.kt | Searched `relay/HttpUrlConnectionTransport.kt` and `~/build/musicindex-lib`: the transport `get` reads the full body with no size limit, so the read of an Icecast address does not stop. The crate has no HTTP client (musicindex ADR 0121 R-IO-1). |

## Files To Change

1. `Station.kt`: `data class Station(id, name, streamUrl, relayAddress)` with the list `Station.all` and
   `Station.byId`.
2. New `StreamResolver.kt`: gives the `PlaybackStream` of a stream URL from the master text, through the crate.
3. New `MasterPlaylistReader.kt`: reads the text of a URL. The read stops at the first byte that does not agree
   with `#EXTM3U`, after 65536 bytes, or after 5 seconds.
4. `PlaybackService.kt`: a `MediaSession.Callback` resolves each media item off the main thread. The item gets the
   variant URL and the live offset. The relay uses the address of the station of the media item, and starts again
   when the station changes.
5. `MainActivity.kt`: a station selector. A tap on a station selects it and starts its playback (ADR 0017).
6. `gradle/libs.versions.toml` and `app/build.gradle.kts`: `media3-exoplayer-hls` 1.11.1.
7. `scripts/build-musicindex-ffi.sh`: copy `stream/cases/hls-cases.json` for the tests.

## Acceptance Criteria

Mechanical:

1. `StreamResolverTest` gives, for each `variants` case of `hls-cases.json`, the variant that `hlsSelectVariant`
   selects with the Medium maximum. A media playlist and a failed read give the URL as it is with that maximum.
2. `TrackDisplayModelTest` gives the display state from a segment frame value: the frame of a play ID releases the
   relay state with that play ID.
3. `scripts/check.sh` passes.

Visual (a person examines these on a device or on the emulator):

1. The HLS station plays, and the screen shows the relay song.
2. A song change changes the display at the time that the listener hears it.

Result: the operator completed the two checks on the host emulator on 2026-12-07, with the debug APK of commit
98123bd. Each check passed.

## Operator Choices

- Operator choice: the variant maximum is Medium, 120000 bit/s, the default of ADR 0020. The app has no quality
  setting yet. Open: a quality setting.
- Operator choice: the live offset is 30 seconds, the default of ADR 0020, with a playback speed of 1.0. Thus the
  offset applies at the start only. Open: an HLS buffer setting.
- Operator choice: the forward buffer stays at the Media3 default (50 seconds). It is more than the offset, so the
  buffer fills to the live edge. This is an inference from the `DefaultLoadControl` defaults.
- Operator choice: the second station is the test station
  `https://radio.heycitizen.xyz/hls/heycitizens_test_radio/live.m3u8` with the relay event
  `https://api.musicindex.org/v1/liveitems/Nx7Pcae5FVqzwZtMDZiXFw`. Its segments carry the musicindex segment
  frame. Bastone HLS has no segment frame.
- Operator choice: the station list is fixed in the code. The ADR 0017 station editor is not in this task.
