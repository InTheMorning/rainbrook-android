# Task release-page-001: The Release Page And The Public Playlist Page

Date: 2026-12-09. Source: the brief `research_notes/client-apps/android-release-page-brief.md` at
musicindex-research commit `2e64bbb`. The operator approved this work on 2026-12-09. musicindex-lib commit `9658b5c`
gives the page model (musicindex ADR 0125 R-VIEW-4).

## Goal

1. Pin musicindex-lib `9658b5c`. The binding then has `FeedPage`, `FeedPageEvent`, `FeedPageView`,
   `FeedPageHeader`, `FeedPageRow`, `FeedPageItem`, `PageSubtitle`, `PageAction` and `FeedPageKind`.
2. A release page and a public playlist page open the `FeedPage` model through `ListRunner`. The page shows the
   header with the glow, then the rows in feed order. All text, rows and actions come from `FeedPageView`
   (musicindex ADR 0117 R-CORE-1, ADR 0125 R-VIEW-4).
3. Play plays the playable rows of the page from the first one. A tap on a row with an item plays the same queue from
   its `queueIndex`. The mini player and the player screen show the track. The station playback does not change.
4. The Support links action opens a menu of `header.fundingLinks`. A tap on a link opens it in the browser.

These items are not in this task:

- The actions `Library`, `Follow`, `AutoBoost` and `More`. Orchestrator choice, 2026-12-09: this task does not show
  them. The Library store, the follows, the wallet and the More menu are necessary for them. `PageActions.supported` is the one
  list of the actions that the app can do. A subsequent task adds each action to it.
- The glow sampling and the glow opacity from contrast (musicindex ADR 0021 R-ART-5, `glow/image-note` and
  `glow/limit-note` of `tokens.json`). This task draws the cover at `glow/safe-opacity`. The grain layer is also
  not in this task. Main session choice, 2026-12-09: the safe opacity is the value that the iPhone uses when it has
  no sample. A subsequent task adds the sampling.
- The Curator page and the Artist page. They keep the empty page of today.

## Rules For The Delegate

