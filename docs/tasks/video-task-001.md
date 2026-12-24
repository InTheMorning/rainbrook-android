# Task video-001: The Player Shows The Video

- Status: done, visual checks open for the operator
- Date: 2026-12-24
- Owning decision: musicindex ADR 0165 R-VIDEO-1, R-VIDEO-2 and R-VIDEO-3
  (`~/build/musicindex/docs/adr/0165-*.md`). The source line and the menu (R-SELECT-1 to R-SELECT-5) are not in this
  task.
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`
- Design rules: `~/.agents/skills/drunk-user-design/SKILL.md`

A delegate does not commit. It leaves the change in the working tree and reports it.

## Files To Read First

- `AGENTS.md`
- `app/src/main/java/org/rainbrook/rainbrook/MainActivity.kt`: it owns the `MediaController` and gives the state to
  `AppFrame`.
- `app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt`: it shows `PlayerScreen`.
- `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerScreen.kt`: `TrackArtwork` shows the cover at two locations,
  one for the compact layout and one for the usual layout.
- `app/src/main/java/org/rainbrook/rainbrook/player/QueuePlayer.kt`: the player of the media session.
- `app/src/test/java/org/rainbrook/rainbrook/ui/PlayerScreenTitleTest.kt` and `ui/SemanticsHarness.kt`: examples for
  the tests.

## Work

1. `MainActivity` reads three facts from its `MediaController`, in the listener and in `update`:
   - A picture track is in the current source: `currentTracks` has a supported track of the type video.
   - The size of the picture: `videoSize`, with `pixelWidthHeightRatio`.
   - The first picture of the current item is ready: `onRenderedFirstFrame`. A new media item, an error or a source
     with no picture track removes this fact.
   The media type of the item does not decide a fact (R-VIDEO-1 item 3).
   Put the facts and the rule "show the video" in one small state class in the package `player`. The class has no
   Android view, so that a unit test can use it.
2. Add one composable `PlayerVideo` in `ui/PlayerVideo.kt`. It draws the picture in a `TextureView` of `AndroidView`.
   The composable gives the view to the controller with `setVideoTextureView`. In the release step, it removes the view
   with `clearVideoTextureView`. When the composable goes away, only its own view is removed from the player. A subsequent view must stay
   attached.
3. When the source has a picture track, the cover square of the player shows `PlayerVideo`. It has the size, the shape
   and the position of the cover. The full picture shows with its own proportions on black bars. The app does not cut the
   picture. The cover stays on top until the first picture is ready (R-VIDEO-1 items 1, 2 and 4). Both layouts of
   `PlayerScreen` use the same code.
4. The mini player, the notification and the lock screen do not change (R-VIDEO-1 item 5).
5. A tap on the video opens full screen (R-VIDEO-2). The click label for TalkBack is the new string `full_screen`:
   "Full Screen", and "Plein écran" in `values-fr`. The cover has no tap action when no video shows.
6. Full screen is a black layer over all of the app, with the full picture in its own proportions. It hides the system
   bars and shows them again at its end. The back action and a **Close** button in the top corner close it. The button
   uses the string `close`, the glyph `close_default`, a touch area of 48 dp and a dark background with sufficient
   contrast. It stays visible and stays out of the display cutout.
7. Full screen stays open through a turn of the phone (`rememberSaveable`). The manifest has no orientation limit, and
   this task adds none. When the item has no picture track any more, full screen closes. After a turn, the controller
   connects again, and the layer must stay open during that wait.
8. The playback continues when full screen opens and closes, and when the app goes to the background (R-VIDEO-2 item 3
   and R-VIDEO-3). `PlaybackService` does not change for this step. When the app opens again, the picture shows again.
9. The display stays on only while a video plays and shows (`keepScreenOn` of the view).
10. Correct `AGENTS.md` in "The Present Work" with a short paragraph about the video.

Do not add a dependency. Do not write a label of a source, a menu or an order in Kotlin. Do not change the version of
Media3.

## Choices Of This Session, Open For The Operator

- Full screen has the **Close** button and no play controls. ADR 0165 gives no controls for it.
- The display stays on while a video plays and shows.
- With a locked phone orientation, the video does not turn. The app obeys the setting of Android.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Player screen | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerScreen.kt` | It owns the cover square. |
| Cover view | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/TrackArtwork.kt` | It shows until the first picture. |
| Media controller | extend | `app/src/main/java/org/rainbrook/rainbrook/MainActivity.kt` | It connects the app to the player. |
| Video view | new | `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerVideo.kt` | Searched `app/src/main` and `~/build/musicindex-lib`. No code shows a picture of the player. |

## Acceptance criteria

Mechanical:

1. A unit test of the state class: the video shows only with a picture track and a first picture. A new item, an error
   and a source with no picture track each show the cover.
2. A unit test: a picture of 1280 x 720 in a square of 240 dp gets 240 x 135 dp. A tall picture and a pixel ratio that
   is not 1 also keep their proportions.
3. A Robolectric semantics test of `PlayerScreen`: with a video, the cover square has a click action with the label of
   `full_screen`. With no video, it has no click action.
4. A Robolectric test: the back action closes full screen, and full screen stays open after a recreation.
5. `LanguageTest` passes with the new string.

Visual, on the emulator and then for the operator:

1. The full 16:9 picture shows in the cover square, with a bar above it and below it.
2. A tap opens full screen. After a turn of the phone, the picture is in landscape.
3. With a locked phone, the sound continues, and the lock screen shows the cover.

## Checks Of The Delegate

Run only the focused tests, from the repository root:

```bash
env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --no-daemon :app:testDebugUnitTest --tests '*PlayerVideo*' --tests '*PlayerScreenTitleTest*' --tests '*LanguageTest*'
```

The main session runs `scripts/check.sh`. Report the changed files, each decision that this file does not give and
each check that did not run.

## Results

On the emulator (API 37, 360 x 780 dp), the picture showed in the cover square with a bar above it and below it. Full
screen opened with a tap, turned with the phone, and closed with **Close** and with the back action. The picture also
showed in full screen during a pause, and again after the app was in the background.

The delegate looked at the lock screen. The main session did not. No check ran on a physical phone. The emulator needs
`setenforce 0` for H.264.
