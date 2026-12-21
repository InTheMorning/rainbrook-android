# Task node-001: The Node Address Setting

Date: 2026-12-21. Owner: musicindex ADR 0157 (`~/build/musicindex/docs/adr/0157-*.md`, R-NODE-1 to R-NODE-7) and
[ADR 0015](../adr/0015-the-node-address-setting.md). Read the two records first.

## Goal

The app gets one node address setting with an override for each service. musicindex-lib commit `1e3209f` gives the
address check and the service bases. The app has no address check of its own (R-NODE-5 item 1). The pin in
`scripts/build-musicindex-ffi.sh` is at `1e3209f` and the binding is built in `vendor/musicindex-ffi`.

## Files To Read

- `vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt`: `checkNodeAddress` (throws
  `NodeAddressException`), `defaultNode`, `serviceListUrl`, `parseServiceList`, `nodeServices` (throws
  `ServicesException`), `ListResponse` (`Body`, `NotFound`, `Failed`), `Overrides`, `Services`.
- `~/build/musicindex-lib/ffi/src/node.rs` and `~/build/musicindex-lib/node/src/lib.rs` for the meaning.
- `app/src/main/java/org/rainbrook/rainbrook/search/SavedFilterStore.kt` and `SavedFilterEditor.kt`: the pattern of
  a store and an editor.
- `ui/SettingsScreens.kt`, `ui/AppFrame.kt`, `navigation/NavState.kt`: the Settings root rows and the pages.
- `RainbrookApplication.kt`, `library/LibraryContent.kt`, `station/StationsModel.kt`, `station/StationStore.kt`,
  `live/LiveModel.kt`, `search/SearchModel.kt`, `page/FeedPageModel.kt`, `page/ArtistNamePageModel.kt`,
  `boost/AutoBoostModel.kt`: each user of the index base.
- `relay/HttpUrlConnectionTransport.kt` and `search/ListRunner.kt` (`listHttp`): the HTTP transport.

All Kotlin paths are below `app/src/main/java/org/rainbrook/rainbrook/`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Address check and service bases | reuse | /home/citizen/build/musicindex-lib/ffi/src/node.rs | The lib owns the check (R-NODE-5). |
| HTTP transport | reuse | app/src/main/java/org/rainbrook/rainbrook/relay/HttpUrlConnectionTransport.kt | The node requests use `RelayTransport.get`. A test gives a fake `RelayTransport`. |
| Store and editor pattern | reuse | app/src/main/java/org/rainbrook/rainbrook/search/SavedFilterStore.kt | The node store follows the same store interface for SharedPreferences and a map in tests. |
| Settings root rows | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SettingsScreens.kt | The new row "Node". |
| Page list | extend | app/src/main/java/org/rainbrook/rainbrook/navigation/NavState.kt | The new page `Page.Node`, with its saved name. |
| Node settings model | new | app/src/main/java/org/rainbrook/rainbrook/node/NodeSettingsModel.kt | Searched app/src/main/java and musicindex-lib/ffi/src: no model keeps a node address. |
| Node center | new | app/src/main/java/org/rainbrook/rainbrook/node/NodeCenter.kt | Searched app/src/main/java: `NODE_BASE_URL` is a constant, and no holder of a base that can change exists. |

## Rules For The Delegate

- Do not commit. The main session reads the diff, runs the gate and commits.
- Write comments in Simplified Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
- Put big temporary files in `build/`, not in `/tmp`. Remove your temporary files.
- Do not change an ADR, `AGENTS.md` or `docs/README.md`.
- If a step needs a design choice that this file does not give, stop and tell what is missing.

## Work

1. Package `node`. `NodeStore` keeps in the SharedPreferences file `rainbrook`: the node address, the three
   overrides, the last good `Services` (index, image cache, lyrics) and the time of the last good list read (Unix
   seconds). Tests use a map. The default node is `defaultNode()` of the lib. Do not write a host in Kotlin.
