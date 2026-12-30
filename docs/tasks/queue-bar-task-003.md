# Queue Bar Task 003: A Gray Queue Tool Tells Its Reason

- Status: done, 2026-12-29. The visual criteria are open for a person.
- Date: 2026-12-29
- Owner of the gray tool: musicindex ADR 0148 R-UICHECK-8 and R-UICHECK-9
- Owner of the form: musicindex ADR 0174 R-NOTICE-8
- Owner of the texts and the album rule: musicindex ADR 0171 R-QUEUELOOK-3 items 11 to 13
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

A gray tool of the queue bar stays gray, accepts the tap and shows its reason. The binding gives the reason.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Queue bar | extend | app/src/main/java/org/rainbrook/rainbrook/ui/UpNextSheet.kt | `QueueToolBar` and `QueueTool` draw the three tools. |
| Message pill | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/UndoPill.kt | `MessagePill` has the form and the announcement of R-NOTICE-8 item 2. |
| Library calls | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | It calls `randomAlbum` and `queueMore` of the binding. |
| Album read | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryRowModel.kt | `addMoreFrom` reads the album and adds the tracks. |

## The new binding

The pin of `scripts/build-musicindex-ffi.sh` changes from `f342652` to `3e4b694`.

- `LibraryModel.randomAlbum` gives `RandomAlbum`: `Available(release)` or `NotAvailable(reason)`.
- `LibraryModel.queueMore` gives `QueueMore`: `Album(album, artistRelease)`, `Artist(release)` or `NotAvailable(reason)`.
- `PlaybackQueue.history()` gives `QueueHistory`: `Available(rows)` or `NotAvailable(reason)`.
- `queueMoreTracks(tracks, queue)` gives the tracks that the queue does not have. `QueueMoreAlbum` has no `trackGuid`.
- `QueueToolReason` has nine values.

The main session changed the pin before this task started. Read the new functions in `../musicindex-lib/ffi/src/library.rs`
and `../musicindex-lib/ffi/src/player.rs`. The Kotlin form of the shared cases is in
`../musicindex-lib/ffi/tests/kotlin/library/LibraryCases.kt`.

## Work

1. `LibraryContent` gives the full `RandomAlbum` and `QueueMore` values to the sheet, with no Boolean. The model
   exists before the Library file is read, so the reason can be `LIBRARY_NOT_READ`. The state is read again after
   `Load`, also when the Library has no release.
2. The sheet gets the state of **History** and its rows from `history()`.
3. A tool that is not available keeps its gray color and its position. A tap shows the reason and does no action. During
   the read of an album, **More from…** shows its indicator and stays not active (R-UICHECK-8 item 1).
4. One function gives the string of a `QueueToolReason`. Its `when` has each value and no `else`.
5. The reason shows in `MessagePill` at the position of the pill, above the bar, for 3 seconds and with no action. A
   second tap on the same tool does not add a second text. The reason hides the undo pill and does not end the undo.
   The undo pill then shows again, as after the push message in `AppFrame`.
6. TalkBack says the name of the tool, that it is not available, and the reason after the tap. The gray tool has the
   disabled state in its semantics and still has a click action. Use `stateDescription` if the two are not possible together.
7. `addMoreFrom` gives the queue to `queueMoreTracks`. For an album that is not in the Library, the result after the
   read can be empty:
   - The read release has one track or no track: show `release_no_other_tracks`, as now.
   - The read release has more tracks: the queue has them. Show the second text of ADR 0171 R-QUEUELOOK-3 item 13. A new
     value of `QueueAlbumFailure` gives this result.
8. `values/strings.xml` and `values-fr/strings.xml` get the texts of ADR 0171 R-QUEUELOOK-3 items 11 and 13. The file is
   `../musicindex/docs/adr/0171-the-phone-queue-has-short-rows-and-a-select-mode.md`. Copy each text exactly, with the
   apostrophe that `values-fr/strings.xml` uses now.

## Mechanical criteria

1. `LibraryCasesTest` runs the new forms of the shared cases, with the reason of each case.
2. A UI test goes through each `QueueToolReason.entries` value. It taps the gray tool, finds the text and finds no change
   of the queue. It replaces the assertion of `UpNextSheetTest.checkQueueTools` that the tap does nothing.
3. A UI test proves that the undo pill shows again after the reason.
4. `LibraryRowModelTest` proves the two results of work item 7.
5. A test proves that the state changes from `LIBRARY_NOT_READ` after the load of an empty Library.
6. `LanguageTest` and the gate pass.

## The states of the emulator walk (R-UICHECK-9)

`NO_ALBUM_IN_LIBRARY`, `ALL_ALBUMS_IN_QUEUE`, `NO_CURRENT_ITEM`, `EPISODE`, `ARTIST_RELEASES_IN_QUEUE`, `ALBUM_IN_QUEUE`,
`NOTHING_TO_ADD` and `HISTORY_EMPTY`. `LIBRARY_NOT_READ` lasts for a moment after a start, so only the UI test shows it.

After that, do steps 2 and 3 of the Library walk again. The three tracks of The Heycitizen Experience with the type
`mp3` can then play. Record how many of the 20 tracks go to **Queue**.

## Visual criteria

1. The reason is above the bar and covers no tool, in light and dark, at 360 dp and with large text.
2. The text tells a person why the tool is gray.

## Limits

- Do not commit. Do not run Gradle or `scripts/check.sh`. The main session does that.
- Do not change `AGENTS.md`, a different task file or a different repository.
- Do not put a file of more than 100 MB in `/tmp`.
- At the end, report the changed files and each gap.

## Result

- `scripts/check.sh` passes. The first run found one defect: during a read, **More from…** was not one element for
  TalkBack. `QueueTool` now merges its icon and its text.
- The emulator walk (540 x 1200, debug APK) showed `NO_ALBUM_IN_LIBRARY`, `ALL_ALBUMS_IN_QUEUE`, `ALBUM_IN_QUEUE`,
  `ARTIST_RELEASES_IN_QUEUE`, `NOTHING_TO_ADD`, `HISTORY_EMPTY` and `EPISODE`. `EPISODE` was in dark, the others in light.
- The app cannot show `NO_CURRENT_ITEM` to a person, because the **Queue** button shows only with a current item. Only
  the UI test shows that text and `LIBRARY_NOT_READ`.
- **Random Album** put 19 of the 20 tracks of The Heycitizen Experience in **Queue**. The three `mp3` tracks are in the
  19. Track 17, "Pay The Bills", has the explicit flag. The lib hides an explicit track until the release is in the
  Library, so the add stored 19 tracks. **Play** on the page of the saved release gives 20.
- A pill with no button had a margin of 20 dp at the start and 8 dp at the end. `MessagePill` now gives it 20 dp at each
  side. The pill of **Play Next** for one track has the same correction. `LivePushUiTest` compares the two margins.

## Open

- The page of a saved release shows an explicit track that the Library record of the release does not have. This is the
  behavior of the lib.
- With no more context items, the sheet does not show the heading "Next from: TITLE". This is a choice of the
  orchestrator on 2026-12-29, and it is open for the operator. ADR 0171 has no rule for it.
