# Task browse-tabs-001: The Browse Tabs Releases And Artists

Date: 2026-12-10. Owner: Rainbrook ADR 0050 (`~/build/xcode/rainbrook/docs/adr/0050-the-browse-tabs-of-search.md`,
commit `38d0f6d`). musicindex ADR 0138 R-ARTIST-3 gives the list of the artists. The operator approved the mockup
`research_notes/client-apps/screenshots/browse-tabs/1-android.png` in musicindex-research.

## Goal

1. While the search text is empty, Search shows the browse tabs **Releases** and **Artists**. The **Tracks** tab is not
   in this task, because the node does not state its capability (item 17).
2. **Releases** shows the recent releases of today with no heading. It loads more rows until the node has no more rows.
3. **Artists** shows `ArtistBrowseList` with letter headings, the letter rail and a sort menu.

## Rules For The Delegate

- Read Rainbrook ADR 0050 fully before you start. Look at the mockup.
- Write prose and comments in Simplified Technical English: `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- Do not commit. Leave the change in the working tree. The main session reads the diff and commits.
- Do not make an architecture decision. If this design does not work, stop and report.
- Do not add a dependency. Do not change `docs/`, `AGENTS.md`, `vendor/` or a different repository.
- The crate owns the rows, the second line, the heading letter, the result of a jump and the pages (item 20). Do not
  calculate one of them in Kotlin.
- Run the gate at the end. Give its last lines in the report:
  `env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 900 scripts/check.sh`.

## Files To Read

- `search/SearchModel.kt`, `search/ListRunner.kt`, `search/RowRoute.kt`, `page/ArtistNamePageModel.kt`.
- `ui/SearchRoot.kt`, `ui/ArtistNameScreen.kt`, `ui/SearchRow.kt`, `ui/AppFrame.kt`, `ui/EntityColors.kt`.
- `search/SearchModelTest.kt` and `search/ListRunnerTest.kt`.
- `~/build/musicindex-lib/api/src/artist_browse.rs` and `api/cases/artist-browse-cases.json` at `6f415fa`.

The app paths start at `app/src/main/java/org/rainbrook/rainbrook/`. The tests are in `app/src/test/`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Request runner | extend | app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt | It gets `ArtistBrowseBinding`. `RowNeed` loads the rows of the two ends. |
| Recent releases list | extend | app/src/main/java/org/rainbrook/rainbrook/search/SearchModel.kt | It has the list of the start page. It gets the load of more rows and the retry. |
| Release list screen part | extend | app/src/main/java/org/rainbrook/rainbrook/ui/ArtistNameScreen.kt | The note, the rows and the list end are the same on the two screens. Move them to one function. |
| Row target | reuse | app/src/main/java/org/rainbrook/rainbrook/search/RowRoute.kt | `page()` gives the page of each target. |
| Row | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt | `EntityRow` shows the dot, the second line and the art. |
| Sort menu | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRoot.kt | The same button and menu show the two sorts of **Artists** (item 10). |
| Artist browse model | new | app/src/main/java/org/rainbrook/rainbrook/search/ArtistBrowseModel.kt | Searched `search/` and `page/` of the app. No model reads two directions or has a jump. |
| Letter rail | new | app/src/main/java/org/rainbrook/rainbrook/ui/LetterRail.kt | Searched `ui/` of the app and `~/build/musicindex-lib`. No rail and no section index exists. |

## Design

### The binding

`ListRunner.kt`: add `ArtistBrowseBinding(list: ArtistBrowseList)`, as the other bindings. Add
`api/cases/artist-browse-cases.json` to the list of case files in `scripts/build-musicindex-ffi.sh` and to the test
configuration in Gradle. Replay the case file in `ListRunnerTest.kt`, as the test does for the recent feeds.

### The selected tab

- New `search/BrowseTab.kt`: `enum class BrowseTab { Releases, Artists }` in that sequence.
- `SearchModel` has `browseTab: StateFlow<BrowseTab>` with the first value `Releases`, and `selectBrowse(tab)`. A search
  text does not change it. The app does not save it (ADR 0050 items 3 to 5).
- The artist list opens when the person selects **Artists** for the first time. It stays open while the app runs.

### The artist model

New `search/ArtistBrowseModel.kt`. `SearchModel` owns one. It is a plain class, as `ArtistNamePageModel`.

- The list needs `NodeOptions.artistNewest` in its constructor. Thus the runner starts after the node options arrive.
  `views: StateFlow<ArtistBrowseView?>` is null before that.
- `open()`, `retry()`, `sort(value)`, `jump(letter)`. Keep an `open()` that comes before the options.
- `SearchModel.sendFilter` gives the saved filter to this list too. An unchanged filter sends no event.
- The background pause applies to it, as to the other runners.
- `needRows(nearStart, nearEnd, shown)` gives one `RowNeed`. Its `next` is the internal function
  `nextBrowsePage(view, nearStart, nearEnd, shown)`:
  - It gives null when `rows.size > shown`.
  - With `nearEnd`, `canLoadMore` and `state` Idle, it gives `LoadMore`.
  - Else with `nearStart`, `canLoadEarlier` and `earlierState` Idle, it gives `LoadEarlier`.
  - Else it gives null. Thus a failure stops the requests.
- `takeJump(jump)` gives true only one time for each `jump.number`. The model keeps the number, not the composition.
  Thus a return from a page does not scroll the list again.

### The list items

New `search/BrowseItems.kt`, pure functions with tests:

- `browseItems(rows): List<BrowseItem>` with `Heading(letter, rowId)` before the first row of each heading letter, and
  `Row(row)`. With a null heading, it gives no `Heading`. The key of a heading is `heading:` and the ID of its first
  row. A repeated letter thus cannot give one key two times.
- `jumpIndex(items, rowId)`: the index of the heading when the row is the first row after it, else the index of the row.
  It gives null when the row is not in the items.

### The letter rail values

New `search/RailLetters.kt`, pure functions with tests:

- The letters are `#` and `A` to `Z`, 27 in all.
- `letterFor(progress)` gives the nearest letter for a value of the screen reader. It stops at the two ends (ADR 0050
  item 29).
