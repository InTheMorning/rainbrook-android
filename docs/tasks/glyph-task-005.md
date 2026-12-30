# Glyph Task 005: The Removal Of A Private Track Has Text Only

- Status: done, 2026-12-29. The visual criteria are open for a person.
- Date: 2026-12-29
- Owner: musicindex ADR 0154 R-SLIDEICON-1 items 9 and 10
- Follows: `docs/tasks/glyph-task-004.md`
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

The lib function `remove_track` deletes the release of a private track, and the URL of its feed is then not available.
The removal of a private track is thus a deletion, and it shows text only. The iPhone app does the same
(Rainbrook `f9b6a3b`). Before this task, only a private release or show had text only.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Removal symbols | extend | app/src/main/java/org/rainbrook/rainbrook/ui/RemovalSymbol.kt | `libraryRemoval` selects the symbol or the text. |
| Slide buttons | extend | app/src/main/java/org/rainbrook/rainbrook/ui/TrackRowSlide.kt | `SlideButtons` draws each button. |
| Track menu | extend | app/src/main/java/org/rainbrook/rainbrook/ui/FeedPageScreen.kt | `LibraryTrackMenu` and `TrackActionMenu` draw ⋯. |
| Track controls | extend | app/src/main/java/org/rainbrook/rainbrook/ui/TrackRows.kt | `trackRowControls` knows if the feed is private. |
| Selection bar | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LibrarySelectionBar.kt | It draws the removal button. |

## Work

1. Rename `Removal.PRIVATE_RELEASE` to `Removal.PRIVATE_ITEM`. `LibraryItem.libraryRemoval()` gives it for a release and
   for a track with a private feed. This also corrects the menu of the state icon and of the player.
2. `TrackRowControls` gets the value `privateItem`. `trackRowControls` sets it from its value `privateFeed`.
   `TrackRowSlide`, `SlideButtons`, `LibraryTrackMenu` and `TrackActionMenu` get the value from each caller that has
   controls. The value has no default in `TrackRowSlide` and `LibraryTrackMenu`, so no caller can forget it.
3. `TrackRowAction.glyph` takes `privateItem: Boolean = false`, and its `drawable` can be null. The drawable is null
   only for `REMOVE_FROM_LIBRARY` of a private item. The other actions of a private item keep their symbols.
4. A slide button with no drawable shows its label as white, centered text on the same color. Its width and the row
   height do not change. The full label must be visible at 360 dp in English and French, also with a font scale of 2.
   Use the automatic text size of Compose (`TextAutoSize`) with a maximum of 14 sp if the Compose version has it.
   TalkBack reads the label one time.
5. A menu item with no drawable uses the form that `ActionMenuItem` already has.
6. `LibrarySelectionBar` gets `removesPrivate: Boolean = false`. When it is true and the button is **Remove from Library**,
   the button is a text button with the label in the error color. The two other actions stay visible at 360 dp in
   French with a font scale of 2. If one row is too narrow, put the actions on a second row only for that condition.
   `LibraryRoot` sets the value when a selected release, track or artist has a private feed
   (`isPrivateKey` or `keyCoverSource`). `PageSelection` sets it when a removable selected track is private.
7. Do not change the drawings.

## Mechanical criteria

1. `RemovalSymbolTest` proves items 1 and 3 for a private and a public track.
2. `TrackRowSlideTest` proves that the button of a private track has the label as text, has no image, has one spoken
   label and does the action. The button of a public track has the image.
3. A test proves that the menu item **Remove from Library** of a private track has no `action-menu-icon`, and that the
   item **Remove Download** keeps its icon.
4. A test proves that the selection bar shows the text when `removesPrivate` is true and that each action is visible at
   360 dp in French with a font scale of 2.

## Visual criteria

1. The text of the slide button is legible and does not touch the edges.

## Limits

- Do not commit. Do not run Gradle or `scripts/check.sh`. The main session does that.
- The working tree has the uncommitted work of `docs/tasks/queue-bar-task-003.md` and the icons in
  `PersonalPlaylists.kt`. Keep that work.
- Do not change `AGENTS.md`, a different task file or a different repository.
- Do not put a file of more than 100 MB in `/tmp`.
- At the end, report the changed files and each gap.

## Result

- `scripts/check.sh` passes.
- The emulator walk with a private track showed text only on the slide button, in ⋯ and in the selection bar. The
  selection bar put its actions on a second row at 360 dp.
- The slash of the four drawings has the direction of the iPhone drawings. Its width is about 0.083 of the symbol size,
  and the iPhone width is 0.075. Each slash agrees with the lines of its symbol set.
- `queue_off.xml` had a small piece at the lower right that is not part of the symbol. It is removed.
- In the same commit, **Play**, **Move up** and **Move down** of a personal playlist row got their icons (operator,
  2026-12-29): `play_arrow_default.xml`, `arrow_upward_default.xml` and `arrow_downward_default.xml`.
- **Play** in ⋯ of a track row of a private release page got the same icon in a subsequent commit.
