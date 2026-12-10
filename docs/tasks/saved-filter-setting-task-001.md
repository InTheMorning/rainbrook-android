# Task saved-filter-setting-001: The Saved Filter Row And Page

Date: 2026-12-09. Source: ADR 0005 of this app, musicindex ADR 0128 R-QUERY-24 items 3 to 5. The operator selected
option A on 2026-12-09, and the orchestrator session relayed it. The lib pin stays at `9658b5c`.

## Goal

1. The root of **Settings** has the row **Saved filter** before **Diagnostics**. The row shows the saved text at its
   end, or **Off** (ADR 0005 R-FILTER-1).
2. The row opens the page **Saved filter** with the field, the example and the help text (R-FILTER-2).
3. The page saves on the keyboard key **Done** and when the page closes. It shows the errors and the warnings of the
   check (R-FILTER-2 items 3 to 6).

## Rules For The Delegate

- Write prose and comments in Simplified Technical English: `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- Do not commit. Leave the change in the working tree. The main session reads the diff and commits.
- Do not make an architecture decision. If the design of this file does not work, stop and report.
- Do not add a dependency. Each shown word comes from `strings.xml` or from the binding.
- Do not change `docs/adr/`, `AGENTS.md` or `docs/README.md`.
- Run the gate at the end with the in-process Kotlin compiler. It must pass. Give its last lines in the report:
  `env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 900 scripts/check.sh`.

## Files To Read

- `docs/adr/0005-the-saved-filter-setting.md`
- `app/src/main/java/org/rainbrook/rainbrook/search/SavedFilterStore.kt`
- `app/src/test/java/org/rainbrook/rainbrook/search/SavedFilterStoreTest.kt`, for the map `TextStore`.
- `app/src/main/java/org/rainbrook/rainbrook/navigation/NavState.kt`, `Page`, `SettingsRows`, `encode` and `decode`.
- `app/src/test/java/org/rainbrook/rainbrook/navigation/NavStateTest.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/SettingsScreens.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt`, the lines with `savedFilter`, `SettingsRoot` and
  `Page.Diagnostics`.
- `app/src/main/res/values/strings.xml`

## Files To Change

- `app/src/main/java/org/rainbrook/rainbrook/navigation/NavState.kt`
- New: `app/src/main/java/org/rainbrook/rainbrook/search/SavedFilterEditor.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/SettingsScreens.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt`
- `app/src/main/res/values/strings.xml`
- `app/src/test/java/org/rainbrook/rainbrook/navigation/NavStateTest.kt`
- New: `app/src/test/java/org/rainbrook/rainbrook/search/SavedFilterEditorTest.kt`

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Saved filter store | reuse | app/src/main/java/org/rainbrook/rainbrook/search/SavedFilterStore.kt | `save` makes the check and writes only a text with no error. |
| Saved filter check | reuse | /home/citizen/build/musicindex-lib/search/src/saved_filter.rs | The binding function `savedFilterCheck` gives the error and warning texts. |
| Navigation state | extend | app/src/main/java/org/rainbrook/rainbrook/navigation/NavState.kt | Gets the page `SavedFilter` and its code in `encode` and `decode`. |
| Settings screens | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SettingsScreens.kt | Gets the row and the page. |
| Saved filter editor | new | app/src/main/java/org/rainbrook/rainbrook/search/SavedFilterEditor.kt | Searched app/src/main for an editor or form model and musicindex-lib for a settings model. The app has no form model, and the lib keeps no app state. |

## Design

### `NavState.kt`

- `Page` gets `data object SavedFilter : Page`.
- `SettingsRows.rows` is `listOf(Page.SavedFilter, Page.Diagnostics)`.
- `encode` writes `"savedFilter"`, and `decode` reads it.

### `SavedFilterEditor.kt`

```kotlin
/** The state of the saved filter page (ADR 0005 R-FILTER-2). */
data class SavedFilterEditorState(
    val text: String,
    val errors: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
)

/** Edits the saved filter text. The page saves on Done and when it closes. */
class SavedFilterEditor(private val store: SavedFilterStore) {
    private val stateFlow = MutableStateFlow(SavedFilterEditorState(store.text.value))
    val state: StateFlow<SavedFilterEditorState> = stateFlow.asStateFlow()

    /** Sets the field text and removes the shown errors and warnings (item 6). */
    fun edit(text: String)

    /** Trims the text, saves it with `store.save`, and shows the errors and the warnings of the check.
     *  The field keeps the text that the person typed, trimmed. Items 3 to 5. */
    fun save()
}

