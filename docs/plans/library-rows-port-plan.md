# Plan: The Port Of The Library Rows

This plan is advisory. It makes no rule. Each rule needs a record in the repository that owns it.

The source is the brief `research_notes/ui-design/quiet-undo-and-icon-column-brief.md` of `~/build/musicindex-research`
(commit `329d99a`), Parts 1 to 3. The port has no start date and no task file.

## The present app

- `EntityRow` in `ui/SearchRow.kt` is the row of Search and the Library. It shows no library state icon.
- The release page adds and removes releases and tracks. The app has no undo.

## 1. The undo pill and the short pill

musicindex ADR 0139 owns the rules: R-NOTICE-2 (removals), R-NOTICE-4 (**Play Next** and **Add to Queue**) and
R-NOTICE-5 (each other notice). Some items are proposals that the operator can change. The header of that record names
them.

- Do not port the undo message of Rainbrook that replaces a row.
- The release page already removes releases and tracks. These are the first removals that get the pill.
- The app has no queue editor today, so the short pill comes with **Play Next** and **Add to Queue**.

musicindex ADR 0139 leaves some points open. The orchestrator gave these answers in the brief, and the operator can
change each one:

- The undo pill comes back when a short pill leaves, for the rest of its time. Without this, Android has no path to
  **Undo**, because it has no shake gesture.
- The texts are `Plays next`, `Added to Up Next`, `3 tracks play next` and `Added 3 tracks to Up Next`.
- TalkBack announces the text of each pill. The focus does not move.
- The unfollow does not change.

The state of the one undo and the pill texts come from musicindex-lib (musicindex ADR 0117 R-CORE-1 item 4). The timer
and the pill are in this app.

Blocked by: the commit of musicindex-lib with the undo state and the texts. The orchestrator reports it. An ADR of
this app adopts the rule with the port of the first removal. It also records the answers above.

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
