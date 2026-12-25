# Task singles-001: Show Singles Apart From Albums

- Status: done, with the operator check open
- Date: 2026-12-25
- Owning decisions: musicindex ADR 0169 R-SINGLES-4 to R-SINGLES-6. Rainbrook ADR 0050 item 9 for the menu **View**.
- Binding: musicindex-lib `53d3264ea953203ae7290d05b8d1a551c83cbf8b`. `scripts/build-musicindex-ffi.sh` has the pin.
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

The app shows the singles of an artist apart from the albums. The binding gives each group, kind and text.

## Work

1. **Releases** of the empty search has the kind row. It shows only when `releaseFilters` is not empty.
2. The list draws `items`. A group has a row form and a tile form.
3. The group page shows the artist, the dates, **Play n Singles**, **All Singles** and the singles.
4. The artist page, the name-only artist page and the Backstage pages show the sections of the binding.
5. **All Singles** opens the section **Singles** of the artist page. The binding can give a search as the target.
6. The menu **View** of **Releases** has **Rows** and **Tiles**.

## Operator choice, open

R-SINGLES-4 asks for a tile form, but Search had no tiles. The session added the menu **View** of Rainbrook ADR 0050
item 9 for **Releases** only. It shares the stored view of the Library **Releases**. **Podcasts** keeps its rows.

Operator decision, 2026-12-25, which the orchestrator session relayed: the tile of a group has two lines of text. The
first line is "n Singles", and the second line is the date range. The row keeps one line.

The app gives no count to `singlesPage`, so the link is **All Singles**. The list does not know the count of all
singles of the artist.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| List runner | extend | `app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt` | The group page reads the open list. |
| Segmented control | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/Tray.kt` | The kind row uses it. |
| Row and tile | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/LibraryRoot.kt` | The tile of a group needs a mosaic. |
| Page header | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/PageHeader.kt` | The group page has its own Play label. |
| Release sections | new | `app/src/main/java/org/rainbrook/rainbrook/ui/ReleaseSections.kt` | Searched `ui/` and `page/`. No list drew the sections of the binding. |
| Group page model | new | `app/src/main/java/org/rainbrook/rainbrook/page/SinglesPageModel.kt` | Searched `page/` and `search/`. Each page model there sends its own request. |
| Group row, tile and page | new | `app/src/main/java/org/rainbrook/rainbrook/ui/SinglesGroups.kt` | Searched `ui/`. No row shows a group of releases. |

## Acceptance criteria

Mechanical:

1. `ListRunnerTest` passes the shared cases of the binding for the kinds, the groups, the group page and the sections.
2. A selection in the kind row opens the list again with the kind, and a group gives its page (`SearchModelTest`).
3. The group page keeps its value when the list changes (`SinglesPageModelTest`).
4. A group is one row or one tile, and TalkBack reads the label of the binding. The tile has the count, then the dates
   (`SinglesUiTest`).
5. The page opens at the section **Singles** below the albums (`SinglesUiTest`).

Visual, for the operator: the four points of musicindex ADR 0169, in rows and in tiles, light and dark.

The agent examined the four points on the emulator with the live node on 2026-12-25. The operator check is open.
