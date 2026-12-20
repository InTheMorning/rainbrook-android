# Task walk-fixes-001: The Copy Confirmation And The Playback Failure Text

Date: 2026-12-20. Source: the orchestrator session, after the agent walk at `76abb49` (findings A and C in
[info-menu-001 §Walk](info-menu-task-001.md#walk)). Finding B, the 404 of a station song from a podcast feed, belongs
to musicindex-lib. This task does not change it.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Info button and copy label | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PlayerInfoMenu.kt | The label gets an API condition. |
| Playback state mapping | extend | app/src/main/java/org/rainbrook/rainbrook/PlaybackState.kt | A player error and a load error get the lib text. |
| Playback failure text | reuse | /home/citizen/build/musicindex-lib/api/src/player/transport.rs | `PlaybackState::status_text` gives "Cannot play the stream" for `Failed`. The binding exports it as `playback_status_text`. |

## A. The Copied Label

The Android guide "Copy and paste" (page `developer.android.com/develop/ui/views/touch-and-input/copy-paste`,
section "Provide feedback when copying to the clipboard", read on 2026-12-20) states:

- "Starting in Android 13, the system displays a standard visual confirmation when content is added to the
  clipboard."
- Subsection "Avoid duplicate notifications": "In Android 12L (API level 32) and lower, we recommend alerting users
  when they successfully copy by issuing visual, in-app feedback, using a widget like a `Toast` or a `Snackbar`, after
  copying." and "To avoid duplicate displays of information, we strongly recommend removing toasts or snackbars shown
  after an in-app copy for Android 13 and higher."

Change: `showsInAppCopyFeedback(sdk)` is true only for API 32 and lower. `PlayerInfoMenu` shows the "Copied" label
only when it is true. The `stateDescription` of the Info button for TalkBack stays on each API, because it is not a
visual confirmation.

## C. The Playback Failure Text

Before this task, `PlaybackState.Failed` got the Media3 `errorCodeName` for a player error, and the text
`ERROR_CODE_NO_AUDIO` for a load error with no audio. The player screen shows the message of `Failed` as its status
(musicindex-lib `api/src/player/screen.rs`, `player_screen`).

Places examined for an existing text:

- musicindex-lib `api/src/player/`: `transport.rs` has `status_text` with "Cannot play the stream" for `Failed`.
  `limits.rs` has the drop limit and stall texts. They are for the limits only.
- musicindex-lib `ffi/src/player.rs`: `playback_status_text` and `playback_error_message` export the two values.
- The app: `PlaybackState.kt`, `PlaybackService.kt` and `res/values/strings.xml`. The app has no playback failure
  text of its own.

Change: `playbackFailureText()` gives the lib text `playbackStatusText(PlaybackState.Failed(""))`. A player error and
a load error give `PlaybackState.Failed` with that text. The playback log keeps the code name.

## B. The Group Of A Station Song Read

musicindex-lib `4749bd9` reads the payload key "group" (musicindex ADR 0149 R-PODSEARCH-5 item 5). The app pins that
revision. **Open Release** and the Library add of a station item use the group that the lib gives, with no app change.

The feed title read of a boost song (musicindex ADR 0146 R-BOOSTSONG-3 item 2) used the group music for each payload.
`SongFeedTitles` now gives the read the group of `trackSongSelect(null, title, payload)`, and `readFeedTitle` opens
the page in that group. Operator choice, 2026-12-20, by the orchestrator: this use of `trackSongSelect` stays until
the lib exports a function for the group of a relay payload. The next pin replaces it.

## Acceptance Criteria

Mechanical:

1. `showsInAppCopyFeedback` is true for API 32 and false for API 33 and 35. Test:
   `CopyFeedbackTest.theAppConfirmsACopyOnlyBelowApi33`.
2. After a copy, `PlayerInfoMenu` has no node `copiedLabel` with the default value on SDK 35, and has the node when
   `inAppCopyFeedback` is true. Tests: `CopyFeedbackTest.theLabelIsOffWhereTheSystemConfirmsTheCopy` and
   `theLabelIsOnWhereTheSystemDoesNotConfirmTheCopy`.
3. A player error and the no-audio load error give `Failed("Cannot play the stream")`, and the message does not
   contain the code name. Test: `PlaybackStateTest.aPlayerErrorAndALoadErrorGiveTheReadableTextAndNotTheCodeName`.
4. The feed title read of a song payload uses the group podcast only for "group": "podcast". No key and each other
   value give the group music. Test: `AutoBoostModelTest.songFeedTitleReadUsesTheGroupOfThePayload`.

Robolectric runs offline with the SDK 35 jar only, so a test with `@Config(sdk = [32])` cannot run. Criterion 1
checks the API rule with its numbers.

Visual (open for a person or the next walk):

1. On Android 13 or later, a copy from the Info menu shows only the system confirmation.
2. A failed play shows "Cannot play the stream" in the player status.
3. **Open Release** and the Library add of a station podcast item open the podcast feed.
