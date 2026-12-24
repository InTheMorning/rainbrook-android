# Task language-003: Give The App Language To The Binding Texts

- Status: done on 2026-12-24
- Date: 2026-12-24
- Owning decision: musicindex ADR 0162 R-LANG-1, R-LANG-4, R-LANG-5 item 5 and R-LANG-7
  (`~/build/musicindex/docs/adr/0162-*.md`)
- Binding: musicindex-lib `c2784c9f91fcc4c6ef66f526d2d09c9606c9c624`, already in `vendor/musicindex-ffi`
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

A delegate does not commit. It does not run `scripts/check.sh`. It does not change an ADR, `AGENTS.md` or
`scripts/build-musicindex-ffi.sh`. Paths without a folder are below `app/src/main/java/org/rainbrook/rainbrook/`.

## The New Binding Functions

- `boostStatusText(result, language)`, `boostRetryText(result, language)`, `boostSkipText(reason, language)` and
  `boostNoWalletText(language)`. The language is a BCP 47 tag.
- `boostCountText(count, unit, language)` with `CountUnit.SAT`, `TRACK`, `RELEASE` or `ARTIST`.

## Work

1. **The language of the labels (R-LANG-5 item 5).** Add the string `language_tag` with `en` to
   `values/strings.xml` and `fr` to `values-fr/strings.xml`, with a one-line comment. Do not set `translatable="false"`,
   because the guard must find an absent tag. A phone in German shows English labels, and this string then gives `en`.
   Do not read `Locale` or `Configuration` for the tag.
2. **The boost texts are data until the screen shows them.** The process stays alive when the person changes the app
   language, so the model must not keep a finished sentence.
   - Add `boost/BoostText.kt` with `sealed interface BoostText`. Its data classes and objects are `Status(result)`,
     `Retry(result)`, `Skip(reason)`, `NoWallet`, `Line(text: String)` and `Titled(title, text: BoostText)`. The
     function `text(language: String): String?` calls the binding. `Skip` gives null when the binding gives null.
     `Titled` gives "title. text". `Line` keeps a binding text that has no language parameter.
   - `AutoBoostModel.status` and `AutoBoostModel.autoBoostLine` become `StateFlow<BoostText?>`. `ManualBoostOutcome`
     gets `text: BoostText?`.
   - A skip with no binding text must not replace `status` and must not set `resultLine`, as now. The presence of the
     text does not depend on the language.
   - The log line in `skipped` uses `"en"` (R-LANG-7).
   - `ui/AppFrame.kt`, `ui/BoostSheet.kt` and the preview or test callers make the String with
     `stringResource(R.string.language_tag)`. The sheet shows `boost_no_track` when there is no text, as now.
     `BoostsScreen` and `BoostSheetContent` keep their `String?` parameters.
3. **Counts.** `boostSatsText(resources, sats)` uses `CountUnit.SAT` and the `language_tag` of the resources.
   `ui/LibraryRoot.kt` and `ui/PageSelection.kt` use `CountUnit` and the `language_tag`.
   Delete `unit_release`, `unit_releases`, `unit_artist`, `unit_artists`, `unit_track`, `unit_tracks` and `boost_sat`
   from the two `strings.xml` files. Keep `boost_sats`: it is the unit label of three amount fields.
4. **Tests.** Change the present tests to the new types. Do not make a present assertion weaker. Add these tests:
   - `LanguageTest`: the `language_tag` of `values` is `en`, and the `language_tag` of each language folder is the
     tag of that folder. The failure message names ADR 0162 R-LANG-5 and the file.
   - `BoostTextTest`: each kind of `BoostText` gives the binding text for `"en"`, `Skip` with a reason without a text
     gives null, and `Titled` joins the title. Read `vendor/musicindex-ffi` for a skip reason without a text.
   - A Robolectric test proves that `boostSatsText` gives "1 sat" and "5,000 sats" for English resources. Put it in the
     test class that already tests `boostOverrideMenuLabel`.

Do not translate `autoBoostLineBefore`, `autoBoostLineAfter`, `historyPartKind` or another binding text. A subsequent
lib task gives them a language parameter.

5. **Quebec French (operator choice, 2026-12-24).** The main session added `values-fr-rCA` with only the texts that
   differ, `fr-CA` in the declaration and the region check of `LanguageTest`. The tag `fr-CA` goes to the binding.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| App labels | extend | `app/src/main/res/values/strings.xml` | It gives the language that the labels use. |
| Boost model | extend | `app/src/main/java/org/rainbrook/rainbrook/boost/AutoBoostModel.kt` | It keeps the last status and the auto-boost line. |
| Count text | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/BoostOverrideSheet.kt` | `boostSatsText` is the one helper for sats. |
| Language guard | extend | `app/src/test/java/org/rainbrook/rainbrook/LanguageTest.kt` | It reads each language folder. |
| Boost text | new | `app/src/main/java/org/rainbrook/rainbrook/boost/BoostText.kt` | Searched `app/src/main/java`: no type keeps a binding text as data. |

## Acceptance criteria

All criteria are mechanical:

1. `LanguageTest` proves the tag of each language folder.
2. `BoostTextTest` proves the text of each kind.
3. `AutoBoostModelTest` proves the kind and the data of the status after a payment, a retry, a skip and no wallet.
4. `rg "unit_(release|artist|track)|boost_sat\b" app/src` gives no result.

## Checks

Run the changed test classes one time after the last edit. Add one `--tests` option for each class:

```sh
env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --project-cache-dir build/gradle-home/project-cache :app:testDebugUnitTest --tests '*LanguageTest'
```

If Gradle does not start in the sandbox, say so in the report. The main session then runs the tests.
