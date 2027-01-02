# Rainbrook For Android Agent Guidelines

## The Project

Rainbrook for Android is the Android app of Rainbrook, a streaming and music client. It is written in Kotlin with
Jetpack Compose and Media3. The iPhone app at `~/build/xcode/rainbrook` is its example. The `project-baseline`
skill, section "Rainbrook Is The Example Client App", owns this rule.

The app name is Rainbrook, with the application ID `org.musicindex.rainbrook` and the Kotlin package
`org.rainbrook.rainbrook` (ADR 0001 R-ANDROID-2 and R-ANDROID-3).

## The Present Work

- `docs/README.md` is the index of the current decisions of this app.
- The app plays the selected station through a Media3 session service (ADR 0001 R-ANDROID-6).
- Android stops the service about 11 minutes after a pause. The Play key of a headset and the system controls then
  start the last source again (ADR 0016). `ResumeReceiver` does not start the service when no item can play.
  `PlaybackService` is a `MediaLibraryService` for the system controls only, and other apps get no content.
- `scripts/build-musicindex-ffi.sh` builds the Kotlin binding of `musicindex-ffi` from one musicindex-lib revision
  (ADR 0001 R-ANDROID-8).
  `AmountCasesTest` runs the amount case file through the binding. `NwcUriCaseTest` calls `parseNwcUri` with two
  URI cases, so the gate proves that the NWC functions load.
- Settings has the Wallet screen with Paste, Scan QR Code, the binding summary and Disconnect
  (Rainbrook ADR 0007 and ADR 0048).
  `WalletSecretStore` encrypts the connection with an Android Keystore key in `noBackupFilesDir` (ADR 0011).
  The app tests the connection through `NwcSessionDriver` and an OkHttp WebSocket.
  The binding is at musicindex-lib `c4f0d1b2f632239609ae7f24d3c8f61785f69e2c`.
  The **Test Connection** button shows an indicator and the result texts of the binding (Rainbrook ADR 0007 and ADR 0048).
- The Settings root has five groups of Material 3 rows with an icon, and `SettingsRows` holds the groups (ADR 0013
  R-NAV-7 item 3, ADR 0012 R-LOOK-2 item 7). The pages below Settings show their rows in the cards of `CardRows.kt`
  (R-LOOK-2 items 1 and 2).
- Settings has **Boosts** after **Wallet**, with **Auto-boost on** or **Auto-boost off** (Rainbrook ADR 0048 item 12).
  **Boosts** has the wallet notice, **Your name**, **Auto-boost** and **Each boost**, and **Auto-boost** has the switches and daily limit.
  `BoostSettingsModel` uses the binding edit results and keeps field text through a configuration change.
  `BoostSettingsStore` and `SpendingLimitStore` store each correct change in the SharedPreferences file `rainbrook`
  (Rainbrook ADR 0048 items 16 to 18 and 26 to 29, ADR 0039).
  The unit tests read `settings-cases.json`, `limit-cases.json` and `override-cases.json` from the same binding revision.
  The shown value words follow `~/build/musicindex/docs/glossary.md` (musicindex ADR 0087 R-WORD-12).

  **Your name** is the first section of **Boosts**, above **Auto-boost**. The stored name is the default of each boost,
  automatic and manual. The boost sheet has a row **Your name** that starts with the stored name. A change there applies
  to that boost only. An empty row shows a prompt, and the boost then has no sender name (musicindex ADR 0145 R-ABOUT-5).

  The screen has no **App name** field. Each boost sends the fixed name of `boostDefaultAppName`. The two footers tell
  that the receivers get the message and the name (musicindex ADR 0145 R-ABOUT-5 and R-ABOUT-6).
- **Show explicit content** follows **Saved filter** in Settings. The switch is off by default. `SavedFilterStore` keeps the
  switch value in its own key. The binding uses this value and the node capabilities for catalog requests. Some rows from
  the live node have no explicit flag. The Library keeps its saved items.
  The live statement of the binding shows below the switch with each value (musicindex ADR 0164 R-EXPLICIT-7).

  With the switch off, an explicit track does not play and does not download from any source, also when the phone has its
  file (musicindex ADR 0164 R-EXPLICIT-3). Live items and stations do not change. The binding gives the reason as
  `PlayBlock`. `PlaybackCenter` and `DownloadCenter` give each change of the switch to their models. An explicit track
  that plays then stops, and the next playable item starts.

  The row of such a track is gray and keeps its position, its mark and ⋯. A tap shows the reason for 3 seconds in the
  pill position, and a pending undo pill then comes back (musicindex ADR 0148 R-UICHECK-8 and ADR 0174 R-NOTICE-8).
  `PlaybackCenter.playBlocks` gives each reason of the queue to `AppFrame`. **Play** of a page is not active when each
  track is blocked. **Add** of a release page saves each track, also a hidden one (`docs/tasks/explicit-task-002.md`).
  After each Library change, each open feed page gets the current saved items, so its rows agree with the Library.
- `ExplicitTitle` shows a boxed **E** after a title with the explicit flag. TalkBack reads **Explicit** after the
  title. The Library tiles also have the mark. A withheld page uses the binding header and actions.
  It shows the title, the mark and the binding note. The page has no artwork area.
- **Report This Content** is the last item of the applicable page and row menus (musicindex ADR 0164).
  The menu of a station from a feed also has it. The menu of a typed station does not.
  `ReportContent` opens an email draft with the text from the binding. If the phone has no email app, a dialog
  shows the address and the message with **Copy** and **Close**.
- The Settings root ends with the footer and the version line of musicindex ADR 0083 R-VERSION-4, with **Copy**
  (ADR 0013 R-NAV-7 item 3). The Gradle task `writeBuildValues` writes the version, the git revision and the build
  time at each build. It reads `RAINBROOK_GIT_REVISION` and `RAINBROOK_BUILT_AT` from the environment, then as
  Gradle properties, then Git and the clock (R-VERSION-8 item 1). The F-Droid recipe gives the Gradle properties of
  its commit. `BuildValues` gives the line.
- Settings has **About** after **Diagnostics** (musicindex ADR 0145). `AboutLinks` holds the web addresses and the
  contact address. **Report a Content Concern** shows the contact address and opens an email with no text (musicindex
  ADR 0164 R-EXPLICIT-8).
  **Licenses** lists the app, musicindex-lib, then each Rust crate, the Rust standard library and each release Gradle
  library by name. `scripts/build-musicindex-ffi.sh` copies the Rust notices file of the pin. The Gradle task
  `writeLicenseNotices` writes `gradle-notices.json` from the resolved release libraries and the texts in
  `app/licenses/`. A license name with no SPDX identifier in the build file stops the build, and an identifier with
  no text in `app/licenses/` stops `LicenseListTest`.
