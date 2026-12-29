# Seek Bar Task 004: A Setting For The Look Of The Seek Bar

Owner: musicindex ADR 0176 R-MOODBAR-2 (`~/build/musicindex/docs/adr/`). Operator decision, 2026-12-29: the look of the
seek bar is a setting. The website session records it there.
Operator decision, 2026-12-29: the default is **Plain**.

Write all prose with `~/.agents/skills/asd-ste100/SKILL.md`. Do not commit.

## Goal

The Playback screen has the setting **Seek bar** with **Colors** and **Plain** (default). With **Plain**, each track has
the bar of a station, with no colors.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Settings store | extend | `app/src/main/java/org/rainbrook/rainbrook/player/QueueSettingsStore.kt` | It holds the settings of the Playback screen, with `PlayButtonAction` as the example |
| Setting state | extend | `app/src/main/java/org/rainbrook/rainbrook/player/PlaybackCenter.kt` | `playButtonAction` is the example |
| Setting row | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/CardRows.kt` | `CardMenuRow` |
| Bar look | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerSeekRow.kt` | `SeekLook.PLAIN` is the bar of a station |

## Changes

1. `SeekBarStyle` (package `player`) has `COLORS` ("colors") and `PLAIN` ("plain"). The key is
   `rainbrook.player.seekBar`. A missing or unknown value gives `PLAIN`.
2. `PlaybackCenter.seekBarStyle` and `setSeekBarStyle` follow `playButtonAction` and `setPlayButtonAction`.
3. The Playback screen shows the row after **Play button**. The texts are in the table below. Update both string files.
4. `PlayerScreen` gets the style as a parameter with the default `PLAIN`, and `AppFrame` gives the state. With `PLAIN`,
   `look` is `SeekLook.PLAIN` for each item. The bar changes at once, also while an item plays.
5. Do not change the lens, its touch rules or `PlayerSeekRow.kt`. With `PLAIN`, the lens of a track stays and has no
   colors. With `PLAIN`, `Moodbars` calculates no colors. The audio cache, the preload and the stored records do not
   change. After a change to `COLORS`, `Moodbars` calculates the current track from the cache.

| Text | English | French |
| --- | --- | --- |
| Name | Seek bar | Barre de lecture |
| First value | Colors | Couleurs |
| Second value (default) | Plain | Simple |
| Help | Colors shows the sound of the track in the seek bar. | Couleurs montre le son de la piste dans la barre de lecture. |

## Acceptance criteria

Mechanical:

1. A store test proves the default, an unknown value, a value of an incorrect type and the two stored texts.
2. A Playback screen test selects **Colors** and finds the stored value. It proves the position after **Play button**.
3. A player test proves that a track with mood parts draws colors with `COLORS` and the plain bar with `PLAIN`. It also
   proves that a change of the value changes the bar with no new item. Use the present methods of `PlayerSeekRowTest.kt`.
4. The focused tests pass. The main session runs the full gate.

Visual, for a person: the setting row, and the plain bar on a track.

## Open for the operator

The name, the two value names, the French text, and the rule that the app calculates no colors with
**Plain** (orchestrator choice, 2026-12-29, for the battery).
