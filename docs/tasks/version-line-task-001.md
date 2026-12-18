# Version Line Task 001: The Settings Root Shows The Version Line

Owner: musicindex ADR 0083 R-VERSION-1, R-VERSION-2, R-VERSION-4, R-VERSION-8 and R-VERSION-9, and ADR 0013 R-NAV-7
item 3 of this app.

Source: a message from the orchestrator session on 2026-12-18. The operator asked for parity with the iPhone app.

Status: done on 2026-12-18, with the open points below.

Operator choice, 2026-12-18, relayed by the orchestrator session: remove the debug line of `ValueProbe` from the
**Diagnostics** page. The page has the content of the iPhone page `DiagnosticsSettingsView`, only **Playback log**.

## Files

- Read: `~/build/xcode/rainbrook/Rainbrook/Core/BuildValues.swift`, `~/build/xcode/rainbrook/Rainbrook/SettingsView.swift`
  and `~/build/xcode/rainbrook/scripts/write-build-values.sh`.
- Change: `app/build.gradle.kts`, `app/src/main/java/org/rainbrook/rainbrook/ui/SettingsScreens.kt`,
  `app/src/main/res/values/strings.xml` and `app/src/test/java/org/rainbrook/rainbrook/AmountCasesTest.kt`.
- New: `app/src/main/java/org/rainbrook/rainbrook/BuildValues.kt` and
  `app/src/test/java/org/rainbrook/rainbrook/BuildValuesTest.kt`.
- Delete: `app/src/main/java/org/rainbrook/rainbrook/ValueProbe.kt`. Only the debug line and its test used it.
  `AmountCasesTest` runs the same case "R-AMOUNT-4 item 4" from the case file.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Settings root | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SettingsScreens.kt | `SettingsRoot` gets the footer and the version line after the rows. |
| Build values and line | new | app/src/main/java/org/rainbrook/rainbrook/BuildValues.kt | Searched `app/src` for a version or a build value, and found none. The iPhone type is Swift, and the crate `musicindex-build-info` of musicindex-lib is a Rust build script. The two do not run in a Gradle build. The type follows the iPhone type. |
| Build value writer | new | app/build.gradle.kts | Searched `app/build.gradle.kts`. `writeLicenseNotices` writes assets from resolved libraries and is up to date when they do not change. The build values change at each build, so `WriteBuildValues` is a separate task that writes Kotlin source. |
| Copy button | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/BoostRoutes.kt | The same `LocalClipboard` and `ClipEntry` call as the address of a route row. |

## Design

1. The Gradle task `writeBuildValues` writes `GeneratedBuildValues` at each build, with the `versionName`, the git
   revision and the build time in UTC. It reads `RAINBROOK_GIT_REVISION` and `RAINBROOK_BUILT_AT` first. The iPhone
   app uses the same names. Without them, it reads `git rev-parse --short HEAD`, adds `-dirty` when
   `git status --porcelain --untracked-files=no` gives a line, and reads the clock.
2. `BuildValues.versionLine` gives the line form of R-VERSION-2 and R-VERSION-8 item 3. A blank value is not known.
3. The Settings root shows "Each change applies at once." below the rows, as the iPhone app does. The version line
   follows it in a `SelectionContainer`, with **Copy**. The test tags are `versionLine` and `copyVersionLine`, the
   same as the accessibility IDs of the iPhone app.
4. The **Diagnostics** page shows only **Playback log**.

## Acceptance Criteria

### Mechanical

1. `BuildValuesTest` shows the line with all values, with a `-dirty` revision, with one value and with no value.
2. `BuildValuesTest` shows that `BuildValues.current` has a version, a git revision and a build time in the form
   `2026-12-18T18:36:06Z` (R-VERSION-9 item 1).
3. `AmountCasesTest` passes without `ValueProbe`.
4. `scripts/check.sh` passes.

### Visual

1. The root of **Settings** ends with the footer and the version line. A long press selects the text, and **Copy**
   puts the line on the clipboard (ADR 0013 visual item 13).

## Open Points

1. The input values of the F-Droid build. ADR 0002 R-FDROID-4 says that the release does not need a reproducible
   build, so a clock value does not change ADR 0002. But the source scan of `fdroid build` removes the tracked file
   `gradle/wrapper/gradle-wrapper.jar` (ADR 0002 open item 4). Thus Git shows a change, and each F-Droid build gets
   the revision `-dirty` and the time of the F-Droid server. The options:
   1. Recommended: `writeBuildValues` also reads two Gradle properties, and the recipe gives them with `gradleprops`:
      the short hash of its `commit` and the commit time. The F-Droid line then names the clean commit, and two
      builds of one commit give the same values. This adds an input form to musicindex ADR 0083 R-VERSION-8 item 1,
      so the owner of that record decides it.
   2. The recipe writes the two values into a file in `prebuild`, and the task reads that file. This also adds an
      input form.
   3. No change. The F-Droid line shows the commit with `-dirty` and the build date of the F-Droid server.
2. A clock value changes `GeneratedBuildValues` at each build, so Gradle compiles that file again at each build. The
   iPhone app has the same cost.