- Write prose and comments in Simplified Technical English: `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- Do not commit. Leave the change in the working tree. The main session reads the diff and commits.
- Do not make an architecture decision. If the design of this file does not work, stop and report.
- Do not add a dependency. Do not change `docs/adr/`.
- Do not copy a page rule into Kotlin. The app does not calculate a row, a credit line, a type word, a fallback, an
  action or a queue index. It shows the values of `FeedPageView`.
- Do not copy the logic of `HeaderGlow.swift` or `BrowserContext.swift` of the iPhone app into Kotlin.
- Each shown word comes from `strings.xml` or from the binding. Use the existing `action_play`. Add only the strings
  that this file names.
- Run the gate at the end with the in-process Kotlin compiler. It must pass. Give its last lines in the report:
  `env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 900 scripts/check.sh`.

## Files To Read

- `vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt`: the Kotlin names of the types in Goal
  item 1, `ListState`, `ListEffect`, `RelaySupportLink` and `SearchListRowTarget`.
- `~/build/musicindex-lib/api/src/feed_page.rs` at `9658b5c`: the events, the view and the field comments.
- `~/build/musicindex-lib/api/cases/feed-page-cases.json`: the case `album-and-funding-links` has an album with two
  tracks. Use its bodies in the tests.
- `app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt` and
  `app/src/test/java/org/rainbrook/rainbrook/search/ListRunnerTest.kt`.
- `app/src/main/java/org/rainbrook/rainbrook/search/SearchModel.kt`: the transport, the clock, the dispatchers and
  the lifecycle observer.
- `app/src/main/java/org/rainbrook/rainbrook/navigation/NavState.kt`: `NavResult.closedPages`.
- `app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt`, `ui/PageScreen.kt`, `ui/SearchRow.kt`,
  `ui/TrackArtwork.kt`, `ui/EntityColors.kt`, `ui/SuiteColors.kt`, `ui/MiniPlayer.kt` and `ui/PlayerScreen.kt`.
- `app/src/main/java/org/rainbrook/rainbrook/MainActivity.kt` and `PlaybackService.kt`.
- `app/src/test/java/org/rainbrook/rainbrook/ui/TintContrastTest.kt` and `ui/SuiteColorsTest.kt`.
- The iPhone page, for the layout only: `~/build/xcode/rainbrook/Rainbrook/PageHeaderView.swift`,
  `BrowserPages.swift` (lines 140 to 200 and 300 to 340), `ListControls.swift` (line 190 and after) and
  `TokenColor.swift` (`TintedButtonStyle`).
- `~/build/musicindex-assets/brand/musicindex-mark-shape.svg`.

## Design

### Page model

- `ListRunner.kt`: add `FeedPageBinding(page: FeedPage) : ListBinding<FeedPageEvent, FeedPageView>`. `close()`
  calls `page.close()` (the UniFFI object). `isClosed(event)` is `event == FeedPageEvent.Closed`.
- New `page/FeedPageModel.kt`: one open page. Its constructor takes the kind, the feed GUID, `get`, `clock`, the
  scope and the two dispatchers. It makes a `ListRunner` with `FeedPage("https://api.musicindex.org")` and sends
  `FeedPageEvent.Open(kind, feedGuid)`. `views` is the `StateFlow<FeedPageView>` of the runner. `retry()` sends the
  same `Open` event again. `pause()`, `resume()` and `close()` call the runner. `close()` sends
  `FeedPageEvent.Closed` before `runner.close()`.
- New `page/PageModels.kt`: a `ViewModel` that keeps one `FeedPageModel` for each open `Page.Release` and
  `Page.Playlist`. `model(page)` gives the model and makes it on the first call. `close(pages)` closes and removes
  the models of the closed pages. It observes the lifecycle of `ProcessLifecycleOwner`, as `SearchModel` does, and
  sends `pause()` and `resume()` to each model. A new model pauses when the lifecycle is not STARTED. `onCleared()`
  closes each model.
- `AppFrame.kt`: make `PageModels` with `viewModel(...)`. Each change of `nav` that gives a `NavResult` (back and
  select) gives its `closedPages` to `PageModels.close`. A `Page.Release` or `Page.Playlist` entry shows the new
  page screen. The other pages keep `PageScreen`.

### Screen state

- New `page/PageScreenState.kt`: `data class PageScreenState` and `fun FeedPageView.screenState(): PageScreenState`.
  It copies the header (kind, title, type word, subtitle text, `isFallback`, link, image URL, funding links), the
  rows, `state` and `canPlay`. Its actions are `PageActions.shown(header.actions)`. It adds no text and no rule.
- New `page/PageActions.kt`: `object PageActions { val supported = setOf(PageAction.PLAY,
  PageAction.SUPPORT_LINKS); fun shown(actions: List<PageAction>) }`. `shown` keeps the order of `actions` and
  removes each action that is not in `supported`. Use the enum names of the generated file.
- New `page/PageQueue.kt`: `fun FeedPageView.queue(): List<FeedPageItem>` gives the item of each row that has an
  item, in the order of `queueIndex`. `fun FeedPageView.queueFrom(row: FeedPageRow): PageQueue?` gives
  `PageQueue(items, start = row.queueIndex)`, or null when the row has no item or no `queueIndex`. The Play action
  uses `PageQueue(queue(), 0)` when `canPlay` is true.

### Page screen

New `ui/FeedPageScreen.kt`. It takes the `PageScreenState`, `onBack`, `onRetry`, `onOpen(Page)` and
`onPlay(PageQueue)`. One `LazyColumn` holds the header and the rows. Use the iPhone layout with these values:

- A top app bar with the back button and no title, over the glow, as the iPhone navigation bar.
- The header: a column with 12 dp spacing, 16 dp vertical padding, centered.
  - The art, 160 dp, with the art radius of musicindex ADR 0021 R-ART-4 (6 % of the edge, 10 dp). A playlist and a
    release have square art.
  - A row with the type dot (`EntityColors.dotSize`, in the entity color) and the type word in `labelMedium` bold,
    in `text`. The entity color of a release is `RowDotColor.FEED`, and of a playlist is `RowDotColor.PLAYLIST`.
    Do not show the row when `typeWord` is null.
  - The title in `titleLarge` bold, centered, in `text`.
  - The subtitle in `text-muted`. A subtitle with a link is underlined, has a 48 dp minimum touch height, and calls
    `onOpen(link.page())` with `RowRoute.kt`. A subtitle with `isFallback` true uses the same muted color.
  - The actions in a horizontal row that can scroll, with 10 dp spacing and 16 dp horizontal padding, in the
    order of `actions`. Each button has a 48 dp minimum height.
- The glow, behind the header and the top app bar, 460 dp high:
  - The cover image of the header, blurred with `Modifier.blur(90.dp)`, saturated with a color matrix of 1.7, at
    the alpha of `glow/safe-opacity` (dark .24, light .37). It extends 80 dp to each side, 200 dp above and 40 dp
    below the glow box. Below API 31 `Modifier.blur` has no effect: show no cover there, only the veil.
  - Above the cover, a vertical gradient of `background`: alpha of `glow/veil/top` at 0, alpha of
    `glow/veil/mid` at `glow/veil/mid-stop` %, and alpha 1 at the bottom.
  - With no cover image, no glow art. The veil stays.
  - Put the glow values in a new `ui/PageGlow.kt` object. Add a test that compares each value with
    `tokens.json`, as `SuiteColorsTest` does. Its failure message names the token and `tokens.json` of
    musicindex-assets.
- Play: an accent filled button (`primary` fill, `onPrimary` label) with the `play_arrow_fill1` icon and
  `action_play`. This is the iPhone style. It calls `onPlay(PageQueue(queue(), 0))`.
- Support links: a tinted button (below) with a new `link_default` icon and a new string `support_links` with the
  text "Support links" (musicindex glossary row "Support links"). A tap opens a `DropdownMenu` with one item for
  each funding link: the label as the text. A tap on an item opens the URL with `LocalUriHandler`.
- New `ui/TintedButton.kt`: the tinted button of musicindex ADR 0130 R-ACT-13 and ADR 0131 R-ACT-14. A pill with
  14 dp horizontal and 6 dp vertical padding. The label and the icon are `accent-on-tint`. The fill is
  `accent-tint`. In a glow header (`plate = true`) an opaque pill of `background` is below the fill. Pressed adds
  .03 to the alpha of `accent-tint`. A state does not change the label. Put the color calculation in a pure
  function `TintedButtonLook.fill(dark: Boolean, pressed: Boolean, plate: Boolean, below: Color): Color` that gives
  the composite color below the label, so that a test can reach it. Use the `SuiteColors` values.
- The rows, as the iPhone `ListControls` row: the track number (row index + 1) in `bodySmall` `text-muted`, the art
  (44 dp, `row.imageUrl`), the title in `bodyLarge`, the artist in `bodySmall` (`text-muted`), and the duration in
  `bodySmall` at the end. Format the duration as `m:ss`, or `h:mm:ss` from one hour. A row with `artistIsFallback`
  true shows the artist in `text-muted` as the other rows. Minimum row height 56 dp.
  - A row with `pending` true shows a small `CircularProgressIndicator` (16 dp) at the place of the duration.
  - A row with no `item` and `pending` false shows the title, the artist and the duration in `text-muted` at
    alpha .6, and a tap does nothing (Rainbrook ADR 0037).
  - A tap on a row with an item calls `onPlay(view.queueFrom(row))`.
- Missing art: a new vector drawable `mark_shape.xml` from `musicindex-mark-shape.svg` (viewport 735 × 681, move
  each path by -132, -160). The art box shows it in the entity color at alpha .45
  (`shape/placeholder-entity-color-opacity`), centered in the square (musicindex ADR 0021 R-ART-2). Use it for the
  header art and for the row art. Give it to `TrackArtwork` as the `placeholder`.
- States: when `state` is `Loading` and no rows show, a centered `CircularProgressIndicator`. When `state` is
  `Failed`, the failure text from the binding in `text-muted`, and a text button with a new string `try_again`
  ("Try Again") that calls `onRetry`.

### Player

- `MainActivity.kt`: add `playQueue(queue: PageQueue)`. It makes one `MediaItem` for each item:
  - media ID `"track:" + feedGuid + "/" + trackGuid`;
  - `RequestMetadata` with `mediaUri = audioUrl.toUri()`;
  - `MediaMetadata` with the title, the artist (empty text when null), the artwork URI and the extra
    `PlaybackService.EXTRA_SHOWN_TRACK = true`.

  It calls `setMediaItems(items, queue.start, 0)`, `prepare()` and `play()`. Give `playQueue` to `AppFrame` as a new
  parameter.
- `onMainAction`: when the current item is not a station and the playback does not stop, it calls `prepare()` and
  `play()` on the current queue. It does not start the station.
- `PlaybackService.onAddMediaItems`: an item with no station and with a `requestMetadata.mediaUri` gets that URI
  with `buildUpon().setUri(...)`. It keeps its metadata. A station item does not change.
- `MiniPlayer` and `PlayerScreen` show the track from the metadata, as for a relay track. Do not change them unless
  they show the station name for a track item. If they do, show the track and report the change.

## Files To Change

- `scripts/build-musicindex-ffi.sh`: `lib_revision=9658b5c`. The main session made this change.
- `app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt`
- New: `app/src/main/java/org/rainbrook/rainbrook/page/FeedPageModel.kt`
- New: `app/src/main/java/org/rainbrook/rainbrook/page/PageModels.kt`
- New: `app/src/main/java/org/rainbrook/rainbrook/page/PageScreenState.kt`
- New: `app/src/main/java/org/rainbrook/rainbrook/page/PageActions.kt`
- New: `app/src/main/java/org/rainbrook/rainbrook/page/PageQueue.kt`
- New: `app/src/main/java/org/rainbrook/rainbrook/ui/FeedPageScreen.kt`
- New: `app/src/main/java/org/rainbrook/rainbrook/ui/TintedButton.kt`
- New: `app/src/main/java/org/rainbrook/rainbrook/ui/PageGlow.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt`
- `app/src/main/java/org/rainbrook/rainbrook/MainActivity.kt`
- `app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt`
- `app/src/main/res/values/strings.xml`: `support_links`, `try_again`.
- New: `app/src/main/res/drawable/mark_shape.xml`, `app/src/main/res/drawable/link_default.xml` (the Material
  Symbols "link" icon, 24 dp, as the other `_default` icons).
- New tests in `app/src/test/java/org/rainbrook/rainbrook/page/` and `app/src/test/java/org/rainbrook/rainbrook/ui/`
  for the criteria below.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Page model | reuse | `/home/citizen/build/musicindex-lib/api/src/feed_page.rs` | `FeedPage` through the binding. The app copies no rule. |
| Binding build | extend | `scripts/build-musicindex-ffi.sh` | The pin moves to `9658b5c`. |
| List runner | extend | `app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt` | A new `ListBinding` for `FeedPage`. The runner does not change. |
| Navigation | reuse | `app/src/main/java/org/rainbrook/rainbrook/navigation/NavState.kt` | `Page.Release`, `Page.Playlist` and `NavResult.closedPages` exist. |
| Row target route | reuse | `app/src/main/java/org/rainbrook/rainbrook/search/RowRoute.kt` | The subtitle link has the type `SearchListRowTarget`. |
| Artwork | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/TrackArtwork.kt` | The page gives the mark shape as the `placeholder`. |
| Entity colors | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/EntityColors.kt` | The type dot and the placeholder color. |
| Suite colors | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/SuiteColors.kt` | `accent-tint`, `accent-on-tint`, `background` and the text colors. |
| Player | extend | `app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt` | One Media3 session. A track item gets its URI from the request metadata. |
| Controller | extend | `app/src/main/java/org/rainbrook/rainbrook/MainActivity.kt` | `playQueue` beside `play(station)`. |
| Page models holder | new | `app/src/main/java/org/rainbrook/rainbrook/page/PageModels.kt` | Searched `search/SearchModel.kt`, `ui/AppFrame.kt` and musicindex-lib `ffi/`. No holder keeps one model for each open page. |
| Tinted button | new | `app/src/main/java/org/rainbrook/rainbrook/ui/TintedButton.kt` | Searched `app/src/main` for `accent-tint` and `Tinted`. Only `SuiteColors.kt` names the tokens. |
| Page glow | new | `app/src/main/java/org/rainbrook/rainbrook/ui/PageGlow.kt` | Searched `app/src/main` for `glow`. The app has no glow. |

