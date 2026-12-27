# Player Line Task 001: The Artist Line And The Album Line Open Their Pages

Owner: musicindex ADR 0173 R-PLAYERLINK-1 to R-PLAYERLINK-4.
Status: done. The three visual checks and rule 6 are open.

## Goal

A tap on the artist line of the player opens the artist page, and a tap on the album line opens the release page.
The binding gives the route and the accent flag of each line. The app selects no route and no color.

## Files to read

- `/home/citizen/.agents/skills/asd-ste100/SKILL.md` for each comment and text
- `/home/citizen/.agents/skills/drunk-user-design/SKILL.md`
- `/home/citizen/build/musicindex/docs/adr/0173-the-artist-and-album-lines-of-the-phone-player-open-their-pages.md`
- `boost/AutoBoostModel.kt` (`PlayInfo`, `playInfo`, `playingSource`, `playFeed`), `boost/BoostShowSource.kt` (`BoostFeeds`)
- `player/LiveDisplay.kt`, `PlaybackService.kt` (the comparison before "Show:"), `cover/CoverMetadata.kt`, `relay/ShownTrack.kt`
- `ui/PlayerScreen.kt`, `ui/PlayerLayout.kt`, `ui/AppFrame.kt` (`onInfoAction`), `ui/LibraryRoot.kt` (`openArtist`)
- `~/build/xcode/rainbrook/Rainbrook/PlayerView.swift` lines 165 to 215 for the look

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Feed read | reuse | app/src/main/java/org/rainbrook/rainbrook/boost/AutoBoostModel.kt | `playFeed` gives a feed only for the status 200. |
| Kept feeds of the live songs | extend | app/src/main/java/org/rainbrook/rainbrook/boost/BoostShowSource.kt | `BoostFeeds` reads the feed of each payload one time. |
| Inputs of the player | extend | app/src/main/java/org/rainbrook/rainbrook/boost/AutoBoostModel.kt | `PlayInfo` gives the same song to the Info menu and to the lines. |
| Shown track | extend | app/src/main/java/org/rainbrook/rainbrook/relay/ShownTrack.kt | It gets the album. |
| Metadata of a live stream | extend | app/src/main/java/org/rainbrook/rainbrook/player/LiveDisplay.kt | It gets the album of `TrackLines`. |
| Artist page of a route | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LibraryRoot.kt | `openArtist` maps `LibraryArtistRoute` to a page. |
| Release page of a route | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt | `libraryReleasePage` selects the page of the group. |

## Rules

1. `PlayInfo` gets three fields: the result of `playerSongFeed`, the feed of that song, and `isLiveStream`.
   One function calls `playerLines` with the title and the artist text of the screen.
2. A queue play gives `playerSongFeed(item, null)` and `source.feed`.
3. A station or a live item gives `playerSongFeed(null, payload)`. The payload is the one that `playInfo` uses now for
   `trackSongSelect`. The feed is the kept feed of `BoostFeeds` for that feed GUID. The feed of the live item itself
   (`liveFeed`) is not the feed of the song, so do not use it here.
4. `BoostFeeds` calls the model after a read that succeeds, so the lines change without a new event. Do not add a
   second read. A failed read gives no feed, and the subsequent payload with that feed GUID can read again, as now.
5. The album of a live stream comes from `TrackLines.album`, through `setAlbumTitle` of the Media3 metadata. The service
   also compares the album before it decides that the metadata did not change.
6. The album line (choice of the sessions `rainbrook` and `android`, open for the operator):
   - A live stream shows only `TrackLines.album` (Rainbrook ADR 0019). With no album, there is no line, also when
     `PlayerLines.release` is present. The Info menu keeps the release entry.
   - A queue item of the group music shows `PlayFeed.title` after the read. Use the title only when `PlayFeed.feedGuid`
     is equal to the feed GUID of the item. Before the read, there is no line.
   - An episode, a song of an episode and a private item have no album line.
   - An empty text gives no line.
7. The title of the release route is the title of the queue item for a queue play. For a live stream, it is the title of
   the track.
8. The look: the album line is below the status and source line, as on the iPhone. It has one line, `bodyMedium`, and the
   color of the artist line. A line with its accent flag has the color `primary`.
9. The text block always keeps the height of the album line, and `playerLayout` counts it. No control moves when the line
   shows or goes away (musicindex ADR 0165 R-VIDEO-4).
10. A line with a route has the role `Button` for TalkBack. A line with no route has no role and no tap. The touch area
    has a height of 48 dp and does not change the layout. Extend the area of the album line down.
    Extend the area of the artist line down when no source control and no album show. In each other condition, extend
    it up. The title keeps the taps on its text, so below a wide title the artist line has a usable height of 24 dp.
11. A tap closes the player and opens the page in the present destination, as `InfoMenuAction.OpenRelease` does now.
12. The track title gets no tap. The Info menu does not change. The mini player does not change.
13. Add no new shown word.

## Checks

Mechanical:

1. A test runs each case of `player-line-cases.json` through the binding. `scripts/build-musicindex-ffi.sh` copies the
   file, and `app/build.gradle.kts` gives its path, as for the other case files.
2. A model test: a station payload gives the lines only after the feed read with the status 200. A status of 404 gives no
   route. A late answer of the last song gives no route for the new song. One feed GUID gives one read.
3. A model test: a queue play gives the release route before the read and the artist route after the read.
4. A screen test taps each line and finds the correct callback. It examines the role and the color of a line with a route,
   with an accent flag and with no route.
5. A test of the album text for each condition of rule 6. A screen test: the seek row has the same position with and without the album line.
6. The metadata of a live stream has the album, and a change of only the album sends new metadata.

Visual, on a phone: the three visual checks of ADR 0173. Report them as open.

- Do not commit. Do not change `docs/`, `AGENTS.md`, `.claude/` or a different repository.
- Put temporary files of more than 100 MB in `build/`, and delete your temporary files.
- Run the focused unit tests only. The main session runs `scripts/check.sh`.
- The working tree has the uncommitted push work of `live-push-task-001.md`. Keep it, and do not change `push/`, `secret/`,
  `node/` or the push code in other files. The binding pin and the case file property `musicindex.playerLineCases` are
  already in the tree.
- Gradle command: `env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process ./gradlew --offline --project-cache-dir build/gradle-project-cache testDebugUnitTest --tests 'CLASS'`