2. `NodeCenter` (ADR 0015 R-NODEAPP-1): one object of the process with `services: StateFlow<Services>` and
   `index: String` (the current index base). At start it uses the last good `Services` immediately. With no saved
   `Services`, it uses `nodeServices(node, ListResponse.NotFound, overrides)`.
3. The node read, one suspend function that the model and the start read use, with an injected `RelayTransport` and
   IO dispatcher:
   - GET `serviceListUrl(node)` with accept `application/json`. Status 200 gives `ListResponse.Body`, 404 gives
     `NotFound`, each other status or a transport error gives `Failed`.
   - Call `nodeServices(node, response, overrides)`.
   - Then one GET to `INDEX/v1/node/capabilities` with the new index base. Only status 200 passes.
   - The result is the new `Services` or a cause (step 6).
4. `NodeSettingsModel` (a `ViewModel`) for the page, with the fields node address, index, image cache and lyrics as
   text, a `checking` flag, and a result line. Save:
   - Check the node address and each nonempty override with `checkNodeAddress`. A refusal sends no request.
   - Run the node read (step 3). Only when all steps pass, write the values and the new `Services` and the read time
     to the store, and apply them through `NodeCenter`. Otherwise the kept values do not change, the fields keep the
     text that the person typed, and the line shows the cause.
   - Reset (R-NODE-6 item 3): set the default node, clear each override, write them, and run the same read. When the
     read fails, keep the default node and no override, apply `nodeServices(default, NotFound, no overrides)`, and
     show the cause.
   - The field texts stay through a configuration change.
5. Start read (R-NODE-6 item 4): in `RainbrookApplication.onCreate`, when the last good read is more than 24 hours
   old or absent, run the node read in the background. A good read applies and saves the new `Services` and the time.
   A failed read or a bad list keeps the last good bases. A read less than 24 hours old sends no request.
6. The causes, in a sealed type, and their strings:
   - "The address is not valid: %1$s." with the message of `NodeAddressException` or of `ServicesException`
     (other than its list kind).
   - "The node gave a list that is not valid." for a bad list (`ServicesException` of the list kind, or
     `ServiceListException`).
   - "Rainbrook cannot connect to the node." for a transport error or a list request with a status other than 200
     and 404.
   - "The index answered with status %1$d." for a capabilities answer other than 200. With a transport error on
     that request, use the connect text.
   - After a good Save or Reset, the line shows "Saved.".
7. Apply immediately (ADR 0015 R-NODEAPP-2). Remove `NODE_BASE_URL` and the two literals in `FeedPageModel.kt` and
   `ArtistNamePageModel.kt`. Each user reads `NodeCenter.index` when it makes its binding object or its URL:
   - `AutoBoostModel` reads it at each call.
   - `FeedPageModel`, `ArtistNamePageModel` and `SearchModel` read it at construction. In `AppFrame`, key the
     `SearchModel` on the index base, so a change makes a new one.
   - `StationsModel.shared`: on a change, make a new `StationList` with `store.load(newIndex)` and replace the old
     one, after the store has the current list. The stations and the selected station stay.
   - `LiveModel.shared`: on a change, make a new `LiveTabList(newIndex)` binding and read the tab again. The segment
     stays.
   - `LibraryContent`: on a change, save the follows (as `AppPaused` does), then make a new
     `LibraryModel.withBaseUrl(newIndex)` and send `LibraryEvent.Load` with the bytes of the files, as `init` does.
     The Library, the follows, the playlists and the downloads stay. If a clean rebuild is not possible in the
     current structure, stop and report what blocks it.
