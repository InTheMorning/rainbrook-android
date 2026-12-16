# ADR 0004: Design B: The Tabs, The Library And The Back Behavior

- Status: Superseded by ADR 0013 on 2026-12-16. ADR 0013 restates each live rule. Accepted on 2026-12-09. The operator selected design B on 2026-12-09. The orchestrator session relayed the
  selection and the brief. No test enforces each rule, so this record stays current.
- Date: 2026-12-09
- Revised: 2026-12-09. R-NAV-14 item 2 puts the Library section of Search in the search view model now, and
  mechanical criterion 13 tests it. The orchestrator session asked for design B item P-9 on 2026-12-09.
- Revised: 2026-12-11. R-NAV-6 item 6 names the sections of the **Up Next** sheet, and R-NAV-7 item 3 adds the row
  **Playback** and the page **Playback log**. The orchestrator brief of the queue and player screens asked for them.
- Owner: operator
- Changed by: [ADR 0005](../0005-the-saved-filter-setting.md)
- Changed by: [ADR 0008](../0008-the-live-tab-has-three-segments-and-stations-from-a-feed.md)
- Changed by: musicindex ADR 0145 R-ABOUT-1, at
  `~/build/musicindex/docs/adr/0145-the-about-screen-and-the-boost-text-notice-of-the-phone-apps.md`. R-NAV-7 item 3
  adds the row **About** after **Diagnostics**.
- Changed by: [ADR 0012](../0012-the-pages-the-tray-and-the-player-have-the-iphone-look.md)
- Supersedes: [ADR 0003](0003-the-navigation-the-player-and-the-back-behavior.md). This record restates each
  live rule of ADR 0003 with the destinations of design B. The class line of ADR 0003 tells to supersede it when the
  app gets a different set of top-level destinations.
- Changes: [ADR 0001](../0001-the-repository-the-application-id-and-the-sdk-levels.md) §How This Decision Is Checked,
  visual item 3. The debug line of `ValueProbe` is on the **Diagnostics** page of the **Settings** destination
  (R-NAV-7 item 3).
- Uses: Rainbrook ADR 0040 §The player screen and §The message of an action, Rainbrook ADR 0037 §The tabs item 4,
  Rainbrook ADR 0044 and Rainbrook ADR 0045. musicindex ADR 0117 R-CORE-4, musicindex ADR 0125 R-VIEW-2 and R-API-2
  item 3, and musicindex ADR 0087 R-WORD-13. ADR 0002 R-FDROID-2 of this app.
- Source: the design record of design B, `research_notes/ui-design/design-b/README.md` in `~/build/musicindex-research`
  at commit `c86e325`, items P-1 to P-10, and its boards. The orchestrator brief of 2026-12-09.
- Operator choice, 2026-12-08, carried from ADR 0003: "My goal is parity, do what you have to do to get there cleanly
  and thoroughly." The bar and the rail have the final destinations, also when a destination has no content
  (R-NAV-1 item 3).
- Operator choice, 2026-12-08, carried from ADR 0003: Navigation 3 (R-NAV-11 item 6).
- Operator choice, 2026-12-09: design B. The Playlists tab becomes the fourth segment of the Library. Settings becomes
  a tab.
- Class: situational. Supersede this record when the app gets a different set of top-level destinations, a different
  primary screen or a different player form.

## Terms

- A **top-level destination** is a screen that the navigation bar opens. The iPhone app calls it a tab. It is an
  established Android term.
- The **navigation bar** is the Material 3 bar at the bottom of the screen with one item for each top-level
  destination. The **navigation rail** is the same control as a vertical bar at the side of a wide window. They are
  established Material 3 terms.
- A **back stack** is the list of the screens that the listener opened in one destination. A back event removes the
  last screen. It is an established Android term.
- **Predictive back** is the Android back gesture that shows the previous screen while the finger moves. The listener
  can cancel the gesture. It is an established Android term.
- The **top app bar** is the Material 3 bar at the top of a screen with the title and the actions. The **Up button**
  is the arrow at its start that goes back one screen in the same destination. They are established Android terms.
- A **window size class** is the Material 3 width group of a window: compact, medium or expanded. It is an
  established Android term.
- A **segmented button row** is the Material 3 row of connected buttons, of which one is selected. It is the Android
  form of the segmented control of the iPhone. It is an established Material 3 term.
