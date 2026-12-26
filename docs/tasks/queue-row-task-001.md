# Task queue-row-001: A Tap On A Queue Row Plays It, And Two More Sections Get Row Actions

- Status: complete. The four visual checks by the operator are open.
- Date: 2026-12-26
- Owning decision: musicindex ADR 0170 R-QUEUEROW-1 to R-QUEUEROW-3 at musicindex `8e3ba83`
- Binding: musicindex-lib `8c2abb6`. The pin is already in the working tree, and `vendor/musicindex-ffi` is built.
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

Read the decision first: `~/build/musicindex/docs/adr/0170-a-row-of-the-phone-queue-plays-on-a-tap.md`. A delegate does
not commit and does not change a different repository.

## Work

1. `ui/UpNextSheet.kt`, the tap:
   - A tap on a row in **Up Next**, **Playing from** or **History** sends `QueueEvent.PlayRow(section, index)`.
   - The index is the index in the full list of `QueueView`. **Playing from** shows only the rows after
     `contextPosition`, so its index is the position of the row in `queue.context`.
   - The tap area is the row content, not the drag handle and not the ⋯ button. The drag to a new order in **Up Next**
     continues to work. The click has the semantics role of a button.
   - The current row gets no tap, no slide and no ⋯ menu.
2. `ui/UpNextSheet.kt`, the actions: a row in **Playing from** and in **History** uses `trackRowControls` with the place
   `CONTEXT` or `HISTORY`, `TrackRowSlide` and `LibraryTrackMenu`. It has no drag handle, no
   **Remove** and no move action. Use one private composable for the part that the three sections have in common.
3. List keys: the key of a **Playing from** row uses the index in the full context, so it stays the same when the
   position moves. The history can hold one item ID more than one time, so a key is not the item ID only. The early cover
   rows use the same keys as the list rows.
4. `ui/AppFrame.kt` and `MainActivity.kt`: when the event gives `QueueResult.Play`, the app plays the item from 0:00 with
   the same player calls as `MainActivity.playQueue`. Extract those calls, and do not copy them. Call
   `libraryContent.action()` first, as `playQueue` in `AppFrame` does. `QueueResult.None` does nothing, and the sheet
   stays open.
5. Correct each `when` that the new enum values make incomplete.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Queue sheet | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/UpNextSheet.kt` | It draws the four sections of the queue. |
| Slide of a track row | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/TrackRowSlide.kt` | It draws the slides and gives the TalkBack actions. |
| Actions of a track row | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/TrackRows.kt` | `trackRowControls` takes the place of the row. |
| Menu of a track row | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/FeedPageScreen.kt` | `LibraryTrackMenu` draws ⋯ and its entries. |
| Start of a queue item | extend | `app/src/main/java/org/rainbrook/rainbrook/MainActivity.kt` | `playQueue` has the player calls. |

## Acceptance criteria

Mechanical:

1. `UpNextSheetTest`, a new Robolectric test in `app/src/test/java/org/rainbrook/rainbrook/ui/`, shows the sheet with a
   real `PlaybackQueue` of the binding and fixed items (ADR 0170 check 6). A context position above 0 proves the index.
   - A tap on a row in each of the three sections makes the title of that row the title of the current item.
   - ⋯ of a row in **Playing from** and in **History** opens a menu with **Play Next** and **Add to Queue**, and with no
     **Remove**.
   - A history with the same item two times shows two rows and does not stop the app.
   - The current row has no click action and no ⋯ button.
2. The present tests pass. Run only `./gradlew --console=plain testDebugUnitTest --tests '*UpNextSheetTest'` and
   `--tests '*TrackRowSlideTest'`, with the environment
   `GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches` and
   `ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process`. The main session runs the full gate.

Visual, for the operator: the four visual checks of musicindex ADR 0170.

## Results

The agent walk on an emulator with the debug APK gave the correct result for each of the four visual checks.

## The drag handle of Up Next

The walk found an older fault, and the orchestrator asked for its correction. When the first step after the hold was
larger than the scroll threshold, the list scrolled and the row did not move. Now the drag takes each movement in the
initial pointer pass, before the scroll gesture of the list. Only the automatic scroll at the top edge and at the bottom
edge moves the list during a drag. `UpNextSheetTest` does the drag with a large first step and with small steps.