- `PlaybackCenter` holds `AutoBoostModel` for stations and live items (Rainbrook ADR 0047).
  `PlaybackService` gives the ICY texts, selected tracks, Socket.IO keys and value payloads to the binding.
  `AudioClock` counts only playing time. `DailySongRecordStore` keeps `auto-boost-songs.json` through `AtomicFiles`.
  The player shows the binding heart, with the amount and the TalkBack value. An animator scale of 0 selects quarter steps.

  The model pays station auto-boosts through `BoostPayerRunner`, HTTPS and the NWC payment session (Rainbrook ADR 0047).
  It records paid blocks and daily song identities before payment. The daily limit includes reserved sats during payment.
  After each payment, `SpendingLimitStore` records the spent sats of the lib function `boostSpentSats`.

  `boostOnDemandPermitted` of the binding decides if a queue item can get an auto-boost, before an override applies
  (Rainbrook ADR 0047 §Where auto-boost applies). An episode with no songs needs the switch **Episodes without songs**
  of the Auto-boost screen, with the default off. An episode with an unknown answer gets no auto-boost.
  A stored private episode has no answer until its feed changes.

  An episode with songs shows the song that plays, with the cover of the song (Rainbrook ADR 0035 §The songs of an
  episode). The player, the mini player and the system controls show it. Between songs, the episode shows.
  **Previous** and **Next** go to the songs and replace the two skips. In the last song, **Next** starts the
  subsequent queue item. The times are the times of the episode.

  The info menu, the Library state icon, the queue screen, the playback log and the boost record keep the episode.
  All song rules come from `EpisodeSongs` of the binding. `PlaybackService` holds the songs while the episode is the
  current queue item. It replaces the metadata only when the shown song or the songs value changes.

  The service gives the rows, the current index, the button text and the mark fractions of those songs to
  `PlaybackCenter.episodeSongs`. A station, a live item and a different queue item give no songs. The player screen
  shows the button **Song 2 of 19** between the two times of the seek bar, and **Songs** before the first song. When a
  large text leaves no room, the button is below the times.

  The button opens the sheet **Songs** (`EpisodeSongSheet`) at the current song. A tap on a row goes to the start of
  the song, and the sheet stays open. `PlayerSeekRow` draws one mark at the start of each song, also on the full screen
  video. The marks are only a drawing.

  A public episode with value time splits pays the song that plays (Rainbrook ADR 0047 §Auto-boost of an on-demand item).
  `EpisodePlaySongs` runs `EpisodeSongs` of the binding through `ListRunner` for each play. `OnDemandPlays` counts each
  visit to a song, and each visit to a known song can give one auto-boost. A visit that ends during the read of its song
  waits for the answer. The end of the episode gives no auto-boost. The heart shows the count of the visit.
  A manual boost pays the song at the position where the sheet opened. For an unknown song, it pays the show, and the
  sheet shows the note of the binding. After a failed read, **Boost** stays active, and the open of the sheet reads the
  song again. The record of the boost uses the show of the episode (musicindex ADR 0146 R-BOOSTSONG-2).

  The heart pulses at each send and shows the lib error mark. Boosts shows **Last boost** (Rainbrook ADR 0048 item 27.3).

  Each paid boost adds an entry to the boost history of the lib. `BoostHistoryStore` keeps `boost-history.json` in
  `noBackupFilesDir` and keeps a file that the lib cannot read as `boost-history.json.unreadable-<seconds>`. An entry
  with a retryable part gets automatic retries after 60 and 600 seconds, and an open entry has **Retry** (Rainbrook ADR
  0047 §The retry and §The history). The Boosts screen has **Boost history**. The boost sheet has a closed
  **Boost history** row, and after **Send** it opens the new entry (ADR 0048 items 54, 57 and 58).
  The on-demand value read is slice 4 part 4. The lib object `BoostPlayValues` keeps the value of each on-demand play
  from its start to its boost moment. The model keeps the queue item, the read job and the position of a play
  (musicindex api task 061, `docs/tasks/boost-task-002.md`).

  The heart and the mini player **Boost** button open the station boost sheet with a wallet and a manual target.
  The sheet keeps its target and shows the payment result (Rainbrook ADR 0048 items 2 and 52 to 56).
  **Auto-boost settings** of the sheet opens a second sheet, and **Done** shows the boost sheet again with its amount,
  message and target (Rainbrook ADR 0058 item 14).
  With no wallet, the two controls are gray, and a tap opens the wallet screen of Settings. With a wallet and no
  manual target, they are gray and not active (operator choice in `docs/tasks/boost-wallet-task-001.md`).
  A manual boost counts against the daily limit, but the limit does not stop it (Rainbrook ADR 0047 §The limits).
  The unit tests read `song-record-cases.json` and `live-value-cases.json` from the same binding revision.

  The show of each boost comes from the source that plays, through `boostShow` of the binding (musicindex ADR 0146
  R-BOOSTSONG-2). The sequence is the feed title of the live item, the kept show payload title, then the name of the
  station. The service gives `PlayingShowSource` at each media item change. A station that is only selected is not
  the source. A different source or a session end removes the kept show title. `BoostFeeds` reads the index feed of
  each payload when the payload arrives, until one read of that feed succeeds. It gives the song feed title
  (R-BOOSTSONG-3 item 2) and the feed URL. `BoostRecordCasesTest` runs `record-cases.json` of the binding revision (R-BOOSTSONG-5).

  Each boost record has the version of the app, the URL of the feed that the record names and the playback position
  (Rainbrook ADR 0047 §The payment, `docs/tasks/boost-fields-task-001.md`). A stream and a song in an episode have no
  position, and a private feed has no URL. A manual boost of a track or an episode keeps the show and the position of the
  moment that the sheet opened. A boost of a stream or of a song in an episode does not wait for the feed read, so its
  record can have no URL.
- The Auto-boost screen lists release and station overrides after **Where it applies**.
  A public release page opens the override sheet from **Auto-boost** in ⋯ (Rainbrook ADR 0047 §Overrides).
  `BoostOverrideStore` stores the lib form in `rainbrook.autoBoost.overrides` (Rainbrook ADR 0047 §Overrides item 10).
  The model keeps the sheet state through a configuration change.
  The station override target is the station that plays, not the selected station (operator choice in
  `docs/tasks/boost-task-001.md`).
- Scan QR Code shows only with a camera and requests access after a tap (Rainbrook ADR 0007 §QR code scanning).
  CameraX and ZXing read QR text. `WalletModel` uses the same connect step for Paste and scans.
  A refused URI shows the binding text in the scanner. An accepted URI closes the scanner before storage.
- A link with the scheme `nostr+walletconnect` opens the app. `WalletLinkDialog` asks before `WalletModel` stores the
  connection, and asks a second time before it replaces a different wallet (`docs/tasks/wallet-task-012.md`).
  `WalletLinkActivity` receives the link, so the intent of `MainActivity` does not have the secret.
  The app keeps the link in memory only until the answer. A second link has no effect while a question is open.
- The links `rainbrook://play` and `rainbrook://stop` open the app (Rainbrook ADR 0029 Decision 3 and ADR 0054
  item 9). `RadioLinkActivity` receives the link and gives the action to the app in memory, so the intent of
  `MainActivity` has no link. The static launcher shortcuts **Play Rainbrook** and **Stop Rainbrook** have these links. `RadioLinkRunner`
  runs the action after the media controller connects. **Play** plays the selected station, and with no selected
  station it opens **Live**. **Stop** stops each source and ends the wait of a Play
  (`docs/tasks/play-link-task-001.md`).
- The package `relay` runs the two relay clients of the binding (musicindex ADR 0121).
  The crate decodes each payload and keeps the client state. The app has no Kotlin parser for a relay payload.
  `PlaybackService` runs the display feed and sets the Media3 metadata of the selected lines.
  The screen, the notification and the lock screen use this metadata for the artist, title and artwork.
- `IcyMetadataReader` reads the ICY text and the ID3 frames from `Player.Listener.onMetadata`. `PlaybackService`
  gives each ICY text and each relay state to the `DisplaySession` of the crate `musicindex-stream`. The crate selects
  the lines (Rainbrook ADR 0011). The service keeps the timer of each wait and sends the fire back. The app has no
  Kotlin rule for the relay display and no Kotlin parser for ICY text, ID3 text or a playlist.
- `player/LiveDisplay.kt` makes the shown title, artist and cover of a station and a live item from the crate lines.
  A dead block gives the station identity: its title and image show when no track plays (Rainbrook ADR 0028 rules 3 to
  6). With no track and no title of the station identity, the crate gives the name of the station, from the argument
  `fallbackTitle`. A live item with no track keeps its own title, feed title and cover. A track with no artist gives "Live radio" to
  the system controls only. The title bar of a live item has two lines, and **Live now** shows with the live dot at the
  live offset (Rainbrook ADR 0035 §The HLS window item 9).
- `StationsModel` keeps the `StationList` of the crate (ADR 0008 R-LIVE-3 to R-LIVE-5). `StationStore` writes it to
  the key `rainbrook.stations`. With no stored list, the list is empty (ADR 0008 R-LIVE-5 item 2). The Live root
  shows the station list, the station editor and **Delete Station** with the undo pill. The plus in the header of
  **Stations** opens the editor for a new station.
- A station row has the cover, the name, one state line and ⋯ (musicindex ADR 0140 R-STATION-5,
  `docs/tasks/live-task-005.md`). **Playing** shows only while the station gives sound. ⋯ of a typed station opens the
  editor, which has **Delete Station**. ⋯ of a station from a feed has **Go to Show**, **Delete Station** and the report.
  For a station of the group `music`, **Go to Show** opens the release page. The word is open for the operator.
  `rowState` of the crate gives the other states: **Live now**, "Next:" with the start time, **Stream** and **Off air**.
  While the station list shows, the crate reads the feeds again each 60 s. During a read, the row keeps its earlier values
  (`docs/tasks/live-task-006.md`).
