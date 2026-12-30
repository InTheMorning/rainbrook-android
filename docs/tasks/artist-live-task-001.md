# Artist Live Task 001: The Live Section Of An Artist Page

Owners: Rainbrook ADR 0058 item 34 and ADR 0057 §The pages item 1. The iPhone app is the reference (`LiveItemsSection`
in `Rainbrook/LiveView.swift`).
Status: done on 2026-12-30. The visual criteria are open for the operator.

## Goal

The page of a followed artist shows the live items of that artist above the releases.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Row selection | reuse | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | `LibraryModel.liveRows` of the binding selects the rows. |
| Live row | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LiveRoot.kt | `LiveItemLabel` gets the start inset of the page rows. |
| Section heading | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/ReleaseSections.kt | `ReleaseSectionHeading` draws the title. |
| Early covers | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/EarlyCovers.kt | The live rows come before the release rows. |

## Rules

1. The section shows only on an artist page and on a name-only artist page. A curator page and a withheld page do not
   have it.
2. The app calls the binding again after each Library change and after each new view of the Live tab.
3. The page reads the live items of the follows while it shows, also when the listener did not open **My Stations**
   before. `LiveModel.artistPages` is a second `LiveModel` that stays on that segment, because the crate reads these
   items only for the selected segment. The Live tab keeps its own segment.
4. With no row, the heading does not show.
5. A tap plays the row. A row that cannot play opens its release page or its show page. The row has no bell and no
   **Add**.
6. The section comes after the actions and the filter note. On the artist page, it also comes after the progress and the
   error line. The name-only artist page keeps its progress and its error line at the end of the list.
7. The heading is **Live**, in French **Direct**, from the string of the Live tab.

## Session choice, open for the operator

The rows have no card, because the release rows of the page have no card.

## Acceptance criteria, mechanical

1. `ArtistLiveSectionTest` proves on the two pages that only the live items of the follow show, between the header and
   the first release section.
2. `ArtistLiveSectionTest` proves that a tap plays a live row, and that a tap on an upcoming row opens its page.
3. `ArtistLiveSectionTest` proves that a new view of the Live tab changes the section.
4. `ArtistLiveSectionTest` proves that an artist page gives the live row with no earlier open of **My Stations**.
5. `LiveModelTest` proves that the read stops after the last page closes.

The case file `live-row-cases.json` of musicindex-lib checks the row selection through the Kotlin binding.

## Acceptance criteria, visual

1. The covers of the live rows and of the release rows are on one vertical line.
2. The section agrees with the iPhone page.
