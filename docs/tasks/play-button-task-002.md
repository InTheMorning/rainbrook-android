# Play Button Task 002: Add A Random Album On The Queue Screen

Owner: Rainbrook ADR 0034 (`~/build/xcode/rainbrook/docs/adr/0034-the-playback-queue.md`), §Add a random album. Also
musicindex ADR 0171 R-QUEUELOOK-3 and ADR 0174 R-NOTICE-6 item 15 (`~/build/musicindex/docs/adr/`). Read them first.

The working tree has the change of `play-button-task-001.md`, which is not committed. Keep it. The binding is at
musicindex-lib `f69cad9` and is built.

## Goal

The queue screen has a bar at its lower edge with the button **Add a Random Album**. Each tap adds one album of the
Library at the end of **Queue**. The addition pill with the cover and the title of the album shows above the bar.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Selection of the album | reuse | `app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt` | Its `LibraryModel` has `randomAlbum` of the binding |
| Queue GUIDs and the addition | reuse | `app/src/main/java/org/rainbrook/rainbrook/player/PlaybackCenter.kt` | `PlaybackQueue.feedGuids` and `addToUpNext` with no state |
| Queue screen | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/UpNextSheet.kt` | It has the selection bar and the pill |
| Addition pill | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/UndoPill.kt` | It gets an optional cover |
| Cover | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/TrackArtwork.kt` | The one cover loader of the app |

If a path of this table is not correct, find the component and correct the row.

## Changes

1. `PlaybackCenter.feedGuids()` gives `PlaybackQueue.feedGuids()`.
2. `LibraryContent` gets the function that selects the album: `LibraryModel.randomAlbum(queueFeedGuids, seed)`. The button is
   active when the call with a fixed seed is not null. The state changes when the Library or the queue changes. Do not
   call it again at each recomposition.
3. A tap calls it with a new random seed. The tracks of the `LibraryRelease` become items through `LibraryTrack.playItem()`, in the
   sequence of the release. `PlaybackCenter.addToUpNext(items, UpNextPlace.END)` adds them, with no playback state, so
   the tap never starts the playback.
4. After the addition, `LibraryContent` shows the pill of `AddedTo.UpNextAlbum(title)`. `selected` and `added` have the count of
   the added tracks. The undo is `KeptAddition.UpNext` with the item IDs of this album, so **Undo** removes only this album.
5. The pill shows the cover of the album before the text, at 32 dp with rounded corners. The cover source is `keyCoverSource` of
   the feed GUID. Each other pill has no cover, also a pill that replaces this one. A release with no cover shows the
   usual placeholder of a release. TalkBack reads only the text.
6. The bar is below the list, where `QueueSelectionBar` is. In Select mode the selection bar replaces it. The bar uses the
   background, the divider and the padding of `QueueSelectionBar`. It has one centered text button with the glyph
   `add_default` and the text. The minimum height is 48 dp. The bar does not move after a tap and also shows with an empty
   **Queue**. When no album is available, the button is inactive and stays in its position.
7. The pill stays in the box of the list, so it floats above the bar and does not cover it.

## Words

| Name | English | French |
| --- | --- | --- |
| `add_random_album` | Add a Random Album | Ajouter un album au hasard |

The binding gives the text of the pill. Do not write it in Kotlin. `values-fr-rCA` has only the texts that differ.

## Rules

- Do not commit. Leave the change in the working tree.
- Write each comment in Simplified Technical English (`~/.agents/skills/asd-ste100/SKILL.md`).
- Write no queue rule and no selection rule in Kotlin.
- Do not change `AGENTS.md`, `scripts/build-musicindex-ffi.sh` or a record.
- Put no large file in `/tmp`.

## Mechanical acceptance criteria

1. `PillCasesTest` reads the destination `up_next_album`, and all cases pass.
2. A test of `LibraryContent` adds two albums, one after the other. The pill has the title and the cover of the second album. **Undo**
   removes only the second album from **Queue**. An album with one track also shows the pill.
3. A test proves that the addition to an empty, stopped queue gives no current item.
4. A test proves that no album is available after each album of the Library is in **Queue**, and that one is available again after
   **Clear**.
5. A Robolectric test of `UpNextSheet` proves these items: the active and the inactive button, the tap, the same position of the
   button before and after the pill and the new rows show, no overlap of the pill and the bar, and no bar in Select mode.
6. A test proves that a usual pill has no cover.
7. All unit tests pass. Run them with this command, from the repository root:

```bash
env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --offline --project-cache-dir build/gradle-home/project-cache testDebugUnitTest
```

## Visual acceptance criteria

A person examines these on the screenshots. The gate is open until then.

- The bar with the pill after two taps, in English and French, and the inactive button.
