# Play Button Task 001: The Play Button, Shuffle And The Header Of Queue

Owner: Rainbrook ADR 0034 (`~/build/xcode/rainbrook/docs/adr/0034-the-playback-queue.md`), §The Play button of a page,
§Shuffle on a page and §Shuffle on the queue screen. Read these sections first. They apply to this app.
Also musicindex ADR 0166 R-PAGEHEADER-3 items 7 and 8, ADR 0169 R-SINGLES-6 items 2 and 7, and ADR 0171 R-QUEUELOOK-3.

## Goal

A tap on the large **Play** of a page starts the page and empties **Queue**, with the undo pill. A long press on it
opens a menu with **Play**, **Play Next** and **Add to Queue**. A setting selects the action of the tap. The page of a
group of singles gets **Shuffle**. The header of **Queue** on the queue screen gets **Shuffle**.

**Add a Random Album** is not in this task. `play-button-task-002.md` has it.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Queue rules, idle start, undo | reuse | `app/src/main/java/org/rainbrook/rainbrook/player/PlaybackCenter.kt` | `StartContext.clearUpNext`, `startIfIdle` and `ShuffleUpNext` of the binding hold the rules |
| Page queue value | extend | `app/src/main/java/org/rainbrook/rainbrook/page/PageQueue.kt` | It gets the action, so each page keeps one play callback |
| Page action row | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/PageHeader.kt` | All pages with a Play button use it |
| Shuffle order | extend | `app/src/main/java/org/rainbrook/rainbrook/page/PageHeaderText.kt` | `shuffleOrder` of the binding now takes a `ShuffleKey` for each track |
| Setting store | extend | `app/src/main/java/org/rainbrook/rainbrook/player/QueueSettingsStore.kt` | It holds the playback settings |
| Setting row | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/SettingsScreens.kt` | `CardMenuRow`, as **At end of queue** |
| Undo pill | reuse | `app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt` | `removedFromUpNext` and `addedToUpNext` give the pills |
| Queue screen header | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/UpNextSheet.kt` | It has **Clear** |

## Changes

1. `PageQueue` gets `action: PageQueueAction = PageQueueAction.TRACK`. The enum has `TRACK` (a tap on one row, which
   keeps **Queue**), `PLAY`, `PLAY_NEXT` and `ADD_TO_QUEUE`. Give the enum that the setting uses its own type,
   `PlayButtonAction` (`PLAY`, `PLAY_NEXT`, `ADD_TO_QUEUE`), in the package `player`. Use one conversion between them, or
   one type with a nullable value in `PageQueue`. Select the simpler one.
2. `AppFrame.playQueue` and `MainActivity.playQueue`:
   - A row tap: `StartContext` with `clearUpNext = false`, as now.
   - `PLAY`: `StartContext` with `clearUpNext = true`. The current item starts. A result `QueueResult.Removed` goes to
     `libraryContent.removedFromUpNext(items)`, after `libraryContent.action()`. With an empty **Queue**, no pill shows.
   - `PLAY_NEXT` and `ADD_TO_QUEUE`: `PlaybackCenter.addToUpNext` with the present `PlaybackState` as `startIfIdle`.
     A result `Play(item)` starts the item through `onPlayQueueItem`, with `libraryContent.action()` and with no pill.
     Each other result shows the pill of `addedToUpNext`, as ⋯ does now.
   - ⋯ and the rows call `addToUpNext` with no state. They never start the playback.
   - The pages of `playArtistQueue` keep their filter of the playable items.
3. `PageHeaderContent.onPlay` gets the selected `PlayButtonAction`. Each page gives its tracks with that action through
   its present `onPlay` callback. The pages are the release, show, artist, name-only artist, public playlist and
   personal playlist page, and also the private release page and the Library show page. **Shuffle** of each page uses
   `PLAY`.
4. `PageActionRow` for the Play button:
   - The tap action is the setting. The text and the glyph are those of the setting: `play_arrow_fill1` for **Play**, and
     the glyphs of `PageMenuItem.PLAY_NEXT` and `PageMenuItem.ADD_TO_QUEUE` for the other two.
   - A long press opens a `DropdownMenu` with the three actions in the sequence Play, Play Next, Add to Queue, each with
     its glyph. The menu is the same for each value of the setting.
   - The Material 3 `Button` has no long press. Use a `Surface` with `combinedClickable`, and keep the look of `Button`:
     `ButtonDefaults` colors, shape, content padding, text style, disabled colors, and the minimum size of now. The role
     is Button. TalkBack gets the three actions as custom actions, and the long press has a label.
   - A page that cannot play has an inactive button with no menu, no long press and no custom actions.
   - A long text wraps to two lines, centered. The button must not make the two round buttons smaller than 48 dp, also
     with "Ajouter à la file d’attente" at 360 dp and with a font scale of 2.
   - "Play N Singles" uses its own label, has no menu and ignores the setting. Its tap uses `PLAY`.
5. `SinglesScreen` gets **Shuffle**, with the same read of the tracks and the same guard `reading` as the play button.
6. `inShuffleOrder(seed)` gives `ShuffleKey(artist = item.artist, release = item.feedGuid)` for each track. The app has no
   order rule. If `ShuffleKey` has other parameter names, use the names of the binding.
7. The setting: `QueueSettingsStore` stores the key `rainbrook.queue.playButton` with the values `play`, `playNext` and
   `addToQueue`. An unknown or missing value gives **Play**. `PlaybackCenter` gives it as a `StateFlow`, as `endAction`, so
   a change applies immediately on each page. The row in `PlaybackSettingsScreen` is directly after **At end of queue**.
8. The queue screen: the header of **Queue** gets the text button **Shuffle** at the left of **Clear**. It shows when
   **Clear** shows, and it is active only when `PlaybackQueue.canShuffleUpNext()` is true. `UpNextSheet` gets that value
   as a parameter. A tap sends `QueueEvent.ShuffleUpNext` with a random seed. In Select mode the two buttons do not show.
   At a large font scale (`stacksBars()`), the two buttons are below the heading, so no text is cut off.

## Words

| Name | English | French |
| --- | --- | --- |
| `play_button` | Play button | Bouton de lecture |
| `play_button_help` | Sets what a tap on the large button of a page does. Press and hold the button to choose Play, Play Next or Add to Queue. | Définit l’action du grand bouton d’une page. Maintenez le bouton appuyé pour choisir Lire, Lire ensuite ou Ajouter à la file d’attente. |

The label of the long press for TalkBack uses an existing word if one fits, for example the text of the ⋯ button. The
other words are in `strings.xml` now: `action_play`, `play_next`, `add_to_queue`, `shuffle` and `clear`. `values-fr-rCA` has only the
texts that differ from `values-fr`.

## Rules

- Do not commit. Leave the change in the working tree.
- Write each comment in Simplified Technical English (`~/.agents/skills/asd-ste100/SKILL.md`).
- Write no queue rule and no order rule in Kotlin.
- Do not change `AGENTS.md`, `scripts/build-musicindex-ffi.sh` or a record.
- Put no large file in `/tmp`.

## Mechanical acceptance criteria

1. A unit test starts a page with `PLAY` and two items in **Queue**. It proves that **Queue** is empty and that the result
   gives the removed items. `RestoreUpNext` then puts them back, and the new context continues.
2. A unit test proves that a row tap keeps **Queue**.
3. A unit test proves that `addToUpNext` with a stopped state and an empty queue gives the item to start, and that the
   call with no state gives none.
4. A unit test proves that the store reads **Play** for a missing and for an unknown value, and keeps each of the values.
5. Robolectric tests of the action row prove: the text for each value of the setting, the action of a tap, the three
   menu items after a long press and their actions, the three custom actions, an inactive button with no menu, and
   "Play N Singles" with no menu and no change from the setting.
6. A Robolectric test proves at 360 dp, in French, at the font scales 1 and 2, that the two round buttons are 48 dp wide.
7. A Robolectric test of the queue screen proves the place, the inactive state, the event and the Select mode of
   **Shuffle**.
8. A test of the singles page proves that **Shuffle** gives all singles with the action `PLAY`.
9. The existing tests pass.

Run the tests with this command, from the repository root:

```bash
env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --offline --project-cache-dir build/gradle-home/project-cache testDebugUnitTest
```

## Visual acceptance criteria

A person examines these on the screenshots. The gate is open until then.

- The button with each of its three texts, the open menu, the setting row and the header of **Queue**, in English and French.
- The button has the look of the earlier button.

## Operator choices

- Open for the operator: no pill when an addition of the Play button starts the playback, and no undo for **Shuffle** of **Queue**.
  The orchestrator selected these on 2026-12-29.
