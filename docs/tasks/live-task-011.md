# Live Task 011: The Play Item Of The Live Row

- Status: complete.
- Owner: musicindex ADR 0140 R-LIVEROW-1 items 2 and 4, and musicindex ADR 0172 R-PUSH-11 item 1. The lib part is in
  musicindex-lib `67df5f5`, `docs/tasks/feed-live-row-task-002.md`.
- Prose rules: `/home/citizen/.agents/skills/asd-ste100/SKILL.md`. Read it first.
- Limits: do not commit. Do not start an emulator. Put no large file in `/tmp`, and delete your temporary files. Do not
  change `docs/`, `AGENTS.md`, `scripts/` or `vendor/`. The main session does that. The pin and the binding in
  `vendor/` are already at `67df5f5`.

## Goal

The app uses the play item that the crate gives, and does not make its own. **Playing** also shows for a **Next** item
that plays from **My Stations**. An upcoming **Music** row starts no playback.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Live row view | extend | app/src/main/java/org/rainbrook/rainbrook/ui/FeedLiveRowView.kt | It uses `candidates` and `playItem` of the crate. |
| Media3 filter | reuse | app/src/main/java/org/rainbrook/rainbrook/player/SourceOrder.kt | `playableCandidates` decides if the phone can play the item. |
| Podcast row | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LivePodcastRow.kt | `canPlay` of the crate has the rule for an upcoming row. |

## Rules

1. `playsLiveItem` compares the candidates that play with `playableCandidates(row.candidates)`. The other rules of the
   function stay.
2. Remove `playableLiveTabRow`. `FeedLiveRowView` plays `row.playItem`. It shows **Play** only when
   `playableCandidates(playItem.candidates)` is not empty. Keep that calculation in a `remember`.
3. Remove each parameter and import that becomes unused: `FeedLiveRowView` then does not need `feedGuid`, `group` and
   `header`. Correct the call in `FeedPageScreen.kt`.
4. `LivePodcastRow` uses `row.canPlay` with no test of the section.

## Mechanical criteria

1. `FeedLiveRowTest`: a row with the state **Next** and the candidates that play from a station of the feed gives true.
   With the station stopped, or with different candidates, it gives false. The present cases for A and B stay.
2. `FeedLiveRowTest`: **Play** gives the `playItem` of the row with no change. A row with no `playItem`, and a row with a
   `playItem` that has only an unsupported type, have no **Play**. A **Next** row with candidates has no **Play**.
3. `LivePodcastRowTest`: the upcoming row has `canPlay = false`, and its present checks stay.
4. A new test for `LiveTabItemRow`: an upcoming **Music** row with candidates and `canPlay = false` opens its page and
   does not play. A row with `canPlay = true` plays.
5. `ListRunnerTest`: the JSON of the live row has the fields `candidates` and `play_item` of `feed-page-cases.json`.
   Compare the same keys as `feedLiveRow` in `vendor/` or in
   `/home/citizen/build/musicindex-lib/ffi/tests/kotlin/api/ApiCases.kt`. Use the JSON function for a live tab row if
   the app tests have one.

There is no visual criterion. The look of the rows does not change.

## Test command

Run only one Gradle build at a time. Use this environment. A different one stops in `compileDebugKotlin`:

```bash
env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew :app:testDebugUnitTest --tests '*FeedLiveRowTest' --tests '*LivePodcastRowTest' --tests '*ListRunnerTest' --tests '*StationRowTest' --tests '*page*'
```

Do not run `scripts/check.sh`. The main session runs it.
