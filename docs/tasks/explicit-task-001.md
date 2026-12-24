# Task explicit-001: The Explicit Items, Their Mark And The Report

- Status: done, except the visual check of the operator
- Date: 2026-12-24
- Owning decision: musicindex ADR 0164 R-EXPLICIT-1 to R-EXPLICIT-6 (`~/build/musicindex/docs/adr/0164-*.md`)
- Library: musicindex-lib `49498160b9db7d02d58f4ca604554e7b8f1a233f`. The section Added On 2026-12-24 needs
  `95f8bb391ed1af473f7095bffdab862ff5d40d2e`.
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`
- Design rules: `~/.agents/skills/drunk-user-design/SKILL.md`

A delegate does not commit. It leaves the change in the working tree and reports it.

## Files To Read First

- `AGENTS.md` and ADR 0164
- `~/build/musicindex-lib/docs/tasks/explicit-task-001.md`, `explicit-task-002.md` and `explicit-task-003.md`: the
  binding functions and their rules.
- In `app/src/main/java/org/rainbrook/rainbrook/`: `search/CatalogFilter.kt`, `search/SavedFilterStore.kt`,
  `search/SearchModel.kt`, `live/LiveModel.kt`, `library/LibraryContent.kt`, `page/PageModels.kt`,
  `page/FeedPageModel.kt`, `page/PageScreenState.kt`, `library/LibraryRowModel.kt`, `ui/SettingsScreens.kt`,
  `ui/TrackRows.kt`, `ui/TrackRowSlide.kt` and `about/AboutRows.kt`.

## Work, Part 1: The Setting

1. `SavedFilterStore` keeps the value **Show explicit content**, with the default off, in its own key. The value does
   not depend on the saved text.
2. The Settings root has a switch row directly after **Saved filter**, in the same group: **Show explicit content**,
   and "Afficher le contenu explicite" in `values-fr`. The full row is the touch target. TalkBack reads one switch.
3. Each `ListFilter` gets the value: Search, the browse tabs, the artist names, the Live tab, the artist name page and
   the Library. With the setting off, each filter also has the `filterFields` of the node when the options are known,
   also with an empty saved text. The crate then sends `not_explicit=true`. A start of the app must send only one first
   request for each list.
4. A change of the setting sends the new filter to each open list. The crate then reads the list again.
5. Each feed page model gets `ExplicitItems(show, saved)` with the setting and `LibraryModel.savedItems()` before each
   page opens, and after each change of the setting. A model that only adds one item that shows on the screen (Add,
   Add to Playlist, Play Next, Add to Queue) sends `show = true`. Remove the fixed value of task video-002.

## Work, Part 2: The Rows And The Pages

1. Each row with `isExplicit` shows the mark: the letter "E" in a small box, after the title. A long title gets the
   ellipsis before the mark, so the mark always shows. TalkBack reads "Explicit" ("Explicite") after the title and does
   not read the letter. Make one composable for the title and the mark, and use it in each row and in the page header.
   The rows are those of Search, Browse, Live, the Library, "New", the playlists, the pages and **Up Next**.
2. Each Library tile of a release, an artist or a track with `isExplicit` shows the same mark after its title
   (musicindex ADR 0164 R-EXPLICIT-5 item 1).
3. A page shows `explicitNote` of its view below its list. The crate gives the text.
4. A withheld page shows its title, its mark and the note. It uses `header.actions` and makes no call of `pageActions`.
   It shows no cover, not a placeholder for a missing cover.
5. Play, Shuffle and Download use only the rows that show. The binding does this. Correct each location where the app
   uses a different list.

## Work, Part 3: The Report

1. The entry of the binding (`PageMenuItem.REPORT`, `TrackRowAction.REPORT`) shows with its label as the last item of
   ⋯. Remove the filters of task video-002. A live row gets no
   entry (section Added On 2026-12-24).
2. No entry shows for a private feed, a typed station, a personal playlist, a curator page or a selection of items.
3. The text comes from `reportMessage(subject, appVersion, language)`. The version is that of `BuildValues`. When the
   result is null, the app opens nothing.
4. `AboutLinks` has the constant `REPORT_ADDRESS`, `privacy@musicindex.org`.
5. The app opens the email app with `ACTION_SENDTO` and a `mailto:` address that has the encoded subject and text. Use
   `Uri.encode`. Do not test with `resolveActivity`, because Android hides other apps. Catch
   `ActivityNotFoundException`.
6. With no email app, a dialog shows the address and the text, and has **Copy** and **Close**. **Copy** puts the two
   on the clipboard. The dialog scrolls with a large font. Use the copy component that the app has.
7. The app sends nothing by itself. It keeps no copy of the report.

## Work, Part 4: The Documents

Correct "The Present Work" in `AGENTS.md`: the setting, the mark, the withheld page and the report. Do not write
history. Do not write that the app hides all explicit items, because the live node gives no flag for some rows.

Do not add a dependency. Do not write a rule of R-EXPLICIT-1 or R-EXPLICIT-3 in Kotlin.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Setting store | extend | `app/src/main/java/org/rainbrook/rainbrook/search/SavedFilterStore.kt` | It keeps the values of the catalog filter. |
| Catalog filter | extend | `app/src/main/java/org/rainbrook/rainbrook/search/CatalogFilter.kt` | It makes each `ListFilter`. |
| Settings rows | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/SettingsScreens.kt` | It has the switch row. |
| Page models | extend | `app/src/main/java/org/rainbrook/rainbrook/page/PageModels.kt` | It opens each page. |
| Address constants | extend | `app/src/main/java/org/rainbrook/rainbrook/about/AboutRows.kt` | ADR 0164 R-EXPLICIT-6 item 4 names it. |
| Mark of a title | new | `app/src/main/java/org/rainbrook/rainbrook/ui/ExplicitTitle.kt` | Searched `app/src/main` and `~/build/musicindex-lib`. No row has a mark after its title. |
| Report sender | new | `app/src/main/java/org/rainbrook/rainbrook/ui/ReportContent.kt` | Searched `app/src/main` and `~/build/musicindex-lib`. No code opens an email app. |

