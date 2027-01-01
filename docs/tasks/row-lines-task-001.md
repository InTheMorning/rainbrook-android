# Draw The Row Lines Of The Crate

- Status: complete
- Owner: musicindex ADR 0180 R-ROWTEXT-1 to R-ROWTEXT-4 and R-CLIENT-3, ADR 0169 R-SINGLES-5 items 10 to 12
- Request: orchestrator, block G of the packet for musicindex-lib `110a0a3`, 2027-01-01

## Goal

The crate gives the lines below the title of each row as typed parts. The app draws these lines and makes no second line of
its own. An example is "● Album · 2024" on an artist page, and "Ava Lark · 3:45" in the Library view **Tracks**.

Read first: `~/build/musicindex/docs/adr/0180-the-shared-library-gives-the-row-text-of-the-phone-apps.md` from R-ROWTEXT-1
to R-ROWTEXT-4, the section "Row lines" of `~/build/musicindex-lib/api/README.md`, `~/build/musicindex-lib/ffi/src/row_lines.rs`
and `~/build/musicindex-lib/api/cases/row-lines-cases.json`. Do not change those repositories.
Read `~/.agents/skills/drunk-user-design/SKILL.md` before you change a screen.

## Base components

Paths are below `app/src/main/java/org/rainbrook/rainbrook/`.

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Text of a line | extend | app/src/main/java/org/rainbrook/rainbrook/ui/RowLines.kt | It writes each part. It gets the composable and the spoken text. |
| List row | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt | `EntityRow` draws the rows of Search, Browse and the Library. |
| Track rows | extend | app/src/main/java/org/rainbrook/rainbrook/ui/TrackRows.kt | `ReleaseTrackRow` and `PlaylistTrackRow` draw each track. |
| Tiles | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LibraryTiles.kt | `LibraryTile` draws each tile. |
| Dot | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/LinkMarker.kt | `LinkStateMarker` draws the dot and has the TalkBack help text. |
| Line that wraps at words | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/WordWrapText.kt | The track rows use it. |
| Case form of a line | reuse | app/src/test/java/org/rainbrook/rainbrook/ui/RowLineJson.kt | It writes a `RowLine` as the case files do. |
| Dates | reuse | app/src/main/java/org/rainbrook/rainbrook/page/PageHeaderText.kt | `PageDates` writes each date. |

## Rules

### The shared drawing

1. `RowLines.kt` gets one composable that draws one `RowLine`: the dot, then each part, with " · " between the parts.
   Each row and each tile uses it. No other code joins the parts of a row.
2. The color of a part is the secondary color. A `Credit` with `fallback` has the muted color (`outline`), and a blocked
   track has the blocked color for each part. The type word has the secondary color.
3. `LiveNow` and `StartTime` keep the drawing of `LiveNowLabel` and `UpcomingStart`. A `StartTime` uses `minuteClock()`.
4. TalkBack reads a duration with `playTimeSpoken`, and reads the separator as a comma. The other parts have their text.
   The dot keeps the help text of the link state.
5. The position of the dot stays at the middle of the first text line, also when the line wraps.
6. A list of no lines gives no second line and no empty space.
7. At a font scale below 1.8, a line can use two text lines when its text does not fit. From 1.8, it wraps with no limit
   (Rainbrook ADR 0044 item 51). The title rules do not change.

### The rows

8. `EntityRow`, `EntityRowContent`, `LibraryTile`, `ReleaseTrackRow` and `PlaylistTrackRow` get `lines: List<RowLine>` in
   place of their text parameters: the subtitle, the fallback flag, the type word, the dot, the duration, the date and the
   flags `hasStateWord`, `typeFromHeading`, `stateInSubtitle` and `subtitleMaxLines`. The cover placeholder keeps its color
   through `entity`. The link state stays for the help text of the dot.
9. A row of the crate with `lines` uses them: `SearchListRow`, `RecentFeedRow`, `SinglesGroup`, `ArtistBrowseRow`,
   `RecentTrackRow`, `LiveTabRow`, `FeedPageRow`, `LibraryArtistRow`, `LibraryFollowRow`. `PageWork` has `line`.
10. For each row in this table, the app makes a `RowItem` and calls `rowLines`. Put these functions in `RowLines.kt`.
    Set only the facts that the record has. Give an empty text as null.

