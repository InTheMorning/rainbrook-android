# Task about-001: The About Screen, The Licenses Screen And The Boost Text Notice

Date: 2026-12-16. The owner is musicindex ADR 0145 (accepted at musicindex `d4be518`), at
`~/build/musicindex/docs/adr/0145-the-about-screen-and-the-boost-text-notice-of-the-phone-apps.md`.
ADR 0002 R-FDROID-2 and R-FDROID-3 of this app also apply. The orchestrator sent the task on 2026-12-16.

Status: implemented. The gate and the visual checks remain open.

Terms:

- The **Rust notices file** is `ffi/notices/THIRD-PARTY-NOTICES.txt` of musicindex-lib. `ffi/tests/third_party_notices.rs`
  of musicindex-lib makes it. It is a project term.
- The **Gradle notices file** is the file that the new Gradle task of step 2 writes. It is a project term.
- **SPDX** gives a short identifier to each license, for example `Apache-2.0`. It is an established term.

## Goal

1. The binding comes from musicindex-lib `a992bb304a3a094ba1a85e2be75ee94a56d087f2`. The app copies the Rust notices
   file from that revision at build time.
2. The build makes the notices of the resolved Gradle libraries of the release variant (R-ABOUT-4 item 4).
3. Settings has the row **About**. It opens the About screen. The About screen opens the Licenses screen
   (R-ABOUT-1 to R-ABOUT-3).
4. The boost text fields have the footers P4 and P5 (R-ABOUT-5).
5. The app has no **App name** field and reads no stored app name. Each boost sends the fixed name
   (R-ABOUT-5 items 4 and 5, R-ABOUT-6 item 2).

These items are not in this task:

- The change of ADR 0004 R-NAV-7 item 3. The main session writes it.
- The emulator screenshots. The main session makes them.
- The F-Droid recipe in `scripts/fdroid/`. It names the release commit `22043b9` and its lib revision. Do not change it.
- A version line in Settings (R-ABOUT-1 item 2).

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Binding build and copy | extend | scripts/build-musicindex-ffi.sh | Change `lib_revision` and copy the notices and the two license files of the lib with the binding. |
| Release dependency list | extend | app/build.gradle.kts | `writeReleaseDependencies` already resolves `releaseRuntimeClasspath`. The new notices task uses the same resolution and adds the POM licenses. |
| Settings rows and routes | extend | app/src/main/java/org/rainbrook/rainbrook/navigation/NavState.kt | `SettingsRows.rows` and `Page` get the new rows and pages. |
| Settings page layout | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/SettingsScreens.kt | Use the title bar and row style of `DiagnosticsScreen` and `PlaybackSettingsScreen`. |
| Open a link in the browser | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/PageHeader.kt | Use `LocalUriHandler.openUri`, as the support links do. |
| Boost settings | extend | app/src/main/java/org/rainbrook/rainbrook/boost/BoostSettingsModel.kt | Remove `appName`. |
| Gradle notices task | new | app/build.gradle.kts | Searched `~/build/musicindex-lib`, this repository, and these tools: the AboutLibraries Gradle plugin (a third-party plugin that can read license texts from the network), the Google `oss-licenses-plugin` (its screen needs `play-services-oss-licenses`, which is proprietary, ADR 0002 R-FDROID-2), and `app.cash.licensee` (it checks licenses, but it makes no license text). An extension of `writeReleaseDependencies` adds no dependency and no network read. |

## Steps

### Step 1: The lib revision and the Rust notices

1. In `scripts/build-musicindex-ffi.sh`, set `lib_revision=a992bb304a3a094ba1a85e2be75ee94a56d087f2`.
2. The script copies these files from `$src` to `$out/notices/`: `ffi/notices/THIRD-PARTY-NOTICES.txt`, `LICENSE` as
   `musicindex-lib-LICENSE`, and `LICENSE-EXCEPTION` as `musicindex-lib-LICENSE-EXCEPTION`. Add the folder to the
   comment at the start of the script. Change the stamp line so that a change of this list builds again.
3. Change `AGENTS.md` line 25: the binding is at musicindex-lib `a992bb304a3a094ba1a85e2be75ee94a56d087f2`.
4. Run the script with `MUSICINDEX_LIB=$HOME/build/musicindex-lib`.

### Step 2: The Gradle notices task

Add a task `writeLicenseNotices` to `app/build.gradle.kts`. It is configuration-cache compatible.

