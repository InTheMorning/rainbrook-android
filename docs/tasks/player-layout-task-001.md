# Task player-layout-001: The Player Screen Keeps Its Layout

- Status: done, with the visual check open
- Date: 2026-12-25
- Owning decision: musicindex ADR 0165 R-VIDEO-1 item 2, R-VIDEO-2 item 8 and R-VIDEO-4 (musicindex `3af8d79` and
  `09930e1`). ADR 0012 R-LOOK-5 gives the look in this app.
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

## Work

1. The seek row has a slot of constant height in each transport state.
2. A blurred copy of the cover fills the square behind a video. With no cover, the card fill shows.
3. A turn to landscape opens full screen while the item has a picture, and a turn to portrait closes it.
4. The cover square uses the content width. Only the height can make it smaller.

## The cause of the small cover

`PlayerScreen` had a fixed limit of 240 dp for the artwork, and a padding of 24 dp. An empty cover had no fill, so only
its symbol showed.

## The measured values

The values before the change come from the code. The values after the change come from the emulator shots of a station
with no cover, with the status bar in the window.

| Window | Cover before | Margin before | Cover after | Margin after |
| --- | --- | --- | --- | --- |
| 360 x 640 dp | 240 dp | 60 dp | 188 dp | 86 dp |
| 412 x 893 dp | 240 dp | 86 dp | 380 dp | 16 dp |

On the small phone, the height is the limit. All controls show with no scroll.

## Choices

- The status, **Live now** and the source line share one line. Choice of this session, open for the operator.
- The title has one line when the height is small. Choice of this session, open for the operator.
- The three conditions of a turn in R-VIDEO-2 item 8 are choices of the orchestrator, open for the operator.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Seek row | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerSeekRow.kt` | It keeps its slot when it is empty. |
| Cover view | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/TrackArtwork.kt` | It gets the blurred form. |
| Video view | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerVideo.kt` | It draws the picture above the blurred cover. |
| Cover blur | new | `app/src/main/java/org/rainbrook/rainbrook/cover/BlurredCover.kt` | Searched `cover/`, `ui/` and Coil: no blur exists. The blur of Compose needs Android 12, and the app starts at Android 8. |
| Full screen state | new | `app/src/main/java/org/rainbrook/rainbrook/player/FullScreenState.kt` | Searched `player/` and `ui/`: the state was one flag with no turn. |
| Player layout | new | `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerLayout.kt` | Searched `ui/`: the sizes were fixed values in `PlayerScreen.kt`. |

## Acceptance criteria

Mechanical:

1. `PlayerPositionsTest` compares the position of each control and text between Icecast and HLS. It uses a small phone, a
   large phone, landscape and a font scale of 2.
2. `PlayerLayoutTest` gives the cover width of the content width, and a smaller cover only for a small height.
3. `FullScreenStateTest` has the turn to landscape, the turn to portrait and **Close** in landscape.
4. `BlurredCoverTest` examines the blur. `PlayerVideoScreenTest` finds the cover square behind the picture and does a
   turn of the phone.
5. `scripts/check.sh` passes.

Visual, open for the operator:

1. The blurred cover behind a wide and a tall picture, in light and in dark.
2. The turn of a real phone while video plays. The emulator check used the rotation setting.