- A release page and a show page show one live row between the action row and the description (musicindex ADR 0140
  R-LIVEROW-1, `docs/tasks/live-task-007.md`). `FeedPageView.liveRow` gives the state, the title, the media
  candidates and `playItem`, the item for the player. The crate gives no `playItem` for **Next**.
  `playsLiveItem` gives **Playing**, also after a start in **My Stations**. It compares the media candidates of the row
  with those of the item that plays, because a new read can give the station a different live item
  (`docs/tasks/live-task-010.md`). During playback, the button is the main
  control of the mini player: **Pause** for HLS and **Stop** for Icecast. **Next** has no button. A tap outside the button does nothing. The crate reads an open page again each 60 s.
- A station, a live row and a queue item keep the media candidates of their lib record. `filterCandidates` keeps the
  candidates that the `PLAYABLE_TYPES` of Media3 can play, and the item plays the first source of the crate sequence.
  `SourceOrder` gives each error before the first audio to the crate `SourceTrial`, and `PlaybackService` then plays
  the next source. An error is an HTTP status, a transport error, an undecodable type or no audio in the crate time
  limit (musicindex ADR 0150 R-SOURCEORDER-1 to R-SOURCEORDER-3). A downloaded file has no candidates.
- When the drop limit or the stall budget ends the recovery after the first audio, the trial also gives the next
  source. After the last source, the item shows its error (musicindex ADR 0150 R-SOURCEORDER-2 item 4).
- The `trackInfo` of a typed station gives the relay event. `LiveValueOrder` keeps the live values of a station or a live
  row in the sequence of the crate (musicindex ADR 0150 R-LIVEORDER-1). The crate gives the sequence of the values, the
  wait after an end and the wait after a document read that did not succeed.
  `LiveValueSource` reads the document of a `musicindex` value and the probe. Each client status goes to `LiveValueOrder`,
  and a change of the value starts the relay for the new value. `PlaybackService` starts the relay client or
  `SocketIoAdapter` for the source that the crate selects.
- `LiveModel` keeps the `LiveTabList` of the crate (ADR 0008 R-LIVE-1 and R-LIVE-2). The Live root shows the segments
  **My Stations**, **Music** and **Podcasts**, and `LiveSegmentStore` keeps the last segment. When the labels do not fit,
  the tray makes its text smaller, only as much as necessary (`shrinkLabels`, `docs/tasks/tray-task-001.md`). **My Stations** shows the
  station list, then the followed sections, or a help text when the Library has no follow. It has no section **New from
  your artists** (musicindex ADR 0155 R-NEW-9). The rows are in cards (ADR 0012 R-LOOK-2 item 9, `CardRows.kt`). A row of **Music** or **Podcasts** has **Play** and **Add**. **Add** sends
  `AddFeed` to the station list, and the row then has a check mark.
- `LiveSegmentRow` draws a row of **Music** and of **Podcasts** (musicindex ADR 0140 R-LIVETAB-5). Its controls are
  icons: **Play**, the bell, and a plain plus or a plain check. **Add** and **Added** are only the spoken names. The
  release name or the show name is a link to its page. A tap on the remaining part of a row with **Play** starts the
  playback, and an upcoming row has no **Play** (`docs/tasks/live-task-013.md`). `FollowedLiveRow` draws the live rows of
  **My Stations** and of an artist page, with the same round **Play** button (musicindex ADR 0140 R-LIVETAB-5 item 10).
- The crate gives the three Live segments from the first view. After a 404, **Podcasts** shows the `note` of the
  segment and no rows (musicindex ADR 0140 R-LIVETAB-1 items 3 and 4).
- For each station, `PlaybackService` reads the master playlist (`MasterPlaylistReader`). The crate selects the
  variant of the usual quality. The settings **Stream quality** and **HLS buffer** of the page **Playback** give the
  maximum bandwidth and the distance from the live edge, with the defaults Medium (120,000 bits each second) and 30
  seconds (Rainbrook ADR 0020). `StreamPlaySettings` keeps the two values of a play, and a change applies at the next Play.
  `StreamResolver` gives the stream of `Quality` of the binding. When the variants use a separate audio playlist, the
  player gets the master playlist and a maximum bitrate for sound and picture (musicindex ADR 0165 R-SELECT-7 item 10).
  For a selected variant, the minimum picture bitrate is equal to the maximum, so the player plays that variant and does
  not change it. If the phone cannot play it, the player takes the best variant within the maximum bitrate and height.
- `PlaybackCenter` keeps the `PlaybackQueue`, `OnDemandPlays` and `PlaybackLog` of the binding in `queue.json` and
  `playback-log.json` (Rainbrook ADR 0034 and ADR 0022). `QueuePlayer` sends previous and next to the queue. The player
  screen shows `playerScreen` of the binding: the seek row of a track and the window row of an HLS station (Rainbrook
  ADR 0035). The app has no Kotlin queue rule or transport rule. At the end of the queue, the binding result `Cue`
  gives the first item, and the service shows it at 0:00, paused (Rainbrook ADR 0034 §The end of the queue).
  `NextTrackPreload` holds the first 30 seconds of the next queue item outside the engine (ADR 0017). It starts when the
  current item is loaded to its end or when 60 seconds of it remain. A copy of the `PlaybackQueue` gives the item, and a queue change replaces the
  preload. A preload is not a play. A failed preload gets one second try, when the network returns or when 60 seconds
  remain. If that also fails, the usual source order runs at the track change.
  `transportOnDemandSource` gives the source of a queue item: a track or an episode. An episode has **Back 15 seconds**
  and **Forward 30 seconds** on the player, in the notification and on the lock screen (Rainbrook ADR 0035 §The
  sources and §The lock screen). An item with no audio that the app can play sends no request and shows the reason.
- The package `audio` has the audio cache of the track files, in `cacheDir/audio` (musicindex ADR 0176, ADR 0018). One
  loader for each file gets each part one time, and the player, the preload and a download of the same source read it.
  While an item plays, the cache loads the full track. It loads the first 5 MiB of the next item early. `AudioSourceFactory`
  gives the cache only to a queue item that is one audio file with no download (`isSingleAudioFile`). The limit is
  512 MiB. The current item and the next item stay. The cache has no setting and no shown word.
  `Moodbars` gives the loaded bytes of the item that plays, or its downloaded file, to the object `Moodbar` of the
  binding on a background thread (musicindex ADR 0176 R-MOODBAR-3). The app calculates no color. `MoodbarStore` keeps
  each complete record in `cacheDir/moodbar`, with a limit of 20 MiB.
- `PlaybackCenter` also keeps the last source (a station, a live item or the queue) in `last-source.json`, through
  `lastSourceRead` and `lastSourceJson` of the binding. After a start, `launchShown` of the binding decides what the
  mini player shows, and playback does not start (Rainbrook ADR 0034 §Persistence, musicindex ADR 0117 R-CORE-1
  item 4). The app gives the crate only the stations with a stream and the live rows with a stream URL. While the app
  waits for the first read of the Live tab, the queue item shows. The orchestrator selected the result for a deleted
  station and for a live item that is not live now on 2026-12-12. That selection is open for the operator.
- `res/xml/locales_config.xml` declares the languages `en`, `fr` and `fr-CA` for the language setting of Android. The
  app has no language picker (musicindex ADR 0162 R-LANG-3 item 3). The French texts are drafts
  (`docs/tasks/language-task-002.md`). `values-fr-rCA` has only the texts that differ from `values-fr`.
  `LanguageTest` finds a name with no text in a language folder, a `fr-CA` name with no `fr` text, and a language folder
  that is not in the declaration (R-LANG-8).
- The string `language_tag` gives the language of the shown labels to each binding text (R-LANG-5 item 5). A composable
  reads the string. `LabelLanguage` of `RainbrookApplication` gives it to the models, the service and the workers, and
  `ListRunner` publishes its view again after a language change, with no request.
  A model, a saved state and the session extras keep a code, not a finished sentence, because the process stays alive
  after a language change. Examples are `BoostText`, `WalletError`, `StationError` and the name of a `LimitsAction`.
  The binding gives French texts for a French tag. These texts are also drafts.
  `labelLocale` gives the language of the labels to each date and number, and keeps the region of the system when the
  languages agree (R-LANG-5 item 5).
- The first distribution path is F-Droid. The app has no proprietary dependency, such as Google Play Services or
  Firebase (ADR 0002 R-FDROID-2). The release APK has no dependency metadata block. The draft F-Droid recipe is in
  `scripts/fdroid/`, and `scripts/fdroid-test-build.sh` runs it on the host with fdroidserver (task fdroid-001).
  F-Droid signs the release with its own key (ADR 0002 R-FDROID-4).
