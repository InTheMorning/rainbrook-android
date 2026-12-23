# Header Count Task 001: The Count Of A Partly Downloaded Release In The Page Header

The operator found this defect on 2026-12-20. On a release page with 2 of 3 tracks downloaded, the Library button of
the page header shows the ring and no count. musicindex ADR 0126 R-LIBRARY-3 item 1 and its visual criterion ("the
ring of Partly downloaded shows the count") ask for the count.

Cause: `ReleaseStateButton` in `ui/PageHeader.kt` draws only `LibraryStateSymbol`. `LibraryStateIcon` in
`ui/LibraryStateIcon.kt` draws the count text `library_partly_count` before the symbol, but the header does not use it.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Count text of a partly downloaded item | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LibraryStateIcon.kt | Move the count `Text` of `LibraryStateIcon` into one internal composable, and use it in the row icon and in the header. |
| Header Library button | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PageHeader.kt | `ReleaseStateButton` shows the count before its button. |

## Steps

1. In `ui/LibraryStateIcon.kt`, make an internal composable `LibraryPartlyCount(state: LibraryItemState)` from the
   count `Text` of `LibraryStateIcon`. It shows nothing for a state that is not `LibraryItemState.Partly`. Keep
   `clearAndSetSemantics {}` on the text, because the button label already gives the word "2 of 3 downloaded".
   `LibraryStateIcon` uses the new composable.
2. In `ui/PageHeader.kt`, `ReleaseStateButton` puts `LibraryPartlyCount(state)` before the `FilledTonalIconButton`
   in a `Row` with `verticalAlignment = Alignment.CenterVertically`. The `DropdownMenu` stays anchored to the button.
3. Add a Robolectric test in `app/src/test/java/org/rainbrook/rainbrook/ui/` that renders `ReleaseStateButton` with a
   `LibraryContent` or a test path that gives the state `LibraryItemState.Partly(2u, 3u)`, and proves that the text
   "2 of 3" shows. If `ReleaseStateButton` cannot get that state in a test, add an internal composable that takes
   the state and that `ReleaseStateButton` calls, and test that composable. Read the existing tests that use
   `LibraryStateIcon` and `ui/SemanticsHarness.kt` first.

## Acceptance criteria

Mechanical:

1. The new test proves that the header Library control shows the count text of `Partly(2, 3)`.
2. `LibraryStateIcon` and the header use the same count composable.
3. `scripts/check.sh` passes. Do not run it. The main session runs it.

Visual (a person checks):

1. The header of "The Heycitizen Experience", with 2 of 3 tracks downloaded, shows "2 of 3" next to the ring.

## Rules

- Write comments in Simplified Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
- Do not commit. Do not run an emulator. Do not change files out of this task. Put temporary files in `build/`.
- If a step needs a decision that this file does not give, stop and report it.