- A **segment** is one button of a segmented button row, and the list that it shows. It is an established term.
- The **mini player** is the row above the navigation bar that shows the loaded source. It is a project term from
  Rainbrook ADR 0040 item 2.
- The **Sort and View menu** is the one menu of the Library title row (design B item P-6). It is a project term.
- **TalkBack** is the screen reader of Android. It is the Android equal of VoiceOver. It is an established term.

## Context

On 2026-12-09 the app has the frame of ADR 0003. The destinations are **Live**, **Library**, **Playlists** and
**Search**. Each root has a Settings action in its top app bar, and Settings is a full-screen layer. **Library** and
**Playlists** have empty roots. **Search** shows the search list of the crate. The app has no Library content, no
playlist, no queue, no wallet and no auto-boost.

The operator selected design B on 2026-12-09 for the two phone apps. The iPhone app builds the same design at the
same time. The design record gives ten items, P-1 to P-10. The boards show the iPhone. This record gives the Material 3
form of each item. On Android, the text "on this iPhone" is "on this phone".

## Decision

### R-NAV-1: The top-level destinations

1. The app has four top-level destinations, in this sequence: **Live**, **Library**, **Settings** and **Search**
   (design B item P-1).
2. **Live** is the start destination. A cold start of the app opens the root of **Live**.
3. The four destinations show in the navigation bar at all times. A destination with no content shows its root with
   its title and the controls of this record. The bar and the rail do not change when the content ships.
4. The app keeps the sequence of item 1. A new screen does not move a destination.

### R-NAV-2: The navigation bar and the navigation rail

1. In a compact window, the destinations are in the Material 3 navigation bar at the bottom of the screen.
2. In a medium or expanded window, the destinations are in the navigation rail at the start side. The app uses
   `NavigationSuiteScaffold` of Material 3, which selects the bar or the rail from the window size class.
3. Each item has an icon and a label. The label always shows, also on an item that is not selected.
4. The selected item has the Material 3 active indicator. TalkBack reads the label and the selected state.

### R-NAV-3: The back stack of each destination

1. Each destination has its own back stack (Rainbrook ADR 0037 §The tabs item 4). **Settings** also has its own back
   stack.
2. A change of destination keeps the back stack and the scroll position of the destination that the listener
   leaves. When the listener comes back, the same page shows at the same position.
3. A tap on the selected item goes back to the root of that destination. A tap on the item at the root scrolls the
   root list to the top.
4. The app keeps the back stacks, the selected destination and the open state of the player screen. It also keeps
   the selected Library segment and the selections of the Sort and View menu. They survive a rotation, a change of the window size and the
   end of the process by the system.

### R-NAV-4: The top app bar

1. The root screen of each destination has a top app bar with the title of the destination.
2. No top app bar has a Settings action. **Settings** is a destination (design B item P-1).
3. A page that the listener opened from a destination has the Up button in the place of the title start. The Up
   button removes the last page of the back stack of that destination. It gives the same result as the system back
   action on that page.

### R-NAV-5: The mini player

1. The mini player shows above the navigation bar while a source is loaded. In the rail layout, it is at the bottom
   of the content area, at the end side of the rail.
2. It shows the artwork, the title and the artist of R-NAV-6 item 3, and the main control. **Boost** comes with the
   wallet screens (Rainbrook ADR 0040 item 2). This record does not add it.
3. A tap on the artwork or on the text opens the player screen. TalkBack reads the title, the artist and the action
   **Open player**.
4. The mini player is in the bottom inset of each page. A page scrolls its last row above the mini player, and the
   mini player covers no control of a page.
5. The mini player shows on each destination, **Settings** included, and on each page of a destination. It does not
   show on the player screen.
6. The mini player shows while a source is loaded. The app has no control that closes it. When the operator decides
   Rainbrook operator finding 11 of 2026-12-07 for the iPhone, the same decision applies to this app.

### R-NAV-6: The player screen

1. The player screen is a full-screen layer above the destinations. It is not a page of a destination back stack.
   It covers the navigation bar and the mini player.
2. It opens from the mini player, from a tap on the media notification, and from a tap on the lock screen controls.
3. It shows the items of Rainbrook ADR 0040 item 39 that the app has: the artwork, the title, the artist, the status
   line and the controls. Subsequent records add the other items.
