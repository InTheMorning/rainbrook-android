# Seek Bar Task 005: A Pull Up Opens The Lens

Owner: musicindex ADR 0176 R-SEEKZOOM-1 (`~/build/musicindex/docs/adr/0176-*.md`). Read that section first.
Write all prose with `~/.agents/skills/asd-ste100/SKILL.md`. Do not commit. Do not change `AGENTS.md`.
The working tree has the finished change of `seek-bar-task-004.md`. Keep that change.

## Goal

A pull up during a drag opens the lens. A hold opens nothing. A release far below the bar gives no seek.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Touch rules | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/SeekGesture.kt` | It has the drag and the lens. |
| Bar and time row | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerSeekRow.kt` | It sends the touch to the rules. |
| Lens panel | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/SeekLens.kt` | It draws `State.Lens`. |

## Rules

All distances are in dp from the edge of the touch area, 12 dp outside the visible bar of 28 dp (52 dp high).
`down` gets the height of that area.

1. A press gives `Drag` with no wait. In `Drag` and in `Lens`, the two times of an item show the time of the touch.
   Remove `HOLD_MS`, `MOVE_LIMIT_DP`, `hold`, `movedTooFar`, `waitingForHold`, the
   `time` parameters and the timeout in the pointer loop.
2. In `Drag`, more than 28 above the top opens `Lens` at the position of that move. Only an item with `lensPermitted`
   has a lens. In the lens, the position moves from the point where the lens opened, as now.
3. In `Lens`, less than 6 above the top gives `Drag` at the finger position. The same touch can open the lens again.
4. The change text of the lens counts from the playback position at the moment that the lens opened, not from the drag
   position. `Lens` keeps the two values apart. The caller gives the current playback position.
5. More than 60 below the lower edge gives the new state `NoSeek`. This also applies to the seek window of a station,
   and to one large move from the lens. 60 or less below gives `Drag` again. A release in `NoSeek` gives no request.
6. In `NoSeek`, the bar and the slider value show the playback position. One centered text replaces the two times
   (or the time text of a station): `R.string.seek_no_seek`, "Release: no seek", French "Relâcher : position inchangée" (the
   glossary). The row keeps its height. The text also replaces the Songs button between the times. Do not add a live
   region: TalkBack stays the same.
7. The parent (scroll and sheet dismissal):
   - Above the touch slop, a mostly horizontal movement takes the touch, as now.
   - With `lensPermitted`, a mostly upward movement above the slop also takes the touch. A horizontal move first is not
     necessary.
   - A mostly downward movement before the touch is taken cancels it, so the sheet can close, as now. With no lens, a
     mostly upward movement also cancels it, as now.
   - After the touch is taken, no direction cancels it, and the parent gets none of it.
8. One haptic signal at each opening of the lens, and none when it closes.
9. The thin bar does not change.

## Files

The three files above, `PlayerScreen.kt` only if the compile needs it, `values/strings.xml`, `values-fr/strings.xml`,
`SeekGestureTest.kt` and `PlayerSeekRowTest.kt`.

## Mechanical criteria

- `SeekGestureTest` has a finger on the two sides of each limit: 28 and 6 above, 60 below. It also tests rules 1 to 5
  and 7, a lens that opens two times in one touch, and that a long press with no movement stays `Drag`.
- `PlayerSeekRowTest` tests the lens after a pull up, the drag after the return, the seek at the release, the
  haptic count, `NoSeek` (text, slider value, no seek, return to `Drag`), the station window and the parent rules.
- Delete each test of the hold. Do not keep a test with a name that tells of a hold.
- Run `:app:testDebugUnitTest` for the two classes, `EpisodeSongUiTest` and `LanguageTest`, offline.

## Visual criteria

The main session checks the lens and the text of `NoSeek` on the emulator, in English and French.
