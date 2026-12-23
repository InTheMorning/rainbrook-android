# Parity Task 002: Show Only On Releases

Task parity-001 applied the **Show** filter to Library **Tracks**. Rainbrook ADR 0046 item 11.2
(`~/build/xcode/rainbrook/docs/adr/0046-*.md`) puts the **Show** group only on **Releases**. The iPhone does the same.
This task removes the filter from **Tracks** and removes the **Show** group from the menu of each other segment.

The orchestrator gave this correction on 2026-12-20. If the operator wants **Show** on **Tracks**, the ADR changes
first.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Library menu state | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryModel.kt | `LibraryState.menu` gives the **Show** group only for `LibrarySegment.Releases`. |
| Library root | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LibraryRoot.kt | Remove the **Tracks** filter. |

## Steps

1. In `library/LibraryModel.kt`, `LibraryState.menu` gives the groups Sort, Show and View for `Releases`, and only
   Sort and View for each other segment with a list.
2. In `ui/LibraryRoot.kt`, use `rows.tracks` without a filter. Remove the `tracks` value that `filterRows` makes, and
   show `note(rows.tracks.isEmpty(), R.string.note_tracks)` as before task parity-001.
3. Remove the string `no_track_matches_filter` from `app/src/main/res/values/strings.xml`.
4. Update `LibraryModelTest`: the menu of `Releases` has Sort, Show and View. The menu of `Artists` and `Tracks` has
   Sort and View.

## Acceptance criteria

Mechanical:

1. `LibraryModelTest` proves the groups of item 4.
2. No code in `app/src/main` filters `rows.tracks` by `LibraryShow`.
3. `scripts/check.sh` passes. Do not run it. The main session runs it.

Visual (a person checks):

1. The Sort and View menu of **Tracks** has no **Show** group.

## Rules

- Write comments in Simplified Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
- Do not commit. Do not change files out of this task. Put temporary files in `build/`, not in `/tmp`.
- If a step needs a decision that this file does not give, stop and report it.
