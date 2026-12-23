# Task search-002: The Search Destination, Packet B

Date: 2026-12-08. Source: the brief `research_notes/client-apps/android-search-screen-brief.md` of
musicindex-research `e13517c`, packet b. These records own the rules:

- musicindex ADR 0125: the view model form of each list (R-VIEW-1, R-VIEW-2, R-VIEW-4) and the lifecycle events of
  R-VIEW-3.
- musicindex ADR 0117 (shared logic in Rust) and musicindex ADR 0121 (no network call in a crate).
- musicindex ADR 0049 and ADR 0118 R-QUERY-7: the rows of the field list.
- ADR 0003 of this app: the navigation.

musicindex ADR 0087 R-WORD-13 owns the words. Example app: Rainbrook `702bec4`,
`~/build/xcode/rainbrook/Rainbrook/SearchView.swift`, `Rainbrook/SearchFieldPanel.swift` and
`Rainbrook/Core/SearchFields.swift`.

## Goal

Packet a (task search-001) gave the search list. Packet b adds three parts from musicindex-lib `854a365`:

1. The search options come from the node options of the crate.
2. The empty search screen shows the section **Releases** from the recent feeds list of the crate.
3. The field panel shows the rows of `fieldListRows` and the names of the artist names list. A tap on a row applies
   it to the search text with `applyFieldRow` of the binding.

## Rules For The Delegate

- Read `~/.agents/skills/asd-ste100/SKILL.md` before you write a comment. Write each comment in STE.
- Read `~/.agents/skills/drunk-user-design/SKILL.md` before you change the screen.
- Do not commit. Leave the change in the working tree. The main session reads the diff and commits.
- Do not change musicindex-lib. If the binding does not have a function that this task needs, stop and report.
- No Kotlin code sorts, pages, filters or pauses rows. No Kotlin code builds a request URL. The crate gives each URL
  in a `Send` effect, and `nodeOptionsUrl` gives the node options URL.
- No Kotlin code changes the search text for a panel row. `applyFieldRow` gives the new text and the cursor. No
  Kotlin code quotes or escapes a name.
- Run `scripts/check.sh` at the end. It must pass.

## Sources On Disk

- The binding after the build: `vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt`.
- The crate: `~/build/musicindex-lib/api/src/node_options.rs`, `recent_feeds.rs`, `artist_names.rs`, `request.rs`
  and `~/build/musicindex-lib/ffi/src/api.rs`, `ffi/src/search.rs` (`applyFieldRow`, `SearchFieldChoice`,
  `SearchTextEdit`).
- The case files: `~/build/musicindex-lib/api/cases/recent-feeds-cases.json`, `artist-names-cases.json` and
  `node-options-cases.json`.
- The app: `app/src/main/java/org/rainbrook/rainbrook/search/`, `ui/SearchRoot.kt`, `ui/SearchRow.kt` and the tests
  in `app/src/test/java/org/rainbrook/rainbrook/search/`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| List runner | extend | `app/src/main/java/org/rainbrook/rainbrook/search/SearchListRunner.kt` | One runner for the three lists of the crate. Rename it to `ListRunner`. |
