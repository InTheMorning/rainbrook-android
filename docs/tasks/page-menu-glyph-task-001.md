# Page Menu Glyph Task 001: One Glyph On Each Row Of The Page Menu

Owners: musicindex ADR 0166 R-PAGEHEADER-1 item 3, musicindex ADR 0154 R-SLIDEICON-1 and R-SLIDEICON-2.
Status: done on 2026-12-27.

The operator accepted the mockup of this menu on 2026-12-27. The session `website` selected the Material names and put
them in `icons/map.json` of musicindex-assets `bb51f3d23a92792285bdb785189b338856389db7`. The operator did not examine
these names.

## Goal

Each row of the ⋯ menu in the bar of a page has one glyph. The same action has the same glyph in the slides, in ⋯ of a
track row and in ⋯ of a page.

## Files to read

- `/home/citizen/.agents/skills/asd-ste100/SKILL.md` for each comment and text
- `/home/citizen/.agents/skills/drunk-user-design/SKILL.md`
- `app/src/main/java/org/rainbrook/rainbrook/ui/PageHeader.kt`, `PageMenuItems` and `ReleaseFollowMenuItem`
- `app/src/main/java/org/rainbrook/rainbrook/ui/TrackRowSlide.kt`, `TrackRowAction.glyph()`
- `app/src/main/java/org/rainbrook/rainbrook/ui/PersonalPlaylists.kt`, the row **Delete Playlist**
- `scripts/check.sh`, the circle search of ADR 0154 R-GLYPH-1

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Glyph of an action | extend | app/src/main/java/org/rainbrook/rainbrook/ui/TrackRowSlide.kt | The page menu uses the same drawables. |
| Page menu | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PageHeader.kt | Only Support links has a glyph now. |
| Circle search | extend | scripts/check.sh | It must permit the glyph of Select. |

## Rules

1. The glyph is the `leadingIcon` of the row, with no accessible name:

   | Row | Material Symbol |
   | --- | --- |
   | Play Next, Add to Queue, Download, Remove Downloads, Report | the drawable of the same `TrackRowAction` |
   | Add to Playlist | `playlist_add` |
   | Follow | `add` |
   | Following | `check` |
   | Auto-boost | `bolt` |
   | Support links | `link` |
   | Select | `check_circle`, outlined (fill 0) |
   | Reverse order | `swap_vert` |
   | Delete Playlist | `delete` |

2. **Following** has the check mark at the start of the row and no second check mark at the end. **Reverse order** keeps its
   check mark at the end in the reversed order. The words and the semantics of the rows do not change.
3. `TrackRowAction.COPY_RSS_URL` changes from `link_default` to `content_copy_default`. Then `link` means only Support links.
4. New drawables, already in the tree: `check_circle_default.xml`, `swap_vert_default.xml` and `content_copy_default.xml`. They are the Android
   vector files of Material Symbols Outlined, with the license text of the present drawables.
5. The circle search of `scripts/check.sh` permits only `check_circle_default` in `PageHeader.kt`. All other circle icons
   in that file stay forbidden.
6. ⋯ of a track row uses the text color on each page, also in the Library, in Search and in the queue sheet. ⋯ of the page bar keeps the accent color.
   This choice of the orchestrator is open for the operator.
7. The other menus do not change.

## Acceptance criteria, mechanical

1. A test proves that each `PageMenuItem` that the app shows has a glyph, and that a shared action has the drawable of its
   `TrackRowAction`.
2. A test proves the glyph of Follow in the two states.
3. The gate passes. With a different circle icon in `PageHeader.kt`, the circle search fails.

## Acceptance criteria, visual

1. The rows agree with the accepted mockup in the light and the dark appearance.
2. At a font scale of 2, no word is cut off.

- Do not commit. Do not change `AGENTS.md`, `docs/`, `.claude/` or a different repository.
- At the end, report the changed files, the checks and each gap.
