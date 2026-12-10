# Task library-content-001: The Library Content On The Model Of musicindex-lib

Date: 2026-12-10. Source: the brief `research_notes/client-apps/android-library-brief.md` at musicindex-research
commit `6c4f69b`. The orchestrator sent this work on 2026-12-10. It is step 1, part 3 of the Android parity plan.
musicindex-lib commit `6db8dff` gives the model `LibraryModel` (api tasks 010 to 014 of the lib). Orchestrator choice, 2026-12-10: the pin is `6db8dff`, not `4a5f9fc`. Task 014 adds `LibraryView.followedFeedsByFollow`, and the case runner compares it.

Owning records: musicindex ADR 0117 R-CORE-1, ADR 0121 R-IO-1, ADR 0125 and ADR 0128 R-QUERY-27. Android ADR 0004
R-NAV-13 and R-NAV-14 item 2. Android ADR 0005.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Library model | reuse | `/home/citizen/build/musicindex-lib/ffi/src/library.rs` | `LibraryModel`, `LibraryEvent`, `LibraryEffect`, `LibraryView`, `library_list_sorts` and `library_add_items` through the Kotlin binding. |
| Binding build | extend | `scripts/build-musicindex-ffi.sh` | Move the pin to `6db8dff`. Add the Library case files to `case_files`. |
| Test case paths | extend | `app/build.gradle.kts` | Add one system property for each new case file. |
| Effect runner | extend | `app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt` | Add `LibraryBinding`. It gives the `Send` and `WakeAt` effects to `ListRunner` as `ListEffect`. Do not write a second runner. |
| Library screen state | extend | `app/src/main/java/org/rainbrook/rainbrook/library/LibraryModel.kt` | Keep the segment, the Show selection and the layout. The sort comes from the model. Rename the names that collide with the binding. |
| Library root | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/LibraryRoot.kt` | Show the rows of `LibraryView.lists` in the existing segments. |
| Entity row | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt` | `EntityRow` shows each Library row. |
| Search Library section | extend | `app/src/main/java/org/rainbrook/rainbrook/search/SearchModel.kt` | The search text goes to the model as `LibraryEvent.Search`. The section shows `LibraryView.lists.search`. |
| Search sections | extend | `app/src/main/java/org/rainbrook/rainbrook/search/SearchSections.kt` | The Library section holds `LibrarySearchRow` values. |
| Page actions | extend | `app/src/main/java/org/rainbrook/rainbrook/page/PageActions.kt` | Add `PageAction.LIBRARY`. |
| Release page | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/FeedPageScreen.kt` | The Library header action and a menu on each track row. |
| Title pages | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/PageScreen.kt` | The Follow button on the curator page and on the artist publisher page. |
| File store | new | `app/src/main/java/org/rainbrook/rainbrook/library/LibraryFiles.kt` | Searched the repository for `AtomicFile`, `renameTo`, `Files.move` and `filesDir`: no file store and no atomic write helper. Searched `~/build/musicindex-lib`: the lib makes no file call (ADR 0121 R-IO-1). |
| Library owner | new | `app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt` | Searched `search/SearchModel.kt`, `page/PageModels.kt` and `ui/AppFrame.kt`: no owner of a model that lives for all of the app and is not a search or a page. The pattern of `SearchModel` applies: one view model with a `ListRunner`. |

## Goal

1. Pin musicindex-lib `6db8dff`. Copy these case files for the unit tests: `api/cases/library-cases.json`,
   `api/cases/library-list-cases.json`, `api/cases/library-public-cases.json`,
   `api/cases/library-read-add-cases.json`, `api/cases/library-track-cases.json` and
   `api/cases/library/iphone-library-current.json`.
2. `LibraryFiles` reads and writes two files in `context.filesDir`: `library.json` and `follows.json`. A write is
   atomic: the bytes go to a temporary file in the same folder, the file is flushed and synced, and then
   `Files.move` with `ATOMIC_MOVE` and `REPLACE_EXISTING` replaces the file. A missing file reads as `null`.
   The file names and the folder are given in the constructor, so that a JVM test can use a temporary folder.
