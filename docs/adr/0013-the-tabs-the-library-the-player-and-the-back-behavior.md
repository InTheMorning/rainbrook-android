# ADR 0013: The Tabs, The Library, The Player And The Back Behavior

- Status: Accepted on 2026-12-16. This record consolidates ADR 0004 and its four changes. No test enforces each rule,
  so this record stays current.
- Date: 2026-12-16
- Owner: operator
- Supersedes: [ADR 0004](archive/0004-design-b-the-tabs-the-library-and-the-back-behavior.md). ADR 0004 got a fourth
  change from ADR 0012. Global `CLAUDE.md` §Consolidate A Changed Decision permits three. This record restates each
  live rule of ADR 0004 with the same rule numbers, and it includes these changes:
  - [ADR 0005](0005-the-saved-filter-setting.md): the row **Saved filter** of R-NAV-7 item 3.
  - [ADR 0008](0008-the-live-tab-has-three-segments-and-stations-from-a-feed.md): the Live root of R-NAV-10.
  - musicindex ADR 0145 R-ABOUT-1, at
    `~/build/musicindex/docs/adr/0145-the-about-screen-and-the-boost-text-notice-of-the-phone-apps.md`: the row
    **About** of R-NAV-7 item 3.
  - [ADR 0012](0012-the-pages-the-tray-and-the-player-have-the-iphone-look.md): the title style of R-NAV-4 item 1, the
    boost heart of R-NAV-5 item 2, the tray of R-NAV-13 item 1, and the rows **Player screen** and **Segmented
    control** of §Where Android Differs From The iPhone.
- Changes: [ADR 0001](0001-the-repository-the-application-id-and-the-sdk-levels.md) §How This Decision Is Checked,
  visual item 3. The **Diagnostics** page has no debug line of `ValueProbe` (R-NAV-7 item 3).
- Uses: Rainbrook ADR 0040 §The player screen and §The message of an action, Rainbrook ADR 0037 §The tabs item 4,
  Rainbrook ADR 0044 and Rainbrook ADR 0045. musicindex ADR 0117 R-CORE-4, musicindex ADR 0125 R-VIEW-2 and R-API-2
  item 3, musicindex ADR 0087 R-WORD-13 and musicindex ADR 0171. ADR 0002 R-FDROID-2 of this app.
- Source: the design record of design B, `research_notes/ui-design/design-b/README.md` in `~/build/musicindex-research`
  at commit `c86e325`, items P-1 to P-10, and its boards.
- Operator choice, 2026-12-08, carried from ADR 0003: "My goal is parity, do what you have to do to get there cleanly
  and thoroughly." The bar and the rail have the final destinations, also when a destination has no content
  (R-NAV-1 item 3).
- Operator choice, 2026-12-08, carried from ADR 0003: Navigation 3 (R-NAV-11 item 6).
- Operator choice, 2026-12-09, carried from ADR 0004: design B. The Playlists tab becomes the fourth segment of the
  Library. Settings becomes a tab.
- Revised: 2026-12-18. R-NAV-7 item 3 removes the debug line of `ValueProbe` and adds the footer and the version line
  of musicindex ADR 0083 R-VERSION-4 to the root of **Settings**. Open point 7 is closed. Task
  `docs/tasks/version-line-task-001.md` gives the change.
- Operator choice, 2026-12-18, relayed by the orchestrator session: the **Diagnostics** page has the same content as
  the iPhone page, only the row **Playback log**. `AmountCasesTest` keeps the check of the binding.
- Revised: 2026-12-31. R-NAV-13 items 1 and 2 follow musicindex ADR 0155 R-NEW-1. Open point 3 is closed. Task
  `docs/tasks/library-first-segment-task-001.md` gives the change.
- Revised: 2026-12-31. R-NAV-14 item 1 follows musicindex ADR 0180, "ADR 0053: Sort, Reverse And View": a personal
  playlist page has **Reverse order**. Task `docs/tasks/list-sort-task-001.md` gives the change.