| Record | `RowList` | Facts |
| --- | --- | --- |
| `LibraryTrack` in **Tracks** | `LibraryTracks` | kind Track, credit, duration |
| `LibraryTrack` in the view **Episodes** | `LibraryEpisodes` | kind Episode, feedTitle, date, duration |
| `LibraryTrack` on a private release page | `ReleasePage` | kind Track, credit, duration |
| `LibraryTrack` on the Library page of a show | `ShowPage` | kind Episode, feedTitle, date, duration |
| `LibraryTrack` of a personal playlist | `PlaylistPage` | kind Track, or Episode for the group podcast, with the facts above |
| `LibraryTrack` in "In your Library" | `SearchLibrary` | kind Track or Episode, with the facts above |
| `LibraryRelease` in **Releases** | `LibraryReleases` | kind Release, typeWord, credit |
| `LibraryRelease` in "In your Library" | `SearchLibrary` | kind Release or Show, typeWord, credit, itemTitle = the matched track |
| `LibraryShowRow` | `LibraryShows` | kind Show, credit |
| `PersonalPlaylist` | `PersonalPlaylists` | kind Playlist, count |
| `QueueItem` in **Queue**, **Next from** and **History** | `Queue` | kind Track or Episode, credit |
| `FeedLiveRow` | `LivePageRow` | kind Live, itemTitle |

11. `storedTypeWordText` writes the stored type word in the language of the labels before it goes into `RowItem`.
12. The mark of a private item, the wait reason, the explicit mark, the state icon, the dot of a new track and each control do
    not change. They are not text lines (R-ROWTEXT-1 item 6). A private row keeps its title and mark from the crate. Its line
    comes from `rowLines`, not from `secondLine`.
13. The duration is a part of the line. Delete the duration column: `LocalDurationColumn`, `durationColumnText` and their
    providers in `SearchRoot.kt` and `BrowseTabs.kt`.
14. A tile shows the same parts as the row of its list. Delete the date and the duration that only the tile shows.
    The tile of a group of singles can keep its two text lines, but the parts come from `lines`.
    A tile of a playlist loses its type word and the lock icon.
15. A group of singles keeps its TalkBack label from `singlesGroupLabel`.
16. `LiveSegmentRow` and `FollowedLiveRow` take the feed name, the live state and the start time from `lines`. The link on the
    feed name and the controls do not change. With no feed name, the line is absent.
17. `loading` of `ReleaseTrackRow` keeps its indicator in place of the line.
18. The label of a selected row has the title and the spoken text of its lines.
19. **New** and the station rows keep their own fields. Do not build a text from the column "Open for the operator" of
    R-ROWTEXT-4.
20. Delete each function, string and parameter that no code then uses. Examples are `TrackRowText.secondLine`,
    `storedTrackSecondLine`, `afterDate`, `episodeDate` and `library_matched_track` with its French text. Keep
    `your_playlist_phone` only if the page header or the footer of a personal playlist uses it.
21. Comments name ADR 0180 in place of ADR 0122 in `app/src`. The rule IDs are the same.
22. Do not change the layout of an episode row in this task. It has its line or lines one below the other. Block H gives the
    episode its own layout, so keep `Played` and `TimeLeft` as plain text.

## Files

Change only files below `app/src`, `app/build.gradle.kts` and the case list of `scripts/build-musicindex-ffi.sh`. Do not change `AGENTS.md` or this file, and do not commit.
Write comments in Simplified Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
Put temporary files of more than 100 MB in `build/`, and delete your temporary files at the end.
When a rule and a current test are different, correct the test and name it in your report. Do not make a test weaker.

## Acceptance

Mechanical:

1. A new `RowLinesTest` reads `row-lines-cases.json`, makes the `RowItem` of each case and compares `rowLines` with the case.
   Add `api/cases/row-lines-cases.json` to `case_files` of `scripts/build-musicindex-ffi.sh`, and its system property to
   `app/build.gradle.kts`, as for the other case files.
2. `RowLinesTest` proves the text of each kind of part in `en` and `fr`, and the spoken text of a line with a duration.
3. Robolectric tests read the shown text and the TalkBack text of one row for each record of the table in rule 10.
4. Tests prove that Library **Tracks** shows "Ava Lark · 3:45" with no type word, an artist page row shows the dot, "Album"
   and the year, and an empty credit in **Queue** shows "Unknown artist".
5. No code in `app/src/main` reads `subtitle`, `subtitleIsFallback`, `typeWord`, `artistIsFallback` or `durationSecs` of a
   crate row that has `lines` to make a shown text. List in your report each old field that code still reads.
6. `testDebugUnitTest` passes.

Visual, main session: each changed list on the emulator at the font scales 1.0 and 2.0.

## Checks

```bash
export GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches
env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin
```

The main session runs the gate.

## Results

- `RowLinesTest` compares the 135 shared cases with the binding. `RowLinesUiTest` reads the shown text and the TalkBack text.
- The title in the live row of a page keeps its color `onSurface`, because it is the title of the item.
- Code still reads these fields of the earlier interface: `LibraryRelease.typeWord` for the stored facts and the release header,
  `subtitle` for **New**, feed headers and the player title, `dot` of the artist rows for the cover placeholder, and
  `feedTitle` and `showsLiveDot` for live playback.
- `AccessibilityAuditTest` uses the colors of the app. With the default Material 3 colors, it gave a contrast of 4.36 for
  "Unknown artist" in **Queue**. The app does not show those colors. With its own `outline`, the lowest contrast of this
  text is 4.54.
