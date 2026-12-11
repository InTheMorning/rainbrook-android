# Task library-rows-002: The Undo Pill After A Removal

Date: 2026-12-11. Source: the orchestrator session, and [the port plan](../plans/library-rows-port-plan.md) section 1.
Owners: [ADR 0007](../adr/0007-a-removal-shows-the-undo-pill.md) and musicindex ADR 0139 R-NOTICE-2. Do this task after
[library-rows-001](library-rows-task-001.md).

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Undo state and texts | reuse | scripts/build-musicindex-ffi.sh | `PillModel` of musicindex-lib `3b2fbfc` has them. The pin moves. |
| Library owner | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | It owns the removal, so it keeps the undo. |
| Event runner | extend | app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt | It gets a send of more than one event. |
| App frame | extend | app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt | The pill floats above the mini player. |
| Undo pill | new | app/src/main/java/org/rainbrook/rainbrook/ui/UndoPill.kt | Searched ui/ and page/. The app has no snackbar and no floating message. |
| Restore events | new | app/src/main/java/org/rainbrook/rainbrook/library/LibraryRestore.kt | Searched library/ and musicindex-lib. The crate has no event for an earlier state. |

## Goal

1. A removal of a release or a track shows the undo pill with the text of `PillModel` and the button **Undo**.
2. **Undo** gives the Library of before the removal, and it keeps the items that the person added after it.

## Design

- The pin `lib_revision` is already `3b2fbfc` and `pill-cases.json` is already in `vendor/musicindex-ffi/cases`. Do not
  change the script.
- `ListRunner` gets a function that takes a builder of events from the present view, and a callback with the view before
  and after. It does all of this in one step on the `events` dispatcher. `ListBinding` gets a function for a list of
  events. Its default is `update` for each event. `LibraryBinding` writes only the last `SaveLibrary` and the last
  `SaveFollows` of the list.
- `LibraryRestore.kt` has the pure function `restoreEvents(before: LibraryView, now: LibraryView): List<LibraryEvent>`:
  - The target releases are the releases of `before`, then the releases of `now` that are not in `before`. A release
    in the two views has the value of `now`.
  - The target single tracks follow the same rule with the track GUID. A track of a target release is not a target
    single track. Exception: a track that was a single track in `before` and is also in a release of `before` stays.
    The crate does not make this state, so do not write code for it.
  - Keep the common start of the two sequences. Remove each item after it and add the target items in sequence.
    `RemoveTrack` also removes a release that has the track. Thus remove the single tracks first, and only while no
    present release has the track.
  - `AddRelease` removes the single tracks that it contains. `AddTrack` does nothing for a track that the Library has.
    Thus add the releases first and then the single tracks.
- `LibraryContent` keeps one `PillModel` and the view before the last removal. It uses them only on the `events`
  dispatcher. It gives `pill: StateFlow<Pill?>` and `undo(number: ULong)`.
  - `removeRelease` and `removeTrack` send `PillEvent.Removed` when the saved releases or single tracks changed. The
    title is the title of the item in the view before the removal. The count is 1.
  - A coroutine sends `Clock` at `endsAtMs`. A new pill cancels the earlier coroutine.
  - ON_STOP sends `Background`. `add`, `follow` and `unfollow` send `Action`. A public function `action()` sends it for
    the playback.
  - `UndoEnd.PutBack` sends the restore events. `UndoEnd.Discard` removes the kept view.
  - The constructor gets `undoTime: () -> UndoPillTime`. `create` reads `AccessibilityManager`:
    `isTouchExplorationEnabled` gives `UntilNextAction`. From API 29, `getRecommendedTimeoutMillis(10000,
    FLAG_CONTENT_TEXT or FLAG_CONTENT_CONTROLS)` gives `AtLeast`. Else the value is `Usual`.
  - Close the `PillModel` in `onCleared`, after the last use on the `events` dispatcher.
