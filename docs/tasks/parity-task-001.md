# Parity Task 001: The Show Filter Of The Library And The Playback Row Value

The parity sweep of 2026-12-20 found two defects in this app. This task corrects them.

- (a) The **Show** entries **Downloaded only** and **Private feeds only** of the Library menu do not change the
  rows. `LibraryState.show` is used only in `rememberPageSelection` in `ui/LibraryRoot.kt`. No code filters the rows.
- (b) The **Playback** row of the Settings root shows no value. The iPhone shows "Medium".

## Owners

- (a) Rainbrook ADR 0046 item 13 (`~/build/xcode/rainbrook/docs/adr/0046-*.md`): **Downloaded only** shows each
  release with the state Downloaded or Partly downloaded. **Private feeds only** shows each release of a private
  feed. With no row, the segment shows "No release matches this filter." and **Show All Releases**, which sets
  **All releases**. This app: ADR 0013 R-NAV-13 items 4 and 5 give the **Show** group.
  The iPhone code is `~/build/xcode/rainbrook/Rainbrook/Core/LibraryPresentation.swift`, function `releases`.
- (b) Rainbrook ADR 0048 item 12: each Settings row shows a short value at its end. Playback shows the stream
  quality. This app has one quality, the Medium maximum (this app ADR 0020, `StreamResolver.MEDIUM_MAXIMUM_BANDWIDTH`).
  The iPhone label is "Medium" (`~/build/xcode/rainbrook/Rainbrook/Core/StreamQuality.swift`).

Selection of the Android session, 2026-12-20, open for the operator: **Show** also filters **Tracks** with the same rule for a track.
The rule keeps a downloaded track, or a track of a private feed. Its empty text is "No track matches this filter.".
**Artists** and **Playlists** are not filtered.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Item download state | reuse | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | `itemState(item: LibraryItem)` gives the binding state of a release or a track. |
| Private key test | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt | `keyCoverSource(feedGuid) == CoverSource.PrivateFeed` uses `isPrivateKey` of the binding. |
| Library menu state | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryModel.kt | `LibraryShow` and `LibraryState` get the filter function. |
| Settings row value | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/SettingsScreens.kt | Use the same trailing `Row` with value text and chevron as the Wallet row. |

## Steps

1. In `library/LibraryModel.kt`, add a pure function that filters a list by `LibraryShow`. It takes the rows, a
   state function and a private function, and keeps the sequence of the rows. `AllReleases` keeps all rows.
   `DownloadedOnly` keeps a row with the binding state `DOWNLOADED` or the partly downloaded state (read the enum
   `LibraryItemState` in `vendor/musicindex-ffi` for the names). `PrivateFeedsOnly` keeps a row of a private key.
2. In `ui/LibraryRoot.kt`, apply the function to `rows.releases` and `rows.tracks` with `content.itemState(...)`
   (`LibraryItem.Release(feedGuid, group)` and `LibraryItem.Track(feedGuid, trackGuid, group)`, see the
   constructors in `library/`). Use the filtered lists for the rows, for `selectable` and for `hasRows`. The list
   must recompute when the download state changes: collect the download revision flow that `rememberRowState` uses,
   or an equal flow of `LibraryContent`.
3. When the filter is not `AllReleases` and the filtered list is empty, show the empty text with `politeLiveRegion()`
   and a text button **Show All Releases** that calls `onState(state.choose(MenuEntry.Show(LibraryShow.AllReleases)))`.
   Do not show the usual segment note in that case.
4. In `ui/SettingsScreens.kt`, give the Playback row the value "Medium" (new string `playback_quality_medium`), in the
   same form as the Wallet row value.
5. Add the strings to `app/src/main/res/values/strings.xml`.

## Acceptance criteria

Mechanical:

1. A unit test in `app/src/test/java/org/rainbrook/rainbrook/library/LibraryModelTest.kt` proves the filter for each
   `LibraryShow` value: the kept rows and their sequence, with a downloaded, a partly downloaded, a not downloaded
   and a private row.
2. A Robolectric test proves that the Settings root shows the text "Medium" on the Playback row. Use the harness of
   the existing Settings or semantics tests.
3. `scripts/check.sh` passes. Do not run it; the main session runs it.

Visual (a person checks):

1. Library, Tracks, **Downloaded only** shows only the downloaded tracks.
2. Settings shows "Medium" at the end of the Playback row.

## Rules

- Write comments in Simplified Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
- Do not commit. Do not run the emulator. Do not change files out of this task.
- Put temporary files in `build/`, not in `/tmp`.
- If a step needs a decision that this file does not give, stop and report it.