| HTTP transport | reuse | `app/src/main/java/org/rainbrook/rainbrook/relay/HttpUrlConnectionTransport.kt` | It gives the status, the `Retry-After` text and the body. |
| Search model | extend | `app/src/main/java/org/rainbrook/rainbrook/search/SearchModel.kt` | It owns the runners and the lifecycle. |
| Entity row | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt` | The release row of the recent list uses the same row. |
| Node options | reuse | `~/build/musicindex-lib/api/src/node_options.rs` | `nodeOptionsUrl` and `nodeOptions` of the binding. |
| Recent feeds list | reuse | `~/build/musicindex-lib/api/src/recent_feeds.rs` | `RecentFeedsList` of the binding. |
| Artist names list | reuse | `~/build/musicindex-lib/api/src/artist_names.rs` | `ArtistNamesList` of the binding. |
| Field list rows | reuse | `~/build/musicindex-lib/search/src` | `fieldListRows` of the binding (musicindex ADR 0049). |
| Field row apply | reuse | `~/build/musicindex-lib/search/src/field_list.rs` | `applyFieldRow` of the binding. |
| Page routes | reuse | `app/src/main/java/org/rainbrook/rainbrook/navigation/NavState.kt` | `Page.Release` for a recent release row. |

## Design

### The pin

`scripts/build-musicindex-ffi.sh`: `lib_revision=854a365`. Add `api/cases/recent-feeds-cases.json`,
`api/cases/artist-names-cases.json` and `api/cases/node-options-cases.json` to `case_files`. Give each case file to
the tests through a system property in `app/build.gradle.kts`, as `musicindex.searchCases` does.

The binding renames `SearchListEffect` to `ListEffect` and `SearchListScopeState` to `ListState`. Change each use.

### The runner: `search/ListRunner.kt`

Rename `SearchListRunner` to `ListRunner` with `git mv`, and rename its test. Keep its event order, its cancel and
its close rules. Make it generic over one binding interface in the same file:

```kotlin
interface ListBinding<E, V> {
    fun update(event: E): List<ListEffect>
    fun view(): V
    fun close()
    fun response(request: ULong, status: UShort, retryAfter: String?, body: ByteArray, nowMs: ULong): E
    fun networkFailed(request: ULong): E
    fun clock(nowMs: ULong): E
    fun paused(): E
    fun resumed(nowMs: ULong): E
    fun isClosed(event: E): Boolean
}
```

Add three small classes that implement it: `SearchListBinding(SearchList)`, `RecentFeedsBinding(RecentFeedsList)`
and `ArtistNamesBinding(ArtistNamesList)`. Each class only maps to the events of its list. Add `pause()` and
`resume()` to the runner. They send `paused()` and `resumed(clock())`.

### The model: `search/SearchModel.kt`

- The base URL stays `https://api.musicindex.org`.
- At start, the model sends one GET to `nodeOptionsUrl(base)` on `io`, and reads the result with
  `nodeOptions(status, body)`. An `IOException` gives `nodeOptions(0u, ByteArray(0))`, which is the default.
  `options: StateFlow<NodeOptions?>` is `null` until then.
- The search runner starts after the options, with `SearchList(base, options.list)`. The model keeps each search
  event that comes before the runner in one queue, and sends the queue in its order when the runner starts.
  `views` starts with the view of an unopened `SearchList` with the default options. That list sends no request.
- The recent runner starts at once with `RecentFeedsList(base)`. The model sends
  `Open(RecentFeedsQuery(null, null, null))` one time. The iPhone loads one page and has no load-more there, so the
  model sends no `LoadMore` to this list. `recent: StateFlow<RecentFeedsView>`.
- The names runner starts at once with `ArtistNamesList(base)`. `names: StateFlow<ArtistNamesView>`.
- The process lifecycle goes to the three runners: `ON_STOP` gives `pause()` and `ON_START` gives `resume()`. A
  runner that starts when the lifecycle is below `STARTED` gets `pause()` first.
- The cursor: `onText(value: String, cursor: Int = value.length)`. The cursor is in UTF-16 units, as the
  `selection.end` of a Compose `TextFieldValue`. The model keeps the last cursor. `submit` sets the cursor to the end
  of the text.
- `fields: StateFlow<SearchFieldList>`. Each `onText` and `submit` sets it to
  `fieldListRows(text, cursor.toUInt(), SearchLibrary.ABSENT, plan)`. `plan` is the plan of the options, or the
  default plan while the options are `null`.
- `applyRow(choice: SearchFieldChoice): SearchTextEdit?` calls `applyFieldRow(text, cursor.toUInt(), choice)`. When
  the result is not `null`, the model calls `onText(edit.text, edit.cursor.toInt())` and gives back the edit. When it
  is `null`, the model changes nothing.
- The names: when `fields.names?.token == "artist:"`, the model waits 500 ms after the last text change, then sends
  `ArtistNamesEvent.Open(prefix)`. `namesPrefix: StateFlow<String?>` is that prefix. When the token is not
  `artist:` and a names list is open, the model sends `ArtistNamesEvent.Closed` and sets `namesPrefix` to `null`. The
  other tokens (`release:`, `playlist:`, `host:`) have no name source, as on the iPhone.
- `onCleared` removes the observer and closes the three runners.

