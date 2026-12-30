# ADR 0012: The Pages, The Tray And The Player Have The iPhone Look

- Status: Accepted on 2026-12-16. The operator approved the record with "start it". No test enforces each rule, so
  this record stays current.
- Date: 2026-12-16
- Revised: 2026-12-16. R-LOOK-1 item 2 and mechanical criterion 3 give the page color to `surface`. Thus the top
  bars and the rows of a plain list are on the page. The first shots showed card-colored bars on the page color.
  R-LOOK-5 item 4 and R-LOOK-6 item 1 use the art radius of musicindex ADR 0021 R-ART-4 item 5 (operator selection
  of 2026-12-16, musicindex `451db6f`). That closes the artwork half of open point 2.
- Revised: 2026-12-24, R-LOOK-2 item 7. Operator choice, 2026-12-24, as the orchestrator session relayed: the root of
  **Settings** gets the groups of Material 3, and the pages below it keep their look.
- Revised: 2026-12-25, R-LOOK-5 items 4 to 8. Operator choice of 2026-12-25 for the two phone apps (musicindex ADR 0165
  R-VIDEO-1 item 2, R-VIDEO-2 item 8 and R-VIDEO-4).
- Revised: 2026-12-27, R-LOOK-5 item 9. Operator choice, 2026-12-27, as the orchestrator session relayed: the small
  buttons of the player get the accent color, as on the iPhone.
- Revised: 2026-12-27, R-LOOK-5 items 2 to 5 and 7, and R-LOOK-8. Operator choice, 2026-12-27, as the orchestrator
  session relayed: the Android app must look like the iPhone app. This closes open point 2.
- Revised: 2026-12-27, R-LOOK-5 items 10 to 12. Operator choice, 2026-12-27, as the orchestrator session relayed: the
  seek bar and the **Queue** glyph get the iPhone shape, and the buttons get no round plate.
- Revised: 2026-12-27, R-LOOK-5 item 13 and R-LOOK-8 item 2. The status line gets the iPhone colors, and the sheets
  **Queue** and **Songs** get the centered title. Both follow the operator choice of 2026-12-27 for the iPhone look.
- Revised: 2026-12-27, R-LOOK-2 item 8 and R-LOOK-5 items 5, 14 and 15. The title of **Live** during a scroll, the
  station name below the cover, the gray **Info** button and the error text follow the iPhone. The source is the
  operator choice of 2026-12-27 for the iPhone look.
- Revised: 2026-12-27, R-LOOK-2 items 6 and 9, R-LOOK-5 items 4 and 5, and R-LOOK-6 item 1. The lists of **Live** get
  the cards of the iPhone, an empty cover gets the radio glyph, and the error text is directly below the title. The
  source is the operator choice of 2026-12-27 for the iPhone look.
- Revised: 2026-12-27, R-LOOK-2 items 1, 2 and 9. The pages below **Settings** get the corners, the inset and the
  section header of the cards of **Live**. The iPhone app shows the same values on an iOS simulator on 2026-12-27. The
  source is the operator choice of 2026-12-27 for the iPhone look.
- Revised: 2026-12-27, R-LOOK-2 items 9 to 11. A text field and a choice on a page below **Settings** get the row of the
  iPhone. Item 9 gives the station row of musicindex ADR 0172. The source is the operator choice of 2026-12-27 for the
  iPhone look.
- Revised: 2026-12-27, R-LOOK-8 item 1. ⋯ of a track row has the text color, as on the iPhone. The orchestrator session
  selected this color. The selection is open for the operator.
- Revised: 2026-12-28, R-LOOK-2 item 9. A row of **Podcasts** gets the form of musicindex ADR 0140 R-LIVETAB-5.
- Revised: 2026-12-28, R-LOOK-2 item 9 and R-LOOK-8 item 1. A station row gets the form of musicindex ADR 0140
  R-STATION-5, with ⋯ in gray as in the accepted frame.