4. It closes in three ways: the close button at the start of its top bar, the system back action, and a drag down of
   the screen. The close button is an arrow down with the TalkBack label **Close player**.
5. When it closes, the destination and the page under it show as before. A close does not stop the playback.
6. The queue is only the **Up Next** sheet of the player (design B item P-5). No destination and no Library segment
   shows the queue. The sheet shows the sections of Rainbrook ADR 0034: the current item, **Up Next**, **Playing
   from** and **History**.

### R-NAV-7: Settings

1. **Settings** is the third destination. Its root has the title **Settings**. It has no **Done**, because each
   change applies at once (Rainbrook ADR 0040 items 13 and 16).
2. Back on the root of **Settings** selects **Live** (R-NAV-8 step 6).
3. The root of **Settings** has the row **Diagnostics**. It opens the **Diagnostics** page in the **Settings** back
   stack (Rainbrook ADR 0040 item 30). That page shows the debug line of `ValueProbe`. The other rows of Rainbrook
   ADR 0040 item 12 come with their screens. The row **Playback** opens the page with **At end of queue**. The
   **Diagnostics** page also has the row **Playback log**, which opens the log of Rainbrook ADR 0022.
   The last row of the root is **About**, after **Diagnostics**. It opens the **About** page in the **Settings**
   back stack, and that page opens the **Licenses** page (musicindex ADR 0145 R-ABOUT-1 and R-ABOUT-3).
4. Light and dark is only a setting (design B item P-10). No screen outside **Settings** has a control for light and
   dark. On 2026-12-09 the app follows the system setting and has no control for it.

### R-NAV-8: The back action

On each back action, the app does the first step of this list that applies:

1. An open menu, dialog or bottom sheet closes.
2. While the on-screen keyboard shows, the system closes the keyboard. The text of the field stays.
3. A selection of rows ends, as **Done** of Rainbrook ADR 0044 item 19 does.
4. The player screen closes (R-NAV-6 item 5).
5. In a destination, the last page of its back stack closes.
6. On the root of a destination that is not **Live**, the app selects **Live**. The back stack of the other
   destination stays.
7. On the root of **Live**, the app does not handle the back action. The system moves the app to the background.

These conditions apply to each step:

- A back action does not stop the playback. When the app goes to the background, the playback continues in
  `PlaybackService`, and the media notification stays.
- A back action does not delete an item and does not change a setting.
- A back action is a navigation. It removes the message of Rainbrook ADR 0040 item 64, as each navigation does.
- The app uses the predictive back API of AndroidX for each step that the app handles. The app does not override
  `onBackPressed` and does not read `KEYCODE_BACK`.

### R-NAV-9: The start of the app

1. A tap on the media notification or on the lock screen controls opens the app with the player screen open. Under
   it, the last destination and page show. `PlaybackService` gives this intent as the session activity of the media
   session.
2. A tap on the launcher icon shows the app as the listener left it. After the end of the process, R-NAV-3 item 4
   applies.

### R-NAV-10: The Live root

ADR 0008 changes this rule. ADR 0008 R-LIVE-1 to R-LIVE-3 give the segments and the station list of the Live root.
Item 2 stays.

1. The **Stations** section of the **Live** root has one row for each station. A row shows the name of the station.
   A mark shows the selected station. A tap on a row selects the station and plays it (Rainbrook ADR 0040 item 6).
   The station editor, **Add Station** and the delete are not in this record.
2. The artwork, the title lines, the main control and the status line are on the player screen (R-NAV-6).
3. The other sections of the Live tab of Rainbrook ADR 0040 item 5 come with the Live tab list of `musicindex-api`
   (musicindex ADR 0125 R-VIEW-4 item 2).

### R-NAV-11: The owner of the navigation state

1. The app owns the navigation state. It is a part of the screens that the app keeps (musicindex ADR 0117 R-CORE-4,
   ADR 0125 R-VIEW-2 item 2). No crate holds it.
2. A plain Kotlin class holds the navigation state: the selected destination, the back stack of each destination and
   the open state of the player screen. It has no Android type, so a JVM unit test can run it.
3. Each back step of R-NAV-8 from step 4 is a function of that class. The Compose layer calls the function and draws
   the result.
