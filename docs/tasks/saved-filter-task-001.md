# Task saved-filter-001: The Data Path Of The Saved Filter

Date: 2026-12-09. Source: musicindex ADR 0128 R-QUERY-24 to R-QUERY-27 at musicindex commit `5e747fa`, and
musicindex ADR 0122 R-CLIENT-3. musicindex-lib commit `0a477bf` gives the binding functions.

## Goal

1. Pin musicindex-lib `0a477bf`. A placeholder or empty release artist then gives "Unknown artist" with
   `subtitleIsFallback = true`. `SearchRow.kt` and the recent rows of `SearchRoot.kt` already show the fallback
   style, so this item needs no code change.
2. The app keeps one saved filter text. The search view model gives the saved text and the filter fields of the
   node to each list that it runs: `SearchList`, `RecentFeedsList` and `ArtistNamesList`. It sends the filter again
   when the saved text or the node options change.
3. The Search screen shows the note of the filter state for `Partial` and `TooManyExclusions`. It does not show a
   `Partial` list as filtered (musicindex ADR 0128 R-QUERY-26 item 5).

These items are not in this task:

- The settings field. musicindex ADR 0128 "What This Record Leaves Open" item 2 gives its place, label and help
  text to an app ADR. The operator selects a layout first.
- `LiveTabList`. The app does not use it. The Live tab plays two fixed stations from `Station.kt`.
- `listFilterParams`. The app does not build the routes `feeds/by-name` and `feeds/playlist-publishers`.
- `libraryFilter`. The app has no Library content yet (musicindex ADR 0128 R-QUERY-27).

## Rules For The Delegate

- Write prose and comments in Simplified Technical English: `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- Do not commit. Leave the change in the working tree. The main session reads the diff and commits.
- Do not make an architecture decision. If the design of this file does not work, stop and report.
- Do not add a dependency. Each shown word comes from `strings.xml` or from the binding.
- Do not change `docs/adr/`.
- Run the gate at the end with the in-process Kotlin compiler. It must pass. Give its last lines in the report:
  `env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 900 scripts/check.sh`.
  The gate builds the binding again from the new pin.

## Files To Read

- `app/src/main/java/org/rainbrook/rainbrook/search/SearchModel.kt`
- `app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/SearchRoot.kt`, the `note` value and the `LazyColumn` block.
- `app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt`, the line that creates `SearchModel`.
- `app/src/test/java/org/rainbrook/rainbrook/search/SearchModelTest.kt`, the `withModel` setup.
- After the gate builds the binding: `vendor/musicindex-ffi/` for the Kotlin names of `ListFilter`, `FilterFields`,
  `FilterState`, `SavedFilterCheck`, `savedFilterCheck` and the `Filter` events.
- `~/build/musicindex-lib/api/src/list_filter.rs` and `~/build/musicindex-lib/api/src/recent_feeds.rs` at
  `0a477bf`: a `Filter` event before `Open` is kept, and a `Filter` event on an open list opens the first page again.

## Files To Change

- `scripts/build-musicindex-ffi.sh`: `lib_revision=0a477bf`.
- New: `app/src/main/java/org/rainbrook/rainbrook/search/SavedFilterStore.kt`
- New: `app/src/main/java/org/rainbrook/rainbrook/search/FilterNote.kt`
- `app/src/main/java/org/rainbrook/rainbrook/search/SearchModel.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/SearchRoot.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt`
- New: `app/src/test/java/org/rainbrook/rainbrook/search/SavedFilterStoreTest.kt`
- New: `app/src/test/java/org/rainbrook/rainbrook/search/FilterNoteTest.kt`
- `app/src/test/java/org/rainbrook/rainbrook/search/SearchModelTest.kt`

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Saved filter parse and check | reuse | /home/citizen/build/musicindex-lib/search/src/saved_filter.rs | The binding function `savedFilterCheck` gives the errors and the warnings. |
| List filter state | reuse | /home/citizen/build/musicindex-lib/api/src/list_filter.rs | Each list view gives `filter: FilterState` with the note text. |
| Filter fields of the node | reuse | /home/citizen/build/musicindex-lib/api/src/node_options.rs | `NodeOptions.filterFields` comes from the capabilities answer. |
| List runner | reuse | app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt | The `Filter` event goes through `send` like the other events. |
| Search view model | extend | app/src/main/java/org/rainbrook/rainbrook/search/SearchModel.kt | Gets the saved text and sends the `Filter` events. |
| Search screen | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRoot.kt | Shows the filter note. |
| Saved filter store | new | app/src/main/java/org/rainbrook/rainbrook/search/SavedFilterStore.kt | Searched app/src/main for SharedPreferences, DataStore and a settings store. The app keeps no setting yet. Searched musicindex-lib: it keeps no app storage. |
| Filter note | new | app/src/main/java/org/rainbrook/rainbrook/search/FilterNote.kt | Searched SearchSections.kt, FieldPanelRows.kt and SearchRoot.kt. No function selects a note from a filter state. |

## Design

### `SavedFilterStore.kt`

```kotlin
/** Keeps one text value. The app uses SharedPreferences, and the tests use a map. */
interface TextStore {
    fun read(): String?
    fun write(value: String)
}

