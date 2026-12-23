# Task batch-track-read-001: Read Page Tracks In Groups

Date: 2026-12-10. Source: the brief `research_notes/performance/batch-track-read-app-brief.md` at musicindex-research
commit `f47acd3`, sections "Rainbrook For Android" and the common sections. musicindex-lib commit `13ae5d4` (api tasks
015 and 016) gives the model. Owners: musicindex ADR 0125 R-API-1 and R-API-3, and musicindex ADR 0117 R-CORE-1.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Effect runner | extend | app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt | It runs the effects of all lists. It sends only GET now. |
| HTTP transport | extend | app/src/main/java/org/rainbrook/rainbrook/relay/HttpUrlConnectionTransport.kt | Its `post` has a fixed content type. |
| Transport interface | extend | app/src/main/java/org/rainbrook/rainbrook/relay/RelayTransport.kt | The content type becomes a parameter. |
| Page model owner | extend | app/src/main/java/org/rainbrook/rainbrook/page/PageModels.kt | It receives the node options. |
| Page model | extend | app/src/main/java/org/rainbrook/rainbrook/page/FeedPageModel.kt | It sends the node options event. |
| Node options | reuse | app/src/main/java/org/rainbrook/rainbrook/search/SearchModel.kt | `SearchModel.options` holds the one read of the app. `LibraryContent` uses it in the same way. |
| Page screen state | extend | app/src/main/java/org/rainbrook/rainbrook/page/PageScreenState.kt | It gets the rule for the loading sign. |

## Goal

1. Pin musicindex-lib `13ae5d4` in `scripts/build-musicindex-ffi.sh`. Add `api/cases/feed-page-cases.json` to
   `case_files`, and the system property `musicindex.feedPageCases` to `app/build.gradle.kts` in the form of the
   other case files. Build the binding.
2. `RelayTransport.post` gets the last parameter `contentType: String = "text/plain;charset=UTF-8"`. The relay calls
   do not change, so the relay keeps its content type.
3. In `search/ListRunner.kt`, add `typealias ListHttp = (url: String, body: String?, abort: Abort) -> HttpResult` and
   `fun listHttp(transport: RelayTransport): ListHttp`. With a null body it does the GET request of now
   (`Accept: application/json`, 15 seconds). With a text it does a POST request with the UTF-8 bytes of the text and
   the content type `application/json`, also with 15 seconds. The three `create()` functions of `SearchModel`,
   `PageModels` and `LibraryContent` use it. Thus they do not have three copies of the lambda.
   `ListRunner`, `SearchModel`, `PageModels`, `FeedPageModel` and `LibraryContent` receive a `ListHttp` with the name
   `http` as the replacement of `get`. `ListRunner` gives `effect.body` to it. The status, `Retry-After`, cancel and
   failure code stays one code path.
4. `LibraryBinding` gives `null` as the body of its `ListEffect.Send`.
5. `PageModels` and `FeedPageModel` receive `options: StateFlow<NodeOptions?>`. `AppFrame` gives
   `searchModel.options`. `FeedPageModel` opens the page at once. It sends `FeedPageEvent.NodeOptions` one time, when
   the first value that is not null is available. When the value is available at the start, the event goes before
   `Open`. `close()` cancels the wait. No page reads the node options from the network.
6. `PageScreenState` gets `fun showsLoading(row: FeedPageRow): Boolean`, which is true when the row is pending and the
   state is not `ListState.Failed`. `FeedPageScreen` uses it for the loading sign of a row. The failure text and the
   rows stay as they are.
7. `FeedPageModel.retry()` does not change. It sends only `Open`.

Main session choice, 2026-12-10, open for the operator: when the read of the node options failed, the app does not
read them again before the next start of the app. The search and the Library have the same behavior now. The pages
then use single requests, as before this task. The brief permits a second read but does not require it.

## Rules For The Delegate

