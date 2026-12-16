# Task energy-003: The Release Build Has R8, Resource Shrink And A Baseline Profile

Date: 2026-12-16. Source: item E3 of the orchestrator brief
`~/build/musicindex-research/research_notes/performance/android-energy-defects-brief.md` (research commit `cbd0e1c`).
The brief is a request, not a binding rule. This task corrects a defect in the build of one module, so it has no ADR.

## Goal

`app/build.gradle.kts:132` sets `isMinifyEnabled = false`. The build has no resource shrink, no `profileinstaller`
and no Baseline Profile. A Baseline Profile is a list of classes and methods that Android compiles ahead of time at
install. It makes the start and the first scroll faster. This is an established Android term.

Make these changes:

1. In the `release` block, set `isMinifyEnabled = true` and `isShrinkResources = true`. Add
   `proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")`.
2. Write `app/proguard-rules.pro` with keep rules for the UniFFI bindings (package `uniffi.**`) and for JNA
   (`com.sun.jna.**`, and each class that implements `com.sun.jna.Callback` or extends `com.sun.jna.Structure`).
   JNA finds the fields and the callbacks of the bindings by reflection. Add `-dontwarn` lines only for classes that
   R8 names in a warning, for example `java.awt.**` of JNA. Give each rule a one-line comment with its cause.
3. Add a Baseline Profile module `:baselineprofile` with the `androidx.baselineprofile` Gradle plugin, a Macrobenchmark
   generator test and a start benchmark. The generator walks these screens: the start, **Live**, **Library**,
   **Search** and one release page. Add `androidx.profileinstaller` to `:app`. Put each version in
   `gradle/libs.versions.toml`.
4. The generator needs a device, and this task has no device. Write the generator, and let the main session run it.
   Do not write a profile by hand. If the plugin needs a profile file to build, add an empty
   `app/src/main/baselineProfiles/` folder only.
5. The F-Droid build must stay reproducible (ADR 0002 R-FDROID-3). The F-Droid recipe builds only `:app`. Make sure
   that `:app:assembleRelease` does not need a device and does not run the generator.
6. Build `:app:assembleRelease` and read the R8 output. Correct each missing class.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Release build type | extend | app/build.gradle.kts | Add the shrink settings to the existing `release` block. |
| Version catalog | extend | gradle/libs.versions.toml | Add the new library and plugin versions. |
| Module list | extend | settings.gradle.kts | Add `:baselineprofile`. |
| Keep rules | new | app/proguard-rules.pro | Searched `app/`, the root folder and `scripts/`. The repository has no keep rules file. |
| Baseline Profile module | new | baselineprofile/ | Searched `settings.gradle.kts` and the root folder. The repository has no benchmark module. |

## Rules

- Do not change `~/build/musicindex-lib` or the F-Droid recipe in `scripts/fdroid/`.
- Do not change files outside the table.
- Do not commit. Leave the change in the working tree. The main session reads the diff and commits.
- Write comments in Simplified Technical English. The skill is `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- `/tmp` is a RAM disk. Put a file of more than 100 MB in `build/`. Delete your temporary files at the end.
- Run Gradle with the in-process Kotlin compiler, and stop the daemon after the run.
- Do not start an emulator.

## Acceptance Criteria

Mechanical:

1. `:app:assembleRelease` passes with R8 and resource shrink on, with no R8 error.
2. The gate passes:
   `env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 900 scripts/check.sh`, then
   `./gradlew --stop`.

Done by the main session:

1. Run the generator on the emulator, and add the profile that it writes.
2. Install the release APK, start it and play a station (brief M4).
3. Run `scripts/fdroid-test-build.sh` after the commit (brief M5).
4. Measure N3 of the brief.

## Result

Code done on 2026-12-16 by gpt-6.1-sol (medium). The main session read the diff and ran the gate.

- The release build has R8 and resource shrink on. The release APK fell from 37.5 MB to 24.5 MB.
- `app/proguard-rules.pro` keeps `uniffi.**`, `com.sun.jna.**`, and the JNA callbacks and structures. It has four
  `-dontwarn` lines for the AWT classes that R8 named.
- The module `:baselineprofile` has the generator and a start benchmark. `automaticGenerationDuringBuild = false`, so
  `:app:assembleRelease` needs no device.
- Criteria 1 and 2: met. The gate passed.
- The main session generated the profile on the emulator (API 37, x86_64) with
  `:app:generateReleaseBaselineProfile`. The files are in `app/src/release/generated/baselineProfiles/`.
- N3, cold start of the signed release build after `cmd package compile -m speed-profile`, `am start -W -S`, 5 runs:
  before 1057, 977, 968, 983 and 960 ms (median 977). After 871, 844, 1130, 1340 and 1048 ms (median 1048).
  The emulator uses a software GPU and shares the host. These values show no clear change. V1 on a real phone stays open.
- The signed release APK is 37,559,592 bytes before and 24,701,438 bytes after.
- M4: the release build with the profile starts and plays HeyCitizen Test Radio. The log has no crash, JNA or R8 error.
- M5 is open. In the agent sandbox, `~/.rustup` is read-only, so the recipe step `rustup toolchain install` stops.
  The operator runs `scripts/fdroid-test-build.sh` on the host.
- The main session corrected two defects of `scripts/fdroid-test-build.sh`. The local lint takes the categories from
  the recipe. The script removes the APK of an earlier run. Before, `fdroid build` skipped a version with an APK, and
  the script reported a pass for the old APK.