### The screen: `ui/SearchRoot.kt`

- The tab row keeps `edgePadding = 0.dp` and `minTabWidth = 0.dp`, so the text of the first tab starts at the content
  margin of 16 dp (orchestrator answer of 2026-12-08).
- **The empty field.** When `query` is empty, the list shows:
  - The progress line in the fixed slot of 4 dp while `recent.state` is `Loading`.
  - The `Failed` text of `recent.state`, in `onSurfaceVariant`.
  - The heading **Releases**, then one row for each row of `recent.rows`. A row opens
    `Page.Release(feedGuid, title)` in the Search stack.
- **The release row.** Extend `SearchRow`: move its layout into one `EntityRow` with the parameters `title`,
  `subtitle`, `subtitleIsFallback`, `imageUrl`, `dot: Pair<RowDotColor, Boolean>?` (the color and the hollow mark),
  `typeWord`, `durationSecs` and `onClick`. `SearchRow` calls `EntityRow`. The recent row calls `EntityRow` with no
  dot and no type word, as on the iPhone (`ReleaseRowLabel` with `showsTypeDotInRows = false`).
- **The field.** The screen keeps a `TextFieldValue` in `rememberSaveable(stateSaver = TextFieldValue.Saver)`. Each
  change sets it and calls `model.onText(value.text, value.selection.end)`. When `model.text` is not the text of the
  field (Clear, an example), the screen sets the field to that text with the cursor at the end.
- **The field panel.** It shows while the field has the focus. It is below the field and above the tabs, with a
  maximum height of 220 dp, its own scroll and the color `surfaceContainerHigh`. Android shows the suggestions of a
  search field below the field, so the panel is not at the bottom as on the iPhone.
  - With an empty field or only spaces: no panel (musicindex ADR 0118 R-QUERY-7 item 4). A term with no letters gives
    no field rows. `docs/tasks/field-panel-task-001.md` has the design of the rows.
  - With text: one row for each row of `fields.rows`, then one row for each name of `names.rows` when
    `namesPrefix == fields.names?.prefix`, then the `fields.error` text.
  - Each row is one line with an ellipsis (R-QUERY-7 item 7). A field row shows `token`, then the values and the
    example. A value row shows `word`, then `description`. A name row shows the name and its source.
  - A tap on a field row, a value row or a name row calls `model.applyRow(row.choice)`. When the result is not
    `null`, the screen sets the field to `TextFieldValue(edit.text, TextRange(edit.cursor.toInt()))`. The field keeps
    the focus, so the panel shows the next rows.
    TalkBack reads each row as one text: the title, the values, the example and the description, with ", " between them. The row
    has the button role.
- Put the row text of the panel in `search/FieldPanelRows.kt` as a function with no Compose type:
  `fieldPanelRows(fields: SearchFieldList, names: ArtistNamesView, namesPrefix: String?): List<FieldPanelRow>`.
  `FieldPanelRow` has `id`, `title`, `detail`, `spoken` and `choice: SearchFieldChoice`. A field row and a
  value row give `SearchFieldChoice.Row(row)`. A name row gives `SearchFieldChoice.Name(name)`. The ids are `field:TOKEN`,
  `value:TOKEN:WORD` and `name:ID`.

## Strings

| Name | Text | Glossary |
| --- | --- | --- |
| `section_releases` | Releases | Shown on the iPhone. Reuse `scope_releases` if the text is the same. |
| `examples` | Examples | Shown on the iPhone. |

The crate gives the failure text and the field descriptions. No new word.

## Acceptance Criteria

Mechanical, each proved by a unit test:

1. `ListRunnerTest`: the tests of `SearchListRunnerTest` pass after the rename. A new case runs each step of
   `recent-feeds-cases.json` and of `artist-names-cases.json` through the runner. A fake `get` answers with the body
   of the case. The test compares the URLs and the rows of the view.
