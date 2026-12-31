# Lib Pin Task 002: Read The Node Options With The Crate Model

Owners: musicindex ADR 0125 R-API-4 and R-VIEW-3 item 3, musicindex ADR 0117 R-CORE-6.
Status: done, 2026-12-31. Sender: the orchestrator session.

## Goal

The app uses musicindex-lib `ced05c62f459c24ec92e377bc9ab90a9935698b7`. One `NodeOptionsRead` of the crate reads the options
of each node for the full app. A failed read of the options shows the error with **Try Again**. It does not look like a node
that has no capability.

## Files to read

- `/home/citizen/.agents/skills/asd-ste100/SKILL.md`, for each comment and text
- `/home/citizen/build/musicindex/docs/adr/0125-a-shared-subject-with-a-state-gives-a-view-model.md`, R-API-4
- In `/home/citizen/build/musicindex-lib`, read only: the `NodeOptionsRead` source below `ffi/src` and `api/src`, and
  `ffi/tests/kotlin/api/ApiCases.kt`
- Below `app/src/main/java/org/rainbrook/rainbrook/`: `search/ListRunner.kt`, `search/SearchModel.kt`,
  `search/ArtistBrowseModel.kt`, `boost/EpisodePlaySongs.kt`, `boost/AutoBoostModel.kt`, `player/PlaybackCenter.kt`,
  `page/ArtistNamePageModel.kt`, `page/FeedPageModel.kt`, `page/TrackInformationModel.kt`, `live/LiveModel.kt`,
  `library/LibraryContent.kt`, `RainbrookApplication.kt`, `node/NodeCenter.kt`, `ui/AppFrame.kt`, `ui/SearchRoot.kt`,
  `ui/BrowseTabs.kt`, `ui/RecentFeedItems.kt`, `ui/ArtistNameScreen.kt`, `ui/LiveRoot.kt`

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Effect runner | extend | app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt | It runs each `ListEffect`. It gets a `NodeOptionsBinding`. |
| Index request | reuse | app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt | `listHttp` has the 15 s limit. |
| Error row | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/RecentFeedItems.kt | `ListFailure` and `BrowseListEnd` show the text and **Try Again**. |
| Node bases | reuse | app/src/main/java/org/rainbrook/rainbrook/node/NodeCenter.kt | It gives the present index base. |
| Options of the node | new | app/src/main/java/org/rainbrook/rainbrook/search/NodeOptionsModel.kt | Searched `search/`, `node/`, `page/`, `boost/` and `live/`. Each has its own read or only takes the options. |

## Design

1. **Pin.** Set `lib_revision` in `scripts/build-musicindex-ffi.sh`. Do not change `AGENTS.md` or an ADR. The main session does that.
   Give the second value to each `ListState.Failed` and `StationState.Failed` that a test makes. Copy no lib file by hand:
   use the paths that the build script and the case tests already use.
2. **The model.** `NodeOptionsModel` holds one `ListRunner` on `NodeOptionsRead(base)`. It gives `views`, `options:
   StateFlow<NodeOptions?>` (the known options), `open()` for the start and **Try Again**, `refresh()`, `pause()`, `resume()`
   and `close()`. Add `refresh()` only if a caller exists.
   One owner in `RainbrookApplication` makes a new model at a change of `node.services.index`, closes the old one and opens the new
   one. It gives the present model and its base as a `StateFlow`. A late answer of the old node changes nothing. An observer of the process
   lifecycle pauses at `ON_STOP` and resumes at `ON_START`. The model does not start paused, because the playback service
   can start the process with no screen.
3. **Delete the two reads** of `SearchModel.kt` and `EpisodePlaySongs.kt`, their `Abort` objects, `libraryOptions` and its collector in
   `AppFrame.kt`. `SearchModel`, the page models, `LiveModel`, `LibraryContent` and `AutoBoostModel` use the owner of item 2.
   A model of one index must use the options of that same index. `NodeCenter.kt` keeps its own read.
