# List Menu Task 001: Each List Has One List Menu

Owner: musicindex ADR 0181 (`/home/citizen/build/musicindex/docs/adr/0181-each-phone-list-has-one-list-menu.md`). Read it
first. Do not change that repository. The binding is at musicindex-lib `c4f0d1b2f632239609ae7f24d3c8f61785f69e2c`. Its
contract is in `../musicindex-lib/ffi/src/phone_list.rs` and `../musicindex-lib/docs/tasks/phone-lists-task-004.md`.
Status: complete, 2027-01-01. The four visual checks are open for the operator.

Write prose, comments and test names in Simplified Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
Do not commit. Do not change `AGENTS.md`, `docs/adr/` or `scripts/`. The main session changes them. Put temporary files in
`build/`, and delete them at the end. Do not put a file of more than 100 MB in `/tmp`. Stop the Gradle daemons that you start.

## Goal

Library, Search, the sections of an artist page, the pages with one list and the queue screen show the same list menu
control. The crate gives the groups, the labels, the check marks, the filter mark and the accessible name.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Menu of a phone list | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRoot.kt | `PhoneListMenu` draws the menu of the crate. It moves to its own file and gets the new groups, the symbol and the dot. |
| File of the list menu | new | app/src/main/java/org/rainbrook/rainbrook/ui/ListMenuButton.kt | Searched `ui/`. No file holds only the menu, and three screens and the sheet use it. |
| Icon button | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/AccentIconButton.kt | It is the plain button of each bar with a target of 48 dp. |
| Symbol | reuse | app/src/main/res/drawable/sort_default.xml | It is the Material Symbol `sort`. |
| Stored selections | reuse | app/src/main/java/org/rainbrook/rainbrook/library/LibraryViewStore.kt | It stores the sort and the view of each phone list. |
| Library state | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryModel.kt | It keeps the view and the Show selection. |
| Queue model | extend | app/src/main/java/org/rainbrook/rainbrook/player/PlaybackCenter.kt | It gives the queue values of the crate to the sheet. |

## Work

1. `ui/ListMenuButton.kt` gets one composable, `ListMenuButton(menu: ListMenu?, onChoice: (ListMenuChoice) -> Unit)`.
   - With `menu` equal to null, it draws nothing.
   - The control is `AccentIconButton` with the drawable `sort_default` and no text. This file is the only place in
     `app/src/main` with `R.drawable.sort_default`. The accessible name is `menu.accessibleName`, with the role Button.
   - When `filterActive` is true, a dot of 8 dp in the primary color shows at the top trailing corner of the symbol. It does
     not cover the lines of the symbol. It has the test tag `list-menu-filter-dot` and no text for TalkBack. Mirror the
     position in a right-to-left layout.
   - The menu draws the groups in sequence with a `HorizontalDivider` between two groups. A group with a title shows it as a
     heading, and its current entry has the check mark and the semantics `selected`. Each other entry of that group keeps
     the space of the check mark. A group with no title has no check mark, no space for it and no `selected` semantics.
   - An entry has only its text. A tap closes the menu, then calls `onChoice`. A tap on a checked entry only closes the menu.
2. `PhoneListMenu(list, menu, onChange)` stays as a thin wrapper for the lists that use `ListSelectionsStore`. It moves to
   the same file, uses `ListMenuButton`, and sends Sort and View to the store. Delete the parameter `inPageBar`, the name of
   the sort and the glyph of the view. A `PhoneList` never gives the other choices.
3. Search results: use `menu` of the selected `SearchListScopeView`, or of `SearchListAllView` for **All**. Delete `SortMenu`
   and the title function of the old sort. `SearchModel.sort` gets a `ListSort`.
4. Library:
   - Use `libraryListMenu` with `LibraryMenuState`. `rowCount` is the number of rows after the filter of Show. For
     **Playlists**, it is the number of rows of its three sections. `selectableCount` is the size of `selectable`.
     **New** and **Podcasts** have no menu.
   - Delete the text control **Select** of the bar. The choice Select starts the selection. In Select mode, **Select all** or
     **Clear Selection** is in the bar immediately before the list menu, and the menu stays.
   - Delete `MenuGroup`, `MenuEntry`, `MenuGroupView`, `LibraryState.menu` and `LibraryState.choose`, and replace
     `LibraryShow` with `ListShow` of the binding. Keep `LibraryLayout`, because `LibraryViewStore` stores its names. Keep the
     row filter and the **Show All Releases** button.
   - When Show hides each row, the menu must still show, with the group **Show** and the dot.
5. Queue:
   - `PlaybackCenter.queueListMenu(selecting, language)` replaces `canShuffleUpNext`. `UpNextSheet` gets a function
     parameter for it, in the same manner as `select`. Its value must change after each queue change and language change.
   - The header of **Queue** shows its heading and, at its trailing end, the list menu. Delete the text controls **Shuffle** and
     **Clear**. Shuffle and Clear send the same events as now. Select does the steps of `onSelect` of `QueueTopBar`.
   - The header and its menu show also when **Queue** has no row and **Next from** has rows.
   - The bar has no **Select**. **Cancel** shows at its leading edge only in Select mode. **Done** does not change.
   - The header does not need a second layout for a large text when its title and the control fit. The title can wrap.
6. Delete each string that no code uses now, in `values`, `values-fr` and `values-fr-rCA`. Keep the strings that ⋯ of a page,
   the header of a page and other screens use. Delete drawables that no code uses now.
7. Correct the tests and the case runners for the new binding. The JSON form of a menu in the case files is in
   `../musicindex-lib/ffi/tests/kotlin/ListMenuJSON.kt`. Use one JSON function for the menu in all runners of the app. Run each
   new case step, also `list_menu` of the queue cases and the Library menu cases. Do not skip a step. Delete a test only when
   its subject is gone.

## Acceptance criteria (mechanical)

1. A UI test: the bar of Library and the bar of the queue screen have no control **Select** outside the list menu
   (ADR 0181 check 7).
2. A UI test: **Select** in the list menu of Library starts Select mode and **Done** ends it. The same for **Queue** with
   **Cancel** (check 8).
3. A UI test: in Select mode, the Library bar has **Select all** and the list menu, and the list menu has no **Select**. The
   queue screen has no list menu in Select mode.
4. A UI test: **Downloaded only** in Library **Releases** shows the dot, also when no row matches, and **All releases** removes it.
5. A UI test: **Shuffle** and **Clear** in the list menu of **Queue** send their events. With no row in **Queue** and rows in
   **Next from**, the menu has only **Select**.
6. A UI test: the search results show the menu of the crate, and a selection sends the sort.
7. A unit test of `ListMenuButton`: a group with a title has one selected entry, and a group with no title has none.
8. At 320 dp and a font scale of 2, a section header shows its full title and the full control of 48 dp.
9. A search for `SortMenu`, `inPageBar`, `canShuffleUpNext`, `SearchListSort`, `libraryListSorts`, `sort_and_view`
   and `MenuGroupView` in `app/src/main/java`, `app/src/main/res` and `app/src/test` finds nothing.
10. `scripts/check.sh` passes.

## Acceptance criteria (visual, for the operator)

The four visual checks of ADR 0181. This task does not close them.

## Choices of this session, open for the operator

- **Clear Selection** replaces the label **Clear** in the Library and also on each page with a selection, because both use one
  string. ADR 0181 R-PHONEMENU-5 names the label only for the Library.
- The row count of **Playlists** is the total of its three sections. The crate asks for the rows that the list shows.
- A new sort of the search results keeps the scroll position. A new sort of Browse goes to the start, as before.
