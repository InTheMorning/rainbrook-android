# Library First Segment Task 001: The Library Opens New Or Artists

Owner: musicindex ADR 0155 R-NEW-1 items 5 to 9.
Status: done, 2026-12-31. Sender: the orchestrator session. This task comes after `lib-pin-task-002.md`.

## Goal

The Library opens on **New** when **New** has a row. If not, it opens on **Artists**. A segment that the person selected
always wins, also after Android restores the app.

## Files to read

- `/home/citizen/.agents/skills/asd-ste100/SKILL.md`, for each comment and text
- `/home/citizen/build/musicindex/docs/adr/0155-*.md`, R-NEW-1 items 5 to 9
- Below `app/src/main/java/org/rainbrook/rainbrook/`: `library/LibraryModel.kt`, `library/LibraryContent.kt`, `ui/AppFrame.kt`
  and `ui/LibraryRoot.kt`
- The tests `LibraryModelTest`, `LibraryContentTest`, `LibraryPodcastsUiTest`, `LibrarySelectionUiTest` and
  `app/src/androidTest/java/org/rainbrook/rainbrook/ui/AccessibilityAuditTest.kt`

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Library state | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryModel.kt | It also keeps if the person selected the segment. |
| Library content | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | It owns the crate model, and it lives as long as the app process. |

## Design

1. `LibraryContent` gives `firstSegment: StateFlow<LibrarySegment?>`. A function for the show of the Library waits for the load, then
   calls `LibraryModel.firstSegment()` one time and keeps the result for the app process. A new crate model after a node
   change does not change it. It does not wait for the node options. A failure of the load must not keep the value null for all time:
   use the behavior that `loaded` has now.
2. `AppFrame` calls that function when the Library destination shows, before `readFollowedFeeds`.
3. `LibraryState` gets `selected: Boolean`, with the default false. `select(segment)` sets it to true. A change of Sort, Show or View does not
   change it. `encode` stores it as the version `library4`. An older version gives the default state.
4. While `selected` is false, the shown segment is `firstSegment`. While that is also null, the Library shows its title bar and a progress
   indicator with `loadingLabel()`, and no tray and no list of a different segment. The app must never show **Releases** for a moment.
5. Delete `LibrarySegment.first`. Correct each test that used it. Give a test that needs **Releases** an explicit state.
6. The sequence of the segments and the empty state of **New** do not change.

## Mechanical criteria

Unit tests prove each one. A failure message names musicindex ADR 0155 R-NEW-1.

1. With no New row, the content gives **Artists**. With one New row in the stored files, it gives **New**.
2. The value is null before the load. After the load, it arrives with no node options.
3. New rows that arrive later, and a node change, do not change the value.
4. `decode(encode())` keeps a selected segment and the flag. With no selection, the first segment applies after the restore.
5. In a Compose test, a selection of **Tracks** stays when `firstSegment` arrives after it or before it.
6. In a Compose test, no segment and no list shows while the value is null.

## Visual criteria

1. With an empty **New**, the Library opens on **Artists**. With items in **New**, it opens on **New**.
2. After a process restore, the segment that the person selected shows again.

## Working rules

- Do not commit, stage or push. Do not change `AGENTS.md` or an ADR. The main session does that.
- `/tmp` is a RAM disk. Put each file of more than 100 MB in `build/`. Delete your temporary files. Stop each Gradle daemon that you started.
- One Gradle build at a time. Run focused tests, not the full gate, with:
  `env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --offline testDebugUnitTest --tests 'NAME'`
  Also run `compileDebugAndroidTestKotlin`.
- Report the changed files, each test command with its result, and each open point.
