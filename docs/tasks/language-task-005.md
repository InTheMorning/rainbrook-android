# Task language-005: Give The App Language To Each Binding Text

- Status: done
- Date: 2026-12-24
- Owning decision: musicindex ADR 0162 R-LANG-1 and R-LANG-5 item 5
- Binding: musicindex-lib `5567434ca6b3a6f463394840104cea95c8dbef68`, already in `vendor/musicindex-ffi`
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

A delegate does not commit. It does not run `scripts/check.sh`. It does not change an ADR, `AGENTS.md` or
`scripts/build-musicindex-ffi.sh`. Paths without a folder are below `app/src/main/java/org/rainbrook/rainbrook/`.
Read `docs/tasks/language-task-004.md` first. If the design of this file does not work, stop and report.

## The Changes Of The Binding

- Each function or `view` that gives text has `language: String` as its last parameter, with no default. The generated
  Kotlin file in `vendor/musicindex-ffi` is the reference, and the compiler finds each call.
- `LimitsAction` is an enum class: `RELEASE_AT_PAUSE_LIMIT`, `STOP_AT_DROP_LIMIT` and so on. It has no message.
  `PlaybackState` has the new values `FailedAtDropLimit` and `FailedAtStallBudget`.
- Gone: `LibraryEvent.SavedFilter`, `LibraryView.curatorFilter`, `lists.missing`, `lists.searchMissing`,
  `libraryFilter`, `ReleaseKind`, and `feedHost`, `kind`, `releaseDate` and `durationSecs` of `SearchLibraryItem`.
- New: `storedTypeWordText(typeWord, language)`. The stored type word of a Library item stays English.
- New: `LibraryEvent.PublicPlaylistsFilter`. The app does not send it in this task.

## Work

1. **Composables.** Each call in a composable gets `stringResource(R.string.language_tag)`. A `remember` that keeps a
   binding text gets the tag as a key.
2. **The language of the process.** Add one class `LabelLanguage` in a new file `LabelLanguage.kt`. It has a
   `StateFlow<String>` with the text of `R.string.language_tag`. `RainbrookApplication` owns it, gives it the value at
   the start, and gives it the new value in `onConfigurationChanged`. Models get `StateFlow<String>` as a parameter.
   A unit test gives `MutableStateFlow("en")`.
3. **Views of the binding models.** `ListRunner` and the other owners of a `view(language)` read the current tag for
   each view. After a change of the tag, they publish the view again with no event and no request. This applies to
   `ListRunner`, `LibraryContent` (pill), `StationsModel`, `LiveModel` and `SearchModel` (field list and first view).
4. **No model keeps a finished binding text.** The process stays alive when the person changes the app language.
   - `wallet/WalletModel.kt` and `station/StationsModel.kt`: keep the code and its values, and make the text at the
     screen.
   - `search/SavedFilterEditor.kt` and `search/SavedFilterStore.kt`: keep the text of the field and a flag that tells
     that the check shows. The screen gets the errors and the warnings of `savedFilterCheck` with the tag. A check
     that only decides if the text is correct uses `"en"`.
   - The page **Add Private Feed** keeps the `PrivateFeedFetchError`.
5. **Playback errors.** The session extras hold codes, not sentences. The extra of a playback limit holds the name of
   the `LimitsAction`, and `playbackState` gives `FailedAtDropLimit` or `FailedAtStallBudget`. Rename
   `LIMIT_MESSAGE` to a name that agrees. Examine `LOAD_ERROR` in the same way: an own sentence of the app goes to
   `strings.xml` in `en` and `fr`, and the extra holds its code. The text for a Media3 error stays the status text of
   the lib for a failed state. The playback log keeps its lines.
6. **Stored type words.** `row.typeWord` of a saved release or track goes through `storedTypeWordText` where a screen
   shows it. `typeWord` of an index row is already in the language of the view. The comments of the generated Kotlin
   file tell which is which.
7. **Services and workers.** `PlaybackService` and `DownloadWorker` read the tag from `LabelLanguage` for each text.
   The artist text of the system controls changes after a language change at the next metadata change.
8. **Tests.** Change the present tests to the new signatures. Do not make a present assertion weaker, with one
   exception: `LibraryCasesTest` loses the fields and events that the binding removed. It gets the event
   `public_playlists_filter` if the case files have it; use the name of the case files. Also correct
   `app/src/androidTest`. Add these tests:
   - `ListRunnerTest` or its present equivalent: a change of the tag publishes the view again, asks the binding for the
     new tag, and performs no effect.
   - `PlaybackStateTest`: each limit code gives its `PlaybackState`.
   - The wallet and station models give a code, and the binding text of the code is not empty.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| List runner | extend | `app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt` | It publishes the views of the binding lists. |
| Playback state | extend | `app/src/main/java/org/rainbrook/rainbrook/PlaybackState.kt` | It reads the session extras. |
| Boost text | reuse | `app/src/main/java/org/rainbrook/rainbrook/boost/BoostText.kt` | It is the example of a text that a model keeps as data. |
| Label language | new | `app/src/main/java/org/rainbrook/rainbrook/LabelLanguage.kt` | Searched `app/src/main/java` for `language_tag`: only composables read it, and no flow has its value. |

## Acceptance criteria

All criteria are mechanical:

1. `:app:compileDebugKotlin`, `:app:compileDebugUnitTestKotlin` and `:app:compileDebugAndroidTestKotlin` pass.
2. The full unit tests pass.
3. No `StateFlow`, state class, saved state or session extra has a sentence that a binding function with `language`
   made, except a view that the binding model gives and the runner publishes again.
4. `rg '"en"' app/src/main/java` gives only checks that decide if a value is correct.

## Checks

Run this command one time after the last edit:

```sh
env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --project-cache-dir build/gradle-home/project-cache :app:compileDebugAndroidTestKotlin :app:testDebugUnitTest
```

If Gradle does not start in the sandbox, say so in the report. The main session then runs the tests.