- `letterAt(y, height)`: the letter for a position, from all 27 letters, also when the rail shows fewer letters. A
  position outside the rail gives the first or the last letter.
- `shownLetters(height, letterHeight)`: all 27 letters when they have space. Else an equally spaced part that keeps `#`
  and `Z` (item 27).
- `railLetter(selected, settledKey, firstKey, firstLetter)`: the current letter. After a jump, it is the selected
  letter while the first visible item is the item at which the jump stopped. After a scroll by the person, it is the
  letter of the first visible row (item 26). Without this rule, a decrease from a letter after an empty letter can never
  go past the empty letter.

### The screen

- `SearchRoot.kt`: with an empty text, show the new `BrowseTabs` from `ui/BrowseTabs.kt` below the search field. With a
  text, show the result tabs and the result list of today. The field panel does not change.
- The tab row is `PrimaryTabRow` with tabs of equal width and the strings `scope_releases` and `scope_artists`.
- Three `LazyListState` values exist: results, releases and artists. `AppFrame` keeps them, so that each tab keeps its
  position after a page opens and closes, and after a search. A second tap on the **Search** destination scrolls the
  visible list to the top. For **Artists** with `hasEarlier`, that tap sends `jump("#")`.
- Remove the workaround that composes the result list with an empty query, because each list has its own state.
- A new saved filter or a new sort puts the list of the tab at its top. Compare the value with the value of the last
  display, as `listedText` does in `SearchRoot`.
- The sort button shows for **Artists** only when `sorts` has more than one value, with the strings `sort_a_to_z` and
  `sort_newest`. **Releases** has no sort button.
- The **Releases** list uses the same function as the artist name page for the filter note, the rows, the load of more
  rows, the failure with **Try Again** and the loading circle. It has no heading.
- **Artists**: a `Row` with the `LazyColumn` (weight 1) and the rail beside it. The rail does not cover a row (item 25).
  Each heading has the semantics `heading()` and the primary color, as in the mockup. `EntityRow` gets the name, the
  complete `subtitle` of the crate, the dot and the image. Do not divide the subtitle.
- Do not put an item above the first row for the load of earlier rows. `LazyColumn` keeps the position by the key of the
  first visible item, and an item above it would hold that position. Show a failure of the earlier rows with
  **Try Again** in an item with the key `earlier-failure` at the top.
- "Near an end" is a maximum of 20 items from the end. Use `derivedStateOf` on the layout information, and give the
  result to `needRows` in a `DisposableEffect`.
