# Field Panel Task 001: One Line For Each Row, And No Panel For An Empty Field

Owner:

- musicindex ADR 0118 R-QUERY-7 items 4 and 7, and R-QUERY-21 item 2

Source: a message from the orchestrator session on 2026-12-23. The operator made the choice on 2026-12-22.

Status: complete.

## Files

- Change: `app/src/main/java/org/rainbrook/rainbrook/search/FieldPanelRows.kt`,
  `app/src/main/java/org/rainbrook/rainbrook/ui/SearchRoot.kt`, `app/src/main/res/values/strings.xml` and
  `app/src/test/java/org/rainbrook/rainbrook/search/FieldPanelRowsTest.kt`.
- Add: `app/src/main/java/org/rainbrook/rainbrook/ui/SearchFieldPanel.kt` and
  `app/src/test/java/org/rainbrook/rainbrook/ui/SearchFieldPanelTest.kt`.
- Do not change other files. Do not commit.
- Write comments in the language of `~/.agents/skills/asd-ste100/SKILL.md`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Field panel rows | extend | app/src/main/java/org/rainbrook/rainbrook/search/FieldPanelRows.kt | The function already makes each row of the panel. |
| Field list rows | reuse | vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt | `fieldListRows` gives the rows, the range `edit` and the error. |
| Search panel view | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRoot.kt | The view moves from this file to `SearchFieldPanel.kt`, so a test can show it alone. |
| Live region | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/AccessibilitySemantics.kt | `politeLiveRegion()` stays on the note and the error. |

## Design

1. An empty field, or a field with only spaces, shows no panel. Remove the examples branch of the panel. The
   example queries in the results with no rows stay, below the heading **Examples**.
2. The panel draws nothing when it has no row, no names note and no error. It then has no height and no background.
3. A term with no letters gives no field rows. `fieldListRows` gives each field for such a term, so `fieldPanelRows`
   leaves out each `SearchFieldListRow.Field` when `edit.start` and `edit.end` are equal. The value rows and the name
   rows stay, for example after `kind:` with no typed value.
4. Each row is one line, and a text that does not fit ends with an ellipsis:
   - A field row: `token`, then `valuesText · example`.
   - A value row: `word`, then `description`.
   - A name row: the name, then the source.
5. In a field row and a value row, the second text gets the ellipsis first. In a name row, the name gets the ellipsis
   and the source stays complete, because ADR 0112 R-QUERY-19 needs the source of each row.
6. TalkBack reads a field row as the token, the values, the example and the description, with ", " between them. The
   other rows keep their spoken text. The panel does not show the field description.
7. The names filter note and the field error can wrap. They have no line limit.
8. Each row keeps the button role and a minimum height of 48 dp. Its text is in the vertical center. The panel keeps
   its maximum height of 220 dp, its scroll and its color.
9. `FieldPanelRow` has `id`, `title`, `detail`, `spoken` and `choice`. The property `values` goes away.
10. `SearchFieldPanel(rows, note, error, onChoice)` is an internal composable with no model.

## Tests

`FieldPanelRowsTest`, with the real binding and the cursor at the end of the text:

- An empty text, one space and `foo ` give no row.
- `art` gives the row `artist:` with the detail `VALUES · EXAMPLE`. Its spoken text has the description.
- `kind:` gives one row for each fixed value.
- A field error, for example `after:x`, gives no name row, and `fields.error` is not null. Select a text that the
  binding refuses.
- The present name row tests continue to pass.

`SearchFieldPanelTest`, with Robolectric and the pattern of `SearchPodcastUiTest`:

- No row, no note and no error give a height of 0.
- Rows with a long name, a long detail and a font scale of 2.0 each have one text line for each text and a minimum
  height of 48 dp. The source of a name row is complete.
- A long error has more than one line and no overflow.
- A tap on a row gives its `choice`.

## Checks

Mechanical: the unit tests of the two classes, and `scripts/check.sh` in the main session.

Visual, on the emulator in the main session: the panel for an empty field, a space, `art`, `foo `, `kind:` and a field
error, also at a font scale of 2.0.

## Results

2026-12-23:

- `scripts/check.sh` in the main session: all checks passed, 734 unit tests, 0 failures.
- Emulator, 320 x 640 dp, light mode, font scales 1.0 and 2.0: a space and `foo ` show no panel and no strip. `art`
  and each value of `kind:` show one line. The error of `after:x` wraps. `artist:ra` shows each name with its source.
  An empty field shows no panel at the font scale 1.0.
- A tap on the row `artist:` puts `artist:` in the field, and the names show.
- The results with no rows show the example queries below the heading **Examples**.
- Dark mode at the font scale 1.0: `art`, `kind:`, `after:x` and the results of `zzqxjv` are correct.
- The accessibility tree gives the row `artist:` its token, values, example and description as one button.

Not examined on the emulator: the speech of TalkBack and the names filter note.

Orchestrator choice, 2026-12-23: at a large font size, a long name ends early and the source stays complete. Rainbrook
does the same.