8. UI (the labels are agreed with Rainbrook iPhone, use them exactly). Strings in `res/values/strings.xml`.
   - Settings root: the row "Node" after "Saved filter" and before "Diagnostics". Its value is the host of the node
     address (for example "musicindex.org"). It opens `Page.Node`. Add `Page.Node` to `NavState`, with the saved
     name `node`.
   - The page "Node", with the look of the page of the saved filter:
     - Field "Node address", placeholder the text of `defaultNode()`. Footer: "The node gives the addresses of the
       index, the image cache and the lyrics."
     - Section "Overrides" with the fields "Index", "Image cache" and "Lyrics". Each placeholder is the base of the
       current `Services`, or "None" when it has no base. Footer: "Leave a field empty to use the address from the
       node."
     - Button "Save". While the read runs, it shows "Checking…", and the fields and the buttons are disabled.
     - Button "Reset to %1$s" with the host of `defaultNode()`.
     - Below the buttons, one line: "Saved." or the cause in the error color. Use `politeLiveRegion()` for the line
       and `loadingLabel()` for a progress indicator if you show one.
     - Each field uses the URL keyboard, no auto-correct, one line. Test tags start with `node`.
9. The guard (ADR 0015 R-NODEAPP-3). Add a step to `scripts/check.sh` that searches `app/src/main` for
   `api.musicindex.org`, `musicindex.org/art`, `musicindex.org/v1`, `musicindex.org/podcast` and the string
   `"https://musicindex.org"`. A match fails with this message:
   "ADR 0015 R-NODEAPP-3 (musicindex ADR 0157 Check 3): FILE:LINE holds a fixed service host. Read the base from
   NodeCenter, or use defaultNode() of musicindex-lib."
   The links of `about/AboutRows.kt` (`musicindex.org/rainbrook/...`) are not service hosts and stay.

## Tests

`app/src/test/java/org/rainbrook/rainbrook/node/NodeSettingsModelTest.kt` with a fake `RelayTransport` (Check 2):

1. A good list and a 200 capabilities answer keep the new node and its bases.
2. A 404 list gives the node address as the index base and no image cache.
3. A bad list, a transport error and a capabilities answer of 500 each keep the old values and give the cause.
4. An address that is not valid sends no request.
5. Reset gives the default node and removes each override.
6. The start read: a read less than 24 hours old sends no request. An older read that fails keeps the last good bases.
7. An override replaces only its service.

Add a test for the row value of the Settings root if `SettingsScreens` has a pure function for it.

## Acceptance Criteria

Mechanical:

- `scripts/check.sh` passes, with the new tests and the guard.
- The guard fails when `api.musicindex.org` is in a file of `app/src/main` (the main session checks it one time by
  hand, then undoes it).
- `NodeSettingsModelTest` covers each test item above.
- No file of `app/src/main` other than the store reads or writes the node preferences.

Visual (the main session does these on the emulator):

- The row "Node" shows on the Settings root, and its page shows the node address with the overrides below it.
- A failed change shows its cause, and the old value stays.

## Observation

On 2026-12-21, `https://musicindex.org/.well-known/musicindex.json` gives 404. Thus R-NODE-3 makes the index base
`https://musicindex.org` until the website serves the list. On that host, `/v1/live-items?view=now`,
`/v1/search?q=disco`, `/v1/feeds/ID`, `/v1/node/capabilities` and `/podcast/v1/node/capabilities` give 200 with the
same content as `api.musicindex.org`. `/v1/liveitems` and `/socket.io/` give 404 there, but the app takes those
addresses from the feed and the relay event (`PlaybackService.kt`, `event.socketIoPollingUrl`), not from the index
base. Operator choice, 2026-12-21, relayed by the orchestrator: commit as ADR 0157 says.

## Result

- ChatGPT (Sol, medium) wrote the code and the tests. **Save** keeps the address and the three overrides after the
  checks pass, and the app applies the new index base in the same session. The Library keeps its contents, follows,
  playlists and downloads.
- The main session removed an app function that put the path of the base back into each index URL, because URL logic
  belongs in the lib (musicindex ADR 0117 R-CORE-1).
- Open lib defect: `url()` in `musicindex-lib/api/src/url.rs` keeps only the origin of the base. Thus an index base
  with a path, which R-NODE-1 item 3 and R-NODE-2 item 3 permit, loses its path in each index request. The tests use
  bases with no path until the lib keeps the path. The default node has no path, so the default is not affected.
