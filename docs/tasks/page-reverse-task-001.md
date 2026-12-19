# Page Reverse Task 001: Reverse Order In ⋯ Of A Page

Owner: musicindex ADR 0142 R-PAGEHEADER-4 item 1 puts Select and Reverse order in ⋯ of a page. musicindex ADR 0054
R-LIST-14 gives the text, the selected look, the pressed state and the accessible name. R-LIST-13 item 7 reverses all
rows. Rainbrook ADR 0048 item 35 shows the reverse from 8 tracks.

Source: a message from the orchestrator session on 2026-12-18. It asks that the app gets Reverse order as the iPhone has it.

The iPhone code: `Rainbrook/BrowserPages.swift` (`menuAction` case `.reverseOrder`, `shownRows`),
`Rainbrook/Core/TrackSection.swift` (`hasReverse`, `indexes`, `reverseName`) and `Rainbrook/PageHeaderView.swift`
(`PageHeaderMenu`, the `Toggle` with the accessible name).

Status: done on 2026-12-18. The visual check by a person is open.

## Files

- Change: `page/PageHeaderText.kt`, `page/PageScreenState.kt`, `ui/PageHeader.kt`, `ui/FeedPageScreen.kt`,
  `ui/PageScreen.kt`, `strings.xml`, `AGENTS.md`, `PageHeaderTextTest.kt` and `PageSelectionUiTest.kt`.

All paths of `app/src/main/java/` start with `org/rainbrook/rainbrook/`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Page menu filter | extend | app/src/main/java/org/rainbrook/rainbrook/page/PageHeaderText.kt | `PageMenu.shown` takes the count of tracks in one fixed order and keeps `REVERSE_ORDER` from 8 tracks. |
| Page menu items | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PageHeader.kt | `PageMenuItems` gets `reversed`, `playlistOrder` and `onReverse`. |
| Track order | new | app/src/main/java/org/rainbrook/rainbrook/page/PageHeaderText.kt | Searched `page/`, `ui/` and the binding on 2026-12-18. The crate gives only the menu item. No code reverses the rows of a page. |
| Page menu of the crate | reuse | vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt | `pageActions` gives `REVERSE_ORDER` for a release, a public playlist and a personal playlist. |

## Design

1. `PageMenu.supported` has `REVERSE_ORDER`. `PageMenu.shown` keeps it when the page has 8 tracks or more
   (`TrackOrder.hasReverse`). The release page, the public playlist page and the private release page give their
   count of rows. The personal playlist page gives no count, so it has no reverse (R-LIST-14 applies only to a list
   that the user does not edit).
2. ⋯ shows **Reverse** after **Select**. In the reversed order, the item shows a check after the text. The item has
   the check box role and the toggle state. Its accessible name is "Reverse, now Track Order" or "Reverse, now Track
   Order, Reversed". A public playlist uses "Playlist Order" (R-LIST-14 item 3).
3. A tap on **Reverse** closes ⋯ and changes the order of all rows (`TrackOrder.indexes`). Each row keeps its number.
   A tap on a row plays from that row in the page order, and the ⋯ actions use the page order, as on the iPhone.
4. The state stays through a configuration change (`rememberSaveable` with the page key). A new page starts in the
   page order.

## Acceptance Criteria

Mechanical:

1. `PageMenu.shown` keeps `REVERSE_ORDER` for a release, a public playlist and a personal playlist from 8 tracks, and
   removes it at 7 tracks and with no count (`PageHeaderTextTest.reverseOrderShowsFromEightTracks`).
2. `TrackOrder.indexes` gives all indexes in the opposite order (`aReverseGivesAllRowsInTheOppositeOrder`).
3. On a public playlist page, ⋯ has no item with the reverse name at 7 rows. At 8 rows, the item has the name and
   the toggle state Off. After a tap, "Song 2" is above "Song 1", and the item has the reversed name and the toggle
   state On (`PageSelectionUiTest.reverseOrderReversesTheRowsAndShowsItsState`). With the rows in the page order in
   `FeedPageScreen`, this test fails.
4. `scripts/check.sh` passes.

Visual (a person):

1. A release page of 8 tracks or more: ⋯ shows **Reverse** after **Select**. After a tap, the last track is at the
   top. ⋯ then shows the check after **Reverse**.

## Open Points

1. The 8-track limit, the reverse sequence and the accessible name are Swift code of the iPhone and Kotlin code here.
   musicindex ADR 0117 R-CORE-1 item 4 puts client logic of the two apps in musicindex-lib. The crate menu can take
   the track count, and the crate can give the order and the name. This point is open for the orchestrator.
2. Operator choice by the main session: the private release page also has the reverse, because the crate gives the
   item for a release and the order of its tracks is fixed. The iPhone private release page uses a different menu
   with no reverse.
