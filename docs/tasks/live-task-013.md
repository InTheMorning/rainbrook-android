# Live Task 013: One Row For Music And Podcasts

- Status: complete.
- Owner: musicindex ADR 0140 R-LIVETAB-3 items 2 and 3, and R-LIVETAB-5 (musicindex `082810c`).
- Prose rules: `/home/citizen/.agents/skills/asd-ste100/SKILL.md`. Read it first.
- Limits: do not commit. Do not start an emulator. Put no large file in `/tmp`, and delete your temporary files. Do not
  change `docs/`, `AGENTS.md`, `scripts/` or `vendor/`. The main session does that.

## Goal

A row of **Live > Music** has the same component as a row of **Live > Podcasts**. The word "Added" does not show. It
stays as the spoken name of the check mark.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Row of a Live segment | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LiveRoot.kt | The two segments use the row of **Podcasts**. |
| Row of a followed live item | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LiveRoot.kt | **My Stations** and the artist page use `LiveItemLabel` now. |
| Test of the row | extend | app/src/test/java/org/rainbrook/rainbrook/ui/LivePushUiTest.kt | It draws the old row of **Music**. |

## Rules

1. Rename `ui/LivePodcastRow.kt` to `ui/LiveSegmentRow.kt`, and its test to `LiveSegmentRowTest.kt`. Use plain `mv`.
   The new names are `LiveSegmentRow`, `LiveFeedLink` (from `PodcastShowLink`), `LivePlayButton` (from
   `PodcastPlayButton`) and `LiveAddControl` (from `PodcastAddControl`). The layout and the behavior of the row do not
   change.
2. In `liveRows` of `LiveRoot.kt`, each row with `showsAdd` uses `LiveSegmentRow`, for each medium group. `open` stays
   `onPage(row.page())`, which gives the release page for the group `music`.
3. Remove `LiveTabItemRow` and `LiveRowLayout`. A row with no `showsAdd` keeps its present look: the end space of 8 dp,
   the gray triangle, and one tap that plays or opens the page. Extend `LiveItemLabel` to an internal
   `FollowedLiveRow(row, onPlay, onOpen, …)` with the start and end space as parameters. It selects `onPlay` or `onOpen`
   from `row.canPlay`. `artistLiveSection` uses it too, with its present spaces of 16 dp.
4. Remove the string `live_added` in each language, because no code uses it. Keep `live_add`, `live_add_named` and
   `live_added_named`.
5. Remove each import and parameter that has no use after the change.

## Mechanical criteria

1. `LiveSegmentRowTest` runs `liveControlsShareALineAtTheEndOfTheRow` and
   `playbackWorksFromTheButtonAndTitleAndSkipsTheShowLinkAndAdded` for the groups `PODCAST` and `MUSIC`. The second test
   also proves that no node has the text "Added".
2. A test draws `LiveRoot`, or the smallest function that selects the row, with an added item of the group `MUSIC` in
   the segment **Music**. It finds the description "Added, Feed title" and no text "Added". A tap on the feed name
   gives `Page.Release` with the feed GUID. See `PodcastsFirstViewUiTest` for a test that draws `LiveRoot`.
3. `LivePushUiTest` uses `LiveSegmentRow` for the rows with the bell and `FollowedLiveRow` for the other rows. Its
   checks of the bell state, of the private feed and of the row with no bell stay. "Add" has the feed title in its name.
4. `git grep -n "LiveTabItemRow\|LiveRowLayout\|LivePodcastRow\|PodcastPlayButton\|live_added\"" app/src` gives no line.

## Visual criterion

The main session examines a row of **Music** on the emulator: the title has the full width, and the third line has
**Live now**, Play, the bell and the plus or the check.

## Test command

Run only one Gradle build at a time. Use this environment. A different one stops in `compileDebugKotlin`:

```bash
env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --offline :app:testDebugUnitTest --tests '*LiveSegmentRowTest' --tests '*LivePushUiTest' --tests '*PodcastsFirstViewUiTest' --tests '*StationRowTest' --tests '*ArtistLiveSectionTest' --tests '*FeedLiveRowTest' --tests '*LanguageTest'
```

Do not run `scripts/check.sh`. The main session runs it.
