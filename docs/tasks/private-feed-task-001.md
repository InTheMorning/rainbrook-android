# Task private-feed-001: Private Feeds In The Library

Date: 2026-12-11. Source: the orchestrator session, parity step 3, work items 2, 3 and 4 (the private feed part). Do
this task after [playlists-001](playlists-task-001.md).

Owners: [ADR 0009](../adr/0009-personal-playlists-and-private-feeds-come-from-the-crate.md) R-PRIVATE-1 and
R-PRIVATE-2. Rainbrook ADR 0045 (`~/build/xcode/rainbrook/docs/adr/0045-a-private-feed-in-the-library.md`). musicindex
ADR 0124. musicindex ADR 0117 R-CORE-1: write no Kotlin rule that the crate owns. musicindex ADR 0121 R-IO-1 and
R-IO-2: the app does the network call, and gives each identifier and the time.

The pin is musicindex-lib `bd7c753` (api task 028). Read `~/build/musicindex-lib/docs/tasks/api-task-028.md`,
sections Result and Review.

The example is the iPhone app at `~/build/xcode/rainbrook/Rainbrook`: `PrivateFeedSheet.swift`,
`URLSessionPrivateFeedHTTP.swift`, `Core/PrivateFeedFetch.swift` (line 28), `LibraryModel.swift` (`addPrivateFeed`
about line 96 and `refreshPrivateFeeds` about line 108), `PrivateReleasePage.swift`, and the private rows in
`LibraryView.swift` (about lines 329 and 360) and `ListControls.swift` (about line 169).

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Library owner | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | It sends the Library events. Add the add and the refresh of a private feed. |
| Library root | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LibraryRoot.kt | The private rows, and the route of a private release. |
| Page screen | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PageScreen.kt | The **Add Private Feed** page gets its form. The private release page gets its content. |
| Navigation pages | extend | app/src/main/java/org/rainbrook/rainbrook/navigation/NavState.kt | Add a page for a private release, with its save and restore. |
| Cover HTTP client | reuse | app/src/main/java/org/rainbrook/rainbrook/cover/CoverNetworkClient.kt | Read it for the OkHttp use. Do not change it. The app has OkHttp through Coil. |
| Private feed HTTP | new | app/src/main/java/org/rainbrook/rainbrook/library/PrivateFeedHttp.kt | Searched app/src/main on 2026-12-11. `HttpUrlConnectionTransport` gives only an Accept header and has no redirect rule. `CoverNetworkClient` is a Coil client for covers. No code sends a GET with given headers and an HTTPS redirect rule. |

## Goal

1. **Add Private Feed** adds a private feed to the Library through the fetch step.
2. The Library shows the private releases and tracks with their private mark. A private release opens a page of its
   stored tracks with no index request.
3. The Library refreshes the private feeds when its root opens.

## Design

### The HTTP client: `library/PrivateFeedHttp.kt`

- One small class with a function `get(request: PrivateFeedRequest): PrivateFeedResponse`. It blocks, so the caller
  runs it on a background thread. Use an `OkHttpClient` with `followRedirects(true)` and a network interceptor that
  throws `IOException` for each request that is not HTTPS. The interceptor sees each redirect hop.
- Send each header of `request.headers`. Do not add a validator header of the app.
- A response gives `PrivateFeedResponse.Http(status.toUShort(), header "ETag", header "Last-Modified", body bytes)`.
  An `IOException` gives `PrivateFeedResponse.NetworkFailed`.
- Give the constructor the client, so that a test can use `okhttp3.mockwebserver` if the project has it, or a fake
  `Interceptor`. Do not add a dependency without a stop and a report.

### The fetch step

- Add: `privateFeedAdd(url, System.currentTimeMillis().toULong())`. `Done` gives its outcome. `Request` gives the
  GET, then `privateFeedFinish(request, response)`.
- When the outcome has a feed, send `LibraryEvent.AddPrivateFeed(feed, outcome.source, releaseId, trackIds)` with a
  new UUID for the release and one new UUID for each item of the feed. Read the item count from the feed value. If
  the binding gives no item count, stop and report.
- When the outcome has an error, give the page `privateFeedAlertTitle()` and `privateFeedErrorText(error)`.
- Refresh: for each item of `LibraryView.privateFeeds`, call `privateFeedRefresh(source, now)`, do the GET if the step
  asks for it, and send `LibraryEvent.ApplyPrivateFeed(feedGuid, outcome, emptyList(), trackIds)`. Give one new UUID
  for each item of a changed feed, as the iPhone does. Run one refresh loop at a time. Drop a result when the
  Library model changed its private feed list in the meantime, as `refreshPrivateFeeds` does. A refresh shows no
  error (Rainbrook ADR 0045 item 19).
- Start the refresh when the Library root opens.

### The pages

- **Add Private Feed** page: the field **Feed URL** with the URL keyboard, and **Add**. **Add** is disabled while
  the trimmed field is empty. During the fetch, **Add** shows a progress indicator and the field is read only. Back
  stops the fetch. A success goes back to the Library. A failure keeps the URL and shows an `AlertDialog` with the
  title and the text of the crate, and **OK**.
- Private release page: a new `Page.PrivateRelease(feedGuid, title)` with its save and restore in `NavState`. It shows
  the stored tracks of the release from the Library view, with **Play**, **Play Next**, **Add to Queue** and
  **Add to Playlist…**. It makes no index request.

