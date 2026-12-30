# Queue Bar Task 001: The Tool Bar Of The Queue Sheet

Owners:

- musicindex ADR 0171 R-QUEUELOOK-3 and R-QUEUESELECT-1 (musicindex `70b5a77`)
- Rainbrook ADR 0034 §The tool bar of the queue screen and §Add more from the album or the artist (Rainbrook `be90926`)

Operator decision, 2026-12-29. The binding is at musicindex-lib `f342652ca3008fa0e4d71d4d00ca8c692348ce2e` and is built.

## Goal

The bar at the lower edge of the **Queue** sheet has the tools **Random Album**, **More from…** and **History**. History
leaves the list and gets its own sheet. The binding selects the album and the artist release. The app selects nothing.

## Files to read

- `/home/citizen/.agents/skills/asd-ste100/SKILL.md` for each comment and text
- `git -C /home/citizen/build/xcode/rainbrook show be90926:docs/adr/0034-the-playback-queue.md`, the two sections above
- `git -C /home/citizen/build/xcode/rainbrook show be90926:Rainbrook/QueueView.swift`, the example of the iPhone
- `git -C /home/citizen/build/musicindex-lib show f342652:docs/tasks/queue-task-more-from-001.md`
- `vendor/musicindex-ffi/kotlin/`: `queueMore`, `QueueMore`, `QueueMoreAlbum`, `queueMoreTracks`

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Queue sheet | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/UpNextSheet.kt` | It has the bottom bar, the rows and the Select mode |
| Album addition with its pill | extend | `app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt` | `addRandomAlbum` adds an album and shows the pill |
| Read of a release | reuse | `app/src/main/java/org/rainbrook/rainbrook/page/PageModels.kt` | `readRelease` reads a release page |
| Row actions of the Library | extend | `app/src/main/java/org/rainbrook/rainbrook/library/LibraryRowModel.kt` | It has the page reads and the failure text |
| Queue of the player | extend | `app/src/main/java/org/rainbrook/rainbrook/player/PlaybackCenter.kt` | It holds the `PlaybackQueue` |
| Limit of the font scale | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt` | `TabLabel` limits the font scale of a tab |
| Title of the album | reuse | `app/src/main/java/org/rainbrook/rainbrook/boost/AutoBoostModel.kt` | `PlayInfo.albumText` gives the title |
| Icons `casino`, `history`, `artist` | new | `app/src/main/res/drawable/casino_default.xml` | Searched `app/src/main/res/drawable`: no such symbol. They exist now |
| Icon of the album | new | `app/src/main/res/drawable/album_square.xml` | Searched `app/src/main/res/drawable` and musicindex-assets: no disc in a square. It exists now |

## Rules

### The bar

1. `QueueToolBar` replaces `RandomAlbumBar`, with the test tag `queue-tool-bar`. It has three tools with the same width, from
   left to right. Each tool has an icon of 24 dp above its text, and a touch area of at least 48 dp for the full tool.
   The text is centered and can wrap. All tools have the same height, and the icons stay on one line.
2. Tools: `casino_default` with **Random Album**, `album_square` with **More from…**, `history_default` with **History**.
   An active tool has the color `primary`. A tool that is not available stays in its position with the usual
   color of an inactive `TextButton`.
3. The texts use `labelMedium`. Limit the font scale of the tool texts to 1.5, in the same way as `TabLabel`.
   At 360 dp in `en` and `fr`, no word breaks in the middle and no text is cut. This applies also at the font scale 2.
4. TalkBack says "Add a Random Album" (`add_random_album`) for the first tool, and not also "Random Album". Each tool has
   the role Button.
5. The bar does not move after a tap or when Queue changes. The pill floats above the bar, as now.
6. In Select mode the batch bar replaces the bar, as now.
7. **History** is not active when no row has the section `HISTORY`.

### More from…

8. `AppFrame` calculates `QueueMore` as it calculates `canAddRandomAlbum`: again after each change of the queue, the
   Library releases or the album title. The album title is `playInfo.albumText(track?.album)` of the player. Use it only when
   it is that of the current queue item. A station or a live item can play while the queue has a current item, and the title is
   then `null`.
9. `PlaybackCenter` gives its `PlaybackQueue` to `LibraryModel.queueMore` through one small function. The queue object of the
   binding has its own lock. Do not make a copy of the queue. Call the Library model on the dispatcher of its `ListRunner`, as
   `randomAlbum` does.
10. The tool is not active when `album` and `artistRelease` are both `null`.
11. A tap opens a `DropdownMenu` with **More from “ALBUM”** (icon `album_square`), or **More from This Album** with no title, then
    **More from ARTIST** (icon `artist_default`). ARTIST is `artistRelease.artist`. An item that is `null` does not show. A long
    title wraps, and the menu shows the full title.
12. Each tap on an item calls `queueMore` again, as the binding asks, and uses the new result. If the queue changes during the
    call, do it again, as `addRandomAlbum` does. If the current track is no longer that of the menu, still use the album of the
    menu: keep the `QueueMoreAlbum` of the tap. The artist item always uses the new result, and does nothing with no release.