1. It reads the same components as `writeReleaseDependencies` (`releaseRuntimeClasspath`).
2. For each module component, it resolves the POM file and each parent POM. It reads the `<licenses>` of the
   first POM in that chain that has them.
3. A table in the build script maps each license name or URL to an SPDX identifier. If a license has no entry,
   the task fails with a message in this form:

   ```text
   musicindex ADR 0145 R-ABOUT-4: com.example:lib:1.0 has the license "Name" with no SPDX identifier. Add the
   name to the license table in app/build.gradle.kts, and add its text to app/licenses/ if it is new.
   ```

4. The license texts are files in `app/licenses/`, one for each SPDX identifier in the table:
   `Apache-2.0.txt`, `MIT.txt`, `BSD-3-Clause.txt` and `LGPL-2.1-or-later.txt` on 2026-12-16. Copy
   `Apache-2.0.txt` and `LGPL-2.1-or-later.txt` from `/usr/share/licenses/spdx/`. Use the SPDX template text for
   `MIT` and `BSD-3-Clause`. Each text must be the full license text.
5. It reads `META-INF/NOTICE`, `META-INF/NOTICE.txt` and `META-INF/NOTICE.md` from each JAR, and from `classes.jar`
   in each AAR, if they are there.
6. It writes `build/generated/notices/notices/gradle-notices.json`: one object for each component, with `group`,
   `name`, `version`, `licenses` (the SPDX identifiers, in POM sequence) and `notice` (the notice text or null).
   Sort the objects by group, name and version. Write no time, no absolute path and no host value. Two runs give
   the same bytes.
7. It copies the files of `app/licenses/`, the root `LICENSE` and the root `LICENSE-EXCEPTION` into the same
   generated folder.
8. The `main` source set gets two asset folders: `build/generated/notices` (made by the task) and
   `vendor/musicindex-ffi/notices`. Each asset merge task depends on `writeLicenseNotices`.
   The assets are then at `notices/...` and at the top level of the assets. Select one layout and use it in step 3.

### Step 3: The license model

Add the package `org.rainbrook.rainbrook.about`.

1. `AboutLinks` has three constants: `PRIVACY_POLICY = "https://musicindex.org/rainbrook/privacy"`,
   `SUPPORT = "https://musicindex.org/rainbrook/support"` and
   `SOURCE_CODE = "https://github.com/InTheMorning/rainbrook-android"`. No other file has these addresses
   (R-ABOUT-2 item 4).
2. `AboutRows.rows` gives four rows in this sequence: Privacy Policy, Support, Source Code and Licenses. Each row has
   its string resource. The first three have their address. Licenses has a page.
3. `LicenseList` reads the Rust notices file and the Gradle notices file from an input stream source. Thus a
   unit test can give it the files. It gives a list of `LicenseEntry` (name, version, license expression, detail
   text):
   - The first row is the app: name "Rainbrook", license "AGPL-3.0-only WITH LICENSE-EXCEPTION". Its detail text is
     the root `LICENSE` and then `LICENSE-EXCEPTION`.
   - The second row is musicindex-lib, with the same license. Its detail text is `musicindex-lib-LICENSE` and
     then `musicindex-lib-LICENSE-EXCEPTION`.
   - Then each crate of the section **Crates** of the Rust notices file, and each Gradle component, sorted by name.
     The name of a Gradle component is `group:name`. The license expression of a Gradle component joins its
     identifiers with " OR " when the POM gives more than one. Keep the expression of a crate as the file gives it.
   - The detail text of a crate is each block of the section **License texts** whose "This text applies to" list
     names the crate and its version. An MPL-2.0 crate also gets its line from the section **Source of the MPL-2.0
     crates** (R-ABOUT-3 item 2).
   - The detail text of a Gradle component is the text of each of its licenses, then its notice text.
4. The parse fails with a clear exception if the Rust notices file has no section **Crates** or **License texts**.
   Do not show a list with missing rows.

### Step 4: The screens

1. `SettingsRows.rows` ends with **About** after **Diagnostics**. `SettingsRoot` shows it with no value at its end.
2. `Page` gets `About`, `Licenses` and `LicenseDetail` (with the index of the entry or its name and version). Add
   each to the route key encode and decode of `NavState`. Back returns to the page before.
3. The About screen has the title **About**, the four rows of `AboutRows`, and the footer P3. A link row calls
   `LocalUriHandler.openUri`.
4. The Licenses screen has the title **Licenses**. It is a `LazyColumn`, with one row for each entry: the name and
   the version, then the license expression in a second line. Load the list once, off the main thread.