- Revised: 2027-01-01. R-NAV-14 item 1 follows musicindex ADR 0180 R-ROWTEXT-4: the row of a personal playlist shows
  only its track count. Task `docs/tasks/row-lines-task-001.md` gives the change.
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
- A **tray** is the segmented control of musicindex ADR 0051 R-SEG-1, with the look of ADR 0012 R-LOOK-3. It is a
  project term.
- A **segment** is one button of a tray, and the list that it shows. It is an established term.
- The **mini player** is the row above the navigation bar that shows the loaded source. It is a project term from
  Rainbrook ADR 0040 item 2.
- The **Sort and View menu** is the one menu of the Library title row (design B item P-6). It is a project term.
- **TalkBack** is the screen reader of Android. It is the Android equal of VoiceOver. It is an established term.

## Context

ADR 0004 gave the navigation of design B on 2026-12-09. ADR 0005, ADR 0008 and musicindex ADR 0145 changed it. On
2026-12-16 ADR 0012 gave the iPhone look to the pages, the tray and the player, and it changed ADR 0004 a fourth time.
This record puts the rules and the changes in one text. It adds no new rule.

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

1. The root screen of each destination has a top app bar with the title of the destination. The root of **Live**
   and the root of **Search** show a large bold title at the start. The root of **Library** and the root of
   **Settings** show a small centered title (ADR 0012 R-LOOK-2 item 4).
2. No top app bar has a Settings action. **Settings** is a destination (design B item P-1).
3. A page that the listener opened from a destination has the Up button in the place of the title start. The Up
   button removes the last page of the back stack of that destination. It gives the same result as the system back
   action on that page.

### R-NAV-5: The mini player

1. The mini player shows above the navigation bar while a source is loaded. In the rail layout, it is at the bottom
   of the content area, at the end side of the rail.
2. It shows the artwork, the title and the artist of R-NAV-6 item 3, the boost button and the main control. The boost
   button shows the boost heart with no word, and TalkBack reads **Boost** (ADR 0012 R-LOOK-6 item 2).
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
6. The queue is only the **Queue** sheet of the player (design B item P-5). No destination and no Library segment
   shows the queue. The sheet shows the current item, then the sections **Queue** and **Next from: TITLE**.
   The tool **History** opens the history in its own sheet. musicindex ADR 0171 owns these words, the parts of a row,
   the tools and the Select mode.

### R-NAV-7: Settings

1. **Settings** is the third destination. Its root has the title **Settings**. It has no **Done**, because each
   change applies at once (Rainbrook ADR 0040 items 13 and 16).
2. Back on the root of **Settings** selects **Live** (R-NAV-8 step 6).
3. The root of **Settings** has five groups, in this sequence. ADR 0012 R-LOOK-2 item 7 gives their look, and
   `SettingsRows` holds them (operator choice, 2026-12-24, as the orchestrator session relayed):
   - **Library**, **Playback** and **Saved filter**
   - **Notifications**, the page of musicindex ADR 0172 R-PUSH-11 items 7 to 9 (operator choice, 2026-12-27, as the
     orchestrator session relayed)
   - **Wallet** and **Boosts**
   - **Node** and **Diagnostics**
   - **About**

   **Diagnostics** opens the **Diagnostics** page in the **Settings** back stack (Rainbrook ADR 0040 item 30). The row
   **Library** has the value of musicindex ADR 0177 R-DLSET-1 item 5. It opens the page with the groups **Music** and
   **Podcasts**, each with **Auto-download** and **Wi-Fi only**. The row
   **Playback** has the selected quality as its value. It opens the page with **Chime while connecting**, **At end of
   queue**, **Stream quality** and **HLS buffer** (Rainbrook ADR 0020). **Saved filter** opens the page of ADR 0005. The
   **Diagnostics** page also has the row **Playback log**, which opens the log of Rainbrook ADR 0022. **About** opens
   the **About** page in the **Settings** back stack, and that page opens the **Licenses** page (musicindex ADR 0145
   R-ABOUT-1 and R-ABOUT-3). Below the rows, the root shows the footer "Each change applies at once." and then the
   version line of musicindex ADR 0083 R-VERSION-4 (musicindex ADR 0145 R-ABOUT-1 item 2).
