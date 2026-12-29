# Queue Bar Task 002: The French Texts Of More From…

Owner: musicindex ADR 0171 R-QUEUELOOK-3. Operator decision, 2026-12-29. "Plus de" can mean "no more", and a preposition
before a name gives incorrect French for many names. The name thus has its own line. The English texts do not change.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Menu of **More from…** | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/UpNextSheet.kt` | `QueueToolBar` has the two items |

## Rules

1. The French texts in `app/src/main/res/values-fr/strings.xml` are these. `\n` is the line break of Android resources, and
   the French quotation marks keep a no-break space (U+00A0) on the inner side. `values/strings.xml` does not change.

   | Name | fr |
   | --- | --- |
   | `more_from` | Du même… |
   | `more_from_album` | Du même album\n« %1$s » |
   | `more_from_this_album` | Du même album |
   | `more_from_artist` | Du même artiste\n%1$s |

2. A private composable `MoreFromText(label: Int, name: String?)` in `UpNextSheet.kt` draws the album item with a title and the
   artist item. It reads the string with no argument, divides it at the first line break, and then formats each part with
   the name. A line break in the name thus does not divide the text.
3. The first part has the usual style of the item. The second part, if there is one, is a second `Text` below it in a `Column`,
   with `bodySmall` and the color `onSurfaceVariant`. It wraps and shows the full name. English has one part and looks as now.
4. TalkBack reads one label for the item. `DropdownMenuItem` merges its texts, so add no semantics.

## Checks

Mechanical, in `UpNextSheetTest`:

1. The French texts of the tool in the present tests become "Du même…", also at the font scales 1 and 2.
2. The present screenshot test finds the French item "Du même album" with "« An Album »" in the same merged node.
3. A new test in French: the artist item has "Du même artiste" and the name in one merged node. The item with no title has
   only "Du même album".
4. The present English tests pass with no change of their texts.

Run
`env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process ./gradlew --offline -q --project-cache-dir build/gradle-project-cache :app:testDebugUnitTest --tests '*UpNextSheetTest*' --tests '*LanguageTest*'`.
If Gradle cannot start in your sandbox, report it.

Visual, for the operator (open): the French bar and menu are readable at the usual text size and with large text.

## Limits

Change only `values-fr/strings.xml`, `UpNextSheet.kt` and `UpNextSheetTest.kt`. Do not commit. Write comments in Simplified
Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
