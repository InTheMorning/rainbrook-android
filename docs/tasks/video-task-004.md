# Task video-004: The Position Of A Format After A Version

- Status: done
- Library: musicindex-lib `aa60bc01dfb998186c11be20c93b04133b087c83`
- Date: 2026-12-24
- Owning decision: musicindex ADR 0165 R-SELECT-3 item 2
- Operator choice: none. The orchestrator selected this behavior on 2026-12-24. Work item 3 is open for the operator.
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

## Work

1. Move the pin to the musicindex-lib commit that changes `selectionStart`. The new form also gets the kept position, and
   gives `SelectionStart` with `start` and `keptPosition`. `PlayingSources` holds `keptPosition` for the current play and
   gives it to the next call. It is null when no version plays. The app has no rule for the kept position in Kotlin.
2. A format that the listener selects after a version starts at that position.
3. When a version cannot play and the trial goes back to a format, the format also starts at that position.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Play sources | extend | `app/src/main/java/org/rainbrook/rainbrook/player/PlayingSources.kt` | It knows if a version plays. |
| Start position | reuse | `app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt` | It calls `selectionStart` of the binding. The call changes with the pin. |

## Acceptance criteria

Mechanical: `QueueEndTest.aFormatAfterAVersionStartsAtThePositionOfTheMainRecording` passes. It selects two versions,
then a format, then a version that cannot play.
