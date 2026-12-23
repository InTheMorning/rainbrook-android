# Look Task: The Text Of Try Again Starts In Line With Its Message

Owner:

- ADR 0012 (the iPhone look)

Source: a message from the orchestrator session on 2026-12-23.
Orchestrator choice, 2026-12-23: the text of the button starts in line with the message above it.

Status: complete.

## Files

- Change: `app/src/main/java/org/rainbrook/rainbrook/ui/RecentFeedItems.kt`,
  `app/src/main/java/org/rainbrook/rainbrook/ui/BrowseTabs.kt`,
  `app/src/main/java/org/rainbrook/rainbrook/ui/PageScreen.kt`,
  `app/src/main/java/org/rainbrook/rainbrook/ui/SearchRoot.kt`,
  `app/src/test/java/org/rainbrook/rainbrook/ui/SearchPodcastUiTest.kt` and
  `app/src/test/java/org/rainbrook/rainbrook/ui/PodcastsFirstViewUiTest.kt`.
- Do not change other files. Do not commit. Do not start an emulator.
- Write comments in the language of `~/.agents/skills/asd-ste100/SKILL.md`.
- Put no build output in `/tmp`. Stop each daemon that you start.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Failure message with a button | extend | app/src/main/java/org/rainbrook/rainbrook/ui/RecentFeedItems.kt | `BrowseListEnd` already shows the message and the button. Its content becomes a shared component. |

## Design

1. Add the composable `ListFailure(text: String, retry: () -> Unit)` in `RecentFeedItems.kt`. It holds the message and
   **Try Again**. The `ListState.Failed` branch of `BrowseListEnd` calls it.
2. The column has a vertical padding of 16 dp. The message has a horizontal padding of 16 dp, the color
   `onSurfaceVariant` and `politeLiveRegion()`.
3. The `TextButton` has a horizontal content padding of 16 dp, a vertical content padding of 8 dp and
   `heightIn(min = 48.dp)`. Thus the two texts start at 16 dp.
4. `BrowseTabs.kt` (the item `earlier-failure`) and `PageScreen.kt` (the `ListState.Failed` item) call `ListFailure`.
   Remove their copies of the column and each import that has no more use.
5. In `SearchRoot.kt`, remove the column with `politeLiveRegion()` around `BrowseListEnd` in the item `failure`. The
   message has the live region now, and two nested live regions can make TalkBack read it two times.
6. Do not change `FeedPageScreen.kt`. Its message and its button are centered, so they have no offset.

## Tests

- `SearchPodcastUiTest`: `ListFailure` shows the message and **Try Again**. The two texts start at the same x position.
  Measure the text and not the button. The button has a touch height of at least 48 dp, and a click calls `retry`.
- `SearchPodcastUiTest` and `PodcastsFirstViewUiTest` examine that the text "Try again" is absent. The button text is
  "Try Again", so these checks cannot fail. Correct the text in each of them. If a corrected check fails, stop and
  report it.

## Checks

Mechanical: the unit test. The main session runs `scripts/check.sh`.

Visual, on the emulator in the main session: Search with no network.

## Results

- `scripts/check.sh` passed on 2026-12-23, with 739 unit tests and 0 failures.
- Emulator on 2026-12-23, Search with no network: "musicindex is not available" and **Try Again** start at 16 dp.
- The corrected checks for the missing text "Try Again" pass.
