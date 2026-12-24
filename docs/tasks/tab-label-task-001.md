# Task tab-label-001: Each Tab Label Is On One Line

- Status: done, with the visual check open
- Date: 2026-12-24
- Owning decision: ADR 0013 R-NAV-1 gives the four destinations. No decision gives the text size of the labels.
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

Operator choice: each tab label is on one line, with a limit on the text size of the tab labels only. The orchestrator
session selected it on 2026-12-24, and it is open for the operator. The tab bar of the iPhone has the same behavior.
TalkBack reads the full label.

The defect: at a font scale of 1.3, the French labels "Bibliothèque" and "Rechercher" break inside the word. At 2.0,
"Réglages" and "Settings" also break.

## Work

1. The tab labels use the font scale of the system, with a maximum. The maximum is the largest scale at which each
   label of `en`, `fr` and `fr-CA` fits on one line at a width of 360 dp.
2. A label has one line and no line break inside a word.

## The measured values

The Robolectric measurement used steps of 0.05 at a width of 360 dp. Each value is the largest font scale at which the
four labels fit on one line.

| Language | Largest scale | First label that breaks |
| --- | --- | --- |
| `en` | 1.70 | "Settings" |
| `fr` | 1.15 | "Bibliothèque" |
| `fr-CA` | 1.15 | "Bibliothèque", because `fr-CA` uses the four labels of `fr` |

`TAB_LABEL_MAX_FONT_SCALE` is 1.15 for all languages.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Tab bar | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt` | It draws the labels. |

## Acceptance criteria

Mechanical:

1. `TabLabelTest` uses a width of 360 dp and a font scale of 2.0. No label of the three languages needs a second line.

Visual, for the operator:

1. At the largest text size of Android, each tab label is on one line in French.
