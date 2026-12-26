# Task queue-select-001: Short Queue Rows And A Select Mode

- Status: done on 2026-12-26. The visual checks are open for the operator.
- Date: 2026-12-26
- Owning decision: musicindex ADR 0171 R-QUEUELOOK-1, R-QUEUELOOK-2 and R-QUEUESELECT-1 to R-QUEUESELECT-3 at musicindex
  `a714d38`
- Binding: musicindex-lib `df1b1cb`. The pin is already in the working tree, and `vendor/musicindex-ffi` is built.
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

Read the decision first: `~/build/musicindex/docs/adr/0171-the-phone-queue-has-short-rows-and-a-select-mode.md`. A
delegate does not commit and does not change a different repository. It does not change `AGENTS.md`, `docs/adr/` or
`scripts/`. The main session does those changes. Put temporary files of more than 100 MB in `build/`, not in `/tmp`.

## Work

1. The words, in `res/values/strings.xml` and `res/values-fr/strings.xml` (glossary: `~/build/musicindex/docs/glossary.md`):
   - Replace `up_next` with `queue`: **Queue**, "File d’attente". Use it for the sheet title, the section heading and the
     button of `PlayerScreen`.
   - Replace `playing_from` with `next_from`: "Next from: %1$s", "À suivre de : %1$s". Use the same space character
     before the colon as the other French texts in the file. The heading is one text, not two.
   - Add `queue_next`: **Next**, "À suivre", for a context with no title. Do not use the present text `next`, because it
     is the name of the player button.
   - Rename `up_next_empty` to `queue_empty`, with the same text. Add `queue_actions`: **Actions**, "Actions".
   - For **Select** use `select`. For **Cancel** use `boost_override_cancel`, as `BoostSheet` does.
   - `values-fr-rCA` needs no text. Correct the comment of `page/PageQueue.kt` that names "Playing from".
2. `player/PlaybackCenter.kt`: add `queueRows()` and `queueSelection(rows, language)`, which call `rows()` and
   `selection(...)` of the binding `PlaybackQueue` on the main thread.
3. `ui/UpNextSheet.kt`, the row:
   - The parts from the start to the end are the cover, the title with the artist, ⋯, and in **Queue** the handle. The
     current row has no ⋯ and no handle.
   - Remove the duration at each text size. The explicit mark and the private feed mark stay.
   - ⋯ and the handle each keep a target of 48 dp. Do not put more space before ⋯, so that the title keeps its width.
   - The handle stays out of `TrackRowSlide`. Keep the drag code and its behavior, as in `queue-row-task-001.md`.
   - Draw the three sections from the `QueueRow` list of the binding. Use `QueueRow.id` for the list key and the early
     cover key, and `QueueRow.index` for `PlayRow`. Remove the app code that calculates the context rows and the keys.
   - The heading of the context has a maximum of two lines, and no limit when `wrapsRowText()` is true.
4. `ui/UpNextSheet.kt`, Select mode:
   - Give the sheet two new parameters: `rows: List<QueueRow>` and
     `select: (List<QueueSelectedRow>, String) -> QueueSelection`.
   - The state is a nullable list of row ids in `remember`. Null means that the mode is off. Do not save the ids
     (R-QUEUESELECT-3 item 7).
   - Get the state of each selected track from `LocalLibraryRows` (`state(LibraryItem.Track(...))`). Collect `views` and
     `downloadRevision` as `rememberRowState` does. With no model, the state is `LibraryItemState.NotInLibrary`.
   - Call `select` in composition with the selected rows and the string `language_tag`. After each change of `rows`, keep
     `QueueSelection.rows` as the new list.
   - The top bar: **Select** at the start, the title, and **Done** at the end. **Select** is not active when `rows` is
     empty. In the mode, **Cancel** replaces it and only ends the mode. The system back action in the mode also ends the
     mode, if the sheet permits a `BackHandler`.
   - When `wrapsRowText()` is true, put the title on its own line below the two buttons, so that no text is cut.
   - In the mode, each row of the three sections is a `SelectableRow` with `QueueItemRow`. Its TalkBack label has the title
     with the explicit label, the private feed mark and the artist. The current row does not change. There is no slide, no
     handle, no ⋯ and no **Clear**.
   - Remove the handle bounds from the `handles` map when the handle leaves the composition. If not, a hold at that
     position starts a drag in the mode. When the mode starts, stop a drag.
   - The bottom bar is below the list and above the navigation bar of the system. The pill stays above the bar. The bar
     has **Remove** in the error color, the count text in the center, and **Actions**. All words come from
     `QueueSelection`, but **Actions** comes from the string file. When `wrapsRowText()` is true, the count is on its own
     line above the two buttons.
   - **Actions** opens a menu with `QueueSelection.actions` in that sequence, with the label, the `active` value and the
     glyph of `TrackRowAction.glyph()` for the same action.
   - Each action sends `QueueEvent.Batch(action, rows, copyId)` with a new UUID as `copyId`, then ends the mode.
