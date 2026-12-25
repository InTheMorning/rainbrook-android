# Task page-info-001: The Information Button And Sheet

- Status: built. The visual checks are open for the operator.
- Date: 2026-12-24
- Owning decisions: musicindex ADR 0166 and ADR 0167. The binding is musicindex-lib `8b7b59d`.
- Lib choices: `docs/tasks/page-info-task-001.md` of musicindex-lib at `8b7b59d`
- Prose rules: `/home/citizen/.agents/skills/asd-ste100/SKILL.md`

The binding gives the sheet, the button and all words. The app draws them, opens links and copies addresses. The app
has no rule for the content of the sheet and joins no text (ADR 0167 R-INFOSHEET-7).

Paths without a prefix are below `app/src/main/java/org/rainbrook/rainbrook/`. The generated binding is in
`build/musicindex-ffi/`. Read its records before you write code: `InformationSheet`, `InformationPayments`,
`PaymentRoutes`, `InformationTimeSplit`, `InformationCredit`, `TrackInformation`, `TrackInformationView` and
`TrackInformationEvent`.

## Work

### Part 1: The changes of the binding

1. `search/RowRoute.kt`: `SearchListRowTarget.Track` opens `Page.Release(feedGuid, title, trackGuid)`.
2. `pageActions` has the new parameter `hasInformation` after `hasFunding`. In `page/PageScreenState.kt` and for an
   artist publisher page in `ui/PageScreen.kt`, it is `header?.information != null`. It is `false` for the private
   release page, the Library show page, the personal playlist and the name-only artist page.
3. `TrackRowInput` has the new field `hasGuids`. `trackRowControls` in `ui/TrackRows.kt` sets it: true only when the
   feed GUID and the track GUID are not blank.
4. `InfoMenuInput` has the new field `group`. `PlayInfo` in `boost/AutoBoostModel.kt` keeps the group of its feed GUID.
   Take the group from the play that gives the feed GUID. Use the group of the song when the play has a song.
5. `ui/TrackRowSlide.kt`: `TrackRowAction.INFORMATION` has the glyph `R.drawable.info_default` with the gray color of
   `REPORT`.
6. Correct each test that does not compile. In `TrackActionsCasesTest`, read the new input field from the case file.

### Part 2: The button

1. `PageScaffold` in `ui/PageHeader.kt` gets the parameter `information: InformationSheet? = null`. When it is not
   null and no selection is active, the top bar shows an `IconButton` before ⋯. The icon is `R.drawable.info_default`
   with the size and the color of ⋯. Its content description is `information.title`.
2. A tap opens the sheet. `PageScaffold` keeps only the open state, so the open sheet shows a later view of the page.
3. `ui/FeedPageScreen.kt` and the artist publisher page of `ui/PageScreen.kt` give the `information` of their
   header. For each other page, it stays null. Use `PageActions.information` to decide if the button shows.
4. A selection hides the button, as it hides ⋯.

### Part 3: The sheet

New file `ui/InformationSheet.kt`. It has one content composable for the two sources: a page and a track row.

1. Use a `ModalBottomSheet`. `PageDescription` in `ui/PageHeader.kt` is the sample for the title and the close button.
   The title is a heading. The subject title is below it. The content scrolls.
2. The sections are `links`, `payments` and `credits`, in this sequence. A null section does not show. Each section
   title is a heading.
3. Links: each row shows `label`, and a tap opens `url`. A long press or a TalkBack custom action copies `copyText`.
   A feed link row also shows a **Copy** button. A support link row does not, as on the iPhone (orchestrator choice).
   Then `supportTitle` as a small heading, and a row with `shownText` for each support link. Each row has the role
   button and a height of 48 dp or more.
4. Payments: `note`, `fromRelease`, then each block. A block has its label, the summary bar with
   `accessibilityName`, the names line, the groups and `feeNote`. A block with `emptyText` shows its label and that
   text, with no bar and no groups. `timeSplitsTitle` is a heading. Each split shows `rangeText`, `blockLabel` and its
   recipients. `Local` uses the same block composable. `Remote` shows the cover, the title, the artist, the
   percentage, `remoteStartText` and `statusText`, and a tap opens its `target`.
5. A payment row shows the name, `percentageText` or `feePercentageText`, the short address and the split bar. A tap
   opens it. The open row shows `fullAddress` with the Copy button (`copyLabel`), then the labeled lines `typeLabel`,
   the shares line and the two custom fields. Look at the lib code for how `sharesText` reads.
6. The names line has no semantics, because the bar gives the same values (ADR 0082 R-ROUTES-2 item 6).
7. Credits: the image, the name, `roleText`, the marker and `label` of the link state, and the link `npubLabel` with
   `npubUrl`. A tap on a row with a `target` opens it. A row with no target has no tap.
8. Extend `ui/BoostRoutes.kt` so that the boost sheet and this sheet use the same bar and the same row. Do not make a
   changed copy. The boost sheet does not change its look or its semantics, and its tests stay as they are.
9. An index image uses the source `CoverSource.Index` and `TrackArtwork`.
10. The sheet has no control that pays or changes a split.

### Part 4: The sheet of a track row