## Acceptance criteria

Mechanical:

1. A new installation has the setting off. The value stays after a new start.
2. The Settings root has the row directly after **Saved filter**.
3. With the setting off, each list model sends `showExplicit = false` and the node fields. A change of the setting
   sends the new filter to each open list. One start gives one first request for each list.
4. A page opens after the event `ExplicitItems` with the saved items. An add from a row sends `show = true`.
5. Semantics tests: a row and a page header with the mark read "Explicit", and the letter is not in the text for
   TalkBack. A row with no flag has no mark.
6. A withheld page shows the title, the note, **Share** when the app has it, and the report. It shows no cover.
7. The report is the last item of the menus of a release, a podcast, an artist, a playlist, a track and an episode.
   Each kind of Part 3 item 2 does not have it.
8. The intent has the address, the subject and the text, with a title that has `&`, `?`, `#`, a line break and an
   accent. With no email app, the dialog shows, and **Copy** copies the address and the text.
9. `LanguageTest` passes.

Visual, on the emulator and then for the operator:

1. The mark is easy to see and does not cut the title.
2. **Report This Content** opens a message with the correct item.

## Checks Of The Delegate

Run only focused tests, from the repository root:

```bash
env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --no-daemon :app:testDebugUnitTest --tests '*Explicit*' --tests '*Report*' --tests '*Filter*' --tests '*Search*' --tests '*Page*' --tests '*Live*' --tests '*Library*' --tests '*LanguageTest*'
```

The main session runs `scripts/check.sh`. Report the changed files, each decision that this file does not give, each
row with no mark and each check that did not run.

## Added On 2026-12-24: The Live Statement

Operator decision for musicindex ADR 0164 R-EXPLICIT-6, relayed by the orchestrator:

- A row with no ⋯ menu gets no new report menu. This includes the rows of Live Now, Starting Soon and Recently Live.
- One statement shows below the Explicit toggle. The library gives its text in a subsequent commit.
- ADR 0164 R-EXPLICIT-7 gives the statement. It shows with each value of the setting.
- ADR 0164 R-EXPLICIT-8 and ADR 0145 R-ABOUT-1 item 4 give the About row, directly after Support. Its value is the
  contact address. A tap opens an email with no prepared text.
- The first delegate run does not do this section, because the library commit does not exist yet.

## Choices Of The Main Session

- The mark follows the last word of the last line of a title.
- The switch row has the Material Symbol `visibility`, because the iPhone row has an eye. A row menu shows the report
  with `feedback`. The two icon meanings go to musicindex-assets (musicindex ADR 0147 R-ASSETS-3 item 6).
- A curator row of **New** is a new playlist of a followed curator. Its report has the kind of a playlist.
- **Add** and **Download** on a page with hidden tracks save only the tracks that show.
- With no email app, a tap on **Report a Content Concern** opens the dialog with the address, **Copy** and **Close**.
- The menu of a station from a feed has the report of its live item (ADR 0164 R-EXPLICIT-6 item 1).
