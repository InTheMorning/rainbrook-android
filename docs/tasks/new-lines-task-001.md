# Draw The Rows Of New From The Crate Lines

- Status: complete
- Owner: musicindex ADR 0180 R-ROWTEXT-1, R-ROWTEXT-4, R-CLIENT-2 and R-CLIENT-3, musicindex ADR 0155 R-NEW-4
- Request: orchestrator, 2027-01-01. The pin is musicindex-lib `dba9b96`. The packet is
  `~/build/musicindex-lib/docs/tasks/row-text-task-005.md`.

## Goal

The rows of the Library segment **New** show `NewRow.lines` of the crate. No code of the app reads `NewRow.subtitle` or a
field of group c of the packet, also in tests. The crate can then delete the fields.

Read the full packet first. Its sections "The sort" and "App steps, at the next pin" give the fields and the steps. Read
`~/.agents/skills/drunk-user-design/SKILL.md` before you change a screen. Do not change a different repository.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Row lines | extend | app/src/main/java/org/rainbrook/rainbrook/ui/RowLines.kt | `RowPart.text` gets the case `NewItem`. `RowTextLine` draws a line. |
| Row of New | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LibraryRoot.kt | It draws `row.subtitle` now. |
| Test form of a line | extend | app/src/test/java/org/rainbrook/rainbrook/ui/RowLineJson.kt | The case runners compare `lines` through it. |
| Audit | extend | app/src/androidTest/java/org/rainbrook/rainbrook/ui/AccessibilityAuditTest.kt | It has no row of **New**. |

## Rules

1. `NewItem` writes its `text` in the color of the other parts. Its test form is `new_item` with `text`. Compare the exact
   form with `api/cases/new-items-cases.json` of the packet repository at `dba9b96`.
2. Draw each line of `row.lines` with `RowTextLine`, in the text style `bodyMedium` that the row has now. A blocked row keeps
   its gray color for all parts (`partColor`). The row keeps its blue dot, its menu, its spoken text and its title. It gets no
   type dot.
3. From font scale 1.8, the lines have no limit. `RowTextLine` already does this.
4. A test that reads a group c field compares `lines`, or an other field that stays. Do not remove a check of a behavior.
   A case file of the pin can still have the field. Then remove the key from the expected object before the check. Do this in
   one helper, with a comment that names the packet. `LibraryRelease.typeWord`, `LibraryTrack.typeWord`, the fields of a header and
   `LiveTabRow.feedTitle` are group a, and they stay.
5. Keep the constructor arguments of the group c fields.
6. Do not write a rule for a text in Kotlin.

## The start

The binding of `dba9b96` is in `vendor/`. The app does not compile, because `when` has no branch for `NewItem`. The changes in
`AGENTS.md` and `scripts/build-musicindex-ffi.sh` are of the main session.

## Files

Change only files below `app/src`. Do not change `AGENTS.md` or this file, and do not commit. Write comments in Simplified
Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`). Put a temporary file of more than 100 MB in `build/`,
and delete your temporary files at the end.

## Acceptance

Mechanical:

1. A Robolectric test shows a **New** track row with a guest artist, and it has the track artist and not the release artist.
2. A Robolectric test shows a **New** release row with no artist. It has "Unknown artist" in the muted color (`outline`).
3. The runner of `new-items-cases.json` compares `lines` of each row.
4. `AccessibilityAuditTest` has a test `newRows` with the app theme, in light and in dark. It audits a release row with
   "Unknown artist", and a track row. Make the row composable `internal` if necessary.
5. No file below `app/src` reads `NewRow.subtitle` or a group c field. List in your report each read that stays, with its
   reason.
6. `testDebugUnitTest` passes.

Visual, main session: the segment **New** on the emulator at the font scales 1.0 and 2.0.

## Checks

```bash
export GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches
env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin
```

The main session runs the gate.

## Results

- The case file `new-items-cases.json` comes from the pin, through `scripts/build-musicindex-ffi.sh`.
- The compiler found no read of `NewRow.subtitle` or of a group c field in the app and its tests. For this check, the main
  session marked the fields as deprecated in the generated binding, and then restored the file.
- The constructor arguments of the fields stay until the pin of the second crate commit.
- As a control, one temporary read in each test folder gave the compiler warning. The control files are deleted.
- On the emulator, New showed the two corrected texts at font scales 1.0 and 2.0, with stored test data. A release with
  no artist showed "Unknown artist · EP · 3 tracks". A track showed the track artist and not the release artist.
- On the emulator, ⋯ of an empty playlist had only **Delete Playlist**. **Undo** opened the page again.