### The rows

- A Library release row with a private source shows `privateReleaseRow(release)`: the title, the second line and the
  mark. A Library track row with a private source shows `privateTrackRow(track)`. Show the mark with the style of the
  type word. Catch `LibraryBindingException` and show the row with its stored title.
- The personal playlist page (`ui/PersonalPlaylists.kt`) gives each entry the cover source `PrivateFeed` now. Give
  an entry with an index source the cover source `Index`, with the same source check as the Library rows.
- A tap on a private release opens `Page.PrivateRelease`. Use the source field of the Library row to select the route.
  If the Library row has no source field, stop and report.

## Files

- Read: the files of the Base components table, the Swift files above, and the binding
  `vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt` (search for `privateFeedAdd`,
  `PrivateFeedStep`, `PrivateFeedRequest`, `PrivateFeedResponse`, `AddPrivateFeed`, `ApplyPrivateFeed`,
  `privateReleaseRow` and `LibraryPrivateFeed`).
- Change: the files of the Base components table, `app/src/main/res/values/strings.xml`, and new test files.
- Do not change `AGENTS.md`, `docs/adr/` or `docs/README.md`. The main session changes them.

## Checks

Mechanical:

1. `PrivateFeedHttpTest`: the GET sends each header of the request. A redirect from HTTPS to HTTP gives
   `NetworkFailed`. A 304 gives `Http` with the status 304. The `ETag` and `Last-Modified` headers arrive in the
   response.
2. `PrivateLibraryFileTest`: `iphone-library-private.json` of the vendored cases goes through the Library model
   `Load`, then a change that causes `SaveLibrary`. The private source and the value blocks of the private release
   stay in the JSON value of the saved bytes. Compare with `org.json` values. The playlists task added the copy of
   this fixture. If it is missing, add it as that task did for `iphone-playlists-current.json`.
3. A test of the add with a fake HTTP client: a 200 answer with a feed body from the crate cases gives a private
   release in the Library view. Take the feed body from `~/build/musicindex-lib/api/tests/playlists_private_cases.rs`
   or its case files.
4. `env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 1500 scripts/check.sh` exits 0.

Visual, for a person with an Android phone or the emulator:

1. The **Add Private Feed** page during the fetch, and the alert of a failure.
2. A private release in **Releases**, with the private mark, and its page.

## Rules For The Delegate

- Write prose in Simplified Technical English. Read `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- Read `/home/citizen/.agents/skills/drunk-user-design/SKILL.md` before the screen work.
- Do not commit. Leave the change in the working tree and report it.
- Do not make an architecture decision. If the design does not fit the code, stop and report.
- Write the result below: what changed, the checks and their output, each new shown word, and each difference from
  the iPhone.

## Result

Implemented the private feed page, fetch steps, stored release page, private rows and Library refresh.
No dependency was added. No commit was made.

Extended components:

- `LibraryContent` runs the fetch steps and supplies UUID values and times.
- `ListRunner.dispatch` applies a change on the events dispatcher before its caller continues.
- `LibraryRowModel` sends stored private tracks to the queue. It makes no index HTTP call.
- `LibraryRoot`, `PageScreen`, `AppFrame` and `NavState` show and restore the private pages.
- `SearchRow` shows the crate text and private mark, with the type word style.
- `PersonalPlaylists` selects the cover source from each stored entry.

New component: `PrivateFeedHttp`. It sends the given headers and rejects HTTP in its network interceptor.
Canceling its coroutine also cancels the OkHttp call and a read of the body.
The code reuses OkHttp, the Library binding, saved files, row controls and the playlist picker.

Checks:

- The focused Gradle tests passed: `BUILD SUCCESSFUL`, exit 0.
- The gate command in this task passed: `BUILD SUCCESSFUL`, `==> All checks passed`, exit 0.
- The full unit test report has 240 tests, 0 failures and 0 errors.
- The HTTP tests use fake interceptors. One test supplies an HTTP redirect hop. No HTTP call reaches its server.
- The Library tests check add errors, cancellation, refresh, one refresh loop and a discarded result after removal.
- The file test compares JSON values: the private source and the release and track value blocks.
- Navigation and row tests check the stored page, private mark and cover source.
- The queue test checks that private tracks need no index HTTP call.
- The STE checker found no error in this Result section. The initial task text has checker findings and no change.
- The component guard and `git diff --check` passed with exit 0.
- The person checks in this task remain open. No visual check was run.

Shown words:

- `Feed URL` is the added string resource. Its existing row is in `~/build/musicindex/docs/glossary.md`.
- `Add`, `OK` and the existing page and queue actions reuse app or Android resources.
- The crate supplies the private mark, row text, alert title and feed error text.
- No new feed or value term was introduced.

Differences from the iPhone:

- Android uses an **Add Private Feed** page in its saved navigation stack. The iPhone uses a sheet.
- Android makes the URL field read only during a fetch, as this task requires.
- The private release page uses the existing Android title bar, Play button, rows and menus.
- This task adds no selection bar, download controls or **Copy RSS URL** control from the iPhone page.
- Android supplies no downloaded track keys to a refresh, because this app has no downloads.

The source fixture existed before this task. Its vendored copy and Gradle test input needed no change.
`AGENTS.md`, the ADRs and `docs/README.md` have no change.
