# Player Line Task 002: The Title And Each Text Line Of The Player Open A Page

Owner: musicindex ADR 0173 R-PLAYERLINK-1 to R-PLAYERLINK-7 (operator decision, 2026-12-29).
The binding is at musicindex-lib `55aad3e99da15099f1bf59dc4273a76a050d8c1b` and is built.

## Goal

A tap on the title of the top bar, the title line, the artist line or the third line of the player opens its page.
The binding gives each route and each accent flag. The app selects no route and no color.

## Files to read

- `/home/citizen/.agents/skills/asd-ste100/SKILL.md` for each comment and text
- `/home/citizen/build/musicindex/docs/adr/0173-the-artist-and-album-lines-of-the-phone-player-open-their-pages.md`
- `/home/citizen/build/musicindex-lib/docs/tasks/player-line-task-003.md` and `ffi/src/player.rs` in that repository
- `docs/tasks/player-line-task-001.md`, the first part of this work

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Queue of a page | extend | `app/src/main/java/org/rainbrook/rainbrook/page/PageQueue.kt` | It makes `StartContext` |
| Page of a row target | reuse | `app/src/main/java/org/rainbrook/rainbrook/search/RowRoute.kt` | `SearchListRowTarget.open` opens each target |
| Open from the player | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt` | `openInformationTarget` closes the player and opens a target |
| Inputs of the lines | extend | `app/src/main/java/org/rainbrook/rainbrook/boost/AutoBoostModel.kt` | `PlayInfo.lines` calls `playerLines` |
| Text line with a tap | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerScreen.kt` | `PlayerTextLine` has the color, the role and the touch area |
| Top bar title | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/SmallBarTitle.kt` | It draws the title and the subtitle |
| Page value of the app | new | `app/src/main/java/org/rainbrook/rainbrook/navigation/ContextPage.kt` | Searched `navigation/`, `page/` and `search/`: no code changes a `Page` into a stored value |

## Rules

### The page of a queue context

1. `PageQueue` gets `page: QueuePage? = null`, and `startContext` gives it to `QueueEvent.StartContext`.
2. `ContextPage.kt` has `Page.contextPage(title: String): QueuePage?` with a `when` that names each page that can start a
   queue. `title` is the title of the context.
   - `Release`: `Target(Release)`, with no track GUID. `Podcast`: `Target(Show)`, also for an episode page. `Playlist`:
     `Target(Playlist)`. `Curator`, `ArtistPublisher` and `ArtistName`: the target of the same name, with the name of the page.
   - `PersonalPlaylist`: `App("playlist:ID")`. `PrivateRelease`: `App("private:KEY")`. `LibraryShow`: `App("show:GUID")`.
     The key or ID is the full text after the first colon.
   - Each other page: `null`.
3. The same file has the opposite function: `App` value and title to a `Page`, and `null` for a value that it cannot read.
   No list of the Library starts a queue now, so no value is necessary for the Library root.
4. `AppFrame` gives the page in one location: the `onPlay` of each page entry adds `page.contextPage(title)` when the queue has no page.
   Do not add the page at each call of `PageQueue(...)`.
5. `SinglesScreen` gives `QueuePage.Target(allTarget)` in its `PageQueue`.

### The top bar

6. `sourceName` gets `queue.contextPage` and the `StationKind` of the station that is the source, also while that station is
   stopped or paused. A context page counts only when the context title counts.
7. When `SourceName.page` is an `App` value that the app cannot read, the title stays plain. Also when its playlist or
   private release does not exist now, or the Library does not have the show now.
8. A tap closes the player and opens the page in the present destination. When the top page of the present stack already gives
   the same `contextPage`, the tap only closes the player. A `Search` target starts the search, as in `SinglesScreen`.
9. The title and the subtitle are one touch area with a height of at least 48 dp. The top bar keeps its height. With
   `pageAccent`, the title has the color `primary`. The subtitle keeps its color.

### The lines

10. `PlayInfo` gets the track GUID from `playerSongTrack`, with the same parameters as `playerSongFeed`, and `lines` gives it to
    `PlayerLinesInput.trackGuid`.
11. `PlayerLines.artist` and `PlayerLines.title` are `SearchListRowTarget`. `PlayerScreen` gets one callback for the two, in place
    of `onArtist`, and `AppFrame` opens the target as `openInformationTarget` does. `onRelease` stays.
12. While the player shows a song of an episode, the title line and the artist line show the song, and the routes are those of the
    episode. The two lines are then plain, with no route. Choice of this session, open for the operator. The third line keeps the show.
    Do this in one function with a unit test. The accurate signal is that the shown title is a song of `PlaybackCenter.episodeSongs`
    (`currentIndex`), not a comparison of texts, if that is possible.
13. The third line shows `PlayerLines.showTitle` when it has a value. Else it shows `PlayInfo.albumText`, as now.
14. The text block already keeps the height of the third line. No control moves when the show title arrives (musicindex ADR 0165
    R-VIDEO-4).
15. The title line with a route is a button for TalkBack, with a touch area of at least 48 dp that extends up and does not change
    the layout. Its color is `onSurface` as now, and `primary` with `titleAccent`. A title with no route has no role and no tap,
    but it still keeps the taps on its text from the artist line, as now.
16. A tap on a line when the top page is already the same page only closes the player.
17. Add no new shown word. Correct each comment that says that the title has no action. The mini player does not change.

## Checks

Mechanical:

1. `PlayerLineCasesTest` reads the new keys `expected_track`, `title`, `title_accent` and `show_title`, and the new form of `artist`.
   It compares the full `PlayerLines` value.
2. A test sends each page of rule 2 through `contextPage` and back. An unknown value and an empty key give no page.
3. A test of `PageQueue.startContext` finds the page in the `QueueView.contextPage`, for a start from a page and from a group of singles.
4. A model test: the title route of an indexed track before the feed read, of an episode, of a live song before and after the
   feed read, and of a private track (none).
5. A test for rule 12, with a song and between two songs.
6. A screen test with fixed data taps the top bar title and each of the three lines, and finds the correct target. It examines the role
   and the color for a line with a route, with an accent flag and with no route (R-PLAYERLINK-2 and R-PLAYERLINK-3).
7. A screen test: the seek row has the same position before and after the show title of an episode arrives.
8. A test for rule 8: the same top page gives no second entry in the stack.

Visual, on the emulator and on a phone: the visual checks of ADR 0173. Report them as open.

- Do not commit. Do not change `docs/`, `AGENTS.md`, `scripts/`, `.claude/` or a different repository.
- Put temporary files of more than 100 MB in `build/`, and delete your temporary files.
- Run the focused unit tests only. The main session runs `scripts/check.sh`.
- Gradle command: `env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process ./gradlew --offline --project-cache-dir build/gradle-project-cache testDebugUnitTest --tests 'CLASS'`

## Open for the operator

- During a song of an episode, the title line and the artist line are plain (rule 12).
- The context of a group of singles opens the artist page at its top, not at the section **Singles**. The stored target
  is the same as for a start from the artist page.
