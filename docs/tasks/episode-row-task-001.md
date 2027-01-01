# Give An Episode Its Own Row

- Status: complete
- Owner: musicindex ADR 0178 R-EPISODEROW-1 to R-EPISODEROW-4, ADR 0179 R-CHECK-1
- Request: orchestrator, block H of the packet for musicindex-lib `110a0a3`, 2027-01-01

## Goal

An episode row shows the title, the show name, then "Dec 31, 2026 · 2:07:38". The current row cuts the title and the show
name.

Read first: `~/build/musicindex/docs/adr/0178*.md` from R-EPISODEROW-1 to R-EPISODEROW-4, and
`docs/tasks/row-lines-task-001.md`, which put the line drawing in `RowLines.kt`. Do not change the musicindex repository.
Read `~/.agents/skills/drunk-user-design/SKILL.md` before you change a screen.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Lines of a row | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/RowLines.kt | It draws each `RowLine` and gives its spoken text. |
| Track rows | extend | app/src/main/java/org/rainbrook/rainbrook/ui/TrackRows.kt | The bars icon, the wait reason, the state icon and the blocked state are here. |
| List row | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt | The Search rows and the Library rows of an episode start here. |
| Cover | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/TrackArtwork.kt | It loads each cover. |
| Title with the explicit mark | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/ExplicitTitle.kt | Each row uses it. |
| Slides of a row | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/TrackRowSlide.kt | Each track row uses it. |
| State icon | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LibraryStateIcon.kt | It draws the dashed ring. |
| Episode row | new | app/src/main/java/org/rainbrook/rainbrook/ui/EpisodeRow.kt | Searched `TrackRows.kt`, `SearchRow.kt` and `EpisodeSongSheet.kt`. No row has a progress line or separate lines for the show and the date. |

## Rules

### The lists

1. One composable `EpisodeRow` draws the episodes of these lists: the Library view **Episodes**, the Library page of a show,
   the show page of a podcast, the Search results, the section "In your Library" of Search, and each episode row of Browse.
2. The queue, **Next from**, **History**, the playlist pages and each music row do not change.
3. Each list keeps its current taps, slides, ⋯ entries, selection, failure text, blocked state, new dot and private mark.

### The layout

4. From left to right: the cover of 54 dp, the lines, the state icon, ⋯. There is no number column and no duration column.
5. The title has a maximum of two lines, and the explicit mark comes after it.
6. The lines come from the crate (`rowLines`, or `lines` of a crate row). The line with the show name is on one line and ends
   with "…". The line with the date is on one line. A show page has no line with the show name.
7. From a font scale of 1.8, each text wraps with no limit (Rainbrook ADR 0044 item 51).
8. The lines have the secondary color. In Search, the dot and the type word are first on the line with the show name.
9. On the row that plays now, the bars icon is on the cover, and the title has the accent color. This also applies to a played
   episode.
10. A wait reason, such as "Waits for Wi-Fi", is on its own line after the last line.

### The listening state

11. `rowListeningLook` of the binding gives the progress and the fact Played. The app has no rule of its own for them. The app
    has no store of plays, so each list gives `NotStarted` now.
12. Started with a progress: a progress line of 4 dp at the lower edge of the cover, clipped by the cover shape. The filled part
    has the accent color. A dark track has the full width. The time left has the accent color.
13. With no progress from the crate, there is no progress line.
14. Played: the title has the secondary color. The `check_default` glyph at the size of the text is before the word "Played",
    and the two have the accent color. TalkBack reads only the word.
15. The progress line has no spoken text.
16. The dashed ring of `Queued` has the stroke weight and the accent color of the glyph `arrow_downward`.
17. Do not add **Hide Played**, **Mark as Played** or a store.
18. Delete each function and parameter that no code then uses.

## Files

Change only files below `app/src`. Do not change `AGENTS.md` or this file, and do not commit.
Write comments in Simplified Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
Put temporary files of more than 100 MB in `build/`, and delete your temporary files at the end.
When a rule and a current test are different, correct the test and name it in your report. Do not make a test weaker.

## Acceptance

Mechanical, with Robolectric:

1. A test for each list of rule 1 finds the episode row and its shown text. A playlist row and a queue row do not use it.
2. Tests give the row each state: not started, started with a duration, started with no duration, and played. They prove the
   progress line, its part of the width, the text, and the colors of the title and the last part.
3. A test proves the accent color of a played episode that plays now, and the bars icon on its cover.
4. Tests prove the TalkBack text of the three states. It has no second word for the check and no text for the progress line.
5. At the font scale 1.0, a test proves two lines for the title and one line for the show name. At 2.0, it proves that the
   texts wrap.
6. A test proves the wait reason on its own line.
7. `testDebugUnitTest` passes.

Visual, main session: each list on the emulator at the font scales 1.0 and 2.0.

## Checks

```bash
export GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches
env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin
```

The main session runs the gate.

## Results

- The delegate reported 1,437 passed unit tests. One audio cache test had a timeout in an earlier run.
- The current binding gives no episode row in Browse. A test with a fixture examines that row.
- The gate and the look on the emulator are checks of the main session.
