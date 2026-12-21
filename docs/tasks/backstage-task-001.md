# Task backstage-001: The Backstage Browse Tab And Search Scope

Date: 2026-12-21. Owner: musicindex ADR 0158 R-AGREED-2 and R-AGREED-3 items 6 and 7
(`~/build/musicindex/docs/adr/0158-an-agreed-rel-word-is-a-role.md`). Musicindex ADR 0157 R-NODE-1 item 3 owns
the index address with a path. The orchestrator session sent the task on 2026-12-21. Read R-AGREED-2 and R-AGREED-3 first.

## Goal

The Browse tabs are "Releases", "Artists", "Tracks", "Podcasts" and "Backstage", in this sequence. The search scopes
are "All", "Releases", "Tracks", "Artists", "Backstage" and "Podcasts", in this sequence. "Backstage" replaces
"Labels". Rainbrook on iOS shows the same tabs and scopes.

The lib owns the membership, the tab sequence, the titles, the role label and the dot. The app has no Kotlin copy of
these rules.

## Files To Read

- `~/build/musicindex-lib/docs/tasks/api-task-075.md`: the lib side of the tabs, the scope and the browse list.
- `~/build/musicindex-lib/docs/tasks/publisher-task-007.md`: the label and the dot, with `RowDotColor.Neutral`.
- `git -C ~/build/musicindex-lib diff 1e3209f 1350e0f -- ffi/src`: each binding change of the new pin.
  It also has `Service::Relay` and the `relay` fields of `Overrides` and `Services` (lib commit `9f5c964`).
- `scripts/build-musicindex-ffi.sh`: the pin line.
- Below `app/src/main/java/org/rainbrook/rainbrook/`: `search/BrowseTab.kt`, `search/SearchModel.kt`,
  `search/ArtistBrowseModel.kt`, `search/ListRunner.kt`, `ui/BrowseTabs.kt`, `ui/SearchRoot.kt`, `ui/EntityColors.kt`,
  `ui/SearchRow.kt`, `ui/LinkMarker.kt`, `node/NodeStore.kt`, `node/NodeCenter.kt`, `node/NodeSettingsModel.kt`.
- `app/src/test/java/org/rainbrook/rainbrook/search/SearchModelTest.kt`, `ui/SearchPodcastUiTest.kt`,
  `node/NodeSettingsModelTest.kt`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Browse tab sequence and titles | reuse | /home/citizen/build/musicindex-lib/ffi/src/api.rs | `browseTabs()` and `browseTabTitle()` of the binding replace the Kotlin enum and the string resources. |
| Search scope titles | reuse | /home/citizen/build/musicindex-lib/ffi/src/api.rs | `searchScopeTitle()` gives each scope title. |
| Backstage browse list | reuse | /home/citizen/build/musicindex-lib/ffi/src/api.rs | `ArtistBrowseList.backstage()` gives the list. |
| Artist browse model | extend | app/src/main/java/org/rainbrook/rainbrook/search/ArtistBrowseModel.kt | The same model runs the Artists list and the Backstage list. |
| Browse tab view | extend | app/src/main/java/org/rainbrook/rainbrook/ui/BrowseTabs.kt | The Backstage tab uses the rows of the Artists tab. |
| Dot colors | extend | app/src/main/java/org/rainbrook/rainbrook/ui/EntityColors.kt | The neutral dot. |
| Node store | extend | app/src/main/java/org/rainbrook/rainbrook/node/NodeStore.kt | The `relay` fields of the new pin. |

## Rules For The Delegate

- Do not commit. The main session reads the diff, runs the gate and commits.
- Write comments in Simplified Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
- Put large temporary files in `build/`, not in `/tmp`. `/tmp` is a RAM disk. Remove your temporary files.
  Stop each Gradle daemon that you start.
- Do not change an ADR, `AGENTS.md` or `docs/README.md`.
- Do not write a second copy of a lib rule: the membership of Backstage, the tab sequence, a title, a role label or
  a dot color choice.
- If a step needs a design choice that this file does not give, stop and tell what is missing.

## Work

1. Set the pin in `scripts/build-musicindex-ffi.sh` to `1350e0febd6e0af0d9e0e93baee2c6b8af83a19e`. Run the script,
   so that `vendor/musicindex-ffi` holds the new binding.
2. The browse tabs. Delete the Kotlin `enum class BrowseTab` and use the binding `BrowseTab`. `browseTabs(options)`
   filters `browseTabs()` of the binding: Tracks shows only when `options?.recentTracks == true`. Podcasts and
   Backstage show from the first view. Keep `shownBrowseTab`. The tab label is `browseTabTitle(tab)`.
3. The Backstage tab. `SearchModel` keeps a second `ArtistBrowseModel` made with `ArtistBrowseList.backstage(base,
   artistNewest)`, with the same filter, node options and lifecycle as the Artists model. The tab opens its list at
   the first select, as Artists does. `BrowseTabs.kt` shows the same rows, letter rail and states for Backstage as for
   Artists, with its own `LazyListState`. Extend `ArtistBrowseModel` for the constructor. Do not copy it.
4. `ArtistBrowseRow.linkState` is now optional. Give the optional value to `EntityRow`, as `SearchRow.kt` does for
   a search row.
5. The search scopes. `SearchListScope.LABELS` is now `BACKSTAGE`. The scope label is `searchScopeTitle(scope)`.
   "All" keeps its string resource. Delete each string resource that no code uses after this change.
6. The neutral dot. `RowDotColor.NEUTRAL` has the muted text color of the theme, `onSurfaceVariant`
   (R-AGREED-2 item 3). It is not a new hue. Give it at each place that turns a `RowDotColor` into a color.
7. The node fields. `NodeStore` keeps the `relay` base of the `Services` that it stores, and reads an old stored
   value with no relay as the lib default. `Overrides.relay` is `null`. Add no relay field to the node screen.
   The use of the relay base is a separate task.
8. Tests:
   - `SearchModelTest` or a new focused test: the shown tabs are Releases, Artists, Podcasts, Backstage with no
     recent tracks, and Releases, Artists, Tracks, Podcasts, Backstage with recent tracks.
   - A test that selects Backstage and checks that its first request reads `/v1/artist-names` with
     `include=link_facts`, through the fake HTTP of the existing tests.
   - A test with the index base `https://example.org/mi`: each request URL of the search list, the recent feeds list,
     the artist browse list and the Backstage list starts with `https://example.org/mi/v1/` (lib `02dcc4a`,
     ADR 0157 R-NODE-1 item 3). Use the base injection of the existing tests.
   - `SearchPodcastUiTest`: "Backstage" in place of "Labels".
   - `NodeSettingsModelTest`: a stored `Services` with no relay reads with no error.

## Acceptance Criteria

Mechanical:

1. `browseTabs(options)` gives the two sequences of Work item 8. A unit test proves it.
2. The Backstage tab reads `/v1/artist-names` with `include=link_facts` through `ArtistBrowseList.backstage`.
   A unit test proves it.
3. With the base `https://example.org/mi`, each request URL keeps the path `/mi`. A unit test proves it.
4. No Kotlin file has `LABELS`, `scope_labels` or a Kotlin `enum class BrowseTab`. `grep` proves it.
5. `scripts/check.sh` passes.

Visual, for the main session:

1. The Browse tabs show "Releases", "Artists", "Tracks", "Podcasts", "Backstage".
2. The search scopes show "All", "Releases", "Tracks", "Artists", "Backstage", "Podcasts".

## Checks

- `scripts/check.sh`. Read the tail of its log for the result.