4. A destination screen gets its rows from the view model of the crate (musicindex ADR 0125 R-VIEW-1). The
   navigation class gives the crate the event "closed" of R-VIEW-3 item 2 when a screen leaves the back stack. It
   gives "app paused" and "app resumed" when the app goes to the background and comes back.
5. Each library of the navigation comes from the Google Maven repository or from Maven Central (ADR 0002
   R-FDROID-2).
6. The navigation library is Navigation 3 (`androidx.navigation3`). The navigation class of item 2 owns the back
   stacks as lists, and the Navigation 3 display shows the last entry of the selected list.

### R-NAV-12: The shown words

1. Each label of a destination, each title, each menu entry and each TalkBack label of this record is a string
   resource.
2. Each new shown word gets a glossary row or entry in `~/build/musicindex/docs/glossary.md` before it ships
   (musicindex ADR 0087 R-WORD-13). §The New Shown Words lists them.

### R-NAV-13: The Library root

1. Below the top app bar, the **Library** root has a segmented button row with four segments, in this sequence:
   **Releases**, **Artists**, **Tracks** and **Playlists** (design B item P-2). The app has no Playlists destination.
2. The Library opens on **Releases** after a cold start. A change of destination keeps the selected segment
   (R-NAV-3 item 4).
3. The top app bar of the Library has two actions: **Select** and the Sort and View menu (design B item P-6). The
   Library has no filter chips and no add button in the title row. **Select** shows only while the selected segment
   has rows.
4. The Sort and View menu opens from one icon button with the TalkBack label **Sort and View**. It is a Material 3
   dropdown menu with three groups. Each group has a heading:
   - **Sort**: **Newest**, **Oldest**, **A to Z** and **Z to A**.
   - **Show**: **All releases**, **Downloaded only** and **Private feeds only**.
   - **View**: **Rows** and **Tiles**.
5. Each group has one selected entry, with a check mark. The first selections are **Newest**, **All releases** and
   **Rows**. A tap on an entry selects it at once, does not change the other groups, and closes the menu.
6. The last row of **Releases** is **Add Private Feed…**, in the primary color of the theme, the same as **Add Station**
   on Live (design B item P-7). A tap opens the **Add Private Feed** page in the Library back stack. The form of
   Rainbrook ADR 0045 comes with a subsequent task. Until then, the page has its title and the Up button.
7. **Playlists** has three sections, in this sequence: **Your playlists**, **Curators you follow** and **Public
   playlists** (design B item P-3). The heading of **Your playlists** has the action **New** at its end. A tap opens
   the **New Playlist** page in the Library back stack. Until the playlist task, the page has its title and the Up
   button.
8. Below the rows of **Releases**, **Artists** and **Tracks**, a note tells what the segment holds. The note uses the
   text of the iPhone app.

### R-NAV-14: The rules for content that the app does not have yet

These rules apply when the content ships. A task that adds the content cites the rule.

1. A personal playlist shows a lock icon and "Your playlist · on this phone". Its rows have a drag handle. A public
   playlist shows the playlist dot, **Follow** and **Support**, and the listener cannot change it. **Add to Playlist**
   shows only the personal playlists (design B item P-4).
2. Under the scope **All**, the search view model gives the section **In your Library** first, then the sections of
   the index (design B item P-9). `libraryMatch` of the binding selects the Library rows (musicindex ADR 0117
   R-CORE-1). The screen shows the section only when it has rows. The app has no Library content on 2026-12-09, so
   the Library source gives no rows and Search shows no Library section.
3. Auto-boost follows design B §Auto-boost items 1 to 6, and the Boost heart follows design B item P-8. The app has no
   auto-boost on 2026-12-09.

### Durable And Situational Rules

Each rule of this record is situational. Each rule describes the destinations and the player form of design B.
R-NAV-8 follows the Android back rules, but its steps name the screens of this design.

## Where Android Differs From The iPhone