1. `search/ListRunner.kt`: add `TrackInformationBinding` beside `FeedPageBinding`.
2. New class `page/TrackInformationModel.kt`, with `FeedPageModel` as the sample. It sends `NodeOptions` when the
   options are known, then `Open(feedGuid, trackGuid, group)`. `retry` sends `Open` again. `close` sends `Closed` and
   closes the runner.
3. `PageModels` makes the model, pauses it at `ON_STOP`, resumes it at `ON_START` and closes it with the sheet.
   One track sheet is open at a time.
4. A composition local `LocalTrackInformation` opens the sheet, as `LocalReportContent` opens the report.
   `trackRowControls` calls it for `TrackRowAction.INFORMATION` with the feed GUID, the track GUID and the group.
5. The host is in `ui/AppFrame.kt`, beside `PlaylistPicker`. It shows `TrackInformationView`: the loading state with
   `loadingLabel()`, the error with **Try Again** (`retryText`), `emptyText`, or the sheet content.
   Error and empty texts use `politeLiveRegion()`.
6. A `target` closes the sheet, closes the player when it is open, and opens the page or the search. Each open of a
   page goes through `SearchListRowTarget.open`. The sheet of a page button uses the same target handler, through a
   composition local.
7. `TrackActionMenu` in `ui/FeedPageScreen.kt` puts `extraItems` before **Report This Content**. **Information** must
   be directly before **Report This Content**.
8. In `ui/FeedPageScreen.kt`, a row with `row.item == null` has no controls now. When it has `feedGuid` and
   `trackGuid`, and it is not a hidden track, it gets controls with `playable = false`. Do not add an entry for a row
   that the binding hides. If this changes more than the menu of the row, stop and report.
9. In `ui/LibraryRoot.kt`, a New row of a release or a playlist has its own action handler. **Information** must not
   mark a row as heard there.

### Part 5: Documents

1. Change each citation of musicindex ADR 0142 to ADR 0166 in `app/src`. The rule ids stay the same. Do not change
   `AGENTS.md`, `docs/README.md` or an old task file. The main session changes them.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Page frame and top bar | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/PageHeader.kt` | `PageScaffold` draws ⋯ of each page. |
| Payment bar and row | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/BoostRoutes.kt` | It draws the routes of ADR 0082. |
| Link state marker | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/LinkMarker.kt` | It draws the four link states. |
| Track row actions | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/TrackRows.kt` | `trackRowControls` runs each action. |
| Request and timer runner | extend | `app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt` | It runs the effects of each list binding. |
| Page model owner | extend | `app/src/main/java/org/rainbrook/rainbrook/page/PageModels.kt` | It has the options, the clock and the lifecycle. |
| Action through a composition local | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/ReportContent.kt` | `rememberCopyText` and the pattern of the local. |
| Cover view | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/TrackArtwork.kt` | It loads the index copies. |
| Information sheet | new | `app/src/main/java/org/rainbrook/rainbrook/ui/InformationSheet.kt` | Searched `ui/` and musicindex-lib. No sheet shows links and credits. |
| Track information model | new | `app/src/main/java/org/rainbrook/rainbrook/page/TrackInformationModel.kt` | Searched `page/` and `search/`. `FeedPageModel` has other events and an explicit filter. |

## Acceptance criteria (mechanical)

1. A page with `information` shows one button with the description "Information" before ⋯. A page without it shows no
   button. A selection hides it.
2. A tap on the button shows the sheet title, the subject title and the sections that are not null, in the sequence
   Links, Payments, Credits.
3. A tap on a payment row shows the full address, the type and the shares. A second tap hides them.
4. A remote split with a target gives the target to the handler. A credit of the state Name starts a search.
5. The menu of a track row has **Information** directly before **Report This Content**. A tap calls
   `LocalTrackInformation` with the two GUIDs and the group. The menu of a private track does not have it.
6. `TrackInformationModel` sends no request before `Open`. After a failed answer it gives the retry text, and `retry`
   sends the request again.
7. The boost sheet tests pass with no change of their expected texts.
8. `RowRouteTest` has the target `Track`.
9. **Information** in the menu of a New row does not mark the row as heard.

## Acceptance criteria (visual)

For the operator (ADR 0167 visual checks 1 to 4):

1. The release page shows the three sections.
2. The artist page shows the note of the feed above the payments.
3. The artist page with only a name has no button.
4. The sheet opens from a track row.

## Checks

Run focused tests with `bash /tmp/claude-1000/f.sh :app:testDebugUnitTest --tests '*Name'`. The log is
`build/pm-focus.log`. If the script does not run in your sandbox, report that. Do not run `scripts/check.sh` or the
emulator. Do not change `build/musicindex-ffi/` and do not run the binding script. Put temporary files of more than
100 MB in `build/`, not in `/tmp`. Write comments in Simplified Technical English. Do not commit.

## Results

- An emulator walk in English showed the button, the sheet of a release, an artist and a track row, and an episode
  with value time splits.
- The binding reads the song title, the artist and the image of each remote split after the sheet shows
  (`docs/tasks/page-info-task-002.md` of musicindex-lib).
- These items have no check: dark mode, French, large font scales, TalkBack, a name-only artist page and the ATF audit.