- Revised: 2026-12-30, R-LOOK-1 items 1 and 4. The secondary text gets the color `text-muted`. Operator choice,
  2026-12-30, as the orchestrator session relayed. The earlier light value had a contrast of 3.17:1 to 3.44:1 on the
  examined screens, below 4.5:1. The new value has 5.44:1 or more there.
- Owner: operator
- Bar: opposite choice by mistake. ADR 0004 named Material 3 components for the segmented control and the player
  screen. An agent can keep a Material default where the iPhone has a different look.
- Restated in: [ADR 0013](0013-the-tabs-the-library-the-player-and-the-back-behavior.md). This record changed ADR 0004
  in four places: R-NAV-4 item 1, R-NAV-5 item 2, R-NAV-13 item 1 and §Where Android Differs From The iPhone.
  ADR 0013 consolidates ADR 0004 and restates these changes.
- Uses: Rainbrook ADR 0041 items 6 to 9. Rainbrook ADR 0048 §The player screen items 39 and 40.
- Uses: musicindex ADR 0051 R-SEG-1 and R-SELECT-1, ADR 0032 R-DOT-2, ADR 0068 R-TARGET-1 and ADR 0117 R-CORE-4.
- Uses: ADR 0006 of this app.
- Source: the side-by-side shots of 2026-12-16 in `build/look/shots/` (not in Git), and the inventory
  `build/look/inventory.txt`. The iPhone build is `operator-b1dd9ea`.
- Operator choice, 2026-12-16: "Same look, Android behavior". The app copies the look of the iPhone app. It keeps the
  system back action, predictive back, the media notification and TalkBack.
- Operator choice, 2026-12-16: the scope is the pages and lists, the tray and the search field, and the player and the
  mini player. The navigation bar and its icons (ADR 0006 and ADR 0013 R-NAV-2) do not change.
- Class: situational. Supersede this record when the iPhone app changes the look of one of these items.

## Terms

- **Tray**: the segmented control of musicindex ADR 0051 R-SEG-1. A tray holds the segments, and the selected segment
  has the look of R-SELECT-1. This is a project term.
- **Grouped colors**: the page, card and label colors of the iOS grouped list style. Rainbrook ADR 0041 item 6 keeps
  these colors on the iPhone in place of the token colors. This is a project term.
- **Card**: a group of rows with a rounded fill on the page color, with a space at each side. iOS calls this style
  "inset grouped".

## Context

On 2026-12-16 the operator compared the two apps and found the Android look "very different". The shots show these
causes:

1. The iPhone page is black (`#000000`) and its cards are `#1C1C1E` (Rainbrook ADR 0041 item 6). The Android page and
   rows are `#0B0B0D` and `#1C1C1F` from `tokens.json`, with no card shape. The Android pages look gray and flat.
2. The iPhone has the tray of Rainbrook ADR 0041 items 7 to 9. Android has the Material 3 segmented button row on
   **Live** and **Library**, and Material tab rows with an underline on **Search**.
3. The iPhone player is a sheet: rounded top corners, a centered small title, a wide artwork with rounded corners and
   a bold centered track title. The Android player is a Material screen with a title at the start and a small artwork.
4. The iPhone mini player shows the boost heart. The Android mini player shows the word **Boost**.

ADR 0004 §Where Android Differs From The iPhone chose the Material 3 components. The operator now wants the iPhone
look, with the Android behavior.

## Decision

### R-LOOK-1: The grouped colors

1. The app uses the grouped colors of Rainbrook ADR 0041 item 6 for the page, the card and the text:

   | Role | Dark | Light |
   | --- | --- | --- |
   | Page | `#000000` | `#F2F2F7` |
   | Card | `#1C1C1E` | `#FFFFFF` |
   | Raised fill in a card | `#2C2C2E` | `#F2F2F7` |
   | Text | `#FFFFFF` | `#000000` |
   | Secondary text | `#A1A1A6` | `#5C5C62` |
   | Separator | `#545458` at 65 % | `#3C3C43` at 29 % |

   The page and the card values come from the iPhone shots. The text and separator values are the documented iOS
   label and separator colors. That is an inference from the iOS documentation, and the shots do not prove it.
   The secondary text is `text-muted` of `tokens.json`. The icons that use the secondary text color have it also,
   for example the icons of the destinations that are not selected.