- `UndoPill(pill, onUndo)` in `ui/UndoPill.kt`: a `Surface` with the shape `RoundedCornerShape(percent = 50)`, the color
  `surfaceContainerHighest` and a shadow elevation of 6 dp. It has the text and a `TextButton` **Undo** (`R.string.undo`)
  in the `primary` color with a height of 48 dp. The text has one line with an ellipsis. From `wrapsRowText`, the text wraps,
  and the shape is `RoundedCornerShape(24.dp)`.
- The pill has a margin of 16 dp at each side and 8 dp below. It is in the bottom center, and it is not wider than 480 dp.
- `AppFrame` puts the inner `NavDisplay` and the pill in one `Box` above `MiniPlayer`. Thus the list does not move, and
  the pill stays across a navigation. `onMainAction`, `onStation` and `onPlayQueue` also call `action()`.
- The app announces the text one time for each `number` through `View.announceForAccessibility` in a `LaunchedEffect`.
  The pill does not request the focus.

## Acceptance Criteria

Mechanical:

1. A removal and an undo give the same bytes of `library.json` as before the removal, through the binding. The cases
   are the first of two releases, a track of a release with other single tracks, and a single track between two others.
2. The same cases with a release and a single track added after the removal keep these items after the earlier items.
3. The undo writes `library.json` one time.
4. A removal of an item that the Library does not have gives no pill. A second removal replaces the first undo.
5. The pill leaves at `endsAtMs`, also when a recommended time is longer than 10 seconds. ON_STOP removes the pill and
   the undo. With `UntilNextAction`, an addition removes the pill.
6. `PillModel` passes `pill-cases.json` through the Kotlin binding. Add its system property in
   `app/build.gradle.kts`. Use the form of `LibraryCasesTest.kt`, and see
   `ffi/tests/kotlin/api/ApiCases.kt` in `~/build/musicindex-lib` at `3b2fbfc`.
7. The gate passes.

Visual:

1. The pill is above the mini player, and the list does not move when the pill shows or leaves, in light and dark.
2. At the font scale 2.0, the text and **Undo** are complete.
3. With TalkBack, the app announces the pill one time, and the focus does not move.

## Limits For The Delegate

Write the code and the tests. Do not change files in `docs/`, `AGENTS.md`, `scripts/` or other repositories. Do not commit.
Each comment is in Simplified Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`), and only where the
code cannot say it. Keep the code small. Check with this command and correct each error, also a lint warning:
`env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --offline --console=plain testDebugUnitTest lintDebug`

## Result

Date: 2026-12-11. The delegate wrote the code and the tests. The main session read the diff and made these changes:

- `LibraryContent.firstShow` keeps the number of the last announced pill. Thus a new activity, for example after a
  rotation or a change to dark, does not announce the same pill again. `LibraryUndoTest` checks it.
- The pill also shows on the player screen, above its lower edge (musicindex ADR 0139 R-NOTICE-2 item 4). An
  independent review found that the player covered the pill.
- ADR 0007 R-UNDO-3 item 2 now states that a playback control outside the app is not the next action. The review found
  that a headset button did not end a pill with TalkBack.

Operator choice, 2026-12-11: the byte check of mechanical criterion 1 applies to a file that this app wrote.
`LibraryModel.view()` of musicindex-lib `3b2fbfc` gives each date in whole seconds. Thus **Undo** of a release with a
fraction of a second in its date writes the whole second. The app writes only whole seconds. A `library.json` from
another app can have fractions.

Checks:

- Mechanical criteria 1 to 7: the tests pass, and `scripts/check.sh` passes.
- Emulator, 720 x 1600 at 280 dpi: the pill shows above the mini player and above the tab bar, in light and dark, and on
  the player screen. **Undo** puts back the item and its position. The list does not move. At the font scale 2.0 the
  text and **Undo** are complete.
- Open for a person: visual criteria 1 and 2 (approval of the look), and criterion 3 (TalkBack).
