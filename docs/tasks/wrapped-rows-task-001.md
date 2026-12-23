# Task wrapped-rows-001: The Text Of A List Row Wraps At The Very Large Text Sizes

Date: 2026-12-11. Owner: Rainbrook ADR 0044 item 51. The item also binds this app. The file is
`~/build/xcode/rainbrook/docs/adr/0044-the-library-holds-items-downloads-and-personal-playlists.md`.

## Goal

At the very large text sizes, the text of a list row wraps and is not cut:

1. The title and the second line use as many lines as they need. The second line keeps its dot.
2. The duration is below the second line, on one line.
3. The artwork stays at the left. The controls stay at the right.
4. The row is as tall as its text needs.

At the other text sizes, nothing changes.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Row | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt | `EntityRow` is the row of Search and the Library. It also gets the duration text and the start scale for the release page. |
| Track row of a release page | extend | app/src/main/java/org/rainbrook/rainbrook/ui/FeedPageScreen.kt | It has a number, a menu and its own dimensions. It uses the duration text and the start scale of `SearchRow.kt`. |

## Operator choices

- The layout starts at a font scale of 1.8. This is the smallest scale of the Android settings that cuts the second
  line of a usual row. The main session measured 23 different second lines of **Tracks** and the first rows of
  **Artists**. The screen width was 411 dp. The results of **Tracks** are:
  - At 1.3 and 1.5, only "Track · Ademola Kareem Oshodi" is cut. This is the longest of the 23 lines.
  - At 1.8, "Track · Christopher Hoots", "Track · YungWorldPatriot" and "Track · Brone Mao, Chloé" are also cut.
  - At 2.0, at least six of the 23 lines are cut.
- While a track of a release page loads, its loading circle is in the position of the duration.
- The row with the **Follow** button needs no work. The app has no list row with this button.

## Acceptance Criteria

Mechanical:

1. The gate passes.

Visual, by the main session on the emulator first, and then by the operator:

- In Light and Dark, at 1.8 and 2.0, the rows agree with the goal. The screens are the three browse tabs, the
  search results, the Library and a release page.
- At a font scale of 1.0, the same screens are the same before and after the change.
- The letter rail goes to the correct letter at 2.0. Each browse tab keeps its scroll position.

## Result Of The Agent Checks

The main session did these checks on the emulator on 2026-12-11 with live answers of the node:

- At 1.8 and 2.0, in Light and Dark, the rows of the named screens agree with the goal. No text of a row is cut.
  In Dark at 2.0, the Library had only tracks, so its release rows are not checked there.
- At 1.0 and 1.5, seven screens are the same before and after the change, pixel by pixel. The test itself made three
  differences: an open menu, the section **In your Library** and the text cursor. 1.0 was in Light and 1.5 in Dark.
- At 2.0, a tap on the rail went to `P`, `Z`, `#` and `L`. A scroll up from `L` showed the earlier rows in sequence.
- At 2.0, the same rows showed after a page and after a tab change in each browse tab.
- The mini player shows below the rows at 2.0 and does not cover the controls of a row.
- The independent review found one defect: the separator before a fallback name had the color of the type word. It is
  corrected. The emulator showed no row with a fallback name, so the color is not checked on a screen.
- The gate passed. The crash logs are empty.

Open checks:

- The loading circle of a track at 1.8 or more did not show in the tests.
- The spoken words of TalkBack are not checked.
- The check of the visual criteria by the operator is open.

The labels of the Library segments are cut at 1.8 and 2.0, for example "Relea". They are not list rows, and they were
cut before this change. This change does not correct them.
