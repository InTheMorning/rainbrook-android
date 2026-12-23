# Task search-001: The Search Destination, Packet A

Date: 2026-12-08. Source: the brief `research_notes/client-apps/android-search-screen-brief.md` of
musicindex-research `e13517c`, packet a. These records own the rules:

- musicindex ADR 0125: the view model form and the lifecycle events of R-VIEW-3.
- musicindex ADR 0117 (shared logic in Rust) and musicindex ADR 0121 (no network call in a crate).
- musicindex ADR 0032 R-DOT-1 and R-DOT-2: the type dot.
- ADR 0003 of this app: the navigation.

musicindex ADR 0087 R-WORD-13 owns the words. Example app: Rainbrook `a20ed59`,
`~/build/xcode/rainbrook/Rainbrook/SearchView.swift` and `Rainbrook/Core/SearchListRunner.swift`.

## Goal

The **Search** destination shows the search of the iPhone app. The search list comes from `SearchList` of the
binding (musicindex-lib `c2da563`). Kotlin keeps only the HTTP request, the timers, the screen and the platform
behavior. No Kotlin code sorts, pages, filters or pauses the rows, and no Kotlin code builds a `/v1/search` URL.

Packet b adds the node options, the **Releases** section of the empty screen and the field panel. This task does not
add them, and it adds no Kotlin copy of those requests.

## Rules For The Delegate

- Write prose and comments in Simplified Technical English: `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- Read `/home/citizen/.agents/skills/drunk-user-design/SKILL.md` before you write the screen.
- Do not commit. Leave the change in the working tree. The main session reads the diff and commits.
- Do not make an architecture decision. If the design of this file does not work, stop and report.
- Do not change `~/build/musicindex-lib`. If the crate needs a change, stop and report.
- Do not add a dependency. The main session added `lifecycle-process` 2.10.0, `lifecycle-viewmodel-compose` 2.10.0
  and, for the tests, `kotlinx-coroutines-test` 1.9.0. The main session also changed the pin to `c2da563`.
- Do not override `onBackPressed` and do not read `KEYCODE_BACK` (ADR 0003 R-NAV-8).
- Each shown word comes from `strings.xml`. Do not add a shown word that §Strings does not name.
- Each new Kotlin file and each new drawable follows the form of the files of `d16310f`. A Material Symbols drawable
  has the Apache-2.0 notice in an XML comment. Do not put that notice in another file.
- Run `scripts/check.sh` at the end. It must pass. Give its last lines in the report.

## Sources On Disk

- The generated binding: `vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt`. `SearchList` is at
  line 3713. It is `AutoCloseable`, and its constructor is `SearchList(baseUrl, options)`. `update(event)` gives a
  `List<SearchListEffect>`, and `view()` gives a `SearchListView`.
- The crate source of the events, the effects and their caller duties: `~/build/musicindex-lib/api/src/search_list.rs`
  at `c2da563` (read it with `git -C ~/build/musicindex-lib show c2da563:api/src/search_list.rs`). Each time value
  uses one monotonic clock in milliseconds.
- The case file: `~/build/musicindex-lib/api/cases/search-list-cases.json` at `c2da563`. It has real response bodies
  for the runner test.
- The iPhone runner, view and row label: `Rainbrook/Core/SearchListRunner.swift`, `Rainbrook/SearchView.swift`,
  `Rainbrook/ListControls.swift` (`ItemRowLabel`, lines 100 to 200) and `Rainbrook/Core/PlayTimeText.swift` in
  `~/build/xcode/rainbrook`.
- The iPhone token values and their test: `Rainbrook/Core/ColorTokens.swift` and
  `Tests/RainbrookCoreTests/ColorTokensTests.swift`. The source file: `~/build/musicindex-assets/tokens/tokens.json`.
- The Material Symbols icons (Apache-2.0): `/tmp/claude-1000/s/495834220663/scratchpad/icons/`. If an icon of
  §Icons is not there, download the SVG of Material Symbols Outlined, weight 400, grade 0, size 24, from
  `https://fonts.gstatic.com/s/i/short-term/release/materialsymbolsoutlined/NAME/default/24px.svg`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Search list core | reuse | /home/citizen/build/musicindex-lib/api/src/search_list.rs | musicindex ADR 0125 R-API-1. The crate sorts, pages, filters and pauses. |