2. `SearchModelTest`:
   - The first call of `get` is the node options URL. A body with `search_medium` in `capabilities` gives
     `options.value.list.plan.searchMedium == true`.
   - An `IOException` of the node options request gives the default options, and the search still opens.
   - An `onText` and a `submit` before the node options response give their `Open` events after the response, in
     their order.
   - The model sends one recent feeds request at start, and no second one after `ON_STOP` and `ON_START`.
   - `onText("rain ar kind:album", 7)` and `applyRow` with the field row of `artist:` give the text
     `rain artist: kind:album`, the cursor 12, and `fields` for that cursor. A choice with no edit range gives `null`
     and no change.
   - `onText("artist:ab")` gives one artist names request after 500 ms. A second change in the wait gives one
     request only. A change to a text with no `artist:` token sends `Closed` and sets `namesPrefix` to `null`.
3. `FieldPanelRowsTest`: a field row, a value row and a name row give the expected title, values, detail and spoken
   text and choice. A name row shows only when `namesPrefix` agrees with `fields.names.prefix`.
4. A review of the diff by the main session: no Kotlin code sorts, pages, filters or pauses rows, builds a request
   URL, or changes the search text for a panel row.
5. `scripts/check.sh` passes.

Visual, for a person on the emulator or a phone. The main session walks the emulator first. These stay open until a
person does them:

1. The empty Search screen shows **Releases** with rows, and a row opens its release page.
2. With the focus in an empty field, no panel shows. The examples show below the heading **Examples** in the
   results with no rows.
3. The text `artist:` shows the field rows. The text `artist:ab` shows names after a short wait.
4. A tap on the field row `artist:` writes `artist:` in the field, and the cursor stays after it. A tap on a name
   writes the name in quotes when it has a space.
5. The first tab starts at the left edge of the content.

## Operator Choices

- Main session choice: the crate cursor is the cursor of the field, not the end of the text as on the iPhone. The
  orchestrator gave `applyFieldRow` with the cursor in the unit of the Compose selection.
- Main session choice: the panel is below the field, as Android shows search suggestions. The iPhone shows it at the
  bottom.
- Main session choice: the recent list loads one page, as on the iPhone.
- Main session choice: the recent list opens at start, while the node options request runs. The recent list does
  not use the options. The Astra review asked for a fixed request order on the device. That order has no effect on
  behavior, and a wait for the options delays **Releases** by one round trip. `SearchModelTest` proves the order on
  one scheduler.

## Delegate Report

ChatGPT `gpt-6.1-sol -e medium` wrote the change (run `20261209T004443Z-7`). It reported the gate as passed with 92
tests and 0 failures. It did not commit.

## Main Session Checks

- The main session read the whole diff. No Kotlin code sorts, pages, filters or pauses rows, builds a request URL,
  or changes the search text for a panel row. `applyFieldRow` gives each panel edit.
- ChatGPT `gpt-6-astra -e high` reviewed the diff (run `20261209T005628Z-7`). The main session corrected three
  findings:
  1. `SearchRoot` replaces the field with the model text only when the collected text is the current model text.
     An older collected text no longer removes a newer IME edit.
  2. The search key puts the cursor of the field at the end, as the model does.
  3. `SearchModel` returns at once when the text and the cursor do not change, and it keeps the names list open
     while the names request does not change. `SearchModelTest` has a new step for this.
  The fourth finding, the request order on the device, is an operator choice above.
- `scripts/check.sh` passed: 92 unit tests, 0 failures. The Gradle property
  `kotlin.compiler.execution.strategy=in-process` was given through the environment, because a Kotlin daemon of a
  stopped run held its lock.
- Emulator walk on fresh boots, with the debug APK of this change:
  - The empty Search screen shows **Releases** with rows. A row opens its release page, and Back shows the same rows
    at the same scroll position.
  - With the focus in the empty field, the panel shows **Examples**.
  - The text `art` shows the row `artist:`. A tap on it gives the text `artist:`.
  - The text `artist:ra` shows names. A tap on `Radio Bitcoin` gives the text `artist:"Radio Bitcoin" `.
  - The search key gives results for that name. The text of the first tab starts at x = 45 px, and the field starts
    at x = 44 px.
  - The crash buffer was empty.
- Close hunt for the app close after the search key: two cold boots, one with a different IME, and five repeats on
  one boot. The app stayed open each time. The logs show no crash, no ANR, no process kill and no tombstone. The
  cause of the first close is not found.
- The visual criteria stay open until a person does them.
