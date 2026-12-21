# Task new-segment-002: The Follow Item Of A Release Page From The Crate

Owner: musicindex ADR 0155 R-NEW-2 item 3. The binding is musicindex-lib `042211b62b9a763410bb8704ed58c7061e656aa7`.
The pin is already changed. `pageActions` now gives `PageMenuItem.FOLLOW` after `ADD_TO_PLAYLIST` on a release page.
The binding function `pageFollowWord(following: Boolean): String` gives the word.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Page menu filter | extend | app/src/main/java/org/rainbrook/rainbrook/page/PageHeaderText.kt | `PageMenu.supported` gets `FOLLOW`. |
| Page menu items | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PageHeader.kt | The branch `PageMenuItem.FOLLOW`. |
| Release page | extend | app/src/main/java/org/rainbrook/rainbrook/ui/FeedPageScreen.kt | It gives the follow to the menu. |

## Work

1. In `page/PageHeaderText.kt`, add `PageMenuItem.FOLLOW` to the supported items of `PageMenu`.
2. In `ui/PageHeader.kt`, `PageMenuItems`:
   - Replace the parameter `releaseFollow: (@Composable () -> Unit)?` with `follow: Follow? = null` and
     `library: LibraryContent? = null`, or one parameter that carries the two.
   - Remove the call `releaseFollow?.invoke()` in the branch `ADD_TO_PLAYLIST` and the call after the loop.
   - Add the branch `PageMenuItem.FOLLOW`: when `follow` and `library` are not null, show the item that
     `ReleaseFollowMenuItem` shows now, but with the text `pageFollowWord(selected)` of the binding. Keep the check
     glyph when `selected` is true, and keep the follow and unfollow on a tap.
   - Remove the use of `R.string.following`.
3. In `ui/FeedPageScreen.kt`, remove the comment "Remove this item when pageActions gives it" and the special menu
   condition `&& releaseFollow == null`. Give `Follow(FollowKind.RELEASE, feedGuid, header.title)` for a release
   page that is not a podcast, as now, to the new parameter.
4. In `app/src/main/res/values/strings.xml`, remove the string `following` if no code uses it.
5. Correct the tests that use the old item (search `app/src/test` for "Following" and `releaseFollow`). The test
   `releaseMenuCanFollowAndUnfollow` must still pass, with the words from the binding ("Follow", "Following").

## Checks

- `GRADLE_USER_HOME=$PWD/build/gradle-home MUSICINDEX_LIB=$HOME/build/musicindex-lib
  MUSICINDEX_ASSETS=$HOME/build/musicindex-assets env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process'
  ./gradlew testDebugUnitTest`, then `./gradlew --stop`.
- Do not commit. Do not change `AGENTS.md`, `scripts/build-musicindex-ffi.sh` or `.claude/`.
- Write comments in ASD-STE100 (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
