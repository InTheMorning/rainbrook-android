# Page Downloads Task 002: Download On The Public Playlist Page

Owner: musicindex ADR 0153 R-GROUPDL-1. The crate `pageActions` gives Download and Remove Downloads for
`PageKind.PUBLIC_PLAYLIST`. The app hides Download on that page, because `ui/FeedPageScreen.kt` gives `onDownload`
only for `PageKind.RELEASE`. No ADR item asks for this. The condition is older than ADR 0153 (commit 56d7711).

Source: the orchestrator session, 2026-12-20.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Page Download action | extend | app/src/main/java/org/rainbrook/rainbrook/ui/FeedPageScreen.kt | `onDownload` of `PageMenuItems` gets a case for the public playlist. |
| Row download | reuse | app/src/main/java/org/rainbrook/rainbrook/library/LibraryRowModel.kt | `rowModel.download(LibraryItem)` downloads one item. |
| Page menu test | extend | app/src/test/java/org/rainbrook/rainbrook/ui/PageSelectionUiTest.kt | `publicPlaylistShowsRemoveDownloadsWhenTracksAreUnresolved` tests the public playlist menu. |

## Steps

1. In `ui/FeedPageScreen.kt`, give `onDownload` also when `header?.kind == PageKind.PUBLIC_PLAYLIST` and
   `rowModel != null`. It does not need `feedGuid`. It calls `rowModel.download` with
   `LibraryItem.Track(it.feedGuid, it.trackGuid, it.group)` for each item of `state.queue()`.
   The release case does not change.
2. In `PageSelectionUiTest`, change `publicPlaylistShowsRemoveDownloadsWhenTracksAreUnresolved` (and its name):
   - With an unresolved row, "Download All" and "Remove All Downloads" both show.
   - With all rows resolved and no download, "Download All" shows and "Remove All Downloads" does not show.
   - A tap on "Download All" starts a download job for each track of the page (`downloads.jobs`).
   - After `downloads.finish` of each track, "Download All" does not show and "Remove All Downloads" shows.
   Open the menu again with `openMenu()` after each tap that closes it.

## Acceptance criteria

Mechanical:

1. The changed test proves the four points of step 2.
2. `scripts/check.sh` passes. Do not run it. The main session runs it. Run only `PageSelectionUiTest`.

Visual (a person checks):

1. The ⋯ menu of a public playlist page shows "Download All".

## Rules for the delegate

- Write prose in Simplified Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
- Do not commit. Leave the change in the working tree.
- Use `build/` for temporary files, not `/tmp`.
