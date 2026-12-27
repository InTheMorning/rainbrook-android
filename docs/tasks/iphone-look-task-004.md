# Task iphone-look-004: The Cards Of Live, The Empty Cover And The Error Text Follow The iPhone

- Status: done. The visual check is open for the operator.
- Date: 2026-12-27
- Owning decision: ADR 0012 R-LOOK-2 item 9, R-LOOK-5 items 4 and 5, and R-LOOK-6 item 1
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

The orchestrator session sent these points after commit `92524ec`.

## Work

1. An empty cover shows the Material Symbol `radio`. The map of musicindex-assets `317629c` gives it for the meaning
   `station`.
2. Each cover has the art radius of 6 % of its edge, through `artShape`.
3. The status and the error text are directly below the last text line of the player. With no artist, there is no empty
   line.
4. The lists of **Live** are in cards with the separators, the section names and the row content of the iPhone. A
   comparison of the same segment in the two apps gave the differences.
5. A walk on the emulator examined **Live**, the other roots and the player. It used light, dark, French, and French at
   the font scale 2.0.

## Known limits

- At the font scale 2.0 with an error text of four lines, the player is higher than the screen. It scrolls, and each
  control stays available.
- ⋯ is vertical, as the icon map gives for Android. It opens the menu of ADR 0008 R-LIVE-3 item 5. A station row has no
  slide to delete.
- ADR 0012 R-LOOK-2 item 1 gives cards to the pages below **Settings**. Those pages have no cards. This task does
  not change them.
- The other error texts and the names of the skip reasons wait for musicindex-lib.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Card of a lazy list | new | `app/src/main/java/org/rainbrook/rainbrook/ui/CardRows.kt` | Searched `app/src/main` and musicindex-lib. `SettingsRoot.kt` uses `SegmentedListItem`, which has the shapes and gaps of Material 3. musicindex-lib has no screens. |
| Cover | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/TrackArtwork.kt` | `artShape` and the radio glyph are the defaults of each cover. |
| Mosaic cover | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/EntityArtworkView.kt` | It uses the same shape. |
| Text block of the player | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerScreen.kt` | One column with a minimum height holds the texts. |

## Acceptance criteria

Mechanical:

1. `PodcastsFirstViewUiTest`: the station rows, the live rows and the empty texts of **Live**.
2. `ArtShapeTest`: the art radius for each edge.
3. `PlayerPositionsTest`: the status is directly below the artist, or below the title when there is no artist.
4. `scripts/check.sh` passes.

Visual, for the operator:

1. **My Stations**, **Music** and the player with an empty cover look like the iPhone app in dark and in light.
