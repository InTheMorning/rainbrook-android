# ADR 0005: The Saved Filter Setting

- Status: Accepted on 2026-12-09. The operator selected option A for the place of the field. The orchestrator
  session relayed the selection. No test enforces each rule, so this record stays current.
- Date: 2026-12-09
- Revised: 2026-12-11. Mechanical criterion 1 tests the sequence of the two rows, because ADR 0004 R-NAV-7 item 3
  adds the row **Playback** before them.
- Revised: 2026-12-24. R-FILTER-2 item 2 has the new help text, because the saved filter does not apply to the Library
  (musicindex ADR 0128 R-QUERY-25 item 7, an operator choice).
- Owner: operator
- Bar: crosses repositories. musicindex ADR 0128 "What This Record Leaves Open" item 2 gives the place, the label and
  the help text of the field to an app ADR.
- Closes: musicindex ADR 0128 "What This Record Leaves Open" item 2, for this app.
- Changes: [ADR 0004](archive/0004-design-b-the-tabs-the-library-and-the-back-behavior.md) R-NAV-7 item 3. The root of
  **Settings** has the row **Saved filter** before **Diagnostics**.
- Uses: musicindex ADR 0128 R-QUERY-24 items 3 to 5, Rainbrook ADR 0040 items 12, 13 and 15, and musicindex ADR 0087
  R-WORD-13.

## Terms

- The **saved filter** is the one query text that the app sends with each catalog request (musicindex ADR 0128
  R-QUERY-24). It is a term of the project.
- A **check** is the result of the binding function `savedFilterCheck`: a list of errors and a list of warnings.

## Context

musicindex ADR 0128 gives the saved filter text, its errors and its warning. The crate makes the check, and the app
stores the text. Before this record, the app read the text from SharedPreferences and had no field to change it.

Rainbrook ADR 0040 item 13 and ADR 0013 R-NAV-7 item 1 of this app give a Settings screen with no **Save** and no **Done**. Each change applies immediately.

The operator selected option A of three layouts. In option A, a row in the root of **Settings** shows the current
text. The row opens a page with the field and its help text.

## Decision

### R-FILTER-1: The place and the row

1. The root of **Settings** has the row **Saved filter** before the row **Diagnostics**.
2. The row shows the saved text at its end on one line. When the text is long, the row cuts it and shows an
   ellipsis. When no text is saved, the row shows **Off**.
3. The row opens the page **Saved filter** in the **Settings** back stack.

### R-FILTER-2: The page

1. The page has the title **Saved filter** and a back button. It has one text field on one line, with no automatic
   correction and no automatic capital letter. The empty field shows the example `-host:wavlake.com`.
2. The help text below the field is: "Search and Live hide each result that this filter removes. Library
   shows each saved item. Use a minus sign before each term. Example: -host:wavlake.com hides the releases from
   wavlake.com. Clear the field to show all results."
3. The page has no **Save** button. The app saves the text when the person presses the keyboard key **Done**, and
   when the person leaves the page. The app removes the spaces at the start and the end before the check. After a
   save with **Done**, the field loses the focus and the keyboard closes. When the check gives an error, the field
   keeps the focus and the keyboard stays open, so the person can correct the text.
4. When the check gives an error, the app keeps the previous saved text (musicindex ADR 0128 R-QUERY-24 item 4).
   The page shows each error below the field in the error color, and the field shows the error state. When the
   person leaves the page with an error, the page closes and the row shows the previous saved text.
5. When the check gives a warning, the app saves the text and the page shows each warning below the field
   (musicindex ADR 0128 R-QUERY-24 item 5). Each warning has the warning icon and the warning color of musicindex
   ADR 0068 R-STATUS-1 for an icon and a text.
6. A change of the text in the field removes the errors and the warnings that the page shows.

### R-FILTER-3: The storage

The app keeps the saved text in the SharedPreferences file `saved_filter`, with the string key `text`. The emulator
check writes this file through `adb shell run-as`, so the name and the key do not change without a new record.

### Durable And Situational Rules

Each rule of this record is situational. Each rule follows from the selection of option A on 2026-12-09. A change of
the Settings layout of the suite supersedes this record.

## How This Decision Is Checked

Mechanical:

1. The Settings model gives the row **Saved filter** before the row **Diagnostics** (R-FILTER-1 item 1).
2. The row value is null for an empty or blank text, and the text for other text (R-FILTER-1 item 2).
3. The editor model saves a text with no error, keeps the previous text for a text with an error, saves a text with
   a warning and gives the warning, removes the spaces at the ends, and removes the shown errors after a change of
   the text (R-FILTER-2 items 3 to 6). The save gives false only for a text with an error, and the page then keeps
   the keyboard open (item 3).
4. The navigation state encodes and decodes the page **Saved filter** (R-FILTER-1 item 3).
5. The warning color has the `status` warning values of `tokens.json` (R-FILTER-2 item 5).

Visual, for the operator, in dark and in light mode:

1. The row shows **Off** with no saved text, and `-host:wavlake.com` after a save.
2. The page shows the field, the example and the help text.
3. The page shows an error for the text `rain`, and a warning for the text `-host:wavlake`. The warning has the
   warning icon and the orange warning color, and it looks different from the help text.
4. After a save of `-host:wavlake.com`, the recent releases of the Search root have no release from wavlake.com.
   The root shows the note of musicindex ADR 0128 R-QUERY-26 item 5 only when the node does not apply `not_host` to
   `feeds/recent`.

## What This Record Leaves Open

1. The glossary row for **Saved filter** and **Off** (musicindex ADR 0087 R-WORD-13). The glossary is in the
   musicindex repository.
2. The iPhone app builds the same place, a Settings row before **Diagnostics**, and records it in its own ADR.
