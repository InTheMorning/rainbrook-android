# Plan: The Port Of The Library Rows

This plan is advisory. It makes no rule. Each rule needs a record in the repository that owns it.

The source is the brief `research_notes/ui-design/quiet-undo-and-icon-column-brief.md` of `~/build/musicindex-research`
(commit `114ccba`), Parts 1 to 3. The port has no start date and no task file.

## The present app

- `EntityRow` in `ui/SearchRow.kt` is the row of Search and the Library. It shows no library state icon.
- The release page adds and removes releases and tracks. The app has no undo.

## 1. A removal shows a small pill, and an addition shows no message

The operator selected this on 2026-12-11.

- Do not port the undo message of Rainbrook that replaces a row.
- A removal shows one small pill with the result and **Undo**. The pill floats above the mini player, or above the
  tab bar when no mini player shows. The list does not move for it.
- An addition shows its result only in the state icon. A failure continues to show its text at the row.
- **Play Next** and **Add to Queue** show the same pill with a short text, for example "Plays next". It stays for
  approximately 3 seconds and has no **Undo** (operator decision, 2026-12-11). The app has no queue editor today.
- Part 1 items 5 to 8 of the brief are proposals. They include the time of the pill and the end of the undo. Read the
  shared rule for them.

Open point: the brief proposes that the short pill can replace a removal pill on the screen, and that the system undo
continues to operate. Android has no equivalent gesture (Part 1 item 7). Thus a person could not use **Undo**
after that. The ADR of this app must give an answer. For example, the removal pill can come back.

Blocked by: the shared rule. The website session writes it in musicindex, and the orchestrator reports its commit.
Then an ADR of this app adopts the rule, before the code.

## 2. The library state icon has a fixed column

- The icon uses the seven states of musicindex ADR 0126.
- The icon always has the same frame, with a tap or with no tap. On Android, the touch target is 48 dp.
- The duration has one column width in a list, aligned at the right. A row with no duration in that list keeps the
  width.
- The text "2 of 3" is at the left of the ring and does not move it.
- The layout for the very large text sizes puts the duration below the second line (Rainbrook ADR 0044 item 51). The
  icon column is also fixed there.

Checks of the port:

- Mechanical: a test proves the same icon center for each of the seven states. It uses the durations "3:05" and
  "12:40", a row with no duration, and a row with and without a tap.
- Visual: in each list with two or more states, the icons are on one vertical line.
