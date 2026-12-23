# Task library-curator-dot-001: The Dot Of A Followed Curator Row

Date: 2026-12-21. Source: the orchestrator session, finding 8 of the review of Rainbrook `e3eb5a2`.
Owners: musicindex ADR 0119 R-CURATOR-8 items 1 and 2 and R-CURATOR-9 item 5, and musicindex ADR 0158 R-AGREED-2
item 3.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Dot token of the curator | reuse | scripts/build-musicindex-ffi.sh | `LibraryCuratorData.role` of the pin gives the token of the dot. |
| Dot colors | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/EntityColors.kt | It gives the color of each `RowDotColor`. |
| Row | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt | `EntityRow` has the `dot` parameter. |
| Row state | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryItemState.kt | It gets the dot of a curator value. |

## Goal

A row of **Curators you follow** and of **Public playlists** in the Library shows the dot of its curator value.
At this time, `ui/LibraryRoot.kt` line 331 gives `null` for the `dot` parameter of `EntityRow`.

## Design

- The binding selects the dot. `LibraryCuratorData.role` is the token of the dot: a known role, `neutral`, or `null`
  for a feed with no known role. Do not write a role sequence, a list of role names or a color in Kotlin.
- Add `fun LibraryCuratorData.dot(): Pair<RowDotColor, Boolean>` to `library/LibraryItemState.kt`. The second value
  is `true` for a hollow dot, as the `dot` parameter of `EntityRow` uses it.
  - A token that is the name of a `RowDotColor` entry, with no case difference, gives that entry and `false`.
  - `null` gives `RowDotColor.FEED` and `true`. This is the feed ring of the binding comment.
  - A token with no entry gives `RowDotColor.FEED` and `false`, as the default of `LibraryPlatform.swift` line 53 of
    the iPhone app does.
- `ui/LibraryRoot.kt` line 331 gives `row.curator?.dot()` for the `dot` parameter. A row with no curator value keeps
  `null`. Do not change `entity` for those rows: read the default of `EntityRow` and do not change the cover
  placeholder of a row with no curator value.
- Do not change other files in `app/src/main`.

## Acceptance Criteria

Mechanical, in a new file `app/src/test/java/org/rainbrook/rainbrook/library/LibraryCuratorDotTest.kt`:

1. `dot()` gives `LABEL` and `false` for the token `label`, `CURATOR` and `false` for `curator`, and `NEUTRAL` and
   `false` for `neutral`.
2. `dot()` gives `FEED` and `true` for a `null` token.
3. Each `RowDotColor` entry is the result for its name in lower case. The test reads `RowDotColor.entries`. It has no
   list of names.

Visual, for a person: a followed curator row of the Library shows a filled dot before the role label. The dot has the
color of the first role. This check is open until a person does it.

## Rules

- Do not commit. Leave the change in the working tree and report it.
- Do not run `scripts/check.sh` or Gradle. The main session runs the gate.
- Write each comment in Simplified Technical English. The skill is `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- Make no file in `/tmp`.