5. `ui/AppFrame.kt`: `QueueResult.Copied` calls `libraryContent.addedToUpNext(place, tracks)`. `QueueResult.RunBatch`
   calls a new function of `LibraryRowModel`. There is no message for Add to Library, Add to Playlist and Download
   (ADR 0171 open point 2). Correct each `when` that the new values make incomplete.
6. `library/LibraryRowModel.kt`: the new function `runBatch(action, items: List<QueueItem>)`.
   - Convert each `QueueItem` to a `FeedPageItem` with one function in `page/PageQueue.kt`, adjacent to `playItem`.
   - **Add to Library** calls `addTracks(items, null, download = false)`. **Download** calls it with `download = true`.
   - **Add to Playlist** calls `playlist(items, null)`. That function now reads the page of each track. Extend it, so that a
     stored track comes from the Library and only the other tracks are read. A private feed has no index page, so its
     tracks can come only from the Library. Take the code that `addTracks` has for this into one private function that
     the two functions use. The result keeps the sequence and each repeated row.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Queue sheet | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/UpNextSheet.kt` | It draws the sections of the queue. |
| Row with a selection circle | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/LibrarySelectionBar.kt` | `SelectableRow` has the circle and the TalkBack state. |
| Glyph of an action | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/TrackRowSlide.kt` | `TrackRowAction.glyph` gives the drawable. |
| Library and playlist additions | extend | `app/src/main/java/org/rainbrook/rainbrook/library/LibraryRowModel.kt` | `addTracks` and `playlist` add a list of tracks. |
| Queue model holder | extend | `app/src/main/java/org/rainbrook/rainbrook/player/PlaybackCenter.kt` | It holds the binding `PlaybackQueue`. |
| Item conversion | extend | `app/src/main/java/org/rainbrook/rainbrook/page/PageQueue.kt` | It has `LibraryTrack.playItem`. |
| Bottom bar of the queue | new | `app/src/main/java/org/rainbrook/rainbrook/ui/UpNextSheet.kt` | Searched `ui/LibrarySelectionBar.kt` and `ui/PageSelection.kt`. Their bar has Done and icon buttons, and ADR 0171 gives text buttons and a menu. |

## Acceptance criteria

Mechanical:

1. `UpNextSheetTest` has these new tests with a real `PlaybackQueue` and fixed items (ADR 0171 check 6):
   - The sheet has no duration and no state icon in the accessibility tree. The number of handles is equal to the number
     of rows in **Queue**.
   - Select one row in each section, then **Remove**. Only the row of **Queue** leaves, and the mode ends.
   - A tap on a row in the mode, and on the current row, does not change the current item.
   - The mode shows no ⋯, no handle and no **Clear**. **Cancel** ends the mode and does not change the queue.
   - **Play Next** of the menu puts copies in the sequence of the screen. Two batch events use different `copyId` values.
   - **Remove** is not active with only a **History** row selected. **Actions** is not active with no row selected.
   - A queue change in the mode, for example `QueueEvent.Next`, keeps the selected rows that stay in their section.
   - **Select** is not active when the three sections have no row.
   - The heading is "Next from: Album" with a title and "Next" with no title.
   - A hold at the old handle position in the mode does not move a row.
2. A test of `LibraryRowModel` proves that `runBatch` for **Add to Playlist** uses a stored private track with no page
   read, and keeps the sequence and a repeated row.
3. The present tests pass after you change the old words in them. Run only `*UpNextSheetTest`, `*LibraryRowModelTest`,
   `*PillCasesTest` and `*LanguageTest` with
   `env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --console=plain --project-cache-dir build/gradle-project-cache :app:testDebugUnitTest --tests NAME`, and
   the environment `GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches`. The main session runs the full gate.

Visual, for the operator: the four visual checks of musicindex ADR 0171.

## Results

- The full gate `scripts/check.sh` passed on 2026-12-26.
- Shots: `~/build/musicindex-research/check-apks/rainbrook-android-queue-row-shots/adr-0171/`. They come from an emulator
  at 360 dp, in English and French, with the font scales 1.0, 1.5 and 2.0.
- Operator choice needed: one track that the app cannot read stops the full batch of **Add to Playlist**, **Add to
  Library** and **Download**. musicindex ADR 0171 has no rule for this case. The screen shows no message.
- Choice of this session: a private track that left the Library is not in the batch, because the index has no page for
  it. The other tracks continue.
- Choice of this session: the sheet has the color of its rows, so that the handle has the same color as its row.
- Choice of this session: from the font scale 1.3, the title is below the buttons of the top bar, and the count is above
  the buttons of the bottom bar. At 1.5, the French title broke inside a word.
- Not examined: TalkBack on a device, the accessibility audit, the release APK and a download batch on a device.
