# Task browse-tabs-003: The Shared Browse List Logic

Date: 2026-12-11. Owner: musicindex ADR 0117 R-CORE-1 items 4 and 5, and Rainbrook ADR 0050 items 18 to 29
(`~/build/xcode/rainbrook/docs/adr/0050-the-browse-tabs-of-search.md`). The contract of the functions is
`docs/tasks/api-task-023.md` in `~/build/musicindex-lib` at commit `c1b23fd`.

## Goal

The app uses the page rules, the letter groups and the rail letters of musicindex-lib `c1b23fd`. The app deletes its
Kotlin copies of them.

## Rules For The Delegate

- Read the contract first. Then read the files below.
- Write prose and comments in Simplified Technical English: `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- Do not commit. Leave the change in the working tree. The main session reads the diff and commits.
- Do not make an architecture decision. If a crate function does not fit, stop and report. Do not keep a second copy.
- Do not add a dependency. Do not change `docs/`, `AGENTS.md` or a different repository. The gate writes `vendor/`.
- Run the gate at the end. Give its last lines in the report:
  `env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 900 scripts/check.sh`.

## Files To Read

- `search/RailLetters.kt`, `search/BrowseItems.kt`, `search/ListRunner.kt`, `search/SearchModel.kt`,
  `search/ArtistBrowseModel.kt`, `page/ArtistNamePageModel.kt`.
- `ui/BrowseTabs.kt`, `ui/LetterRail.kt`, `ui/RecentFeedItems.kt`, `ui/ArtistNameScreen.kt`, `ui/SearchRoot.kt`.
- The tests `RailLettersTest`, `BrowseItemsTest`, `ArtistBrowseModelTest`, `SearchModelTest`, `ListRunnerTest` and
  `ArtistNamePageModelTest`.
- `app/build.gradle.kts` and `scripts/build-musicindex-ffi.sh`.
- `ffi/src/api.rs` and `ffi/tests/kotlin/api/ApiCases.kt` of `~/build/musicindex-lib` at `c1b23fd`.

The app paths start at `app/src/main/java/org/rainbrook/rainbrook/`. The tests are in `app/src/test/`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Request runner | extend | app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt | Each binding asks its list if it needs a page. |
| Page rules | reuse | ../musicindex-lib/ffi/src/api.rs | `needsMore` and `needsEarlier` replace the four Kotlin functions. |
| Letter groups | reuse | ../musicindex-lib/ffi/src/api.rs | `ArtistBrowseView.groups` replaces the grouping in Kotlin. |
| Rail letters | reuse | ../musicindex-lib/ffi/src/api.rs | `railLetters`, `railLetterAt`, `railMarkedLetter` and `railLetterStep` replace `RailLetters`. |
| Browse items | extend | app/src/main/java/org/rainbrook/rainbrook/search/BrowseItems.kt | It changes the groups into the items of the `LazyColumn`. |
| Load near the end | extend | app/src/main/java/org/rainbrook/rainbrook/ui/RecentFeedItems.kt | `NeedAtEnd` gives the ID of the last row. |
| Letter rail | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LetterRail.kt | It keeps the touch, the timer and the drawing. |

## Design

### The binding

- `scripts/build-musicindex-ffi.sh`: set `lib_revision=c1b23fd`. Add `api/cases/letter-rail-cases.json` to the case
  files. In `app/build.gradle.kts`, add the property `musicindex.letterRailCases` and its input file.

### The page rules

- `ListRunner.kt`: `RowNeed` becomes a class without type parameters. It keeps what the screen saw at each visible edge:

  ```kotlin
  /** The row at a visible edge of a list, from the time when the screen saw the edge. `row` is null with no row. */
  class ListEdge(val row: String?)

  class RowNeed(val end: ListEdge?, val start: ListEdge? = null, val scope: SearchListScope? = null, val rows: Int = 0)
  ```

  `scope` and `rows` are only for the search list. `RowNeed` has no `equals`, because `release` compares the object.
- `ListBinding` gets `fun next(need: RowNeed): E? = null`. The four list bindings override it. Each one asks its list:
  - Search list: `needsMore(scope, end.row, rows)` gives `LoadMore(scope)`.
  - Recent feeds and recent tracks: `needsMore(end.row)` gives `LoadMore`.
  - Artist browse: `needsMore(end.row)` gives `LoadMore`. Else `needsEarlier(start.row)` gives `LoadEarlier`.
- `loadNeeded` asks `list.next(need)` after each event and sends the result to `list.update`.
- Delete `nextBrowsePage`, `nextSearchPage`, `nextTracksPage` and `nextRecentPage`.
- The models take the row ID and not the number of rows: `needTrackRows(lastRow: String?)`,
  `needRecentRows(lastRow: String?)` and `needRows(lastRow: String?)` of `ArtistNamePageModel`. `SearchModel.needRows` is
  `needRows(scope, lastRow, rows)`. `ArtistBrowseModel.needRows` is `needRows(start: ListEdge?, end: ListEdge?)`.
- `NeedAtEnd` takes `lastRow: String?` in place of `shown: Int`. Its effect starts again when the last row changes.
  `ArtistBrowseRows` starts its effect again when an edge becomes visible or when the first or last row changes.
  `NeedRows` in `SearchRoot.kt` gives the ID of the last row and the number of rows.

### The headings

- `browseItems(view.rows, view.groups)` puts a heading before the first row of each group (`firstRow`). It does not
  compare letters. `BrowseItem.Heading(letter, groupId)` has the key `heading:<group ID>`.
- `jumpIndex` stays. Delete `anchorIndex`.
- The position after earlier rows uses the first visible **row**, not the heading. A group keeps its ID when earlier
  rows extend it, so its heading moves away from the row that was below it. In the `SideEffect` of `ArtistBrowseRows`:
  - Find the first visible item that is a `BrowseItem.Row`, and find the new index of its key in `items`.
  - When the index changed, call `state.requestScrollToItem(newIndex + prefix, -item.offset)`. `item.offset` is the
    offset in the layout information. The row thus stays in its position, also below a heading.

### The rail

- `view.showsLetterRail` shows the rail. Delete `showLetterRail` and the object `RailLetters`.
- `LetterRail` calculates `positions` from its height and the letter height, and shows `railLetters(positions)`. It
  marks `railMarkedLetter(marked, positions)`. A touch uses `railLetterAt(y / height)`. The value of a screen
  reader uses the index in `railLetters(27u)`, and `railLetterStep("#", position.roundToInt())` gives the letter of a
  position. Keep the 27 letters in one value that is calculated one time.
- `LetterRail` gets two letters. `marked` is the letter that the rail marks, and `value` is the letter that the screen
  reader reads and from which it steps. During a touch, the touched letter replaces the two.
- The two letters are different after a jump to a letter with no artist. Example: no artist has "J", so the list goes
  to "K". The rail marks "K" (item 26). The value stays "J" until the person scrolls. With
  the value "K", a decrease would go to "J" and then return to "K". Then the person could not go to "I" (item 29).
- In `ArtistBrowseRows`:

  ```kotlin
  // With no visible row, the rail keeps the requested letter.
  val requested = selected.takeIf { jumping || firstLetter == null }
  val marked = requested ?: firstLetter ?: "#"
  val value = requested ?: railLetter(selected, settledKey, firstKey, firstLetter)
  ```

- `railLetter`, the touch position, the scroll position, the timers and the selected letter stay in the app.

### The tests

- Delete the tests that prove only a deleted copy: the tests of `RailLetters`, `showLetterRail`, `anchorIndex` and
  `nextBrowsePage`, and the assertion on `nextRecentPage`.
- `ListRunnerTest`: for each step with the key `needs`, make the `RowNeed` of each check and compare the result of
  `next` of the binding with `expected`. When `expected` is true, the event must be `LoadMore` or `LoadEarlier` of that
  edge and scope. Compare `groups` and `shows_letter_rail` in the artist browse views.
- New test `LetterRailCasesTest`: run the four lists of `letter-rail-cases.json` through the binding, as `runRailCases`
  in `ApiCases.kt` does.
- `BrowseItemsTest`: the headings come from the groups, and a letter that occurs again has a different key.
  `jumpIndex` gives the heading before the row. `Newest` has no heading.
- `RailLettersTest` keeps the test of `railLetter`.
- The tests of the models keep their page sequences and use the new parameters. Use the real ID of the last row.

## Differences That A Person Can See

1. When the rail does not show a letter, it marks the shown letter before it. Before, it marked no letter.
2. After a jump that failed with no row, the rail stays. Before, it went away.
3. A page that the node repeats stops the automatic load. Before, the app sent requests with no end.
4. After a jump to a letter with no artist, the rail marks the letter of the first visible row.

## Operator choices

The main session made this choice. It is open for the operator:

- The marked letter and the value of the screen reader can be different after a jump to a letter with no artist. The
  iPhone app does the same (`LetterRail.value` and `LetterRail.visible`).

## Acceptance Criteria

Mechanical, with tests:

1. Each binding gives the result of each `needs` check in the four case files.
2. The artist browse views agree with `groups` and `shows_letter_rail` of the case file.
3. The binding gives the results of `letter-rail-cases.json`.
4. The browse items have one heading for each group, with a key that is not the key of a different item.
5. The page sequences of the model tests do not change.
6. The code has no `nextBrowsePage`, `nextSearchPage`, `nextTracksPage`, `nextRecentPage`, `anchorIndex`,
   `showLetterRail` or `RailLetters`. The check is a search with `git grep`.
7. The gate passes.

Visual, by the main session on the emulator first, and then by the operator:

- **Artists** has a heading for each letter. A drag on the rail goes to the last letter of the drag.
- After a jump to a letter with no artist, the rail marks the letter of the first visible row.
- When earlier rows come after a jump, the same row stays in its position.
- Each of the three tabs loads its pages with no stop, and the list ends with no more requests.
- **Artists** with the sort **Newest** has no heading and no rail.

## Result Of The Agent Checks

Date: 2026-12-11. The gate `scripts/check.sh` passed with 191 tests and no failure. An independent source review
(`gpt-6-astra`, effort `high`) found no defect. The main session did these checks on the emulator:

- **Artists** has a heading for each letter. A drag from C to S goes to S, and the rail marks S.
- A jump to J, which has no artist, shows K, and the rail marks K. A scroll up shows the rows of I.
- After a jump that failed with no row, the rail stays. A subsequent jump works.
- Earlier rows: after the jumps to M, S and D, a second earlier page came and extended the letter group at the top of
  the screen. In each case, 9 common rows did not move. A scroll up showed the rows in sequence.
- In these cases, the first visible item was a row. No screen check shows a heading as the first visible item. By a
  reading of the code, the position uses the first visible row and not the heading.
- The sort **Newest** has no heading and no rail, and it loads more pages.
- Each tab loads its pages during a scroll. At the end of each list, the app sent no more requests in 8 seconds.
  For **Releases** and **Tracks**, the test proxy ended the list after the third page. The end of **Artists** is the
  end of the node data.
- At the font scale 2.0, the rail shows fewer letters. After a jump to M, which the rail does not show, it marks L.
- The crash logs are empty.

"Rainbrook isn't responding" occurred one time, during quick flings of **Tracks** with this change. No trace was saved.
Then three fling tests of this change and three of commit `a5b3a34` had no dialog. Each test had 14 rounds of 8 flings.
The late frames were 14.7 to 16.6 % with this change, and 12.8 to 29.5 % before it. These tests do not show that this
change makes the fault worse. The cause is not known. `browse-tabs-task-002.md` has the earlier results.

## Open checks

- The visual checks by the operator.
- The spoken words of TalkBack.
- The cause of the "isn't responding" dialog. `not-responding-task-001.md` has the result.