| Example queries | reuse | /home/citizen/build/musicindex-lib/ffi/src/search.rs | `exampleQueries(options)` gives the examples of an empty result. |
| HTTP code of the app | extend | app/src/main/java/org/rainbrook/rainbrook/relay/HttpUrlConnectionTransport.kt | `HttpResult` gets the `Retry-After` text. The search runner calls `get` of this transport. |
| Search list case file | extend | scripts/build-musicindex-ffi.sh | The script copies `api/cases/search-list-cases.json` with the other case files. |
| Navigation state | extend | app/src/main/java/org/rainbrook/rainbrook/navigation/NavState.kt | `Page` gets the four page routes. |
| Navigation frame | extend | app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt | The Search root and the page screens. One list state for each destination. |
| Root top app bar | extend | app/src/main/java/org/rainbrook/rainbrook/ui/EmptyRoot.kt | `RootBar` gets an `actions` slot for the sort control. |
| Artwork view | extend | app/src/main/java/org/rainbrook/rainbrook/ui/TrackArtwork.kt | A parameter for the placeholder and the shape of a row image. |
| Gate script | extend | scripts/check.sh | It compares the token copy with musicindex-assets (musicindex ADR 0032 R-DOT-2). |
| Search runner | new | app/src/main/java/org/rainbrook/rainbrook/search/SearchListRunner.kt | Searched this repository and `~/build/musicindex-lib`: Android has no runner of a crate list. The iPhone runner is Swift (the example, not a source). |
| Search model | new | app/src/main/java/org/rainbrook/rainbrook/search/SearchModel.kt | Searched this repository: the app has no view model. The iPhone keeps this state in `SearchView`. |
| Entity colors | new | app/src/main/java/org/rainbrook/rainbrook/ui/EntityColors.kt | Searched this repository and `~/build/musicindex-lib`: Android has no token values. The crate gives the dot kind, not its color. |
| Play time text | new | app/src/main/java/org/rainbrook/rainbrook/ui/PlayTimeText.kt | Searched this repository and `~/build/musicindex-lib/ffi/src`: the binding has no duration text. The iPhone keeps `PlayTimeText` in the app. |

## Design

### The transport

1. `HttpResult` in `relay/RelayTransport.kt` gets a third field `val retryAfter: String? = null`. The default keeps
   each relay call the same.
2. `HttpUrlConnectionTransport.request` sets `retryAfter` from `connection.getHeaderField("Retry-After")`.
3. The search uses `get(url, accept = "application/json", timeoutSeconds = 15.0, abort)` of one
   `HttpUrlConnectionTransport`. An `IOException` means "no response". The transport has no route, no page rule and
   no 429 rule.

### The runner: `search/SearchListRunner.kt`

```kotlin
class SearchListRunner(
    private val list: SearchList,
    private val get: (url: String, abort: Abort) -> HttpResult,
    private val clock: () -> Long,              // monotonic milliseconds: SystemClock.elapsedRealtime in the app
    private val scope: CoroutineScope,          // the owner scope: viewModelScope in the app
    private val events: CoroutineDispatcher,    // one thread: Dispatchers.Default.limitedParallelism(1) in the app
    private val io: CoroutineDispatcher,        // Dispatchers.IO in the app
) {
    val views: StateFlow<SearchListView>
    fun send(event: SearchListEvent)            // any thread
    fun close()                                 // cancels each job, then closes the list
}
```

1. `send` launches on `events`. It calls `list.update(event)`, runs each effect, and sets `views` to `list.view()`.
   Each call of `update` runs on `events`, so the events keep their order.
