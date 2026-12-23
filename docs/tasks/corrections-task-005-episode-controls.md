# Corrections Task 005: The Controls Of An Episode

Owner:

- Rainbrook ADR 0035 §The sources, §The lock screen and §The player screen
- Rainbrook ADR 0034 §The end of the queue
- musicindex ADR 0117 R-CORE-1

Source: a message from the orchestrator session on 2026-12-22. The example is Rainbrook commit `009c171`.

Status: complete. The main session did the visual check on the emulator on 2026-12-22: the player and the notification
show the two skip buttons, and each button of the notification moves the position.

## Files

- Read: `~/build/xcode/rainbrook/docs/adr/0035-*.md`, `Rainbrook/Core/TransportControls.swift`,
  `Rainbrook/PlayerView.swift` and `Rainbrook/RadioPlayer.swift` in `~/build/xcode/rainbrook`.
- Change, below `app/src/main/java/org/rainbrook/rainbrook/`: `player/ScreenValues.kt`, `player/MediaItems.kt`,
  `player/QueuePlayer.kt`, `player/PlaybackCenter.kt`, `PlaybackService.kt`, `PlaybackState.kt`, `MainActivity.kt`,
  `ui/PlayerScreen.kt` and `res/values/strings.xml`. Also change the tests of these files.
- The drawable `forward_30_default.xml` is already in the tree. Do not change other files.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Transport source | extend | app/src/main/java/org/rainbrook/rainbrook/player/ScreenValues.kt | `transportSource` gives the source of each media item. |
| Session player | extend | app/src/main/java/org/rainbrook/rainbrook/player/QueuePlayer.kt | It already changes the available commands for each source. |
| Library tracks | reuse | app/src/main/java/org/rainbrook/rainbrook/player/PlaybackCenter.kt | `libraryTracks` gives the medium of a private item. |
| Load error | extend | app/src/main/java/org/rainbrook/rainbrook/PlaybackState.kt | It already changes `LOAD_ERROR` to a failed state. |

## Design

1. **The source.** `queueMediaItem` stores the feed GUID and the name of the group of the `QueueItem` in the extras.
   For a `queue:` item, `transportSource` calls `transportOnDemandSource(feedGuid, group, privateMedium, null)`.
   `privateMedium` is the medium of the Library track with the same feed GUID and track GUID, and only when
   `isPrivateKey(feedGuid)` is true. An item with no stored feed GUID gives `TRACK`. Keep the lookup of the Library in one
   place that a unit test can replace.
2. **Comparisons.** Code that asks "is this a queue item" uses `transportSeekRange(source) == SeekRange.ITEM`, not a
   comparison with `TransportSource.TRACK`. The seek bar, the stored duration and the seek of an episode work as for a
   track. The code that finds a queue item by the `queue:` prefix does not change.
3. **The side controls.** The player screen draws them from `transportPreviousNext`:
   - `QUEUE_TRACKS`: **Previous** and **Next**, as now.
   - `SKIP_BACK_FORWARD`: "Back 15 seconds" with `replay_default` and "Forward 30 seconds" with
     `forward_30_default`.
   - `BACK_ONLY`: as the HLS window now, **Back 15 seconds** with a window and **Go live** when `showsGoLive` is true.
   - `EPISODE_SONGS` and `NONE`: no control. Each control keeps its position.
4. **The skips.** `QueuePlayer` overrides `seekBack` and `seekForward`, and `getSeekBackIncrement` and
   `getSeekForwardIncrement`. An episode moves by `skipBackwardSeconds()` and `skipForwardSeconds()`, limited to 0 and to
   the duration when it is known. On HLS, `seekBack` goes to `HlsWindow.backPosition`. The activity calls
   `seekBack` and `seekForward` of the controller, so one place has the rule.
5. **The session commands.** `getAvailableCommands` follows `transportLockCommands(source)`:
   next and previous for `NEXT_TRACK` and `PREVIOUS_TRACK`, `COMMAND_SEEK_BACK` for `SKIP_BACKWARD` and
   `COMMAND_SEEK_FORWARD` for `SKIP_FORWARD`. Remove each of these commands that the source does not have. Use the real
   names of the enum. Add a seek command only when the source player has
   `COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM`. Do not remove
   `COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM` or stop, because the activity uses them.
6. **The notification and the lock screen.** The session gets media button preferences for the source
   (`MediaSession.setMediaButtonPreferences`): for `SKIP_BACKWARD` a `CommandButton` with `ICON_SKIP_BACK_15`,
   `COMMAND_SEEK_BACK` and `SLOT_BACK`, and for `SKIP_FORWARD` one with `ICON_SKIP_FORWARD_30`,
   `COMMAND_SEEK_FORWARD` and `SLOT_FORWARD`. Each has its display name. A track has no preference, so the
   system shows previous and next. Set them again only when the list changes.
7. **A later change of the medium.** A read of a private feed can change the medium of the current item. The service
   observes the Library view. When the source changes with the same media item, `QueuePlayer` gives the changed
   commands to its listeners, and the button preferences change.
8. **The end of an item.** At the end of a queue item of each kind, the next item starts. The guard with
   `QUEUE_TRACKS` stays only for the manual **Previous** and **Next**.
9. **An item with no audio that the app can play.** The candidates of a queue item are not empty, but
   `playableCandidates` gives none, and there is no downloaded file. The item before it stops. The player shows the item
   as failed with the text "Rainbrook has no audio that it can play for this item." It sends no request to the
   address of the item. This applies to the start from the activity and from the service. The text is the text of the
   iPhone app.

## Acceptance Criteria

Mechanical, each with a unit test or a Robolectric test:

1. An index item of the group podcast gives `EPISODE`, and an item of the group music gives `TRACK`.
2. A private item with the Library medium `music` gives `TRACK`. The same item with no known medium gives `EPISODE`.
3. For an episode, `QueuePlayer` has the seek back and seek forward commands and not next or previous. A track has the
   opposite set.
4. `seekForward` at 10 s of an episode of 25 s goes to 25 s. `seekBack` at 10 s goes to 0 s. At 60 s it goes to 45 s.
5. The player screen of an episode has the labels "Back 15 seconds" and "Forward 30 seconds", and no "Previous".
6. A change of the medium with the same item gives the listener the changed commands one time.
7. The button list is empty for a track, has two buttons for an episode and one button for an HLS station.
8. An item with only candidates that cannot play gives the failed text and no request.
9. At its end, an episode starts the next queue item.

Visual: the notification of an episode shows the two skip buttons. The main session does this check.

## Rules For The Delegate

- Do not commit. Do not push. Leave the change in the working tree.
- Write each comment in Simplified Technical English (`~/.agents/skills/asd-ste100/SKILL.md`).
- Do not run `scripts/check.sh`. Run the unit tests that you changed with the Gradle command of the main session.
- Put no file of more than 100 MB in `/tmp`. If a point needs a decision, stop and report it.