| Item | iPhone (Rainbrook ADR 0040, design B) | Android (this record) | Cause |
| --- | --- | --- | --- |
| Tab control | Tab bar at the bottom | Navigation bar, or a rail in a wide window | Material 3 |
| Back | No system back. A swipe from the edge closes one page. | The system back action and predictive back, R-NAV-8 | Android back rules |
| Back on a tab root | No action | Selects **Live**, then the app goes to the background | Android fixed start destination |
| Page back | Back button at the top | Up button, with the same result as system back | Android Up rule |
| Player screen | A sheet with a close button and a swipe down | A full-screen layer with a close button, back and a drag down | Material 3 has no sheet that covers the full screen with a stack |
| Segmented control | The tray of Rainbrook ADR 0041 | The Material 3 segmented button row | Material 3 |
| Sort and View menu | A pull-down menu with sections | A Material 3 dropdown menu with a heading for each group | Material 3 |
| Wide window | The same tab bar | The navigation rail | Material 3 window size classes |
| Notification tap | Opens the app | Opens the player screen | Media3 session activity |

The destinations, their sequence and the start destination are the same as on the iPhone. The Library segments,
the menu groups, the mini player content and the separate back stacks are also the same.

## Alternatives Considered

### Revise ADR 0003 in place

ADR 0003 tells to supersede it when the set of destinations changes. A revision in place would keep the old
destinations in the history of an accepted record. This record restates each live rule and moves ADR 0003 to the
archive.

### Settings as a full-screen layer, as in ADR 0003

Design B puts Settings in the tab bar (item P-1). A layer and a destination for the same screen would give two back
paths to one screen.

### One menu for each group

Design B gives one menu for a phone, because a phone has less width (design B §The desktop and web apps). Three
buttons do not fit in the top app bar with the title.

### The Library section of Search only when the Library content ships

The iPhone app has the Library content and builds P-9 at the same time. The order rule of P-9 is in the search view
model now, and a test with test rows proves it, so design B check 5 has a guard before the content ships. The screen
shows the section only when it has rows, so no listener sees an empty section.

## Consequences

- The destination **Playlists** goes. **Settings** becomes a destination with its own back stack. The Settings layer
  and the Settings action of each root go.
- The **Library** root gets the segmented button row, the Sort and View menu, **Add Private Feed…** and the three
  playlist sections. The Library has no rows until the Library content ships.
- The saved state of the navigation class gets a new version. A saved state of the old version gives the start state.
- The rail layout of a wide window needs one visual check on a tablet emulator.

## The New Shown Words

The glossary has no row or entry for these words. Each one needs it before it ships (musicindex ADR 0087 R-WORD-13).
The musicindex session adds them. The iPhone app shows the same words for design B.

| Word | Where | Note |
| --- | --- | --- |
| Settings | Label of a destination, title of the Settings root | No entry. |
| Open player | TalkBack action of the mini player | Android only. |
| Close player | TalkBack label of the close button of the player screen | Android only. |
| Live (the tab) | Label of a destination | The row "Live, Live item, Live now" names `podcast:liveItem`. The **Live** tab also holds **Stations**. |
| Playlists | Label of the fourth Library segment | The row "Playlist" names a feed with the medium `musicL`, which is a different item. |
| Select | Action of the Library top app bar | No entry. |
| Sort and View | TalkBack label of the menu button | No entry. |
| Sort, Show, View | Group headings of the menu | No entry. |
| Newest, Oldest, A to Z, Z to A | Entries of **Sort** | Search shows them now. No entry. |
| All releases, Downloaded only, Private feeds only | Entries of **Show** | No entry. |
| Rows, Tiles | Entries of **View** | No entry. |
| Add Private Feed…, Add Private Feed | Last row of **Releases**, title of its page | Rainbrook ADR 0045 names the private feed. |
| Your playlists, Curators you follow, Public playlists | Section headings of **Playlists** | No entry. |
| New, New Playlist | Action of **Your playlists**, title of its page | No entry. |
| In your Library | Section heading of Search under **All** | No entry. The iPhone app shows the same words. |
| The notes of R-NAV-13 item 8 | Below the rows of three segments | The text of the iPhone app. |

## Open Points

1. Design B open item 1: under **All**, the Library matches come first (R-NAV-14 item 2). The orchestrator used the
   recommended option. The operator did not answer.
2. Design B open item 2: the queue is only in **Up Next** (R-NAV-6 item 6). The orchestrator used the recommended
   option. The operator did not answer.
3. Design B open item 3: the Library opens on **Releases** (R-NAV-13 item 2). The orchestrator used the recommended
   option. The operator did not answer.
