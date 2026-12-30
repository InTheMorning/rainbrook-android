# Explicit Task 002: An Explicit Track Does Not Play Or Download With The Setting Off

- Status: done. The two visual criteria are open for a person.
- Date: 2026-12-29
- Owner: musicindex ADR 0164 R-EXPLICIT-3 items 5 and 7 to 14
- Owner of the gray row: musicindex ADR 0148 R-UICHECK-8
- Owner of the reason form: musicindex ADR 0174 R-NOTICE-8. Owner of the counts: ADR 0174 R-NOTICE-4 and R-NOTICE-6
- Lib task: `../musicindex-lib/docs/tasks/explicit-task-006.md`
- Prose rules: `/home/citizen/.agents/skills/asd-ste100/SKILL.md`

With **Show explicit content** off, an explicit track does not play and does not download from any source. A saved
explicit track shows as a gray row. A tap shows "Explicit content is off in Settings." Live items and stations do not
change.

A **blocked track** (project term of the lib task) is an explicit track with the setting off.

## The new binding

The main session changed the pin to `bef4e18b350a5964d802960912c301bb52c7b6b8` and built the binding in `vendor/`. Do not
change the pin. The Kotlin source is `vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt`. No new field
or parameter has a default.

- `PlayBlock.EXPLICIT_SETTING`, `playBlock(isExplicit, showExplicit)` and `playBlockText(reason, language)`.
- `playBlock` in `FeedPageRow`, `QueueRow` and `TrackRowInput`. `currentBlock` in `QueueView`.
- `QueueEvent.ExplicitItems(show, playing)` and `QueueResult.NotPlayable(reason)`.
- `DownloadEvent.ExplicitItems(show, nowMs)` and `DownloadJob.isExplicit`.
- `playbackSource(item, downloaded, showExplicit)` and `PlaybackSource.NotPlayable(reason)`.
- `PageDownloads.states` is a list of `PageTrackDownload(state, playBlock)`.
- `LibraryAddError.HiddenTracks`. `PrivateFeed.isExplicit` and `PrivateFeedItem.isExplicit`.

The queue model and the download model start with the setting off, and they do not store it.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Setting value | reuse | app/src/main/java/org/rainbrook/rainbrook/search/SavedFilterStore.kt | `showExplicit` is the one source of the value. |
| Queue owner | extend | app/src/main/java/org/rainbrook/rainbrook/player/PlaybackCenter.kt | It sends each queue event. |
| Player service | extend | app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt | `applyQueue` does each queue result. |
| Unplayable queue item | extend | app/src/main/java/org/rainbrook/rainbrook/player/MediaItems.kt | `isUnplayableQueueItem` already prevents a player start. |
| Download center | extend | app/src/main/java/org/rainbrook/rainbrook/download/DownloadCenter.kt | It sends each download event and selects the source. |
| Message pill | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/UndoPill.kt | `MessagePill` has the form and the announcement. |
| Notice in the frame | extend | app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt | `noticePill` already hides and restores the undo pill. |
| Track rows | extend | app/src/main/java/org/rainbrook/rainbrook/ui/TrackRows.kt | The rows already have a gray state. |
| Page read for an add | reuse | app/src/main/java/org/rainbrook/rainbrook/page/PageModels.kt | `readRelease` and `read` have the option `showAll`. |

## Work: the queue and the player

1. `PlaybackCenter` sends `QueueEvent.ExplicitItems` in `initialize`, directly after the model is made or read and before
   the first view. It also sends it after each change of `SavedFilterStore.showExplicit`. `playing` is true only when the
   source of the player is a queue item and it plays. `PlaybackService` gives this value and does the result, through a
   handler as `qualitySelectionHandler` has. With no service, only the queue view changes.
2. For the result of `ExplicitItems`, `PlaybackService` does `Play`, `Cue` and `EndOfQueue` only when the current item of
   the engine is a queue item. With a station or a live item, the engine does not change. After `EndOfQueue`, a
   blocked item does not play.
3. When the setting changes to on and the engine holds a blocked queue item, the service sets the current queue item
   again, paused, so that Play works.
4. `nextItem()` makes a copy of the model with `PlaybackQueue.read`. The copy starts with the setting off. Send
   `ExplicitItems(show, false)` to the copy before `nextEvent()`, but only after you examine that this first event cannot
   move the copy: if the current item is blocked, use the correct next item. A setting change also replaces the
   preload, so the setting is a part of `NextTrackInputs`.
5. `ItemSource` gets a nullable `block`. `DownloadCenter.source` gives the setting to `playbackSource`, and
   `NotPlayable` gives an `ItemSource` with the block and no address, also when the phone has the file. `queueMediaItem`
   then gives an unplayable item, and the item keeps the reason in its extras. Each `isUnplayableQueueItem()` check thus
   prevents the start. The player error text for this item is `playBlockText`, not `unplayable_queue_item`.
6. `applyQueue` gets the branch `NotPlayable`: the player does not change. Replace its `else -> Unit` with each value.
7. One flow of `PlaybackCenter` gives each `PlayBlock` reason to the screen. `PlaybackCenter.queue` sends the reason
   after each `NotPlayable` result, so no caller can forget it. `AppFrame` collects it (work item 12).
8. `addToUpNext` returns only the ids of the items that the queue accepted: the items with no block. With `NotPlayable`
   it returns no ids, and no pill with a count shows. Each caller uses these ids.
9. `MainActivity.playQueue` calls the player only for the results that start the context. After `NotPlayable`, the item
   that plays does not change. The current code always plays `queue.value.current`, and that is the trap.
10. A tap on Play in the mini player or the player, with a blocked current queue item, shows the reason.

## Work: the reason

