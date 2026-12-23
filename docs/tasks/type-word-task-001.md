# Task type-word-001: The Type Word On The Browse Rows

Date: 2026-12-20. Source: the orchestrator session. Operator defect of 2026-12-20 on Rainbrook for iPhone: the
browse release tiles showed the type dot with no word such as "Album". Owners: musicindex ADR 0122 R-CLIENT-2 and
musicindex ADR 0080 R-WORD-1.

musicindex-lib `e09ac39` adds `RecentFeedRow.type_word` (Kotlin `typeWord`, default null). A release row gets its
type word, for example "Album". A podcast row gets "Show". A musicL row or a publisher row gets null.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Entity row | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt | `EntityRow` shows the dot, the type word and the credit line, as on the Library rows. |
| Browse row | extend | app/src/main/java/org/rainbrook/rainbrook/ui/RecentFeedItems.kt | `RecentFeedRowContent` gives `row.typeWord` to `EntityRow`. |
| Page request | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/RecentFeedItems.kt | `NeedAtEnd` asks for a page only near the end of the list. |

## Design

The app shows the word that the crate gives. It makes no word with app rules. Each list that uses `recentFeedRows`
gets the word. These lists are the Releases and Podcasts browse tabs, the release list of an artist name page and
the new releases of the Live tab. Each text shows one time: the title, the type word and the credit line.

The Android browse lists are `LazyColumn` lists with one row for each feed. They have no tile grid. `NeedAtEnd` asks
for a page while the last visible row is less than `NEAR_ITEMS` (20) rows from the end. With the lib page of 10 rows,
a list with no scroll stops when it has 20 rows below the screen. It does not load each page, as the iPhone grid did
before Rainbrook `03cb4c4`.

## Acceptance Criteria

Mechanical:

1. The recent feeds binding gives `type_word` for each case row of `api/cases/recent-feeds-cases.json`. Test:
   `ListRunnerTest.recentFeedsCasesRunThroughTheTransport`. Without the field in the replay, the test fails.
2. A browse list with 10 pages and no scroll does not load all pages, and it stops with `NEAR_ITEMS` rows below the
   screen. A scroll to the end loads the next page. Test: `BrowsePagingTest.pagesStopWithNoScrollAndContinueAtTheEnd`.
   With a request for each page, the test fails.

Visual:

1. The Releases browse tab shows the type word, for example "Album", after the dot of each release row.
2. The Podcasts browse tab shows "Show" after the dot of each row.