3. `LibraryContent` is a `ViewModel` that the app creates one time in `AppFrame`, as `SearchModel`. It owns one
   `LibraryModel` (with `LibraryModel.withBaseUrl("https://api.musicindex.org")`) and one `ListRunner` with
   `LibraryBinding`.
   - At the start, it reads the two files on the IO dispatcher and sends `Load` with the bytes.
   - `LibraryBinding.update` gives each `SaveLibrary` and `SaveFollows` effect to `LibraryFiles` on the event
     dispatcher, in the sequence of the effects. It gives `Send` and `WakeAt` to the runner as `ListEffect`.
   - It sends `SavedFilter { text }` for each value of `SavedFilterStore.text`.
   - It sends `NodeOptions { options }` when `SearchModel.options` gives options.
   - It sends `Filter { filter }` with the catalog filter. Move the expression of `SearchModel` that makes the
     catalog filter (`ListFilter(text, options.filterFields)`, or `null` for empty text) into one function in the
     `search` package, and use that function in both models. Do not copy the expression.
   - It follows the process lifecycle for `AppPaused` and `AppResumed`, as `SearchModel` does.
   - It exposes `views: StateFlow<LibraryView>` and functions for each event that the screens send.
   - The functions `containsFeed`, `containsTrack` and `isFollowed` read the model on the event dispatcher, or
     read them from a value that the runner updates with each view. The screens must recompose when the value
     changes.
4. The Library root shows the rows of the model:
   - **Releases**: `lists.releases`, in the order of the model. Each row is an `EntityRow` with the title, the
     artist as the subtitle, the artwork and the type word. A tap opens `Page.Release`. The row
     `AddPrivateFeed` stays first.
   - **Artists**: `lists.artists`. A tap on a row with `LibraryArtistRoute.Publisher` opens `Page.ArtistPublisher`.
     A row with `LibraryArtistRoute.Name` or no route does not open a page.
   - **Tracks**: `lists.tracks`. The subtitle is the artist and the release title, joined as the search rows join
     them. A tap opens `Page.Release` of the track feed.
   - **Playlists**: **Your playlists** stays empty. **Curators you follow** shows the `public_rows` with
     `FollowKind.CURATOR`. **Public playlists** shows the `public_rows` with `FollowKind.PLAYLIST`. A tap on a
     curator opens `Page.Curator`. A tap on a playlist opens `Page.Playlist`. Keep the model order in each section.
   - When the segment shows, `LibraryContent` sends the read that the segment needs: `ReadArtistFacts` with
     `refresh = false` for **Artists**, and `ReadPublicData` for **Playlists**. Use wall time for `unix_secs` and
     the runner clock for `now_ms`.
   - The note of an empty segment stays when the list of the segment is empty.
   - The section letters of `lists.sections` show as headings when the letter is not empty.
   - The Sort menu shows `library_list_sorts(list)` for the list of the segment, and marks the sort at the index of
     the list in `lists.sorts` (Artists 0, Releases 1, Tracks 2, Playlists 3). A selection sends
     `Sort { list, sort }`. The sort leaves `LibraryState` and its saved form. Change the saved form tag to
     `library2`, so that a saved value of the earlier form decodes to the default state.
5. The release page:
   - `PageActions.supported` gets `PageAction.LIBRARY`.
   - The Library header action shows **Add to Library** when `containsFeed(feedGuid)` is false, and is enabled only
     when the page can play. A tap calls `library_add_items(LibraryAddTarget.ReleaseFeed(feedGuid), view)` and
     sends `Add { items }`. When `containsFeed` is true, the action shows **In Library** with a menu that has
     **Remove from Library**. That item sends `RemoveRelease`.
   - Each track row with an item gets a trailing more button (the icon `more_vert`, label **More**). Its menu has
     **Add to Library** when `containsTrack(trackGuid)` is false. It calls
     `library_add_items(LibraryAddTarget.Track(feedGuid, trackGuid), view)` and sends `Add`. It has **Remove from
     Library** when the value is true, and sends `RemoveTrack`. A `LibraryAddError` shows no menu item change and
     no crash.
6. The curator page and the artist publisher page keep the title page of today and get one Follow button below the
   title. The follow is `Follow(FollowKind.CURATOR, feedGuid, name)` or
   `Follow(FollowKind.ARTIST_PUBLISHER, feedGuid, name)` from the `Page`. The button shows **Follow** with the icon
   `add` when `isFollowed` is false, and **Following** with the icon `check` when it is true. A tap sends `Follow`
   or `Unfollow`. The content description is the label, and the state description gives the name.
7. Search: `SearchModel` gets a function `onLibrarySearch: (String) -> Unit` in place of the parameter `library`.
   `change` calls it with the text. `SearchModel` does not call `libraryMatch`, and it does not filter rows.
   `allSections` takes `List<LibrarySearchRow>` from `LibraryView.lists.search`. The Library section stays first
   when it is not empty. A release row opens `Page.Release`. A track row opens `Page.Release` of its feed.