- Before that release, the page `https://rainbrook.org/` gives the latest tester APK to the public as a "Tester version"
  (ADR 0002 R-FDROID-1 item 2, musicindex ADR 0168). The page is not deployed. The developer key of the operator signs
  the APK. The operator runs `scripts/build-tester-apk.sh` on the host, and `apksigner` asks for the password. Gradle
  has no signing configuration, and an agent does not read the key (ADR 0002 R-FDROID-4).
  `docs/runbooks/tester-apk.md` has the steps.
- The package `cover` has the one cover loader, `CoverLoader`, made with Coil. Each screen and the system controls load
  covers through it. It has a memory cache and a disk cache in `cacheDir/covers`.
  `TrackArtwork` shows a cover in the memory cache in the first frame, and a download continues into the disk cache
  after its view goes away (ADR 0014). An animated cover moves in the player, through `coil-gif`. It moves in
  the page header and the visible rows when its copy is animated. **Remove animations**, Battery Saver, the mini
  player and the system controls get the first frame.
- Each `Cover` has its source: index, private feed or relay. An unknown source is a private feed.
  `Cover.url` keeps the exact text of the index, because the copy address comes from that text.
- An index cover loads from the image cache of the node, as a WebP copy of 192 or 512 pixels (musicindex ADR 0161
  R-COVER-11). `coverCopyAddress` gets the address from the binding. A private feed cover and a relay cover never use
  the image cache. `CoverCopyInterceptor` loads the original when the copy fails or does not arrive in 2 seconds.
  `CoverCopies` keeps the wait of one hour after a 404 and of five minutes after three connection errors.
  The player screen shows the copy of 512 pixels, then the original.
- Each list with covers loads the copies of the next 10 rows in the scroll direction before the rows are visible
  (musicindex ADR 0161 R-COVER-11 item 11, ADR 0014 R-COVERVIEW-4). `EarlyCovers` finds the rows by their list keys.
  An early load never loads an original, and a visible row gets a download permit first. Data Saver stops early loads.
- The player screen and the mini player load an artwork with no image again after 2, 5, 10 and 30 seconds, and at the
  return of the network (Rainbrook ADR 0022 §The artwork retry).
- An artist page, a name-only artist page, a Library artist row and tile, and a personal playlist page and row show
  the art of `entityArtwork` of the binding through `EntityArtworkInput`: the own image, a mosaic of four release
  covers, or the placeholder (musicindex ADR 0021 R-ART-3 item 2 and ADR 0040).
- The app icon is the iPhone icon, concept A, "Rainfall", as an adaptive icon (ADR 0001 §What This Record Leaves Open).
- ADR 0013 gives the navigation of design B: the destinations **Live**, **Library**, **Settings** and **Search**,
  the mini player, the player screen and the back behavior. Each destination has its own saved stack. Diagnostics
  shows the binding probe.
  Each tab label is on one line. `TabLabel` limits the font scale of the tab labels to 1.15, and `TabLabelTest` checks
  the labels of `en`, `fr` and `fr-CA` at 360 dp (`docs/tasks/tab-label-task-001.md`).
- ADR 0012 gives the iPhone look to the pages, the tray, the search field, the player and the mini player. The
  tasks `look-task-001` and subsequent tasks change the screens from the Material 3 look. A new screen uses the look
  of ADR 0012.
- `LibraryContent` owns one `LibraryModel` of the binding for the app (musicindex ADR 0117 and ADR 0125).
  `LibraryBinding` uses `ListRunner` for requests and timers. The runner makes a new Library view only when
  `viewRevision` of the binding or the language changes. `LibraryFiles` writes `library.json` and `follows.json`
  atomically in `filesDir` (musicindex ADR 0121 R-IO-1).
- The Library root shows the release, artist, track and public follow lists of `LibraryView` in model sequence.
  The model owns sorting. The Library shows each saved item. The saved filter applies only to Search, Browse, the
  Live tab and the public playlists (musicindex ADR 0128 R-QUERY-25 items 7 and 8). The Show and
  View selections stay in `LibraryState` (ADR 0013 R-NAV-13).
  **Releases**, **Artists**, **Tracks** and **Playlists** each keep their view, and `LibraryViewStore` keeps the four
  views through a cold start. The first view of each list is **Rows**. In **Tiles**, the three sections of
  **Playlists** show two tiles on each line.
  **Select** in the list menu starts the selection of **Releases**, **Artists** or **Tracks** in **Rows** and in **Tiles**
  (Rainbrook ADR 0044 items 17 to 24). `LibrarySelection` keeps the selected ids, and the selection bar has
  **Download**, **Remove Download** and **Remove from Library**. A selection removal gives one undo pill with the count.
  A gray track cannot be selected, and `KeepSelection` removes a row from the selection when it leaves the list or
  becomes gray, also on the pages (item 17).
  In a Library list, the slot of the state icon is empty for an item that is "In the Library" (musicindex ADR 0179
  R-LIBRARY-1 item 4, `LocalLibraryList`). The Library lists are the segments, the Library page of a show, the page of a
  private release and the page of a personal playlist. A release row of the Library has ⋯, and a long press on a release
  tile opens the same menu (ADR 0006 R-STATE-1 item 5).
  A track tile has no ⋯ button and no state icon. A long press opens the items of ⋯ of the track row, and TalkBack
  gets them as custom actions (Rainbrook ADR 0044 item 13).
- **Podcasts** shows the saved shows and episodes, and each show opens its saved episodes (musicindex ADR 0151).
- The crate gives the text lines of each row and each tile as `RowLine` parts (musicindex ADR 0180 R-ROWTEXT-1 to
  R-ROWTEXT-4). `RowTextLine` of `RowLines.kt` draws a line: the dot, the parts, and the separator. The app writes only
  the dates, the play times and the start times in the language of the labels. A row of the index has its `lines`. For a
  saved item, a personal playlist, a queue item and a live row of a page, the functions `lines` of `RowLines.kt` give the
  facts to `rowLines`. TalkBack reads the spoken play time and a comma for each separator. The duration is a part of the
  line, and no list has a duration column. A row of **New** also has its `lines`. The station rows keep their own fields.
- `EpisodeRow` draws each episode of the Library, a show page, Search and Browse (musicindex ADR 0178 R-EPISODEROW-1 to
  R-EPISODEROW-4). It has the cover, the title on two lines, the show name and the date. It has no number column.
  `rowListeningLook` of the binding gives the progress line of the cover and the **Played** state. The app has no store of
  episode plays, so each row is `NotStarted`. The queue and the playlist pages keep their rows.
- After a cold start, the Library opens on **New** when it has a row, and on **Artists** when it does not (musicindex
  ADR 0155 R-NEW-1 items 5 to 9). `LibraryContent.firstSegment` asks the binding one time after the load. Before the
  answer, the Library shows a progress indicator. `LibraryState` stores that the person selected a segment, and that
  segment always wins.
- **New** is the first Library segment (musicindex ADR 0155). It shows the sections and rows of `NewView` of the
  crate with a blue dot, and the Library tab shows the count as a badge. A page row of a new track also shows the dot.
  A track row of **New** gets its actions from `trackRowActions` with the place `NEW`. The other rows use `NewRow.menu`.
  **Mark as Heard** sends `MarkHeard` and shows the undo pill of `RemovedItem.HEARD`.
  The app process holds one `LibraryContent` (`RainbrookApplication.libraryContent`), so `PlaybackService` gives the
  play time of each queue track as `LibraryEvent.Played` (`LibraryPlayTime`). The app sends `ReadFollowedFeeds` at the
  start and at each open of the Library tab, and the crate keeps the 15-minute limit. `AppPaused` at `ON_STOP` gives
  `SaveFollows` when the follows changed, so the play sum stays in the file.
  The release page ⋯ shows the item `FOLLOW` of `pageActions` with the word of `pageFollowWord` (R-NEW-2 item 3).
- The download center holds one binding `DownloadModel` and runs its effects through WorkManager (ADR 0010).
  `DownloadFiles` keeps the files in `noBackupFilesDir/downloads`. The player uses the binding source to select a file or a stream.
  Library removals keep the files until the undo ends.