2. `Send(request, url)`:
   - Launch a job on `io` and make an `Abort`. On the cancel of the job, call `abort.abort()`.
   - Call `get(url, abort)` in `runInterruptible`. Then send `Response(request, status, retryAfter, body, clock())`.
   - On an `IOException`, send `NetworkFailed(request)`. A canceled job sends nothing.
3. `WakeAt(atMs)`: launch a job that waits `atMs - clock()` milliseconds (at least 0), then sends `Clock(clock())`.
4. After the `update` of `Closed`, cancel each open job. The crate also ignores a late response after `Closed`.
5. The runner keeps its jobs in a map and removes a job when it ends.
6. Convert the types at the binding edge only: `ULong`, `UShort` and `ByteArray` as the binding gives them.

### The model: `search/SearchModel.kt`

An `androidx.lifecycle.ViewModel`. The Search root gets it with `viewModel(factory = ...)`. `NavDisplay` of this
app has no view model decorator, so the owner is the activity. The model survives a rotation, a destination change
and a page open.

1. It makes `SearchList("https://api.musicindex.org", SearchListOptions(SearchPlanOptions(false, false, false),
   false))` and the runner. Packet a uses these default options. Packet b reads the node options.
2. State as `StateFlow`: `text`, `typingDelay`, `openedText`, and `views` from the runner.
3. `onText(value)`: set `text`. Let `query` be `value.trim()`.
   - If `query` is empty: cancel the typing job, set `typingDelay` false. If `openedText` is not null, set it to null
     and send `Closed`. This is the only place that sends `Closed` (musicindex ADR 0125 R-VIEW-3, the brief item 3).
     A page open sends nothing.
   - Else: cancel the typing job, set `typingDelay` true, then start a job that waits 500 ms, sends
     `Open(query)`, sets `openedText` to `query` and sets `typingDelay` false. Do not send `Open` again if `query`
     equals `openedText` and the user did not submit.
4. `submit(value)`: set `text`, then do step 3 with no wait, also if `query` equals `openedText`.
5. `sort(value)` sends `Sort(value)`. `loadMore(scope)` sends `LoadMore(scope)`.
6. The lifecycle comes from a `Lifecycle` parameter: `ProcessLifecycleOwner.get().lifecycle` in the app. On
   `ON_STOP`, send `AppPaused`. On `ON_START`, send `AppResumed(clock())`. If the lifecycle is not at least
   `STARTED` when the model starts, send `AppPaused` first, as the iPhone does at setup.
7. `onCleared` removes the observer and calls `runner.close()`.
8. The model has a constructor for the tests with the `get` function, the clock, the dispatchers and the lifecycle.

### The navigation

1. `Page` gets `Release(feedGuid, title)`, `Playlist(feedGuid, title)`, `Curator(feedGuid, name)` and
   `ArtistPublisher(feedGuid, name)`. `NavState.kt` keeps no import of Android or of the binding.
2. `encode` writes each page as its kind and its fields. `decode` reads them. A bad value gives `NavState()`, as now.
3. `search/RowRoute.kt` maps `SearchListRowTarget` to `Page`.
4. A row tap calls `nav.push(page)` on the selected stack. `ui/PageScreen.kt` shows a page: the top app bar with Up
   (`arrow_back_default`, the label "Back") and the title, and no content (ADR 0003 R-NAV-1 item 3, R-NAV-4). Up
   calls `nav.back()`.
5. `AppFrame` keeps one `LazyListState` for each destination at the frame level, so a page open and a destination
   change keep the scroll position. The reselect effect `ScrollToTop` scrolls the list of its destination.

### The screen: `ui/SearchRoot.kt` and `ui/SearchRow.kt`

The order from the top is the root top app bar, the field, the scope control, a progress line and the list. Follow
`SearchView.swift` for each item.

1. The top app bar: `RootBar` with the title **Search**, the sort control and the Settings action. The sort control
   shows only when `query` is not empty.
2. The sort control: an `IconButton` with `sort_default` and a `DropdownMenu` with **Relevance**, **A to Z**,
   **Z to A**, **Newest** and **Oldest** in this order. The selected item has `check_default` as its leading icon.
   The button has the content description **Sort** and the state description of the selected title.
