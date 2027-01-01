# ADR 0006: The State Icons Come From Material Symbols

- Status: Accepted on 2026-12-11 by the orchestrator session, with the port plan of the library rows. The operator can
  change the icon source.
- Date: 2026-12-11
- Owner: operator
- Bar: opposite choice by mistake. musicindex ADR 0179 names SF Symbols and Lucide icons for the same shapes, and an
  agent can copy one of them.
- Closes: musicindex ADR 0126 "What This Record Leaves Open" item 2 (R-LIBRARY-5 item 3).
- Uses: musicindex ADR 0179 R-LIBRARY-1 to R-LIBRARY-7, and musicindex ADR 0154 R-GLYPH-2.
- Revised: 2027-01-01, R-STATE-1 uses the Library sign of musicindex ADR 0179 R-LIBRARY-2.
- Revised: 2026-12-31, R-STATE-3 gives the button of a release page (musicindex ADR 0179 R-LIBRARY-7). musicindex
  ADR 0179 replaces ADR 0126 and keeps the rule IDs.
- Revised: 2026-12-20, the four symbols of R-STATE-1 item 1 are plain glyphs (musicindex ADR 0154 R-GLYPH-2).

## Context

musicindex ADR 0179 gives the seven states of the library icon, and each app selects its icon source. The other icons
of this app are Material Symbols Outlined (Apache-2.0).

## Decision

### R-STATE-1: The icon source

1. The icon of a library state has the shape of musicindex ADR 0179 R-LIBRARY-2, with the plain glyphs of musicindex
   ADR 0154 R-GLYPH-2. This table gives its source:

   | State | Source |
   | --- | --- |
   | Not in the Library | Material Symbols `add` |
   | In the Library | Material Symbols `library_music`, filled |
   | Queued | The app draws the dashed circle. |
   | Downloading | The app draws the ring and the square. |
   | Partly downloaded | The app draws the ring. |
   | Downloaded | Material Symbols `arrow_downward` |
   | Download failed | Material Symbols `priority_high` |

2. The symbol is 24 dp, in the center of a frame of 48 dp. Each state has the same frame, with a tap and with no tap.
3. The app shows a download state only when it has the downloads of that state. It has no downloads on 2026-12-11.
4. In a Library list (musicindex ADR 0179, the section "Terms"), the slot for "In the Library" is empty. The slot keeps its 48 dp width.
   It has no tap and no spoken word. The app shows the plus and each other icon.
5. In a Library list, a release row has ⋯ in each state, and a long press on a release tile opens the same menu. TalkBack gets
   the items of the tile as custom actions. This is a session choice, and it is open for the operator.

### R-STATE-2: The menu of the player

1. On the player screen, a tap on the state icon opens a menu in each state (musicindex ADR 0179 R-LIBRARY-6). The
   binding gives the tap with `playerItemTap` and the entries with the place `PLAYER` of `trackRowActions`.
2. The menu shows the glyph of each action beside its word, as the ⋯ menu of a track row does.
3. With no song, the icon has no tap.

### R-STATE-3: The button of a release page

1. The icon in the header of a release page is a button that adds or removes (musicindex ADR 0179 R-LIBRARY-7).
   `pageButton` of the binding gives the action, the hint and the reason.
2. The button has the round shape and is 48 dp. The public release page, the show page, the saved show page of the
   Library and the private release page use the same button. This is a session choice, and it is open for the operator.
3. On this button, "In the Library" shows the Material Symbol `library_music`, filled, in the accent color.
4. On this button, the ring of "Downloading" has no square (musicindex ADR 0179 R-LIBRARY-7 item 5).

### R-STATE-4: The Follow icons

1. **Follow** uses Material Symbols `person_add`, outlined (musicindex ADR 0179 R-FOLLOW-1).
2. **Following** uses Material Symbols `person`, filled (musicindex ADR 0179 R-FOLLOW-1).

### Durable And Situational Rules

Each rule of this record is situational. It follows from the icon set of musicindex ADR 0179.

## How This Decision Is Checked

Mechanical: a test proves the same icon center for each of the seven states (R-STATE-1 item 2). `PlayerStateMenuTest`
proves that the tap opens the menu and does not add the song (R-STATE-2 item 1). The tests of
the page button prove the action, the hint and the reason in each state (R-STATE-3 item 1). `ReleaseStateControlTest`
proves one height in each state (R-STATE-3 item 2).

Visual, for the operator: in a list with two or more states, the icons are on one vertical line.
