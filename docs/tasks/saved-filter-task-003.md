# Task saved-filter-003: The Toggle Apply To Public Playlists

- Status: done
- Date: 2026-12-24
- Owning decision: musicindex ADR 0128 R-QUERY-25 item 8 at musicindex `15e055a`, and ADR 0005 R-FILTER-2
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

A delegate does not commit. It does not run `scripts/check.sh`. It does not change an ADR, `AGENTS.md` or
`scripts/build-musicindex-ffi.sh`. Paths without a folder are below `app/src/main/java/org/rainbrook/rainbrook/`.

## Work

1. **Store.** `search/SavedFilterStore.kt` keeps a second value, the boolean key `public_playlists` in the same
   preferences file, with the default true. It gives the value as a `StateFlow<Boolean>`. The key `text` does not change.
2. **Library.** `library/LibraryContent.kt` sends `LibraryEvent.PublicPlaylistsFilter(on)` to each new
   `LibraryModel` before `LibraryEvent.Filter`, and again at each change of the value. Correct the comment at
   `LibraryEvent.Filter`: the filter applies to the public playlists and to the followed feeds of the Live tab.
3. **Setting.** The page **Saved filter** has a switch row with the text of `saved_filter_public_playlists`. It shows
   only when a saved filter text exists. Use the switch row of the other Settings pages, so that TalkBack reads one
   control. A change applies immediately.
4. **Note.** In the Library segment **Playlists**, the section of the public playlists shows the note of
   `LibraryView.publicFilter` directly below its heading, in **Rows** and in **Tiles**. Search has the function
   `shownNote()` and a note row; use them. The other sections show no note.
5. **Texts.** `saved_filter_public_playlists`: `en` "Apply to public playlists", `fr` "Appliquer aux playlists
   publiques", `fr-CA` "Appliquer aux listes de lecture publiques".
6. **Tests.** The store has the default true and keeps a change. A new model after a node change gets the stored
   value. The switch shows with a saved filter and does not show without one. The note shows in the public section
   only.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Saved filter store | extend | `app/src/main/java/org/rainbrook/rainbrook/search/SavedFilterStore.kt` | It keeps the filter text. |
| Settings page | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/SettingsScreens.kt` | It has the page **Saved filter** and a switch row. |
| Library content | extend | `app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt` | It sends the events to the binding. |
| Filter note | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/SearchRoot.kt` | It shows the note of a `FilterState`. |

## Acceptance criteria

Mechanical:

1. The tests of item 6 and `LanguageTest` pass.

Visual, for the operator:

1. The switch shows on the page **Saved filter** when a filter is saved, and does not show after the field is cleared.
2. The note is below the heading of the public playlists.