- The **Library** page of Settings has the groups **Music** and **Podcasts**, each with **Auto-download** and **Wi-Fi only**
  (musicindex ADR 0177). The binding gives the texts, the automatic jobs and the decision that a download can start now.
  The app gives it the settings and the network kind. A download that waits shows "Waits for Wi-Fi" as its own line of the
  track row. The loss of Wi-Fi is not a failed try, and the same WorkManager request stays (ADR 0010 R-DOWNLOAD-2 item 7).
  The removal of one episode keeps its saved show, also after the last episode (musicindex ADR 0177 R-KEEPSHOW-1).
- The manifest permits cleartext traffic, so an `http:` audio URL downloads and streams (ADR 0010 R-DOWNLOAD-6).
  Each API address and each lib address stays `https:`. The private feed GET refuses an HTTP address (ADR 0009).
- **Add Private Feed** runs the fetch step of the crate: `PrivateFeedHttp` does the GET with the crate headers and
  refuses an HTTP address, also after a redirect (ADR 0009 R-PRIVATE-1). A private release row shows the crate texts
  and the mark, and opens the page of its stored tracks. `isPrivateKey` of the binding selects that page and the cover
  source. The app refreshes the private feeds when the Library root opens (R-PRIVATE-2).
- The app registers for the "Live now" push of musicindex ADR 0172. `PushCenter` (`RainbrookApplication.push`) runs
  `PushChoices` and `PushRegistration` of the binding on one serial queue. At each open it gives the crate the
  permission, the station feeds, the artist feeds and the push address of the node, then sends one `Start` with the
  target. It writes each `Save` before the next request. `isAllowed` needs the system permission and a push service.
  `PushRegistrationStore` encrypts the registration with a Keystore key in `noBackupFilesDir/push`, through the text store
  that the wallet also uses. The device address stays in memory only.

  UnifiedPush gives the device address. `PushCenter` keeps an address that arrives before the first open and uses it
  at the next registration with the same VAPID key. Each open registers again, also after a registration error. After
  `ACTION_REQUIRED` or `VAPID_REQUIRED`, `PushState.needsSetup` is true until an endpoint arrives, the push service
  changes, or no show can send a notification (musicindex ADR 0172 R-PUSH-6 item 7, `docs/tasks/live-push-task-006.md`).
  `RainbrookPushService` receives each message, and `pushMessage` of the binding reads it. `PushNotifier` shows the
  notification in the channel **Live shows**. A tap opens the show in **Live** and starts no playback. When that page
  is open and shows no **Live now** row, the app reads it again. `LivePushActivity` is not exported and gives the tap
  to the app in memory. While the app has no service list of a new node, it sends no push request. A temporary
  Keystore error keeps the registration. The two backup rule files exclude the token files of UnifiedPush.

  A live row with **Add** has a bell (`LiveBell`, R-PUSH-7 and R-PUSH-11). A station row has none. The top
  bar of a show page and of a release page has the bell when `FeedPageView.hasLiveItem` is true (R-PUSH-11 item 11).
  A node with no push address shows no bell (R-PUSH-2 item 3). `PushChanges` does
  each change to on, for a bell and for a switch, and it asks for the system permission first. A change to off asks
  nothing. A change of a bell shows no pill (R-PUSH-11 item 4). With no push service, a tap on a bell opens the page **Notifications** (session choice in `docs/tasks/live-push-task-004.md`).

  The Settings row **Notifications** opens `NotificationsScreen` with the two switches and the list of the shows with the
  bell on. **Remove** sends `PushEvent.RemoveBell`, and the show follows the two switches again. With no push, one line
  gives the cause and the switches are not active. The row **Push service** has the name of the UnifiedPush distributor.
  A tap opens the list of UnifiedPush, and the app then registers again (ADR 0172 R-PUSH-11 item 12). With no
  distributor, no row shows.

  A distributor that gives no address and no error in 30 seconds is also not ready (musicindex ADR 0172 R-PUSH-6 item 8).
  `PushState.problem` is then `NO_ANSWER`, and the page tells the person to open the distributor one time (R-PUSH-11
  item 15). A late address or a late error ends this state. The embedded distributor does not get it (session choice in
  `docs/tasks/live-push-task-007.md`).

  While `needsSetup` is true, the page gives the necessary step in the distributor, and the switches stay active
  (R-PUSH-11 item 13). A tap on a bell then changes nothing. It shows `MessagePill` with **Settings**, which opens the
  page (R-PUSH-11 item 14, musicindex ADR 0174 R-NOTICE-7). This message does not end a pending undo.

  `PushDebugActivity` of the debug build also changes the choices. Only the debug build has the embedded FCM
  distributor, until the two checks of ADR 0172 R-PUSH-6 item 4 pass. The app writes no push data to a log
  (`docs/tasks/live-push-task-001.md`). A build with the bell does not ship before the privacy policy of R-PUSH-8 is live.
- An upcoming live row shows its start time through `startTimeText` of the binding, and `PageDates.startTime` gives the
  date and the clock text (musicindex ADR 0172 R-PUSH-11 item 2).
- `LibraryContent` also owns one `PlaylistsModel` of the binding, and `LibraryFiles` writes `playlists.json` from
  `SavePlaylists` (ADR 0009 R-PLAYLIST-1). **Playlists** shows the sections of `playlistsSections`. With a
  name sort, the personal playlists have letter headings (Rainbrook ADR 0044 item 12). A personal
  playlist has its page with the reorder, **Remove from Playlist** and **Delete Playlist** with the undo pill.
  The crate gives **Delete Playlist** as the last entry of ⋯ of that page, also with no tracks. **Undo** then opens the
  page again (musicindex ADR 0166 R-PAGEHEADER-1 item 3).
  **Add to Playlist…** follows **Add to Queue** in the menus and opens a bottom sheet (R-PLAYLIST-3).
- Each release row and track row of Search and the Library shows its library state icon in a fixed column (ADR 0006,
  musicindex ADR 0179). The binding gives the item state, tap, word and color role (ADR 0010 R-DOWNLOAD-1). A
  tap on the plus reads the release page through `PageModels.readRelease` and adds the item (`LibraryRowModel`).
- The round button in the header of a release page and of a show page adds the release, and a second tap removes it with
  the undo pill (musicindex ADR 0179 R-LIBRARY-7, ADR 0006 R-STATE-3). `pageButton` of the binding gives the action, the
  hint and the reason. "In the Library" shows the filled sign of the Library tab, as on each row. The ring has no
  stop square, and the count is inside the 48 dp (musicindex ADR 0166 R-PAGEHEADER-3 item 4). When the app cannot add the
  release, the plus is gray, and a tap shows the reason in the pill position for 3 seconds. A pending undo pill then
  comes back. The saved show page and the private release page have the same button. ⋯ of these pages has the entries of
  the binding (`docs/tasks/page-button-task-001.md`).
- A public release of the Library with no index answer shows its stored header and tracks, with the error and **Try Again**.
  `releaseState` makes this state, and the binding gives its Play button and ⋯ (Rainbrook ADR 0044 §The Library item 4,
  `docs/tasks/release-page-stored-task-001.md`). The page of a private release or a private show closes after its
  removal (Rainbrook ADR 0045 item 18).
- The release page and the private release page show the tracks of one release with `ReleaseTrackRow`. The public
  playlist page, the personal playlist page and the Library **Tracks** segment show tracks from many releases with
  `PlaylistTrackRow` (musicindex ADR 0141 R-TRACKROW-1 to R-TRACKROW-4). `numberColumnText` gives
  the width of the number column. Search, the Browse **Tracks** tab and the queue screen keep their rows.
- The release page, the private release page, the artist page and the two playlist pages show the page header of
  musicindex ADR 0166 through `PageScaffold` and `PageHeaderContent`. The crate gives the action row, the items of ⋯,
  the words of the metadata line, the total time and the plain description. `PageDates` formats each date in the
  language and the time zone of the reader (R-PAGEHEADER-5 item 4). ⋯ shows only the items that the app has: Play
  Next, Add to Queue, Add to Library, Add to Playlist, Download, Stop Downloads, Remove Downloads, Remove from Library
  and Auto-boost. Support links is in ⋯ only on a page
  with no Information button (R-PAGEHEADER-1 item 3).
  The app has no Share. Reverse order shows from 2 tracks on a release page, a public playlist page and a private
  release page, and reverses all rows (musicindex ADR 0180 R-CLIENT-6 item 3). A personal
  playlist also has it. While it is on, `canMoveRows` of the binding is false, and the drag handles and the move
  actions of TalkBack do not show. The crate gives the limit, the order and the name (`pageReverseItem`,
  `pageTrackOrder`).
  Select in ⋯ starts the track selection of a page (Rainbrook ADR 0044 items 17 to 24, musicindex ADR 0166).
  Each page with tracks gives the download state of each track to `pageActions`. ⋯ shows the Download entry and the
  Remove Downloads entry with the crate words. Remove Downloads removes the downloads of the page tracks with one undo
  pill and no confirmation (musicindex ADR 0153).
  The artist page and the name-only artist page give `pageActions` the download states of the tracks of the listed
  releases in the Library. Their ⋯ has **Download All** and **Remove All Downloads** (R-GROUPDL-1 item 7). Remove All
  Downloads sends `RemovedItem.ALL_DOWNLOADS`, and its pill shows only the button. The button of each pill shows
  `Pill.undoWord` of the binding (R-GROUPDL-3 item 3).
  Play on the artist page reads each release that the page has loaded.
