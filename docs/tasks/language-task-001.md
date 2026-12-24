# Task language-001: Prepare The App For Translations

- Status: done on 2026-12-24
- Date: 2026-12-24
- Owning decision: musicindex ADR 0162 (`~/build/musicindex/docs/adr/0162-*.md`), commit `e06ebd4`
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

A delegate does not commit. It does not run `scripts/check.sh`. It does not change an ADR or `AGENTS.md`. It writes no
French text and makes no folder `values-fr`. The English text that a person sees does not change.

## Work

1. **The language declaration (R-LANG-3 item 3).** Add `app/src/main/res/xml/locales_config.xml` with `en` and `fr`.
   Give it to `android:localeConfig` of the application in the manifest. The attribute needs API 33 and the minimum of
   the app is API 26. Lint warnings are errors, so add `tools:targetApi="33"`. Do not use `generateLocaleConfig`.
2. **The remaining literal.** `AutoBoostModel.sendManualBoost` has the text "No boost. No V4V track plays.". The model
   has no resources. Make `ManualBoostOutcome.text` nullable. Null means that the lib has no text for the skip reason.
   `BoostSheet.kt` then shows the new string `boost_no_track`.
3. **A sentence is one message (R-LANG-4).**
   - `node_invalid_address` gets a fragment as its value. Replace it and its three fragments with three complete
     strings, for example "The address is not valid: use the https or http scheme.". `nodeResultText` selects one from
     the class of the error, and does not read `error.message`. Make the `when` exhaustive.
   - `boostOverrideMenuLabel` puts "Off" into `boost_override_menu`. Add one complete string `boost_override_menu_off`
     with "Auto-boost: Off".
4. **The guard (R-LANG-8).** Add `LanguageTest` in `app/src/test/java/org/rainbrook/rainbrook/`. It reads the resource
   files from the source folder.
   - A function compares the English names with the names of one language. The names come from `string`, `plurals` and
     `string-array`, without `translatable="false"`. An empty text is also absent.
   - The failure message is, for example: "ADR 0162 R-LANG-8: `fr` has no text for `retry`. Add the name to
     app/src/main/res/values-fr/strings.xml."
   - One test runs the function for each language folder `values-<language>` that has a `strings.xml`. There is none
     now. A second test gives the function a small French sample with an absent name and examines the message.
   - One test finds each such language folder, and `en`, in `locales_config.xml`. It also examines that the manifest
     names that file.

Do not change these: `boostCountText` and its strings (a subsequent task changes them), the comma lists of data, the
separator " · ", log lines, Diagnostics, Playback log, and the name of a license component.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| App labels | extend | `app/src/main/res/values/strings.xml` | It has the labels of the app. |
| Result text of the node page | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/NodeSettingsScreen.kt` | It selects the text of each result. |
| Boost sheet | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/BoostSheet.kt` | It shows the outcome of a manual boost. |
| Language guard | new | `app/src/test/java/org/rainbrook/rainbrook/LanguageTest.kt` | Searched `app/src/test` and `scripts/check.sh`: no test reads the names of `strings.xml`. |

## Acceptance criteria

All criteria are mechanical:

1. `LanguageTest` passes, and its sample test proves the failure message.
2. A test proves that a manual boost with no skip text gives a null text, and that the sheet then shows
   `boost_no_track`.
3. A test proves the complete text for each class of `NodeAddressException`.
4. A test proves "Auto-boost: Off" for the choice `Never`.

## Checks

Run `:app:testDebugUnitTest` for the changed test classes only, one time after the last edit:

```sh
env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --project-cache-dir build/gradle-home/project-cache :app:testDebugUnitTest --tests '*LanguageTest'
```

Add one `--tests` option for each other changed class. If Gradle does not start in the sandbox, say so in the report.
The main session then runs the tests.
