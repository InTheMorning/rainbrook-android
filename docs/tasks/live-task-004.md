# Live Task 004: The Look Of A Row Of Podcasts

- Status: done. The visual criteria are open for the operator.
- Date: 2026-12-28
- Owner: musicindex ADR 0140 R-LIVETAB-5 (musicindex `6c81957`), and ADR 0172 R-PUSH-11 item 1 for the bell
- Mockup: `../musicindex-research/research_notes/ui-design/mockups/live-podcasts/iphone.png`, frame "C1 corrected" only
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`. Read `~/.agents/skills/drunk-user-design/SKILL.md` first.

## Goal

A row of **Live now** and **Starting soon** in the segment **Podcasts** has icon controls with no word and a link to
its show. The rows of **Music** and **My Stations** do not change.

## Files to read

- `app/src/main/java/org/rainbrook/rainbrook/ui/LiveRoot.kt`, `LiveBell.kt`, `ExplicitTitle.kt`, `CardRows.kt`
- `app/src/test/java/org/rainbrook/rainbrook/ui/LivePushUiTest.kt` and `PodcastsFirstViewUiTest.kt`

## Files to change

- New: `app/src/main/java/org/rainbrook/rainbrook/ui/LivePodcastRow.kt`
- New: `app/src/test/java/org/rainbrook/rainbrook/ui/LivePodcastRowTest.kt`
- `ui/LiveRoot.kt`: `liveRows` calls the new row for a catalog row (`showsAdd`) with the group `PODCAST`. Make
  `UpcomingStart` and `rowCover` internal. Remove no other code.
- `res/values/strings.xml` and `res/values-fr/strings.xml`: the string `play_named` ("Play, %1$s", "Lire, %1$s" with the
  present French word of `action_play`) and the string `live_added_named` ("Added, %1$s", "Ajoutée, %1$s").

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Bell | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/LiveBell.kt | It has the two states and the spoken name. |
| Title with the explicit mark | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/ExplicitTitle.kt | The mark is next to the title. |
| Cover | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/TrackArtwork.kt | It loads the cover copy. |
| Start time | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/LiveRoot.kt | `UpcomingStart` has the accepted text. |
| Podcast live row | new | app/src/main/java/org/rainbrook/rainbrook/ui/LivePodcastRow.kt | Searched `ui/LiveRoot.kt` and `ui/SearchRow.kt`. No row has its controls on the third line. |

## Rules

1. The row has the cover of 44 dp at the start, at the top. The text column starts at the present text position. The
   column has the title, the show name, then the third line. The title and the show name get the full column width.
2. The title is `ExplicitTitle` in the usual style of the present row.
3. The show name is `feedTitle ?: title` in the color `primary`, then `chevron_right_default` in the same color
   directly after the text. It calls `onOpen`. Its semantics are one button with the show name as its text. The chevron
   has no name. The target is as wide as its content, with a minimum of 48 dp in each direction. The target can go 8 dp
   up into the box of the title, so that the row stays compact. It does not cover a control.
4. The third line has `LiveNowLabel` with `showsLiveDot`, or `UpcomingStart` in **Starting soon**, at the start. The
   controls are at the end, in the sequence Play, bell, Add or Added. Each target is at least 48 by 48 dp.
5. Play shows only with `canPlay` in the section **Live now**. It is a filled circle of 32 dp in the color `primary`
   with `play_arrow_fill1` in `onPrimary`. Its name is `play_named` with the live item title.
6. Add is `add_default` in `onSurfaceVariant`, with the name `live_add_named` and the feed title. While `adding`
   is true, it is not active. Added is `check_default` in `primary`, with the name `live_added_named` and the feed
   title. Added has no click action and no button role.
7. A tap on the remaining part of a row with Play starts the playback, with a ripple on the full row. TalkBack does not
   get a second Play: the background of the row that receives the tap has no semantics and no keyboard focus. A tap on
   Added or on a control that is not active starts no playback. A row with no Play has no other tap.
8. From a font scale of 1.5, or when the row is narrower than 310 dp, the controls go below the text of the third line,
   at the end of the row. No control leaves the row at a width of 328 dp and a font scale of 2.0.
9. Without a push center, or when the center gives no bell state, the row has no bell.

## Mechanical criteria

`LivePodcastRowTest` uses `withContent` and rows as in `LivePushUiTest`:

1. A live row has Play, bell and Add from left to right, with one center line, and Add ends at the end of the row. The
   show name is below the title and above the controls. Each target is at least 48 dp.
2. An upcoming row with `canPlay` true has no Play and no row tap. Its show name calls `onOpen`.
3. An added row has "Added, Feed title" with no click action, and no node with "Add, Feed title".
4. The click of Play calls `onPlay` one time. Only one node has a play action.
5. A tap by coordinates on the title calls `onPlay`. A tap on Added and a tap on the show name do not call it.
6. At a font scale of 2.0 and a width of 328 dp, the controls are below the third line text, and each target is in the row.
7. A music row of `LiveTabItemRow` keeps its text buttons. The present tests prove this and stay green.

Run `:app:testDebugUnitTest` for `LivePodcastRowTest`, `LivePushUiTest`, `PodcastsFirstViewUiTest` and `LanguageTest` only,
with this command form:
`env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew :app:testDebugUnitTest --tests '*LivePodcastRowTest' ...`

Do not commit. Do not change `AGENTS.md`, `scripts/` or other files. Put no large file in `/tmp`.

## Visual criteria, for the operator

1. A live row, and an upcoming row with the bell on and the station added, in the dark and light themes.
2. One row at the largest font scale.

## Choices of this session, open for the operator

- The Material symbols of R-LIVETAB-5 item 7 are confirmed. The plain plus and the plain check are an operator choice
  of 2026-12-28.
- The cover keeps 44 dp, the size of the other live rows. The mockup shows 56.
- The circle check of `scripts/check.sh` also examines `LivePodcastRow.kt` (R-LIVETAB-5 item 7).
- From a font scale at which the show name wraps, the chevron is at the end of the line box, not after the last word.

## Checks

- `scripts/check.sh` on 2026-12-28: "==> All checks passed".
- Emulator walk on 2026-12-28 with live data: Add, the bell with its pill, and the show link in the two sections operate.
  The screenshots are in `../musicindex-research/check-apks/live-podcasts-android/`.
