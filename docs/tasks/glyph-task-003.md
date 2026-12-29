# Task glyph-003: The Icons Of Play Next And Add To Queue

- Status: done. The visual check is open for the operator.
- Date: 2026-12-29
- Owning decision: musicindex ADR 0154 R-SLIDEICON-1 and R-SLIDEICON-2
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

Operator choice, 2026-12-29: the two icons have the shape of the iPhone icons, with the play mark at the left. They are
two drawings of our own. The iPhone icons are `text.line.first.and.arrowtriangle.forward` and
`text.line.last.and.arrowtriangle.forward`.

Material Symbols has no icon with the play mark at the left. A comparison of the shape with all 4304 symbols of the
font found none.

The same change gives `hearing_default.xml` the drawing of the current Material Symbols release and `lock_default.xml`
the outlined form that `icons/map.json` of musicindex-assets tells.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Glyph of an action | extend | app/src/main/java/org/rainbrook/rainbrook/ui/TrackRowSlide.kt | Each surface reads the drawable from this function. |
| Icon of Add to Queue | new | app/src/main/res/drawable/queue_last.xml | Searched the Material Symbols font and app/src/main/res/drawable. No icon has this shape. |
| Icon of Play Next | new | app/src/main/res/drawable/queue_first.xml | Searched the Material Symbols font and app/src/main/res/drawable. No icon has this shape. |

## Mechanical criteria

1. `TrackRowAction.PLAY_NEXT.glyph()` gives `queue_first`, and `ADD_TO_QUEUE` gives `queue_last`. `TrackRowSlideTest`
   checks this.
2. The page menu uses the same drawables. `PageMenuGlyphTest` checks this.
3. No file uses `queue_music_default.xml` or a `playlist_play` drawable, and those files are deleted.

## Visual criteria

1. In a swipe and in a ⋯ menu, a person can tell the two icons apart.