- Write prose and comments in Simplified Technical English: `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- Do not commit. Leave the change in the working tree. The main session reads the diff and commits.
- Do not make an architecture decision. If the design of this file does not work, stop and report.
- Do not copy a group, retry or pause rule into Kotlin. The crate owns them.
- Do not add a dependency. Do not change `docs/adr/`, `AGENTS.md` or a different repository.

## Acceptance Criteria

Mechanical:

1. A1: a test with a local `HttpServer` calls `listHttp(HttpUrlConnectionTransport())`. A text body gives one POST
   request with the same bytes and `Content-Type: application/json`. A null body gives a GET request with
   `Accept: application/json`. The existing relay POST test keeps `text/plain;charset=UTF-8`.
2. A2, A3 and A5: `ListRunnerTest.replayCases` runs each case of `feed-page-cases.json` through `ListRunner` and
   `FeedPageBinding`. It compares the URL and the body of each send effect as JSON, also for the other case files. A
   body that the case does not have must be null. For the feed page, compare this part of each view: the state,
   `can_play`, and the `id`, `title` and `pending` of each row. A separate runner test, with no hand-made clock
   event, shows that status 429 with `Retry-After: 1` sends the same body again after 1 second.
3. A3: a `FeedPageModel` test with `track_batch` true sends the feed request and one POST to `/v1/track-batch`. With
   false, it sends the feed request and one GET request for each track.
4. A4: a `FeedPageModel` test with null options sends the feed request. The options then come before the feed answer,
   and the tracks go in a POST request.
5. A5: a `FeedPageModel` test with a failed group keeps the rows and has the state "failed". `retry()` sends the same
   group and no feed request.
6. A6: a `PageModels` test opens two pages with one options flow. The pages send no request to the node options URL.
   The `SearchModel` test for one read of the options stays.
7. A `PageScreenState` test: a pending row shows the loading sign with `Loading`, and does not with `Failed`.
8. `NodeOptionsCasesTest` compares `track_batch`.
9. A8: the gate passes.

Visual:

1. V2: after a failed group, the loaded rows stay, one failure text is visible and no row shows a loading sign.
2. V1, after the deploy of the stophammer route: a long playlist shows its titles in groups, and the list does not
   move under the finger.

## Checks

```sh
env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 1500 scripts/check.sh
```

Write a section `## Result` at the end of this file, with the test count and the last gate lines.

## Result

The change implements goals 1 through 7. The binding uses musicindex-lib `13ae5d4`.
The change extends the effect runner, HTTP transport, transport interface, page models, and `PageScreenState`.
The three model factories use `listHttp`. The pages use the shared node options.
The change adds no production component or dependency.

The gate passed with 149 tests, no failures, no errors, and no skipped tests.
`ListRunnerTest.replayCases` passed all 53 feed page cases, 21 recent feeds cases, and 13 artist names cases.
The tests compare HTTP bodies as JSON and require null when no body exists.
The timer test repeats the POST body after the one-second `Retry-After` interval.
The model tests cover known options, delayed options, shared options, the `Failed` condition, retry, and cancellation.

The transport test checks UTF-8 JSON bytes and GET headers. The relay POST test keeps its existing content type.

The main session did the V2 check on a 411 dp emulator. A scratch copy of the app used a local test server. The server
gave the live data, the capability `track_batch` and the route `/v1/track-batch`. Its second group had status 503.

- The playlist "Mike's Mix Tape Music Playlist" sent one group of 100 and one group of 63.
- After the failed group, the loaded rows stayed. The page had one failure text and one Try Again button.
  No row had a loading sign, in the light and dark themes.
- Try Again sent only the group of 63 again. The last rows then had their artist and artwork.
- The APK of the gate opened the same playlist from the live node, which does not have the capability. All rows loaded.
- The crash log had no lines.

The screenshots are in `/home/citizen/build/musicindex-research/check-apks/rainbrook-android-batch-shots/`.
The operator must still judge V2.

The operator did the V1 check on an Android phone on 2026-12-10, and it passed. The orchestrator session relayed this
result. The check used the APK of commit `9885ae5` and the live node with stophammer v0.26.0-rc.8, which has
`track_batch`. The playlist was "Mutton, Mead & Music Playlist" with 2,086 items.

Open items:

- The failure text is above the rows. A person who is far down in a long playlist does not see it.

Last gate lines:

```text
BUILD SUCCESSFUL in 4s
52 actionable tasks: 6 executed, 46 up-to-date
Configuration cache entry reused.
==> All checks passed
```

No commit or push ran. The change does not change `.git`.
