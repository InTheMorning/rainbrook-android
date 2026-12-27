# Task player-button-color-001: The Small Buttons Of The Player Have The Accent Color

- Status: done. The visual check is open for the operator.
- Date: 2026-12-27
- Owning decision: ADR 0012 R-LOOK-5 item 9
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

Operator choice, 2026-12-27, relayed by the orchestrator session: the small buttons of the Android player get the
accent color, as on the iPhone.

## Cause

`IconButton` of Material 3 uses the content color of its parent when it gets no color. That color is white in dark and
black in light. The iPhone app sets the accent color as the tint of its root view, so each button gets it.

## Work

1. `AccentIconButton` is an `IconButton` with the accent color. A button that is not active keeps the gray default.
2. Close, **Queue**, the transport buttons beside the main control, the output control and **Info** use it.
3. The Library state control, the Boost heart, the source line and the controls on a video do not change. They agree
   with the iPhone.

The contrast of the accent color on the player background is 5.39:1 in dark and 5.41:1 in light. On the card color of
ADR 0012 R-LOOK-5 item 2, it is 4.37:1 in dark and 6.03:1 in light. WCAG 1.4.11 asks for 3:1.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Icon button with the accent color | new | `app/src/main/java/org/rainbrook/rainbrook/ui/AccentIconButton.kt` | Searched `app/src/main/java/org/rainbrook/rainbrook/ui` and `TintedButton.kt`. `TintedButton` has a fill and a label, and no icon button takes the accent color. |
| Accent color | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/SuiteColors.kt` | It gives the token `accent`. |

## Acceptance criteria

Mechanical:

1. `PlayerButtonColorTest`: in dark and in light, the six small buttons of a track have pixels of the accent color. No
   button except the main control has a pixel of the default content color.
2. `scripts/check.sh` passes.

Visual, for the operator:

1. The player has the same button colors as the iPhone in dark and in light.
