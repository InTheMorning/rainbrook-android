# Task iphone-look-001: The Buttons And The Player Have The iPhone Colors

- Status: done. The visual check is open for the operator.
- Date: 2026-12-27
- Owning decision: ADR 0012 R-LOOK-5 items 2 to 5, 7 and 10 to 12, and R-LOOK-8
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

Operator choice, 2026-12-27, relayed by the orchestrator session: the Android app must look like the iPhone app.

## Work

1. The icon buttons of the lists and the pages use `AccentIconButton`. ADR 0012 R-LOOK-8 gives the exceptions.
2. The information sheet closes with **Done** and the description sheet closes with **Close**, as on the iPhone.
3. The player layer has the card color and rounded top corners, with the page color behind the status bar.
4. The title of the player is in the center, 17 sp and semibold. The artist and the times have the secondary color.
5. The fill of an empty cover changes to `button-fill`, because the card fill is not visible on the card color.
6. The seek bar gets a thin track, a white rounded knob, and the song marks below the track.
7. The **Queue** button of the player gets the list glyph. **Add to Queue** keeps `queue_music`.

The Library state control does not change. Its color comes from `libraryItemColorRole` of the binding, as on the iPhone.

## Known differences

- On the iPhone, ⋯ of a track row on a public page is white. On the other iPhone lists, it has the accent color. The
  Android app has one control for these rows, and it has the accent color on each page.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Icon button with the accent color | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/AccentIconButton.kt` | It gives the accent color and the gray of a button that is not active. |
| Sheet with a title and a close control | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/InformationSheet.kt` | `TextSheet` gets the label of its close button. |
| Small centered title | new | `app/src/main/java/org/rainbrook/rainbrook/ui/SmallBarTitle.kt` | Searched `app/src/main/java/org/rainbrook/rainbrook/ui` for a title of 17 sp. No component has that size. |
| Seek bar | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerSeekRow.kt` | The `Slider` of Material 3 keeps the input and the semantics. The app draws its knob and its track. |
| List glyph | new | `app/src/main/res/drawable/format_list_bulleted_default.xml` | Searched `app/src/main/res/drawable` for a list glyph with no music note. |
| Fill of an empty cover | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/SuiteColors.kt` | It gives the token `button-fill`. |

## Acceptance criteria

Mechanical:

1. `PlayerButtonColorTest`, in dark and in light: the layer color, the two corners, the artist, the times and the
   buttons.
2. `ListButtonColorTest`, in dark and in light: the color of each button of ADR 0012 mechanical criterion 9.
3. `InformationSheetTest`: **Done** closes the sheet.
4. `EpisodeSongUiTest`: each song mark is below the knob, at the center of the knob position.
5. `scripts/check.sh` passes.

Visual, for the operator:

1. The player, the lists, the pages and the two sheets look like the iPhone app in dark and in light.