4. Design B open item 4: §Auto-boost items 1 to 6 (R-NAV-14 item 3). The operator did not answer.
5. The Sort and View menu has the same three groups on each segment, and one selection for the Library. Design B
   shows the menu only on **Releases** and gives no groups for the other segments. This session used that option. A
   subsequent revision of Rainbrook ADR 0044 can give a menu for each segment.
6. The dismiss of the mini player waits for the iPhone decision of operator finding 11 (R-NAV-5 item 6).
7. The version line of musicindex ADR 0083 R-VERSION-4 at the end of the Settings root is not in this record. A
   build time in the APK can stop a reproducible F-Droid build (ADR 0002 R-FDROID-3). A subsequent task examines
   that before it adds the line.

## Acceptance Criteria

### Mechanical

Each criterion is a JVM unit test of the class that it names, unless it names a different check.

1. The navigation class gives the four destinations in the sequence of R-NAV-1 item 1, and **Live** is selected
   after a cold start (design B check 1).
2. A change of destination and a change back give the same back stack as before (R-NAV-3 item 2).
3. A tap on the selected destination with two pages in its back stack gives the root. A second tap gives the event
   "scroll to top" (R-NAV-3 item 3).
4. The back function gives each step of R-NAV-8 from step 4, in sequence. A state with the player screen open and two
   pages in a destination needs three back actions to reach that destination root. A back action on the root of
   **Settings** selects **Live**. A back action on the root of **Live** gives "not handled".
5. No back step changes the playback state. The navigation class has no reference to the player.
6. When a page leaves the back stack, the class gives the event "closed" for its view model (R-NAV-11 item 4).
7. The saved state of the class gives the same state after a restore. A saved state of the ADR 0003 version gives the
   start state (R-NAV-3 item 4).
8. The last review of the diff finds no `onBackPressed` and no `KEYCODE_BACK` in `app/src/main` (R-NAV-8). The rule
   has not broken, so it gets no test (global `CLAUDE.md` §Prefer Guards To Prose).
9. The Settings model gives the row **Diagnostics** (R-NAV-7 item 3).
10. The Library model gives the four segments in the sequence of R-NAV-13 item 1, and its first value is **Releases**
    (design B check 2).
11. The menu model gives the three groups and the entries of R-NAV-13 item 4, in sequence, with the first selections
    of item 5. A selection changes only its group (design B check 3).
12. The Library model gives **Add Private Feed…** as the last row of **Releases** (R-NAV-13 item 6). It gives the
    three sections of **Playlists** in sequence, with **New** on **Your playlists** (R-NAV-13 item 7).
13. Under the scope **All**, the sections of the search model start with the Library section, then the releases,
    the tracks and the publishers. A section with no rows is not in the list. The search model gives only the Library
    rows that `libraryMatch` gives, in the sequence of the Library source (R-NAV-14 item 2, design B check 5).
14. `scripts/check.sh` passes.

Design B check 4 (auto-boost) waits for R-NAV-14 item 3.

### Visual

A person must examine these items on a device or on an emulator, in dark and in light. Report each item as open
until a person does that check.

1. The navigation bar shows **Live**, **Library**, **Settings** and **Search**, each with an icon and a label
   (boards B1 to B4).
2. On a tablet emulator in landscape, the destinations are in a rail at the start side.
3. A tap on a station plays it, and the mini player shows above the bar with the artwork, the title and the main
   control. The mini player also shows on **Settings**.
4. A tap on the mini player opens the player screen. The close button, the back gesture and a drag down each close
   it. The playback continues.
5. The back gesture on the player screen shows the predictive back preview of the screen under it.
6. On the root of **Settings**, back selects **Live**. On the root of **Live**, back moves the app to the background,
   and the playback and the media notification continue.
7. A tap on the media notification opens the app with the player screen open.
8. The last row of a long list scrolls above the mini player. The mini player covers no control.
9. TalkBack reads each destination label, **Open player** on the mini player and **Close player** on the close
   button.
10. The Library shows the four segments and opens on **Releases**, with **Add Private Feed…** in the primary color
    (board B2).
11. The Sort and View menu shows the three groups with their headings and check marks, and opens fully on the
    smallest supported phone (board B3, design B visual check 3).
12. **Playlists** shows the three sections and **New** (board P1).