/** Keeps the saved filter text (musicindex ADR 0128 R-QUERY-24). */
class SavedFilterStore(private val store: TextStore) {
    private val textState = MutableStateFlow(store.read() ?: "")
    val text: StateFlow<String> = textState.asStateFlow()

    /** Saves the text only when the check gives no error. Returns the check for the field to show. */
    fun save(value: String): SavedFilterCheck {
        val check = savedFilterCheck(value)
        if (check.errors.isEmpty()) {
            store.write(value)
            textState.value = value
        }
        return check
    }

    companion object {
        /** The preferences file is `saved_filter.xml` with the string key `text`. */
        fun create(context: Context): SavedFilterStore
    }
}
```

The file name `saved_filter` and the key `text` are fixed, because the emulator check writes the file through
`adb shell run-as`.

### `FilterNote.kt`

```kotlin
/** Gives the note to show for a filter state, or null (musicindex ADR 0128 R-QUERY-26). */
fun FilterState.shownNote(): String? = when (this) {
    is FilterState.Partial -> note
    is FilterState.TooManyExclusions -> note
    else -> null
}
```

### `SearchModel.kt`

- A new constructor parameter after `library`: `savedFilter: StateFlow<String> = MutableStateFlow("")`.
  `create()` takes the `StateFlow<String>` and passes it.
- A private function gives the filter: `null` when the text is blank after trim, else
  `ListFilter(text, options.filterFields)`.
- After the node options load, and before the queued search events, send `SearchListEvent.Filter(filter)` to the
  new search runner, `RecentFeedsEvent.Filter(filter)` and `ArtistNamesEvent.Filter(filter)`.
- Then collect the saved text. Send the three events again for each new value that is not equal to the last sent
  value. Do not send them again for the first value.
- `RecentFeedsEvent.Open` comes after `optionsStarted` today, so the first page does not wait for the options. Keep
  this when the saved text is blank at start. When the saved text is not blank at start, send the `Open` after the
  first `Filter` event, so the app sends one recent request, not two.

### `AppFrame.kt`

Create the store one time with `remember` and `LocalContext.current.applicationContext`. Pass `store.text` to
`SearchModel.create`.

### `SearchRoot.kt`

Read `recent.filter.shownNote()` and the filter note of the shown search view: `view.all.filter` under the scope
All, else the `filter` of the selected scope view. Show the note as one `Text` in `bodyMedium` with the color
`onSurfaceVariant`, with 16 dp padding, as the first item of the list:

- with the key `recent-filter` above `recent-heading` when the query is empty,
- with the key `filter` after the item `top` when the query is not empty.

Do not show a mark or a word such as "Filtered" for any state.

## Acceptance Criteria

### Mechanical

1. `SavedFilterStoreTest`: a text with an error is not written and `text` does not change. A text with no error is
   written, and `text` gives it. A store that reads a saved value gives it at start.
2. `FilterNoteTest`: `Partial` and `TooManyExclusions` give their note. `Off`, `Full` and `NoRow` give null.
3. `SearchModelTest`, with a capabilities answer that has `search_filters` and no `list_filters`, and the saved text
   `-host:wavlake.com`:
   - The first search request URL has `not_host=wavlake.com`.
   - The recent view gives `FilterState.Partial`, and the app sends one `/feeds/recent` request.
   - A change of the saved text to `""` sends the search and the recent requests again without `not_host`.
4. The tests in `SearchModelTest` that use no saved text pass with no change.
5. The gate passes.

### Visual

These checks need the emulator. The main session does them after the diff review.

1. With the saved text `-host:wavlake.com`, the Search root with an empty query shows the "not fully filtered" note
   above the recent releases, in dark and in light.
2. The query `rain` gives a row with "Unknown artist" in the fallback style.

## Results

Implemented on 2026-12-09. No commit was made.

- Pinned musicindex-lib to `0a477bf` and built the Android and host bindings.
- Added `SavedFilterStore` and `TextStore` for storage, validation and the saved text flow.
- Extended `SearchModel` to send the saved filter and node fields to search, recent feeds and artist names.
  A saved text change sends the filter again. A nonempty initial filter precedes the recent list open event.
  With an empty initial filter, the recent list starts before the options arrive.
  An unchanged recent filter does not open the first page again.
- Added `FilterNote.shownNote` and extended `SearchRoot` to show the binding notes for `Partial` and `TooManyExclusions`.
- Extended `AppFrame` to make the store and supply its text flow.
- Added store, note and model tests. Updated the constructors in `FieldPanelRowsTest` and `SearchSectionsTest` for the new binding field.
- Reused the binding validation, filter states, node fields and `ListRunner`. No new parser or runner was added.

The gate passed with the required command:

```sh
env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 900 scripts/check.sh
```

The test reports give 112 tests, no failures, no errors and no skipped tests. Last gate lines:

```text
BUILD SUCCESSFUL in 15s
52 actionable tasks: 16 executed, 36 up-to-date
Configuration cache entry reused.
==> All checks passed
```

The first runs found missing constructor fields, a `UseKtx` lint error and one duplicate recent request.
These defects were corrected before the passing run.
The duplicate request produced `expected:<2> but was:<3>` in `typingSubmitAndClearFollowTheOpenLifecycle`.
The emulator checks remain open for the primary session, as this task specifies.

### Main Session Check

- Operator choice: the saved text is in SharedPreferences, file `saved_filter`, key `text`. The choice is
  situational. It holds until the app ADR of the settings field (musicindex ADR 0128 "What This Record Leaves
  Open" item 2) states the storage.
- The main session read the diff. The gate passed with the command above after the main session removed the
  temporary layout mockups. `testDebugUnitTest --rerun` passed: 112 tests, 0 failures, 0 errors.
- Emulator walk `walk-p5.sh` with the candidate APK and the saved text `-host:wavlake.com`, in dark and light:
  the Search root shows "This list does not apply -host: of the saved filter" above the recent releases. The
  query `rain` under All shows no note, because the node applies `not_host` to search (state `Full`). Artists
  gives 0, because the five artists of `rain` are on wavlake.com.
- Emulator walk `walk-p6.sh` with no saved text, in dark and light: the Search root shows no note. The query
  `rain` under Artists gives five rows with "Unknown artist" in the fallback color. Before the pin, these rows
  showed "Unknown Artist".
- The crash log of the app had no lines in each walk.
- Visual criteria 1 and 2 are met in the agent shots. The operator did not examine them.
