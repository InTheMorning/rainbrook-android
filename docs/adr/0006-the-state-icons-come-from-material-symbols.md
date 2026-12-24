# ADR 0006: The State Icons Come From Material Symbols

- Status: Accepted on 2026-12-11 by the orchestrator session, with the port plan of the library rows. The operator can
  change the icon source.
- Date: 2026-12-11
- Owner: operator
- Bar: opposite choice by mistake. musicindex ADR 0126 names SF Symbols and Lucide icons for the same shapes, and an
  agent can copy one of them.
- Closes: musicindex ADR 0126 "What This Record Leaves Open" item 2 (R-LIBRARY-5 item 3).
- Uses: musicindex ADR 0126 R-LIBRARY-1 to R-LIBRARY-6, and musicindex ADR 0154 R-GLYPH-2.
- Revised: 2026-12-20, the four symbols of R-STATE-1 item 1 are plain glyphs (musicindex ADR 0154 R-GLYPH-2).

## Context

musicindex ADR 0126 gives the seven states of the library icon, and each app selects its icon source. The other icons
of this app are Material Symbols Outlined (Apache-2.0).

## Decision

### R-STATE-1: The icon source

1. The icon of a library state has the shape of musicindex ADR 0126 R-LIBRARY-2, with the plain glyphs of musicindex
   ADR 0154 R-GLYPH-2. This table gives its source:

   | State | Source |
   | --- | --- |
   | Not in the Library | Material Symbols `add` |
   | In the Library | Material Symbols `check` |
   | Queued | The app draws the dashed circle. |
   | Downloading | The app draws the ring and the square. |
   | Partly downloaded | The app draws the ring. |
   | Downloaded | Material Symbols `arrow_downward` |
   | Download failed | Material Symbols `priority_high` |

2. The symbol is 24 dp, in the center of a frame of 48 dp. Each state has the same frame, with a tap and with no tap.
3. The app shows a download state only when it has the downloads of that state. It has no downloads on 2026-12-11.

### R-STATE-2: The menu of the player

1. On the player screen, a tap on the state icon opens a menu in each state (musicindex ADR 0126 R-LIBRARY-6). The
   binding gives the tap with `playerItemTap` and the entries with the place `PLAYER` of `trackRowActions`.
2. The menu shows the glyph of each action beside its word, as the ⋯ menu of a track row does.
3. With no song, the icon has no tap.

### Durable And Situational Rules

Each rule of this record is situational. It follows from the icon set of musicindex ADR 0126.

## How This Decision Is Checked

Mechanical: a test proves the same icon center for each of the seven states (R-STATE-1 item 2). `PlayerStateMenuTest`
proves that the tap opens the menu and does not add the song (R-STATE-2 item 1).

Visual, for the operator: in a list with two or more states, the icons are on one vertical line.