8. New strings: `library_add` = "Add to Library", `library_in` = "In Library", `library_remove` = "Remove from
   Library", `follow` = "Follow", `following` = "Following", `more` = "More". New drawable: `more_vert_default.xml`
   (Material Symbols Outlined `more_vert`, the same form as `add_default.xml`).

These items are not in this task:

- **Downloaded only** and **Private feeds only**. Subsequent steps of the plan move the downloads and the private
  feeds. The Show menu keeps its entries, and they change no rows.
- `SetArtistInputs`, `ReadFollowedFeeds` and `SearchMessage`. The app does not send them in this task.
- A full artist page, label page and curator page. Main session choice, 2026-12-10: this task adds the Follow
  button to the title pages of today. The page content is open in the parity plan.
- The artist name follow (`FollowKind.ARTIST_NAME`). Android has no artist name page.

## Rules For The Delegate

- Write prose and comments in Simplified Technical English: `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- Do not commit. Leave the change in the working tree. The main session reads the diff and commits.
- Do not make an architecture decision. If the design of this file does not work, stop and report.
- Do not add a dependency. Do not change `docs/adr/`.
- Do not copy a Library rule into Kotlin (musicindex ADR 0117 R-CORE-1). No Kotlin file sorts, filters, groups or
  matches the Library rows. The app shows the lists of `LibraryView` in their order.
- If a rule of the model is wrong for Android, stop and report it. Do not add a Kotlin rule to correct it.
- Each shown word comes from `strings.xml` or from the binding. Add only the strings of Goal item 8.
- Run the gate at the end with the in-process Kotlin compiler. It must pass. Give its last lines in the report:
  `env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 1500 scripts/check.sh`.

## Files To Read

- `vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt` after the pin moves: the Kotlin names of
  the Library types.
- `git -C /home/citizen/build/musicindex-lib show 6db8dff:ffi/src/library.rs`: the events, the effects, the view
  and the field comments.
- `git -C /home/citizen/build/musicindex-lib show 6db8dff:ffi/tests/kotlin/library/LibraryCases.kt`: the Kotlin case
  runner of the lib. Use its pattern for the JVM test. Do not change the lib.
- `app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt`, `search/SearchModel.kt`,
  `search/SearchSections.kt`, `search/SavedFilterStore.kt`.
- `app/src/main/java/org/rainbrook/rainbrook/library/LibraryModel.kt`, `ui/LibraryRoot.kt`, `ui/AppFrame.kt`,
  `ui/PageScreen.kt`, `ui/FeedPageScreen.kt`, `ui/SearchRoot.kt`, `ui/SearchRow.kt`, `page/PageActions.kt`,
  `page/PageScreenState.kt`, `navigation/NavState.kt`.
- `app/src/test/java/org/rainbrook/rainbrook/AmountCasesTest.kt`, `search/ListRunnerTest.kt`,
  `library/LibraryModelTest.kt`.
- The iPhone layout only: `~/build/xcode/rainbrook/Rainbrook/BrowserPages.swift` lines 28 to 50 (the Follow button)
  and lines 335 to 365 (the header actions).

## Acceptance Criteria

Mechanical:

1. `LibraryCasesTest` runs the five Library case files of the pinned revision through the binding and passes. It
   uses the pattern of the lib runner `LibraryCases.kt`.
2. A test sends `Load` with the bytes of `iphone-library-current.json` and gets the releases and the tracks of the
   file: the count and the GUIDs of `view().releases` and `view().singleTracks` equal the values in the JSON.
3. `LibraryFilesTest`: a `SaveLibrary` effect through `LibraryBinding.update` writes the bytes of the effect to
   `library.json`, and a `SaveFollows` effect writes `follows.json`. A second write replaces the first. No temporary
   file stays in the folder.
4. No Kotlin file in `app/src/main` calls `sorted`, `sortedBy`, `sortedWith`, `filter`, `groupBy` or `libraryMatch`
   on a `LibraryRelease`, `LibraryTrack`, `LibraryArtistRow`, `LibraryFollowRow` or `LibrarySearchRow` list. The
   one exception is the split of `public_rows` by `follow.kind` for the two Playlists sections. The main session
   examines the diff for this item.
5. `LibraryModelTest`: the menu of each segment gives the sorts of `library_list_sorts`, and `decode` of a saved
   value with the tag `library1` gives the default state.
6. `SearchSectionsTest` (or the existing search tests): a non-empty Library list gives the Library section first.
7. The gate passes.

Visual (the orchestrator examines the screenshots first, then the operator):

1. After an add of one release and one track, **Releases** and **Tracks** show the rows, in light and dark.
2. A tap on Follow on an artist publisher page shows **Following**, and the artist shows in **Artists**.
3. A search for a word of the added release shows **In your Library** first.

## Result

Implemented on 2026-12-10. No commit was made.

The app uses `LibraryModel` at `6db8dff` for the Library lists, sorts, search and page edits.
`LibraryBinding` extends `ListRunner`. `LibraryState`, the Library root, the page actions and Search use the existing components.
The shared catalog filter function serves Search and Library.
The new components are `LibraryFiles` and `LibraryContent`.

The binding script copies two more fixtures that `library-cases.json` needs:
`iphone-library-before-2026-12-07.json` and `iphone-follows.json`.

Validation:

- The gate passed with the in-process Kotlin compiler.
- All 140 JVM tests passed. The shared runner passed 87 Library cases and 23 add cases.
- The five track cases and the current iPhone file compatibility test passed.
- File tests checked effect bytes, replacement writes and temporary file removal.
- Owner tests checked search, saved filters, sorting, membership changes and process pause and resume.
- Follow membership uses the binding, with Unicode normalization.
- The diff has no Kotlin sort, grouping or matching of Library rows.
  The two permitted public row selections use `follow.kind`.
- The task component guard and `git diff --check` passed.

Gate command:

```sh
env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 1500 scripts/check.sh
```

Last gate lines:

```text
BUILD SUCCESSFUL in 3s
52 actionable tasks: 4 executed, 48 up-to-date
Configuration cache entry reused.
==> All checks passed
```

The main session did the emulator walk with the live catalog on a 411 dp emulator.
The walk used the APK of the gate at `6db8dff`.
The screenshots are in
`/home/citizen/build/musicindex-research/check-apks/rainbrook-android-library-shots/`.

- Visual criterion 1: Add to Library on "Disco Swag - The Album" changed the action to In Library.
  The track menu of Bitcoin Swag changed from Add to Library to Remove from Library.
  Releases, Tracks, Artists and Playlists showed the model rows in light and dark themes.
- Visual criterion 2: Follow on the artist publisher page of Digital Pam changed to Following.
  The Artists segment then showed Digital Pam, and `follows.json` had the follow.
- Visual criterion 3: Search for `Disco` showed In your Library first.
- The crash log had no lines.

The operator must still judge the three visual criteria. The agent walk does not close a visual gate.

Open items:

- The artwork of an Artists row was empty in one dark shot and present in the light shot.
  The cause can be the load time. It is not examined.
- The artist publisher page shows only the title and the Follow button.
  The full curator and artist pages stay open in the parity plan.
- The app does not send `SetArtistInputs`, `ReadFollowedFeeds` or `SearchMessage`.
- A 320 dp emulator clips some segment labels. The existing segmented button layout has this limit.

No documentation file moved. No folder was added. `AGENTS.md` stays at the repository root.
The ADR and document link checks passed.

Changed files:

- `AGENTS.md`
- `app/build.gradle.kts`
- `app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt`
- `app/src/main/java/org/rainbrook/rainbrook/library/LibraryFiles.kt`
- `app/src/main/java/org/rainbrook/rainbrook/library/LibraryModel.kt`
- `app/src/main/java/org/rainbrook/rainbrook/page/PageActions.kt`
- `app/src/main/java/org/rainbrook/rainbrook/page/PageScreenState.kt`
- `app/src/main/java/org/rainbrook/rainbrook/search/CatalogFilter.kt`
- `app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt`
- `app/src/main/java/org/rainbrook/rainbrook/search/SearchModel.kt`
- `app/src/main/java/org/rainbrook/rainbrook/search/SearchSections.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/FeedPageScreen.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/LibraryRoot.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/PageScreen.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/SearchRoot.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt`
- `app/src/main/res/drawable/more_vert_default.xml`
- `app/src/main/res/values/strings.xml`
- `app/src/test/java/org/rainbrook/rainbrook/library/LibraryCasesTest.kt`
- `app/src/test/java/org/rainbrook/rainbrook/library/LibraryContentTest.kt`
- `app/src/test/java/org/rainbrook/rainbrook/library/LibraryFilesTest.kt`
- `app/src/test/java/org/rainbrook/rainbrook/library/LibraryModelTest.kt`
- `app/src/test/java/org/rainbrook/rainbrook/page/PageActionsTest.kt`
- `app/src/test/java/org/rainbrook/rainbrook/page/PageScreenStateTest.kt`
- `app/src/test/java/org/rainbrook/rainbrook/search/SearchModelTest.kt`
- `app/src/test/java/org/rainbrook/rainbrook/search/SearchSectionsTest.kt`
- `docs/tasks/library-content-task-001.md`
- `scripts/build-musicindex-ffi.sh`