3. The field: a single-line `TextField` with `search_default` as the leading icon and the placeholder **Search**.
   No autocorrect and no capitals (`KeyboardOptions(capitalization = None, autoCorrectEnabled = false,
   imeAction = Search)`). The search action of the keyboard calls `submit(text)` and hides the keyboard. When the
   text is not empty, the trailing `IconButton` with `close_default` and the label **Clear** sets the text to empty
   and keeps the focus.
4. The scope control shows only when `query` is not empty: a `PrimaryScrollableTabRow` with **All**, then each scope
   of `view.scopes` in its order. The tab text is the title and the count text, for example "Tracks 12" or
   "Tracks 20+". The count text is `rows.size` with "+" when `hasMore`. It is absent when `rows` is empty and
   `hasMore` is true. The content description of each tab is the `countLabel` of the iPhone (§Strings). The selected
   scope is `rememberSaveable`. A change of scope scrolls the list to the top.
5. The progress line: a slot of 4 dp under the scope control, always there when `query` is not empty. It shows a
   `LinearProgressIndicator` with the content description **Search** while `typingDelay` is true or a shown state is
   `Loading`. The slot keeps its height, so the list does not move.
6. The list (`LazyColumn` with the list state of Search):
   - The note of the shown part (the note of `all` for **All**, else the note of the scope): the title in
     `titleMedium` and the text in `bodyMedium` with `onSurfaceVariant`.
   - The first `Failed` text of the shown states, in `onSurfaceVariant`.
   - **All**: the sections **Releases**, **Tracks** and **Artists and labels** from `view.all`. A section with no rows
     does not show.
   - A scope: its rows. When the last row is composed and `canLoadMore` has the value `true`, send `loadMore(scope)`
     one time for each key of the scope, the sort, the last row id and the row count. A sort can keep the same last
     row after a new page. `canLoadMore` is also a key of the effect, because a shared publisher request can make it
     `true` with no new row. The crate also gives `true` after a failure, so the key set stops a retry loop.
   - A selected scope with no rows and with `canLoadMore` sends `loadMore(scope)` in the same way. **Artists** and
     **Labels** share one request, so the next page can have rows for an empty scope. The text "No results" does not
     show while `canLoadMore` has the value `true`.
   - A fixed first item of 1 dp is at the top of the list. The list keeps it in view, so rows that arrive after it go
     in below it. A new `openedText` scrolls the list to the top. When the user goes back from a page, the list keeps
     the saved position.
   - When `typingDelay` is false, `openedText == query`, each shown state is `Idle`, the shown rows are empty and no
     note shows: the text "No results for QUERY." and one row for each of `exampleQueries(options.plan)`. A tap on an
     example calls `submit(example)`.
   - When `query` is empty, the list is empty. Packet b adds the **Releases** section.
7. A row (`SearchRow`): a `ListItem` with a click that opens its page route.
   - Leading: the artwork of 48 dp with a small rounded shape. With no image, a rounded box in
     `surfaceVariant`.
   - Headline: the title, one line.
   - Supporting, one line: the type dot, then the type word, " · " and the subtitle. With no subtitle, the type word
     only. A subtitle with `subtitleIsFallback` uses `outline`, else `onSurfaceVariant`.
   - Trailing, for a row with `durationSecs`: `PlayTimeText.text(seconds)` in `labelSmall`, with
     `PlayTimeText.spoken` as its content description.
8. The type dot (musicindex ADR 0032 R-DOT-1): a circle of 8 dp in the entity color of `row.dot`. A `hollow` row
   has a ring of 1.5 dp with no fill. The dot has no content description. The colors come from `EntityColors` with
   the dark value in the dark theme and the light value in the light theme.

### The entity colors and the play time text