4. Light and dark is only a setting (design B item P-10). No screen outside **Settings** has a control for light and
   dark. The app follows the system setting and has no control for it.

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

1. ADR 0008 R-LIVE-1 to R-LIVE-5 give the segments, the station list and the rows of the **Live** root.
2. The artwork, the title lines, the main control and the status line are on the player screen (R-NAV-6).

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

1. Below the top app bar, the **Library** root has a tray with the six segments of musicindex ADR 0155 R-NEW-1
   item 1. The app has no Playlists destination (design B item P-2).
2. After a cold start, the Library opens on **New** when **New** has a row. If not, it opens on **Artists**
   (musicindex ADR 0155 R-NEW-1 items 5 to 9). A segment that the listener selected always wins, also after Android
   restores the app. A change of destination keeps the selected segment (R-NAV-3 item 4).
3. The top app bar of the Library has two actions: **Select** and the Sort and View menu (design B item P-6). The
   Library has no filter chips and no add button in the title row. **Select** shows only while the selected segment
   has rows.
4. The Sort and View menu opens from one icon button with the TalkBack label **Sort and View**. It is a Material 3
   dropdown menu with these groups. Each group has a heading:
   - **Sort**: **Newest**, **Oldest**, **A to Z** and **Z to A**.
   - **Show**, only on **Releases** (Rainbrook ADR 0046 item 11.2): **All releases**, **Downloaded only** and
     **Private feeds only**.
   - **View**: **Rows** and **Tiles**.
5. Each group has one selected entry, with a check mark. The first selections are **Newest**, **All releases** and
   **Rows**. A tap on an entry selects it at once, does not change the other groups, and closes the menu.
6. The last row of **Releases** is **Add Private Feed…**, in the primary color of the theme (design B item P-7).
   A tap opens the **Add Private Feed** page in the Library back stack. ADR 0009
   R-PRIVATE-1 gives the form of the page.
7. **Playlists** has three sections, in this sequence: **Your playlists**, **Curators you follow** and **Public
   playlists** (design B item P-3). The heading of **Your playlists** has the action **New** at its end. A tap opens
   the **New Playlist** page in the Library back stack. ADR 0009 R-PLAYLIST-1 gives the playlists.
8. Below the rows of **Releases**, **Artists** and **Tracks**, a note tells what the segment holds. The note uses the
   text of the iPhone app.

### R-NAV-14: The playlists, the Library section of Search and auto-boost

1. The row of a personal playlist shows its track count (musicindex ADR 0180 R-ROWTEXT-4). The rows on its page have
   a drag handle, but not while **Reverse order** is on (musicindex ADR 0180, "ADR 0053: Sort, Reverse And View").
   A public playlist shows the playlist dot, **Follow** and **Support**, and the listener cannot change it.
   **Add to Playlist** shows only the personal playlists (design B item P-4).
2. Under the scope **All**, the search view model gives the section **In your Library** first, then the sections of
   the index (design B item P-9). `libraryMatch` of the binding selects the Library rows (musicindex ADR 0117
   R-CORE-1). The screen shows the section only when it has rows.
3. Auto-boost follows design B §Auto-boost items 1 to 6, and the Boost heart follows design B item P-8. Rainbrook ADR
   0047 and Rainbrook ADR 0048 give the details.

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
| Player screen | A sheet with a close button and a swipe down | A full-screen layer with the look of a sheet. It closes with the close button, back and a drag down (ADR 0012 R-LOOK-5) | Compose has no sheet that covers the full screen with a stack |
| Segmented control | The tray of Rainbrook ADR 0041 | The same tray (ADR 0012 R-LOOK-3) | None |
| Sort and View menu | A pull-down menu with sections | A Material 3 dropdown menu with a heading for each group | Material 3 |
| Wide window | The same tab bar | The navigation rail | Material 3 window size classes |
| Notification tap | Opens the app | Opens the player screen | Media3 session activity |

