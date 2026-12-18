# Accessibility Audit Task 002: The Audit Is A Ratchet

Owner: musicindex ADR 0148 R-UICHECK-4 and R-UICHECK-5 item 3.

Source: a message from the orchestrator session on 2026-12-18.

Status: done on 2026-12-18.

Operator choice, 2026-12-18, relayed by the orchestrator session: the gate of R-UICHECK-4 is a ratchet. A contrast
result on a disabled control is not a finding. The website session commits the revision of the ADR (items 4 to 7).

## Files

- New: `scripts/a11y-baseline.tsv`.
- Change: `app/src/androidTest/java/org/rainbrook/rainbrook/ui/AccessibilityAuditTest.kt`,
  `scripts/a11y-audit.sh`, `docs/tasks/a11y-audit-task-001.md` and `AGENTS.md`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Audit test | extend | app/src/androidTest/java/org/rainbrook/rainbrook/ui/AccessibilityAuditTest.kt | The listener removes the contrast results of disabled controls and writes the bounds in a column of their own. |
| Audit script | extend | scripts/a11y-audit.sh | The script compares the results with the baseline list after the run. |
| Baseline list | new | scripts/a11y-baseline.tsv | Searched `scripts/` and `app/src/`, and found no list of known results. |

## Design

1. The listener removes a result of `TextContrastCheck` or `ImageContrastCheck` when the element or a parent of the
   element is disabled. A Compose text in a disabled button is not disabled itself, so the test reads the parents. The
   code has a comment with the cause and ADR 0148 (R-UICHECK-5 item 3).
2. Each result line has the bounds in a column of their own. The key of a result is the screen state, the result type,
   the check class and the element, with no bounds and no ratio. Thus a different screen dimension gives the same key.
3. `scripts/a11y-baseline.tsv` lists the keys of the known results. Each line has a comment with the cause.
4. `scripts/a11y-audit.sh` gives exit code 1 for a result that is not in the list. It also gives exit code 1 for a
   line that has no result, so a fix removes its line in the same commit. It gives exit code 3 when it cannot run.
5. The script stays outside `scripts/check.sh`.

## Acceptance Criteria

### Mechanical

1. On an emulator at API 34 or higher, `scripts/a11y-audit.sh` gives exit code 0, and the results are only the
   two lines of the baseline list.
2. `scripts/check.sh` passes, and it does not run the audit.

### Visual

None.
