# Task saved-filter-002: Show Each Saved Item In The Library

- Status: done
- Date: 2026-12-24
- Owning decision: musicindex ADR 0128 R-QUERY-25 item 7 at musicindex `a3165f5`
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

A delegate does not commit. It does not run `scripts/check.sh`. It does not change an ADR, `AGENTS.md` or
`scripts/build-musicindex-ffi.sh`. Paths without a folder are below `app/src/main/java/org/rainbrook/rainbrook/`.

The saved filter applies only to Search, Browse and the Live tab. The Library shows each saved item, with no note.
The Library search and the Library fields do not change.

## Work

1. **`library/LibraryContent.kt`.** Send no `LibraryEvent.SavedFilter`. Keep `LibraryEvent.Filter`, the `savedFilter`
   parameter and the refresh of the followed feeds: the followed feeds give the followed rows of the Live tab. Add one
   short comment with that reason at `LibraryEvent.Filter`. Correct the comment of `fieldNamesRevision` if it is no
   longer true.
2. **`ui/LibraryRoot.kt` and `ui/SearchRow.kt`.** Delete the two uses of `rows.missing`, the use of `searchMissing` and
   the function `LibraryFilterNote`. Delete each value and import that has no use after that.
3. **Texts.** Delete `library_filter_missing` from `values/strings.xml` and `values-fr/strings.xml`.
   Change only the first sentence of `saved_filter_help`:
   - English: `Search and Live hide each result that this filter removes. Library shows each saved item.`
   - French: `Rechercher et Direct masquent chaque résultat que ce filtre retire. Bibliothèque affiche chaque élément enregistré.`
   Compare the names of the tabs with the tab texts in the two files, and use the words of the tabs.
4. **Tests.**
   - `LibraryContentTest`: the test with `filter.value = "-artist:..."` proves the old rule. Change it: with this
     saved filter, `lists.releases`, `lists.search` and the field names keep the rows that they had with no filter.
   - `LibraryPageCorrectionsTest`: the test `libraryAndSearchShowTheFilterNoteAndTheMatchedTrack` keeps the part of
     the matched track, and it proves that a saved filter `role:artist` shows no text with "of the saved filter".
     Give it a correct name.
   - `LibraryCasesTest` runs the case file of the binding. Do not change it.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Library content | extend | `app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt` | It sends the events to the binding. |
| Library page | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/LibraryRoot.kt` | It shows the lists. |

## Acceptance criteria

All criteria are mechanical:

1. `rg "LibraryEvent.SavedFilter|LibraryFilterNote|library_filter_missing|searchMissing" app/src/main` gives no result.
2. The tests of item 4 pass.
3. `LanguageTest` passes.

## Checks

Run the changed test classes one time after the last edit:

```sh
env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --project-cache-dir build/gradle-home/project-cache :app:testDebugUnitTest --tests '*LanguageTest' --tests '*LibraryContentTest' --tests '*LibraryPageCorrectionsTest'
```

If Gradle does not start in the sandbox, say so in the report. The main session then runs the tests.
