# Plan: The Port Of The Library Rows

This plan is advisory. It makes no rule. Each rule needs a record in the repository that owns it.

The source is the brief `research_notes/ui-design/quiet-undo-and-icon-column-brief.md` of `~/build/musicindex-research`
(commit `329d99a`), Parts 1 to 3.

## The present app

- Task `library-rows-001` added the library state icon with its fixed column (ADR 0006).
- Task `library-rows-002` added the undo pill after a removal (ADR 0007).
- Task `queue-player-003` added the short pill of **Play Next** and **Add to Queue**, and the undo of an **Up Next**
  removal.

## 1. The undo pill and the short pill

musicindex ADR 0139 owns the rules: R-NOTICE-2 (removals), R-NOTICE-4 (**Play Next** and **Add to Queue**) and
R-NOTICE-5 (each other notice). Some items are proposals that the operator can change. The header of that record names
them.

- Do not port the undo message of Rainbrook that replaces a row.
- The release page already removes releases and tracks. These are the first removals that get the pill.
- The short pill comes with **Play Next** and **Add to Queue**.

The state of the one undo and the pill texts are in `PillModel` of musicindex-lib, from commit `3b2fbfc`.
`docs/tasks/api-task-024.md` of that repository gives its events and rules. This app keeps the timer, the pill and the
data that it puts back:

- Give the time from the accessibility settings of the system as `AtLeast`. When TalkBack is on, use
  `UntilNextAction`.
- Send `Clock` at `ends_at_ms` of the pill, and `Background` when the app goes to the background.
- Announce a pill one time for each `number`, because an undo pill can come back after a short pill.

Nothing blocks this part. The port of the first removal makes these changes:

1. `scripts/build-musicindex-ffi.sh` names a musicindex-lib commit that has `PillModel`.
2. An ADR of this app adopts musicindex ADR 0139.
3. The release page shows the undo pill.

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