5. The detail screen has the name as title and the detail text in a `LazyColumn`, with one item for each paragraph,
   in a monospace font. Long texts must not block the main thread.
6. Strings in `res/values/strings.xml`, with the words of ADR 0145 §The Shown Words:
   - `about`: About
   - `privacy_policy`: Privacy Policy
   - `support`: Support (if a string with these words exists, reuse it)
   - `source_code`: Source Code
   - `licenses`: Licenses
   - `about_footer`: Rainbrook is free software under the GNU AGPL 3.0.
   - `boost_text_notice`: The artists and podcasters that receive a boost also receive the boost message and your
     name. Choice 5 gives these words.
   - `boost_sheet_message_notice`: The artists and podcasters that receive this boost also receive the message.

### Step 5: The boost text notice and the removal of App name

1. `BoostsScreen`: remove the **App name** field. Show `boost_text_notice` below the name field, in the style of a
   footer (`bodySmall`, the color `onSurfaceVariant`).
2. `BoostSheet.kt`: show `boost_sheet_message_notice` below the **Message** field, in the same style.
3. Remove `appName` from `BoostSettingsStorage`, `BoostSettingsStore`, `BoostSettingsModel` and its state, and
   `editAppName`. Remove the string `boost_app_name`. Do not touch `app_name` (the app label).
4. `BoostSettingsStore` removes the key `rainbrook.autoBoost.appName` from the preferences once, when it is made
   (R-ABOUT-5 item 5).
5. In `AutoBoostModel`, each `BoostSender` gets `boostDefaultAppName()`. No code calls `boostAppName`,
   `boostStoredAppName` or `boostEditAppName`.

### Step 6: The tests

Each test name tells what it proves. Add each test to the test file of its class.

1. `NavStateTest` and `WalletModelTest`: `SettingsRows.rows` ends with About after Diagnostics. The route keys of the
   three new pages encode and decode.
2. A unit test of `AboutRows`: the four rows, in sequence, with the addresses of R-ABOUT-2.
3. `BoostSettingsModelTest`: the state class and the model have no member with the name `appName` (Kotlin
   reflection). Change the tests that use `appName` now.
4. `BoostSettingsStoreTest`: a stored `rainbrook.autoBoost.appName` is gone after the store is made.
5. `AutoBoostModel` test: a boost sends `boostDefaultAppName()` as the app name, if the existing tests capture the
   sender. If not, report it.
6. A build test `LicenseListTest`. Give three files to the unit tests as system properties, as
   `rainbrook.releaseDependencies` is now: the Gradle notices file, the Rust notices file and the release
   dependency report. The test proves:
   - The first two rows are the app and musicindex-lib.
   - The other rows have one row for each crate of the Rust notices file. They also have one row for each line of
     the release dependency report. They have no other row.
   - Each row has a license expression and a detail text that is not empty.
   - The rows after the first two are sorted by name.
7. A unit test of the parse: a short Rust notices text with one MPL-2.0 crate gives the source line in its detail.

## Acceptance criteria

### Mechanical

1. `scripts/check.sh` passes.
2. `NavStateTest` shows that `SettingsRows.rows` ends with About after Diagnostics.
3. A unit test shows that `AboutRows.rows` has the four rows in the sequence of R-ABOUT-1 item 4, with the addresses
   of R-ABOUT-2.
4. `BoostSettingsModelTest` shows that the model has no `appName`.
5. `LicenseListTest` compares the list with the Rust notices file and the release dependency report.
6. `grep -rn "boostAppName\|boostStoredAppName\|boostEditAppName\|boost_app_name" app/src` finds nothing.
7. Two runs of `writeLicenseNotices` with `--rerun-tasks` give the same SHA-256 for `gradle-notices.json`. Record
   the hash.
8. The release dependency report has the same libraries as before this task.

### Visual

The main session and then a person check these items:

1. Settings shows **About** as the last row.
2. The About screen shows the four rows and the footer.
3. The Licenses screen shows Rainbrook and musicindex-lib first. A tap shows a license text.
4. The Boosts screen shows the footer below the name field **Your name**, and no **App name** field.
5. The boost sheet shows the footer below **Message**.

## Checks

```bash
MUSICINDEX_LIB=$HOME/build/musicindex-lib scripts/build-musicindex-ffi.sh
MUSICINDEX_LIB=$HOME/build/musicindex-lib MUSICINDEX_ASSETS=$HOME/build/musicindex-assets \
  env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 1500 scripts/check.sh
./gradlew --stop
```

