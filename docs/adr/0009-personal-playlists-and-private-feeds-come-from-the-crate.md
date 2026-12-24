# ADR 0009: Personal Playlists And Private Feeds Come From The Crate

- Status: accepted. The orchestrator session relayed the parity step 3 brief on 2026-12-11. No test enforces each
  rule, so this record stays current.
- Date: 2026-12-11
- Owner: Rainbrook ADR 0044 (personal playlists) and Rainbrook ADR 0045 (a private feed in the Library) own each rule
  that this record restates. musicindex ADR 0124 owns the private feed rules. This record owns only the items that
  name this app in their text.
- Bar: crosses repositories. The rules come from Rainbrook ADR 0044 and ADR 0045. The crate `musicindex-api` of
  musicindex-lib `bd7c753` (api task 028) and `8887587` holds the logic. An agent can also make the opposite choice
  by mistake.
  Without this record, an agent can write a Kotlin copy of the playlist sections or of the fetch decision.
- Uses: musicindex ADR 0117 R-CORE-1 and R-CORE-4, musicindex ADR 0121 R-IO-1 and R-IO-2, musicindex ADR 0125
  R-VIEW-1, musicindex ADR 0139 R-NOTICE-2, [ADR 0013](0013-the-tabs-the-library-the-player-and-the-back-behavior.md)
  R-NAV-13 items 6 and 7, and [ADR 0007](0007-a-removal-shows-the-undo-pill.md) of this app. The Rainbrook iPhone
  screens `PlaylistsView.swift`, `PersonalPlaylistPage.swift`, `PlaylistSheets.swift` and `PrivateFeedSheet.swift`
  are the example.
- App session choices, open for the operator, 2026-12-11: R-PLAYLIST-3 item 2, R-PLAYLIST-4 item 2 and R-PRIVATE-2
  item 3.
- Operator choice for the iPhone app, 2026-12-07 (Rainbrook ADR 0045 item 22): the URL of a private feed stays in the
  Library file, and the backup of the phone contains it. This app does the same for parity. The orchestrator gave
  this on 2026-12-24. The manifest thus sets no backup rule, and the privacy policy states the fact.

## Terms

- A **personal playlist** and a **private feed** have the meanings of Rainbrook ADR 0044 and ADR 0045.
- The **fetch step** is the sequence `privateFeedAdd` or `privateFeedRefresh`, the GET of the app, then
  `privateFeedFinish`. It is a project term.

## Context

Before this record, **Your playlists** had no rows, and the **New Playlist** and **Add Private Feed** pages had only
their titles (ADR 0013 R-NAV-13 items 6 and 7). `LibraryRoot.kt` divided the public rows into the sections with a
Kotlin filter. musicindex-lib `bd7c753` gives `PlaylistsModel`, `playlistsSections`, the fetch step, the Library
events `AddPrivateFeed` and `ApplyPrivateFeed`, and the private row texts.

## Decision

### R-PLAYLIST-1: The model and the file

1. `LibraryContent` owns one `PlaylistsModel` for the app, adjacent to the `LibraryModel`. It sends `Load` with the bytes
   of `playlists.json` in `filesDir`, or with null when the file is missing.
2. Each `SavePlaylists` effect writes its bytes atomically to `playlists.json` (musicindex ADR 0121 R-IO-1). The app
   does not read or change the JSON.
3. The app gives each new playlist identifier and each entry identifier from a new UUID, and the time in Unix
   milliseconds (musicindex ADR 0121 R-IO-2).

### R-PLAYLIST-2: The sections

1. **Playlists** of the Library shows the sections of `playlistsSections` in the sequence that the crate gives. The
   section titles come from `playlistsSectionTitle`. The app has no Kotlin filter that selects the rows of a section.
2. A personal playlist row shows the lock icon and "Your playlist · on this phone" (ADR 0013 R-NAV-13 item 7).

