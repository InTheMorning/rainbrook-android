# Task glyph-002: The Circle Icons Outside The Slide And State Surfaces

- Status: part 1 and part 2 are done. The visual checks are open for the operator.
- Date: 2026-12-24
- Owning decision: musicindex ADR 0154 R-GLYPH-1 and ADR 0126 R-LIBRARY-6 at musicindex `4d11222`
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

Operator choice, relayed by the orchestrator session, 2026-12-24: the ban of circle icons was not for all icons. It
stays for the slide buttons, the state icon, the selection bar, the glyph in a round header button and the "…" button.
The operator rejected the plain "i" of the player.

## Work

Part 1:

1. The **Info** button of the player and the row **About** of Settings show the outlined Material Symbol `info`, an
   "i" in a circle. Delete `info_i_default.xml`.
2. The circle search of `scripts/check.sh` examines only the files that draw the surfaces of the list above.
3. The clear button of the search field and the warning labels do not change. Commit `2972f2e` did not change them.

Choice of this session, open for the operator: the download notification keeps `download_default`. A small icon in the
status bar is easier to read without a circle.

Part 2, with musicindex-lib `6aebef8`: on the player screen, a tap on the state icon opens a menu in each state
(ADR 0126 R-LIBRARY-6).

1. The crate gives the tap rule with `playerItemTap(state)` and the entries with the `TrackRowPlace` `Player`. The app
   has no Kotlin rule for them. The track rows do not change.
2. For **Add to Playlist…**, the app first gets the `LibraryTrack` of the player song (`LibraryAddTarget::Track`,
   `library_add_items`).

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Player Info button | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerInfoMenu.kt` | It draws the Info button. |
| Menu of a track row | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/FeedPageScreen.kt` | `TrackActionMenu` draws the entries with their glyphs. |
| Row state and its tap | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt` | `rememberRowState` takes the tap rule of the binding. |
| Gate | extend | `scripts/check.sh` | It has the circle icon search. |

## Acceptance criteria

Mechanical:

1. The circle search finds a circle icon name in a file of the list, and does not find the Info icon.
2. `PlayerStateMenuTest`: a tap on the state icon of a song that is not in the Library shows the three entries and
   reads no page. **Add to Library** then reads the page.

Visual, for the operator:

1. The player shows the "i" in a circle, with the same size and color as the icons beside it.
2. The menu of the state icon opens beside the icon and shows a glyph and a word in each entry.