2. Each page draws the page color. The color scheme gives the page color to `background` and `surface`. Thus
   a top bar and the rows of a plain list are on the page. The scheme gives the card color to `surfaceContainer`, so
   the navigation bar, a menu and a sheet have the card color. A card draws the card color itself (R-LOOK-2 item 1).
3. The app keeps the accent, the danger, the tint, the selected and the fill colors of `tokens.json`. Rainbrook ADR
   0041 items 1 to 5 also keep them on the iPhone.
4. The app does not change `tokens.json` (musicindex ADR 0032 R-DOT-2). The other grouped colors are platform
   values of this app, in the same way as on the iPhone.

### R-LOOK-2: The pages and the lists

1. A list of rows, for example on **Settings** and its pages, is in cards. A card has 16 dp at each side, the card
   color and corners of 26 dp. The corner size comes from a screenshot of iOS. The rows start 20 dp from the edge of
   the card. A row in a card has a separator at its start inset, and the last row has no separator.
2. A section header is above its card, in the secondary text color, at 16 sp, semibold. A section footer is below its
   card, in the secondary text color, at the footnote size (13 sp).
3. A row that does an action and opens no page, for example **Add Private Feed…**, has the accent color.
4. The root of **Live** and the root of **Search** show a large bold title at the start (34 sp). The root of
   **Library** and the root of **Settings** show a small centered title (17 sp, semibold). ADR 0013 R-NAV-4 item
   1 restates this title style.
5. A page that the listener opened from a destination shows a small centered title, with the Up button of ADR 0013
   R-NAV-4 item 3.
6. The rows of a list that is not a group of settings, for example the tracks of a release page, keep their current
   layout. They get the colors of R-LOOK-1. Item 9 gives the exception for **Live**.
7. Exception to item 1: the root of **Settings** uses the grouped list of Material 3, `SegmentedListItem`. Each group
   has the shapes and the gap of `ListItemDefaults`, and no separator. A row has the card color, a plain glyph in a
   round container of 40 dp in the color `primaryContainer`, the title, and the value below the title. It has no
   chevron. The glyph is decoration, so TalkBack does not read it. The pages below **Settings** keep item 1.

8. When the list of **Live** is scrolled, its large title becomes the small centered title of item 4. At the top of the
   list, the large title shows again. The title of **Search** stays large during a scroll. Both agree with the iPhone
   app on an iOS simulator on 2026-12-27.
9. Each list of **Live** is in the cards of items 1 and 2, as on the iPhone:
   - The separator starts at the text of the row.
   - A station row has the form of musicindex ADR 0140 R-STATION-5. The plus is in the header of **Stations**.
   - A live row and a **Recently live** row have the same form. They have no Library state icon. A row of the segment
     **Podcasts** has the form of musicindex ADR 0140 R-LIVETAB-5.
   - An empty station list and a list with no followed artist show the texts of the iPhone.
10. A text field on a page below **Settings** is a card row with no outline and no fill (`CardTextField`). The label is
    at the start and the value is at the end. The error is in the same row, below the value. From a font scale of 1.8,
    the label is above the value. The field of **Saved filter** has no visible label. The sheets, the dialogs and the
    station editor keep the Material 3 field, but **Auto-boost settings** of the boost sheet uses these rows.
11. A choice from a list on a page below **Settings** is one card row with the help text, the current value and a menu
    (`CardMenuRow`). The page shows no radio buttons.

### R-LOOK-3: The tray

