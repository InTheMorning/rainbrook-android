# List Sort Task 001: Each List Has The Sort And The View Of The Crate

Owner: musicindex ADR 0122 R-CLIENT-6, R-CLIENT-7 and "The Phone Lists", and ADR 0169 R-SINGLES-5 and R-SINGLES-6. The files
are in `/home/citizen/build/musicindex/docs/adr/`. Read these rules first. Do not change that repository. The records
`../musicindex-lib/docs/tasks/phone-lists-task-001.md` to `003.md` give the behavior of the binding.
Status: complete.

## Goal

Each list that has a sort or a view shows one menu that the crate gives. Each kind of list keeps its own selection through a
cold start.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Section list | extend | app/src/main/java/org/rainbrook/rainbrook/ui/ReleaseSections.kt | It draws the headings and the rows. It gets the menu and the tiles. |
| Browse menu | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRoot.kt | It has the menu **View** and the menu of the sort. |
| Tiles | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/LibraryTiles.kt | `LibraryTileRow` and `LibraryTile` draw tiles for each list. |
| Release tiles of a list | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SinglesGroups.kt | `RecentFeedTile` and `SinglesGroupTile` draw a row of the index as a tile. |
| View store | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryViewStore.kt | It has the preferences pattern for the stored view. |
| Artist list model | extend | app/src/main/java/org/rainbrook/rainbrook/search/ArtistBrowseModel.kt | It has a sort that is not stored. |
| Letter rail | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LetterRail.kt | The rail functions get the direction. |
| Personal playlist | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PersonalPlaylists.kt | It has the drag of a row and gets **Reverse order**. |

## Rules

1. One object of the application holds the current `ListSelections` as a `StateFlow`. It stores the bytes of `write` under one
   new key in the preferences `rainbrook`, and reads them with `readListSelections`. `browseLayout` is Rows. Do not take over
   the stored view of the Library **Releases**. Browse does not share that view after this task.
2. Send `Lists` to each `RecentFeedsList`, `ArtistBrowseList` and `FeedPage` before its open event, and after each change.
   This includes the artist name page, the Backstage pages, and a model that a node change makes.
3. Send `RecentFeedsEvent.NodeOptions` to each `RecentFeedsList` when the options are known, and again after a node change.
   `ArtistBrowseList` gets the same `NodeOptions` record.
4. The app has no sort rule, no list of entries and no text of its own for these menus. `menu` gives the groups, the entries,
   the check marks, the current sort name and the accessible name. With `menu` equal to null, no menu shows and no empty space
   stays. A group with no entries does not show.
5. Write one composable for the menu, and use it for each list and each section. The trigger shows the name of the current
   sort and the glyph of the current view. Its accessible name is `accessibleName`. The touch target is 48 dp.
6. In a section heading, the menu is at the right edge. The title and the count can wrap or get an ellipsis, and the
   trigger stays complete at 320 dp and with a font scale of 2.
7. A selection changes the shown sequence and the shown view immediately. The scroll position goes to the start of the list
   that changed. On an artist page, the page does not move away from the heading of the section.
8. `rows` and `order` are indexes in the source rows. Play, Shuffle, the downloads, ⋯ and the queue of an artist page and of a
   show page use the source rows, and not the shown sequence. "Play n Singles" of the page of a group of singles plays the
   shown sequence (ADR 0169 R-SINGLES-6 item 2).
9. A tap on a row of a sorted list acts on the item of that row. Take care with each use of a list index: the row key, the
   play start, the selection of tracks, the early covers and `rememberSinglesScroll`. A line of tiles has more than one item,
   so `rememberSinglesScroll` must count lines.
10. The lists and their views:
    - The sections of an artist page, a Backstage page and an artist name page: Rows and Tiles.
    - The page of a group of singles, with `singlesPageList`: Rows and Tiles.
    - Browse **Releases**, **Podcasts**, **Artists** and **Backstage**: Rows and Tiles. A tile of an artist uses
      `EntityArtworkInput`, as the Library artist tile.
    - The episodes of a public show page, with `FeedPageView.episodes`, and of a Library show page, with
      `libraryEpisodesList`: Rows only.
11. A tile has the same tap, the same marks and the same TalkBack text as the row of that item. A tile has no ⋯ button. A long
    press and the custom actions of TalkBack give the items of ⋯, when the row has ⋯ (Rainbrook ADR 0044 item 13).
12. The letter headings, the groups and the rail show only when the view of the binding has them. With Z to A, give `reverse` to
    the four rail functions. In Tiles, a letter starts a new line of tiles, as in the Library.
13. A personal playlist has **Reverse order** in ⋯ from `pageActions` and `pageReverseItem`. `canMoveRows` tells if the drag
    handle and the move actions of TalkBack show. The queue of the page uses the shown sequence, as a release page does with
    the reverse.
14. Delete the state, the strings and the functions that no code uses after this, in each language folder.

## Files

Change only the files of the table, the models and pages that open these lists, the string files and the tests in
`app/src/test`. Do not change `AGENTS.md`, an ADR or `scripts/`. If the binding does not have a value that a rule needs, stop
and report. Do not write a new shown word.

## Acceptance criteria

### Mechanical

1. A test: a selected sort and view stay after a new store object reads the preferences. Unknown bytes give the defaults.
2. A test: each model sends `Lists` before the first request, and a change of the sort sends one new first request. A change
   of the view sends no request.
3. A test: Browse **Releases** and the Library **Releases** keep different views.
4. Compose tests: a section heading has the menu with its two groups. A selection of Oldest changes only that section.
   **Tiles** draws tiles. A list with one row has no menu.
5. A test: after a sort of a section and of the episodes, a tap on the first row opens or plays the correct item, and Play of
   the page starts with the first source row.
6. A test: "Play n Singles" uses the shown sequence.
7. Tests of the rail with Z to A: the first letter is Z, and the last position is `#`.
8. A test: a reversed personal playlist has no drag handle and no move action. After the reverse goes off, they come back.
9. A test of `rememberSinglesScroll` with tiles in the first section.
10. `LanguageTest` passes, and no unused string stays.

### Visual

1. An artist page shows the menu in each section heading at 320 dp, in Rows and in Tiles.
2. Browse **Artists** in Tiles with Z to A is easy to read, and the rail does not cover a tile.

## Checks

Run the focused unit tests from the repository root with this command, and replace NAME:

```sh
env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --offline :app:testDebugUnitTest --tests 'NAME'
```

Then run all unit tests one time. Do not run `scripts/check.sh`. Do not start an emulator. Write comments in Simplified
Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`). Read
`/home/citizen/.agents/skills/drunk-user-design/SKILL.md` before you change a screen. Do not commit. Do not make a test weaker.
Put files of more than 100 MB in `build/`. If a rule has a problem, complete the other rules first, then report the problem. At the end, report the changed files, the
tests and each rule that is not complete.