## Acceptance Criteria

Mechanical:

1. `FeedPageBindingTest` drives `FeedPageBinding` through `ListRunner` with a fake transport. The bodies of
   `album-and-funding-links` give two rows and `canPlay` true. A status 500 answer, or a network failure, for the
   feed request gives `ListState.Failed`. `retry()` sends a new feed request.
2. `PageScreenStateTest`: the screen state takes the rows, the header text, the subtitle and the actions from a
   `FeedPageView`. A test gives a view with a type word, a fallback subtitle and a fallback artist that no Kotlin
   rule can make, and the state shows them as they are.
3. `PageQueueTest`: the queue from a row starts at its `queueIndex`. A row with no item gives no queue. `queue()`
   keeps the order of `queueIndex`.
4. `PageActionsTest`: `shown` removes `LIBRARY`, `FOLLOW`, `AUTO_BOOST` and `MORE`, and keeps the order of the
   other actions.
5. `TintedButtonContrastTest`: the label of the tinted button on its plate gives 4.5:1 or more at rest and pressed,
   in dark and in light, with a red cover (#FF0000) below the plate. It uses `TintedButtonLook.fill`. The failure
   message names musicindex ADR 0131 R-ACT-14 items 1 and 2.
6. `PageGlowTest`: each value of `PageGlow` agrees with `tokens.json`.
7. `scripts/check.sh` exits 0.

Visual (the main session takes the emulator screenshots; the orchestrator and then the operator examine them):

1. A release page and a playlist page, in dark and in light mode, have the layout of the iPhone page.
2. An unresolved track row is gray.
3. Play starts the first track, and the mini player shows it.
4. When the page scrolls, no row or header text shows below the status bar icons.
5. The Support links button of a release with funding links opens a menu of the links.

Main session correction, 2026-12-09: the walk showed the header title below the status bar icons after a scroll.
The correction puts a strip of the page background below the status bar when the list is not at the top.
The walk also showed a hard edge of the glow across the first track row. After the correction, the glow has the height of the header,
and the header clips it.

Open item, orchestrator choice 2026-12-09: Play is a filled accent button with an on-accent label.
The iPhone page has the same button. No ADR owns the token `shape/primary-in-glow-header`, and this task writes no ADR for it.

## Report

Give the list of changed files, the test names, the last lines of the gate and each point where the design of this
file did not work.
