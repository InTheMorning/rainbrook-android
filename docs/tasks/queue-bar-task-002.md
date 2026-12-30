# Queue Bar Task 002: The French Texts Of More From…

Owner: musicindex ADR 0171 R-QUEUELOOK-3 item 7. Operator choice, 2026-12-30: « Continuer avec NAME ». The quotation marks
and the two texts with no name are drafts. The word "avec" needs no "de" or "du" before a name, so the name is in the same
text. The English texts do not change.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Menu of **More from…** | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/UpNextSheet.kt` | `QueueToolBar` has the two items |

## Rules

1. The French texts in `app/src/main/res/values-fr/strings.xml` are these. The French quotation marks keep a no-break space
   (U+00A0) on the inner side. `values/strings.xml` does not change.

   | Name | fr |
   | --- | --- |
   | `more_from` | Continuer avec… |
   | `more_from_album` | Continuer avec « %1$s » |
   | `more_from_this_album` | Continuer avec cet album |
   | `more_from_artist` | Continuer avec %1$s |

2. Each item has one text with the usual style. A long name wraps, and the item shows the full name.
3. TalkBack reads one label for the item. `DropdownMenuItem` merges its texts, so add no semantics.

## Checks

Mechanical, in `UpNextSheetTest`:

1. The tool has the text "Continuer avec…", also at 320 dp and at the font scales 1 and 2.
2. The French items have the texts of rule 1, with the name in the same text. The item with no title has
   only "Continuer avec cet album".
3. At 320 dp and at the font scales 1 and 2, a long album title and a long artist name show in full.
4. The present English tests pass with no change of their texts.

Run
`env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process ./gradlew --offline -q --project-cache-dir build/gradle-project-cache :app:testDebugUnitTest --tests '*UpNextSheetTest*' --tests '*LanguageTest*'`.
If Gradle cannot start in your sandbox, report it.

Visual, for the operator (open): the French bar and menu are readable at the usual text size and with large text.

## Limits

Change only `values-fr/strings.xml`, `UpNextSheet.kt` and `UpNextSheetTest.kt`. Do not commit. Write comments in Simplified
Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
