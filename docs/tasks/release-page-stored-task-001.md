# Release Page Stored Task 001: A Library Release With No Index Answer

Owners: Rainbrook ADR 0044 §The Library item 4, Rainbrook ADR 0045 item 18, musicindex ADR 0166 R-PAGEHEADER-1 item 3.
Status: done on 2026-12-30. The visual criteria are open for the operator.

## Goal

A public release of the Library has its header, its tracks and its menu when the index gives no answer. The page of a
private release closes after its removal.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Page state | extend | app/src/main/java/org/rainbrook/rainbrook/page/PageScreenState.kt | `releaseState` makes the state from the stored release. |
| Release page | extend | app/src/main/java/org/rainbrook/rainbrook/ui/FeedPageScreen.kt | The stored track list is complete for the download entries. |
| Private release page | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PageScreen.kt | It closes after the removal. |
| Stored track item | reuse | app/src/main/java/org/rainbrook/rainbrook/page/PageQueue.kt | `playItem` gives the item for the player and the queue. |

## Rules

1. The stored release shows only while the page has no header from the index. The index answer replaces it.
2. A withheld page keeps the actions of the binding.
3. `pageActions` gets its play value from the stored tracks. The app has no rule of its own for the menu.
4. The error text and **Try Again** stay.
5. The private page closes one time. It does not close before the Library loads. A private show uses the same page.

## Session choices, open for the operator

1. The page also shows the stored tracks. The defect report named only the menu.
2. The stored release also shows during the first request.

## Not in this task

A page of one track and a show page from Search have no stored state.

## Acceptance criteria, mechanical

1. `PageScreenStateTest` proves the entries of ⋯ with stored tracks and no index answer, for example **Add to Queue**.
2. `PageScreenStateTest` proves that a release with each track blocked cannot play.
3. `PageScreenStateTest` proves that the index answer and a withheld page have priority.
4. `PageSelectionUiTest` proves the menu, the queue items and **Try Again** on the page.
5. `PageSelectionUiTest` proves that the private release page closes one time.
6. The gate passes.

## Acceptance criteria, visual

1. With no network, the page looks the same as the online page, with the error above the tracks.