- The **Information** button of the top bar opens a sheet with **Links**, **Payments** and **Credits** (musicindex
  ADR 0167). The binding gives the button, the sheet and the words, and `InformationSheet` draws them. The entry
  **Information** in ⋯ of a track row opens the sheet of that track. `TrackInformationModel` runs `TrackInformation` of
  the binding through `ListRunner` and reads the track only when the sheet opens. `BoostRoutes` gives the payment bar and
  the payment rows of this sheet and of the boost sheet.
- A removal of a release or a track shows the undo pill above the mini player and on the player screen (ADR 0007,
  musicindex ADR 0174 R-NOTICE-2). `PillModel` of the binding keeps the undos and the texts. `LibraryContent` keeps
  the timer and the view before the removal, and `restoreEvents` gives the events that put it back. A removal from
  **Queue** also shows the undo pill, and `RestoreUpNext` of the queue puts the items back. **Play Next** and **Add
  to Queue** show the short pill for one track (musicindex ADR 0174 R-NOTICE-4).

  An addition of more than one item shows the addition pill with **Undo** (musicindex ADR 0174 R-NOTICE-6). For the
  Library and the downloads, the action sends one batch to each of the two models, with the same undo number. The lib
  counts the added items and selects the items that **Undo** takes back. The app gives all the tracks of the action to the
  download model, also a track that has a download (ADR 0007 R-UNDO-4). `LibraryContent` keeps the addition apart from
  a pending removal.
- The player row has route, **Info**, Library state and Boost heart, in that sequence (Rainbrook ADR 0048 item 39).
  The lib call `infoMenuState` gives the groups and entries of the menu, and the app only draws them and does the
  actions (ADR 0048 items 49 to 51, musicindex ADR 0117 R-CORE-1). A queue play and a live item give the menu the
  same feed read, in the group of the item (musicindex ADR 0149 R-PODSEARCH-5 item 4). The Library state control uses
  the song of the menu. Its tap opens a menu in each state (ADR 0006 R-STATE-2, musicindex ADR 0179 R-LIBRARY-6). The
  route control opens the output switcher of the system through AndroidX MediaRouter, and shows only on Android 11 and
  up.
- Each text of the player is a link: the title of the top bar, the title line, the artist line and the third line
  (musicindex ADR 0173). `playerLines` and `sourceName` of the binding give each route and each accent flag, and the app
  only draws them. A line with no route stays plain. `PlayInfo` gives the song, its feed and its track GUID to the lines
  and to the Info menu. `BoostFeeds` keeps the feed of each live song, so one feed GUID gets one read.

  `AppFrame` gives the page of the context to each queue that starts from a page (`navigation/ContextPage.kt`). A page
  with a row target uses `QueuePage.Target`. A personal playlist, a private release and a Library show use
  `QueuePage.App` with `playlist:ID`, `private:KEY` or `show:GUID`. A group of singles uses `artist-singles:GUID` or
  `name-singles:KEY`, and the title then opens the artist page at **Singles** (musicindex ADR 0169 R-SINGLES-6 item 4,
  `docs/tasks/queue-bar-task-001.md`). The title of the top bar stays plain when the app
  cannot read the value or the Library does not have the page now. `openPlayerPage` only closes the player when the
  page is already the top page.

  The third line of an episode is the title of the show. For a live stream it is the album of `TrackLines`, and for a
  queue track it is the title of its feed after the read. A private track has no third line. The line always keeps its
  height (musicindex ADR 0165 R-VIDEO-4). While a song of an episode shows, the title line and the artist line are plain,
  because the routes are those of the episode. This is a session choice, and it is open for the operator
  (`docs/tasks/player-line-task-002.md`).
- The player shows the current source below the artist when the item has two or more entries. The binding gives the
  format and version groups, their labels and the current entry. A selection applies to the current play
  (musicindex ADR 0165 R-SELECT-1 to R-SELECT-5). `PlayingSources` holds the kept position of the main recording and
  gives it to `selectionStart` of the binding, also when a version cannot play.
  A typed station with two streams has the entries **Stream** and **Alternate stream**. The app sends the selection as
  `StationEvent.SelectStream`, the crate stores it, and the next Play starts with that stream (R-SELECT-6). The station
  editor reads `stream` and `alternateStream` of the row, because `candidates` has the selected stream first.
  The group **Quality** shows the variants of the HLS source of a station or a live item (R-SELECT-7). Each play has one
  `Quality` in `PlayingSources`, and a selection continues the same play. The app sends the selection of a typed station
  as `StationEvent.SelectQuality`, and the next Play starts with it. After a selected quality fails, the trial tries the
  same source with the usual quality (`SourceInput.TrySameSource`), then the next source.
- The large button of a page has three actions: **Play**, **Play Next** and **Add to Queue** (Rainbrook ADR 0034 §The Play
  button of a page). The setting **Play button** of the page **Playback** selects the action of a tap, and a long press
  opens a menu with the three. `PageActionRow` draws the button, and `PageQueue.action` gives the action to `AppFrame`.
  **Play**, "Play N Singles" and **Shuffle** remove the items of **Queue** and show the undo pill. A tap on a row keeps
  **Queue**. Only the Play button gives the playback state to the crate, which then starts the first added item when
  nothing plays. ⋯ and the rows only add.
- The player screen opens the **Queue** sheet, `UpNextSheet` (ADR 0013 R-NAV-6 item 6). Page rows, page
  headers and Library rows have **Play Next** and **Add to Queue** in their menus. **Settings** has the page
  **Playback**, and **Diagnostics** has the page **Playback log**.
  The sheet has the current row, then the sections **Queue** and **Next from: TITLE** (musicindex ADR 0171).
  With no title, the second heading is **Next**. With no row in the section, the heading does not show (session choice in
  `docs/tasks/queue-bar-task-003.md`). A tap on a row sends `QueueEvent.PlayRow`, and the crate gives the item
  to play (musicindex ADR 0170). A row of **Next from** and **History** has the slides and ⋯ of the places `CONTEXT` and
  `HISTORY`. The current row has no tap, slide or ⋯. No row has a duration or a state icon. The handle of a **Queue** row
  is at its end.

  The header of **Queue** has the list menu with **Shuffle**, **Clear** and **Select**. `PlaybackQueue.listMenu` gives it
  (musicindex ADR 0181 R-PHONEMENU-4). `QueueToolBar` at the lower edge has the tools
  **Random Album**, **More from…** and **History** (musicindex ADR 0171 R-QUEUELOOK-3). A tool that is not available
  stays in its position and is gray. A tap on it shows its reason above the bar for 3 seconds. The binding gives the
  reason, and a pending undo pill then comes back (musicindex ADR 0148 R-UICHECK-8 and ADR 0174 R-NOTICE-8). In Select
  mode, the selection bar replaces the bar.

  `randomAlbum` of the binding selects an album that is not in the queue. `queueMore` gives the album of the current
  track and the next release of its artist for the menu of **More from…** (Rainbrook ADR 0034 §Add more from the album or
  the artist). When the Library does not have the album, `LibraryRowModel` reads it, and `queueMoreTracks` gives the other
  tracks. A read error and an album with no track to add show a text above the tools
  (musicindex ADR 0171 R-QUEUELOOK-3 item 13). Each addition only adds. The pill
  shows above the bar with the cover and the title of the album (musicindex ADR 0174 R-NOTICE-6 item 15).

  **History** opens a second sheet with the rows of the history and no Select mode. While it is open, it shows the pill.

  **Select** in the list menu starts the Select mode of the sheet, and **Cancel** ends it. The crate gives the row
  ids, the count, the labels and the active actions (`PlaybackQueue.rows` and `selection`). `QueueEvent.Batch` does
  the action with a new UUID as the copy ID. `LibraryRowModel.runBatch` does Add to Playlist, Add to Library and
  Download. `libraryBatchPageOpens` and `libraryBatchTracks` of the binding select the pages and the tracks. A track
  that the batch cannot use does not stop the other tracks (musicindex ADR 0171 R-QUEUESELECT-2 item 11). These three
  actions show the addition pill for more than one track, and no message after a failure (musicindex ADR 0174
  R-NOTICE-6).
