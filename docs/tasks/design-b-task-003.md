# Task design-b-003: Library Matches First In Search

Date: 2026-12-09. Source: ADR 0004 R-NAV-14 item 2, design B item P-9 and board `boards/Q2.png` in
`~/build/musicindex-research/research_notes/ui-design/design-b/`. musicindex ADR 0117 R-CORE-1 owns the match
function. musicindex-lib `docs/tasks/search-task-004.md` at commit `c4a73f0` gives its field rules.

## Goal

Under the scope **All**, the search view model gives the section **In your Library** first, then the three index
sections. The match of the query to the Library rows comes from `libraryMatch(text, items)` of the binding. The app
has no Library content yet, so the source of the Library rows gives an empty list. A unit test with test rows proves
the order (design B check 5).

## Rules For The Delegate

- Write prose and comments in Simplified Technical English: `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- Do not commit. Leave the change in the working tree. The main session reads the diff and commits.
- Do not make an architecture decision. If the design of this file does not work, stop and report.
- Do not add a dependency. Each shown word comes from `strings.xml`.
- Do not change `docs/adr/`. The main session changes the ADR.
- Run the gate at the end with the in-process Kotlin compiler. It must pass. Give its last lines in the report:
  `env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 900 scripts/check.sh`.

## Files To Read

- `app/src/main/java/org/rainbrook/rainbrook/search/SearchModel.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/SearchRoot.kt`, the `groups` value and the `groups.forEach` block.
- `app/src/test/java/org/rainbrook/rainbrook/search/SearchModelTest.kt`, the `withModel` setup.
- `scripts/build-musicindex-ffi.sh`, the line `lib_revision=`.
- `~/build/xcode/rainbrook/Rainbrook/Core/LibraryLists.swift` lines 15 to 50: the iPhone app builds its
  `SearchLibraryItem` list and reads the ids. Use the same id form when the content ships. Do not copy the file.

## Files To Change

- `scripts/build-musicindex-ffi.sh`: `lib_revision=c4a73f0`.
- New: `app/src/main/java/org/rainbrook/rainbrook/search/SearchSections.kt`
- `app/src/main/java/org/rainbrook/rainbrook/search/SearchModel.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/SearchRoot.kt`
- `app/src/main/res/values/strings.xml`: add `search_in_library` with the text `In your Library`.
- New: `app/src/test/java/org/rainbrook/rainbrook/search/SearchSectionsTest.kt`
- `app/src/test/java/org/rainbrook/rainbrook/search/SearchModelTest.kt`

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Library match | reuse | /home/citizen/build/musicindex-lib/search/src/library_match.rs | The binding function `libraryMatch` gives the ids in the input sequence. |
| Search view model | extend | app/src/main/java/org/rainbrook/rainbrook/search/SearchModel.kt | Gets the Library source and the matched rows. |
| Search screen | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRoot.kt | Reads the sections of the scope All from the model function. |
| Sections of the scope All | new | app/src/main/java/org/rainbrook/rainbrook/search/SearchSections.kt | Searched SearchModel.kt, SearchRoot.kt, FieldPanelRows.kt and RowRoute.kt. The screen builds the section list in a local value, and no test can read it. |

## Design

### `SearchSections.kt`

```kotlin
/** One section of the scope All, in the sequence of the screen (ADR 0004 R-NAV-14 item 2). */
sealed interface AllSection {
    /** The Library rows that match the query, in the sequence of the Library source. */
    data class Library(val rows: List<SearchLibraryItem>) : AllSection
    /** One index section. `title` is a string resource. */
    data class Index(@StringRes val title: Int, val rows: List<SearchListRow>) : AllSection
}

/** Gives the sections of the scope All. A section with no rows is not in the list. */
fun allSections(library: List<SearchLibraryItem>, all: SearchListAllView): List<AllSection>
```

`allSections` gives, in this sequence, each section that has one or more rows:

1. `Library(library)`.
2. `Index(R.string.scope_releases, all.releases)`.
3. `Index(R.string.scope_tracks, all.tracks)`.
4. `Index(R.string.group_publishers, all.publishers)`.

### `SearchModel.kt`

- Add the constructor parameter `private val library: () -> List<SearchLibraryItem> = { emptyList() }` after
  `lifecycle`. `create()` does not give it. The Library content will give it when it ships.
- Add `libraryRows: StateFlow<List<SearchLibraryItem>>`, empty at the start.
- In `change()`, after `updateNames()`: when the trimmed text is empty, set `libraryRows` to an empty list.
  Else read `library()`, call `libraryMatch(value, items)`, and set `libraryRows` to the items whose id is in the
  result, in the sequence of `items`. Call `libraryMatch` only when `items` is not empty.

### `SearchRoot.kt`

- Collect `model.libraryRows`.
- When `selected == null`, use `allSections(libraryRows, view.all)` in place of the local list. An `Index` section
  shows as now. A `Library` section shows the heading `R.string.search_in_library`, then one Material 3 `ListItem`
  for each row, with `title` as the headline and `artist` as the supporting text. Use the key `library:${row.id}`.
- When a scope is selected, the screen shows only that scope, as now. The Library section is only under All.
- `empty` is `true` only when the Library section and each index section have no rows.

## Acceptance Criteria

### Mechanical

Proved by `SearchSectionsTest` and `SearchModelTest`:

1. `allSections` with one Library row and rows in each index section gives `Library` first, then the releases, the
   tracks and the publishers (design B check 5).
2. `allSections` with no Library rows gives no `Library` section.
3. A `SearchModel` with a Library source of three test rows, after `onText` with the artist name of two rows, gives
   those two rows in `libraryRows`, in the sequence of the source.
4. After `onText("")`, `libraryRows` is empty.
5. A `SearchModel` with no Library source gives an empty `libraryRows` after `onText`.
6. The gate passes with the pin `c4a73f0`.

### Visual

The main session examines these on the emulator, in dark and in light. Then a person examines them against board Q2.

1. Under **All**, the screen shows no **In your Library** section, because the app has no Library content.
2. The index sections show in the same sequence as before.

## Results

- The gate passed on 2026-12-09 with the pin `c4a73f0` and the in-process Kotlin compiler.
- The main session did the Search walk in dark and in light on 2026-12-09, with the query "rain". Under **All**, the
  screen shows no **In your Library** section, and **Releases** is the first section. The crash log had no lines.
- The main session revised ADR 0004 R-NAV-14 item 2 and mechanical criterion 13 in the same commit.
- The human check against board Q2 is open. The Library section of Q2 can show only when the Library content ships.
