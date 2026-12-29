# Task glyph-003: The Icons Of Play Next And Add To Queue

- Status: done. The visual check is open for the operator.
- Date: 2026-12-29
- Owning decision: musicindex ADR 0154 R-SLIDEICON-1 and R-SLIDEICON-2
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

Operator choice, 2026-12-29: the two Android icons did not agree with the iPhone icons. **Add to Queue** uses the
Material Symbol `playlist_play`. **Play Next** uses a drawing of our own with the same lines and the play mark at the
top.

Material Symbols has no icon with the play mark at the top. A comparison of the shape with all 4304 symbols of the
font found none.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Glyph of an action | extend | app/src/main/java/org/rainbrook/rainbrook/ui/TrackRowSlide.kt | Each surface reads the drawable from this function. |
| Icon of Add to Queue | reuse | app/src/main/res/drawable/playlist_play_default.xml | The drawing does not change. |
| Icon of Play Next | new | app/src/main/res/drawable/playlist_play_first_default.xml | Searched the Material Symbols font and app/src/main/res/drawable. No icon has this shape. |

## Mechanical criteria

1. `TrackRowAction.PLAY_NEXT.glyph()` gives `playlist_play_first_default`, and `ADD_TO_QUEUE` gives
   `playlist_play_default`. `TrackRowSlideTest` checks this.
2. The page menu uses the same drawables. `PageMenuGlyphTest` checks this.
3. No file uses `queue_music_default.xml`, and the file is deleted.

## Visual criteria

1. In a swipe and in a ⋯ menu, a person can tell the two icons apart.
