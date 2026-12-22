# Corrections Task 004: Search, The Refresh And The Settings Pages

Owner:

- musicindex ADR 0124 R-PRIVATE-2 item 3
- musicindex ADR 0128 R-QUERY-24
- musicindex ADR 0112 R-QUERY-19 and R-QUERY-20
- musicindex ADR 0026 and ADR 0117 R-CORE-1

Source: a message from the orchestrator session on 2026-12-22, items 9, 13, 19, 20, 23 and 25 of the audit.
A second message of the same day adds design item 8.

Status: complete on 2026-12-22.

## Files

- Read: the owner records in `~/build/musicindex/docs/adr/` and the binding in `~/build/musicindex-lib/ffi/src/` at
  the commit of `scripts/build-musicindex-ffi.sh`. Read `~/build/xcode/rainbrook/Rainbrook/` for the example behavior.
- Change, below `app/src/main/java/org/rainbrook/rainbrook/`: `search/`, `page/`, `library/`, `live/LiveModel.kt`,
  `station/StationsModel.kt`, `ui/SearchRoot.kt`, `ui/LibraryRoot.kt`, `ui/NodeSettingsScreen.kt`,
  `ui/SettingsScreens.kt`, `ui/PlayTimeText.kt` with its callers and `res/values/strings.xml`. Also change
  `AGENTS.md`, `docs/tasks/energy-task-002.md`, `docs/tasks/wallet-task-008.md` and the tests of these files.
- Do not change other files. A different delegate changes the boost sheet, the covers and the player.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Failed list end | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/RecentFeedItems.kt | `BrowseListEnd` shows the error text and **Try again**. |
| Search model | extend | app/src/main/java/org/rainbrook/rainbrook/search/SearchModel.kt | It sends the events of the list. |
| Library content | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | It already refreshes the private feeds at the open. |

## Design

1. **Search has a retry.** Cause of the defect: after a network error, the scope of the lib list stays in `Failed`
   until it gets `LoadMore` or a new `Open`. `ui/SearchRoot.kt` shows only the text. Show the text with **Try
   again**. A tap sends `LoadMore` for each shown scope that is in `Failed`.

   When the network returns while Search
   shows a failure, the model does the same one time.
2. **Pull to refresh.** The Library root has pull to refresh, which reads the private feeds again. The lib keeps the
   limit of one hour (musicindex ADR 0124 R-PRIVATE-2 item 3). Use the pull to refresh component of Material 3. Examine
   `BrowserPages.swift` near line 329 for the lists of the iPhone app that have it, and tell the main session which other
   lists it has. Build only the Library root.
3. **The error of the node page.** Put the error text of `ui/NodeSettingsScreen.kt` above the field and scroll it into
   view, so that the keyboard cannot hide it. Do not change the text.
4. **A long search text.** The text "No results for" has a maximum of three lines and ends with an ellipsis.
5. **A filter that is not valid.** The page **Saved filter** shows the message of the lib for a text that the lib
   does not accept, for example `foo:bar -kind:nonsense`. The row of the Settings root does not show "Off" for a text
   that is not empty and not valid. Find the state in the binding (`catalogFilter`, `FilterState`). If the binding
   gives no message for this text, stop and report it.
6. **Copies of lib code.** `ui/PlayTimeText.kt:9` and `page/PageQueue.kt:11` use the functions of the binding, and
   the copies go away. Delete the unused parameter `initialIndex` of `live/LiveModel.kt` and
   `station/StationsModel.kt`.
7. **Old records.** `AGENTS.md` says that the content of the curator pages and the artist publisher pages is not in
   the app, but `ui/PageScreen.kt` has it. `docs/tasks/energy-task-002.md:69` says that the station close is not
   built, but `StationsModel.kt` has it. `docs/tasks/wallet-task-008.md:188` says that the spent sats are not
   recorded, but `AutoBoostModel.kt` records them. Correct each text to the present state.
8. **The names after `release:` and `host:`.** The field panel shows release titles after `release:` and hosts after
   `host:`, with the same wait, events and row form as after `artist:` (musicindex ADR 0112 R-QUERY-19 and R-QUERY-20).

   Use `ArtistNamesList.releases` and `ArtistNamesList.hosts` of the binding. Open the host list only when
   `NodeOptions.hostList` is true. A release title row states its source in words, as the row of an artist name does.

   Also show the release titles of the Library, if the binding gives them. If it does not, report that. Give the
   saved filter to the release list. The binding ignores it for the host list.

## Acceptance Criteria

Mechanical, each with a unit test or a Robolectric test at the layer that owns the rule:

1. A search that fails shows **Try again**, and a tap gives a new request for the failed scope only.
2. The return of the network gives one new request for a failed search, and no request for a good search.
3. Pull to refresh in the Library sends the refresh event of the private feeds.
4. The error of the node page is before the field in the semantics tree.
5. A search text of 300 characters has a maximum of three lines in the empty result.
6. A filter that is not valid shows the lib message on the page, and the row does not show "Off".
7. No Kotlin copy of the two lib functions remains, and the present tests pass.
8. `release:ab` sends a request to `/v1/feeds/by-name`. `host:ab` sends a request to `/v1/hosts` only with the node
   option. A tap on a row puts its value after the prefix.

Visual: the error of the node page shows with the keyboard open. The main session does this check.