## Rules For The Delegate

- Write each comment and each document in Simplified Technical English. The skill is
  `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- Do not commit. Leave the change in the working tree and report it. The main session reviews the diff, runs the
  checks and commits.
- Do not change files in `~/build/musicindex-lib`, `docs/adr/`, `docs/README.md` or `scripts/fdroid/`.
- Put files of more than 100 MB in `build/`, not in `/tmp`. Delete your temporary files. Run one Gradle build at a
  time, and run `./gradlew --stop` after each build. Use the in-process Kotlin compiler as in §Checks.
- Stop and report when a step needs a design choice that this file does not give.

## Choices

1. Main session choice: the Gradle notices tool is an extension of `writeReleaseDependencies` (ADR 0145 open point
   3). §Base components records the tools that the main session examined.
2. Main session choice: the license texts of the Gradle libraries are files in `app/licenses/`. A new license fails
   the build until a person adds its text.
3. Orchestrator choice, 2026-12-16: the pin is musicindex-lib `a992bb3`, with rustc 1.99.1. Its Rust notices file
   adds the section "Rust standard library" after "License texts".
4. Main session choice: `LicenseList` shows the section "Rust standard library" as one row, with the license
   expression `Apache-2.0 OR MIT` and the rustc version of the file. The parser removes the separator line at the
   end of each license block.
5. Operator choice, 2026-12-16, through the orchestrator: the footer P4 is "The artists and podcasters that receive a
   boost also receive the boost message and your name."
6. Orchestrator choice, 2026-12-16: `scripts/build-musicindex-ffi.sh` stops when the rustc version line of the Rust
   notices file differs from its toolchain. The failure message names musicindex ADR 0145 R-ABOUT-4 and the fix.
7. Orchestrator choice, 2026-12-16 (parity with Rainbrook): the name field of **Each boost** has the label
   **Your name**, with no placeholder text. TalkBack also reads "Your name". The footer P4 says "your name", and the
   field must show the same words. The string `boost_from` ("From") is removed.
8. Orchestrator choice, 2026-12-16: the pin moves to musicindex-lib `6db96ba`. That commit removes the App name
   functions of the binding (R-ABOUT-6, last step), so the binding of the app has no dead function.

## Result

Status: done on 2026-12-16. The visual checks stay open for a person.

The delegate (ChatGPT) made steps 1 to 5. The main session reviewed the diff and made these changes:

- The pin moved to musicindex-lib `a992bb304a3a094ba1a85e2be75ee94a56d087f2` (choices 3 and 6), then to
  `6db96ba4f6cfd5b7cdf8c4b18bfcb51e50e3ec98` (choice 8).
- `LicenseList` shows the Rust standard library as one row (choice 4).
- The P4 footer has the words of choice 5, and the name field has the label of choice 7.
- `AGENTS.md` has the About bullet and the boost name lines.
- ADR 0004 R-NAV-7 item 3 has the row **About**, and ADR 0004 has the "Changed by" line of musicindex ADR 0145.

The main session verified these results:

- `scripts/check.sh` passed on a clean copy of the staged files. The gate ran 408 unit tests with no failures, and
  lint passed.
- Mechanical criteria 2 to 6 are tests in the gate or a search. The search of criterion 6 found nothing.
- Criterion 7: two runs of `writeLicenseNotices --rerun-tasks` gave the SHA-256
  `da0d37d8ff961f54a15ca4d00d185414d4333474a3d18deddeff46deaed55bf5`.
- Criterion 8: the change adds no `implementation` dependency. It adds only `testImplementation(kotlin("reflect"))`.
  The report and `gradle-notices.json` each have 152 libraries.
- The binding script stops at a pin whose notices file names rustc 1.93.1. It passes at `a992bb3` and at `6db96ba`.
- The emulator shots show Settings, About, Licenses, a license text, the Boosts footer and the boost sheet footer.

These items stay open:

- Visual criteria 1 to 5 need a person.
- ADR criterion 5 (the F-Droid build stays reproducible with the notices step) needs a run of
  `scripts/fdroid-test-build.sh` after the recipe names a commit with this change.
- The MIT and BSD texts in `app/licenses/` are the general texts. Most Gradle libraries give no copyright lines. The
  screen shows copyright lines only from a NOTICE file in the library (R-ABOUT-3 item 1).
