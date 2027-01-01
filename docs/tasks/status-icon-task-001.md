# Give The Library, Follow And Live Rows Their Own Icons

- Status: complete
- Owner: musicindex ADR 0179 R-LIBRARY-1, R-LIBRARY-2, R-CHECK-1 and R-FOLLOW-1, ADR 0140 R-LIVETAB-5 item 10
- Request: orchestrator, block I of the packet for musicindex-lib `110a0a3`, 2027-01-01

## Goal

A check mark means "Played", for an episode only. "In the Library" gets the filled sign of the Library tab. **Follow** gets a
person with a plus, and **Following** gets a filled person. A live row gets the round **Play** button.

Read first: `~/build/musicindex/docs/adr/0179*.md` (the four rules above), `~/build/musicindex/docs/adr/0140*.md`
(R-LIVETAB-5) and `docs/adr/0006-the-state-icons-come-from-material-symbols.md`. Do not change the musicindex repository.
Read `~/.agents/skills/drunk-user-design/SKILL.md` before you change a screen.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| State icon | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LibraryStateIcon.kt | It draws the seven states. |
| Library sign | reuse | app/src/main/res/drawable/library_music_fill1.xml | The release button uses it. |
| Follow controls | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PageHeader.kt | `FollowCircleButton` and `PageMenuItem.menuGlyph` are here. |
| Round Play button | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/LiveSegmentRow.kt | `LivePlayButton` has the circle and a target of 48 dp. |
| Live row of a followed feed | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LiveRoot.kt | `FollowedLiveRow` shows the gray triangle now. |
| Drawables `person_add_default` and `person_fill1` | new | app/src/main/res/drawable/person_add_default.xml | Searched `app/src/main/res/drawable` and `../musicindex-assets/icons`. `icons/map.json` gives the two names and no file. |

## Rules

### The library state

1. `libraryStateDrawable(InLibrary)` gives `library_music_fill1`. The color role of the crate stays. The parameter
   `releaseButton` then selects only the ring with no square.
2. In a Library list, a row or a tile with the state "In the Library" has an empty slot. The slot keeps the width of the icon. It
   has no tap and no spoken word. Each other state shows its icon, also the plus.
3. A Library list is a segment or a view of the Library root, the Library page of a show, the page of a private release and the
   page of a personal playlist (ADR 0179, the section "Terms"). Use one `CompositionLocal` for this fact, with the default false.
4. Each other place shows the sign: Search, its section "In your Library", Browse, the pages of the index and the player.
5. The queue rows have no state icon. Do not change them.

5a. The empty slot has no tap, so a release must keep its menu (ADR 0179 R-LIBRARY-1: "⋯ of the row opens the More menu").
   In a Library list, each release row has ⋯, in each state. It opens the menu that `EntityStateMenu` has for the release:
   the library action and the download actions. A release tile has no ⋯. A long press opens the same menu, and TalkBack gets
   the same items as custom actions, as on a track tile. In the selection, the two do not show.

5b. `EpisodeRow.kt` came with the previous block. Its temporary parameters `inLibraryList`, `hideSaved`, `episode` of
   `TrackStateIcon` and `showLibrarySign` do a part of rules 1 to 3. Replace them with rule 1 and the `CompositionLocal` of
   rule 3, and delete them. The parameter `episode` of `RowTextLine` stays.

### The check mark

6. `check_default` stays in these places only: "Played" of an episode row, **Added** of a Live tab row, and the current entry
   of a menu or a setting. The check in a circle stays for **Select**.

### Follow

7. Copy the two symbols from `build/icons/` to `app/src/main/res/drawable/`. Use the license comment and the form of
   `artist_default.xml`, and keep each `pathData`.
8. **Follow** has `person_add_default`. **Following** has `person_fill1`. This applies to the button of an artist page, a
   public playlist page and a curator page, to the entry of ⋯ on a release page, and to each Follow control of a list row.
9. On a button and in a list row, **Follow** has the usual color of the control, and **Following** has the accent color. In ⋯,
   the two have the text color of the menu.
10. The words, the taps and the spoken labels do not change. The plus alone never means **Follow**.

### The live rows

11. `FollowedLiveRow` shows `LivePlayButton` in place of the gray triangle. It shows only when `row.canPlay` is true.
    The button has the spoken name "Play TITLE".
12. The tap on the row and its remaining parts do not change. TalkBack must not find two Play actions for one row. Use the
    method of `LiveSegmentRow` for this.
13. Delete `PlayGlyph` and each other part that no code then uses.

### The record

14. Change `docs/adr/0006-the-state-icons-come-from-material-symbols.md`. In R-STATE-1, "In the Library" has the source
    Material Symbols `library_music`, filled. Put rule 2 above in R-STATE-1. In R-STATE-3 item 3, delete the sentence about the
    rows and the player. Add a `- Revised: 2027-01-01` line that names ADR 0179 R-LIBRARY-2, and delete no other line.
    Add R-STATE-4 with the two sources of R-FOLLOW-1.

## Files

Change only files below `app/src` and the record of rule 14. Do not change `AGENTS.md` or this file, and do not commit.
Write comments and the record in Simplified Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
Put temporary files of more than 100 MB in `build/`, and delete your temporary files at the end.
When a rule and a current test are different, correct the test and name it in your report. Do not make a test weaker.

## Acceptance

Mechanical:

1. A unit test proves that no library state gives `check_default` or a circle check.
2. A unit test proves that the glyphs of **Follow** and **Following** are not the plus and not the check, on the button and in ⋯.
3. Robolectric tests prove the empty slot in a Library list: the same width, no click action and no spoken word. They prove the
   plus in the same list, and the sign with its word in Search and in "In your Library".
4. Robolectric tests prove the round Play button of a live row that can play, its target of 48 dp and one Play action. A row that
   cannot play has no button.
5. In one `LibraryTileRow` with two different items, a Robolectric test opens the menu of the second tile and selects an action.
   It proves that the action applies to the second item and not to the first. Do this for two `LibraryTrackTile` (long press,
   **Remove from Library**, and the TalkBack custom action) and for two `LibraryReleaseTile` (the long press of rule 5a). Rainbrook had this defect on iPhone. If the test finds it here, correct it and name it in your report.
6. Robolectric tests prove the ⋯ of a release row with an empty slot and the long press of a release tile, each with
   **Remove from Library**, and their absence in the selection.
7. `testDebugUnitTest` passes.

Visual, main session: each changed list on the emulator at the font scales 1.0 and 2.0.

## Checks

```bash
export GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches
env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin
```

The main session runs the gate.

## Results

- The delegate reported 1,447 passed unit tests. The tests with a second tile found no defect: each menu action applied to
  the second item.
- The main session corrected rule 3 after the run. The page of a private release and the page of a personal playlist are also
  Library lists. `PageSelectionUiTest` examines the two.
- The gate and the look on the emulator are checks of the main session.
- After the look on the emulator, the main session corrected four points:
  - The menu of a release tile opened below the left tile. The tile is now the anchor of its menu.
  - A release tile in a Library list had an empty area below its text. It now has no area for an icon that does not show.
  - The ⋯ of a release row was horizontal. It is now the vertical ⋯ of the track rows.
  - At font scale 2.0, a row cut the name of a playlist and a title of **New** after two lines. From scale 1.8, these texts
    have no line limit (Rainbrook ADR 0044 item 51). `EpisodeRowUiTest` and
    `LibraryPageCorrectionsTest` examine the playlist names. The **Add to Playlist** sheet keeps its two lines.
