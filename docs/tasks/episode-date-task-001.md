# Task episode-date-001: Show The Publish Date On Each Episode Row

- Status: done, visual gate open for the operator
- Date: 2026-12-29
- Owning decision: musicindex ADR 0175 R-EPISODEDATE-1 to R-EPISODEDATE-3
- Operator choice, 2026-12-29: each row of a podcast episode shows the publish date of the episode.
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

## Goal

The episode rows show the publish date. The binding has each field, so musicindex-lib does not change.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Track row text and rows | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/TrackRows.kt` | `TrackRowText` gives the second line of the two track rows. |
| Search and Library rows | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt` | It has the search row and the row of the view **Episodes**. |
| Date text | reuse | `app/src/main/java/org/rainbrook/rainbrook/page/PageHeaderText.kt` | `PageDates.date` gives the date in the language of the labels. |

## Change

1. Add one composable `episodeDate(group: MediumGroup?, pubDate: Long?): String?` to `TrackRows.kt`. It gives
   `PageDates.date(pubDate, labelLocale())` for the group `PODCAST` with a date. In each other case it gives null.
2. Add `date: String? = null` as the last field of `TrackRowText` and as the last argument of `release` and `playlist`.
   `secondLine` is the date, the artist and the duration, with " · " between the parts that have a text.
3. Put the spoken second line in one place, and use it in the two rows: the date, the artist and the spoken duration,
   with ", " between them. `newTrackLabel` also gets the date, before the artist.
4. `ReleaseTrackRow`: with a date, the line below the title is "date · duration" through `WordWrapText`, in the
   present style and the secondary color. With no date, the row does not change. The loading indicator does not change.
5. `FeedPageScreen.kt`, the `ReleaseTrackRow` call: give the date of `track?.group` and `track?.pubDate`. Do not
   change the `PlaylistTrackRow` call. Add the date to the selection label after the title and the marks.
6. `PageScreen.kt`, `LibraryShowScreen`: the same for `track.group` and `track.pubDate`. Do not change the private page.
7. `SearchRow` in `SearchRow.kt`: for a target `SearchListRowTarget.Episode`, the subtitle is the date, then the
   present subtitle (the author), with " · " between them. The word "Episode" stays before the subtitle. With no
   date, the row does not change. With no author, the subtitle is only the date.
8. `LibraryTracksSegmentRow` and `LibraryTrackRow` in `SearchRow.kt`: the date is the first item before the author.
   The type word of `LibraryTrackRow` stays before the date. The main session made this change after the orchestrator
   selected the text.

The change adds the date and removes no text.
A row with no date shows no date and no separator for it.

## Correction: Search does not cut the date

At 360 dp, the emulator showed "Episode · Nov 1…" in Search. ADR 0175 R-EPISODEDATE-1 tells that the row shows the date.
Session choice, open for the operator: the second line of a dated episode row in Search uses a maximum of two lines.

1. `EntityRow` and `EntityRowContent` in `SearchRow.kt` get `subtitleMaxLines: Int = 1`. Only `SearchRow` and
   `LibraryTrackRow` give 2, and only when the row has a date.
2. With more than one line and a font scale below 1.8, the type word and the subtitle are one text, as in the branch
   `wraps`. The dot stays at the middle of the first line. The text has `subtitleMaxLines` and an ellipsis.
3. Use the same code for this text and for the text of the branch `wraps`. Do not make a copy. The title, the duration
   and the state icon keep their positions. In the branch `wraps`, the text keeps an unlimited number of lines.
4. A row with no date does not change.
5. Correct the tests of the dated rows for the one text. Add one test at a width of 360 dp: the text layout of the
   dated Search row shows the full date. Use the title, the duration, the state icon and the menu of a usual row.

## Tests

- `TrackRowTextTest`: the second line with a date, with no date, with no artist, and with no duration.
- `LibraryPodcastsUiTest`: a row of the Library page of a show has the date in the shown text and in the semantics.
  An episode with no date has no date and no separator.
- A test shows that a music row of a feed page has no date. Use the method of a present test.
- `LibraryPodcastsUiTest` and `LibraryPageCorrectionsTest`: the rows of item 8, with a date and with no date.
- `SearchPodcastUiTest`: the episode row shows the date before the author. If `PodcastSearchCase` has no `pub_date`,
  extend it. Calculate the expected text with `PageDates.date`.

## Visual check

The main session examines the four lists on the emulator.

Result, 2026-12-29, debug APK on the emulator at 360 x 780 dp:

- The show page and the Library page of a show give "Dec 25, 2026 · 2:05:47" on one line.
- **Episodes** gives "Nov 9, 2026 · The Doerfels · 1:10:33". The line wraps and no item is cut.
- Search gives "Episode · Nov 9, 2026 · The Doerf…" on two lines, with the full date.
- **In your Library** gives the date after the type word, also with the show name at the end of the line.
- Found, not changed: this saved episode has the type word "Show". The change of this task does not set that word.

## Limits

- Do not commit. Do not change `AGENTS.md`, `docs/`, the pin or musicindex-lib.
- Do not add a date formatter. Do not add a comment that only repeats the code.
- Do not run `scripts/check.sh`. Run one Gradle build at a time:
  `env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew :app:testDebugUnitTest --tests '*TrackRowTextTest*' --tests '*LibraryPodcastsUiTest*' --tests '*SearchPodcastUiTest*' --tests '*TalkBackSemanticsTest*'`
- Put temporary files in `build/`, not in `/tmp`. Delete them at the end.
- Report the test result, the changed files and each point that you did in a different way.