/** The value at the end of the Settings row, or null for no saved text (R-FILTER-1 item 2). */
fun savedFilterRowValue(text: String): String? = text.trim().ifEmpty { null }
```

`save()` with the same text as the saved text and no shown error still calls `store.save`. The store keeps the same
value, so the lists get no new filter (`SearchModel` sends a filter only for a changed value).

### `SettingsScreens.kt`

- `SettingsRoot(listState, savedFilterText: String, onSavedFilter: () -> Unit, onDiagnostics: () -> Unit)`. For
  `Page.SavedFilter` it shows a `ListItem` with the headline `R.string.saved_filter`, a trailing `Row` with the value
  text (or `R.string.saved_filter_off`) in `bodyMedium` and `onSurfaceVariant`, with `maxLines = 1`,
  `TextOverflow.Ellipsis` and `Modifier.widthIn(max = 180.dp)`, then the chevron icon. The row opens the page.
- `SavedFilterScreen(editor: SavedFilterEditor, onBack: () -> Unit)`:
  - A `TopAppBar` with the title `R.string.saved_filter` and the back button, as `DiagnosticsScreen` has.
  - An `OutlinedTextField` with `singleLine = true`, the placeholder `R.string.saved_filter_example`,
    `isError = errors.isNotEmpty()`, and `KeyboardOptions(capitalization = KeyboardCapitalization.None,
    autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done)`.
    `KeyboardActions(onDone = { editor.save() })`. The field has the full width with 16 dp padding.
  - Below the field: each error as a `Text` in `bodyMedium` with `MaterialTheme.colorScheme.error`, then each
    warning as a `Text` in `bodyMedium` with `onSurface`, then the help text `R.string.saved_filter_help` in
    `bodyMedium` with `onSurfaceVariant`. 16 dp horizontal padding and 8 dp between the texts.
  - `DisposableEffect(editor) { onDispose { editor.save() } }`.

### `AppFrame.kt`

- Collect `savedFilter.text` with `collectAsState()` and give it to `SettingsRoot`. `onSavedFilter` pushes
  `Page.SavedFilter`.
- `Page.SavedFilter -> SavedFilterScreen(remember { SavedFilterEditor(savedFilter) }, onBack)`.

### `strings.xml`

```xml
<string name="saved_filter">Saved filter</string>
<string name="saved_filter_off">Off</string>
<string name="saved_filter_example">-host:wavlake.com</string>
<string name="saved_filter_help">Search hides each result that this filter removes. Use a minus sign before each term. Example: -host:wavlake.com hides the releases from wavlake.com. Clear the field to show all results.</string>
```

Mark `saved_filter_example` with `translatable="false"`.

## Acceptance Criteria

### Mechanical

1. `SavedFilterEditorTest`, with a map `TextStore`:
   - The start state has the saved text.
   - `edit("-host:wavlake.com")` and `save()` save the text, and the state has no error and no warning.
   - `save()` of `rain` gives one or more errors, keeps the previous store text, and keeps `rain` in the field.
   - `save()` of `-host:wavlake` saves the text and gives one or more warnings.
   - `save()` of `"  -host:wavlake.com  "` saves `-host:wavlake.com`.
   - `edit` after an error removes the errors and the warnings from the state.
   - `save()` of `""` saves `""`.
2. `savedFilterRowValue`: `""` and `"  "` give null. `-host:wavlake.com` gives it.
3. `NavStateTest`: `SettingsRows.rows` is `[SavedFilter, Diagnostics]`. Rename `settingsRootHasOnlyDiagnostics` to
   `settingsRootHasSavedFilterThenDiagnostics`. A state with `SavedFilter` on the Settings stack encodes and decodes
   to the same state.
4. The other tests pass with no change.
5. The gate passes.

### Visual

The main session takes the emulator shots, in dark and in light mode. The orchestrator and then the operator
examine them.

1. The row shows **Off** with no saved text, and `-host:wavlake.com` after a save.
2. The page shows the field, the example and the help text.
3. The page shows an error for `rain` and a warning for `-host:wavlake`.
4. After a save of `-host:wavlake.com`, the recent releases of the Search root have no release from wavlake.com.
   The root shows the note of musicindex ADR 0128 R-QUERY-26 item 5 only when the node does not apply `not_host` to
   `feeds/recent`.

## Report

Give the list of changed files, the test names, the last lines of the gate and each point where the design of this
file did not work.

## Results

The delegate (ChatGPT, `gpt-6.1-sol -e medium`) made the change. It also added `Page.SavedFilter` to the
`error` branch of `PageScreen.kt`. No commit was made by the delegate.

### Main Session Check

- The main session read the diff. The gate passed with the command above: exit 0, "All checks passed". The test
  reports give 133 tests.
- Emulator walk `p12.sh` with the gate APK, in dark and light mode, after `pm clear`:
  - The row shows **Off**. After the save, it shows `-host:wavlake.com`.
  - The page shows the field, the example and the help text.
  - `rain` gives the error "The saved filter cannot use "rain". Put - before it to hide it.", and the field shows
    the error state. This is the text of musicindex-lib `367b723`.
  - `-host:wavlake` gives the warning "Use a full host name for wavlake, for example wavlake.com".
  - `shared_prefs/saved_filter.xml` holds `-host:wavlake.com` with the key `text`.
  - The Search root shows no note. On 2026-12-09 the node gives `not_host` in `list_filters` for `feeds/recent`, so
    the recent list has the state `Full`. Its first row is "Digital Dust", the first row of
    `/v1/feeds/recent?not_host=wavlake.com`. The first row with no filter is a release from wavlake.com.
  - The crash log of the app had no lines.
- The visual criteria stay open until the orchestrator and then the operator examine the shots.

### Orchestrator Review Corrections

- The help text starts "Search and Library hide each result". The saved filter also removes the Library rows in the
  app (musicindex ADR 0128 R-QUERY-27). The task text above keeps the first help text.
- Each warning has the icon `warning_default` and the warning color of musicindex ADR 0068 R-STATUS-1: `#ff9f0a` in
  dark mode and `#a05a00` in light mode. `SuiteColorsTest` compares the two values with `tokens.json`.
- ADR 0005 open item 2 says that the iPhone app builds the same place in its own ADR.
- The lib pin moves to `367b723`. The error text for a positive word comes from that commit.
- Operator check on a phone with `5f42a1d`: the keyboard key **Done** did nothing. A custom `onDone` replaces the
  default action, so the keyboard stayed open. `save()` gives false for an error. After a save with no error, the
  page clears the focus and hides the keyboard. ADR 0005 R-FILTER-2 item 3 states this.
