# Task design-b-002: The Library Root

Date: 2026-12-09. Source: ADR 0004 (accepted in `1b36e1c`). ADR 0004 R-NAV-3 item 4 and R-NAV-13 own the rules.
Design record: `research_notes/ui-design/design-b/README.md` in `~/build/musicindex-research`, items P-2, P-3, P-6
and P-7. The boards B2, B3 and P1 are in its folder `boards/`.

The boards show the iPhone. Use the Material 3 forms of ADR 0004. The yellow labels of the boards are not part of
the design.

## Goal

The **Library** root gets a segmented button row with **Releases**, **Artists**, **Tracks** and **Playlists**, and
it opens on **Releases**. The top app bar has the Sort and View menu. **Releases** ends with **Add Private Feed…**.
**Playlists** shows three section headings, with **New** on **Your playlists**. The app has no Library content, so no
segment has rows.

## Rules For The Delegate

- Write prose and comments in Simplified Technical English: `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- Do not commit. Leave the change in the working tree. The main session reads the diff and commits.
- Do not make an architecture decision. If the design of this file does not work, stop and report.
- Do not add a dependency. Each shown word comes from `strings.xml`. Add only the strings of §Strings.
- Run `scripts/check.sh` at the end. It must pass. Give its last lines in the report.
- If `scripts/check.sh` stops at `compileDebugKotlin` with no output, run it with the in-process Kotlin compiler:
  `env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 900 scripts/check.sh`.

## Files To Read

- `docs/adr/0004-design-b-the-tabs-the-library-and-the-back-behavior.md`, R-NAV-13.
- `app/src/main/java/org/rainbrook/rainbrook/navigation/NavState.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt`, `EmptyRoot.kt`, `PageScreen.kt`, `LiveRoot.kt` and
  `SearchRoot.kt` (the sort menu with check marks) in the same folder.

## Files To Change

- New: `app/src/main/java/org/rainbrook/rainbrook/library/LibraryModel.kt`
- New: `app/src/main/java/org/rainbrook/rainbrook/ui/LibraryRoot.kt`
- New: `app/src/test/java/org/rainbrook/rainbrook/library/LibraryModelTest.kt`
- New: `app/src/main/res/drawable/add_default.xml`
- `navigation/NavState.kt`, `ui/AppFrame.kt`, `ui/PageScreen.kt`, `ui/EmptyRoot.kt` (delete `EmptyRoot` if no
  destination uses it), `res/values/strings.xml` and `NavStateTest.kt`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Navigation state | extend | app/src/main/java/org/rainbrook/rainbrook/navigation/NavState.kt | Two new pages: `AddPrivateFeed` and `NewPlaylist`. |
| Page screen with Up | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PageScreen.kt | It shows the title of the two new pages. |
| Root top app bar | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/EmptyRoot.kt | `RootBar` with the actions slot. |
| Menu with check marks | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRoot.kt | The same `DropdownMenu` and `DropdownMenuItem` form with `check_default`. |
| Library state and menu model | new | app/src/main/java/org/rainbrook/rainbrook/library/LibraryModel.kt | Searched this repository and `~/build/musicindex-lib`: no Library model exists. The Search sort is a crate type for the search list only. |
| Library root screen | new | app/src/main/java/org/rainbrook/rainbrook/ui/LibraryRoot.kt | Searched this repository: the Library root is `EmptyRoot`. |

## Design

### `library/LibraryModel.kt`

A plain Kotlin model with no Android type and no Compose type.

```kotlin
enum class LibrarySegment { Releases, Artists, Tracks, Playlists; companion object { val first = Releases } }
enum class LibrarySort { Newest, Oldest, AToZ, ZToA }
enum class LibraryShow { AllReleases, DownloadedOnly, PrivateFeedsOnly }
enum class LibraryView { Rows, Tiles }
enum class MenuGroup { Sort, Show, View }

sealed interface MenuEntry {
    data class Sort(val value: LibrarySort) : MenuEntry
    data class Show(val value: LibraryShow) : MenuEntry
    data class View(val value: LibraryView) : MenuEntry
}

