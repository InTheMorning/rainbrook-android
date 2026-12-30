# Release Page Menu Task 001: The State Icon Shows, And The Menu Acts

Owners: musicindex ADR 0126 R-LIBRARY-7, ADR 0166 R-PAGEHEADER-1 item 3, ADR 0174 R-NOTICE-8 item 5, ADR 0154
R-SLIDEICON-1.
Status: done on 2026-12-30. The visual criteria are open for the operator.

## Goal

The state icon of a public release page only shows the state. ⋯ of the page has each Library action and each download
action.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Page menu | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PageHeader.kt | It gets Add to Library, Stop Downloads and Remove from Library. |
| State symbol | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/PageHeader.kt | The icon draws the same symbol and the same count. |
| Pill of a reason | extend | app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt | `PushNotice.ReleaseState` uses the time and the position of `PushNotice.Blocked`. |
| Stop of a download | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | `stopDownloads` stops a list of tracks. |

## Rules

1. The page gives `PageLibrary` to `pageActions`. The binding selects the entries, their positions and the word of Stop
   Downloads.
2. A tap on the icon shows `releaseStateText` with `MoreSign.VERTICAL`, the sign of the menu button on Android.
   TalkBack reads the `spoken` text of the pill.
3. A pending undo stays, and its pill comes back after 3 seconds.
4. The menu of the icon is not in the app now. Only the private release page keeps its button with a menu.
5. Remove from Library shows its undo pill and has the symbol of a public removal.
6. In the state Downloading, the ring of the icon has no square. The row icons keep the square.
7. The count is inside the 48 dp of the icon, so the action row has one height in each state (musicindex ADR 0166
   R-PAGEHEADER-3 item 4). The private release page has the same layout on its round button, and its ring keeps the
   square because the button keeps its action (musicindex ADR 0126 R-LIBRARY-7 item 1).

## Session choices, open for the operator

1. The saved show page of the Library (`LibraryShowScreen`) has the same icon and the same entries.
2. The glyph of Stop Downloads is the filled Material Symbol `stop`.
3. While the app adds the release, the page shows the progress indicator, and ⋯ does not have Add to Library.
4. The icon has no round button shape (musicindex ADR 0126 open point 5).

## Acceptance criteria, mechanical

1. `PageSelectionUiTest` proves that a tap on the icon gives only the text, in each of the seven states.
2. `PageSelectionUiTest` proves that a tap on the page changes no Library entry and no download, and that a pending undo
   comes back.
3. `PageSelectionUiTest` proves the three entries of ⋯ and the undo of Remove from Library.
4. `PageMenuGlyphTest` proves the glyph of each entry.
5. `ReleaseStateControlTest` proves one height of the action row in each state, at the font scales 1 and 2. It examines
   the public and the private release page. It also proves that the ring of the icon has no square.
6. The gate passes.

## Acceptance criteria, visual

1. The icon does not look like a button in the light and the dark appearance.
2. At a font scale of 2, no word of the menu or of the pill is cut off.
