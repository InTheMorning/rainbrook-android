# Task video-002: The Source Line And Its Menu

- Status: done, with the operator checks open
- Date: 2026-12-24
- Owning decision: musicindex ADR 0165 R-SELECT-1 to R-SELECT-5 (`~/build/musicindex/docs/adr/0165-*.md`).
  Musicindex ADR 0150 R-SOURCEORDER-1 to R-SOURCEORDER-3 owns the source order and the failure rule.
- Library: musicindex-lib `49498160b9db7d02d58f4ca604554e7b8f1a233f`. The pin and `vendor/musicindex-ffi` already have it.
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`
- Design rules: `~/.agents/skills/drunk-user-design/SKILL.md`

A delegate does not commit. It leaves the change in the working tree and reports it.

## Files To Read First

- `AGENTS.md`
- ADR 0165, and `~/build/musicindex-lib/docs/tasks/media-source-task-001.md` for the binding functions.
- In `app/src/main/java/org/rainbrook/rainbrook/`: `PlaybackService.kt`, `player/SourceOrder.kt`,
  `player/MediaItems.kt`, `player/PlaybackCenter.kt`, `boost/AutoBoostModel.kt` (`startOnDemandPlay`),
  `ui/PlayerScreen.kt`, `ui/PlayerInfoMenu.kt`, `ui/AppFrame.kt` and `MainActivity.kt`.

## Work, Part 1: The New Library Revision

The app does not compile with the new pin. Correct the calls in the app code and in the tests.

1. The lib records have new fields: `versions`, `isExplicit` and the facts of `MediaCandidate`. Where the app makes one
   record from a different record, it copies these fields. It does not put a fixed value there when the source has the
   value. Use named arguments.
2. `pageActions` has the new parameter `privateFeed`. Give `true` only for a page of a private feed.
3. Explicit items show as before. A subsequent task adds the setting. Thus, each feed page model gets
   `FeedPageEvent.ExplicitItems(show = true, saved)` before it opens, with `LibraryModel.savedItems()` or an empty
   value where the model has no Library.
4. The entries `PageMenuItem.REPORT` and `TrackRowAction.REPORT` must not show in this task. Remove them at one location
   for the page menus and at one location for the rows. A subsequent task shows them.
5. The case tests that read the lib case files must accept the new keys.

## Work, Part 2: The Data

1. `putCandidates` and `storedCandidates` keep all the facts of `MediaCandidate`. The extras of a media item also keep
   the versions. An item with no new key stays readable.
2. The track read of a play gives the same bytes to `boostReadTrackValue` and to `readTrackMedia`. There is one request,
   also with no wallet. The media result goes to the play that asked for it. A late result of an ended play has no
   effect. The read does not change the source that plays, and playback does not wait for it.
3. `PlaybackCenter` has one state flow with the sources of the item that plays: the media ID, the `SelectionItem`, the
   candidates, the versions and the URL of the current `SourceAction.Try`. Put the logic in one new class
   `player/PlayingSources.kt` that a unit test can use with no player.
   - A queue item is `TRACK`, also an episode. Its first list comes from its `QueueItem`, so a downloaded item also has
     a list. After the read, the list of `TrackMedia` replaces it when it has a candidate.
   - A live item is `LIVE_ITEM`. Its list comes from the extras. A typed station is `TYPED_STATION`.
   - The current URL is the URL of the `Try`, not the variant URL of an HLS stream. Before the trial starts, it is
     the first source of the candidates. For a downloaded file it is null.
   - After a failed source, the URL of the next `Try` becomes the current URL.
4. The state has no stored copy on the disk. The app does not store the selection (R-SELECT-3 item 3).

## Work, Part 3: The Selection

1. A selection goes from the screen to `PlaybackService` through `PlaybackCenter`. The service makes a new `SourceOrder`
   from `selectedCandidates(candidates that the player can play, entry.candidate)`. It never gives the versions to a
   trial. Extend `playSource`. Do not make a copy of it.
2. The start is `selectionStart` of the binding: a format starts at the play position, and a version starts at 0. A live
   item starts at its live position, as a usual start of that item.
3. The selection belongs to the play. A pause, a stop by a limit and a subsequent start of the same play keep it. A new
   play, also of the same item, starts with the usual order. Thus `startSourceOrder` must not go back to the first
   usual source in the same play.
4. A change of the source is not a new play. It sends no `Leave` and no second `Start`, no automatic boost and no
   Library play. The played seconds continue. The played phase, the drop state and the recovery driver start again, as
   in `recoverySource`.
5. A paused player stays paused at the new source. A load error of the previous source goes away.
6. While a version plays, the service does not write its position as the resume position of the item. When a version
   fails and the main recording follows, the main recording starts at 0 when the version played.
7. A selection of the current entry has no effect. A selection for an item that does not play now has no effect.
8. A selected entry of an item with a downloaded file plays from the network (R-SELECT-4 item 2). The download stays.

## Work, Part 4: The Line And The Menu

1. The line is directly below the artist, or below the title when the artist does not show. It shows in the usual layout
   and the compact layout, from the same composable `ui/PlayerSourceLine.kt`.
2. The line has `currentLabel` and a glyph that shows that it opens a menu (`arrow_drop_down`). It has a touch area of
   48 dp, the role button and a label for the click that TalkBack reads. Use the muted text color. A long label is on
   one line with an ellipsis.
3. The line shows only when `showsControl` is true. Without `currentLabel`, for example for a downloaded file, the line
   shows the title of the first group from the binding. This is a choice of the session.
4. The menu has the group title, then the entries, for each group with an entry. It has the form of `PlayerInfoMenu`: a
   heading and `DropdownMenuItem` rows. The current entry has the glyph `check_default`, and TalkBack reads it as
   selected. The menu shows the sequence and the labels of `sourceSelection`. Do not write a label or a sequence in
   Kotlin.
5. `sourceSelection` gets the language of `R.string.language_tag`.
6. The mini player, the notification and the lock screen do not change.
7. Change "The Present Work" in `AGENTS.md`: one short paragraph about the source line. Do not write history.

Do not add a dependency. Do not change `PLAYABLE_TYPES`.

## Choices Of This Session, Open For The Operator

- With a downloaded file, the line shows the title of the first group (ADR 0165 open point 7).
- The position of a version is not kept as the resume position of the item.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Source order | extend | `app/src/main/java/org/rainbrook/rainbrook/player/SourceOrder.kt` | It keeps the candidates and the trial. |
| Playback service | extend | `app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt` | It plays each source. |
| Track read | extend | `app/src/main/java/org/rainbrook/rainbrook/player/PlaybackCenter.kt` | It reads the track of each play. |
| Player screen | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerScreen.kt` | It shows the line. |
| Menu form | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerInfoMenu.kt` | It is the example of a menu with groups. |
| Playing sources | new | `app/src/main/java/org/rainbrook/rainbrook/player/PlayingSources.kt` | Searched `app/src/main` and `~/build/musicindex-lib`. No code keeps the list of the item that plays. |

## Acceptance criteria

Mechanical:

1. The debug app and all unit tests compile, and the case tests pass with the new revision.
2. A round trip through the extras keeps each fact of a candidate and a version. An old JSON text stays readable.
3. Tests of `PlayingSources`: the list of a queue item, the change after the read, a late read, the next `Try`, a
   downloaded file and a typed station.
4. A test of the track read: one request gives the value and the media.
5. A test of a selection: the new trial starts with the selected entry, the other formats follow, and no version that
   the listener did not select is in it.
6. A test shows that the same play keeps the selection and that a new play does not.
7. Semantics tests of the line: no line with one entry, the current label, the two groups in sequence, the selected
   state and the callback of a tap.
8. `LanguageTest` passes.

Visual, on the emulator and then for the operator:

1. The line shows below the artist of an item with a video, and its menu has the check mark.
2. A selected format starts at the same position, and the line shows its label.

## Checks Of The Delegate

Run only focused tests, from the repository root:

```bash
env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --no-daemon :app:testDebugUnitTest --tests '*Source*' --tests '*Cases*' --tests '*Player*' --tests '*AutoBoost*' --tests '*LanguageTest*'
```

The main session runs `scripts/check.sh`. Report the changed files, each decision that this file does not give and
each check that did not run. Put temporary files of more than 100 MB in `build/`.

## Results

- The first diff had a defect. In a call from a player callback, Media3 reports the item change after that call ends.
  A flag of the caller was then off, and the trial started again. `SourceSwitch` in `player/SourceOrder.kt` now marks
  the media item. `aSourceChangeInAPlayerErrorKeepsThePlayAndTheTrial` in `QueueEndTest` failed before the correction.
- Emulator, with a local test item of two formats and one version: the line shows below the artist. The menu has the
  two groups and the check mark. A format continued at its position, and a version started at 0:00.
- Emulator, with a first source that gives 404: the next source played after one change, with no second "New item".
- A public item with one source shows no line.
- Open for the operator: the two visual criteria on a phone, and the French text `choose_source`, which is a draft.
- The accessibility audit on an emulator did not run.
