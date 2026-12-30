# Curator Page Task 001: The Artwork, The Heading And The Claim Note

Owners: Rainbrook ADR 0058 items 31 and 34, musicindex ADR 0166 R-PAGEHEADER-3 item 5 and musicindex ADR 0169
R-SINGLES-5 item 7. The iPhone app is the reference (`Rainbrook/BrowserPages.swift` and
`Rainbrook/PageHeaderView.swift`).

## Goal

The curator page and the artist page of the app agree with the pages of the iPhone app, for the parts that the binding
gives now.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Publisher page | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/PageScreen.kt` | It draws the artist page and the curator page |
| Section heading | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/ReleaseSections.kt` | It takes a title and an optional count |
| Action row | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/PageHeader.kt` | A row with no Play has its button in the center |
| Note text | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/SearchRoot.kt` | `FilterNoteRow` draws a muted note |

## Rules

1. The header artwork of a curator page is round (ADR 0058 item 31).
2. A curator page with playlists has the heading **Playlists** above them (ADR 0058 item 34).
3. Below the rows of **Claims**, an artist page and a curator page show the help text of `linkStateView` for a claim.
   The iPhone app shows the same text.
4. A page with no Play and no Shuffle has **Follow** in the center of the action row, as on the iPhone.

## Acceptance criteria

Mechanical:

1. `EntityArtworkUiTest` finds **Playlists**, the playlists, **Claims**, the claims and the note in this sequence.
2. `PageActionRowTest` finds the button of a row with no Play in the center.

Visual:

1. The artwork of a curator page is round, and the page agrees with the iPhone page.

## Not in this task

The **Live** section of an artist page (ADR 0058 item 34) needs a function of musicindex-lib. The iPhone app selects
these rows in Swift (`FollowsModel.liveRows(for:)`). Musicindex ADR 0117 R-CORE-1 does not permit a copy in Kotlin.
