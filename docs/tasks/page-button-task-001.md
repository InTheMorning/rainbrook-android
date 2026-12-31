# Page Button Task 001: The Button Of A Release Page Adds And Removes

Owners: musicindex ADR 0179 R-LIBRARY-7, ADR 0166 R-PAGEHEADER-1 item 3 and R-PAGEHEADER-3 items 4 and 9, ADR 0174
R-NOTICE-2, ADR 0153 R-GROUPDL-1 to R-GROUPDL-3. The records are in `/home/citizen/build/musicindex/docs/adr/`. ADR 0179
replaces ADR 0126 and keeps the rule IDs. Read these rules first. Do not change that repository.
Status: complete.

## Goal

The round button in the header of a release page and of a show page adds the release with one tap. A second tap removes it
and shows the undo pill. No text tells the person to use ⋯.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Round button | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PageHeader.kt | `ReleaseStateControl` has the round shape and the count. |
| State symbol | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LibraryStateIcon.kt | The page button gets the Library sign. |
| Pill of a reason | extend | app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt | `PushNotice` shows a text for 3 seconds in the pill position. |
| Removal of downloads | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | `removePageDownloads` has the undo pill. |
| Tool that is not available | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/UpNextSheet.kt | It shows how a gray control gives its reason (musicindex ADR 0148 R-UICHECK-8). |

## Rules

1. `pageButton` of the binding gives the action, the hint and the reason. The app has no rule of its own for them. Give
   `PageButtonState.Release` the state, the same `PageLibrary` that goes to `pageActions`, `addReleaseReason` of the feed
   page and the track count of the page.
2. One composable draws the button on the three pages: the public release page (also a show page), the saved show page of
   the Library (`LibraryShowScreen`) and the private release page. It replaces `ReleaseStatusIcon`, `ReleaseStateButton` and
   the menu of the private page. Delete what no code uses.
3. The button has the round shape of `ReleaseStateControl` and is 48 dp. The action row has one height in each state.
   While the app adds the release, the button shows the progress indicator, as now.
4. The ring of "Downloading" has no square on this button. The ring of a row keeps its square.
5. The state "In the Library" shows the Library sign on this button: `library_music_fill1`, in the accent color. The rows
   and the player keep their present icon in this task.
6. The actions:

   | Action | Result |
   | --- | --- |
   | `ADD_TO_LIBRARY` | The same call as the entry in ⋯. |
   | `REMOVE_FROM_LIBRARY` | `LibraryContent.removeRelease`, as the entry in ⋯. No confirmation. |
   | `REMOVE_DOWNLOADS` | The removal of the downloads of the page tracks, with the pill `ALL_DOWNLOADS`, or `DOWNLOAD` when the track count is 1. |
   | `NOT_AVAILABLE` | The plus is gray. A tap shows `reason` in the pill position for 3 seconds. With no reason, a tap does nothing. |

7. `REMOVE_DOWNLOADS` also clears each failed download of the page. ⋯ and the button use the same function.
8. The accessibility label is the word of the state. The click label is `hint`. A button that is not available is disabled
   for TalkBack in the same way as a tool of the queue bar, and a tap still gives the reason.
9. A pending undo pill comes back after the reason. Keep that behavior of `PushNotice`.
10. `MarkForDeletion` now stops the running downloads, and `Keep` puts them back with their queue position. So
    `LibraryContent` does not send `Stop` in a removal, and it does not keep `stoppedDownloads`. **Undo** sends only `Keep`.
11. Use `completeTracks` of the feed page for the state of the track list in `pageActions`, when the pin did not do it.
12. The entries of ⋯ do not change.

The person glyph of **Follow** (R-FOLLOW-1) and the icons of the rows are not in this task.

## Files

Change only the files of the table, `ui/FeedPageScreen.kt`, `ui/PageScreen.kt`, and tests in `app/src/test`. Search for each
use of a function that you delete. Change a citation of ADR 0126 to ADR 0179 only in code that you change. Do not change
`AGENTS.md`, an ADR or `scripts/`.

## Acceptance criteria, mechanical

1. For each of the seven states with the release in the Library or not, a test proves that a tap does the action of
   `pageButton` and that the click label is its hint.
2. A test on the public page: a tap adds the release with no pill. A second tap removes it, and the pill has **Undo**.
   **Undo** puts back the release, its complete file and its stopped download. The late end of a stopped task changes
   nothing.
3. A test: the release is not in the Library, but one track is saved with a file. A tap removes the downloads, the pill
   shows "Undo remove all", the track stays in the Library, and the state is "Not in Library". The same test with only a
   failed download clears it.
4. A test: `NOT_AVAILABLE` with a reason shows the reason and adds nothing. With no reason, a tap shows nothing. A pending
   undo pill comes back after 3 seconds.
5. A test: the private page removes with one tap, shows the pill and closes, and **Undo** puts the release back.
6. `ReleaseStateControlTest` proves one height of the action row in each state at the font scales 1 and 2, and that the
   ring has no square.
7. Delete each test of a rule that is gone. Do not make an assertion weaker to get a pass.
8. The unit tests and `lintDebug` pass.

## Acceptance criteria, visual

1. The Library sign is clear in the light and dark appearance, and it looks like the symbol of the Library tab.
2. The gray plus looks different from the plus that is active.

## Checks

One Gradle build at a time:

```sh
env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches \
  'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --offline :app:testDebugUnitTest
```

Add `--tests 'NAME'` during the work. Run all the tests one time at the end.

## Constraints

Do not commit. Write comments in Simplified Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`). Read
`/home/citizen/.agents/skills/drunk-user-design/SKILL.md` before the screen change. Put temporary files of more than 100 MB
in `build/`. Delete your temporary files at the end. If two rules disagree, stop and report.