1. `ui/EntityColors.kt`: the dark and the light value of each `RowDotColor` from `entity.dark` and `entity.light` of
   `tokens.json`, the dot size `shape.type-dot.size-px` (8) and the ring width `shape.type-dot.hollow-ring-px` (1.5).
   The keys are feed, playlist, track, artist, label, hosting, curator, producer, host, author, network and sponsor.
2. `app/src/test/resources/musicindex-assets/tokens.json`: a copy of `~/build/musicindex-assets/tokens/tokens.json`
   with the same bytes.
3. `EntityColorsTest` reads the copy with `org.json` and compares each color, the dot size and the ring width. Its
   failure message starts with "musicindex ADR 0032 R-DOT-2:" and tells the fix.
4. `scripts/check.sh` compares the copy with `${MUSICINDEX_ASSETS:-$root/../musicindex-assets}/tokens/tokens.json`
   with `cmp -s`. Its failure text is: "musicindex ADR 0032 R-DOT-2: the tokens.json copy differs from
   musicindex-assets. Copy tokens/tokens.json of musicindex-assets to app/src/test/resources/musicindex-assets/
   tokens.json again, then update ui/EntityColors.kt." A missing file fails with a text that tells where to clone
   musicindex-assets.
5. `ui/PlayTimeText.kt`: `text(seconds)` and `spoken(seconds)` with the rules of `PlayTimeText.swift`. The spoken
   words come from plurals resources (§Strings).

## Strings

Each word is a word of the iPhone search screen. The glossary rows come from the iPhone work (musicindex `b2cc8fe`
and `e77171f`).

| Key | Text |
| --- | --- |
| `search_field` | Search |
| `clear` | Clear |
| `sort` | Sort |
| `sort_relevance` | Relevance |
| `sort_a_to_z` | A to Z |
| `sort_z_to_a` | Z to A |
| `sort_newest` | Newest |
| `sort_oldest` | Oldest |
| `scope_all` | All |
| `scope_releases` | Releases |
| `scope_tracks` | Tracks |
| `scope_artists` | Artists |
| `scope_labels` | Labels |
| `group_publishers` | Artists and labels |
| `no_results` | No results for %1$s. |
| `scope_count` (plurals) | one: "%1$s, %2$d result", other: "%1$s, %2$d results" |
| `scope_count_more` | %1$s, %2$d or more results |
| `play_time_hours` (plurals) | one: "%d hour", other: "%d hours" |
| `play_time_minutes` (plurals) | one: "%d minute", other: "%d minutes" |
| `play_time_seconds` (plurals) | one: "%d second", other: "%d seconds" |

The text of a note, a failure, a row and an example comes from the crate.

## Icons

Material Symbols Outlined, weight 400: `sort`, `check`, `close`. Make `sort_default.xml`, `check_default.xml` and
`close_default.xml` in the form of `search_default.xml`.

## Acceptance Criteria

Mechanical, each proved by a unit test:

1. `SearchListRunnerTest`, with the real `SearchList`, a fake `get`, a test clock and `StandardTestDispatcher`:
   - an `Open` gives one call of `get` with the URL of the `Send` effect;
   - a response body from `search-list-cases.json` gives the rows of that case in `views`;
   - after `Closed`, a late response gives no change of `views`, and the open `get` call gets its abort;
   - after `AppPaused`, a `LoadMore` or an `Open` gives no call of `get` until `AppResumed`;
   - a 429 with `Retry-After` gives no call of `get` before the clock reaches the `WakeAt` time.
2. `SearchHttpTransportTest` (or new cases in `HttpUrlConnectionTransportTest`), with the local `HttpServer`: a 200
   gives the status and the body, a 429 gives the status, the `Retry-After` text and the body, and a closed port
   gives an `IOException`. The runner turns the `IOException` into `NetworkFailed`: a runner test proves it.
3. `SearchModelTest`: typing waits 500 ms before `Open`; a second change in the wait gives one `Open` only; a submit
   sends `Open` at once; an empty text sends `Closed` once, and only after an `Open`; a process `ON_STOP` sends
   `AppPaused` and `ON_START` sends `AppResumed`.
