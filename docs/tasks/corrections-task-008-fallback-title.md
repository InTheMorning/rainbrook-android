# Corrections Task 008: The Fallback Title Comes From The Lib

Owner:

- Rainbrook ADR 0028 item 4, for the title of a station with no track
- musicindex ADR 0117 R-CORE-1

Source: a message from the orchestrator session on 2026-12-23. The lib part is `docs/tasks/stream-task-002.md` in
`~/build/musicindex-lib` at `8fa68ef`.

Status: complete.

## Files

- Change: `scripts/build-musicindex-ffi.sh` (only `lib_revision`),
  `app/src/main/java/org/rainbrook/rainbrook/player/LiveDisplay.kt`,
  `app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt` and
  `app/src/test/java/org/rainbrook/rainbrook/player/StationMediaItemTest.kt`.
- Do not change other files. Do not commit. Do not start an emulator.
- Write comments in the language of `~/.agents/skills/asd-ste100/SKILL.md`.
- Put no build output in `/tmp`. Stop each daemon that you start.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Track lines | reuse | scripts/build-musicindex-ffi.sh | The new pin gives `trackLinesSelect` and `trackLinesWithStation` with `fallbackTitle`. |
| Live display | extend | app/src/main/java/org/rainbrook/rainbrook/player/LiveDisplay.kt | `streamDisplayMetadata` gives the metadata of each stream. |
| Service display | extend | app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt | `showTrack` and `updateDisplay` read the view of the crate. |

## Design

1. Set `lib_revision` to `8fa68efe1c0ccee11711bdfb83bcaee0fb755d11`. Then run `scripts/build-musicindex-ffi.sh`, so that
   the Kotlin binding has the new functions.
2. The fallback title of a stream is the title of the live item, or the name of the station. A station with no name in
   its extras keeps `app_name`. One function gives this title, and each call of `DisplaySession.view` and
   `trackLinesSelect` in the service uses it.
3. The parameter `stationName` of `streamDisplayMetadata` becomes `fallbackTitle`. The function gives `track` directly to
   `trackLinesWithStation`, with no call of `trackLinesSelect` and with no copy of the title rule.
4. The result `null` of the lib is "no track". Do not compare a title to find it.
5. For Socket.IO, `showTrack` gives `trackLinesSelect(socketTrack, icy, fallbackTitle)` with no condition around it. The
   result `null` is "no track".
6. A live item keeps its title, its feed title and its cover when the lines are `null` or the value ended. A relay
   track of a live item with an artist and no title shows the title of the live item.

## Tests

`StationMediaItemTest`, with the real binding:

- A station with no track shows the station name, or the title of its identity when it has one.
- An ended value with no identity title shows the station name, with no artist and no song artwork. The present last
  assertion of `aValueEndUsesTheStationIdentityWhenAvailable` states the old rule. Correct it.
- A live item with a relay track that has no data keeps its title, feed title and cover. Make the lines with the
  binding from a relay track with no data.
- A live item with a relay track that has an artist and no title shows the title of the live item and that artist.
- A station with the same relay track shows the station name and that artist.

## Checks

Mechanical: the unit tests of `StationMediaItemTest`. The main session runs `scripts/check.sh`.

Visual, on the emulator in the main session: a station with no track shows its name on the player.

## Results

- `scripts/check.sh` passed on 2026-12-23, with 738 unit tests and 0 failures.
- Emulator on 2026-12-23: a station with a silent stream and no track shows its name in the mini player, on the player
  screen and in the notification. The notification shows "Live radio" as the artist. A station with ID3 text shows the
  track.
- Not seen on the emulator: an ended value and a live item whose relay track has no data. The unit tests examine the
  two cases.
