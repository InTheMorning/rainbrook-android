# Task design-b-001: Settings Becomes A Destination

Date: 2026-12-09. Source: ADR 0004 (accepted in `1b36e1c`). ADR 0004 R-NAV-1, R-NAV-3, R-NAV-4, R-NAV-5, R-NAV-7,
R-NAV-8 and R-NAV-11 own the rules. Design record: `research_notes/ui-design/design-b/README.md` in
`~/build/musicindex-research`, item P-1.

## Goal

The destinations are **Live**, **Library**, **Settings** and **Search**, in this sequence. **Settings** is a
destination with its own back stack. Its root shows the row **Diagnostics**. The row opens the **Diagnostics** page
in the **Settings** stack. The Settings layer, the Settings action of each root and the **Playlists** destination
go. The mini player shows on **Settings** too.

## Rules For The Delegate

- Write prose and comments in Simplified Technical English: `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- Do not commit. Leave the change in the working tree. The main session reads the diff and commits.
- Do not make an architecture decision. If the design of this file does not work, stop and report.
- Do not override `onBackPressed` and do not read `KEYCODE_BACK` (ADR 0004 R-NAV-8).
- Do not add a dependency. Do not add a shown word.
- Run `scripts/check.sh` at the end. It must pass. Give its last lines in the report.

## Files To Read

- `docs/adr/0004-design-b-the-tabs-the-library-and-the-back-behavior.md`
- `app/src/main/java/org/rainbrook/rainbrook/navigation/NavState.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt`, `SettingsScreens.kt`, `EmptyRoot.kt`, `LiveRoot.kt`,
  `SearchRoot.kt` and `PageScreen.kt` in the same folder.
- `app/src/test/java/org/rainbrook/rainbrook/navigation/NavStateTest.kt`

## Files To Change

- `navigation/NavState.kt`, `ui/AppFrame.kt`, `ui/SettingsScreens.kt`, `ui/EmptyRoot.kt`, `ui/LiveRoot.kt`,
  `ui/SearchRoot.kt` and `ui/PageScreen.kt` (only if it must show the Diagnostics page).
- `app/src/test/java/org/rainbrook/rainbrook/navigation/NavStateTest.kt`
- `app/src/main/res/values/strings.xml`: delete `destination_playlists`.
- `app/src/main/res/drawable/`: add `settings_fill1.xml`. Delete `queue_music_default.xml` and
  `queue_music_fill1.xml`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Navigation state | extend | app/src/main/java/org/rainbrook/rainbrook/navigation/NavState.kt | Settings moves from a layer into a destination stack. |
| Navigation frame | extend | app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt | The Settings layer goes. The Settings root is a destination root. |
| Settings screens | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SettingsScreens.kt | The root and the Diagnostics page become destination screens. |
| Root top app bar | extend | app/src/main/java/org/rainbrook/rainbrook/ui/EmptyRoot.kt | `RootBar` loses the Settings action. |

## Design

### `NavState.kt`

- `enum class Destination { Live, Library, Settings, Search }` in this sequence. `start` stays `Live`.
- `Page` gets `data object Diagnostics : Page`.
- Delete `SettingsPage`. Add `object SettingsRows { val rows: List<Page> = listOf(Page.Diagnostics) }` in the
  same file (ADR 0004 R-NAV-7 item 3).
- `NavState` loses the field `settings` and the functions `openSettings` and `pushSettings`. The `init` block loses
  the Settings check.
- `back()`: player open → close it. Else a stack with more than one page → drop the last page and give it in
  `closedPages`. Else the selected destination is not `start` → select `start`. Else `handled = false`.
- `encode()` starts with `"nav3"`. It writes `Diagnostics` as `"diagnostics"`. It writes no Settings list. `decode`
  requires `"nav3"`, so a `"nav2"` state gives `NavState()` (ADR 0004 criterion 7).

### The frame and the screens

- `AppFrame.kt`: the outer layers are `Frame` and `Player` only. Delete `onSettings`. The destination icon of
  `Settings` is `settings_fill1` when selected and `settings_default` when not. The label is `R.string.settings`.
  `Page.Root(Settings)` shows `SettingsRoot(onDiagnostics = { nav = nav.push(Page.Diagnostics) })`.
  `Page.Diagnostics` shows `DiagnosticsScreen(onBack)`. Show the mini player on each destination, as now.
- `SettingsScreens.kt`: `SettingsRoot` has `RootBar(R.string.settings)` and one `ListItem` for each row of
  `SettingsRows.rows`. Give its `LazyColumn` the list state of the destination, so a second tap on the item
  scrolls to the top. `DiagnosticsScreen` has a `TopAppBar` with the Up button (`arrow_back_default`, label
  `R.string.back`), the title `R.string.diagnostics` and the `ValueProbe` line. Remove `navigationBarsPadding`,
  because the navigation bar is below the content now.
- `EmptyRoot.kt`: `RootBar(title, actions)` has no Settings action. `EmptyRoot(title)` has no `onSettings`.
- `LiveRoot.kt` and `SearchRoot.kt`: remove the `onSettings` parameter.
- `settings_fill1.xml`: the same file as `settings_default.xml`, with this `pathData` (Material Symbols "settings",
  fill 1, Apache-2.0):
  `m370-80-16-128q-13-5-24.5-12T307-235l-119 50L78-375l103-78q-1-7-1-13.5v-27q0-6.5 1-13.5L78-585l110-190 119 50q11-8 23-15t24-12l16-128h220l16 128q13 5 24.5 12t22.5 15l119-50 110 190-103 78q1 7 1 13.5v27q0 6.5-2 13.5l103 78-110 190-118-50q-11 8-23 15t-24 12L590-80H370Zm112-260q58 0 99-41t41-99q0-58-41-99t-99-41q-59 0-99.5 41T342-480q0 58 40.5 99t99.5 41Z`

## Acceptance Criteria

### Mechanical

Each criterion is a test in `NavStateTest.kt`.

1. `Destination.entries` is `Live, Library, Settings, Search`, and `NavState()` selects `Live` (ADR 0004 criterion 1).
2. A change of destination and a change back keep each stack (criterion 2).
3. A tap on the selected destination with two pages gives the root, then `ScrollToTop` (criterion 3).
4. With the player open and two pages in **Search**, three `back()` calls reach the Search root. The next `back()`
   selects **Live**. On the **Settings** root with **Diagnostics** pushed, `back()` gives `closedPages =
   [Diagnostics]`, and the next `back()` selects **Live**. On the **Live** root, `back()` gives `handled = false`
   (criteria 4 and 6).
5. `decode(encode())` gives the same state, with `Diagnostics` in the Settings stack. Each invalid value gives
   `NavState()`. A list that starts with `"nav2"` gives `NavState()` (criterion 7).
6. `SettingsRows.rows` is `[Page.Diagnostics]` (criterion 9).
7. `scripts/check.sh` passes.

### Visual

The main session examines these on the emulator, in dark and in light. Then a person examines ADR 0004 visual items
1, 3, 6 and 9.

1. The bar shows **Live**, **Library**, **Settings** and **Search**.
2. No root has a Settings action.
3. **Settings** shows **Diagnostics**. A tap opens the page with the Up button and the debug line.
4. The mini player shows on **Settings** while a station plays.

## Results

- The gate passed on 2026-12-09. The sandbox needs the in-process Kotlin compiler:
  `env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' scripts/check.sh`.
- The main session did the emulator walk in dark and in light on 2026-12-09. Visual items 1 to 4 agree with the
  screenshots. The crash log had no lines. Back from **Diagnostics** goes to **Settings**, and back from
  **Settings** goes to **Live**.
- The human check of ADR 0004 visual items 1, 3, 6 and 9 is open.
