# Corrections Task 006: The Display Rules Of A Station And A Live Item

Owner:

- Rainbrook ADR 0008 §Player screen and Now Playing
- Rainbrook ADR 0028 rules 1 to 6
- Rainbrook ADR 0035 §The HLS window item 9 and §The player screen items 5 and 6
- Rainbrook ADR 0044 item 12
- Rainbrook ADR 0047 §The trigger
- musicindex ADR 0117 R-CORE-1

Source: a message from the orchestrator session on 2026-12-22. It asks for each lib function that the iPhone app uses
for a rule that Android does not follow.

Status: complete. The main session did the visual check on the emulator on 2026-12-22 at 320 x 640 dp with an Icecast
live item. The check found two defects, and commit "Show the cover and the live dot of an Icecast live item" corrects
them. The live dot of an HLS live item had no check on the emulator.

The main session made one choice in the review. A station with no track shows its name in the
title bar only, and not a second time above the controls.

## Files

- Read: the owner records in `~/build/xcode/rainbrook/docs/adr/`. Read `TrackInfoModel.swift`, `PlayerView.swift`
  and `Core/ListSort.swift` in `~/build/xcode/rainbrook/Rainbrook/`.
- Change, below `app/src/main/java/org/rainbrook/rainbrook/`: `PlaybackService.kt`, `MainActivity.kt`,
  `player/MediaItems.kt`, `ui/PlayerScreen.kt`, `ui/AppFrame.kt`, `ui/LiveRoot.kt`, `ui/LibraryRoot.kt` and
  `res/values/strings.xml`. Also change the tests of these files. A small new file in `player/` for the pure functions
  is permitted.
- Do not change other files.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Shown track | extend | app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt | `showTrack` is the one place that writes the shown lines. |
| Live dot | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LiveRoot.kt | `LiveDot` becomes internal, so that the player also uses it. |
| Letter heading | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LibraryRoot.kt | The other Library lists already show letters. |

## Design

1. **The station identity.** Each decoded value payload goes to `stationIdentity`, on the relay path and on the
   Socket.IO path. The newest result that is not null stays for the relay event. A different relay event removes it.
   Stop does not remove it.
2. **The lines of a station.** Before the app shows the lines, it gives them to `trackLinesWithStation` with the identity
   and `valueEnded`. An identity with a new value shows at once. When the lines have no artwork, the image of
   `stationIdentityArtwork` shows. Its source is the relay. Without a track and without an identity, the display is as
   now: the title is the name of the station. Do not use `trackLinesDefaultTitle` for that title.
3. **The lines of a live item.** The station identity does not apply. With no relay track and no ICY track, or when the
   value ended, the lines are the title of the live item, its feed title and its own cover.
4. **The artist of the media metadata.** For a station and a live item, `trackLinesNowPlayingArtist` gives the
   artist of the notification and the lock screen. For a station with no track, it is
   `trackLinesDefaultNowPlayingArtist`, not the app name. This also applies to `stationMediaItem`.

   The player screen must not show "Live radio" as an artist line when the track has no artist. Keep the real artist in the
   extras, or give the screen the same information in a different way. A queue item keeps its present artist.
5. **The title bar of the player.** `sourceName` gives the title and the subtitle. For a live item, the title is the feed
   title and the subtitle is the title of the item. The subtitle shows below the title, in the secondary color, on one
   line. The screen gets the live item from the extras of the media item, because the row can leave the Live tab.
   A station and a queue item keep their present title.
6. **The live dot of the player.** A live item that is live now shows `LiveDot` and the words "Live now" above the status
   line. The row of `LiveModel` with the same ID gives "live now" (`showsLiveDot`). On an HLS source it shows only
   when `distanceBehind(position)` is not more than `effectiveOffset()`. A station shows no dot. The dot and the words are
   one item for TalkBack.
7. **A new Socket.IO session after a seek.** When the position jumps or is lost and the Socket.IO connection stays, the
   service clears `lastSocketTrack` and calls `socketKeys.newSession()`. The next payload, also a repeat, then gives the
   first key of the new trigger session.
8. **The letters of the personal playlists.** With the sort A to Z or Z to A, **Your playlists** shows a letter heading
   before each group. `headingLetter(orderKey(name))` gives the letter. Keep the sequence of the binding. The other
   sorts show no letter.

## Acceptance Criteria

Mechanical, each with a unit test or a Robolectric test:

1. A dead block with a title and an image gives these two values as the title and the cover of a station with no track.
2. A track with no artwork gets the station image. A track with artwork keeps its own.
3. A value end shows the station title with no artist, and without an identity it does not change the lines.
4. A different relay event removes the identity, and a stop of the same event keeps it.
5. A live item with no track keeps its title, feed title and cover, also with a dead block.
6. A track with no artist gives "Live radio" to the media metadata and no artist line on the screen.
7. The title bar of a live item has the feed title and the item title. An item with no feed title has one line.
8. The live dot shows for a live item at the live offset, and not for a station, an ended item or a position far behind.
9. A repeated Socket.IO payload after a seek gives a key again. Without a seek it gives none.
10. "Øystein" has the heading "O" in A to Z. The sort Newest has no letter.

Visual: the title bar with two lines and the live dot fit on a screen of 320 x 640 dp. The main session does this check.

## Not In This Task

- `trackLinesDefaultTitle`: it would replace the name of the station with "Rainbrook" in the notification.
  Operator choice, 2026-12-23: Android keeps the name of the station as the title when no track plays.
  `corrections-task-008-fallback-title.md` gives this title to the crate, and the crate function is removed.
- `relayEventChange`: a different form of the same address restarts the relay one time. The display is the same.
- `hlsTargetDuration`: Media3 reads the same value from each correct playlist.
- `hlsWindowBackSeconds`: the step of the slider for TalkBack comes from Compose.

## Rules For The Delegate

- Do not commit. Do not push. Leave the change in the working tree.
- Write each comment in Simplified Technical English (`~/.agents/skills/asd-ste100/SKILL.md`).
- Do not run `scripts/check.sh`. Run the unit tests that you changed with the Gradle command of the main session.
- Put no file of more than 100 MB in `/tmp`. If a point needs a decision, stop and report it.