- `MainActivity` reads the picture track, picture size and first picture from the Media3 controller.
  `PlayerScreen` shows the cover until the first picture. A blurred copy of the cover (`BlurredCover`) fills the
  square behind the picture. Audio continues in the background.

  A tap on the picture or a turn to landscape opens the video in full screen, and a turn to portrait closes it.
  `FullScreenState` holds these rules. After **Close** in landscape, only a new turn to landscape opens it again
  (musicindex ADR 0165 R-VIDEO-2 item 8).

  `playerLayout` gives the size of the cover square: the content width, and less only when the height is too small.
  The seek row and the line below the artist keep their height, so no control moves between two sources (musicindex
  ADR 0165 R-VIDEO-4, ADR 0012 R-LOOK-5).

  The player screen has the tall seek bar with the glass cursor (musicindex ADR 0176 R-MOODBAR-2). A queue item that is
  one audio file has the gray bar until the binding gives colors, and each other source has the plain bar. `MoodColumns`
  gives each pixel column of the bar and the lens the mean of its steps. A part with no colors stays gray. A file that
  the crate cannot read has the plain bar.

  The setting **Seek bar** of the page **Playback** selects **Colors** or **Plain**, with the default **Plain**
  (R-MOODBAR-4). **Plain** gives each track the plain bar, and the app then calculates no colors. After a
  change to **Colors**, it calculates the colors of the current track from the cache.

  During a drag on the bar of a track or an episode, a pull up opens the lens, a window of 30 seconds (R-SEEKZOOM-1).
  A return to the bar closes it. A release far below the bar gives no seek, and the time row then shows
  **Release: no seek**. A touch that starts on the bar does not close the player.
  `SeekGesture` has the rules of the touch, and `SeekLensPopup` draws the lens. A station and a live item have no lens.
  The touch keeps the media ID and the duration of its item. An item change closes the lens with no seek, and
  `MainActivity` does not seek a different item.

  The full-screen layer has the primary playback control and **Close**. It also has `PlayerSeekRow` with the thin bar
  when the item has a seek range. The controls show and hide together.
  `VideoControls` shows them during a pause, a wait for data, a seek drag or touch exploration.

  During playback, a tap on the picture shows or hides the controls. Android adjusts the three-second timeout
  (musicindex ADR 0165 R-VIDEO-1 to R-VIDEO-3).
- `pageQueue` of the binding gives the items and the start of each queue of a feed page. For playback and the queue,
  the app first removes each item that the player cannot play, but the tapped row stays. A page with no playable item
  has no active **Play**. A playlist and a download keep each item.
- Each track row, each queue row and each personal playlist row shows the slide actions and the ⋯ menu that
  `trackRowActions` of the binding gives (musicindex ADR 0152). `TrackRowSlide` draws the slides, and each slide
  action is also a TalkBack custom action of the row. The drag of a row stays on its handle.
  `TrackActionsCasesTest` runs `track-actions-cases.json` of the binding revision.
  A slide button shows only the glyph on the color of musicindex ADR 0154 R-SLIDEICON-1, and ⋯ shows the same glyph
  beside each word. ⋯ of a page has one glyph on each row, and a shared action has the same glyph
  (`docs/tasks/page-menu-glyph-task-001.md`). The slide buttons, the state icon, the selection bar, the round header buttons and the … button
  use plain glyphs with no circle (R-GLYPH-1), and `scripts/check.sh` finds a circle icon in their files. The
  selection mark of a row and the glyph of **Select** keep their circle. The other icons use the usual Material Symbol, for example `info` in the
  player (`docs/tasks/glyph-task-002.md`).
  The symbol of a removal is the symbol of its place with a slash. `RemovalSymbol.kt` gives it to each surface. A
  deletion has text only. The removal of a private release, show or track also has text only, because it deletes the
  feed address (`docs/tasks/glyph-task-005.md`).
- A tap on an artist name with no feed in the Library opens the page of that name (Rainbrook ADR 0050 item 19). The page
  reads `RecentFeedsList` with the artist key. Without the node capability `artist_newest`, it sends no request and
  shows "musicindex is not available".
  A tap on the artist name in the header of a public release page also opens this page when the name has no artist feed.
  The binding gives the key, and it gives a search when the name page does not list the release (musicindex ADR 0143
  R-LINKSTATE-2 item 5).
- The release page adds and removes releases and tracks through the binding. Curator and artist publisher title
  pages have the Follow button, a person with a plus or a filled person (ADR 0006 R-STATE-4). They show the publisher header and the works of the binding.
  The artwork of the two pages is round. A curator page has the heading **Playlists** (Rainbrook ADR 0058 items 31 and
  34). Below the rows of **Claims**, the page shows the help text of the binding (`docs/tasks/curator-page-task-001.md`).
- The artist page and the name-only artist page of a followed artist show the section **Live** above **Albums and EPs**
  (Rainbrook ADR 0058 item 34). `LibraryModel.liveRows` of the binding selects the rows, and `artistLiveSection` draws
  them. `LiveModel.artistPages` reads the live items of the follows while such a page shows. A row plays, or opens its
  page when it cannot play. It has no bell and no **Add** (`docs/tasks/artist-live-task-001.md`).
- `NodeOptionsOwner` of `RainbrookApplication` keeps one `NodeOptionsModel` for each node. It runs `NodeOptionsRead` of
  the binding, and each user of the node options reads this model (musicindex ADR 0125 R-API-4). A feature shows "not
  available" only in the state `Known`. In `Failed`, Search, Browse, Live and the name-only artist page show the error
  with **Try Again**. The songs of an episode use the default options when the read has no answer.
- `ListRunner` gives `NetworkFailed` only for a read with no complete answer, and gives none for a canceled read. The
  binding repeats the read one time. The app has no repeat of its own, but it sends each model the pause and the resume.
- `PageModels` gives the shared node options to each release and public playlist page. With the
  `track_batch` capability, the page model reads the tracks in groups through a POST request of `ListRunner`
  (musicindex ADR 0125 R-API-1). Without it, the page model sends one GET request for each track.
- In **All**, Search shows `LibraryView.lists.search` first when it has rows (ADR 0013 R-NAV-14 item 2).
  `SearchModel` sends the text to `LibraryContent`. The binding selects the Library rows.
- Search shows the `SearchList` view of the binding (musicindex ADR 0125 R-API-2).
  The binding gives the scope **Podcasts** and its section in **All** (musicindex ADR 0149). After a 404, the scope
  stays and shows its note, and **All** has no section Podcasts (R-PODSEARCH-2). A show row and an episode
  row open `Page.Podcast`, and `rowTargetPageOpen` of the binding gives its open event in the group podcast
  (R-PODSEARCH-1 item 5). The Library item of a show row, an episode row and a row of a podcast page keeps the group
  podcast, so its add reads the page in that group. A show page has **Add** in its header.
  A podcast page has **Download** and the **Auto-boost** override. The scope row scrolls sideways, each segment has the width of its label, and the row moves
  the selected segment into view (R-PODSEARCH-1 item 7, `Tray` with `fitLabels`). An edge with a segment out of view
  shows a fade of 32 dp (item 8).
  `ListRunner` runs the HTTP requests and timers of the search list, recent feeds list, artist browse list, recent
  tracks list and artist names list.
  `listHttp` ends each index request that has no full answer in 15 seconds (musicindex ADR 0125 R-API-4 item 3).
  `SearchModel` waits after typing and observes the lifecycle of `ProcessLifecycleOwner`.
  The crate owns the row sequence, paging and pauses. A row opens an empty page in the Search stack (ADR 0013 R-NAV-4).
  `ListRunner` keeps the row at the visible edge of a list. After each event it asks the crate if the list needs a page
  (`needsMore`, `needsEarlier`, Rainbrook ADR 0050 items 18 and 24).
  After a failed search request, Search shows **Try Again**. At each return of the network, `retryWhenNetworkReturns`
  sends one time each shown search that failed from a transport error, and the node options read after such an error.
  Only this app has this behavior.
