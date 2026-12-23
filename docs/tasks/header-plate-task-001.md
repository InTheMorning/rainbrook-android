# Header Plate Task 001: The Tint Plate Of The Page Header Buttons

Owner: musicindex ADR 0131 R-ACT-14 item 1
(`~/build/musicindex/docs/adr/0131-a-tinted-button-keeps-its-contrast-in-each-state-and-on-each-cover.md`).

Source: the orchestrator session, 2026-12-23. The iPhone app sets the plate for each header action (`.glowHeader`).

Write prose and comments in Simplified Technical English (`~/.agents/skills/asd-ste100/SKILL.md`). Do not commit.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Tint fill | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/TintedButton.kt | `TintedButtonLook.fill` with `plate = true` gives the opaque fill. |
| Header buttons | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PageHeader.kt | `CircleButton` and `ReleaseStateControl` get the fill. |

## Steps

1. The token `background` is not the page color (`MaterialTheme.colorScheme.background`). Thus the plate shows only in a
   header with a glow. `HeaderGlow` draws a glow only with a cover and at API 31 or higher. Move that condition to one
   internal function, and use it in `HeaderGlow` and in step 2.
2. `PageScaffold` gives the result to its `header` through a composition local with the default `false`.
3. Add one composable that gives the `IconButtonColors` of the two buttons. With a glow, the container color is
   `TintedButtonLook.fill(dark, pressed = false, plate = true, below = <page color>)`. With no glow, it returns the
   colors that the buttons have now. Icon color, disabled colors, size and shape do not change.
4. Use these colors in `CircleButton` and `ReleaseStateControl`. Do not change other files of `app/src/main`.

## Checks

Mechanical, in a new test `app/src/test/java/org/rainbrook/rainbrook/ui/HeaderPlateTest.kt`:

1. The test draws each button with a glow, on a red area, in dark and in light. The pixels between the edge and the
   icon have the color of `accent-tint` over the token `background`. A tolerance of 2 of 255 is permitted.
2. With no glow, the same pixels have the color of `accent-tint` over the area behind the button.
3. The glow condition is false with no cover and at API 30, and true with a cover at API 31.

`ReleaseStateControlTest.kt` shows how a test draws the control and reads its pixels. Each failure message names
musicindex ADR 0131 R-ACT-14 item 1 and the fix. Run only this test class and `ReleaseStateControlTest`:

`env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew :app:testDebugUnitTest --tests '*HeaderPlateTest' --tests '*ReleaseStateControlTest'`

Visual, in the main session: a release page in the two themes, with a light cover and with a dark cover.
