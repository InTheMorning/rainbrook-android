# Task reorder-001: The Playlist Drag In The Material Form

Date: 2026-12-20. Source: the orchestrator session.

Operator choice, 2026-12-20: the operator found three defects in the reorder of a personal playlist. The drag handle
was in an incorrect part of the row, the grabber was different from iOS, and a reorder gave no animation. The fix uses the
Material form:

- The drag handle is at the trailing edge of the row, after More.
- The lifted row follows the finger with elevation.
- The other rows move aside with an animation (`Modifier.animateItem`).

The lib playlist model keeps the sequence, as before (`PlaylistsEvent.Move`).

The handle icon stays `drag_handle`. The shared icon map `musicindex-assets/icons/map.json` gives this Material
Symbol for the meaning "drag to reorder". The iPhone app uses the SF Symbol `line.3.horizontal` for the same meaning.

Operator choice, 2026-12-20, after commit 8e2327b: the row with +, More and the handle broke a title in a word
("Roadmast / er."). A line of `PlaylistTrackRow` breaks only at a space now. Only a word that is wider than the line
gets an ellipsis. The + and More buttons stay.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Playlist track row | extend | app/src/main/java/org/rainbrook/rainbrook/ui/TrackRows.kt | `PlaylistTrackRow` gets the slot `end` after More. |
| Reorder handle | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/PersonalPlaylists.kt | `PlaylistReorderHandle` keeps the label and the TalkBack move actions. |
| Word wrap text | new | app/src/main/java/org/rainbrook/rainbrook/ui/WordWrapText.kt | Searched `ui/` for `LineBreak`, `Hyphens` and a word wrap. Compose `Text` breaks a word that does not fit on a line, and has no setting that stops it. |
| Drag state | new | app/src/main/java/org/rainbrook/rainbrook/ui/ListReorder.kt | Searched `UpNextSheet.kt` and `PersonalPlaylists.kt`. The Up Next drag shows an insertion line and moves no row during the drag, so it is not correct for this task. |

## Design

`ListReorder` keeps the sequence on the screen during a drag. When the center of the lifted row passes the middle of the
next row, the two rows change places, and `animateItem` moves the other row. The lifted row has the translation that
keeps it at the finger, a z-index of 1 and a shadow of 8 dp. At the drop, `end` gives the index of the row and the
insert index for `LibraryContent.movePlaylist`. The page then takes the new sequence of the lib.

The drag starts at once on the handle, with no long press. The menu items Move Up and Move Down and the TalkBack
actions do not change.

## Acceptance Criteria

Mechanical:

1. A drag down past two rows changes the order on the screen at the middle of each row and gives one move. Test:
   `ListReorderTest.aDragDownMovesTheOtherRowsAsideAndGivesOneMove`.
2. A drag up past two rows in one step gives one move. Test: `ListReorderTest.aDragUpPastTwoRowsInOneStepGivesOneMove`.
3. A drag back to the start, or a cancel, gives no move and keeps the order of the lib. Test:
   `ListReorderTest.aDragBackToItsPlaceOrACancelGivesNoMove`.
4. A line breaks only at a space, a word that is wider than the line stays on one line, and the last permitted line
   holds the remaining words. Tests: `WordWrapTextTest.aLineBreaksOnlyAtASpace`,
   `WordWrapTextTest.aWordWiderThanTheLineStaysOnOneLine` and `WordWrapTextTest.theLastPermittedLineHoldsTheRemainingWords`.

Visual:

1. The handle is at the trailing edge of each playlist row.
2. During a drag, the lifted row has a shadow and stays at the finger, and the other rows move aside.
3. At 320 dp, no playlist row title or artist line breaks in a word, and the + and More buttons show.