The destinations, their sequence and the start destination are the same as on the iPhone. The Library segments,
the menu groups, the mini player content and the separate back stacks are also the same.

## Alternatives Considered

### Keep ADR 0004 with a fourth "Changed by" line

Global `CLAUDE.md` §Consolidate A Changed Decision permits three changes. A reader of ADR 0004 had to read four other
records to know the current rule.

### Put the navigation rules in ADR 0012

ADR 0012 copies one look of the iPhone, and it is superseded when that look changes. The navigation rules have a
different lifetime, so they stay in their own record.

## Open Points

1. Design B open item 1: under **All**, the Library matches come first (R-NAV-14 item 2). The orchestrator used the
   recommended option. The operator did not answer.
2. Design B open item 2: the queue is only in the **Queue** sheet (R-NAV-6 item 6). The orchestrator used the recommended
   option. The operator did not answer.
3. Closed on 2026-12-31. The operator selected the first segment of the Library (musicindex ADR 0155 R-NEW-1 item 5).
   R-NEW-1 items 6 to 9 are open for the operator in that record.
4. Design B open item 4: §Auto-boost items 1 to 6 (R-NAV-14 item 3). The operator did not answer.
5. The Sort and View menu has the same three groups on each segment, and one selection for the Library. Design B
   shows the menu only on **Releases** and gives no groups for the other segments. This session used that option. A
   subsequent revision of Rainbrook ADR 0044 can give a menu for each segment.
6. The dismiss of the mini player waits for the iPhone decision of operator finding 11 (R-NAV-5 item 6).
7. Closed on 2026-12-18. R-NAV-7 item 3 adds the version line. The release does not need a reproducible build
   (ADR 0002 R-FDROID-4). The input values of the F-Droid recipe are open in `docs/tasks/version-line-task-001.md`.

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
9. The Settings model gives the row **Diagnostics** (R-NAV-7 item 3). ADR 0005 criterion 1 tests the rows before it.
10. The Library model gives the six segments in the sequence of R-NAV-13 item 1. The Library content gives the first
    segment of R-NAV-13 item 2.
11. The menu model gives the three groups and the entries of R-NAV-13 item 4, in sequence, with the first selections
    of item 5. A selection changes only its group (design B check 3).
12. The Library model gives **Add Private Feed…** as the last row of **Releases** (R-NAV-13 item 6). It gives the
    three sections of **Playlists** in sequence, with **New** on **Your playlists** (R-NAV-13 item 7).
13. Under the scope **All**, the sections of the search model start with the Library section, then the releases,
    the tracks and the publishers. A section with no rows is not in the list. The search model gives only the Library
    rows that `libraryMatch` gives, in the sequence of the Library source (R-NAV-14 item 2, design B check 5).
14. `BuildValuesTest` shows the line form of musicindex ADR 0083 R-VERSION-2 and R-VERSION-8 item 3 with all values,
    with one value and with no value. It also shows that the build gives the three values (R-VERSION-9 item 1).
15. `scripts/check.sh` passes.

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
10. The Library shows the tray with the six segments. With an empty **New**, it opens on **Artists**. With a row in
    **New**, it opens on **New**. **Releases** shows **Add Private Feed…** in the primary color (board B2).
11. The Sort and View menu shows the three groups with their headings and check marks, and opens fully on the
    smallest supported phone (board B3, design B visual check 3).
12. **Playlists** shows the three sections and **New** (board P1).
13. The root of **Settings** ends with the footer and the version line, in the form
    `Rainbrook 0.1.0 (a1b2c3d, 2026-12-18)`. A long press selects the text, and **Copy** puts the line on the
    clipboard (musicindex ADR 0083 R-VERSION-4 and R-VERSION-9 item 2). The **Diagnostics** page shows only
    **Playback log**.