1. Each segmented control of **Live**, **Library** and **Search** is a tray of musicindex ADR 0051 R-SEG-1 and
   R-SELECT-1. Rainbrook ADR 0041 items 7 to 9 give the same rule. This includes the scopes and the browse tabs of **Search**.
2. The app has one tray composable. Each screen uses it. The app does not use `SegmentedButton`, `TabRow` or
   `ScrollableTabRow` for a segmented control.
3. The tray uses the values of `shape.segmented` and the colors `fill-soft`, `selected-top`, `selected-bottom`,
   `selected-edge` and `selected-highlight`. `SuiteColors` and a new shape object hold these values. A test
   compares each value with the copy of `tokens.json`.
4. A segment is 48 dp high (musicindex ADR 0068 R-TARGET-1 on Android).
5. The tray is one TalkBack group. Each segment states its label, its position and its selected state.

### R-LOOK-4: The search field

1. The search field on **Search** is a rounded field with the radius `radius.field` and the fill `button-fill` of
   `tokens.json`. It has a search icon at the start and a clear button at the end while it has text.
2. The field has no underline and no outline.

### R-LOOK-5: The player screen

1. The player screen stays a full-screen layer with the behavior of ADR 0013 R-NAV-6. Only its look changes.
2. The layer has the card color. Its top corners have the shape of the sheets of Material 3, 28 dp. The area of the
   status bar above the layer shows the page color.
3. The top bar has the close button at the start, in the accent color. The source name of Rainbrook ADR 0048 item
   40 is in the center (17 sp, semibold). A second line shows the episode name when there is one.
4. The artwork is square and fills the width less the screen margin of 16 dp at each side. Only the available height
   can make it smaller (musicindex ADR 0165 R-VIDEO-4 items 3 and 4). Its corner radius is the art radius of
   musicindex ADR 0021 R-ART-4 item 5: 6 % of the edge, rounded to a full dp, with a minimum of 4 dp. The iPhone uses
   the same rule. An empty cover has the fill `button-fill` of `tokens.json`, so the square shows its full size on the
   card color. Its glyph is `radio_default`, the Material Symbol for the meaning `station` of musicindex-assets, in the
   text color of the lowest level (`#3C3C43` or `#EBEBF5` at 30 %).
5. The track title is bold and in the center. The artist is below it, in the center and in the secondary
   text color. The status, **Live now** and the source line are directly below the last text line, with no empty
   line. The text block has a constant minimum height, so the controls do not move when a text of one line changes.
   A station with no track shows the station name as the title, in each state of the player. The top bar also shows it.
   Rainbrook ADR 0058 item 39 gives the same rule.
6. In a landscape window with a height below 480 dp, the artwork is at the start and the controls are at the end, as on
   the iPhone. The transport buttons and the player row then share one line.
7. The seek row has a slot of constant height. With no seek range and no window, the slot is empty, takes no input and
   is not in the semantics tree (musicindex ADR 0165 R-VIDEO-4 items 1 and 2). The times have the secondary text
   color. On a video in full screen they are white.
8. When the height is too small for the full artwork and a title of two lines, the title has one line.
   - Choice of this session, open for the operator.
9. Each small button of the player has its glyph in the accent color, in dark and in light: close, **Queue**, the two
   transport buttons beside the main control, the output control and **Info**. A button that is not active is gray.
   The Library state control keeps the color of its state. The Boost heart keeps its gray with no wallet. The controls
   on a video stay white.
10. The seek bar is a thin track of 6 dp with a white rounded knob of 37 x 24 dp. The played part has the accent color,
    and the other part has the fill `button-fill` of `tokens.json`. The touch area is 48 dp high. Each song of an
    episode has a mark of 2 x 10 dp in the accent color, directly below the track. The knob does not hide the full
    mark. On a video in full screen, the track, the marks and the knob are white.
    - The iPhone app uses the slider of the system, so its code has no sizes. The sizes of the track and the knob come
      from a screenshot of iOS. The size of the mark comes from the iPhone code.
