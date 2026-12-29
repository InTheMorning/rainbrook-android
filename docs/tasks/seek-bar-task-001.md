# Seek Bar Task 001: The Tall Seek Bar And The Lens

Owner: musicindex ADR 0176 R-MOODBAR-2, R-MOODBAR-3 and R-SEEKZOOM-1.
Status: done, except the visual check by the operator.

## Goal

The player screen has the tall seek bar with the glass cursor. A long press opens a lens above it for a precise seek. The
colors of the moodbar are not part of this task.

## Files to read

- `/home/citizen/.agents/skills/asd-ste100/SKILL.md` for each comment and text
- `/home/citizen/.agents/skills/drunk-user-design/SKILL.md`
- `/home/citizen/build/xcode/rainbrook/Rainbrook/Core/SeekPress.swift` and
  `/home/citizen/build/xcode/rainbrook/Tests/RainbrookCoreTests/SeekPressTests.swift`. The gesture values and the lens
  texts of the two apps agree with this code.
- `/home/citizen/build/musicindex/docs/adr/0176-the-phone-seek-bar-is-a-moodbar-from-one-audio-cache.md`: R-MOODBAR-2,
  R-MOODBAR-3, R-SEEKZOOM-1
- The mockup `/home/citizen/build/musicindex-research/research_notes/ui-design/mockups/seekbar-moodbar/live.html`. Use
  design A (`data-mode="A"`) and its sizes. The operator accepted design A and the glass cursor.
- `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerSeekRow.kt`, `ui/PlayerScreen.kt`, `ui/PlayerVideo.kt`,
  `ui/AnimationSettings.kt`, `ui/SuiteColors.kt`, `audio/AudioSourceFactory.kt`
- `app/src/test/java/org/rainbrook/rainbrook/ui/EpisodeSongUiTest.kt`, `ui/TalkBackSemanticsTest.kt`

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Seek row | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PlayerSeekRow.kt | The player gets the tall bar. The full screen keeps the present bar. |
| Reduce Motion | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/AnimationSettings.kt | `rememberReduceMotion` stops the movement of the lens. |
| Colors | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/SuiteColors.kt | The gray bar uses existing tokens. |
| Seek gesture | new | app/src/main/java/org/rainbrook/rainbrook/ui/SeekGesture.kt | Searched `ui/` and `player/`. No component has a long press that continues as a drag. |
| Lens | new | app/src/main/java/org/rainbrook/rainbrook/ui/SeekLens.kt | Searched `ui/`. No component shows a part of a time line at a larger scale. |

## Rules

1. `PlayerSeekRow` gets a parameter for the look: the tall bar for `PlayerScreen`, and the present thin bar with its knob
   and its gestures for `FullScreenVideo`. The mini player and the full screen do not change.
2. The tall bar is 28 dp high in the present area of 48 dp, with a corner radius of 6 dp. `seekSlotHeight()` does not
   change. The bar is the same height for each source.
3. The bar has two kinds: `GRAY` and `PLAIN`. `PLAIN` has the present colors (`primary` and `button-fill`). `GRAY` has
   `onSurfaceVariant` before the cursor and `button-fill` after it. A queue item that is one audio file gets `GRAY`, also
   with a download.

   A station, a live item, an HLS source and an item with a picture track get `PLAIN`. Use one function
   for "is one audio file" in the router of the audio cache and here.
4. The cursor is 18 dp wide and 40 dp high, with a radius of 6 dp. It has a translucent white fill, a border and a small shadow.
   It has a vertical line of 1.5 dp at the position. The bar shows through the glass and is a little brighter there. The
   line and the border stay visible on a light bar and a dark bar, in the light and the dark theme. When the system
   contrast is high (`UiModeManager.getContrast` of 0.5 or more, API 34), the fill is opaque.
5. The center of the cursor goes from the start edge to the end edge of the bar. The song marks stay below the bar, 8 dp
   high, and nothing hides them. A right-to-left layout has the bar in the opposite direction, as at present.
6. Keep the Material 3 `Slider` in the tall look for the semantics, the TalkBack steps, the keyboard and
   `stateDescription`. The new gesture gets the touch before the slider, and the slider then gets no touch.
7. `SeekGesture` is a class with no Compose type. It gets the pointer events in dp with their times, the bar width, the
   range and "lens permitted". It gives the state `Idle`, `Drag(position)` or `Lens(position, start)` and the final seek:
   - A press shows the position at the finger. A release seeks to it.
   - A press that stays within 8 dp for 400 ms opens the lens. The start is the position at the
     finger when the lens opens.
   - More movement is a drag, and the lens does not open in that press. A drag puts the position below the finger.
   - In the lens, the position is the start plus the movement from the point where the lens opened, with 30 s for the
     bar width. It stays in the range of the item. For an item shorter than 30 s, the window is also 30 s.
   - A cancel gives `Idle` and no seek. A second finger changes nothing.
   - The gesture keeps the media ID and the duration of the touched item from the press to the end. The lens uses only
     this duration, never the duration of the item that plays now.
   - A new media ID, a change of the range to none and the removal of the row cancel the gesture. The lens closes, and
     the new item continues with no seek. The remaining part of that touch does nothing.
   - The release gives the touched media ID with the position. `MainActivity.seek` compares it with
     `player.currentMediaItem?.mediaId` immediately before the seek, and a different ID gives no seek. Do the same for
     the full screen bar.