data class MenuGroupView(val group: MenuGroup, val entries: List<MenuEntry>, val selected: MenuEntry)

enum class PlaylistSection { YourPlaylists, CuratorsYouFollow, PublicPlaylists }

sealed interface LibraryItem {
    data object AddPrivateFeed : LibraryItem
    data class SectionHeading(val section: PlaylistSection, val hasNew: Boolean) : LibraryItem
    data class Note(val segment: LibrarySegment) : LibraryItem
}

data class LibraryState(
    val segment: LibrarySegment = LibrarySegment.first,
    val sort: LibrarySort = LibrarySort.Newest,
    val show: LibraryShow = LibraryShow.AllReleases,
    val view: LibraryView = LibraryView.Rows,
)
```

`LibraryState` has these members:

- `fun select(segment: LibrarySegment): LibraryState`.
- `val menu: List<MenuGroupView>`: the groups `Sort`, `Show` and `View`, in this sequence. Each group has all entries
  of its enum, in enum sequence, and the selected entry.
- `fun choose(entry: MenuEntry): LibraryState`: changes only the group of the entry.
- `val items: List<LibraryItem>`: `Releases` → `[AddPrivateFeed, Note(Releases)]`. `Artists` → `[Note(Artists)]`.
  `Tracks` → `[Note(Tracks)]`. `Playlists` → `[SectionHeading(YourPlaylists, true), SectionHeading(CuratorsYouFollow,
  false), SectionHeading(PublicPlaylists, false)]`. A comment tells that the rows of the Library content go before
  `AddPrivateFeed` and below each heading when the content ships (ADR 0004 R-NAV-13).
- `val hasRows: Boolean`: `false`. **Select** shows only when it is `true` (R-NAV-13 item 3).
- `fun encode(): List<String>` and `companion fun decode(values: List<String>): LibraryState`, in the form of
  `NavState`: `"library1"` and the four enum names. An invalid list gives `LibraryState()`.

### `NavState.kt`

- `Page` gets `data object AddPrivateFeed : Page` and `data object NewPlaylist : Page`. `encode` writes
  `"addPrivateFeed"` and `"newPlaylist"`. `decode` reads them.

### `ui/LibraryRoot.kt`

`LibraryRoot(state: LibraryState, listState: LazyListState, onState: (LibraryState) -> Unit, onPage: (Page) -> Unit)`.

- `RootBar(R.string.destination_library, actions = { ... })`. The actions: a `TextButton` **Select** only when
  `state.hasRows`, then an `IconButton` with `sort_default` and the content description `R.string.sort_and_view`.
- The menu is one `DropdownMenu`. For each group: a heading `Text` (`labelMedium`, `onSurfaceVariant`, padding 16 dp
  horizontal and 8 dp vertical, with `Modifier.semantics { heading() }`), then one `DropdownMenuItem` for each entry,
  with `check_default` as the leading icon on the selected entry. Between two groups, a `HorizontalDivider`. A tap
  calls `onState(state.choose(entry))` and closes the menu.
- Below the bar: a `SingleChoiceSegmentedButtonRow` with full width and 16 dp horizontal padding. One
  `SegmentedButton` for each `LibrarySegment`, with `SegmentedButtonDefaults.itemShape(index, count)`. A tap calls
  `onState(state.select(segment))`. A label of a segment has `maxLines = 1`.
- Below it: a `LazyColumn(state = listState)` with the items:
  - `AddPrivateFeed`: a `ListItem` with the text **Add Private Feed…** in `MaterialTheme.colorScheme.primary`. A tap
    calls `onPage(Page.AddPrivateFeed)`. The role is `Role.Button`.
  - `SectionHeading`: a `Row` with the heading text (`titleMedium`, `Modifier.semantics { heading() }`) and, when
    `hasNew`, a `TextButton` at the end with `add_default` and **New**. A tap calls `onPage(Page.NewPlaylist)`.
  - `Note`: a `Text` with `bodySmall`, `onSurfaceVariant` and 16 dp padding.
- `add_default.xml`: the form of `settings_default.xml`, with this `pathData` (Material Symbols "add", Apache-2.0):
  `M440-440H200v-80h240v-240h80v240h240v80H520v240h-80v-240Z`

### `ui/AppFrame.kt` and `ui/PageScreen.kt`

- `AppFrame` keeps `var library by rememberSaveable(stateSaver = librarySaver) { mutableStateOf(LibraryState()) }`,
  with a `Saver` that uses `encode` and `decode` (R-NAV-3 item 4). `Page.Root(Library)` shows `LibraryRoot`.
- `PageScreen` gives the title `R.string.add_private_feed` for `AddPrivateFeed` and `R.string.new_playlist` for
  `NewPlaylist`.

### Strings

| Name | Text |
| --- | --- |
| `library_playlists` | Playlists |
| `select` | Select |
| `sort_and_view` | Sort and View |
| `menu_show` | Show |
| `menu_view` | View |
| `show_all_releases` | All releases |
| `show_downloaded_only` | Downloaded only |
| `show_private_feeds_only` | Private feeds only |
| `view_rows` | Rows |
| `view_tiles` | Tiles |
| `add_private_feed_row` | Add Private Feed… |
| `add_private_feed` | Add Private Feed |
| `your_playlists` | Your playlists |
| `curators_you_follow` | Curators you follow |
| `public_playlists` | Public playlists |
| `new_action` | New |
| `new_playlist` | New Playlist |
| `note_releases` | The releases that you added. A release streams. The icon shows a release that you downloaded for offline play. |
| `note_artists` | The artists of the items in your Library and the artists that you follow. |
| `note_tracks` | The tracks that you added, alone or with their release. A tap plays the track. A gray track cannot play. |

Use the strings that exist for the other words: `scope_releases`, `scope_artists`, `scope_tracks`, `sort` (the
heading **Sort**), `sort_newest`, `sort_oldest`, `sort_a_to_z` and `sort_z_to_a`.

## Acceptance Criteria

### Mechanical

Each criterion is a test in `LibraryModelTest.kt` or `NavStateTest.kt`.

1. `LibrarySegment.entries` is `Releases, Artists, Tracks, Playlists`, and `LibraryState().segment` is `Releases`
   (ADR 0004 criterion 10, design B check 2).
2. `LibraryState().menu` gives `Sort`, `Show` and `View` in sequence, with the entries of R-NAV-13 item 4 in sequence,
   and the selections **Newest**, **All releases** and **Rows** (criterion 11, design B check 3).
3. `choose` of one entry of each group changes only that group.
4. `items` gives `AddPrivateFeed` as the last item before the note of **Releases**, and the three headings of
   **Playlists** in sequence, with `hasNew` only on `YourPlaylists` (criterion 12).
5. `decode(encode())` gives the same state. An invalid list gives `LibraryState()`.
6. `NavState` encodes and decodes `AddPrivateFeed` and `NewPlaylist` in the Library stack.
7. `scripts/check.sh` passes.

### Visual

The main session examines these on the emulator, in dark and in light, against boards B2, B3 and P1. Then a person
examines ADR 0004 visual items 10 to 12.

1. The Library opens on **Releases**. The four segments show on one line on a phone with a width of 360 dp.
2. **Add Private Feed…** shows in the primary color. A tap opens the page with the Up button.
3. The Sort and View menu shows the three headings, the nine entries and the check marks, and opens fully.
4. **Playlists** shows the three headings and **New**.

## Results

- The gate passed on 2026-12-09 with the in-process Kotlin compiler.
- The main session did the emulator walk in dark and in light on 2026-12-09. The Library opens on **Releases**. The
  menu shows the three groups with a check mark on each selection, and **Oldest** stays selected after a tap.
  **Add Private Feed…** and **New** open their pages with Up, and back goes to the segment. The selected segment stays
  after a change of tab. The crash log of the app had no lines.
- The human check of ADR 0004 visual items 10 to 12 against boards B2, B3 and P1 is open.