4. `NavStateTest`: the four page routes survive `encode` and `decode`, also with a title that has a comma, a newline
   or no characters.
5. `RowRouteTest`: each `SearchListRowTarget` gives its `Page`.
6. `PlayTimeTextTest`: the cases of the iPhone `PlayTimeTextTests` for `text` and `spoken`.
7. `EntityColorsTest`: as in §The entity colors.
8. A review of the diff by the main session: no Kotlin code sorts, pages, filters or pauses the rows, and no Kotlin
   code builds a `/v1/search` URL.
9. `scripts/check.sh` passes.

Visual, for a person on the emulator or a phone. The main session walks the emulator first. These stay open until a
person does them:

1. A search gives rows in each scope, and **All** shows the three groups.
2. Each sort gives the expected order. **A to Z** ignores case and accents.
3. A scroll to the end loads more rows with no jump.
4. A row opens its page, and Back shows the same rows at the same scroll position.
5. TalkBack reads the scope names with their counts, and the sort control as "Sort" with its value.
6. The dots have the colors of the same types on the iPhone, in the dark theme and the light theme.

Three tasks for the person who examines the app:

1. Search for a word. Select **Tracks**. Scroll to the end until more rows load.
2. Open a row. Go back. Make sure that the same rows show at the same place.
3. Change the sort to **A to Z**, then clear the field and search again.

## Operator Choices

- Main session choice: packet a uses the default search options (each field false). Packet b reads the node options
  of the crate (the brief, packet b item 1).
- Main session choice: the search uses the transport of the package `relay` with a `Retry-After` field. A rename of
  that package to a general name waits for a second API user.
- Main session choice: the scope count label uses plurals, so one result reads "1 result". The iPhone text reads
  "1 results". "result" is a new form of a glossary word. It goes to the glossary request of the orchestrator.
- Main session choice: the progress line keeps a fixed slot, so the list does not move when a load starts or ends
  (drunk-user-design §5).
- Not in packet a: the follow button, the add action and the row messages of a row. Android has no Library and no
  follows yet.

## Delegate Report

ChatGPT `gpt-6.1-sol -e medium` did the task in one `do` run. The run ended with exit 0 and made no commit.

## Main Session Checks

The main session did these checks on the diff of the delegate and on its own corrections.

- Mechanical criteria 1 to 7: the tests exist and pass. `scripts/check.sh` passes with 82 unit tests, 0 failures
  (criterion 9).
- Criterion 8: a search of `app/src/main` finds no `/v1/search` text and no sort call. The scope filter of
  `SearchRoot` selects the shown scope view. It does not change the rows.
- The Material Symbols notice is in the drawables only. `tokens.json` in `app/src/test/resources` has the same bytes
  as `tokens/tokens.json` of musicindex-assets.
- The emulator walk at 1080 x 1920 found two defects. The main session corrected them in `SearchRoot`:
  - In **All**, the first screen showed a lower group. The rows of **Releases** arrived after the other groups and
    went in above the first visible row. A fixed first item of 1 dp now keeps the list at the top.
  - With **A to Z**, paging stopped after the second page, because the last row did not change. The load trigger
    now uses the last row id and the row count.
- An independent review (`gpt-6-astra -e high ask`) found two defects in the load trigger. The main session
  corrected both in `SearchRoot`:
  - The trigger did not start again when `canLoadMore` changed with no new row. `canLoadMore` is now a key of the
    effect, and a key set sends one request for each page key.
  - A selected scope with no rows could not ask for the next page. An empty scope now has its own trigger.
- The walk also found a double space before the subtitle dot. The main session removed the space in `SearchRow`.
- The final walk passed each step: the empty field, the **All** groups, a scope, the sort menu, **A to Z**, the
  paging to the end of **Releases** (55 results), a row page, Back to the same rows, and Clear.
- One walk run of six left the app after the search key, with no crash log. Five repeats of that step on one boot
  passed, with an empty crash buffer. The cause is not known.
- Visual criteria 1 to 6 stay open until a person does them.