11. The text comes from `playBlockText(reason, language)` with the language of the labels. No text goes in `strings.xml`.
    Code that selects by `PlayBlock` has each value and no `else`.
12. `AppFrame` shows the reason through `noticePill` for 3 seconds, with no action. A second tap adds no second text. The
    reason hides the undo pill and does not end the undo. The undo pill shows again after it. Do not make a second pill
    or a second timer: change the form of `PushNotice` so that it holds one of the two messages.
    A `CompositionLocal` gives the rows the function that shows the reason. The reason also shows above the queue sheet,
    the history sheet and the player screen.

## Work: the rows

13. Feed page rows and queue rows use the field `playBlock`. These surfaces use `playBlock(isExplicit, showExplicit)`:
    the Library segments in **Rows** and in **Tiles**, the saved episodes, **New**, the Library rows of Search, the
    personal playlist page, the private release page, the private show page and the player row controls.
    A release or an artist row does not become gray.
14. A blocked row is gray (the text, as the current unavailable rows) and keeps its position, its mark and ⋯. The
    letter and the box of the mark have the same gray. The mark of a track that can play also has this gray, as on the
    iPhone (operator choice, 2026-12-30). The cover does not change. A tap shows the reason. It does
    not send `StartContext`, because `StartContext` starts at the next playable item. TalkBack says that the row is
    not available, as `QueueTool` does, and the click action stays.
15. The **Play** button of a page is not active when each track is blocked. A page that uses the crate value
    `canPlay` changes nothing. `pageQueue` already removes the blocked rows. A queue that the app makes itself (personal
    playlist, private release, private show, Library list) can keep them, because the queue model removes them.
16. In Select mode, a blocked row can be selected as now.
17. `trackRowControls` gives `playBlock` to `TrackRowInput`. `pageDownloads` gives `PageTrackDownload` with the block of
    each track. This includes the artist page and the name-only artist page.

## Work: the add and the downloads

18. **Add** of a release page (`ui/FeedPageScreen.kt`) reads the release again with `showAll = true` and then calls
    `libraryAddItems`. The filtered page gives `HiddenTracks`. Use the same read as the row Add of `LibraryRowModel`.
    During the read, the button shows its current loading form, and a second tap does nothing. A read failure shows the
    current failure form. Examine each other call of `libraryAddItems` for the same error.
19. `LibraryRowModel.upNext` keeps `showAll = true`. Only the result and the count change.
20. `DownloadCenter.start` sends `DownloadEvent.ExplicitItems` before `Launch`. It also sends the event after each change.
21. `DownloadWorker` makes a `DownloadJob` by hand. The input data of `WorkDownloadTasks` holds `isExplicit`, and the
    worker reads it. Each other `DownloadJob(...)` also gives the value.
22. A download action that starts nothing because each track is blocked shows the reason. An addition pill counts only the
    downloads that the lib counts.

## Mechanical criteria

1. Unit tests of `PlaybackCenter`: with the setting on, an explicit item starts and `nextItem()` gives an explicit item.
   With the setting off, both go to the next playable item. Added ids contain only accepted items.
2. A test proves that `downloadPlaybackSource` gives no address for a blocked item with a file and without a file.
3. One UI test: setting off, a saved release with one explicit track. The state description of the row says that the row
   is not available, and the click action stays. A tap shows "Explicit content is off in Settings.". Play of the page
   does not have the track, and no download job starts for it.
4. A test proves that a station that plays does not change after the setting changes to off.
5. A test proves that the undo pill shows again after the reason.
6. A test proves that **Add** of a release page with a hidden track saves each track.
7. The case tests run each case of the new binding, with no weaker expectation.
8. `LanguageTest`, lint and the unit tests pass.

## Visual criteria

1. The gray row is clear in light and dark appearance, and its text can be read.
2. The page of a saved release with one explicit track agrees with the iPhone app.

## Limits

- Do not commit, push or change `AGENTS.md`, an ADR, the pin or the files in `vendor/`.
- Do not start an emulator. Do not run `scripts/check.sh`: the main session runs the gate.
- Run the unit tests with this command. The Kotlin daemon does not operate in the sandbox:
  `env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --offline --no-daemon :app:testDebugUnitTest --tests CLASS`
- Do not delete files in `build/`. Put temporary files of more than 100 MB in `build/`, not in `/tmp`.
- If the code makes a rule of this task impossible, stop and report it.
- Report each choice that you made, each changed test and each check that did not run.

## Result of the emulator walk

The walk used the debug app, "The Heycitizen Experience" and the light and the dark appearance.

- **Add** of the page with 19 shown tracks saved 20 tracks.
- The saved page showed track 17 as a gray row. A tap showed the notice for 3 seconds and started nothing.
- A play from track 16 gave a queue with no track 17.
- A change of the switch to off during track 17 started track 18.
- History showed the gray row, and a tap showed the same notice.

## Addition: an open page uses the current saved items

- Owner: musicindex ADR 0164 R-EXPLICIT-3 item 5
- Lib task: `../musicindex-lib/docs/tasks/explicit-task-007.md`

A page that was open during **Add** continued to hide its explicit tracks until it closed. `PageModels` now gives the
flow of `LibraryContent.views` to each open `FeedPageModel`. After each change, the model sends
`FeedPageEvent.ExplicitItems` with the current saved items. The binding ignores equal items.

- Mechanical: `eachOpenPageUsesTheSavedItemsAfterALibraryChange` saves and removes with two open pages.
- Session choice: a short read for Play or for an add keeps the saved items of its start, because it is not an open page.
- Emulator walk, setting off: **Add** on the open page showed the gray row of track 17 with no close of the page. The page
  under Search and the page under the Library agreed. A removal hid the row again, and **Undo** showed it again.
