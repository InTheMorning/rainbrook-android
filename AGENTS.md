# Rainbrook For Android Agent Guidelines

## The Project

Rainbrook for Android is the Android app of Rainbrook, a streaming and music client. It is written in Kotlin with
Jetpack Compose and Media3. The iPhone app at `~/build/xcode/rainbrook` is its example. The `project-baseline`
skill, section "Rainbrook Is The Example Client App", owns this rule.

The app name is Rainbrook, with the application ID `org.rainbrook.rainbrook` (ADR 0001 R-ANDROID-2 and
R-ANDROID-3).

## The Present Work

- `docs/README.md` is the index of the current decisions of this app.
- The app plays the selected station through a Media3 session service (ADR 0001 R-ANDROID-6).
- `scripts/build-musicindex-ffi.sh` builds the Kotlin binding of `musicindex-ffi` from one musicindex-lib revision
  (ADR 0001 R-ANDROID-8). The Diagnostics screen of Settings shows the result of one call in a debug line
  (`ValueProbe`, ADR 0004 R-NAV-7 item 3).
  `AmountCasesTest` runs the amount case file through the binding. `NwcUriCaseTest` calls `parseNwcUri` with two
  URI cases, so the gate proves that the NWC functions load. The app has no wallet screen and no NWC network client.
- The package `relay` runs the two relay clients of the binding (musicindex ADR 0121).
  The crate decodes each payload and keeps the client state. The app has no Kotlin parser for a relay payload.
  `PlaybackService` runs the display feed and sets the Media3 metadata of the selected lines.
  The screen, the notification and the lock screen use this metadata for the artist, title and artwork.
- `IcyMetadataReader` reads the ICY text and the ID3 frames from `Player.Listener.onMetadata`. `TrackDisplayModel`
  gives each ICY text and each relay state to the `IcySync` of the crate `musicindex-stream`. After the first ICY
  text, the ICY text releases the state that agrees with the audio (Rainbrook ADR 0011). Before it, a state shows
  after the display delay. The app has no Kotlin parser for ICY text, ID3 text or a playlist.
- `Station.all` is the one station list: the HeyCitizen Icecast stream and the HLS test station (task hls-001). A
  tap on a station selects it and starts its playback. Each station has its relay address.
- For each station, `PlaybackService` reads the master playlist (`MasterPlaylistReader`). The crate selects the
  variant with the Medium maximum, and an HLS item starts 30 seconds behind the live edge (Rainbrook ADR 0020). The
  app has no quality or HLS buffer setting. The HLS window and the seek bar are not in the app.
- The first distribution path is F-Droid. The app has no proprietary dependency, such as Google Play Services or
  Firebase (ADR 0002 R-FDROID-2). The signing key and the F-Droid build recipe are open.
- The app icon is the iPhone icon, concept A, "Rainfall", as an adaptive icon (ADR 0001 §What This Record Leaves Open).
- ADR 0004 gives the navigation of design B: the destinations **Live**, **Library**, **Settings** and **Search**,
  the mini player, the player screen and the back behavior. Each destination has its own saved stack. Diagnostics
  shows the binding probe.
- The Library root has the four segments and the Sort and View menu of ADR 0004 R-NAV-13. The app has no Library
  content, no playlist and no queue. ADR 0004 R-NAV-14 gives the rules for that content.
- Under the scope **All**, `SearchModel` matches the Library rows with `libraryMatch` of the binding, and the
  Library section goes first (ADR 0004 R-NAV-14 item 2). The Library source gives no rows until the Library content
  ships.
- Search shows the `SearchList` view of the binding (musicindex ADR 0125 R-API-2).
  `ListRunner` runs the HTTP requests and timers of the search list, recent feeds list and artist names list.
  `SearchModel` waits after typing and observes the lifecycle of `ProcessLifecycleOwner`.
  The crate owns the row sequence, paging and pauses. A row opens an empty page in the Search stack (ADR 0004 R-NAV-4).
- The model reads the node options before it opens the search list. The empty search shows recent releases.
  The field panel uses `fieldListRows`, `ArtistNamesList` and `applyFieldRow` of the binding (musicindex ADR 0049).
- `SavedFilterStore` keeps the saved filter text (musicindex ADR 0128 R-QUERY-24). `SearchModel` gives it with the
  `filterFields` of the node to the search, recent feeds and artist names lists. Search shows the note of a
  `Partial` or `TooManyExclusions` state. The app has no settings field for the text yet. An app ADR gives its
  place, label and help text after the operator selects a layout (musicindex ADR 0128 "What This Record Leaves
  Open" item 2).

## The Design Rules

- Client logic that more than one app uses is in the Rust crates of musicindex-lib (musicindex ADR 0117 R-CORE-1).
  The app calls them through the Kotlin binding of `musicindex-ffi` (R-CORE-2 item 3). The app has no binding crate
  (R-CORE-3 item 3).
- The app keeps its own player, screens, background audio and key storage (musicindex ADR 0117 R-CORE-4).
- musicindex ADR 0087 R-WORD-12 item 2 applies to this app. The app cites `~/build/musicindex/docs/glossary.md` for
  each word that it shows for feed data or value data. A new shown word gets a glossary row before it ships
  (musicindex ADR 0087 R-WORD-13).

## The Working Rules

- Load the `project-baseline` skill before a change. It gives the commit rules and the documentation rules.
- Write prose in Simplified Technical English (`~/.agents/skills/asd-ste100/SKILL.md`).
- Read `~/.agents/skills/drunk-user-design/SKILL.md` before a change to a screen.
- The gate is `scripts/check.sh` (ADR 0001 R-ANDROID-7). It must pass before a commit. It needs these items:
  - `python3`, a JDK, and the Android SDK in `ANDROID_HOME`.
  - The NDK in `ANDROID_NDK_HOME`, and `cargo-ndk`.
  - The Rust toolchain 1.99.1 with the targets `aarch64-linux-android` and `x86_64-linux-android`.
  - A musicindex-lib checkout at `../musicindex-lib`, or in `MUSICINDEX_LIB`.
- The gate runs `check_adr_links.py` of the `project-baseline` skill with `--bar-from 0001`. Each new ADR has a
  `- Bar:` line and a row in `docs/README.md`.
- The app uses AGPL-3.0-only with the app store permission in `LICENSE-EXCEPTION` (musicindex ADR 0116
  R-APPLICENSE-2). `LICENSE` and `LICENSE-EXCEPTION` keep the same bytes as the files of musicindex-lib. Code of a
  second author comes in only after that author agrees in writing to the permission (musicindex ADR 0116
  R-APPLICENSE-4).
- The operator does each push.