4. **Search and the browse tabs.** The lists open when the options are `Known`, as now. While the options load, show the
   progress indicator with `loadingLabel()`. In `Failed` with no known options, show `ListFailure` with the text of the state and
   **Try Again** (`open()`) in place of the index rows. The Library rows of a search stay. When the options become `Known`, also
   after "app resumed", the lists open with no tap. A waiting query then runs. Never open them with default options.
5. **The name-only artist page.** "musicindex is not available" with no **Try Again** shows only for `Known` with no
   `artistNewest`. In `Failed`, show the error with **Try Again**, which sends `open()`. A failed read of the list itself keeps its own
   **Try Again**.
6. **Live.** With no known options, each segment shows the loading state or the error with **Try Again** in place of the live
   rows and the text for no live items. The station list of **My Stations** stays. Do not send a live read with no filter fields.
7. **Library.** Stored items show with no options, as now. The index reads wait for `Known`.
8. **Feed pages and track information.** They open with the defaults and get `NodeOptions` when the options are known, as now.
9. **Episode songs.** Auto-boost and the shown song operate in the background (Rainbrook ADR 0047). Thus the songs do not wait
   for options that cannot come. Open them when the options are `Known`, when the read is `Failed`, or when the process is not
   started and the options are not known. Without known options, use the default options. Send `NodeOptions` when they become known
   later. Do not send `AppPaused` to the songs. Send `AppResumed` at `ON_START`, so a failed transport read goes out again.
   Write this exception in one comment.
10. **`NetworkFailed`.** `ListRunner` sends it only for a read with no HTTP status, and not for a read that the app cancels. Confirm it, and
    add a test if none exists. Do the same for the station list and each other binding.
11. **Pause and resume.** Each open crate model that reads the index gets `AppPaused` and `AppResumed`. Make a table of each `ListRunner` in the
    app with the caller of its pause and resume, and give the table in your report. Correct a model that has no caller, except as item 9 says.
    `StationListBinding` maps the two to `Close` and `Open`. Examine if the crate now has the two events for it, and use them if it has.
12. **App repeats.** Find each place where the app itself sends an index read again after a failure. Report each location. Do not change
    `retryWhenNetworkReturns` or the name request of `updateNames`: the main session decides them. Remove each other automatic repeat.

Do not add a text. Do not change the Library first segment. That is the subsequent task.

## Mechanical criteria

Unit tests prove each one. A failure message names musicindex ADR 0125 R-API-4.

1. A transport error gives one more options request. A second one gives `Failed` with `Transport`.
2. A status 500 gives `Failed` with `Answer` and no second request. `open()` then sends one request, and a good answer opens the lists.
3. In `Failed`, `ArtistNamePageModel` does not give "not supported". In `Known` with no capability, it does.
4. `SearchModel`, a page model and an episode play together cause one options request.
5. After a node change, a late answer of the old node changes nothing.
6. While the model is paused, no second request goes out. It goes out at the resume.
7. An episode that starts with no started process and no options opens its songs with the defaults. The options, when known, arrive.
8. A canceled request gives no `NetworkFailed`.
9. The Live view gives the options error, not an empty segment.
10. The case tests of the pin pass, and `grep -rn "nodeOptionsUrl" app/src/main` finds nothing except `NodeCenter.kt`, if it uses the function.

Delete a test that asserts a removed rule. Do not make a different test weaker.

## Visual criteria

1. With a failed options read, Browse, a search, Live and a name-only artist page show the error with **Try Again**.
2. After a good answer, **Try Again** opens the content.

## Working rules

- Do not commit, stage or push. The main session does the last review and the commit.
- `/tmp` is a RAM disk. Put each file of more than 100 MB in `build/`. Delete your temporary files. Stop each Gradle daemon that you started.
- One Gradle build at a time. Run focused tests, not the full gate, with:
  `env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --offline testDebugUnitTest --tests 'NAME'`
  Run `scripts/build-musicindex-ffi.sh` first for the new pin.
- Report the changed files, the table of item 11, the locations of item 12, each test command with its result, and each open point.