11. The **Queue** button has the list glyph `format_list_bulleted`, with no music note. The action **Add to Queue** is
    a different meaning and keeps the glyph of musicindex ADR 0154 R-SLIDEICON-1.
12. The close button and the **Queue** button have no round plate. This is an accepted difference from the iPhone.
13. The status text has the secondary text color. When `playbackErrorMessage` of the binding gives a text for the
    playback state, the status text has the danger color.
14. When the player gives an error before the first audio, the status is "The stream could not play. Check the URL,
    network connection, and stream format." The text is in the resources of this app until musicindex-lib gives it
    (musicindex ADR 0117 R-CORE-1).
15. **Info** has the station group only while the station connects, plays or has a pause (Rainbrook ADR 0058 item 49).
    With no group, **Info** is not active.

### R-LOOK-6: The mini player

1. The mini player shows the artwork at 52 dp, the title, the artist, the boost button and the main control. The
   artwork corners have the art radius of musicindex ADR 0021 R-ART-4 item 5. An empty cover has the
   glyph `radio_default` in the secondary text color, as in each list.
2. The boost button shows the boost heart that `AutoBoostHeart.kt` draws for the player. It has no word. TalkBack
   reads **Boost**. ADR 0013 R-NAV-5 item 2 restates this rule.
3. The main control is a filled circle symbol of 36 dp in a target of 52 dp.
4. The mini player has the fill of the navigation bar and a separator line at its top.

### R-LOOK-7: Where The Look Lives

1. The Compose code holds the look. No view model holds a color or a dimension, except the values that a test compares
   with `tokens.json`.
2. This record adds no rule to a crate (musicindex ADR 0117 R-CORE-4).

### R-LOOK-8: The Buttons Of The Lists, The Pages And The Sheets

1. An icon button has its glyph in the accent color, as on the iPhone. This includes ⋯ of a page,
   **Information** of a page, the sort buttons, **Share** of the playback log and the selection bar. These buttons are
   exceptions:
   - A removal from the Library or from a playlist in the selection bar has the danger color.
   - **Back** and the clear button of **Search** have the text color.
   - ⋯ of a track row has the text color. On a page, it has the color of the title of its row.
   - ⋯ of a station is gray.
   - A button that is not active is gray.
2. The information sheet and the description sheet have a centered title (17 sp, semibold). A text button in the
   accent color closes them: **Done** for the information and **Close** for the description. It is the close control
   of musicindex ADR 0167 item 3. The sheets **Queue** and **Songs** have the same title. At a large text size, the
   title of **Queue** is below the buttons, at the start.

### Durable And Situational Rules

Each rule of this record is situational. Each rule copies one look of the iPhone app.

## Where Android Still Differs From The iPhone

ADR 0013 §Where Android Differs From The iPhone restates these rows.

| Item | iPhone | Android (this record) | Cause |
| --- | --- | --- | --- |
| Player screen | A sheet with a close button and a swipe down | A full-screen layer with the look of a sheet. It closes with the close button, back and a drag down | Compose has no sheet that covers the full screen with a stack |
| Segmented control | The tray of Rainbrook ADR 0041 | The same tray | None |
| Close and **Queue** buttons of the player | On a round plate | No plate | Operator choice, 2026-12-27 (R-LOOK-5 item 12) |

## Alternatives Considered

### Keep Material 3 and change only the colors

The colors alone do not remove the segmented button row, the underlined tabs and the player layout. The operator
asked for the same look.

### Copy the iPhone navigation too

The operator did not select the navigation bar and its icons. ADR 0006 and ADR 0013 R-NAV-2 stay.

### Use the token colors for the page and the card

The token colors are the colors of musicindex.org. The iPhone does not use them for the base surfaces (Rainbrook ADR
0041 item 6). The token colors give the gray look that the operator found.

## Consequences

