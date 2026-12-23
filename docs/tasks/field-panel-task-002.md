# Field Panel Task 002: The Message Of A Failed Name Request

Owner:

- musicindex ADR 0118 R-QUERY-7 items 2 and 7

Source: a message from the orchestrator session on 2026-12-23.
Orchestrator choice, 2026-12-23: the panel shows the sentence of the site when a name request fails.

Status: complete.

## Files

- Change: `app/src/main/java/org/rainbrook/rainbrook/search/SearchModel.kt`,
  `app/src/main/java/org/rainbrook/rainbrook/ui/SearchRoot.kt`,
  `app/src/main/java/org/rainbrook/rainbrook/ui/SearchFieldPanel.kt`, `app/src/main/res/values/strings.xml`,
  `app/src/test/java/org/rainbrook/rainbrook/search/SearchModelTest.kt`,
  `app/src/test/java/org/rainbrook/rainbrook/ui/SearchFieldPanelTest.kt` and
  `app/src/test/java/org/rainbrook/rainbrook/ui/SearchPodcastUiTest.kt`.
- Do not change other files. Do not commit. Do not start an emulator.
- Write comments in the language of `~/.agents/skills/asd-ste100/SKILL.md`.
- Put no build output in `/tmp`. Stop each daemon that you start.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Name request | extend | app/src/main/java/org/rainbrook/rainbrook/search/SearchModel.kt | `updateNames` sends each name request. |
| Search panel view | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SearchFieldPanel.kt | `SearchFieldPanelMessage` already shows a text that can wrap. |
| Request state | reuse | vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt | `ArtistNamesView.state` gives `ListState.Failed`. |

## Design

1. When the state of the current name request is `ListState.Failed`, the panel shows this sentence as the string
   `names_failed`: "Names from Music Index did not load. The next change of the text tries again."
2. The current name request is the one that `SearchRoot` keeps in `currentNames`. The Library names stay above the
   message.
3. The message uses `SearchFieldPanelMessage`. It can wrap, it is not a button, and it is a polite live region. The
   panel has height with this message only. Each message item in the panel has a key.
4. The sentence must be true for each change of the text. `updateNames` returns early when the request is equal to the
   last one, for example after `artist:ra` changes to `artist:"ra`. After a failure, a change of the text sends a new
   request also when the token and the prefix are equal. The usual typing pause of 500 ms applies, and the message
   goes away at the change.
5. A change of only the cursor sends no new request, and the message stays. A name request that did not fail keeps
   the present behavior: an equal request is not sent again.
6. In the results with no rows, the example texts start in line with the heading **Examples**, at 16 dp. Set the
   horizontal content padding of the text button to 16 dp. Keep the touch target of at least 48 dp.

## Tests

- `SearchModelTest`: a failed name request, then a different prefix, sends a second request. A failed name request,
  then a changed text with an equal token and prefix, also sends one. A change of only the cursor sends none. An
  equal request after a success sends none.
- `SearchFieldPanelTest`: the panel with only this message has a height of more than 0. At a font scale of 2.0 the
  message wraps with no overflow, and it has no click action. A Library row and the message show together.
- `SearchPodcastUiTest`, in the test of the heading: the text of the first example starts at the same x position as
  the heading text. Measure the text and not the button. The button has a touch height of at least 48 dp.

## Checks

Mechanical: the unit tests of the three classes. The main session runs `scripts/check.sh`.

Visual, on the emulator in the main session: the message with no network, a new request after the next change, the
names filter note, and the example texts.

## Results

- `scripts/check.sh` passed on 2026-12-23, with 737 unit tests and 0 failures.
- Emulator, light, font scale 1.0, on 2026-12-23. With no network, `artist:ra` shows the message, and the message
  wraps. With the network on, the change to `artist:"ra` sends a new request and shows the names.
- With the saved filter `-host:wavlake.com`, the panel shows the names and then the filter note. The note wraps.
- The example texts start in line with the heading **Examples**.
- Open: the TalkBack check of the panel. The orchestrator keeps it for the walk series.