8. The lens is permitted when `SeekRange.ITEM` applies, the duration is known and the source has no window. It is not
   permitted for a station or a live item. There, a long press stays a usual press.
9. A vertical movement of more than the touch slop before a horizontal movement keeps the present behavior: the parent
   scrolls or closes the player, and the bar does not seek. When the lens is open or a drag started, the parent does not
   scroll, and the drag that closes the player does not start. `PlayerScreen` reads touch events in the `Initial` pass,
   so it needs this state.
10. The lens is a `Popup` that gets no focus and no touch. Its bottom is 22 dp above the bar, its width is the bar plus
    12 dp on each side, and it stays inside the window, also in landscape and at a font scale of 2.0. It has the surface
    color of a menu, a radius of 16 dp, a thin border and a small triangle that points at the position. It contains:
    - The time with tenths, for example `1:23.4`, 28 sp, with digits of equal width. Next to it is the change from the
      start, for example `+0.4 s`. The change uses the minus sign and the decimal sign of the label language.
    - The bar of the window, 64 dp high, with the same colors as the seek bar. It is empty before the start and after the
      end of the item. The cursor, 22 dp by 76 dp, stays in the center.
    - Time marks each 5 s, only in the range of the item. They do not cover each other at a large font.
11. While the lens is open, a frame of 2 dp on the seek bar shows the window. The times below the bar show the new
    position. The top bar, the artwork, the texts and the buttons are dim: draw the page color over them with an alpha
    of 0.7, because a video surface ignores the alpha of a view. The dim changes in 180 ms.
12. With Reduce Motion, the lens and the dim show and go away with no animation.
13. The lens opens with `HapticFeedbackType.LongPress`.
14. The lens has no semantics, and TalkBack does not read it. The semantics of the bar do not change.
15. Give the drawing function of the bar one input for the colors of a time range, only if part 3 can use it with no
    extra code now. Do not add an unused parameter.

Do not calculate a color. Do not add a dependency. Put each text with a unit in the string resources of `en` and `fr`.

## Tests

Mechanical, with Robolectric and Compose, as the present tests:

1. `SeekGestureTest`: a tap, a drag, a hold, a hold with 8 dp and with 9 dp of movement, the movement of the lens, the
   limits at 0 and at the end, a cancel in each state, and "lens not permitted". Port each case of `SeekPressTests`,
   with the same numbers and texts.
2. A Compose test of `PlayerSeekRow`: a hold opens the lens, a move and a release give one `onSeek` with the correct time,
   and a canceled touch gives no `onSeek` and closes the lens. A tap and a drag give one `onSeek` at the release. A
   station with a window opens no lens.
3. The semantics of the bar are the same as before the change: the label, the state, the range and `setProgress`.
4. The slot has the same height for `GRAY`, `PLAIN` and a source with no range. The full screen has the thin bar.
5. The player does not close and does not scroll during a lens with a vertical movement of 100 dp.

6. An item change to a shorter item during a hold and during a drag: no exception, the lens closes, and the subsequent
   move and release give no `onSeek`. A release with the ID of an item that does not play now gives no seek.

Visual, open until the check on the emulator and by the operator: the cursor on the two kinds of bar in the two themes,
the lens at the two ends of the bar, landscape, and a font scale of 2.0.

## Checks

Use Gradle with `GRADLE_USER_HOME=$PWD/build/gradle-home`, `GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches`,
`ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process` and
`--project-cache-dir build/gradle-home/project-cache --offline`. Run the new tests and the present tests of the player
screen. Do not commit. Do not change `AGENTS.md` or an ADR. Report each rule that you did not do.

## Results

- The gate passed on 2026-12-29.
- Emulator, release APK: the lens opened after the hold, and the release continued the playback at the shown time.
- Emulator: a canceled touch gave no seek. The lens stayed in the screen at the two ends of the bar.
- Emulator: the lens fitted in landscape and at a font scale of 2.0. The cursor was visible in the two themes.
- Emulator: Track 1 ended during a hold. The lens closed, and Track 2 started at 0:00. The remaining touch gave no seek.
- Session choice: the lens has a thin border and no shadow. The popup window cut the shadow, and the shadow did not show
  in the dark theme.
- The operator can feel the vibration only on a real phone. That check is open.