- The model waits for the node options before it opens the search list. The empty search shows the browse tabs
  **Releases**, **Artists**, **Tracks**, **Podcasts** and **Backstage** (Rainbrook ADR 0050, musicindex ADR 0158
  R-AGREED-3 item 7). `browseTabs` of the binding gives the sequence and `browseTabTitle` gives each title.
  **Podcasts** and **Backstage** show from the first view.
  It reads `RecentFeedsList` with the group podcast on its first selection, and a row opens the show page. A 404 gives
  the `note` of the view and no rows (musicindex ADR 0149 R-PODSEARCH-4). **Artists** reads `ArtistBrowseList` and
  has the letter rail. The crate gives the letter groups and the letters of the rail. The app keeps the touch, the scroll
  position and the selected letter (items 20 to 29). **Tracks** reads `RecentTracksList`. It shows only when the node
  states the capability `recent_tracks` (item 17). **Backstage** reads `ArtistBrowseList.backstage` and shows the rows
  and the letter rail of **Artists**. The crate selects each publisher feed with an agreed role that is not artist
  (R-AGREED-3 items 1 and 4). A row with only other roles has the dot `NEUTRAL`, in the muted text color.
  `SearchModel` gives the flag `browseAgreedRoleOtherThan` of the node options to the list, and the search list gets
  `searchAgreedRoleOtherThan` in the list options. The crate sends the node filter only with a flag (Stophammer
  ADR 0133). A curator row opens the curator page (Rainbrook ADR 0050 item 19).
- `ListMenuButton` is the one control of the list menu, with the Material Symbol `sort` (musicindex ADR 0181). The
  Library, Search, the sections, the pages with one list and **Queue** use it. The crate gives the groups, the labels,
  the check marks and the accessible name. `filterActive` shows a dot, for example with **Downloaded only** in the
  Library.
- Browse **Releases**, **Podcasts**, **Artists** and **Backstage**, the sections of an artist page and a Backstage page,
  and the page of a group of singles have the list menu with **Sort** and **View** (musicindex ADR 0180 R-CLIENT-6 and
  R-CLIENT-7). A show page has the menu with **Sort** for its episodes. The crate gives the entries, the check marks and
  the shown sequence. `ListSelectionsStore` keeps the `ListSelections` of the crate for each kind of list through a cold
  start. Browse and the Library do not share a view. Browse **Tracks** has no menu.
  A sort changes only the shown sequence. **Play**, **Shuffle**, the downloads and ⋯ of an artist page and of a show page
  use the source sequence. "Play N Singles" of a group page plays the shown sequence (musicindex ADR 0169 R-SINGLES-6
  item 2).
- **Releases** shows the kind row **All**, **Albums and EPs** and **Singles** when `RecentFeedsView.releaseFilters` has
  entries (musicindex ADR 0169 R-SINGLES-4). A selection opens the list again with `RecentFeedsQuery.releases`.
  The list draws `RecentFeedsView.items`: a release, or one row or tile for a group of singles. A group opens
  `Page.Singles`. `SinglesPageModel` keeps the `SinglesPage` of the binding while the page is open. When the list no
  longer has the group, for example after a cold start, the page closes (R-SINGLES-6).
  The artist page, the name-only artist page and a Backstage page show the sections of the binding, **Albums and EPs**
  and **Singles** (`releaseSections`, R-SINGLES-5). **All Singles** of a group opens the artist page at **Singles**, or
  a search for the name when the binding gives that target. Play and Shuffle keep the sequence of all releases.
- The search scopes are **All**, **Releases**, **Tracks**, **Artists**, **Backstage** and **Podcasts**.
  `searchScopeTitle` of the binding gives each title (musicindex ADR 0158 R-AGREED-3 items 6 and 7).
  From a font scale of 1.8, the text of a list row wraps with no limit (Rainbrook ADR 0044 item 51). Below it, a row
  line can use two text lines.
  The field panel uses `fieldListRows`, `ArtistNamesList` and `applyFieldRow` of the binding (musicindex ADR 0049).
  It shows no panel for an empty field and no field rows for a term with no letters. Each row is one line (musicindex
  ADR 0118 R-QUERY-7 items 4 and 7).
  After `artist:` and `release:`, it shows the name rows of `LibraryModel.fieldNames` first, with the source
  **Library** (musicindex ADR 0118 R-QUERY-7 item 2). After `artist:`, `release:` and `host:`, it shows name rows of
  the index with the source **Music Index**. The host
  rows need the node capability `host_list` (musicindex ADR 0112 R-QUERY-19 and R-QUERY-20).
  When a name request fails, the panel shows a message, and the next change of the text sends a new request (musicindex
  ADR 0118 R-QUERY-7 item 7).
- `SavedFilterStore` keeps the saved filter text (musicindex ADR 0128 R-QUERY-24). `SearchModel` gives it with the
  `filterFields` of the node to the search, recent feeds, artist browse, recent tracks and artist names lists. Search
  shows the note of a `Partial` or `TooManyExclusions` state. The row **Saved filter** of **Settings** opens the page
  with the field (ADR 0005).
  With a saved text, the page has the switch **Apply to public playlists**. `LibraryContent` gives its value to the
  binding, and the public section of **Playlists** shows the note of `LibraryView.publicFilter` (ADR 0005 R-FILTER-4,
  musicindex ADR 0128 R-QUERY-25 item 8).
- The row **Node** of **Settings** opens the node address and the overrides for the index and the image cache
  (musicindex ADR 0157, ADR 0015). The lib checks each address and gives the bases (`checkNodeAddress`,
  `nodeServices`). A change reads the service list and `/v1/node/capabilities` before the app keeps it, and applies
  the new bases with no restart. `NodeCenter` holds the current bases, and no other file holds an index host. The
  start reads the list again when the last good read is more than one day old. A guard in `scripts/check.sh` finds a
  fixed service host in `app/src/main` (ADR 0015 R-NODEAPP-3).

## The Design Rules

- Client logic that more than one app uses is in the Rust crates of musicindex-lib (musicindex ADR 0117 R-CORE-1).
  New client logic that the two apps Rainbrook and Rainbrook for Android will need starts in musicindex-lib. This
  rule also applies when one app gets the feature first (R-CORE-1 item 4).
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
- `scripts/a11y-audit.sh` runs `AccessibilityAuditTest` with ATF on an emulator at API 34 or higher (musicindex
  ADR 0148 R-UICHECK-5 item 2). ATF does not read Compose content in Robolectric. The script fails on a result that is
  not in `scripts/a11y-baseline.tsv` and on a line with no result (R-UICHECK-4, `docs/tasks/a11y-audit-task-002.md`).
  A fix removes its line in the same commit. `scripts/check.sh` does not run the audit.
- A status, error or result text uses `politeLiveRegion()`, and a progress indicator uses `loadingLabel()`, from
  `ui/AccessibilitySemantics.kt` (musicindex ADR 0026 R-NOTICE-1 and R-LOADING-1). The Robolectric tests of the
  TalkBack semantics are in `TalkBackSemanticsTest` and use the harness `ui/SemanticsHarness.kt` of the unit tests.
- When the "Rainbrook isn't responding" dialog shows, run `scripts/capture-anr.sh` before the emulator stops. This line
  is advice, not a rule. `docs/tasks/not-responding-task-001.md` gives the steps.
- The gate runs `scripts/check.py compare` of musicindex-assets on `app/src/test/resources/musicindex-assets`
  (musicindex ADR 0147 R-ASSETS-4 item 3). The adaptive icon is vector XML, so compare cannot examine it. After a
  change of the mark, a person compares its path data with `brand/rainbrook-mark.svg` (ADR 0147 manual criterion 6).
  When the app gets a new icon meaning, send the meaning and its Material Symbol name to the orchestrator in the same
  change (R-ASSETS-3 item 6).
- The gate runs `check_adr_links.py` of the `project-baseline` skill with `--bar-from 0001`. Each new ADR has a
  `- Bar:` line and a row in `docs/README.md`.
- The app uses AGPL-3.0-only with the app store permission in `LICENSE-EXCEPTION` (musicindex ADR 0116
  R-APPLICENSE-2). `LICENSE` and `LICENSE-EXCEPTION` keep the same bytes as the files of musicindex-lib. Code of a
  second author comes in only after that author agrees in writing to the permission (musicindex ADR 0116
  R-APPLICENSE-4).
- The operator does each push.
