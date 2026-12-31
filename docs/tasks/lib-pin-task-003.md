# Lib Pin Task 003: The Binding Of musicindex-lib 2874c51

- Status: complete.
- Owner: musicindex ADR 0117 R-CORE-3.
- Prose rules: `/home/citizen/.agents/skills/asd-ste100/SKILL.md`. Read it first.
- Limits: do not commit or stage. Do not start an emulator. Put no large file in `/tmp`, and delete your temporary
  files. Do not change `docs/`, `AGENTS.md`, `scripts/` or `vendor/`. The main session does that.

## Goal

The app and its unit tests build with the binding in `vendor/musicindex-ffi/kotlin`. The app keeps its present behavior
as far as the new binding permits. Later tasks add the new page button, the download settings and the list menus.

The examples of each changed call are in `../musicindex-lib/ffi/tests/kotlin/` (`api/ApiCases.kt`,
`download/DownloadCases.kt` and `library/LibraryCases.kt`). The API text is in `../musicindex-lib/api/README.md`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Download center | extend | app/src/main/java/org/rainbrook/rainbrook/download/DownloadCenter.kt | The download events have new fields. |
| Library binding | extend | app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt | `LibraryEffect` has a new case. |
| Artist browse model | extend | app/src/main/java/org/rainbrook/rainbrook/search/ArtistBrowseModel.kt | The sort is a `ListSort` in `ListSelections`. |
| Page actions state | extend | app/src/main/java/org/rainbrook/rainbrook/page/PageScreenState.kt | `pageActions` has two new parameters. |

## Rules

1. `DownloadCenter.start` sends `DownloadEvent.Settings` before `Launch`, with `autoDownload` false and `wifiOnly` false
   for the two types. With the default of the crate, no download starts before the app gives the network. `Launch` gets an
   empty `podcastGuids`. `MarkForDeletion` and `Keep` get the monotonic time of the center (`now()`).
2. `LibraryBinding` does nothing for `LibraryEffect.Download`. The model gives it only after an event that the app does
   not send.
3. `pageActions` gets the `MediumGroup` of the page after the kind, and `completeTracks` after `trackCount`. Use the
   real group of the page, and `FeedPageView.completeTracks`. A personal playlist gives true and `MediumGroup.MUSIC`. A
   private release and a Library page have all their tracks, so they give true. An artist page gives the value of its
   view, or true without a view.
4. `ArtistBrowseList` and `ArtistBrowseList.backstage` get the `NodeOptions` record. `ArtistBrowseModel.sort` takes a
   `ListSort` and sends `ArtistBrowseEvent.Lists` with the selection of `readListSelections(null, ListLayout.ROWS)`
   and `selectSort`. The model gets the `PhoneList` value of its list. `SearchRoot` reads the sorts and the labels
   from `ArtistBrowseView.menu`. Do not store the selection.
5. The four rail functions get `reverse`, with the value false.
6. `releaseStateText`, `ReleaseStateText` and `MoreSign` are gone. The tap on the state icon of a public release page
   shows `libraryItemWord` of the state. The next task replaces the icon.
7. Do not add an item to a menu that does not work. If the binding now gives **Reverse order** on a personal playlist,
   do not show it there.

## Mechanical criteria

1. `:app:compileDebugKotlin` and `:app:testDebugUnitTest` pass.
2. Each test that replays a shared case file reads the new fields and events of that file. No case is skipped. If a
   case needs a feature that the app does not have, the test sends the event directly to the binding.
3. A test proves that a job in `DownloadCenter` starts with no network event.
4. No test is deleted or weakened, except a test of `releaseStateText`. Change that test to rule 6. List each changed
   expected value in the report, with the lib rule that causes it.

## Visual criteria

None in this task. The main session does one playback check on the emulator.

## Test command

Run only one Gradle build at a time. Use this environment. A different one stops in `compileDebugKotlin`:

```bash
env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --offline :app:testDebugUnitTest
```