- When `view.jump` has a new number, scroll one time to `jumpIndex` with `scrollToItem`. Then record the key of the first
  visible item for `railLetter`.

### The rail control

`ui/LetterRail.kt`:

- It shows only for **Artists** with `A_TO_Z` and at least one row, or while a jump loads. The rail stays in the
  composition while the rows of a jump load, so that a drag and the focus of the screen reader do not stop.
- Its width is a minimum of 28 dp. The current letter has the mark of the mockup: a filled shape in the primary color
  with the text in `onPrimary`.
- A tap and a drag select a letter from `letterAt`. The mark follows the finger at once. During a drag, the jump goes out
  after the finger stays 150 ms on one letter. The end of the drag sends the last letter at once. The same letter sends
  no second jump. Thus a drag does not send 27 requests.
- It is one node for the screen reader: `clearAndSetSemantics` with the content description "Letter", the state
  description (the letter, or "Number or symbol" for `#`), `progressBarRangeInfo` with the range 0 to 26 and 25 steps,
  and `setProgress`. `setProgress` goes to the nearest letter. It sends the jump at once and gives true when the letter
  changes.
- New strings: `letter_rail`, "Letter", and `letter_rail_symbol`, "Number or symbol". The glossary of musicindex has
  them.

## Operator choices

These choices of the main session are open for the operator:

- A jump during a drag waits 150 ms on one letter.
- A second tap on **Search** goes to the start of the full artist list, also after a jump to a later letter.
- The list loads the next page when a maximum of 20 items are left.
- A tab that is not selected has the color `onSurfaceVariant`, as in the mockup. The result tabs have the same color,
  because the two tab rows use the same position.
- The line below the selected tab has the width of the text. In the mockup, it has the width of the tab.
- Each row with no image shows the logo shape in the entity color (musicindex ADR 0021 R-ART-2). This also changes the
  result rows and the Library rows.

## Acceptance Criteria

Mechanical, with tests:

1. The browse tabs are **Releases** and **Artists**, in that sequence. The first is **Releases**. After **Artists**, a
   search text and an empty text, the model gives **Artists**.
2. The artist list sends no request before the person selects **Artists** for the first time, and opens after the node
   options arrive.
3. The sort entries are **A to Z** and **Newest**. Without `artistNewest`, there is one value.
4. `nextBrowsePage` gives `LoadMore`, `LoadEarlier` or null as the design says. A failed page gives null.
5. **Releases** loads a next page through `RowNeed` and stops after a failure. A retry sends only the failed request.
6. `takeJump` gives true one time for one number.
7. `browseItems`, `jumpIndex` and each function of `RailLetters` agree with the design. A value below 0 gives `#`,
   and a value above 26 gives `Z`.
8. The rail shows only for **Artists** with `A_TO_Z`.
9. The target `ArtistName` gives `Page.ArtistName`.
10. The case file `artist-browse-cases.json` passes through the binding and the runner.
11. A changed saved filter goes to the artist list. The same filter sends no event.
12. The gate passes.

Visual, by the main session on the emulator first, and then by the operator:

- Each tab agrees with the mockup in Light and Dark. For an artist with no image, ADR 0050 item 14 applies.
- **Releases** scrolls past 200 rows with no stop.
- A tap and a drag on the rail go to the correct letter. The person can then scroll up with no jump of the rows.
- With the mini player and the largest text size, the rail and the rows do not cover each other.
- With TalkBack, the rail is one control, and a swipe up or down changes the letter.
- After a page opens and closes, and after a search, each tab has its scroll position.

## Result Of The Agent Checks

The main session did these checks on the emulator on 2026-12-10, with the live node:

- The two tabs show in Light and Dark. An artist with no image shows the logo shape.
- A tap on the rail goes to `M`, `Z`, `Q` and `#`. A drag goes to `S`. A scroll up after a jump shows the earlier rows.
- The same rows show before and after a page, a tab change and a search.
- **Releases** scrolled to row 2,192 with no stop.
- With a font scale of 2.0 and the mini player, the rail and the rows do not cover each other. A long second line ends
  with an ellipsis.
- With TalkBack, the rail is one control. A swipe up goes to the next letter, and a swipe down goes to the previous
  letter. The list moves with the letter. The check used screenshots, so the spoken words are not checked.
- The crash logs are empty.

The check of the visual criteria by the operator is open.