### R-PLAYLIST-3: The actions

1. **New Playlist**, **Add to Playlist…**, a reorder, **Remove from Playlist** and **Delete Playlist** send the
   events of `PlaylistsModel`. A removal and a deletion show the undo pill. **Undo** gives the snapshot from before
   the change to `restore` (musicindex ADR 0139 R-NOTICE-2, ADR 0007 of this app).
2. The app has no rename of a playlist. The crate and the iPhone app have no rename at this time.
3. **Add to Playlist…** follows **Add to Queue** in each menu of a track, a release and a playlist page (Rainbrook ADR
   0044 item 45). It opens a bottom sheet with the personal playlists and **New Playlist**.

### R-PLAYLIST-4: The playlist page

1. A personal playlist opens its page in the back stack of the current destination. The page shows the entries in
   playlist sequence, with **Play**, the drag handle, **Move Up** and **Move Down**.
2. The page reorders with the drag handle and with **Move Up** and **Move Down** in the row menu. The menu items
   give TalkBack a path that needs no drag.

### R-PRIVATE-1: The fetch step

1. The app does the GET of a `PrivateFeedRequest` with each header of `request.headers`. The app follows a
   redirect only to an HTTPS address. A redirect to a different scheme is a network failure.
2. The app gives `PrivateFeedResponse.Http` with the status, the `ETag`, the `Last-Modified` header and the body, or
   `NetworkFailed`. The crate decides the result, the one-hour limit, the parse and the error.
3. The app gives one new UUID for the release and one for each item of the feed.

### R-PRIVATE-2: The Library

1. **Add Private Feed…** opens the **Add Private Feed** page (ADR 0013 R-NAV-13 item 6). The page has the field
   **Feed URL** and **Add**. During the fetch, **Add** shows a progress indicator. A failure keeps the URL in the
   field and shows `privateFeedAlertTitle` with `privateFeedErrorText`.
2. A private release row and a private track row show the texts of `privateReleaseRow` and `privateTrackRow`, with
   the mark of `privateFeedRowMark`. A private release opens a page of its stored tracks. The app makes no index
   request for it (Rainbrook ADR 0045 item 3). `isPrivateKey` of the binding tells if a feed key is private. The app
   uses it for the page and the cover source, and has no Kotlin test of the key prefix.
3. The app refreshes the private feeds when the Library root opens. `ApplyPrivateFeed` gets an empty list of
   downloaded track keys, because the app has no downloads.

## Consequences

- The app keeps no Kotlin copy of a playlist rule or of a fetch rule. A change to the sections, the stored form or the
  fetch rules is a change in musicindex-lib and a new pin.
- The app writes a second file, `playlists.json`, in `filesDir`.

## Checks

### Mechanical

1. A unit test: `playlists.json` of the iPhone (`api/cases/library/iphone-playlists-current.json` of musicindex-lib)
   goes through `Load` and a change. The bytes of `SavePlaylists` give the same JSON value, apart from the change
   (R-PLAYLIST-1).
2. A unit test: `library.json` of the iPhone with a private release
   (`api/cases/library/iphone-library-private.json`) goes through the Library model. The private source and the
   value blocks stay after a write (R-PRIVATE-2).
3. A unit test with a fake HTTP client: the fetch step sends each header and refuses a redirect to HTTP
   (R-PRIVATE-1).
4. A search gives no Kotlin section filter: `git grep -n "FollowKind.CURATOR }" app/src/main` gives no line
   (R-PLAYLIST-2 item 1).

### Visual

These checks need a person with an Android phone or the emulator:

1. **Your playlists** with a personal playlist row, its lock icon and its note.
2. A playlist page, a reorder with the drag handle and with **Move Up**.
3. A removal from a playlist, and **Undo** in the pill.
4. The **Add Private Feed** page during the fetch, and the alert of a failure.
5. A private release in **Releases**, with the private mark, and its page.