1. The new look comes in a version after 0.1.0. The F-Droid merge request for 0.1.0 does not change.
2. The light theme also changes, because the grouped colors have light values.
3. Each screen that has a segmented control or a list of settings changes. The task packets name the files.

## Open Points

1. The large text scale. R-SEG-1 item 5 does not tell what the tray does when its labels do not fit at the minimum
   space. The recommended option: the tray scrolls to the side, and each segment keeps the same width. The
   implementer uses this option until the operator decides.

## Acceptance Criteria

### Mechanical

Each criterion is a JVM unit test of the class that it names, unless it names a different check.

1. A test compares each value of `shape.segmented`, `radius.field` and `radius.chip` in the shape object
   with the copy of `tokens.json` (R-LOOK-3 item 3).
2. The grouped color values give the table of R-LOOK-1 item 1, in dark and in light.
3. The color scheme of the theme gives the page color for `background` and `surface`, and the card color for
   `surfaceContainer`.
4. The tray model gives the segments of each control in the sequence of its screen model, with one selected segment.
5. The title style of each destination root is large for **Live** and **Search**, and small for **Library** and
   **Settings** (R-LOOK-2 item 4). An opened page has the small title in the center (item 5). `BarTitleTest` reads the
   size, the weight and the position. `PodcastsFirstViewUiTest` scrolls **Live** and reads the title size (item 8).
6. The last review of the diff finds no `SegmentedButton`, `TabRow` or `ScrollableTabRow` in `app/src/main`
   (R-LOOK-3 item 2).
7. `scripts/check.sh` passes.
8. `PlayerButtonColorTest` reads the pixels of each button of the player in dark and in light. The small buttons have
   the accent color, and no small button has the default content color (R-LOOK-5 item 9). It also reads the color of
   the layer, its corners, the artist, the times and the status (R-LOOK-5 items 2, 5, 7 and 13). `EpisodeSongUiTest` finds each song
   mark below the knob, at the center of the knob position (R-LOOK-5 item 10).
9. `ListButtonColorTest` reads the pixels of ⋯ of a track row and of a page, **Information**, **Sort**, the
   selection bar and the plus of **Stations**, in dark and in light (R-LOOK-8 item 1, R-LOOK-2 item 3). `InformationSheetTest` closes the sheet with **Done**.
   The last review of the diff examines ⋯ of a station and of a Library item, **Sort** of the Library and **Share**,
   because their screens need a store.
10. `PlayerScreenTitleTest` finds the station name in the top bar and below the cover (R-LOOK-5 item 5).
    `PlaybackStateTest` examines the error text (item 14) and the states that give the station group (item 15).
11. `PodcastsFirstViewUiTest` examines the cards, the station rows and the texts of **Live** (R-LOOK-2 item 9).
    `ArtShapeTest` compares the art radius with the rule of 6 %. `PlayerPositionsTest` finds the status directly below
    the last text line (R-LOOK-5 item 5).

### Visual

A person must examine these items on a device or on an emulator, with the iPhone app at its side, in dark and in light. Report
each item as open until a person does that check.

1. **Settings**: a black page and the five groups of R-LOOK-2 item 7. A page below **Settings** has its rows in a
   rounded card and a small centered title.
2. **Live**, **Library** and **Search**: the tray with the lit selected segment, and no underline. The cards of **Live**
   look like the cards of the iPhone.
3. **Live** and **Search** show a large title. **Search** shows the rounded search field.
4. The player screen: rounded top corners, a centered title, the artwork with rounded corners at the full content
   width and the bold centered track title. Behind a video, the blurred cover fills the square.
5. The mini player shows the boost heart and no word **Boost**.
6. The close button, back, predictive back and a drag down still close the player screen.
7. The small buttons of the player have the same colors as on the iPhone. The seek bar and the **Queue** glyph have the
   same shape.
8. The lists, the pages and the two sheets have the same button colors as on the iPhone (R-LOOK-8).
9. TalkBack reads each segment with its position and its selected state, and **Boost** on the heart.
