# Live Task 009: The Main Control Of The Live Row

- Status: done on 2026-12-28.
- Owner: musicindex ADR 0140 R-LIVEROW-1 item 2 and Rainbrook ADR 0035 §Pause and Stop
- Prose rules: `/home/citizen/.agents/skills/asd-ste100/SKILL.md`. Read it first.
- Limits: do not commit. Do not start an emulator. Put no large file in `/tmp`, and delete your temporary files. Do not
  change `docs/`, `AGENTS.md`, `scripts/` or `vendor/`. The main session does that.

## Goal

While the stream of the live row plays, the button of the row agrees with the button of the mini player. It pauses an
HLS stream and stops an Icecast stream.

## Files to change

- `app/src/main/java/org/rainbrook/rainbrook/ui/FeedLiveRowView.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/LivePodcastRow.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/FeedPageScreen.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt`
- `app/src/main/java/org/rainbrook/rainbrook/MainActivity.kt`
- `app/src/main/res/values/strings.xml` and `app/src/main/res/values-fr/strings.xml`
- `app/src/test/java/org/rainbrook/rainbrook/ui/FeedLiveRowTest.kt`, and each test that calls a changed function

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Main control | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/MiniPlayer.kt | `controlIcon` gives the symbol of each `MainControl`. |
| Round button | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LivePodcastRow.kt | `PodcastPlayButton` gets the control in place of `playing`. |

## Rules

1. `PodcastPlayButton` gets `control: MainControl = MainControl.PLAY` in place of `playing`. `controlIcon(control)`
   gives the symbol. The TalkBack text is `play_named`, `stop_named` or the new string `pause_named`: "Pause, %1$s" in
   the two languages.
2. `FeedLiveRowView` gets `playingControl: MainControl?` in place of `playing`. It is null when the stream of the row
   does not play. With a value, the row shows **Playing** and the button of that control.
3. `FeedPageScreen` gets the same value in place of `liveRowPlaying`. The callback for the tap is `onLiveMainAction` in
   place of `onLiveStop`, and `onMainAction` in `FeedLiveRowView`.
4. `AppFrame` gives `state.control` when `liveRowPlays` is true, and null in the other cases. The tap calls the existing
   `mainAction`, which the mini player also uses. Remove `onStopLive` and `stopLive` from `AppFrame` and `MainActivity`.

## Mechanical criteria

1. `FeedLiveRowTest`: with the control of `playerScreen` for a playing `TransportSource` of an HLS stream, the row has
   one button, "Pause, TITLE", and its tap calls the main action one time.
2. `FeedLiveRowTest`: the same test for an Icecast stream gives "Stop, TITLE".
3. The two tests get the control from the binding function `playerScreen`, not from a fixed `MainControl`.
4. A tap outside the button calls no callback, for the two stream types.
5. The text tests of `en`, `fr` and `fr-CA` pass with the two controls.
6. The full unit test task passes.

## Checks

The index had no live item with an HLS stream on 2026-12-28. The emulator walk used a local test node that gives the
live index, with an HLS address in the live item of "Lightning Thrashes". The row and the mini player showed **Pause**.
**Pause** in each of them paused the stream, and the row then showed **Live now** and **Play**. With the live node, the
MP3 stream of the same item showed **Stop**, and **Stop** ended the playback.