13. The album item adds `queueMoreTracks(release.tracks, trackGuid)`. The artist item adds all tracks of `artistRelease`.
    The items get new IDs (`PlaybackCenter.addToUpNext` with `END` does this). No playback starts.
14. Each addition shows the same album pill as `addRandomAlbum`, with the title and the cover of the release. Move the common
    part of `addRandomAlbum` to one function. An addition of zero tracks shows no pill.
15. With no `release`, the app reads the album: `PageModels.readRelease` with the group `MUSIC` and `showAll = true`, then
    `libraryAddItems(LibraryAddTarget.ReleaseFeed(...), page)`. This belongs in `LibraryRowModel`.
    - During the read, a small `CircularProgressIndicator` with `loadingLabel()` replaces the icon of **More from…** in the same
      24 dp, and the tool does not accept a tap. Nothing moves.
    - An empty result of `queueMoreTracks` shows "This release has no other tracks."
    - A failed read shows the text of the page state, or `index_not_available`.
    - The text shows at the top of the bar, above the tools, as `RowFailureText` does (the color and `politeLiveRegion()`).
      It goes away at the next tap on **Random Album** or **More from…**, when the current track changes, and when the sheet closes.
      Share the drawing with `RowFailureText`. A text of the bar does not show in a row, and a failure of a row does not show in the bar.
    - When the sheet closes during the read, the addition continues.

### The list and the History sheet

16. The list has only the current row, **Queue** and **Next from**. Remove the History section and its early covers.
17. **History** opens a second `ModalBottomSheet` above the first, with the title **History** and **Done**. It has no **Select**.
    Its rows are those that the list had: `QueueTrackRow` with the place `HISTORY`, newest first, with their early covers. A tap on
    a row plays it with `QueueEvent.PlayRow`, and the sheet stays open. Back and **Done** close only this sheet.
18. The History sheet shows the pill at its lower edge. While it is open, the first sheet does not draw the pill.
19. **Select** is not active when Queue and Next from have no row. The rows of the history do not count.

### The texts

20. Add these strings with a comment that names musicindex ADR 0171, and keep `add_random_album`. `values-fr-rCA` needs no entry.

| Name | en | fr |
| --- | --- | --- |
| `random_album` | Random Album | Album au hasard |
| `more_from` | More from… | Continuer avec… |
| `more_from_album` | More from “%1$s” | Continuer avec « %1$s » |
| `more_from_this_album` | More from This Album | Continuer avec cet album |
| `more_from_artist` | More from %1$s | Continuer avec %1$s |
| `release_no_other_tracks` | This release has no other tracks. | Cette sortie n’a pas d’autres pistes. |

musicindex ADR 0171 R-QUEUELOOK-3 item 7 owns the French texts of **More from…** (`queue-bar-task-002.md`).
The French quotation marks have a no-break space (U+00A0) on the inner side. `history` exists.

### The title of a queue from a group of singles

21. A queue from a group of singles keeps an `App` page value with the section, as Rainbrook `a4502cd` does. The title of the
    player then opens the artist page at **Singles** (musicindex ADR 0173 R-PLAYERLINK-5 item 1). The main session made this part.

## Checks

Mechanical, in `app/src/test`:

1. `UpNextSheetTest`: the list has no history row and no heading **History**. **History** opens the sheet with the rows, newest
   first, and the sheet has no **Select**. A tap on a row there sends `PlayRow` with the section `HISTORY`.
2. `UpNextSheetTest`: no tool bar in Select mode. **Select** is not active with only history rows. The three tools have the
   same width and keep their bounds after a tap. This replaces the present test of the random album bar in the two languages.
3. `UpNextSheetTest`: the menu has the two items, the item with no title, and no item for a `null`. With an empty `QueueMore`, the tool is
   not active. During a read, the bounds do not change. The error text shows above the tools.
4. `UpNextSheetTest`: at 360 dp with the font scales 1 and 2, in `en` and `fr`, no tool text is cut or breaks in a word.
5. `LibraryContentTest`: the album item adds the other tracks at the end in their sequence and shows the album pill. A second tap on the
   artist item adds the next release.
6. `LibraryRowModelTest`: a read adds the other tracks. A release with only the current track and a failed read give their texts.
7. `LibraryCasesTest`: run the key `queue_more` of `library-list-cases.json`, as `runQueueMoreCases` of
   `git -C /home/citizen/build/musicindex-lib show f342652:ffi/tests/kotlin/library/LibraryCases.kt` does.
8. `ContextPageTest`: the two values open the artist page at **Singles**, also when the same artist page is the top page.

Put screenshots of the sheet in `build/shots/queue-bar/`, with the names of the state and the language, as the present test does:
the bar, the menu, the History sheet, Select mode and an empty queue.

Run the focused tests with
`env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process ./gradlew --offline -q --project-cache-dir build/gradle-project-cache :app:testDebugUnitTest --tests '*UpNextSheetTest*'`
and the names of the other tests. If Gradle cannot start in your sandbox, report it. The main session runs the gate.

Visual, for the operator (open): the three tools are readable on a small phone in English and in French, and with large text.

## Limits

- Do not commit. Do not change `AGENTS.md`, an ADR, the pin or `vendor/`.
- Delete code and strings that no entry point uses after the change. Use the disk and not `/tmp` for a large file.
