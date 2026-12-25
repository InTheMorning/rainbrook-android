# Task video-003: The Controls Of The Full Screen Video

- Status: done, with the operator checks open
- Date: 2026-12-24
- Owning decision: musicindex ADR 0165 R-VIDEO-2 items 5 to 7, at musicindex `a8727fa`
  (`~/build/musicindex/docs/adr/0165-*.md`)
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`
- Design rules: `~/.agents/skills/drunk-user-design/SKILL.md`

A delegate does not commit. It leaves the change in the working tree and reports it.

## Files To Read First

- `AGENTS.md`
- In `app/src/main/java/org/rainbrook/rainbrook/`: `ui/PlayerVideo.kt` (`FullScreenVideo`), `ui/PlayerScreen.kt`
  (the seek row, the main button and the call of `FullScreenVideo`) and `player/PlayerVideoState.kt`.
- `library/LibraryContent.kt`, near `isTouchExplorationEnabled`: the time that Android recommends for controls.
- `app/src/test/java/org/rainbrook/rainbrook/ui/PlayerVideoScreenTest.kt`

## Work

1. Move the seek row of `PlayerScreen` into one composable, `PlayerSeekRow`, in `ui/PlayerSeekRow.kt`. It has the
   slider, the draft position and the two time texts. `PlayerScreen` and full screen use the same composable. The look and
   the semantics of the player screen do not change. The colors are parameters only if the black layer needs them.
2. Full screen shows three controls on the picture: the play or pause button in the center, the seek row at the bottom,
   and **Close** in the top corner. The button uses `controlIcon`, `controlLabel` and `onMainAction` of the player
   screen, so the two screens agree. An item with no seek range has no seek row.
3. The three controls show and hide together (R-VIDEO-2 item 6). They show when full screen opens and after a touch on
   the picture. A touch while they show hides them, but only when item 4 permits it.
4. The controls hide after 3 seconds of playback. The time starts again after each use of a control. They stay in these
   conditions:
   - The item does not play, for example in a pause or during a wait for data.
   - The listener drags the seek bar.
   - Touch exploration of TalkBack is on.
   Give the 3 seconds to `getRecommendedTimeoutMillis` on Android 10 and up, with the flags for controls and text.
5. Put the rule of items 3 and 4 in one small state class in the package `player`, with no Android view and no clock of
   its own, so that a unit test can use it.
6. Put a dark layer behind the controls, so that white text and icons have sufficient contrast on a light picture.
   Each control has a touch area of 48 dp and stays out of the display cutout and the gesture area. The layout is
   correct in portrait, in landscape and with a font scale of 2.
7. Hidden controls are not in the semantics tree. The picture then has a click action with the label of the new string
   `show_controls`: "Show controls", and "Afficher les commandes" in `values-fr`. The slider keeps its TalkBack label
   and value.
8. The back action closes full screen also with hidden controls. The system bars stay hidden. `player-layout-task-001.md`
   gives the behavior of a turn of the phone.
9. Correct the paragraph about the video in `AGENTS.md`. Do not write history.

Do not add a dependency. Do not use the `PlayerView` of Media3, because the app has its own seek row.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Full screen layer | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerVideo.kt` | It gets the controls. |
| Seek row | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerScreen.kt` | It moves to its own file, and the two screens use it. |
| Time of the controls | reuse | `app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt` | It is the example for the time of Android. |
| Controls state | new | `app/src/main/java/org/rainbrook/rainbrook/player/VideoControls.kt` | Searched `app/src/main` and `~/build/musicindex-lib`. No code shows and hides controls after a time. |

## Acceptance criteria

Mechanical:

1. Unit tests of the state class: the open, a touch, the end of the time, a pause, a drag, a use of a control and
   TalkBack.
2. Semantics tests of full screen: the three controls show at the open and hide after the time. A touch shows them
   again. In a pause they stay. The button calls the action of the player, and the slider calls the seek.
3. The present tests of the player screen pass with no change to their expectations.
4. `LanguageTest` passes with the new string.

Visual, on the emulator and then for the operator:

1. The controls are easy to read on a light picture and on a dark picture, in portrait and in landscape.
2. The positions of full screen and of the player screen agree.

## Checks Of The Delegate

Run only the focused tests, from the repository root:

```bash
env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --no-daemon :app:testDebugUnitTest --tests '*Video*' --tests '*PlayerScreen*' --tests '*LanguageTest*'
```

The main session runs `scripts/check.sh`. Report the changed files, each decision that this file does not give and
each check that did not run.

## Results

- `scripts/check.sh` passed.
- Emulator, with a local test video: the controls show at the open, hide during playback and show after a touch. They
  stay in a pause. Portrait and landscape are correct. The two screens show the same position.
- The source line now uses the muted text color of the page headers, because its contrast was 3.29:1.
- TalkBack and a physical phone were not examined by the main session.
