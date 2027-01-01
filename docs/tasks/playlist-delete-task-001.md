# Take Delete Playlist From The Crate Menu

- Status: complete
- Owner: musicindex ADR 0166 R-PAGEHEADER-1 item 3, Rainbrook ADR 0044 items 45 to 47 and 49, musicindex ADR 0180 R-ROWTEXT-4
- Request: orchestrator, addition to the packet, 2027-01-01. The pin is musicindex-lib `fba6f1e`.

## Goal

The crate gives **Delete Playlist** as the last entry of ⋯ on a personal playlist page, also with no tracks. The entry is red.
**Undo** gives the playlist back and opens its page again. In "In your Library" of Search, a show gets its matched episode as a
third line.

Read `~/.agents/skills/drunk-user-design/SKILL.md` before you change a screen. Do not change a different repository.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Page menu | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PageHeader.kt | `PageMenuItems` draws each entry of the crate. |
| Supported entries | extend | app/src/main/java/org/rainbrook/rainbrook/page/PageHeaderText.kt | `PageMenu` selects the entries that the app has. |
| Playlist page | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PersonalPlaylists.kt | It has its own **Delete Playlist** entry now. |
| Undo | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | It keeps the undo number and gives the state back. |
| Undo pill | extend | app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt | It has the tap of **Undo** and the navigation. |
| Row lines | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/RowLines.kt | `LibraryRelease.lines` gives the matched item. |

## Rules

1. `PageMenuItem.DELETE_PLAYLIST` replaces the entry that `PersonalPlaylistScreen` adds. One entry shows, and it is the last.
2. The entry has the text `delete_playlist` in the color `error`, and no icon (musicindex ADR 0154 R-SLIDEICON-1 item 10).
3. The entry also shows for a playlist with no tracks. ⋯ must thus show on that page.
4. A tap closes the menu, deletes the playlist, closes the page and shows the undo pill. There is no confirmation.
5. **Undo** gives the playlist back with its tracks, and opens its page again. This applies only when the person deleted the
   playlist from its page. It uses the undo number, so **Undo** of a different action opens no page. Do not put a page on the
   stack two times. Select the **Library** destination when a different destination shows. Close the player when it is open.
6. The failure of the file write keeps the page and shows the error that the app has now.
7. Draw the matched episode of a show as the crate gives it. Do not add a rule in Kotlin.

## The start

The binding of `fba6f1e` is in `vendor/`. The app does not compile, because two `when` expressions in `PageHeader.kt` have no
branch `DELETE_PLAYLIST`. The changes in `AGENTS.md` and `scripts/build-musicindex-ffi.sh` are of the main session.

## Files

Change only files below `app/src`. Do not change `AGENTS.md` or this file, and do not commit. Write comments in Simplified
Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`). Put a temporary file of more than 100 MB in `build/`,
and delete your temporary files at the end.

## Acceptance

Mechanical, with Robolectric:

1. ⋯ of a personal playlist page has **Delete Playlist** one time, as the last entry, in the error color, with tracks and with
   no tracks.
2. A test selects **Delete Playlist** on the page. The page closes, the playlist is not in the Library and the pill shows. Then
   **Undo** gives the same playlist and tracks back, and the page is open one time.
3. **Undo** of a track removal opens no page.
4. The row of a saved show in "In your Library" shows the title of the matched episode as its third line.
5. `testDebugUnitTest` passes.

Visual, main session: the menu, the pill and the page after **Undo** on the emulator.

## Checks

```bash
export GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches
env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin
```

The main session runs the gate.

## Results

- The delegate reported 51 passed focused tests. The matched episode needed no change of the app, and a test examines its line.
- The main session read the diff and found no defect.
- The gate and the look on the emulator are checks of the main session.
