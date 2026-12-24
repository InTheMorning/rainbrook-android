# Task language-004: Give The App Language To All Boost Texts And Dates

- Status: done
- Date: 2026-12-24
- Owning decisions: musicindex ADR 0162 R-LANG-1, R-LANG-3 item 6, R-LANG-4 and R-LANG-5 item 5, and ADR 0163 R-DATE-1
- Binding: musicindex-lib `d4f48c38f9ab300d83f691d20228982f1341a6d2`, already in `vendor/musicindex-ffi`
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

A delegate does not commit. It does not run `scripts/check.sh`. It does not change an ADR, `AGENTS.md` or
`scripts/build-musicindex-ffi.sh`. Paths without a folder are below `app/src/main/java/org/rainbrook/rainbrook/`.
Read `docs/tasks/language-task-003.md` first. It gave `language_tag` and `BoostText`.

## The New Binding Functions

These functions now have `language: String` as the last parameter: `autoBoostHeart`, `autoBoostLineBefore`,
`autoBoostLineAfter`, each `boostEdit...`, each boost history text, `boostRoutes`, `boostSendButton`,
`boostRoutingFeeEstimate`, `boostPaymentsFooter`, `boostAutoBoostSettingsValue`, `boostOverrideTitle`,
`boostOverrideValue`, `boostAutoBoostFooter`, `boostAmountRangeText` and `boostSatsLabel`.
`boostHistoryPathText` gives the full text of the payment type, and it is not null.

## Work

1. **Screens.** Each call in a composable gets `stringResource(R.string.language_tag)`.
2. **No model keeps a finished binding text.** The process stays alive when the person changes the app language.
   - `BoostText`: replace `Line` with `Before(enabled, amount, hasValue, playedSeconds, thresholdSeconds)` and
     `After(title, sats, recipients, result)`. A `Before` with no text gives a null `autoBoostLine`, as now.
     If a test needs a fixed text, it uses the text that the binding gives.
   - `AutoBoostModel.heart`: keep the inputs of `autoBoostHeart` in a data class with `heart(language)`.
     `ui/AutoBoostHeart.kt` gets the heart with the tag.
   - `BoostSettingsModel`: `BoostField.error` keeps data, not a text. Add a sealed type for the error with the edit
     function, the refused text and the stored value, and `text(language)`. The error continues to name the value that
     stays. The checks in the model use `"en"`, because the validity does not depend on the language.
   - `BoostSheetState.amountError` becomes a flag, and the sheet gets the text from `boostAmountRangeText`.
3. **The payment type of a history part.** `ui/BoostHistory.kt` shows `boostHistoryPathText(part, tag)`. Delete
   `historyPartKind` and the strings `boost_history_keysend`, `boost_history_lightning_address` and
   `boost_history_lightning_address_path` from each `strings.xml`.
4. **Dates and numbers use the language of the labels (R-LANG-5 item 5).** A phone in German shows English labels, and
   now it shows German dates. Add one function `labelLocale(tag: String, system: Locale): Locale` in a new file
   `ui/LabelLocale.kt`. When the language of the system locale is the language of the tag, it gives the system locale,
   so `en-GB` keeps its date form. If not, it gives `Locale.forLanguageTag(tag)`. Add a composable that reads
   the tag and the first locale of `LocalConfiguration`. Use it for each `PageDates` call, for the date of
   `ui/BoostHistory.kt` and for the number of `ui/AutoBoostHeart.kt`. Remove the default `Locale.getDefault()` of the
   three `PageDates` functions, so that a caller cannot forget the locale. Log lines do not change.
5. **Tests.** Change the present tests to the new types. Do not make a present assertion weaker. Add these tests:
   - `BoostTextTest`: `Before` and `After` give the binding text, and a `Before` with no text gives null.
   - The error type gives the binding text of each of the five edit functions.
   - `LabelLocaleTest`: tag `en` with system `de-DE` gives `en`, `en` with `en-GB` gives `en-GB`, `fr-CA` with `fr-CA`
     gives `fr-CA`, and `fr` with `fr-BE` gives `fr-BE`.
   - A test proves the history text of a keysend part and of a Lightning address part against the binding.
   Also correct `app/src/androidTest`, because the binding signature changed there.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Boost text | extend | `app/src/main/java/org/rainbrook/rainbrook/boost/BoostText.kt` | It keeps a binding text as data. |
| Boost settings model | extend | `app/src/main/java/org/rainbrook/rainbrook/boost/BoostSettingsModel.kt` | It keeps the field errors. |
| Page dates | extend | `app/src/main/java/org/rainbrook/rainbrook/page/PageHeaderText.kt` | It formats each page date. |
| Label locale | new | `app/src/main/java/org/rainbrook/rainbrook/ui/LabelLocale.kt` | Searched `app/src/main/java` for `Locale`: no function selects the locale of the labels. |

## Acceptance criteria

All criteria are mechanical:

1. `rg "Locale.getDefault|getIntegerInstance\(\)" app/src/main/java` gives no result.
2. `rg "historyPartKind|boost_history_(keysend|lightning)" app/src` gives no result.
3. The tests of item 5 pass.
4. No `StateFlow` and no state class in `boost/` or `ui/` has a text that a binding function with `language` made.

## Checks

Run `:app:compileDebugAndroidTestKotlin` and the changed test classes one time after the last edit. Add one `--tests`
option for each class:

```sh
env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --project-cache-dir build/gradle-home/project-cache :app:compileDebugAndroidTestKotlin :app:testDebugUnitTest --tests '*LanguageTest'
```

If Gradle does not start in the sandbox, say so in the report. The main session then runs the tests.
