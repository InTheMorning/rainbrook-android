# Glyph Task 001: Icon-Only Slide Buttons And Plain Glyphs

Owner: musicindex ADR 0154 (`~/build/musicindex/docs/adr/0154-the-phone-apps-use-plain-glyphs-and-icon-only-slide-buttons.md`),
R-SLIDEICON-1, R-SLIDEICON-2, R-GLYPH-1 and R-GLYPH-2. Read the ADR before you start.

Source: the orchestrator session, 2026-12-20.

Operator choice of this session, 2026-12-20, open for the operator: the icon of **Remove Download** is the Material
Symbol `file_download_off` (R-SLIDEICON-1 item 3).

Operator choice of this session, 2026-12-20, open for the operator: the selection mark of a row in selection mode
(`SelectionCircle`, `check_circle_fill1` and `radio_button_unchecked_default`) does not change. It is a selection
state, not a slide button, a header button, a menu icon or a row button (R-GLYPH-1 item 2). The check of step 6
names it as the one exception.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Slide buttons | extend | app/src/main/java/org/rainbrook/rainbrook/ui/TrackRowSlide.kt | `SlideButtons` draws the buttons. It gets the glyph and the color of each action. |
| Track menu | extend | app/src/main/java/org/rainbrook/rainbrook/ui/FeedPageScreen.kt | `LibraryTrackMenu` draws the ⋯ items. Each item gets the leading glyph. |
| State icon | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LibraryStateIcon.kt | The four glyph states get plain glyphs. The rings do not change. |
| Selection bar | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LibrarySelectionBar.kt | The add and remove actions use plain glyphs. |
| Player Info button | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PlayerInfoMenu.kt | The Info button uses `info_i`. |
| Download notification | extend | app/src/main/java/org/rainbrook/rainbrook/download/DownloadWorker.kt | The small icon uses `download_default`. |
| Gate | extend | scripts/check.sh | It gets the circle icon search of the ADR. |

## Steps

1. New drawables in `app/src/main/res/drawable/`, in the format of `queue_music_default.xml` (the same license
   comment, 24 dp, viewport `0 -960 960 960`). Take the path data from these files:
   - `build/symbols/playlist_play.svg` to `playlist_play_default.xml`
   - `build/symbols/playlist_add.svg` to `playlist_add_default.xml`
   - `build/symbols/remove.svg` to `remove_default.xml`
   - `build/symbols/arrow_downward.svg` to `arrow_downward_default.xml`
   - `build/symbols/priority_high.svg` to `priority_high_default.xml`
   - `build/symbols/info_i.svg` to `info_i_default.xml`
2. Slide buttons (R-SLIDEICON-1). Add one function that gives the glyph and the color of a `TrackRowAction`:

   | Action | Glyph | Color |
   | --- | --- | --- |
   | `PLAY_NEXT` | `playlist_play_default` | `0xFFBF5AF2` |
   | `ADD_TO_QUEUE` | `queue_music_default` | `0xFFC45F00` |
   | `DOWNLOAD` | `download_default` | `0xFF0A84FF` |
   | `ADD_TO_LIBRARY` | `add_default` | `0xFF248A3D` |
   | `REMOVE_DOWNLOAD` | `file_download_off_default` | `0xFF636366` |
   | `REMOVE_FROM_LIBRARY` | `remove_default` | `0xFF636366` |
   | `REMOVE_FROM_PLAYLIST`, `REMOVE_FROM_UP_NEXT` | `delete_default` | `0xFFFF453A` |
   | `ADD_TO_PLAYLIST` | `playlist_add_default` | `0xFF0A84FF` |
   | `COPY_RSS_URL` | `link_default` | `0xFF636366` |

   The last two actions are menu items in ADR 0152, so their color is only a fallback. Each slide button shows only
   the glyph in white, 24 dp, and no `Text`. The content description of the button is `item.label` (the glossary
   word of the crate). Keep the custom actions and the click as they are now.
3. The ⋯ menu (R-SLIDEICON-2): each `DropdownMenuItem` of `LibraryTrackMenu` gets `leadingIcon` with the glyph of
   step 2, with no content description (the text is the label), in the text color of the item. Do not use the slide
   color in the menu.
4. The state icon (R-GLYPH-2): `NotInLibrary` uses `add_default`, `InLibrary` uses `check_default`, `Downloaded`
   uses `arrow_downward_default` and `Failed` uses `priority_high_default`. The colors, the 48 dp frame, the words
   and the rings of Queued, Downloading and Partly downloaded do not change. The round header button of a page uses
   this icon, so it then shows a plain plus. Examine `PageHeader.kt` and change any other circle icon there.
5. Other circle icons (R-GLYPH-1): `LibrarySelectionBar.kt` uses `add_default` in place of `add_circle_default`, and
   `remove_default` in place of `do_not_disturb_on_default`. `PlayerInfoMenu.kt` uses `info_i_default`.
   `DownloadWorker.kt` uses `download_default` for the small icon. Delete each drawable that no code then uses
   (probably `add_circle_default`, `check_circle_default`, `arrow_circle_down_fill1`, `error_default`,
   `do_not_disturb_on_default` and `info_default`). Search the whole `app/src` before a delete.
6. The gate: add a step to `scripts/check.sh` that searches `app/src/main` for a drawable or icon name with
   `circle` (for example `R.drawable.add_circle_default` or `Icons.Filled.AddCircle`). The step allows only
   `check_circle_fill1` and `radio_button_unchecked_default` in `LibrarySelectionBar.kt`. A failure prints:
   `musicindex ADR 0154 R-GLYPH-1: an icon of the app is a plain glyph, not a circle variant. Use the plain Material Symbol, for example add in place of add_circle.`
   `CircleShape`, `drawCircle` and the progress rings are not icon names and must not match.
7. Tests in `app/src/test/java/org/rainbrook/rainbrook/ui/`:
   - Each slide button has one image, no text, and the content description of the crate word (R-SLIDEICON-1
     items 1 and 2). Use the existing slide tests and `ui/SemanticsHarness.kt`.
   - The function of step 2 gives the six color values of R-SLIDEICON-1 item 4 for the slide actions.
   - The state function gives `add_default`, `check_default`, `arrow_downward_default` and
     `priority_high_default` for the four glyph states. Change the existing state icon test.
   - Delete or change each test that asserts the old icons or the slide text.

## Rules

- Do not change the crate, the binding or the words.
- Write each comment in Simplified Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
- Do not commit. The main session reads the diff, runs the gate and commits.
- `/tmp` is a RAM disk. Use `build/` for temporary files.

## Checks

- `./gradlew testDebugUnitTest` passes.
- The search of step 6 passes, and it fails when you add `R.drawable.add_circle_default` to a Kotlin file for a test.
  Remove that test line after.

## Acceptance

Mechanical:

1. The slide button test finds one image, no text and the crate word for each button.
2. The color test finds the six values of R-SLIDEICON-1 item 4.
3. The state icon test finds the four plain glyph names.
4. The gate search finds no circle icon name outside the named exception.

Visual, for the operator (open until a person looks):

1. A slide to the right and to the left shows the glyphs and the colors with no text.
2. The ⋯ menu shows each word with the same glyph.
3. A release that is not in the Library shows a plain plus in the round header button.
4. A list shows four plain glyph states and three ring states.
