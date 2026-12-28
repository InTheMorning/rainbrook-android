# Tray Task 001: The Three Live Labels Fit At A Large Text Size

- Status: done. The mechanical criteria pass in the gate. The visual criterion is open for the operator. The shots are
  `part2-segments-large.png` and `part2-segments-large-fr.png` in `musicindex-research/check-apks/my-stations-android/`.
- Date: 2026-12-28
- Owner: musicindex ADR 0051 R-SEG-1 item 5 and ADR 0149 R-PODSEARCH-1 item 7. ADR 0012 R-LOOK-3 for the tray.
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`. Read `~/.agents/skills/drunk-user-design/SKILL.md` first.
- Limits: do not commit. Do not start an emulator. Put no file of more than 100 MB in `/tmp`, and delete your temporary
  files. Do not change `docs/`, `AGENTS.md`, `scripts/` or `vendor/`. The main session does that.

## Goal

At a font scale of 2.0, the tray of **Live** cuts "Podcasts" to "Pod". A person must read the three labels in full, with
no scroll.

Session choice, open for the operator: when the labels do not fit, the text of the tray becomes smaller, and only as much
as necessary. The option of a second label line does not fit the French labels. The option of one segment below the
other uses too much height.

## Files to change

- `app/src/main/java/org/rainbrook/rainbrook/ui/Tray.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/LiveRoot.kt`: only the `Tray` call
- `app/src/test/java/org/rainbrook/rainbrook/ui/TrayScrollTest.kt`, or a new `TrayFitTest.kt` beside it

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Tray | extend | app/src/main/java/org/rainbrook/rainbrook/ui/Tray.kt | ADR 0012 R-LOOK-3 item 2 permits one tray only. |
| Label test at 360 dp | reuse | app/src/test/java/org/rainbrook/rainbrook/ui/TabLabelTest.kt | It shows how a test sets the language and the font scale. |

## Rules

1. `Tray` gets the argument `shrinkLabels: Boolean = false`. **Live** gives `shrinkLabels = true` and no longer gives
   `fitLabels`. Each other tray keeps its behavior.
2. With `shrinkLabels`, the tray does the first of these steps that fits its width:
   - Equal widths, as now.
   - Each segment has the width of its label, and the space at each side is less than 12 dp, but not less than 4 dp. The
     segments share the remaining width equally, so the tray fills its width.
   - The same widths with 4 dp at each side, and a smaller text. The size is the largest size that fits.
3. The text never becomes smaller than its size at a font scale of 1.0. If the labels do not fit at that size, the row
   scrolls with the edge fade, as it does with `fitLabels`.
4. The font scale of Android 14 is not linear. Calculate the size in pixels, and change it to `sp` with `LocalDensity`.
   Measure the labels again at the new size. The line height gets smaller with the text.
5. Measure the semibold weight, as now. A segment keeps its minimum height of 48 dp.

## Mechanical criteria

1. At 360 dp less the 16 dp at each side, and at the font scales 1.0, 1.3, 1.5, 1.8 and 2.0, no label of **Live** in
   `en`, `fr` and `fr-CA` has a visual overflow. Each segment is inside the tray, and there is no edge fade. Read the text
   layout through the tag `tray-label:LABEL`.
2. At the scale 1.0, the widths and the text size are the same as without `shrinkLabels`.
3. At the scale 2.0, the text is larger than at the scale 1.3.
4. With six long labels at 300 dp, the row scrolls, and its text is not smaller than at the scale 1.0.
5. The test of criterion 1 fails without the change of `Tray.kt`. Say how you proved this.
6. The new test, `TrayScrollTest`, `TalkBackSemanticsTest` and `PodcastsFirstViewUiTest` pass with
   `GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches ./gradlew --offline
   -Pkotlin.compiler.execution.strategy=in-process :app:testDebugUnitTest --tests ...`. The main session runs the gate.

## Visual criteria

A person judges the tray of **Live** at a font scale of 2.0. Each label is complete and easy to read.
